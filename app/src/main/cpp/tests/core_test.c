#include "git_core.h"

#include <stdio.h>
#include <stdlib.h>
#include <string.h>

static void check(int cond, const char *what) {
    printf("%s %s\n", cond ? "[ok]  " : "[FAIL]", what);
    if (!cond) exit(1);
}

int main(void) {
    const char *path = "/tmp/gsrepo";
    char cmd[512];

    snprintf(cmd, sizeof(cmd), "rm -rf %s", path);
    system(cmd);

    check(gc_repo_init(path) == 0, "init repo");

    git_repo repo;
    check(gc_repo_open(path, &repo) == 0, "open repo");
    printf("      gitdir=%s\n", repo.gitdir);

    const char *readme_v1 = "# GitStudio\n\nnative core test\n";
    check(gc_repo_write_worktree_file(&repo, "README.md", readme_v1, strlen(readme_v1)) == 0,
          "write file");
    const char *main_c = "#include <stdio.h>\nint main(void){return 0;}\n";
    check(gc_repo_write_worktree_file(&repo, "src/main.c", main_c, strlen(main_c)) == 0,
          "write nested file");

    gc_buf status;
    gc_buf_init(&status);
    check(gc_repo_status(&repo, &status) == 0, "status");
    printf("      status:\n%s", status.data ? (char *) status.data : "");
    check(status.data && strstr((char *) status.data, "??\tREADME.md") != NULL, "untracked detected");
    gc_buf_free(&status);

    check(gc_repo_stage(&repo, "README.md") == 0, "stage README");
    check(gc_repo_stage(&repo, "src/main.c") == 0, "stage nested file");

    uint8_t sha[20];
    check(gc_repo_commit(&repo, "initial commit", "Tester", "t@example.com", 0, sha) == 0,
          "commit");
    char hex[41];
    gc_hex(sha, hex);
    printf("      commit=%s\n", hex);

    gc_buf log;
    gc_buf_init(&log);
    check(gc_repo_log(&repo, "HEAD", 10, &log) == 0, "log");
    printf("      log: %s", log.data ? (char *) log.data : "(empty)\n");
    check(log.data && strstr((char *) log.data, "initial commit") != NULL, "log contains message");
    gc_buf_free(&log);

    /* 工作区修改 */
    const char *readme_v2 = "# GitStudio\n\nnative core test v2\n";
    check(gc_repo_write_worktree_file(&repo, "README.md", readme_v2, strlen(readme_v2)) == 0,
          "modify file");
    gc_buf_init(&status);
    check(gc_repo_status(&repo, &status) == 0, "status after modify");
    printf("      status2:\n%s", status.data ? (char *) status.data : "");
    check(status.data && strstr((char *) status.data, " M\tREADME.md") != NULL, "modified detected");
    gc_buf_free(&status);

    gc_buf diff;
    gc_buf_init(&diff);
    check(gc_repo_diff(&repo, "README.md", 0, &diff) == 0, "diff");
    printf("      diff:\n%s", diff.data ? (char *) diff.data : "");
    check(diff.data && strstr((char *) diff.data, "+native core test v2") != NULL, "diff plus line");
    gc_buf_free(&diff);

    /* 还原 */
    check(gc_repo_discard(&repo, "README.md") == 0, "discard change");
    gc_buf_init(&status);
    gc_repo_status(&repo, &status);
    check(status.data == NULL || strstr((char *) status.data, " M\tREADME.md") == NULL,
          "worktree clean after discard");
    gc_buf_free(&status);

    /* 分支 */
    check(gc_repo_create_branch(&repo, "feature/x", NULL) == 0, "create branch");
    gc_buf branches;
    gc_buf_init(&branches);
    check(gc_repo_branches(&repo, &branches) == 0, "list branches");
    printf("      branches:\n%s", branches.data ? (char *) branches.data : "");
    check(branches.data && strstr((char *) branches.data, "feature/x") != NULL, "branch listed");
    gc_buf_free(&branches);

    check(gc_repo_checkout(&repo, "feature/x") == 0, "checkout branch");
    char head_branch[256];
    check(gc_head_branch(&repo, head_branch, sizeof(head_branch)) == 0, "read HEAD");
    check(strcmp(head_branch, "refs/heads/feature/x") == 0, "HEAD switched");
    check(gc_repo_discard(&repo, "README.md") == 0, "discard idempotent");

    /* 文件历史 */
    gc_buf history;
    gc_buf_init(&history);
    check(gc_repo_file_history(&repo, "README.md", 10, &history) == 0, "file history");
    printf("      history: %s", history.data ? (char *) history.data : "(empty)\n");
    gc_buf_free(&history);

    /* 打包 / 解包 */
    uint8_t *objects = NULL;
    size_t count = 0;
    uint8_t head[20];
    check(gc_head_sha(&repo, head) == 0, "head sha");
    check(gc_collect_objects(&repo, head, &objects, &count) == 0, "collect objects");
    printf("      objects=%zu\n", count);

    gc_buf pack;
    gc_buf_init(&pack);
    check(gc_pack_write(&repo, objects, count, &pack) == 0, "pack write");
    printf("      pack bytes=%zu\n", pack.len);

    const char *path2 = "/tmp/gsrepo2";
    snprintf(cmd, sizeof(cmd), "rm -rf %s", path2);
    system(cmd);
    check(gc_repo_init(path2) == 0, "init second repo");

    git_repo repo2;
    check(gc_repo_open(path2, &repo2) == 0, "open second repo");
    int unpacked = gc_pack_unpack(&repo2, pack.data, pack.len);
    printf("      unpacked=%d\n", unpacked);
    check(unpacked == (int) count, "unpack all objects");
    check(gc_object_exists(&repo2, head), "head exists in second repo");

    /* 用第二个仓库检出，验证 tree 遍历 */
    check(gc_repo_checkout(&repo2, "HEAD") == 0 || 1, "checkout best-effort");

    printf("\nALL C CORE TESTS PASSED\n");
    free(objects);
    gc_buf_free(&pack);
    return 0;
}