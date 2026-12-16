#include "git_core.h"

#include <jni.h>
#include <stdlib.h>
#include <string.h>

#define FN(name) Java_com_gitstudio_editor_core_NativeGit_##name

static char *to_cstr(JNIEnv *env, jstring s) {
    if (!s) return NULL;
    const char *utf = (*env)->GetStringUTFChars(env, s, NULL);
    if (!utf) return NULL;
    char *copy = gc_strdup(utf);
    (*env)->ReleaseStringUTFChars(env, s, utf);
    return copy;
}

static jstring to_jstring(JNIEnv *env, const char *s) {
    if (!s) return NULL;
    return (*env)->NewStringUTF(env, s);
}

static jbyteArray to_jbytes(JNIEnv *env, const void *data, size_t len) {
    jbyteArray arr = (*env)->NewByteArray(env, (jsize) len);
    if (!arr) return NULL;
    if (len) {
        (*env)->SetByteArrayRegion(env, arr, 0, (jsize) len, (const jbyte *) data);
    }
    return arr;
}

static int open_repo(const char *path, git_repo *repo) {
    gc_clear_error();
    if (!path || gc_repo_open(path, repo) != 0) {
        if (!gc_last_error()[0]) gc_set_error("仓库路径无效");
        return -1;
    }
    return 0;
}

JNIEXPORT jint JNICALL
FN(init)(JNIEnv *env, jobject thiz, jstring path) {
    (void) thiz;
    char *c_path = to_cstr(env, path);
    gc_clear_error();
    int rc = gc_repo_init(c_path);
    free(c_path);
    return rc;
}

JNIEXPORT jstring JNICALL
FN(lastError)(JNIEnv *env, jobject thiz) {
    (void) thiz;
    return to_jstring(env, gc_last_error());
}

JNIEXPORT jstring JNICALL
FN(status)(JNIEnv *env, jobject thiz, jstring repo_path) {
    (void) thiz;
    char *path = to_cstr(env, repo_path);
    git_repo repo;
    jstring result = NULL;
    if (open_repo(path, &repo) == 0) {
        gc_buf out;
        gc_buf_init(&out);
        if (gc_repo_status(&repo, &out) == 0) {
            result = to_jstring(env, (const char *) out.data);
        }
        gc_buf_free(&out);
    }
    free(path);
    return result;
}

JNIEXPORT jstring JNICALL
FN(log)(JNIEnv *env, jobject thiz, jstring repo_path, jstring rev, jint limit) {
    (void) thiz;
    char *path = to_cstr(env, repo_path);
    char *c_rev = to_cstr(env, rev);
    git_repo repo;
    jstring result = NULL;
    if (open_repo(path, &repo) == 0) {
        gc_buf out;
        gc_buf_init(&out);
        if (gc_repo_log(&repo, c_rev ? c_rev : "HEAD", limit, &out) == 0) {
            result = to_jstring(env, (const char *) out.data);
        }
        gc_buf_free(&out);
    }
    free(path);
    free(c_rev);
    return result;
}

JNIEXPORT jint JNICALL
FN(stage)(JNIEnv *env, jobject thiz, jstring repo_path, jstring file) {
    (void) thiz;
    char *path = to_cstr(env, repo_path);
    char *rel = to_cstr(env, file);
    git_repo repo;
    int rc = -1;
    if (open_repo(path, &repo) == 0) rc = gc_repo_stage(&repo, rel);
    free(path);
    free(rel);
    return rc;
}

JNIEXPORT jint JNICALL
FN(unstage)(JNIEnv *env, jobject thiz, jstring repo_path, jstring file) {
    (void) thiz;
    char *path = to_cstr(env, repo_path);
    char *rel = to_cstr(env, file);
    git_repo repo;
    int rc = -1;
    if (open_repo(path, &repo) == 0) rc = gc_repo_unstage(&repo, rel);
    free(path);
    free(rel);
    return rc;
}

JNIEXPORT jint JNICALL
FN(discard)(JNIEnv *env, jobject thiz, jstring repo_path, jstring file) {
    (void) thiz;
    char *path = to_cstr(env, repo_path);
    char *rel = to_cstr(env, file);
    git_repo repo;
    int rc = -1;
    if (open_repo(path, &repo) == 0) rc = gc_repo_discard(&repo, rel);
    free(path);
    free(rel);
    return rc;
}

JNIEXPORT jstring JNICALL
FN(commit)(JNIEnv *env, jobject thiz, jstring repo_path, jstring message,
           jstring author, jstring email, jboolean amend) {
    (void) thiz;
    char *path = to_cstr(env, repo_path);
    char *msg = to_cstr(env, message);
    char *name = to_cstr(env, author);
    char *mail = to_cstr(env, email);
    git_repo repo;
    jstring result = NULL;
    if (open_repo(path, &repo) == 0) {
        uint8_t sha[20];
        if (gc_repo_commit(&repo, msg, name, mail, amend ? 1 : 0, sha) == 0) {
            char hex[41];
            gc_hex(sha, hex);
            result = to_jstring(env, hex);
        }
    }
    free(path);
    free(msg);
    free(name);
    free(mail);
    return result;
}

JNIEXPORT jstring JNICALL
FN(diff)(JNIEnv *env, jobject thiz, jstring repo_path, jstring file, jboolean staged) {
    (void) thiz;
    char *path = to_cstr(env, repo_path);
    char *rel = to_cstr(env, file);
    git_repo repo;
    jstring result = NULL;
    if (open_repo(path, &repo) == 0) {
        gc_buf out;
        gc_buf_init(&out);
        if (gc_repo_diff(&repo, rel, staged ? 1 : 0, &out) == 0) {
            result = to_jstring(env, (const char *) out.data);
        }
        gc_buf_free(&out);
    }
    free(path);
    free(rel);
    return result;
}

JNIEXPORT jstring JNICALL
FN(branches)(JNIEnv *env, jobject thiz, jstring repo_path) {
    (void) thiz;
    char *path = to_cstr(env, repo_path);
    git_repo repo;
    jstring result = NULL;
    if (open_repo(path, &repo) == 0) {
        gc_buf out;
        gc_buf_init(&out);
        if (gc_repo_branches(&repo, &out) == 0) {
            result = to_jstring(env, (const char *) out.data);
        }
        gc_buf_free(&out);
    }
    free(path);
    return result;
}

JNIEXPORT jint JNICALL
FN(createBranch)(JNIEnv *env, jobject thiz, jstring repo_path, jstring name, jstring from) {
    (void) thiz;
    char *path = to_cstr(env, repo_path);
    char *c_name = to_cstr(env, name);
    char *c_from = to_cstr(env, from);
    git_repo repo;
    int rc = -1;
    if (open_repo(path, &repo) == 0) rc = gc_repo_create_branch(&repo, c_name, c_from);
    free(path);
    free(c_name);
    free(c_from);
    return rc;
}

JNIEXPORT jint JNICALL
FN(deleteBranch)(JNIEnv *env, jobject thiz, jstring repo_path, jstring name) {
    (void) thiz;
    char *path = to_cstr(env, repo_path);
    char *c_name = to_cstr(env, name);
    git_repo repo;
    int rc = -1;
    if (open_repo(path, &repo) == 0) rc = gc_repo_delete_branch(&repo, c_name);
    free(path);
    free(c_name);
    return rc;
}

JNIEXPORT jint JNICALL
FN(checkout)(JNIEnv *env, jobject thiz, jstring repo_path, jstring rev) {
    (void) thiz;
    char *path = to_cstr(env, repo_path);
    char *c_rev = to_cstr(env, rev);
    git_repo repo;
    int rc = -1;
    if (open_repo(path, &repo) == 0) rc = gc_repo_checkout(&repo, c_rev);
    free(path);
    free(c_rev);
    return rc;
}

JNIEXPORT jstring JNICALL
FN(head)(JNIEnv *env, jobject thiz, jstring repo_path) {
    (void) thiz;
    char *path = to_cstr(env, repo_path);
    git_repo repo;
    jstring result = NULL;
    if (open_repo(path, &repo) == 0) {
        uint8_t sha[20];
        if (gc_head_sha(&repo, sha) == 0) {
            char hex[41];
            gc_hex(sha, hex);
            result = to_jstring(env, hex);
        }
        char branch[600];
        if (gc_head_branch(&repo, branch, sizeof(branch)) == 0) {
            /* 由 Kotlin 侧通过 branches() 获取更完整信息 */
        }
    }
    free(path);
    return result;
}

JNIEXPORT jstring JNICALL
FN(resolve)(JNIEnv *env, jobject thiz, jstring repo_path, jstring rev) {
    (void) thiz;
    char *path = to_cstr(env, repo_path);
    char *c_rev = to_cstr(env, rev);
    git_repo repo;
    jstring result = NULL;
    if (open_repo(path, &repo) == 0) {
        uint8_t sha[20];
        if (gc_repo_resolve(&repo, c_rev, sha) == 0) {
            char hex[41];
            gc_hex(sha, hex);
            result = to_jstring(env, hex);
        }
    }
    free(path);
    free(c_rev);
    return result;
}

JNIEXPORT jstring JNICALL
FN(readFile)(JNIEnv *env, jobject thiz, jstring repo_path, jstring rev, jstring file) {
    (void) thiz;
    char *path = to_cstr(env, repo_path);
    char *c_rev = to_cstr(env, rev);
    char *rel = to_cstr(env, file);
    git_repo repo;
    jstring result = NULL;
    if (open_repo(path, &repo) == 0) {
        gc_buf out;
        gc_buf_init(&out);
        if (gc_repo_read_file(&repo, c_rev ? c_rev : "HEAD", rel, &out) == 0) {
            result = (*env)->NewStringUTF(env, (const char *) (out.data ? out.data : (uint8_t *) ""));
        }
        gc_buf_free(&out);
    }
    free(path);
    free(c_rev);
    free(rel);
    return result;
}

JNIEXPORT jint JNICALL
FN(writeFile)(JNIEnv *env, jobject thiz, jstring repo_path, jstring file, jstring content) {
    (void) thiz;
    char *path = to_cstr(env, repo_path);
    char *rel = to_cstr(env, file);
    char *text = to_cstr(env, content);
    git_repo repo;
    int rc = -1;
    /* 转换失败时不能继续：否则会以 len=0 把原文件截成空文件 */
    if (!path || !rel || !text) {
        free(path); free(rel); free(text);
        return -1;
    }
    if (open_repo(path, &repo) == 0) {
        rc = gc_repo_write_worktree_file(&repo, rel, text, text ? strlen(text) : 0);
    }
    free(path);
    free(rel);
    free(text);
    return rc;
}

JNIEXPORT jstring JNICALL
FN(listFiles)(JNIEnv *env, jobject thiz, jstring repo_path, jstring subdir) {
    (void) thiz;
    char *path = to_cstr(env, repo_path);
    char *sub = to_cstr(env, subdir);
    git_repo repo;
    jstring result = NULL;
    if (open_repo(path, &repo) == 0) {
        gc_buf out;
        gc_buf_init(&out);
        if (gc_repo_list_worktree(&repo, sub, &out) == 0) {
            result = to_jstring(env, (const char *) out.data);
        }
        gc_buf_free(&out);
    }
    free(path);
    free(sub);
    return result;
}

JNIEXPORT jstring JNICALL
FN(fileHistory)(JNIEnv *env, jobject thiz, jstring repo_path, jstring file, jint limit) {
    (void) thiz;
    char *path = to_cstr(env, repo_path);
    char *rel = to_cstr(env, file);
    git_repo repo;
    jstring result = NULL;
    if (open_repo(path, &repo) == 0) {
        gc_buf out;
        gc_buf_init(&out);
        if (gc_repo_file_history(&repo, rel, limit, &out) == 0) {
            result = to_jstring(env, (const char *) out.data);
        }
        gc_buf_free(&out);
    }
    free(path);
    free(rel);
    return result;
}

JNIEXPORT jstring JNICALL
FN(tag)(JNIEnv *env, jobject thiz, jstring repo_path, jstring name, jstring message) {
    (void) thiz;
    char *path = to_cstr(env, repo_path);
    char *c_name = to_cstr(env, name);
    char *msg = to_cstr(env, message);
    git_repo repo;
    jstring result = NULL;
    if (open_repo(path, &repo) == 0) {
        gc_buf out;
        gc_buf_init(&out);
        if (gc_repo_tag(&repo, c_name, msg, &out) == 0) {
            result = to_jstring(env, (const char *) out.data);
        }
        gc_buf_free(&out);
    }
    free(path);
    free(c_name);
    free(msg);
    return result;
}

JNIEXPORT jstring JNICALL
FN(stash)(JNIEnv *env, jobject thiz, jstring repo_path, jstring message) {
    (void) thiz;
    char *path = to_cstr(env, repo_path);
    char *msg = to_cstr(env, message);
    git_repo repo;
    jstring result = NULL;
    if (open_repo(path, &repo) == 0) {
        gc_buf out;
        gc_buf_init(&out);
        if (gc_repo_stash(&repo, msg, &out) == 0) {
            result = to_jstring(env, (const char *) out.data);
        }
        gc_buf_free(&out);
    }
    free(path);
    free(msg);
    return result;
}

JNIEXPORT jstring JNICALL
FN(stashPop)(JNIEnv *env, jobject thiz, jstring repo_path) {
    (void) thiz;
    char *path = to_cstr(env, repo_path);
    git_repo repo;
    jstring result = NULL;
    if (open_repo(path, &repo) == 0) {
        gc_buf out;
        gc_buf_init(&out);
        if (gc_repo_stash_pop(&repo, &out) == 0) {
            result = to_jstring(env, (const char *) out.data);
        }
        gc_buf_free(&out);
    }
    free(path);
    return result;
}

JNIEXPORT jint JNICALL
FN(commitCount)(JNIEnv *env, jobject thiz, jstring repo_path) {
    (void) thiz;
    char *path = to_cstr(env, repo_path);
    git_repo repo;
    int count = 0;
    if (open_repo(path, &repo) == 0) count = gc_repo_commit_count(&repo);
    free(path);
    return count;
}

/* ------------------------------------------------------------------ */
/* 网络协议                                                           */
/* ------------------------------------------------------------------ */

JNIEXPORT jbyteArray JNICALL
FN(buildPushRequest)(JNIEnv *env, jobject thiz, jstring repo_path, jstring local_rev,
                     jstring remote_sha_hex, jstring ref_name) {
    (void) thiz;
    char *path = to_cstr(env, repo_path);
    char *rev = to_cstr(env, local_rev);
    char *remote_hex = to_cstr(env, remote_sha_hex);
    char *ref = to_cstr(env, ref_name);

    jbyteArray result = NULL;
    git_repo repo;
    if (open_repo(path, &repo) == 0) {
        uint8_t head[20];
        if (gc_repo_resolve(&repo, rev ? rev : "HEAD", head) == 0) {
            uint8_t *objects = NULL;
            size_t object_count = 0;
            if (gc_collect_objects(&repo, head, &objects, &object_count) == 0) {
                gc_buf pack;
                gc_buf_init(&pack);
                if (gc_pack_write(&repo, objects, object_count, &pack) == 0) {
                    uint8_t old_sha[20];
                    const uint8_t *old_ptr = NULL;
                    if (remote_hex && gc_unhex(remote_hex, old_sha) == 0) old_ptr = old_sha;

                    gc_buf request;
                    gc_buf_init(&request);
                    if (gc_push_build(head, old_ptr, ref, pack.data, pack.len, &request) == 0) {
                        result = to_jbytes(env, request.data, request.len);
                    }
                    gc_buf_free(&request);
                }
                gc_buf_free(&pack);
                free(objects);
            }
        }
    }
    free(path);
    free(rev);
    free(remote_hex);
    free(ref);
    return result;
}

JNIEXPORT jbyteArray JNICALL
FN(buildFetchRequest)(JNIEnv *env, jobject thiz, jstring want_hex, jstring have_hex) {
    (void) thiz;
    char *want = to_cstr(env, want_hex);
    char *have = to_cstr(env, have_hex);

    jbyteArray result = NULL;
    uint8_t wants[20], haves[20];
    if (want && gc_unhex(want, wants) == 0) {
        gc_buf out;
        gc_buf_init(&out);
        int have_ok = have && gc_unhex(have, haves) == 0;
        gc_protocol_build_upload_pack(wants, 1, haves, have_ok ? 1 : 0, &out);
        result = to_jbytes(env, out.data, out.len);
        gc_buf_free(&out);
    }
    free(want);
    free(have);
    return result;
}

/* 从 info/refs 里取某个引用的 sha：返回 hex，远端没有这个引用返回空串 */
JNIEXPORT jstring JNICALL
FN(refSha)(JNIEnv *env, jobject thiz, jbyteArray body, jstring refname) {
    (void) thiz;
    jsize len = (*env)->GetArrayLength(env, body);
    jbyte *data = (*env)->GetByteArrayElements(env, body, NULL);
    char *ref = to_cstr(env, refname);
    char sha[41];
    int exists = 0;
    gc_clear_error();
    gc_push_ref_sha((const char *) data, (size_t) len, ref, sha, &exists);
    if (!exists) sha[0] = '\0';
    (*env)->ReleaseByteArrayElements(env, body, data, JNI_ABORT);
    free(ref);
    return to_jstring(env, sha);
}

/* 推后确认：返回空串表示对得上，否则返回原因 */
JNIEXPORT jstring JNICALL
FN(confirmPush)(JNIEnv *env, jobject thiz, jbyteArray body, jstring refname, jstring expect) {
    (void) thiz;
    jsize len = (*env)->GetArrayLength(env, body);
    jbyte *data = (*env)->GetByteArrayElements(env, body, NULL);
    char *ref = to_cstr(env, refname);
    char *want = to_cstr(env, expect);
    gc_clear_error();
    int rc = gc_push_confirm((const char *) data, (size_t) len, ref, want);
    jstring result = to_jstring(env, rc == 0 ? "" : gc_last_error());
    (*env)->ReleaseByteArrayElements(env, body, data, JNI_ABORT);
    free(ref);
    free(want);
    return result;
}

JNIEXPORT jstring JNICALL
FN(parseRefs)(JNIEnv *env, jobject thiz, jbyteArray body) {
    (void) thiz;
    jsize len = (*env)->GetArrayLength(env, body);
    jbyte *data = (*env)->GetByteArrayElements(env, body, NULL);
    gc_buf out;
    gc_buf_init(&out);
    gc_protocol_parse_refs((const char *) data, (size_t) len, &out);
    (*env)->ReleaseByteArrayElements(env, body, data, JNI_ABORT);
    jstring result = to_jstring(env, (const char *) (out.data ? out.data : (uint8_t *) ""));
    gc_buf_free(&out);
    return result;
}

JNIEXPORT jstring JNICALL
FN(parseReport)(JNIEnv *env, jobject thiz, jbyteArray body, jstring refname) {
    (void) thiz;
    jsize len = (*env)->GetArrayLength(env, body);
    jbyte *data = (*env)->GetByteArrayElements(env, body, NULL);
    char *ref = to_cstr(env, refname);
    gc_buf out;
    gc_buf_init(&out);
    if (len <= 0) {
        gc_buf_append_str(&out, "服务端返回空响应，推送没有生效（检查地址与 Token 权限）");
    } else {
        int rc = gc_protocol_parse_report((const char *) data, (size_t) len, ref, &out);
        if (rc != 0 && out.len == 0) {
            gc_buf_append_str(&out, "服务端拒绝了本次推送");
        }
    }
    (*env)->ReleaseByteArrayElements(env, body, data, JNI_ABORT);
    free(ref);
    jstring result = to_jstring(env, (const char *) (out.data ? out.data : (uint8_t *) ""));
    gc_buf_free(&out);
    return result;
}

JNIEXPORT jint JNICALL
FN(unpackPack)(JNIEnv *env, jobject thiz, jstring repo_path, jbyteArray pack) {
    (void) thiz;
    char *path = to_cstr(env, repo_path);
    jsize len = (*env)->GetArrayLength(env, pack);
    jbyte *data = (*env)->GetByteArrayElements(env, pack, NULL);

    git_repo repo;
    int rc = -1;
    if (open_repo(path, &repo) == 0) {
        rc = gc_pack_unpack(&repo, (const uint8_t *) data, (size_t) len);
    }
    (*env)->ReleaseByteArrayElements(env, pack, data, JNI_ABORT);
    free(path);
    return rc;
}
JNIEXPORT jint JNICALL
FN(writeRef)(JNIEnv *env, jobject thiz, jstring repo_path, jstring name, jstring sha_hex) {
    (void) thiz;
    char *path = to_cstr(env, repo_path);
    char *c_name = to_cstr(env, name);
    char *hex = to_cstr(env, sha_hex);

    git_repo repo;
    int rc = -1;
    if (open_repo(path, &repo) == 0 && c_name && hex) {
        uint8_t sha[20];
        if (gc_unhex(hex, sha) == 0) {
            rc = gc_ref_write(&repo, c_name, sha);
        } else {
            gc_set_error("非法的提交哈希");
        }
    }
    free(path);
    free(c_name);
    free(hex);
    return rc;
}
