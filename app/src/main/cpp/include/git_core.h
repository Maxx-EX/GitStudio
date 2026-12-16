#ifndef GITSTUDIO_GIT_CORE_H
#define GITSTUDIO_GIT_CORE_H

/*
 * git_core —— 一个从零实现的轻量 Git 内核（C11）
 *
 * 覆盖能力：
 *   · 松散对象库读写（blob / tree / commit / tag）
 *   · index v2 读写
 *   · refs / HEAD 读写
 *   · tree 递归构建与路径查找
 *   · 行级 Myers/LCS 统一 diff
 *   · packfile 打包（写出）与解包（含 ofs-delta / ref-delta 还原）
 *   · git smart-http 协议族的 pkt-line 组包与解析
 *
 * 网络传输（TLS/HTTPS）由 Kotlin 侧 OkHttp 负责，
 * 本内核只负责协议字节流的组装与解析，这样既避开 JNI 里做 TLS，
 * 也保证 100% 可控。
 */

#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

/* ------------------------------------------------------------------ */
/* 基础                                                               */
/* ------------------------------------------------------------------ */

typedef struct {
    uint8_t *data;
    size_t len;
    size_t cap;
} gc_buf;

typedef struct {
    char root[1024];    /* 工作区根目录 */
    char gitdir[1100];  /* 通常为 root/.git */
} git_repo;

void gc_buf_init(gc_buf *b);
void gc_buf_free(gc_buf *b);
void gc_buf_reset(gc_buf *b);
int gc_buf_append(gc_buf *b, const void *p, size_t n);
int gc_buf_append_str(gc_buf *b, const char *s);
int gc_buf_printf(gc_buf *b, const char *fmt, ...);
/* 追加 JSON 字符串（自动转义 " \\ \n \t 和 <0x20） */
int gc_buf_append_json(gc_buf *b, const char *s);

void gc_hex(const uint8_t sha[20], char out[41]);
int gc_unhex(const char *hex, uint8_t out[20]);

char *gc_strdup(const char *s);
int gc_ends_with(const char *s, const char *suffix);
int gc_starts_with(const char *s, const char *prefix);
void gc_join_path(char *out, size_t cap, const char *a, const char *b);

int gc_read_file(const char *path, gc_buf *out);
int gc_write_file(const char *path, const void *data, size_t len);
int gc_mkdirs(const char *path);
int gc_file_exists(const char *path);
int gc_dir_exists(const char *path);
int64_t gc_file_size(const char *path);
int64_t gc_file_mtime(const char *path);
char *gc_strfmt(const char *fmt, ...);

int gc_inflate(const void *src, size_t src_len, gc_buf *out);
int gc_inflate_from(const void *src, size_t src_len, gc_buf *out, size_t *consumed);
int gc_deflate(const void *src, size_t src_len, gc_buf *out);

/* 全库共享的错误信息，成功时为 "" */
void gc_set_error(const char *fmt, ...);
const char *gc_last_error(void);
void gc_clear_error(void);

/* ------------------------------------------------------------------ */
/* SHA-1                                                              */
/* ------------------------------------------------------------------ */

typedef struct {
    uint32_t state[5];
    uint64_t bits;
    uint8_t buffer[64];
    size_t used;
} gc_sha1_ctx;

void gc_sha1_init(gc_sha1_ctx *ctx);
void gc_sha1_update(gc_sha1_ctx *ctx, const void *data, size_t len);
void gc_sha1_final(gc_sha1_ctx *ctx, uint8_t out[20]);
void gc_sha1(const void *data, size_t len, uint8_t out[20]);

/* ------------------------------------------------------------------ */
/* 对象库                                                             */
/* ------------------------------------------------------------------ */

enum {
    GC_OBJ_NONE = 0,
    GC_OBJ_COMMIT = 1,
    GC_OBJ_TREE = 2,
    GC_OBJ_BLOB = 3,
    GC_OBJ_TAG = 4
};

typedef struct {
    int type;
    gc_buf body;
} gc_object;

const char *gc_type_name(int type);
int gc_type_from_name(const char *name);

int gc_object_write(git_repo *r, int type, const void *data, size_t len, uint8_t out[20]);
int gc_object_read(git_repo *r, const uint8_t sha[20], gc_object *out);
int gc_object_exists(git_repo *r, const uint8_t sha[20]);
void gc_object_free(gc_object *o);

/* blob 内容哈希（不落盘） */
void gc_blob_hash(const void *data, size_t len, uint8_t out[20]);
int gc_hash_file(git_repo *r, const char *abs_path, uint8_t out[20]);

/* ------------------------------------------------------------------ */
/* tree                                                               */
/* ------------------------------------------------------------------ */

typedef struct {
    char mode[8];
    char name[256];
    uint8_t sha[20];
} gc_tree_entry;

int gc_tree_parse(const uint8_t *data, size_t len, gc_tree_entry **out, size_t *count);
void gc_tree_free(gc_tree_entry *entries);
int gc_tree_lookup(git_repo *r, const uint8_t tree[20], const char *path,
                   uint8_t out_sha[20], char out_mode[8], char out_type[8]);

/* ------------------------------------------------------------------ */
/* index v2                                                           */
/* ------------------------------------------------------------------ */

typedef struct {
    uint32_t mode;
    uint32_t size;
    uint32_t mtime;
    uint8_t sha[20];
    char path[512];
} gc_index_entry;

typedef struct {
    gc_index_entry *items;
    uint32_t count;
} gc_index;

int gc_index_load(git_repo *r, gc_index *idx);
int gc_index_save(git_repo *r, const gc_index *idx);
void gc_index_free(gc_index *idx);
int gc_index_find(const gc_index *idx, const char *path);
int gc_index_remove(gc_index *idx, const char *path);
int gc_index_upsert(gc_index *idx, const char *path, uint32_t mode, uint32_t size,
                    uint32_t mtime, const uint8_t sha[20]);
int gc_index_sorted(const gc_index *idx, const char *path); /* 插入位置 */

/* ------------------------------------------------------------------ */
/* refs                                                               */
/* ------------------------------------------------------------------ */

int gc_head_branch(git_repo *r, char *out, size_t cap);   /* refs/heads/main */
int gc_head_sha(git_repo *r, uint8_t out[20]);
int gc_ref_read(git_repo *r, const char *name, uint8_t out[20]);
int gc_ref_write(git_repo *r, const char *name, const uint8_t sha[20]);
int gc_ref_delete(git_repo *r, const char *name);
int gc_ref_list(git_repo *r, gc_buf *out, const char *prefix); /* "sha<TAB>name\n" */

/* ------------------------------------------------------------------ */
/* diff                                                               */
/* ------------------------------------------------------------------ */

void gc_diff_text(const char *old_text, size_t old_len,
                  const char *new_text, size_t new_len,
                  const char *path, gc_buf *out);

/* ------------------------------------------------------------------ */
/* packfile                                                           */
/* ------------------------------------------------------------------ */

int gc_pack_write(git_repo *r, const uint8_t *shas, size_t count, gc_buf *out);
int gc_pack_unpack(git_repo *r, const uint8_t *pack, size_t len);

/* ------------------------------------------------------------------ */
/* smart-http 协议                                                    */
/* ------------------------------------------------------------------ */

int gc_pkt_write(gc_buf *out, const void *data, size_t len);
int gc_pkt_flush(gc_buf *out);

int gc_protocol_parse_refs(const char *body, size_t len, gc_buf *out);
int gc_protocol_build_receive_pack(const uint8_t new_sha[20], const uint8_t *old_sha,
                                   const char *refname, const uint8_t *pack, size_t pack_len,
                                   gc_buf *out);
int gc_protocol_build_upload_pack(const uint8_t *wants, size_t want_count,
                                  const uint8_t *haves, size_t have_count, gc_buf *out);
int gc_protocol_parse_report(const char *body, size_t len, const char *refname, gc_buf *out);

/* ------------------------------------------------------------------ */
/* 推送链路（gc_transport.c）                                          */
/* ------------------------------------------------------------------ */

/* 取远端某个引用的 sha；refname 传 NULL 取默认分支。exists=0 表示远端还没有这个分支 */
int gc_push_ref_sha(const char *body, size_t len, const char *refname,
                    char out_hex[41], int *exists);
/* 组 receive-pack 请求，做参数校验 */
int gc_push_build(const uint8_t new_sha[20], const uint8_t *old_sha,
                  const char *refname, const uint8_t *pack, size_t pack_len,
                  gc_buf *out);
/* 推后确认：远端引用必须指向刚推的 sha */
int gc_push_confirm(const char *refs_body, size_t len, const char *refname,
                    const char *expect_hex);

/* ------------------------------------------------------------------ */
/* 仓库级操作（返回 0 成功，-1 失败并设置 gc_last_error）              */
/* ------------------------------------------------------------------ */

int gc_repo_init(const char *path);
int gc_repo_open(const char *path, git_repo *out);

int gc_repo_status(git_repo *r, gc_buf *out);
int gc_repo_log(git_repo *r, const char *rev, int limit, gc_buf *out);
int gc_repo_stage(git_repo *r, const char *rel);
int gc_repo_unstage(git_repo *r, const char *rel);
int gc_repo_discard(git_repo *r, const char *rel);
int gc_repo_commit(git_repo *r, const char *message, const char *author,
                   const char *email, int amend, uint8_t out_sha[20]);
int gc_repo_diff(git_repo *r, const char *rel, int staged, gc_buf *out);
int gc_repo_branches(git_repo *r, gc_buf *out);
int gc_repo_create_branch(git_repo *r, const char *name, const char *from);
int gc_repo_delete_branch(git_repo *r, const char *name);
int gc_repo_checkout(git_repo *r, const char *rev);
int gc_repo_tag(git_repo *r, const char *name, const char *message, gc_buf *out);
int gc_repo_file_history(git_repo *r, const char *rel, int limit, gc_buf *out);
int gc_repo_commit_count(git_repo *r);
int gc_repo_read_file(git_repo *r, const char *rev, const char *rel, gc_buf *out);
int gc_repo_write_worktree_file(git_repo *r, const char *rel, const char *content, size_t len);
int gc_repo_list_worktree(git_repo *r, const char *subdir, gc_buf *out);
int gc_repo_stash(git_repo *r, const char *message, gc_buf *out);
int gc_repo_stash_pop(git_repo *r, gc_buf *out);
/* 收集某个提交可达的全部对象（commit/tree/blob），用于打包推送 */
int gc_collect_objects(git_repo *r, const uint8_t head[20], uint8_t **out, size_t *count);
int gc_repo_resolve(git_repo *r, const char *rev, uint8_t out[20]);
int gc_repo_commit_parents(git_repo *r, const uint8_t sha[20], uint8_t out[20], int *has_parent);
int gc_repo_set_head_branch(git_repo *r, const char *branch);

#ifdef __cplusplus
}
#endif

#endif /* GITSTUDIO_GIT_CORE_H */