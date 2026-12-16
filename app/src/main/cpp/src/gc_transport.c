#include "git_core.h"

#include <stdlib.h>
#include <string.h>

/*
 * gc_transport —— 推送链路的底层实现（重写版）
 *
 * 旧实现的问题：
 *   1. 只检查"有没有读到失败行"，服务端回一坨空 body 也当成功；
 *   2. 不区分 ref 名字，服务端对别的 ref 报 ok 也算通过；
 *   3. 建包前不校验 pack 是否为空、ref 是否合法；
 *   4. 推完不确认远端引用到底有没有变。
 *
 * 新实现把一次推送拆成四步，任何一步不满足都返回 -1 并写 gc_last_error：
 *   build  → 组包（校验 ref/新旧 sha/pack）
 *   report → 解析 report-status（必须 unpack ok + ok <ref>）
 *   refsha → 从 info/refs 里取某个引用的 sha（用于推前对齐、推后确认）
 *   confirm→ 比对"远端现在指向的 sha"和"本地刚推上去的 sha"
 */

/* 读一个 pkt-line：返回 1=有数据，0=flush，-1=结束/损坏 */
static int tp_pkt(const char *body, size_t len, size_t *pos,
                  const char **out, size_t *out_len) {
    if (*pos + 4 > len) return -1;
    unsigned v = 0;
    for (int i = 0; i < 4; i++) {
        char c = body[*pos + i];
        unsigned d;
        if (c >= '0' && c <= '9') d = (unsigned) (c - '0');
        else if (c >= 'a' && c <= 'f') d = (unsigned) (c - 'a' + 10);
        else if (c >= 'A' && c <= 'F') d = (unsigned) (c - 'A' + 10);
        else return -1;
        v = (v << 4) | d;
    }
    if (v == 0) {
        *pos += 4;
        return 0;
    }
    if (v < 4 || *pos + v > len) return -1;
    *out = body + *pos + 4;
    *out_len = v - 4;
    *pos += v;
    return 1;
}

static int is_zero_sha(const uint8_t sha[20]) {
    for (int i = 0; i < 20; i++) if (sha[i]) return 0;
    return 1;
}

/*
 * 从 info/refs 响应里取某个引用的 sha。
 *   refname = NULL 或 "" 时取第一个非 symref 的引用（通常是默认分支）
 *   exists  → 0 表示远端没有这个引用（新建分支），1 表示有
 */
int gc_push_ref_sha(const char *body, size_t len, const char *refname,
                    char out_hex[41], int *exists) {
    if (out_hex) out_hex[0] = '\0';
    if (exists) *exists = 0;
    if (!body || len == 0) {
        gc_set_error("远端 info/refs 为空");
        return -1;
    }

    size_t pos = 0;
    int first_ref = 1;
    char symref_target[256];
    symref_target[0] = '\0';

    while (pos + 4 <= len) {
        const char *line = NULL;
        size_t n = 0;
        int rc = tp_pkt(body, len, &pos, &line, &n);
        if (rc < 1) {
            if (rc == 0) continue;
            break;
        }
        if (n < 45) continue;              /* sha(40) + 空格 + 名字 */
        if (line[40] != ' ') continue;
        if (line[0] == '#') continue;      /* "# service=..." */

        char sha[41];
        memcpy(sha, line, 40);
        sha[40] = '\0';

        const char *name = line + 41;
        size_t name_len = n - 41;
        /* 首个引用后面会跟 NUL + capabilities，名字要截到 NUL 为止 */
        for (size_t i = 0; i < name_len; i++) {
            if (name[i] == '\0') { name_len = i; break; }
        }

        if (first_ref) {
            /* 从 capabilities 里找 symref=HEAD:refs/heads/xxx */
            for (size_t i = name_len; i + 8 < n; i++) {
                if (memcmp(line + 41 + i, "symref=", 7) == 0) {
                    size_t j = 0;
                    i += 7;
                    while (i < n && line[41 + i] != ' ' && j + 1 < sizeof(symref_target)) {
                        symref_target[j++] = line[41 + i++];
                    }
                    symref_target[j] = '\0';
                    break;
                }
            }
            first_ref = 0;
        }

        int match;
        if (refname && refname[0]) {
            match = (name_len == strlen(refname) && memcmp(name, refname, name_len) == 0);
        } else {
            /* 没指定就用 HEAD 的目标分支，再退化到第一个引用 */
            if (symref_target[0]) {
                match = (name_len == strlen(symref_target) &&
                         memcmp(name, symref_target, name_len) == 0);
            } else {
                match = 1;
            }
        }
        if (match) {
            if (out_hex) memcpy(out_hex, sha, 41);
            if (exists) *exists = 1;
            return 0;
        }
    }

    /* 没找到：远端是空仓库，或者确实没有这个分支 */
    return 0;
}

/*
 * 组装 receive-pack 请求。
 * 校验：ref 必须以 refs/ 开头、pack 不能为空、new sha 不能全 0。
 */
int gc_push_build(const uint8_t new_sha[20], const uint8_t *old_sha,
                  const char *refname, const uint8_t *pack, size_t pack_len,
                  gc_buf *out) {
    if (!refname || strncmp(refname, "refs/", 5) != 0) {
        gc_set_error("引用名不合法：%s", refname ? refname : "(null)");
        return -1;
    }
    if (is_zero_sha(new_sha)) {
        gc_set_error("本地提交为空，没法推送");
        return -1;
    }
    if (!pack || pack_len < 12) {
        gc_set_error("打包结果为空，推送中止");
        return -1;
    }
    return gc_protocol_build_receive_pack(new_sha, old_sha, refname, pack, pack_len, out);
}

/*
 * 推后确认：远端这个引用现在指向的 sha，必须等于刚推上去的 sha。
 * 返回 0=一致，-1=不一致（或读不到），错误信息写进 gc_last_error。
 */
int gc_push_confirm(const char *refs_body, size_t len, const char *refname,
                    const char *expect_hex) {
    char sha[41];
    int exists = 0;
    if (gc_push_ref_sha(refs_body, len, refname, sha, &exists) != 0) {
        return -1;
    }
    if (!exists || sha[0] == '\0') {
        gc_set_error("远端还没有 %s，推送可能没有生效", refname);
        return -1;
    }
    if (expect_hex && expect_hex[0] &&
        strncmp(sha, expect_hex, 40) != 0) {
        gc_set_error("远端 %s 现在指向 %.7s，不是刚推的 %.7s",
                     refname, sha, expect_hex);
        return -1;
    }
    return 0;
}