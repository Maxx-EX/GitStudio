#include "git_core.h"

#include <stdio.h>
#include <stdlib.h>
#include <string.h>

const char *gc_type_name(int type) {
    switch (type) {
        case GC_OBJ_COMMIT: return "commit";
        case GC_OBJ_TREE: return "tree";
        case GC_OBJ_BLOB: return "blob";
        case GC_OBJ_TAG: return "tag";
        default: return "unknown";
    }
}

int gc_type_from_name(const char *name) {
    if (!name) return GC_OBJ_NONE;
    if (strcmp(name, "commit") == 0) return GC_OBJ_COMMIT;
    if (strcmp(name, "tree") == 0) return GC_OBJ_TREE;
    if (strcmp(name, "blob") == 0) return GC_OBJ_BLOB;
    if (strcmp(name, "tag") == 0) return GC_OBJ_TAG;
    return GC_OBJ_NONE;
}

void gc_blob_hash(const void *data, size_t len, uint8_t out[20]) {
    gc_buf raw;
    gc_buf_init(&raw);
    gc_buf_printf(&raw, "blob %zu", len);
    gc_buf_append(&raw, "\0", 1);
    gc_buf_append(&raw, data, len);
    gc_sha1(raw.data, raw.len, out);
    gc_buf_free(&raw);
}

int gc_object_write(git_repo *r, int type, const void *data, size_t len, uint8_t out[20]) {
    gc_buf raw;
    gc_buf_init(&raw);

    if (gc_buf_printf(&raw, "%s %zu", gc_type_name(type), len) != 0 ||
        gc_buf_append(&raw, "\0", 1) != 0 ||
        gc_buf_append(&raw, data, len) != 0) {
        gc_buf_free(&raw);
        return -1;
    }

    gc_sha1(raw.data, raw.len, out);

    char hex[41];
    gc_hex(out, hex);
    char dir[1200], file[1300];
    snprintf(dir, sizeof(dir), "%s/objects/%.2s", r->gitdir, hex);
    snprintf(file, sizeof(file), "%s/%s", dir, hex + 2);

    if (gc_file_exists(file)) {
        gc_buf_free(&raw);
        return 0;
    }
    if (gc_mkdirs(dir) != 0) {
        gc_set_error("无法创建对象目录");
        gc_buf_free(&raw);
        return -1;
    }

    gc_buf compressed;
    gc_buf_init(&compressed);
    if (gc_deflate(raw.data, raw.len, &compressed) != 0) {
        gc_buf_free(&raw);
        gc_buf_free(&compressed);
        return -1;
    }

    /* 先写临时文件再 rename，避免中断产生半截对象 */
    char tmp[1300];
    snprintf(tmp, sizeof(tmp), "%s.tmp", file);
    int rc = gc_write_file(tmp, compressed.data, compressed.len);
    if (rc == 0) rc = rename(tmp, file);

    gc_buf_free(&raw);
    gc_buf_free(&compressed);
    return rc;
}

int gc_object_read(git_repo *r, const uint8_t sha[20], gc_object *out) {
    memset(out, 0, sizeof(*out));
    gc_buf_init(&out->body);

    char hex[41];
    gc_hex(sha, hex);
    char file[1300];
    snprintf(file, sizeof(file), "%s/objects/%.2s/%s", r->gitdir, hex, hex + 2);

    gc_buf compressed;
    gc_buf_init(&compressed);
    if (gc_read_file(file, &compressed) != 0) {
        gc_set_error("对象不存在: %s", hex);
        gc_buf_free(&compressed);
        return -1;
    }

    gc_buf raw;
    gc_buf_init(&raw);
    if (gc_inflate(compressed.data, compressed.len, &raw) != 0) {
        gc_buf_free(&compressed);
        gc_buf_free(&raw);
        return -1;
    }
    gc_buf_free(&compressed);

    /* 校验真实 sha */
    uint8_t check[20];
    gc_sha1(raw.data, raw.len, check);
    if (memcmp(check, sha, 20) != 0) {
        gc_set_error("对象校验失败（哈希不匹配）: %s", hex);
        gc_buf_free(&raw);
        return -1;
    }

    uint8_t *nul = (uint8_t *) memchr(raw.data, '\0', raw.len);
    if (!nul) {
        gc_set_error("对象头损坏");
        gc_buf_free(&raw);
        return -1;
    }
    char header[64];
    size_t hlen = (size_t) (nul - raw.data);
    if (hlen >= sizeof(header)) hlen = sizeof(header) - 1;
    memcpy(header, raw.data, hlen);
    header[hlen] = '\0';

    char type_name[16];
    unsigned long long size = 0;
    if (sscanf(header, "%15s %llu", type_name, &size) != 2) {
        gc_set_error("对象头无法解析");
        gc_buf_free(&raw);
        return -1;
    }

    out->type = gc_type_from_name(type_name);
    size_t offset = hlen + 1;
    size_t body_len = raw.len - offset;
    if (body_len != size) {
        gc_set_error("对象长度不符: 期望 %llu 实际 %zu", size, body_len);
        gc_buf_free(&raw);
        return -1;
    }
    gc_buf_append(&out->body, raw.data + offset, body_len);
    gc_buf_free(&raw);
    return 0;
}

int gc_object_exists(git_repo *r, const uint8_t sha[20]) {
    char hex[41];
    gc_hex(sha, hex);
    char file[1300];
    snprintf(file, sizeof(file), "%s/objects/%.2s/%s", r->gitdir, hex, hex + 2);
    return gc_file_exists(file);
}

void gc_object_free(gc_object *o) {
    if (o) gc_buf_free(&o->body);
}

int gc_hash_file(git_repo *r, const char *abs_path, uint8_t out[20]) {
    (void) r;
    int64_t size = gc_file_size(abs_path);
    if (size < 0) return -1;
    if (size > 128LL * 1024 * 1024) {
        gc_set_error("文件过大（>128MB）");
        return -1;
    }
    gc_buf content;
    gc_buf_init(&content);
    if (gc_read_file(abs_path, &content) != 0) {
        gc_buf_free(&content);
        return -1;
    }
    gc_blob_hash(content.data, content.len, out);
    gc_buf_free(&content);
    return 0;
}

/* ------------------------------------------------------------------ */
/* tree                                                               */
/* ------------------------------------------------------------------ */

int gc_tree_parse(const uint8_t *data, size_t len, gc_tree_entry **out, size_t *count) {
    size_t n = 0, cap = 16;
    gc_tree_entry *items = (gc_tree_entry *) calloc(cap, sizeof(gc_tree_entry));
    if (!items) return -1;

    size_t i = 0;
    while (i < len) {
        size_t mode_start = i;
        while (i < len && data[i] != ' ') i++;
        if (i >= len) break;
        size_t mode_len = i - mode_start;
        if (mode_len >= sizeof(items[n].mode)) mode_len = sizeof(items[n].mode) - 1;
        memcpy(items[n].mode, data + mode_start, mode_len);
        items[n].mode[mode_len] = '\0';
        i++; /* space */

        size_t name_start = i;
        while (i < len && data[i] != '\0') i++;
        if (i >= len) break;
        size_t name_len = i - name_start;
        if (name_len >= sizeof(items[n].name)) name_len = sizeof(items[n].name) - 1;
        memcpy(items[n].name, data + name_start, name_len);
        items[n].name[name_len] = '\0';
        i++; /* NUL */

        if (i + 20 > len) break;
        memcpy(items[n].sha, data + i, 20);
        i += 20;

        n++;
        if (n == cap) {
            cap *= 2;
            gc_tree_entry *grown = (gc_tree_entry *) realloc(items, cap * sizeof(gc_tree_entry));
            if (!grown) {
                free(items);
                return -1;
            }
            items = grown;
            memset(items + n, 0, (cap - n) * sizeof(gc_tree_entry));
        }
    }

    *out = items;
    *count = n;
    return 0;
}

void gc_tree_free(gc_tree_entry *entries) {
    free(entries);
}

int gc_tree_lookup(git_repo *r, const uint8_t tree[20], const char *path,
                   uint8_t out_sha[20], char out_mode[8], char out_type[8]) {
    if (!path || !*path) return -1;

    char component[512];
    const char *slash = strchr(path, '/');
    size_t clen = slash ? (size_t) (slash - path) : strlen(path);
    if (clen >= sizeof(component)) return -1;
    memcpy(component, path, clen);
    component[clen] = '\0';

    gc_object obj;
    if (gc_object_read(r, tree, &obj) != 0) return -1;
    if (obj.type != GC_OBJ_TREE) {
        gc_object_free(&obj);
        return -1;
    }

    gc_tree_entry *entries = NULL;
    size_t count = 0;
    int rc = -1;
    if (gc_tree_parse(obj.body.data, obj.body.len, &entries, &count) == 0) {
        for (size_t i = 0; i < count; i++) {
            if (strcmp(entries[i].name, component) != 0) continue;

            if (slash) {
                if (strcmp(entries[i].mode, "40000") != 0 &&
                    strcmp(entries[i].mode, "040000") != 0) break;
                rc = gc_tree_lookup(r, entries[i].sha, slash + 1, out_sha, out_mode, out_type);
            } else {
                memcpy(out_sha, entries[i].sha, 20);
                if (out_mode) snprintf(out_mode, 8, "%s", entries[i].mode);
                if (out_type) {
                    const char *t = (strcmp(entries[i].mode, "40000") == 0) ? "tree" : "blob";
                    snprintf(out_type, 8, "%s", t);
                }
                rc = 0;
            }
            break;
        }
        gc_tree_free(entries);
    }
    gc_object_free(&obj);
    return rc;
}