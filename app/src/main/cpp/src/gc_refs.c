#include "git_core.h"

#include <dirent.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

static void head_path(git_repo *r, char *out, size_t cap) {
    snprintf(out, cap, "%s/HEAD", r->gitdir);
}

int gc_head_branch(git_repo *r, char *out, size_t cap) {
    char path[1300];
    head_path(r, path, sizeof(path));
    gc_buf buf;
    gc_buf_init(&buf);
    if (gc_read_file(path, &buf) != 0) {
        gc_buf_free(&buf);
        return -1;
    }
    int rc = -1;
    if (buf.len > 5 && memcmp(buf.data, "ref: ", 5) == 0) {
        size_t n = buf.len - 5;
        while (n > 0 && (buf.data[5 + n - 1] == '\n' || buf.data[5 + n - 1] == '\r')) n--;
        if (n >= cap) n = cap - 1;
        memcpy(out, buf.data + 5, n);
        out[n] = '\0';
        rc = 0;
    }
    gc_buf_free(&buf);
    return rc;
}

static int read_ref_file(git_repo *r, const char *name, uint8_t out[20]) {
    char path[1400];
    snprintf(path, sizeof(path), "%s/%s", r->gitdir, name);
    gc_buf buf;
    gc_buf_init(&buf);
    if (gc_read_file(path, &buf) != 0) {
        gc_buf_free(&buf);
        return -1;
    }
    char hex[64];
    size_t n = buf.len;
    if (n >= sizeof(hex)) n = sizeof(hex) - 1;
    memcpy(hex, buf.data, n);
    hex[n] = '\0';
    gc_buf_free(&buf);
    for (size_t i = 0; i < n; i++) {
        if (hex[i] == '\n' || hex[i] == '\r') hex[i] = '\0';
    }
    return gc_unhex(hex, out);
}

int gc_head_sha(git_repo *r, uint8_t out[20]) {
    char branch[600];
    if (gc_head_branch(r, branch, sizeof(branch)) == 0) {
        return gc_ref_read(r, branch, out);
    }

    /* 分离头指针：HEAD 里直接是 40 位哈希 */
    char path[1300];
    head_path(r, path, sizeof(path));
    gc_buf buf;
    gc_buf_init(&buf);
    if (gc_read_file(path, &buf) != 0) {
        gc_buf_free(&buf);
        return -1;
    }
    char hex[64];
    size_t n = buf.len;
    if (n >= sizeof(hex)) n = sizeof(hex) - 1;
    memcpy(hex, buf.data, n);
    hex[n] = '\0';
    gc_buf_free(&buf);
    for (size_t i = 0; i < n; i++) {
        if (hex[i] == '\n' || hex[i] == '\r') hex[i] = '\0';
    }
    return gc_unhex(hex, out);
}

int gc_ref_read(git_repo *r, const char *name, uint8_t out[20]) {
    if (read_ref_file(r, name, out) == 0) return 0;

    /* 回退到 packed-refs */
    char path[1400];
    snprintf(path, sizeof(path), "%s/packed-refs", r->gitdir);
    gc_buf buf;
    gc_buf_init(&buf);
    if (gc_read_file(path, &buf) == 0) {
        char *save = NULL;
        char *line = strtok_r((char *) buf.data, "\n", &save);
        while (line) {
            if (line[0] != '#' && line[0] != '^') {
                char *space = strchr(line, ' ');
                if (space) {
                    *space = '\0';
                    if (strcmp(space + 1, name) == 0) {
                        int rc = gc_unhex(line, out);
                        gc_buf_free(&buf);
                        return rc;
                    }
                }
            }
            line = strtok_r(NULL, "\n", &save);
        }
    }
    gc_buf_free(&buf);
    return -1;
}

int gc_ref_write(git_repo *r, const char *name, const uint8_t sha[20]) {
    char path[1400];
    snprintf(path, sizeof(path), "%s/%s", r->gitdir, name);

    /* 建目录 */
    char dir[1400];
    snprintf(dir, sizeof(dir), "%s", path);
    char *slash = strrchr(dir, '/');
    if (slash) {
        *slash = '\0';
        gc_mkdirs(dir);
    }

    char hex[41];
    gc_hex(sha, hex);
    char content[64];
    snprintf(content, sizeof(content), "%s\n", hex);
    return gc_write_file(path, content, strlen(content));
}

int gc_ref_delete(git_repo *r, const char *name) {
    char path[1400];
    snprintf(path, sizeof(path), "%s/%s", r->gitdir, name);
    int rc = unlink(path);
    if (rc != 0) rc = -1;

    /* 同步清理 packed-refs 中的同名条目 */
    char packed[1400];
    snprintf(packed, sizeof(packed), "%s/packed-refs", r->gitdir);
    gc_buf buf;
    gc_buf_init(&buf);
    if (gc_read_file(packed, &buf) == 0) {
        gc_buf out;
        gc_buf_init(&out);
        char *save = NULL;
        char *copy = gc_strdup((char *) buf.data);
        char *line = strtok_r(copy, "\n", &save);
        int dropped = 0;
        while (line) {
            int keep = 1;
            if (line[0] != '#' && line[0] != '^') {
                char *space = strchr(line, ' ');
                if (space && strcmp(space + 1, name) == 0) {
                    keep = 0;
                    dropped = 1;
                }
            }
            if (keep) {
                gc_buf_append_str(&out, line);
                gc_buf_append_str(&out, "\n");
            }
            line = strtok_r(NULL, "\n", &save);
        }
        free(copy);
        if (dropped) gc_write_file(packed, out.data, out.len);
        gc_buf_free(&out);
    }
    gc_buf_free(&buf);
    return rc;
}

static void list_refs_dir(git_repo *r, const char *rel, gc_buf *out) {
    char dir[1400];
    snprintf(dir, sizeof(dir), "%s/%s", r->gitdir, rel);

    DIR *d = opendir(dir);
    if (!d) return;
    struct dirent *ent;
    while ((ent = readdir(d)) != NULL) {
        if (ent->d_name[0] == '.') continue;
        char child[600];
        if (*rel) snprintf(child, sizeof(child), "%s/%s", rel, ent->d_name);
        else snprintf(child, sizeof(child), "%s", ent->d_name);

        char full[1400];
        snprintf(full, sizeof(full), "%s/%s", r->gitdir, child);
        if (gc_dir_exists(full)) {
            list_refs_dir(r, child, out);
        } else {
            uint8_t sha[20];
            if (gc_ref_read(r, child, sha) == 0) {
                char hex[41];
                gc_hex(sha, hex);
                gc_buf_printf(out, "%s\t%s\n", hex, child);
            }
        }
    }
    closedir(d);
}

int gc_ref_list(git_repo *r, gc_buf *out, const char *prefix) {
    if (!prefix) prefix = "refs";
    list_refs_dir(r, prefix, out);

    /* 合并 packed-refs 中尚未出现在松散 refs 里的条目 */
    char path[1400];
    snprintf(path, sizeof(path), "%s/packed-refs", r->gitdir);
    gc_buf buf;
    gc_buf_init(&buf);
    if (gc_read_file(path, &buf) == 0) {
        char *save = NULL;
        char *line = strtok_r((char *) buf.data, "\n", &save);
        while (line) {
            if (line[0] != '#' && line[0] != '^') {
                char *space = strchr(line, ' ');
                if (space && gc_starts_with(space + 1, prefix)) {
                    *space = '\0';
                    if (!out->data || !strstr((char *) out->data, space + 1)) {
                        gc_buf_printf(out, "%s\t%s\n", line, space + 1);
                    }
                }
            }
            line = strtok_r(NULL, "\n", &save);
        }
    }
    gc_buf_free(&buf);
    return 0;
}

int gc_repo_set_head_branch(git_repo *r, const char *branch) {
    char path[1300];
    head_path(r, path, sizeof(path));
    char content[600];
    snprintf(content, sizeof(content), "ref: %s\n", branch);
    return gc_write_file(path, content, strlen(content));
}