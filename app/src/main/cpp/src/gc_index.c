#include "git_core.h"

#include <stdio.h>
#include <stdlib.h>
#include <string.h>

static uint32_t rd32(const uint8_t *p) {
    return ((uint32_t) p[0] << 24) | ((uint32_t) p[1] << 16) | ((uint32_t) p[2] << 8) | p[3];
}

static void wr32(uint8_t *p, uint32_t v) {
    p[0] = (uint8_t) (v >> 24);
    p[1] = (uint8_t) (v >> 16);
    p[2] = (uint8_t) (v >> 8);
    p[3] = (uint8_t) v;
}

void gc_index_free(gc_index *idx) {
    if (idx) {
        free(idx->items);
        idx->items = NULL;
        idx->count = 0;
    }
}

int gc_index_load(git_repo *r, gc_index *idx) {
    memset(idx, 0, sizeof(*idx));
    char path[1300];
    snprintf(path, sizeof(path), "%s/index", r->gitdir);

    gc_buf buf;
    gc_buf_init(&buf);
    if (gc_read_file(path, &buf) != 0) {
        /* 空仓库没有 index，是正常状态 */
        gc_buf_free(&buf);
        return 0;
    }

    if (buf.len < 12 + 20 || memcmp(buf.data, "DIRC", 4) != 0) {
        gc_buf_free(&buf);
        gc_set_error("index 文件格式不支持");
        return -1;
    }

    uint32_t version = rd32(buf.data + 4);
    uint32_t count = rd32(buf.data + 8);
    if (version != 2 && version != 3) {
        gc_buf_free(&buf);
        gc_set_error("index 版本 %u 暂不支持", version);
        return -1;
    }
    if (count > 500000) count = 500000;

    idx->items = (gc_index_entry *) calloc(count ? count : 1, sizeof(gc_index_entry));
    if (!idx->items) {
        gc_buf_free(&buf);
        return -1;
    }

    size_t offset = 12;
    uint32_t n = 0;
    for (uint32_t i = 0; i < count; i++) {
        size_t start = offset;
        if (offset + 62 > buf.len) break;

        const uint8_t *e = buf.data + offset;
        uint32_t mode = rd32(e + 24);
        uint32_t size = rd32(e + 36);
        uint32_t mtime = rd32(e + 8);
        memcpy(idx->items[n].sha, e + 40, 20);
        uint16_t flags = (uint16_t) ((e[60] << 8) | e[61]);
        size_t name_len = flags & 0x0FFF;

        offset += 62;
        if (offset + name_len > buf.len) break;
        if (name_len >= sizeof(idx->items[n].path)) name_len = sizeof(idx->items[n].path) - 1;
        memcpy(idx->items[n].path, buf.data + offset, name_len);
        idx->items[n].path[name_len] = '\0';
        idx->items[n].mode = mode;
        idx->items[n].size = size;
        idx->items[n].mtime = mtime;
        n++;

        /* 条目按 8 字节对齐（相对条目起点） */
        size_t entry_len = 62 + name_len + 1;
        size_t padded = (entry_len + 7) & ~(size_t) 7;
        offset = start + padded;
    }

    idx->count = n;
    gc_buf_free(&buf);
    return 0;
}

int gc_index_save(git_repo *r, const gc_index *idx) {
    gc_buf out;
    gc_buf_init(&out);

    uint8_t header[12];
    memcpy(header, "DIRC", 4);
    wr32(header + 4, 2);
    wr32(header + 8, idx->count);
    gc_buf_append(&out, header, sizeof(header));

    for (uint32_t i = 0; i < idx->count; i++) {
        const gc_index_entry *e = &idx->items[i];
        size_t start = out.len;
        uint8_t meta[62];
        memset(meta, 0, sizeof(meta));
        wr32(meta + 8, e->mtime);
        wr32(meta + 24, e->mode);
        wr32(meta + 36, e->size);
        memcpy(meta + 40, e->sha, 20);
        size_t namelen = strlen(e->path);
        if (namelen > 0x0FFF) namelen = 0x0FFF;
        meta[60] = (uint8_t) (namelen >> 8);
        meta[61] = (uint8_t) (namelen & 0xFF);

        gc_buf_append(&out, meta, sizeof(meta));
        gc_buf_append(&out, e->path, namelen);
        gc_buf_append(&out, "\0", 1);

        size_t entry_len = out.len - start;
        size_t padded = (entry_len + 7) & ~(size_t) 7;
        for (size_t p = entry_len; p < padded; p++) {
            gc_buf_append(&out, "\0", 1);
        }
    }

    uint8_t checksum[20];
    gc_sha1(out.data, out.len, checksum);
    gc_buf_append(&out, checksum, 20);

    char path[1300];
    snprintf(path, sizeof(path), "%s/index", r->gitdir);
    int rc = gc_write_file(path, out.data, out.len);
    gc_buf_free(&out);
    return rc;
}

int gc_index_find(const gc_index *idx, const char *path) {
    for (uint32_t i = 0; i < idx->count; i++) {
        if (strcmp(idx->items[i].path, path) == 0) return (int) i;
    }
    return -1;
}

int gc_index_sorted(const gc_index *idx, const char *path) {
    uint32_t lo = 0, hi = idx->count;
    while (lo < hi) {
        uint32_t mid = (lo + hi) / 2;
        if (strcmp(idx->items[mid].path, path) < 0) lo = mid + 1;
        else hi = mid;
    }
    return (int) lo;
}

int gc_index_upsert(gc_index *idx, const char *path, uint32_t mode, uint32_t size,
                    uint32_t mtime, const uint8_t sha[20]) {
    int found = gc_index_find(idx, path);
    if (found >= 0) {
        gc_index_entry *e = &idx->items[found];
        e->mode = mode;
        e->size = size;
        e->mtime = mtime;
        memcpy(e->sha, sha, 20);
        return 0;
    }

    /* 保持按路径排序，便于写出后与 Git 兼容 */
    int pos = gc_index_sorted(idx, path);
    gc_index_entry *grown = (gc_index_entry *) realloc(
            idx->items, (idx->count + 1) * sizeof(gc_index_entry));
    if (!grown) return -1;
    idx->items = grown;
    memmove(&idx->items[pos + 1], &idx->items[pos],
            (idx->count - (uint32_t) pos) * sizeof(gc_index_entry));

    gc_index_entry *e = &idx->items[pos];
    memset(e, 0, sizeof(*e));
    snprintf(e->path, sizeof(e->path), "%s", path);
    e->mode = mode;
    e->size = size;
    e->mtime = mtime;
    memcpy(e->sha, sha, 20);
    idx->count++;
    return 0;
}

int gc_index_remove(gc_index *idx, const char *path) {
    int pos = gc_index_find(idx, path);
    if (pos < 0) return -1;
    memmove(&idx->items[pos], &idx->items[pos + 1],
            (idx->count - (uint32_t) pos - 1) * sizeof(gc_index_entry));
    idx->count--;
    return 0;
}