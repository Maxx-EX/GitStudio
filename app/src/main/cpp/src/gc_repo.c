#include "git_core.h"

#include <dirent.h>
#include <errno.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>
#include <time.h>
#include <unistd.h>

/* ------------------------------------------------------------------ */
/* 打开 / 初始化                                                       */
/* ------------------------------------------------------------------ */

int gc_repo_init(const char *path) {
    char gitdir[1200];
    snprintf(gitdir, sizeof(gitdir), "%s/.git", path);

    if (gc_mkdirs(path) != 0 || gc_mkdirs(gitdir) != 0) {
        gc_set_error("无法创建目录: %s", path);
        return -1;
    }
    char sub[1300];
    snprintf(sub, sizeof(sub), "%s/objects", gitdir);
    gc_mkdirs(sub);
    snprintf(sub, sizeof(sub), "%s/objects/pack", gitdir);
    gc_mkdirs(sub);
    snprintf(sub, sizeof(sub), "%s/objects/info", gitdir);
    gc_mkdirs(sub);
    snprintf(sub, sizeof(sub), "%s/refs", gitdir);
    gc_mkdirs(sub);
    snprintf(sub, sizeof(sub), "%s/refs/heads", gitdir);
    gc_mkdirs(sub);
    snprintf(sub, sizeof(sub), "%s/refs/tags", gitdir);
    gc_mkdirs(sub);
    snprintf(sub, sizeof(sub), "%s/refs/remotes", gitdir);
    gc_mkdirs(sub);

    char head[1300];
    snprintf(head, sizeof(head), "%s/HEAD", gitdir);
    if (!gc_file_exists(head)) {
        gc_write_file(head, "ref: refs/heads/main\n", 21);
    }

    char config[1300];
    snprintf(config, sizeof(config), "%s/config", gitdir);
    if (!gc_file_exists(config)) {
        const char *content =
                "[core]\n"
                "\trepositoryformatversion = 0\n"
                "\tfilemode = true\n"
                "\tbare = false\n"
                "\tlogallrefupdates = true\n";
        gc_write_file(config, content, strlen(content));
    }

    char exclude[1300];
    snprintf(exclude, sizeof(exclude), "%s/info", gitdir);
    gc_mkdirs(exclude);
    snprintf(exclude, sizeof(exclude), "%s/info/exclude", gitdir);
    if (!gc_file_exists(exclude)) {
        gc_write_file(exclude, "# gitstudio local excludes\n", 28);
    }
    return 0;
}

int gc_repo_open(const char *path, git_repo *out) {
    memset(out, 0, sizeof(*out));
    char candidate[1200];
    snprintf(candidate, sizeof(candidate), "%s/.git", path);

    if (gc_dir_exists(candidate)) {
        snprintf(out->root, sizeof(out->root), "%s", path);
        snprintf(out->gitdir, sizeof(out->gitdir), "%s", candidate);
        return 0;
    }
    /* 直接传入 .git 目录 */
    char head[1300];
    snprintf(head, sizeof(head), "%s/HEAD", path);
    if (gc_dir_exists(path) && gc_file_exists(head)) {
        snprintf(out->gitdir, sizeof(out->gitdir), "%s", path);
        snprintf(out->root, sizeof(out->root), "%s", path);
        char *slash = strrchr(out->root, '/');
        if (slash) *slash = '\0';
        return 0;
    }
    gc_set_error("不是 Git 仓库: %s", path);
    return -1;
}

static void repo_path(git_repo *r, char *out, size_t cap, const char *rel) {
    gc_join_path(out, cap, r->root, rel);
}

/* ------------------------------------------------------------------ */
/* commit 解析                                                         */
/* ------------------------------------------------------------------ */

typedef struct {
    uint8_t tree[20];
    uint8_t parent[20];
    int has_parent;
    char author[128];
    char email[128];
    long long timestamp;
    char summary[256];
} commit_info;

static void copy_line(char *dst, size_t cap, const char *src, size_t len) {
    if (len >= cap) len = cap - 1;
    memcpy(dst, src, len);
    dst[len] = '\0';
}

static int parse_commit_body(const gc_buf *body, commit_info *info) {
    memset(info, 0, sizeof(*info));
    const char *p = (const char *) body->data;
    const char *end = p + body->len;
    int in_header = 1;

    while (p < end) {
        const char *eol = memchr(p, '\n', (size_t) (end - p));
        size_t len = eol ? (size_t) (eol - p) : (size_t) (end - p);

        if (in_header && len == 0) {
            in_header = 0;
            p += len + 1;
            /* 首行作为 summary */
            const char *s = p;
            const char *se = memchr(s, '\n', (size_t) (end - s));
            size_t slen = se ? (size_t) (se - s) : (size_t) (end - s);
            if (slen) copy_line(info->summary, sizeof(info->summary), s, slen);
            break;
        }

        if (in_header) {
            if (len > 5 && memcmp(p, "tree ", 5) == 0) {
                char hex[64];
                copy_line(hex, sizeof(hex), p + 5, len - 5);
                gc_unhex(hex, info->tree);
            } else if (len > 7 && memcmp(p, "parent ", 7) == 0) {
                if (!info->has_parent) {
                    char hex[64];
                    copy_line(hex, sizeof(hex), p + 7, len - 7);
                    if (gc_unhex(hex, info->parent) == 0) info->has_parent = 1;
                }
            } else if (len > 7 && memcmp(p, "author ", 7) == 0) {
                /* author Name <mail> 1700000000 +0800 */
                const char *line = p + 7;
                const char *lt = memchr(line, '<', len - 7);
                if (lt) {
                    size_t name_len = (size_t) (lt - line);
                    while (name_len && line[name_len - 1] == ' ') name_len--;
                    copy_line(info->author, sizeof(info->author), line, name_len);
                    const char *gt = memchr(lt, '>', (size_t) (p + len - lt));
                    if (gt) {
                        copy_line(info->email, sizeof(info->email), lt + 1,
                                  (size_t) (gt - lt - 1));
                        const char *num = gt + 1;
                        while (num < p + len && (*num == ' ')) num++;
                        info->timestamp = strtoll(num, NULL, 10);
                    }
                }
            }
        }
        p += len + 1;
    }
    return 0;
}

static int read_commit(git_repo *r, const uint8_t sha[20], commit_info *info) {
    gc_object obj;
    if (gc_object_read(r, sha, &obj) != 0) return -1;
    if (obj.type != GC_OBJ_COMMIT) {
        gc_object_free(&obj);
        gc_set_error("对象不是 commit");
        return -1;
    }
    parse_commit_body(&obj.body, info);
    gc_object_free(&obj);
    return 0;
}

static int commit_tree(git_repo *r, const uint8_t commit[20], uint8_t out_tree[20]) {
    commit_info info;
    if (read_commit(r, commit, &info) != 0) return -1;
    memcpy(out_tree, info.tree, 20);
    return 0;
}

/* ------------------------------------------------------------------ */
/* 解析 rev                                                           */
/* ------------------------------------------------------------------ */

int gc_repo_resolve(git_repo *r, const char *rev, uint8_t out[20]) {
    if (!rev || !*rev || strcmp(rev, "HEAD") == 0) {
        return gc_head_sha(r, out);
    }
    if (strlen(rev) >= 40) {
        return gc_unhex(rev, out);
    }
    char name[600];
    if (gc_starts_with(rev, "refs/")) {
        snprintf(name, sizeof(name), "%s", rev);
        return gc_ref_read(r, name, out);
    }
    snprintf(name, sizeof(name), "refs/heads/%s", rev);
    if (gc_ref_read(r, name, out) == 0) return 0;
    snprintf(name, sizeof(name), "refs/tags/%s", rev);
    if (gc_ref_read(r, name, out) == 0) return 0;
    snprintf(name, sizeof(name), "refs/remotes/%s", rev);
    if (gc_ref_read(r, name, out) == 0) return 0;

    gc_set_error("找不到引用: %s", rev);
    return -1;
}

/* ------------------------------------------------------------------ */
/* 树构建                                                             */
/* ------------------------------------------------------------------ */

typedef struct tnode {
    char name[256];
    int is_dir;
    uint32_t mode;
    uint8_t sha[20];
    struct tnode *children;
    size_t child_count;
    size_t child_cap;
} tnode;

static tnode *tnode_child(tnode *parent, const char *name, int create) {
    for (size_t i = 0; i < parent->child_count; i++) {
        if (strcmp(parent->children[i].name, name) == 0) return &parent->children[i];
    }
    if (!create) return NULL;
    if (parent->child_count == parent->child_cap) {
        size_t cap = parent->child_cap ? parent->child_cap * 2 : 8;
        tnode *grown = (tnode *) realloc(parent->children, cap * sizeof(tnode));
        if (!grown) return NULL;
        parent->children = grown;
        parent->child_cap = cap;
    }
    tnode *node = &parent->children[parent->child_count++];
    memset(node, 0, sizeof(*node));
    snprintf(node->name, sizeof(node->name), "%s", name);
    return node;
}

/* git 的树排序规则：目录名视为带结尾 '/' */
static int tree_entry_cmp(const void *a, const void *b) {
    const tnode *x = (const tnode *) a;
    const tnode *y = (const tnode *) b;
    size_t i = 0, j = 0;
    for (;;) {
        int cx = (i < strlen(x->name)) ? (unsigned char) x->name[i]
                                       : (x->is_dir ? '/' : 0);
        int cy = (j < strlen(y->name)) ? (unsigned char) y->name[j]
                                       : (y->is_dir ? '/' : 0);
        if (cx != cy) return cx - cy;
        if (cx == 0) return 0;
        i++;
        j++;
    }
}

static int write_tree_node(git_repo *r, tnode *node, uint8_t out_sha[20]) {
    qsort(node->children, node->child_count, sizeof(tnode), tree_entry_cmp);

    gc_buf raw;
    gc_buf_init(&raw);
    for (size_t i = 0; i < node->child_count; i++) {
        tnode *child = &node->children[i];
        uint8_t child_sha[20];
        if (child->is_dir) {
            if (write_tree_node(r, child, child_sha) != 0) {
                gc_buf_free(&raw);
                return -1;
            }
        } else {
            memcpy(child_sha, child->sha, 20);
        }
        const char *mode = child->is_dir ? "40000" : (child->mode ? "100755" : "100644");
        size_t mode_len = strlen(mode);
        gc_buf_append(&raw, mode, mode_len);
        gc_buf_append(&raw, " ", 1);
        gc_buf_append(&raw, child->name, strlen(child->name));
        gc_buf_append(&raw, "\0", 1);
        gc_buf_append(&raw, child_sha, 20);
    }
    int rc = gc_object_write(r, GC_OBJ_TREE, raw.data, raw.len, out_sha);
    gc_buf_free(&raw);
    return rc;
}

static void tnode_free(tnode *node) {
    for (size_t i = 0; i < node->child_count; i++) {
        tnode_free(&node->children[i]);
    }
    free(node->children);
    node->children = NULL;
    node->child_count = node->child_cap = 0;
}

static int build_tree_from_index(git_repo *r, gc_index *idx, uint8_t out_sha[20]) {
    tnode root;
    memset(&root, 0, sizeof(root));

    for (uint32_t i = 0; i < idx->count; i++) {
        gc_index_entry *e = &idx->items[i];
        char path[512];
        snprintf(path, sizeof(path), "%s", e->path);

        tnode *cur = &root;
        char *save = NULL;
        char *segment = strtok_r(path, "/", &save);
        while (segment) {
            char *next = strtok_r(NULL, "/", &save);
            tnode *child = tnode_child(cur, segment, 1);
            if (!child) {
                tnode_free(&root);
                gc_set_error("内存不足（构建树）");
                return -1;
            }
            if (next) {
                child->is_dir = 1;
                cur = child;
            } else {
                child->is_dir = 0;
                child->mode = (e->mode & 0111) ? 1 : 0;
                memcpy(child->sha, e->sha, 20);
            }
            segment = next;
        }
    }

    int rc = write_tree_node(r, &root, out_sha);
    tnode_free(&root);
    return rc;
}

/* ------------------------------------------------------------------ */
/* .gitignore                                                         */
/* ------------------------------------------------------------------ */

static int glob_match(const char *pattern, const char *text) {
    if (*pattern == '\0') return *text == '\0';
    if (*pattern == '*') {
        const char *p = pattern;
        while (*p == '*') p++;
        if (*p == '\0') return 1;
        for (const char *t = text; ; t++) {
            if (glob_match(p, t)) return 1;
            if (*t == '\0') break;
        }
        return 0;
    }
    if (*pattern == '?' || *pattern == *text) {
        return (*text != '\0') && glob_match(pattern + 1, text + 1);
    }
    return 0;
}

static int is_ignored(git_repo *r, const char *rel) {
    const char *base = strrchr(rel, '/');
    base = base ? base + 1 : rel;

    const char *sources[2] = {".gitignore", ".git/info/exclude"};
    for (int s = 0; s < 2; s++) {
        char path[4096];
        repo_path(r, path, sizeof(path), sources[s]);
        gc_buf buf;
        gc_buf_init(&buf);
        if (gc_read_file(path, &buf) != 0) {
            gc_buf_free(&buf);
            continue;
        }
        int ignored = 0;
        char *save = NULL;
        char *line = strtok_r((char *) buf.data, "\n", &save);
        while (line) {
            while (*line == ' ' || *line == '\t') line++;
            size_t n = strlen(line);
            while (n && (line[n - 1] == '\r' || line[n - 1] == ' ')) line[--n] = '\0';

            if (*line && line[0] != '#') {
                int negate = 0;
                if (line[0] == '!') {
                    negate = 1;
                    line++;
                }
                size_t plen = strlen(line);
                int match = 0;
                if (plen && line[plen - 1] == '/') {
                    char prefix[512];
                    snprintf(prefix, sizeof(prefix), "%.*s", (int) (plen - 1), line);
                    match = gc_starts_with(rel, prefix) || strstr(rel, prefix) != NULL;
                } else if (strchr(line, '/')) {
                    match = glob_match(line, rel);
                } else if (strchr(line, '*') || strchr(line, '?')) {
                    match = glob_match(line, base);
                } else {
                    match = strcmp(line, base) == 0 || strcmp(line, rel) == 0 ||
                            gc_ends_with(rel, line);
                }
                if (match) ignored = negate ? 0 : 1;
            }
            line = strtok_r(NULL, "\n", &save);
        }
        gc_buf_free(&buf);
        if (ignored) return 1;
    }
    return 0;
}

/* ------------------------------------------------------------------ */
/* 工作区遍历                                                          */
/* ------------------------------------------------------------------ */

typedef struct {
    char **items;
    size_t count;
    size_t cap;
} str_list;

static void str_list_add(str_list *list, const char *s) {
    if (list->count == list->cap) {
        size_t cap = list->cap ? list->cap * 2 : 64;
        char **grown = (char **) realloc(list->items, cap * sizeof(char *));
        if (!grown) return;
        list->items = grown;
        list->cap = cap;
    }
    list->items[list->count++] = gc_strdup(s);
}

static void walk_worktree(git_repo *r, const char *rel, str_list *files, int depth) {
    if (depth > 12) return;
    char dir[4096];
    repo_path(r, dir, sizeof(dir), rel);

    DIR *d = opendir(dir);
    if (!d) return;
    struct dirent *ent;
    while ((ent = readdir(d)) != NULL) {
        if (strcmp(ent->d_name, ".") == 0 || strcmp(ent->d_name, "..") == 0) continue;
        if (strcmp(ent->d_name, ".git") == 0) continue;

        char child_rel[600];
        if (*rel) snprintf(child_rel, sizeof(child_rel), "%s/%s", rel, ent->d_name);
        else snprintf(child_rel, sizeof(child_rel), "%s", ent->d_name);

        char full[4096];
        repo_path(r, full, sizeof(full), child_rel);

        struct stat st;
        if (lstat(full, &st) != 0) continue;
        if (S_ISDIR(st.st_mode)) {
            walk_worktree(r, child_rel, files, depth + 1);
        } else if (S_ISREG(st.st_mode)) {
            str_list_add(files, child_rel);
        }
    }
    closedir(d);
}

/* ------------------------------------------------------------------ */
/* status                                                             */
/* ------------------------------------------------------------------ */

int gc_repo_status(git_repo *r, gc_buf *out) {
    gc_index idx;
    if (gc_index_load(r, &idx) != 0) return -1;

    uint8_t head[20], tree[20];
    int has_head = (gc_head_sha(r, head) == 0 && commit_tree(r, head, tree) == 0);

    for (uint32_t i = 0; i < idx.count; i++) {
        gc_index_entry *e = &idx.items[i];
        char status = ' ';
        char staged = ' ';

        if (has_head) {
            uint8_t tree_sha[20];
            char mode[8], type[8];
            if (gc_tree_lookup(r, tree, e->path, tree_sha, mode, type) == 0) {
                if (memcmp(tree_sha, e->sha, 20) != 0) staged = 'M';
            } else {
                staged = 'A';
            }
        } else {
            staged = 'A';
        }

        char full[4096];
        repo_path(r, full, sizeof(full), e->path);
        int64_t size = gc_file_size(full);
        if (size < 0) {
            status = 'D';
        } else if ((uint32_t) size != e->size) {
            uint8_t cur[20];
            if (gc_hash_file(r, full, cur) == 0 && memcmp(cur, e->sha, 20) != 0) status = 'M';
        } else {
            uint8_t cur[20];
            if (gc_hash_file(r, full, cur) == 0 && memcmp(cur, e->sha, 20) != 0) status = 'M';
        }

        if (staged != ' ' || status != ' ') {
            gc_buf_printf(out, "%c%c\t%s\n", staged, status, e->path);
        }
    }

    /* 未跟踪文件 */
    str_list files = {0};
    walk_worktree(r, "", &files, 0);
    for (size_t i = 0; i < files.count; i++) {
        if (gc_index_find(&idx, files.items[i]) < 0) {
            if (!is_ignored(r, files.items[i])) {
                gc_buf_printf(out, "??\t%s\n", files.items[i]);
            }
        }
        free(files.items[i]);
    }
    free(files.items);

    gc_index_free(&idx);
    return 0;
}

/* ------------------------------------------------------------------ */
/* 暂存 / 取消暂存 / 丢弃                                              */
/* ------------------------------------------------------------------ */

int gc_repo_stage(git_repo *r, const char *rel) {
    gc_index idx;
    if (gc_index_load(r, &idx) != 0) return -1;

    char full[4096];
    repo_path(r, full, sizeof(full), rel);
    int64_t size = gc_file_size(full);

    if (size < 0) {
        /* 已删除：从 index 移除（等价 git rm --cached） */
        gc_index_remove(&idx, rel);
    } else {
        if (size > 128LL * 1024 * 1024) {
            gc_index_free(&idx);
            gc_set_error("文件超过 128MB，暂不支持暂存");
            return -1;
        }
        gc_buf content;
        gc_buf_init(&content);
        if (gc_read_file(full, &content) != 0) {
            gc_buf_free(&content);
            gc_index_free(&idx);
            return -1;
        }
        uint8_t sha[20];
        int rc2 = gc_object_write(r, GC_OBJ_BLOB, content.data, content.len, sha);
        gc_buf_free(&content);
        if (rc2 != 0) {
            gc_index_free(&idx);
            return -1;
        }
        gc_index_upsert(&idx, rel, 0100644, (uint32_t) size, (uint32_t) time(NULL), sha);
    }
    int rc = gc_index_save(r, &idx);
    gc_index_free(&idx);
    return rc;
}

int gc_repo_unstage(git_repo *r, const char *rel) {
    gc_index idx;
    if (gc_index_load(r, &idx) != 0) return -1;

    uint8_t head[20], tree[20];
    int rc = -1;
    if (gc_head_sha(r, head) == 0 && commit_tree(r, head, tree) == 0) {
        uint8_t blob[20];
        char mode[8], type[8];
        int pos = gc_index_find(&idx, rel);
        if (pos >= 0 && gc_tree_lookup(r, tree, rel, blob, mode, type) == 0) {
            uint32_t size = idx.items[pos].size;
            gc_index_upsert(&idx, rel, 0100644, size, (uint32_t) time(NULL), blob);
            rc = gc_index_save(r, &idx);
        }
    }
    if (rc != 0) {
        gc_index_remove(&idx, rel);
        rc = gc_index_save(r, &idx);
    }
    gc_index_free(&idx);
    return rc;
}

int gc_repo_discard(git_repo *r, const char *rel) {
    uint8_t head[20], tree[20];
    if (gc_head_sha(r, head) != 0 || commit_tree(r, head, tree) != 0) {
        gc_set_error("仓库还没有提交，无法还原文件");
        return -1;
    }
    uint8_t blob[20];
    char mode[8], type[8];
    if (gc_tree_lookup(r, tree, rel, blob, mode, type) != 0) {
        gc_set_error("该文件不在 HEAD 中");
        return -1;
    }
    gc_object obj;
    if (gc_object_read(r, blob, &obj) != 0) return -1;
    char full[4096];
    repo_path(r, full, sizeof(full), rel);
    char dir[4096];
    snprintf(dir, sizeof(dir), "%s", full);
    char *slash = strrchr(dir, '/');
    if (slash) {
        *slash = '\0';
        gc_mkdirs(dir);
    }
    int rc = gc_write_file(full, obj.body.data, obj.body.len);
    gc_object_free(&obj);
    return rc;
}

/* ------------------------------------------------------------------ */
/* 提交                                                               */
/* ------------------------------------------------------------------ */

static void tz_offset(char *out, size_t cap) {
    time_t now = time(NULL);
    struct tm local, utc;
    localtime_r(&now, &local);
    gmtime_r(&now, &utc);
    int diff = (int) (local.tm_gmtoff / 60);
    char sign = diff >= 0 ? '+' : '-';
    if (diff < 0) diff = -diff;
    snprintf(out, cap, "%c%02d%02d", sign, diff / 60, diff % 60);
}

int gc_repo_commit(git_repo *r, const char *message, const char *author,
                   const char *email, int amend, uint8_t out_sha[20]) {
    gc_index idx;
    if (gc_index_load(r, &idx) != 0) return -1;
    if (idx.count == 0) {
        gc_index_free(&idx);
        gc_set_error("暂存区为空，先选择要提交的文件");
        return -1;
    }

    /* 确保索引里的 blob 都真实存在于对象库，否则生成的提交会损坏 */
    for (uint32_t i = 0; i < idx.count; i++) {
        if (gc_object_exists(r, idx.items[i].sha)) continue;
        char full[4096];
        repo_path(r, full, sizeof(full), idx.items[i].path);
        gc_buf content;
        gc_buf_init(&content);
        if (gc_read_file(full, &content) != 0) {
            gc_buf_free(&content);
            gc_index_free(&idx);
            gc_set_error("索引缺少对象且无法从工作区补回: %s", idx.items[i].path);
            return -1;
        }
        uint8_t sha[20];
        int rc3 = gc_object_write(r, GC_OBJ_BLOB, content.data, content.len, sha);
        gc_buf_free(&content);
        if (rc3 != 0 || memcmp(sha, idx.items[i].sha, 20) != 0) {
            gc_index_free(&idx);
            gc_set_error("暂存内容与索引不一致，请重新暂存: %s", idx.items[i].path);
            return -1;
        }
    }

    uint8_t tree[20];
    if (build_tree_from_index(r, &idx, tree) != 0) {
        gc_index_free(&idx);
        return -1;
    }

    uint8_t head[20];
    int has_head = gc_head_sha(r, head) == 0;
    uint8_t parent[20];
    int has_parent = has_head;

    if (amend && has_head) {
        commit_info info;
        if (read_commit(r, head, &info) == 0 && info.has_parent) {
            memcpy(parent, info.parent, 20);
        } else {
            has_parent = 0;
        }
    } else if (has_head) {
        memcpy(parent, head, 20);
    }
    gc_index_free(&idx);

    char tz[8];
    tz_offset(tz, sizeof(tz));
    long long now = (long long) time(NULL);
    const char *name = (author && *author) ? author : "GitStudio";
    const char *mail = (email && *email) ? email : "gitstudio@local";

    char tree_hex[41], parent_hex[41];
    gc_hex(tree, tree_hex);

    gc_buf raw;
    gc_buf_init(&raw);
    gc_buf_printf(&raw, "tree %s\n", tree_hex);
    if (has_parent) {
        gc_hex(parent, parent_hex);
        gc_buf_printf(&raw, "parent %s\n", parent_hex);
    }
    gc_buf_printf(&raw, "author %s <%s> %lld %s\n", name, mail, now, tz);
    gc_buf_printf(&raw, "committer %s <%s> %lld %s\n\n", name, mail, now, tz);
    gc_buf_append_str(&raw, message ? message : "");
    if (raw.len == 0 || raw.data[raw.len - 1] != '\n') gc_buf_append_str(&raw, "\n");

    int rc = gc_object_write(r, GC_OBJ_COMMIT, raw.data, raw.len, out_sha);
    gc_buf_free(&raw);
    if (rc != 0) return rc;

    char branch[600];
    if (gc_head_branch(r, branch, sizeof(branch)) == 0) {
        rc = gc_ref_write(r, branch, out_sha);
    } else {
        char hex[41];
        gc_hex(out_sha, hex);
        char path[1300];
        snprintf(path, sizeof(path), "%s/HEAD", r->gitdir);
        char content[64];
        snprintf(content, sizeof(content), "%s\n", hex);
        rc = gc_write_file(path, content, strlen(content));
    }
    return rc;
}

/* ------------------------------------------------------------------ */
/* 历史                                                               */
/* ------------------------------------------------------------------ */

int gc_repo_log(git_repo *r, const char *rev, int limit, gc_buf *out) {
    uint8_t cur[20];
    if (gc_repo_resolve(r, rev, cur) != 0) return -1;

    int emitted = 0;
    while (emitted < limit) {
        commit_info info;
        if (read_commit(r, cur, &info) != 0) break;

        char hex[41], tree_hex[41];
        gc_hex(cur, hex);
        gc_hex(info.tree, tree_hex);

        gc_buf_append_str(out, "{\"sha\":\"");
        gc_buf_append_str(out, hex);
        gc_buf_append_str(out, "\",\"tree\":\"");
        gc_buf_append_str(out, tree_hex);
        gc_buf_append_str(out, "\",\"summary\":");
        gc_buf_append_json(out, info.summary);
        gc_buf_append_str(out, ",\"author\":");
        gc_buf_append_json(out, info.author);
        gc_buf_append_str(out, ",\"email\":");
        gc_buf_append_json(out, info.email);
        gc_buf_printf(out, ",\"time\":%lld}\n", info.timestamp);

        emitted++;
        if (!info.has_parent) break;
        memcpy(cur, info.parent, 20);
    }
    return 0;
}

int gc_repo_commit_count(git_repo *r) {
    uint8_t cur[20];
    if (gc_head_sha(r, cur) != 0) return 0;
    int n = 0;
    while (n < 100000) {
        commit_info info;
        if (read_commit(r, cur, &info) != 0) break;
        n++;
        if (!info.has_parent) break;
        memcpy(cur, info.parent, 20);
    }
    return n;
}

int gc_repo_commit_parents(git_repo *r, const uint8_t sha[20], uint8_t out[20], int *has_parent) {
    commit_info info;
    if (read_commit(r, sha, &info) != 0) return -1;
    if (has_parent) *has_parent = info.has_parent;
    if (info.has_parent) memcpy(out, info.parent, 20);
    return 0;
}

int gc_repo_file_history(git_repo *r, const char *rel, int limit, gc_buf *out) {
    uint8_t cur[20];
    if (gc_head_sha(r, cur) != 0) return -1;

    int emitted = 0;
    uint8_t last_blob[20];
    int has_last = 0;

    while (emitted < limit) {
        commit_info info;
        if (read_commit(r, cur, &info) != 0) break;

        uint8_t blob[20];
        char mode[8], type[8];
        int exists = gc_tree_lookup(r, info.tree, rel, blob, mode, type) == 0;

        int changed = 0;
        if (exists && !has_last) changed = 1;
        else if (exists && has_last && memcmp(blob, last_blob, 20) != 0) changed = 1;
        else if (!exists && has_last) changed = 1;

        if (changed) {
            char hex[41];
            gc_hex(cur, hex);
            gc_buf_append_str(out, "{\"sha\":\"");
            gc_buf_append_str(out, hex);
            gc_buf_append_str(out, "\",\"summary\":");
            gc_buf_append_json(out, info.summary);
            gc_buf_append_str(out, ",\"author\":");
            gc_buf_append_json(out, info.author);
            gc_buf_printf(out, ",\"time\":%lld,\"exists\":%s}\n",
                          info.timestamp, exists ? "true" : "false");
            emitted++;
        }

        if (exists) {
            memcpy(last_blob, blob, 20);
            has_last = 1;
        } else {
            has_last = 0;
        }

        if (!info.has_parent) break;
        memcpy(cur, info.parent, 20);
    }
    return 0;
}

/* ------------------------------------------------------------------ */
/* 分支                                                               */
/* ------------------------------------------------------------------ */

int gc_repo_branches(git_repo *r, gc_buf *out) {
    gc_buf refs;
    gc_buf_init(&refs);
    gc_ref_list(r, &refs, "refs/heads");

    char head_branch[600] = {0};
    gc_head_branch(r, head_branch, sizeof(head_branch));

    char *save = NULL;
    char *line = refs.data ? strtok_r((char *) refs.data, "\n", &save) : NULL;
    while (line) {
        char *tab = strchr(line, '\t');
        if (tab) {
            *tab = '\0';
            const char *name = tab + 1;
            const char *short_name = gc_starts_with(name, "refs/heads/") ? name + 11 : name;
            int is_head = strcmp(name, head_branch) == 0;
            gc_buf_printf(out, "%s\t%s\t%d\n", short_name, line, is_head);
        }
        line = strtok_r(NULL, "\n", &save);
    }
    gc_buf_free(&refs);
    return 0;
}

int gc_repo_create_branch(git_repo *r, const char *name, const char *from) {
    uint8_t sha[20];
    const char *base = (from && *from) ? from : "HEAD";
    if (gc_repo_resolve(r, base, sha) != 0) return -1;

    char ref[600];
    snprintf(ref, sizeof(ref), "refs/heads/%s", name);
    return gc_ref_write(r, ref, sha);
}

int gc_repo_delete_branch(git_repo *r, const char *name) {
    char head_branch[600] = {0};
    gc_head_branch(r, head_branch, sizeof(head_branch));
    char ref[600];
    snprintf(ref, sizeof(ref), "refs/heads/%s", name);
    if (strcmp(ref, head_branch) == 0) {
        gc_set_error("不能删除当前分支");
        return -1;
    }
    return gc_ref_delete(r, ref);
}

/* ------------------------------------------------------------------ */
/* 检出                                                               */
/* ------------------------------------------------------------------ */

static int write_blob_to_worktree(git_repo *r, const uint8_t blob[20], const char *rel,
                                  int executable, gc_index *idx, int update_index) {
    gc_object obj;
    if (gc_object_read(r, blob, &obj) != 0) return -1;

    char full[4096];
    repo_path(r, full, sizeof(full), rel);
    char dir[4096];
    snprintf(dir, sizeof(dir), "%s", full);
    char *slash = strrchr(dir, '/');
    if (slash) {
        *slash = '\0';
        gc_mkdirs(dir);
    }

    int rc = gc_write_file(full, obj.body.data, obj.body.len);
    if (rc == 0 && executable) chmod(full, 0755);

    if (rc == 0 && update_index) {
        gc_index_upsert(idx, rel, executable ? 0100755 : 0100644,
                        (uint32_t) obj.body.len, (uint32_t) time(NULL), blob);
    }
    gc_object_free(&obj);
    return rc;
}

static int checkout_tree(git_repo *r, const uint8_t tree_sha[20], const char *prefix,
                         gc_index *idx) {
    gc_object obj;
    if (gc_object_read(r, tree_sha, &obj) != 0) return -1;
    if (obj.type != GC_OBJ_TREE) {
        gc_object_free(&obj);
        gc_set_error("对象不是 tree");
        return -1;
    }

    gc_tree_entry *entries = NULL;
    size_t count = 0;
    int rc = 0;
    if (gc_tree_parse(obj.body.data, obj.body.len, &entries, &count) != 0) {
        gc_object_free(&obj);
        return -1;
    }

    for (size_t i = 0; i < count; i++) {
        char rel[600];
        if (prefix && *prefix) snprintf(rel, sizeof(rel), "%s/%s", prefix, entries[i].name);
        else snprintf(rel, sizeof(rel), "%s", entries[i].name);

        if (strcmp(entries[i].mode, "40000") == 0 ||
            strcmp(entries[i].mode, "040000") == 0) {
            if (checkout_tree(r, entries[i].sha, rel, idx) != 0) rc = -1;
        } else if (strcmp(entries[i].mode, "160000") == 0) {
            /* 子模块占位，跳过 */
        } else {
            int executable = strcmp(entries[i].mode, "100755") == 0;
            if (write_blob_to_worktree(r, entries[i].sha, rel, executable, idx, 1) != 0) rc = -1;
        }
    }

    gc_tree_free(entries);
    gc_object_free(&obj);
    return rc;
}

int gc_repo_checkout(git_repo *r, const char *rev) {
    uint8_t commit[20];
    if (gc_repo_resolve(r, rev, commit) != 0) return -1;

    uint8_t tree[20];
    if (commit_tree(r, commit, tree) != 0) return -1;

    gc_index idx;
    memset(&idx, 0, sizeof(idx));

    int rc = checkout_tree(r, tree, "", &idx);
    if (rc == 0) rc = gc_index_save(r, &idx);
    gc_index_free(&idx);

    if (rc != 0) return rc;

    /* 切换 HEAD：分支名走符号引用，否则分离头指针 */
    char ref[600];
    snprintf(ref, sizeof(ref), "refs/heads/%s", rev);
    uint8_t check[20];
    if (gc_ref_read(r, ref, check) == 0 && memcmp(check, commit, 20) == 0) {
        return gc_repo_set_head_branch(r, ref);
    }

    char path[1300];
    snprintf(path, sizeof(path), "%s/HEAD", r->gitdir);
    char hex[41];
    gc_hex(commit, hex);
    char content[64];
    snprintf(content, sizeof(content), "%s\n", hex);
    return gc_write_file(path, content, strlen(content));
}

/* ------------------------------------------------------------------ */
/* diff                                                               */
/* ------------------------------------------------------------------ */

static int read_blob_text(git_repo *r, const uint8_t blob[20], gc_buf *out) {
    gc_object obj;
    if (gc_object_read(r, blob, &obj) != 0) return -1;
    gc_buf_append(out, obj.body.data, obj.body.len);
    gc_object_free(&obj);
    return 0;
}

int gc_repo_diff(git_repo *r, const char *rel, int staged, gc_buf *out) {
    gc_buf old_text, new_text;
    gc_buf_init(&old_text);
    gc_buf_init(&new_text);

    if (staged) {
        uint8_t head[20], tree[20], blob[20];
        char mode[8], type[8];
        if (gc_head_sha(r, head) == 0 && commit_tree(r, head, tree) == 0) {
            if (gc_tree_lookup(r, tree, rel, blob, mode, type) == 0) {
                read_blob_text(r, blob, &old_text);
            }
        }
        gc_index idx;
        if (gc_index_load(r, &idx) == 0) {
            int pos = gc_index_find(&idx, rel);
            if (pos >= 0) read_blob_text(r, idx.items[pos].sha, &new_text);
            gc_index_free(&idx);
        }
    } else {
        gc_index idx;
        if (gc_index_load(r, &idx) == 0) {
            int pos = gc_index_find(&idx, rel);
            if (pos >= 0) read_blob_text(r, idx.items[pos].sha, &old_text);
            gc_index_free(&idx);
        }
        char full[4096];
        repo_path(r, full, sizeof(full), rel);
        gc_read_file(full, &new_text);
    }

    gc_diff_text((const char *) old_text.data, old_text.len,
                 (const char *) new_text.data, new_text.len, rel, out);

    gc_buf_free(&old_text);
    gc_buf_free(&new_text);
    return 0;
}

/* ------------------------------------------------------------------ */
/* 文件读写                                                           */
/* ------------------------------------------------------------------ */

int gc_repo_read_file(git_repo *r, const char *rev, const char *rel, gc_buf *out) {
    uint8_t commit[20];
    if (gc_repo_resolve(r, rev, commit) != 0) return -1;
    uint8_t tree[20];
    if (commit_tree(r, commit, tree) != 0) return -1;

    uint8_t blob[20];
    char mode[8], type[8];
    if (gc_tree_lookup(r, tree, rel, blob, mode, type) != 0) {
        gc_set_error("文件不存在于该版本: %s", rel);
        return -1;
    }
    return read_blob_text(r, blob, out);
}

int gc_repo_write_worktree_file(git_repo *r, const char *rel, const char *content, size_t len) {
    char full[4096];
    repo_path(r, full, sizeof(full), rel);
    char dir[4096];
    snprintf(dir, sizeof(dir), "%s", full);
    char *slash = strrchr(dir, '/');
    if (slash) {
        *slash = '\0';
        gc_mkdirs(dir);
    }
    return gc_write_file(full, content, len);
}

int gc_repo_list_worktree(git_repo *r, const char *subdir, gc_buf *out) {
    str_list files = {0};
    walk_worktree(r, subdir ? subdir : "", &files, 0);
    for (size_t i = 0; i < files.count; i++) {
        if (is_ignored(r, files.items[i])) {
            free(files.items[i]);
            continue;
        }
        char full[4096];
        repo_path(r, full, sizeof(full), files.items[i]);
        int64_t size = gc_file_size(full);
        gc_buf_append_str(out, "f\t");
        gc_buf_append_str(out, files.items[i]);
        gc_buf_printf(out, "\t%lld\n", (long long) size);
        free(files.items[i]);
    }
    free(files.items);
    return 0;
}

/* ------------------------------------------------------------------ */
/* tag / stash                                                        */
/* ------------------------------------------------------------------ */

int gc_repo_tag(git_repo *r, const char *name, const char *message, gc_buf *out) {
    uint8_t head[20];
    if (gc_head_sha(r, head) != 0) {
        gc_set_error("当前没有提交，无法打标签");
        return -1;
    }

    char ref[600];
    snprintf(ref, sizeof(ref), "refs/tags/%s", name);

    if (!message || !*message) {
        int rc = gc_ref_write(r, ref, head);
        if (rc == 0) {
            char hex[41];
            gc_hex(head, hex);
            gc_buf_printf(out, "%s\t%s\n", name, hex);
        }
        return rc;
    }

    /* 附注标签 */
    char hex[41];
    gc_hex(head, hex);
    char tz[8];
    tz_offset(tz, sizeof(tz));

    gc_buf raw;
    gc_buf_init(&raw);
    gc_buf_printf(&raw, "object %s\ntype commit\ntag %s\ntagger GitStudio <gitstudio@local> %lld %s\n\n%s\n",
                  hex, name, (long long) time(NULL), tz, message);
    uint8_t tag_sha[20];
    int rc = gc_object_write(r, GC_OBJ_TAG, raw.data, raw.len, tag_sha);
    gc_buf_free(&raw);
    if (rc != 0) return rc;

    rc = gc_ref_write(r, ref, tag_sha);
    if (rc == 0) {
        char tag_hex[41];
        gc_hex(tag_sha, tag_hex);
        gc_buf_printf(out, "%s\t%s\n", name, tag_hex);
    }
    return rc;
}

int gc_repo_stash(git_repo *r, const char *message, gc_buf *out) {
    gc_index idx;
    if (gc_index_load(r, &idx) != 0) return -1;

    /* 把工作区所有已跟踪文件同步进 index，保证快照完整 */
    for (uint32_t i = 0; i < idx.count; i++) {
        char full[4096];
        repo_path(r, full, sizeof(full), idx.items[i].path);
        int64_t size = gc_file_size(full);
        if (size >= 0) {
            uint8_t sha[20];
            if (gc_hash_file(r, full, sha) == 0) {
                memcpy(idx.items[i].sha, sha, 20);
                idx.items[i].size = (uint32_t) size;
            }
        }
    }

    uint8_t tree[20];
    if (build_tree_from_index(r, &idx, tree) != 0) {
        gc_index_free(&idx);
        return -1;
    }
    gc_index_free(&idx);

    uint8_t head[20];
    int has_head = gc_head_sha(r, head) == 0;
    char tz[8];
    tz_offset(tz, sizeof(tz));

    char tree_hex[41], head_hex[41];
    gc_hex(tree, tree_hex);

    gc_buf raw;
    gc_buf_init(&raw);
    gc_buf_printf(&raw, "tree %s\n", tree_hex);
    if (has_head) {
        gc_hex(head, head_hex);
        gc_buf_printf(&raw, "parent %s\n", head_hex);
    }
    gc_buf_printf(&raw, "author GitStudio <gitstudio@local> %lld %s\n", (long long) time(NULL), tz);
    gc_buf_printf(&raw, "committer GitStudio <gitstudio@local> %lld %s\n\n", (long long) time(NULL), tz);
    gc_buf_printf(&raw, "WIP: %s\n", (message && *message) ? message : "stash");

    uint8_t stash_sha[20];
    int rc = gc_object_write(r, GC_OBJ_COMMIT, raw.data, raw.len, stash_sha);
    gc_buf_free(&raw);
    if (rc != 0) return rc;

    rc = gc_ref_write(r, "refs/stash", stash_sha);
    if (rc == 0) {
        char hex[41];
        gc_hex(stash_sha, hex);
        gc_buf_printf(out, "{\"sha\":\"%s\",\"message\":\"%s\"}\n", hex,
                      (message && *message) ? message : "stash");
    }
    return rc;
}

int gc_repo_stash_pop(git_repo *r, gc_buf *out) {
    uint8_t stash_sha[20];
    if (gc_ref_read(r, "refs/stash", stash_sha) != 0) {
        gc_set_error("没有可恢复的 stash");
        return -1;
    }
    uint8_t tree[20];
    if (commit_tree(r, stash_sha, tree) != 0) return -1;

    gc_index idx;
    if (gc_index_load(r, &idx) != 0) return -1;

    int rc = checkout_tree(r, tree, "", &idx);
    if (rc == 0) {
        rc = gc_index_save(r, &idx);
        gc_ref_delete(r, "refs/stash");
        gc_buf_append_str(out, "{\"restored\":true}\n");
    }
    gc_index_free(&idx);
    return rc;
}
/* ------------------------------------------------------------------ */
/* 对象收集（用于打包推送）                                            */
/* ------------------------------------------------------------------ */

typedef struct {
    uint8_t (*items)[20];
    size_t count;
    size_t cap;
} sha_set;

static int sha_set_add(sha_set *set, const uint8_t sha[20]) {
    for (size_t i = 0; i < set->count; i++) {
        if (memcmp(set->items[i], sha, 20) == 0) return 0;
    }
    if (set->count == set->cap) {
        size_t cap = set->cap ? set->cap * 2 : 256;
        uint8_t (*grown)[20] = realloc(set->items, cap * 20);
        if (!grown) return -1;
        set->items = grown;
        set->cap = cap;
    }
    memcpy(set->items[set->count], sha, 20);
    set->count++;
    return 0;
}

static void collect_tree(git_repo *r, sha_set *set, const uint8_t tree_sha[20]) {
    if (set->count > 200000) return;
    for (size_t i = 0; i < set->count; i++) {
        if (memcmp(set->items[i], tree_sha, 20) == 0) return;
    }
    if (sha_set_add(set, tree_sha) != 0) return;

    gc_object obj;
    if (gc_object_read(r, tree_sha, &obj) != 0) return;
    if (obj.type != GC_OBJ_TREE) {
        gc_object_free(&obj);
        return;
    }
    gc_tree_entry *entries = NULL;
    size_t count = 0;
    if (gc_tree_parse(obj.body.data, obj.body.len, &entries, &count) == 0) {
        for (size_t i = 0; i < count; i++) {
            if (strcmp(entries[i].mode, "40000") == 0) {
                collect_tree(r, set, entries[i].sha);
            } else if (strcmp(entries[i].mode, "160000") != 0) {
                sha_set_add(set, entries[i].sha);
            }
        }
        gc_tree_free(entries);
    }
    gc_object_free(&obj);
}

int gc_collect_objects(git_repo *r, const uint8_t head[20], uint8_t **out, size_t *count) {
    sha_set set = {0};
    uint8_t cur[20];
    memcpy(cur, head, 20);

    while (set.count < 200000) {
        if (sha_set_add(&set, cur) != 0) break;

        commit_info info;
        if (read_commit(r, cur, &info) != 0) break;
        collect_tree(r, &set, info.tree);

        if (!info.has_parent) break;
        memcpy(cur, info.parent, 20);
    }

    *out = (uint8_t *) set.items;
    *count = set.count;
    return set.count ? 0 : -1;
}
