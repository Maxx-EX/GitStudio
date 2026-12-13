#include "git_core.h"

#include <stdio.h>
#include <stdlib.h>
#include <string.h>

/*
 * git smart-http 的报文层。
 * 只做 pkt-line 组装/拆解，TLS 与 HTTP 头由 Kotlin(OkHttp) 负责。
 * 这样 C 侧不依赖 OpenSSL，APK 体积和兼容性都更可控。
 */

static const char *HEX = "0123456789abcdef";

int gc_pkt_write(gc_buf *out, const void *data, size_t len) {
    size_t offset = 0;
    while (offset < len) {
        size_t chunk = len - offset;
        if (chunk > 65516) chunk = 65516;
        size_t total = chunk + 4;
        char head[5];
        head[0] = HEX[(total >> 12) & 0xF];
        head[1] = HEX[(total >> 8) & 0xF];
        head[2] = HEX[(total >> 4) & 0xF];
        head[3] = HEX[total & 0xF];
        head[4] = '\0';
        gc_buf_append(out, head, 4);
        gc_buf_append(out, (const uint8_t *) data + offset, chunk);
        offset += chunk;
    }
    return 0;
}

int gc_pkt_flush(gc_buf *out) {
    return gc_buf_append(out, "0000", 4);
}

/* 读取一个 pkt-line，返回内容长度（-1 表示 flush/结束） */
static int pkt_read(const char *body, size_t len, size_t *pos, const char **out, size_t *out_len) {
    if (*pos + 4 > len) return -1;
    char head[5] = {body[*pos], body[*pos + 1], body[*pos + 2], body[*pos + 3], 0};
    char *end = NULL;
    long plen = strtol(head, &end, 16);
    if (end == head || plen < 0) return -1;

    if (plen == 0) { /* flush */
        *pos += 4;
        return 0;
    }
    if (plen < 4 || *pos + (size_t) plen > len) return -1;
    *out = body + *pos + 4;
    *out_len = (size_t) plen - 4;
    *pos += (size_t) plen;
    return 1;
}

static int is_hex40(const char *s) {
    for (int i = 0; i < 40; i++) {
        char c = s[i];
        int ok = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
        if (!ok) return 0;
    }
    return 1;
}

int gc_protocol_parse_refs(const char *body, size_t len, gc_buf *out) {
    size_t pos = 0;
    while (pos + 4 <= len) {
        const char *line = NULL;
        size_t line_len = 0;
        int rc = pkt_read(body, len, &pos, &line, &line_len);
        if (rc < 1) {
            if (rc == 0) continue;
            break;
        }
        if (line_len >= 41 && is_hex40(line) && line[40] == ' ') {
            char sha[41];
            memcpy(sha, line, 40);
            sha[40] = '\0';

            size_t name_start = 41;
            size_t name_end = name_start;
            while (name_end < line_len && line[name_end] != '\0' && line[name_end] != '\n') name_end++;
            if (name_end > name_start) {
                gc_buf_append(out, sha, 40);
                gc_buf_append(out, "\t", 1);
                gc_buf_append(out, line + name_start, name_end - name_start);
                gc_buf_append(out, "\n", 1);
            }
        }
        /* 跳过 "# service=..." 之类的服务声明 */
    }
    return 0;
}

int gc_protocol_build_receive_pack(const uint8_t new_sha[20], const uint8_t *old_sha,
                                   const char *refname, const uint8_t *pack, size_t pack_len,
                                   gc_buf *out) {
    static const uint8_t zero[20] = {0};
    const uint8_t *base = old_sha ? old_sha : zero;

    char old_hex[41], new_hex[41];
    gc_hex(base, old_hex);
    gc_hex(new_sha, new_hex);

    gc_buf line;
    gc_buf_init(&line);
    gc_buf_printf(&line, "%s %s %s", old_hex, new_hex, refname);
    gc_buf_append(&line, "\0", 1);
    gc_buf_append_str(&line, "report-status agent=gitstudio/0.1\n");

    gc_pkt_write(out, line.data, line.len);
    gc_buf_free(&line);
    gc_pkt_flush(out);
    if (pack && pack_len) {
        gc_buf_append(out, pack, pack_len);
    }
    return 0;
}

int gc_protocol_build_upload_pack(const uint8_t *wants, size_t want_count,
                                  const uint8_t *haves, size_t have_count, gc_buf *out) {
    for (size_t i = 0; i < want_count; i++) {
        char hex[41];
        gc_hex(wants + i * 20, hex);
        char line[160];
        if (i == 0) {
            snprintf(line, sizeof(line),
                     "want %s multi_ack_detailed ofs-delta agent=gitstudio/0.1\n",
                     hex);
        } else {
            snprintf(line, sizeof(line), "want %s\n", hex);
        }
        gc_pkt_write(out, line, strlen(line));
    }
    gc_pkt_flush(out);

    for (size_t i = 0; i < have_count; i++) {
        char hex[41];
        gc_hex(haves + i * 20, hex);
        char line[80];
        snprintf(line, sizeof(line), "have %s\n", hex);
        gc_pkt_write(out, line, strlen(line));
    }
    gc_pkt_write(out, "done\n", 5);
    return 0;
}

int gc_protocol_parse_report(const char *body, size_t len, gc_buf *out) {
    size_t pos = 0;
    int failures = 0;
    while (pos + 4 <= len) {
        const char *line = NULL;
        size_t line_len = 0;
        int rc = pkt_read(body, len, &pos, &line, &line_len);
        if (rc < 1) {
            if (rc == 0) continue;
            break;
        }
        /* side-band: 首字节为通道号 */
        if ((unsigned char) line[0] == 1 || (unsigned char) line[0] == 2) {
            if ((unsigned char) line[0] == 2) {
                gc_buf_append(out, line + 1, line_len - 1);
                failures = 1;
            }
            continue;
        }
        if (line_len > 7 && memcmp(line, "unpack ", 7) == 0) {
            if (line_len < 10 || memcmp(line + 7, "ok", 2) != 0) {
                gc_buf_append_str(out, "解包失败: ");
                gc_buf_append(out, line + 7, line_len - 7);
                failures = 1;
            }
            continue;
        }
        if (line_len > 3 && memcmp(line, "ng ", 3) == 0) {
            gc_buf_append_str(out, "拒绝: ");
            gc_buf_append(out, line + 3, line_len - 3);
            failures = 1;
            continue;
        }
    }
    if (!failures) {
        gc_buf_reset(out);
    }
    return failures ? -1 : 0;
}