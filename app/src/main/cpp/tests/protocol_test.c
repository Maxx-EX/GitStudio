#include "git_core.h"

#include <stdio.h>
#include <stdlib.h>
#include <string.h>

static void check(int cond, const char *what) {
    printf("%s %s\n", cond ? "[ok]  " : "[FAIL]", what);
    if (!cond) exit(1);
}

int main(void) {
    /* 1. 模拟服务端引用广告 */
    gc_buf adv;
    gc_buf_init(&adv);
    gc_pkt_write(&adv, "# service=git-receive-pack\n", 27);
    gc_pkt_flush(&adv);

    char ref_line[256];
    const char *sha = "d24d972d8b3041aa121f69977500c2c84c2f545b";
    snprintf(ref_line, sizeof(ref_line), "%s refs/heads/main%creport-status\n", sha, '\0');
    size_t ref_len = strlen(sha) + 1 + strlen("refs/heads/main") + 1 + strlen("report-status") + 1;
    gc_pkt_write(&adv, ref_line, ref_len);

    gc_buf parsed;
    gc_buf_init(&parsed);
    check(gc_protocol_parse_refs((const char *) adv.data, adv.len, &parsed) == 0, "parse refs");
    printf("      %s", parsed.data ? (char *) parsed.data : "(empty)\n");
    check(parsed.data && strstr((char *) parsed.data, "refs/heads/main") != NULL, "ref found");
    check(parsed.data && strstr((char *) parsed.data, sha) != NULL, "sha found");
    gc_buf_free(&parsed);
    gc_buf_free(&adv);

    /* 2. 组推送请求 */
    uint8_t new_sha[20];
    gc_unhex(sha, new_sha);
    uint8_t pack[8] = {'P', 'A', 'C', 'K', 0, 0, 0, 2};

    gc_buf request;
    gc_buf_init(&request);
    check(gc_protocol_build_receive_pack(new_sha, NULL, "refs/heads/main",
                                         pack, sizeof(pack), &request) == 0, "build push request");
    printf("      first bytes: %.24s\n", (char *) request.data);
    check(memcmp(request.data, "00", 2) == 0, "pkt length prefix");
    check(memchr(request.data, 0, request.len) != NULL, "capability separator NUL");
    check(memmem(request.data, request.len, "PACK", 4) != NULL, "pack appended");
    check(memmem(request.data, request.len, "report-status", 13) != NULL, "report-status capability");
    gc_buf_free(&request);

    /* 3. 解析服务端回执 */
    gc_buf report;
    gc_buf_init(&report);
    gc_pkt_write(&report, "unpack ok\n", 10);
    gc_pkt_write(&report, "ok refs/heads/main\n", 19);

    gc_buf msg;
    gc_buf_init(&msg);
    check(gc_protocol_parse_report((const char *) report.data, report.len, "refs/heads/main", &msg) == 0,
          "parse ok report");
    check(msg.len == 0, "no error message on success");
    gc_buf_free(&report);
    gc_buf_free(&msg);

    /* 4. 失败回执 */
    gc_buf bad;
    gc_buf_init(&bad);
    gc_pkt_write(&bad, "unpack ok\n", 10);
    gc_pkt_write(&bad, "ng refs/heads/main non-fast-forward\n", 36);
    gc_buf err;
    gc_buf_init(&err);
    check(gc_protocol_parse_report((const char *) bad.data, bad.len, "refs/heads/main", &err) != 0, "parse ng report");
    printf("      error: %s\n", err.data ? (char *) err.data : "(empty)");
    check(err.data && strstr((char *) err.data, "non-fast-forward") != NULL, "error reason captured");
    gc_buf_free(&bad);
    gc_buf_free(&err);

    printf("\nPROTOCOL TESTS PASSED\n");
    return 0;
}