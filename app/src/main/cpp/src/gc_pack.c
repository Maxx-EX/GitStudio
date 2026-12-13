#include "git_core.h"

#include <stdio.h>
#include <stdlib.h>
#include <string.h>

/* ------------------------------------------------------------------ */
/* 打包                                                               */
/* ------------------------------------------------------------------ */

static void pack_entry_header(gc_buf *out, int type, size_t size) {
    uint8_t byte = (uint8_t) (((type & 0x7) << 4) | (size & 0x0F));
    size >>= 4;
    while (size) {
        byte |= 0x80;
        gc_buf_append(out, &byte, 1);
        byte = (uint8_t) (size & 0x7F);
        size >>= 7;
    }
    gc_buf_append(out, &byte, 1);
}

int gc_pack_write(git_repo *r, const uint8_t *shas, size_t count, gc_buf *out) {
    uint8_t header[12];
    memcpy(header, "PACK", 4);
    header[4] = 0;
    header[5] = 0;
    header[6] = 0;
    header[7] = 2;
    header[8] = (uint8_t) (count >> 24);
    header[9] = (uint8_t) (count >> 16);
    header[10] = (uint8_t) (count >> 8);
    header[11] = (uint8_t) count;
    gc_buf_append(out, header, sizeof(header));

    for (size_t i = 0; i < count; i++) {
        gc_object obj;
        if (gc_object_read(r, shas + i * 20, &obj) != 0) {
            return -1;
        }
        pack_entry_header(out, obj.type, obj.body.len);
        if (gc_deflate(obj.body.data, obj.body.len, out) != 0) {
            gc_object_free(&obj);
            return -1;
        }
        gc_object_free(&obj);
    }

    uint8_t trailer[20];
    gc_sha1(out->data, out->len, trailer);
    gc_buf_append(out, trailer, 20);
    return 0;
}

/* ------------------------------------------------------------------ */
/* 解包                                                               */
/* ------------------------------------------------------------------ */

typedef struct {
    size_t offset;
    int type;
    size_t declared_size;
    gc_buf body;          /* delta 时为 delta 指令流 */
    size_t base_offset;
    uint8_t base_sha[20];
    int resolved;
    uint8_t sha[20];      /* 解析后计算得出 */
} pack_entry;

static int read_varint(const uint8_t *data, size_t len, size_t *pos, size_t *value) {
    size_t result = 0;
    int shift = 0;
    while (*pos < len) {
        uint8_t c = data[(*pos)++];
        result |= (size_t) (c & 0x7F) << shift;
        shift += 7;
        if (!(c & 0x80)) {
            *value = result;
            return 0;
        }
        if (shift > 63) return -1;
    }
    return -1;
}

static int apply_delta(const uint8_t *base, size_t base_len,
                       const uint8_t *delta, size_t delta_len, gc_buf *out) {
    size_t pos = 0;
    size_t src_size = 0, dst_size = 0;
    if (read_varint(delta, delta_len, &pos, &src_size) != 0) return -1;
    if (read_varint(delta, delta_len, &pos, &dst_size) != 0) return -1;
    if (src_size != base_len) {
        gc_set_error("delta 基对象长度不符");
        return -1;
    }

    while (pos < delta_len) {
        uint8_t op = delta[pos++];
        if (op & 0x80) {
            size_t cp_off = 0, cp_size = 0;
            if (op & 0x01) cp_off |= (size_t) delta[pos++];
            if (op & 0x02) cp_off |= (size_t) delta[pos++] << 8;
            if (op & 0x04) cp_off |= (size_t) delta[pos++] << 16;
            if (op & 0x08) cp_off |= (size_t) delta[pos++] << 24;
            if (op & 0x10) cp_size |= (size_t) delta[pos++];
            if (op & 0x20) cp_size |= (size_t) delta[pos++] << 8;
            if (op & 0x40) cp_size |= (size_t) delta[pos++] << 16;
            if (cp_size == 0) cp_size = 0x10000;
            if (cp_off + cp_size > base_len) return -1;
            if (gc_buf_append(out, base + cp_off, cp_size) != 0) return -1;
        } else if (op) {
            if (pos + op > delta_len) return -1;
            if (gc_buf_append(out, delta + pos, op) != 0) return -1;
            pos += op;
        } else {
            return -1;
        }
    }
    return out->len == dst_size ? 0 : -1;
}

int gc_pack_unpack(git_repo *r, const uint8_t *pack, size_t len) {
    if (len < 32 || memcmp(pack, "PACK", 4) != 0) {
        gc_set_error("不是有效的 pack 文件");
        return -1;
    }
    uint32_t version = ((uint32_t) pack[4] << 24) | (pack[5] << 16) | (pack[6] << 8) | pack[7];
    if (version != 2 && version != 3) {
        gc_set_error("不支持的 pack 版本: %u", version);
        return -1;
    }
    uint32_t count = ((uint32_t) pack[8] << 24) | (pack[9] << 16) | (pack[10] << 8) | pack[11];
    if (count > 200000) {
        gc_set_error("pack 对象数过多: %u", count);
        return -1;
    }

    pack_entry *entries = (pack_entry *) calloc(count ? count : 1, sizeof(pack_entry));
    if (!entries) return -1;

    size_t pos = 12;
    size_t total_bytes = 0;
    int rc = -1;

    for (uint32_t i = 0; i < count; i++) {
        if (pos >= len) {
            gc_set_error("pack 数据截断");
            goto cleanup;
        }
        entries[i].offset = pos;
        uint8_t c = pack[pos++];
        int type = (c >> 4) & 0x7;
        size_t size = c & 0x0F;
        int shift = 4;
        while (c & 0x80) {
            if (pos >= len) goto cleanup;
            c = pack[pos++];
            size |= (size_t) (c & 0x7F) << shift;
            shift += 7;
        }
        entries[i].type = type;
        entries[i].declared_size = size;

        if (type == 6) { /* ofs-delta */
            if (pos >= len) goto cleanup;
            c = pack[pos++];
            size_t ofs = c & 0x7F;
            while (c & 0x80) {
                if (pos >= len) goto cleanup;
                c = pack[pos++];
                ofs = ((ofs + 1) << 7) | (c & 0x7F);
            }
            entries[i].base_offset = entries[i].offset - ofs;
        } else if (type == 7) { /* ref-delta */
            if (pos + 20 > len) goto cleanup;
            memcpy(entries[i].base_sha, pack + pos, 20);
            pos += 20;
        }

        gc_buf_init(&entries[i].body);
        size_t consumed = 0;
        if (gc_inflate_from(pack + pos, len - pos, &entries[i].body, &consumed) != 0) {
            gc_set_error("pack 对象解压失败（#%u）", i);
            goto cleanup;
        }
        pos += consumed;
        total_bytes += entries[i].body.len;
        if (total_bytes > 512u * 1024 * 1024) {
            gc_set_error("pack 展开超过 512MB，已中止");
            goto cleanup;
        }
    }

    /* 非 delta 对象直接落盘 */
    int progress = 1;
    while (progress) {
        progress = 0;
        for (uint32_t i = 0; i < count; i++) {
            if (entries[i].resolved) continue;
            if (entries[i].type != 6 && entries[i].type != 7) {
                if (gc_object_write(r, entries[i].type, entries[i].body.data,
                                    entries[i].body.len, entries[i].sha) != 0) {
                    goto cleanup;
                }
                entries[i].resolved = 1;
                progress = 1;
                continue;
            }
            /* 找 base */
            pack_entry *base = NULL;
            if (entries[i].type == 6) {
                for (uint32_t j = 0; j < count; j++) {
                    if (entries[j].offset == entries[i].base_offset) {
                        base = &entries[j];
                        break;
                    }
                }
            } else {
                for (uint32_t j = 0; j < count; j++) {
                    if (entries[j].resolved && memcmp(entries[j].sha, entries[i].base_sha, 20) == 0) {
                        base = &entries[j];
                        break;
                    }
                }
            }
            if (!base || !base->resolved) continue;

            gc_object resolved_base;
            if (gc_object_read(r, base->sha, &resolved_base) != 0) {
                continue;
            }
            int base_type = resolved_base.type;

            gc_buf result;
            gc_buf_init(&result);
            int ok = apply_delta(resolved_base.body.data, resolved_base.body.len,
                                 entries[i].body.data, entries[i].body.len, &result);
            gc_object_free(&resolved_base);

            if (ok == 0) {
                if (gc_object_write(r, base_type, result.data, result.len, entries[i].sha) != 0) {
                    gc_buf_free(&result);
                    goto cleanup;
                }
                entries[i].resolved = 1;
                progress = 1;
            }
            gc_buf_free(&result);
        }
    }

    for (uint32_t i = 0; i < count; i++) {
        if (!entries[i].resolved) {
            gc_set_error("存在无法还原的 delta 对象（#%u）", i);
            goto cleanup;
        }
    }

    rc = (int) count;

cleanup:
    for (uint32_t i = 0; i < count; i++) {
        gc_buf_free(&entries[i].body);
    }
    free(entries);
    return rc;
}