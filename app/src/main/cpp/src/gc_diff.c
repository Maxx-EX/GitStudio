#include "git_core.h"

#include <stdio.h>
#include <stdlib.h>
#include <string.h>

/*
 * 行级 diff：LCS 动态规划 + 统一格式输出。
 * 为保证手机端内存可控，单文件参与计算的行数上限为 1200 行；
 * 超出时退化为"整块替换"，仍然能正确表达差异。
 */

#define MAX_DP_LINES 1200

typedef struct {
    const char *ptr;
    size_t len;   /* 不含换行符 */
} diff_line;

typedef struct {
    char type;    /* ' ' '-' '+' */
    size_t index; /* 在 old 或 new 中的行号 */
} diff_op;

static size_t split_lines(const char *text, size_t len, diff_line **out) {
    size_t cap = 64, n = 0;
    diff_line *lines = (diff_line *) malloc(cap * sizeof(diff_line));
    if (!lines) return 0;

    size_t start = 0;
    for (size_t i = 0; i < len; i++) {
        if (text[i] == '\n') {
            if (n == cap) {
                cap *= 2;
                diff_line *grown = (diff_line *) realloc(lines, cap * sizeof(diff_line));
                if (!grown) {
                    free(lines);
                    return 0;
                }
                lines = grown;
            }
            lines[n].ptr = text + start;
            lines[n].len = i - start;
            if (lines[n].len && lines[n].ptr[lines[n].len - 1] == '\r') lines[n].len--;
            n++;
            start = i + 1;
        }
    }
    if (start < len) {
        if (n == cap) {
            cap++;
            diff_line *grown = (diff_line *) realloc(lines, cap * sizeof(diff_line));
            if (!grown) {
                free(lines);
                return 0;
            }
            lines = grown;
        }
        lines[n].ptr = text + start;
        lines[n].len = len - start;
        if (lines[n].len && lines[n].ptr[lines[n].len - 1] == '\r') lines[n].len--;
        n++;
    }

    *out = lines;
    return n;
}

static int lines_equal(const diff_line *a, const diff_line *b) {
    return a->len == b->len && memcmp(a->ptr, b->ptr, a->len) == 0;
}

static void emit_header(gc_buf *out, const char *path, size_t old_count, size_t new_count) {
    gc_buf_printf(out, "diff --git a/%s b/%s\n", path, path);
    if (old_count == 0 && new_count > 0) {
        gc_buf_printf(out, "new file mode 100644\n--- /dev/null\n+++ b/%s\n", path);
    } else if (new_count == 0 && old_count > 0) {
        gc_buf_printf(out, "deleted file mode 100644\n--- a/%s\n+++ /dev/null\n", path);
    } else {
        gc_buf_printf(out, "--- a/%s\n+++ b/%s\n", path, path);
    }
}

/* 输出一段 hunk */
static void emit_hunk(gc_buf *out, const diff_op *ops, size_t from, size_t to,
                      const diff_line *old_lines, const diff_line *new_lines,
                      size_t old_start, size_t new_start) {
    int old_count = 0, new_count = 0;
    for (size_t i = from; i < to; i++) {
        if (ops[i].type != '+') old_count++;
        if (ops[i].type != '-') new_count++;
    }

    size_t old_line = old_count == 0 ? old_start : old_start + 1;
    size_t new_line = new_count == 0 ? new_start : new_start + 1;
    gc_buf_printf(out, "@@ -%zu,%d +%zu,%d @@\n",
                  old_line, old_count, new_line, new_count);

    for (size_t i = from; i < to; i++) {
        const diff_line *l = (ops[i].type == '+') ? &new_lines[ops[i].index]
                                                  : &old_lines[ops[i].index];
        gc_buf_append(out, &ops[i].type, 1);
        if (l->len) gc_buf_append(out, l->ptr, l->len);
        gc_buf_append(out, "\n", 1);
    }
}

void gc_diff_text(const char *old_text, size_t old_len,
                  const char *new_text, size_t new_len,
                  const char *path, gc_buf *out) {
    diff_line *old_lines = NULL, *new_lines = NULL;
    size_t old_n = split_lines(old_text, old_len, &old_lines);
    size_t new_n = split_lines(new_text, new_len, &new_lines);

    if (!old_lines) old_lines = (diff_line *) calloc(1, sizeof(diff_line));
    if (!new_lines) new_lines = (diff_line *) calloc(1, sizeof(diff_line));

    emit_header(out, path, old_n, new_n);

    diff_op *ops = NULL;
    size_t op_count = 0, op_cap = old_n + new_n + 8;

    if (old_n == 0 && new_n == 0) {
        gc_buf_free(out);
        gc_buf_init(out);
        free(old_lines);
        free(new_lines);
        return;
    }

    /* 全等：不产生内容 */
    if (old_n == new_n) {
        size_t i = 0;
        while (i < old_n && lines_equal(&old_lines[i], &new_lines[i])) i++;
        if (i == old_n) {
            /* 无差异，回滚头部输出 */
            gc_buf_reset(out);
            free(old_lines);
            free(new_lines);
            return;
        }
    }

    ops = (diff_op *) malloc(op_cap * sizeof(diff_op));
    if (!ops) {
        free(old_lines);
        free(new_lines);
        return;
    }

    if (old_n > MAX_DP_LINES || new_n > MAX_DP_LINES) {
        for (size_t i = 0; i < old_n; i++) {
            ops[op_count].type = '-';
            ops[op_count].index = i;
            op_count++;
        }
        for (size_t i = 0; i < new_n; i++) {
            ops[op_count].type = '+';
            ops[op_count].index = i;
            op_count++;
        }
    } else {
        size_t width = new_n + 1;
        uint16_t *dp = (uint16_t *) calloc((old_n + 1) * width, sizeof(uint16_t));
        if (!dp) {
            free(ops);
            free(old_lines);
            free(new_lines);
            return;
        }
        for (size_t i = old_n; i-- > 0;) {
            for (size_t j = new_n; j-- > 0;) {
                if (lines_equal(&old_lines[i], &new_lines[j])) {
                    dp[i * width + j] = (uint16_t) (dp[(i + 1) * width + j + 1] + 1);
                } else {
                    uint16_t a = dp[(i + 1) * width + j];
                    uint16_t b = dp[i * width + j + 1];
                    dp[i * width + j] = a > b ? a : b;
                }
            }
        }
        size_t i = 0, j = 0;
        while (i < old_n && j < new_n) {
            if (lines_equal(&old_lines[i], &new_lines[j])) {
                ops[op_count].type = ' ';
                ops[op_count].index = i;
                op_count++;
                i++;
                j++;
            } else if (dp[(i + 1) * width + j] >= dp[i * width + j + 1]) {
                ops[op_count].type = '-';
                ops[op_count].index = i;
                op_count++;
                i++;
            } else {
                ops[op_count].type = '+';
                ops[op_count].index = j;
                op_count++;
                j++;
            }
        }
        while (i < old_n) {
            ops[op_count].type = '-';
            ops[op_count].index = i++;
            op_count++;
        }
        while (j < new_n) {
            ops[op_count].type = '+';
            ops[op_count].index = j++;
            op_count++;
        }
        free(dp);
    }

    /* 把连续改动合并成 hunk（每侧 3 行上下文） */
    const int ctx = 3;
    size_t k = 0;
    while (k < op_count) {
        while (k < op_count && ops[k].type == ' ') k++;
        if (k >= op_count) break;

        size_t start = k > (size_t) ctx ? k - ctx : 0;
        size_t end = k;
        size_t gap = 0;
        size_t scan = k;
        while (scan < op_count) {
            if (ops[scan].type == ' ') {
                gap++;
                if (gap > (size_t) (ctx * 2 - 1)) break;
            } else {
                gap = 0;
                end = scan + 1;
            }
            scan++;
        }
        size_t tail = op_count - end < (size_t) ctx ? op_count : end + ctx;

        /* 计算 hunk 起始行号 */
        size_t old_start = 0, new_start = 0;
        for (size_t t = 0; t < start; t++) {
            if (ops[t].type != '+') old_start++;
            if (ops[t].type != '-') new_start++;
        }
        /* 若 hunk 以新增行开头，行号应指向其前一位置 */
        emit_hunk(out, ops, start, tail, old_lines, new_lines, old_start, new_start);

        k = tail;
    }

    free(ops);
    free(old_lines);
    free(new_lines);
}