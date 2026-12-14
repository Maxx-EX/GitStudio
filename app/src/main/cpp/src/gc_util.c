#include "git_core.h"

#include <errno.h>
#include <stdarg.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>
#include <sys/time.h>
#include <unistd.h>
#include <zlib.h>

static char g_error[1024] = {0};

void gc_clear_error(void) {
    g_error[0] = '\0';
}

void gc_set_error(const char *fmt, ...) {
    va_list ap;
    va_start(ap, fmt);
    vsnprintf(g_error, sizeof(g_error), fmt, ap);
    va_end(ap);
}

const char *gc_last_error(void) {
    return g_error[0] ? g_error : "";
}

/* ------------------------------------------------------------------ */

void gc_buf_init(gc_buf *b) {
    b->data = NULL;
    b->len = 0;
    b->cap = 0;
}

void gc_buf_free(gc_buf *b) {
    if (b) {
        free(b->data);
        b->data = NULL;
        b->len = 0;
        b->cap = 0;
    }
}

void gc_buf_reset(gc_buf *b) {
    b->len = 0;
}

static int buf_reserve(gc_buf *b, size_t extra) {
    if (b->len + extra + 1 <= b->cap) return 0;
    size_t cap = b->cap ? b->cap : 256;
    while (cap < b->len + extra + 1) cap *= 2;
    uint8_t *p = (uint8_t *) realloc(b->data, cap);
    if (!p) {
        gc_set_error("内存不足");
        return -1;
    }
    b->data = p;
    b->cap = cap;
    return 0;
}

int gc_buf_append(gc_buf *b, const void *p, size_t n) {
    if (buf_reserve(b, n) != 0) return -1;
    if (n) memcpy(b->data + b->len, p, n);
    b->len += n;
    b->data[b->len] = '\0';
    return 0;
}

int gc_buf_append_str(gc_buf *b, const char *s) {
    return gc_buf_append(b, s, strlen(s));
}

int gc_buf_printf(gc_buf *b, const char *fmt, ...) {
    va_list ap;
    va_start(ap, fmt);
    va_list ap2;
    va_copy(ap2, ap);
    int need = vsnprintf(NULL, 0, fmt, ap);
    va_end(ap);
    if (need < 0) {
        va_end(ap2);
        return -1;
    }
    if (buf_reserve(b, (size_t) need) != 0) {
        va_end(ap2);
        return -1;
    }
    vsnprintf((char *) b->data + b->len, (size_t) need + 1, fmt, ap2);
    va_end(ap2);
    b->len += (size_t) need;
    return 0;
}

int gc_buf_append_json(gc_buf *b, const char *s) {
    if (!s) return gc_buf_append_str(b, "null");
    if (gc_buf_append_str(b, "\"") != 0) return -1;
    for (const unsigned char *p = (const unsigned char *) s; *p; p++) {
        switch (*p) {
            case '"': gc_buf_append_str(b, "\\\""); break;
            case '\\': gc_buf_append_str(b, "\\\\"); break;
            case '\n': gc_buf_append_str(b, "\\n"); break;
            case '\r': gc_buf_append_str(b, "\\r"); break;
            case '\t': gc_buf_append_str(b, "\\t"); break;
            default:
                if (*p < 0x20) {
                    gc_buf_printf(b, "\\u%04x", *p);
                } else {
                    gc_buf_append(b, p, 1);
                }
        }
    }
    return gc_buf_append_str(b, "\"");
}

void gc_hex(const uint8_t sha[20], char out[41]) {
    static const char *digits = "0123456789abcdef";
    for (int i = 0; i < 20; i++) {
        out[i * 2] = digits[sha[i] >> 4];
        out[i * 2 + 1] = digits[sha[i] & 0xF];
    }
    out[40] = '\0';
}

static int hex_val(char c) {
    if (c >= '0' && c <= '9') return c - '0';
    if (c >= 'a' && c <= 'f') return c - 'a' + 10;
    if (c >= 'A' && c <= 'F') return c - 'A' + 10;
    return -1;
}

int gc_unhex(const char *hex, uint8_t out[20]) {
    if (!hex || strlen(hex) < 40) return -1;
    for (int i = 0; i < 20; i++) {
        int hi = hex_val(hex[i * 2]);
        int lo = hex_val(hex[i * 2 + 1]);
        if (hi < 0 || lo < 0) return -1;
        out[i] = (uint8_t) ((hi << 4) | lo);
    }
    return 0;
}

char *gc_strdup(const char *s) {
    if (!s) return NULL;
    size_t n = strlen(s) + 1;
    char *p = (char *) malloc(n);
    if (p) memcpy(p, s, n);
    return p;
}

int gc_ends_with(const char *s, const char *suffix) {
    size_t a = strlen(s), b = strlen(suffix);
    return a >= b && strcmp(s + a - b, suffix) == 0;
}

int gc_starts_with(const char *s, const char *prefix) {
    return strncmp(s, prefix, strlen(prefix)) == 0;
}

void gc_join_path(char *out, size_t cap, const char *a, const char *b) {
    if (!b || !*b) {
        snprintf(out, cap, "%s", a);
        return;
    }
    if (b[0] == '/') {
        snprintf(out, cap, "%s", b);
        return;
    }
    size_t n = strlen(a);
    if (n && a[n - 1] == '/') {
        snprintf(out, cap, "%s%s", a, b);
    } else {
        snprintf(out, cap, "%s/%s", a, b);
    }
}

char *gc_strfmt(const char *fmt, ...) {
    va_list ap;
    va_start(ap, fmt);
    char *p = NULL;
    if (vasprintf(&p, fmt, ap) < 0) p = NULL;
    va_end(ap);
    return p;
}

/* ------------------------------------------------------------------ */

/* 大文件走 64KB 全缓冲，减少 init/rm 阶段大量小块 fread 的系统调用；
 * 缓冲区必须在 fclose 之后释放，这里统一用 stack_ok 标记收尾。 */
#define GC_IO_BUFSZ (64 * 1024)

int gc_read_file(const char *path, gc_buf *out) {
    FILE *f = fopen(path, "rb");
    if (!f) return -1;
    if (fseek(f, 0, SEEK_END) != 0) {
        fclose(f);
        return -1;
    }
    long size = ftell(f);
    if (size < 0) {
        fclose(f);
        return -1;
    }
    rewind(f);
    char *io = NULL;
    if (size > (long) GC_IO_BUFSZ) {
        io = (char *) malloc(GC_IO_BUFSZ);
        if (io) setvbuf(f, io, _IOFBF, GC_IO_BUFSZ);
    }
    if (buf_reserve(out, (size_t) size) != 0) {
        fclose(f);
        free(io);
        return -1;
    }
    size_t rd = 0;
    if (size > 0) rd = fread(out->data + out->len, 1, (size_t) size, f);
    fclose(f);
    free(io);
    out->len += rd;
    if (out->data) out->data[out->len] = '\0';
    return 0;
}

int gc_write_file(const char *path, const void *data, size_t len) {
    FILE *f = fopen(path, "wb");
    if (!f) {
        gc_set_error("无法写入文件: %s", path);
        return -1;
    }
    char *io = NULL;
    if (len > (size_t) GC_IO_BUFSZ) {
        io = (char *) malloc(GC_IO_BUFSZ);
        if (io) setvbuf(f, io, _IOFBF, GC_IO_BUFSZ);
    }
    if (len && fwrite(data, 1, len, f) != len) {
        fclose(f);
        free(io);
        gc_set_error("写入不完整: %s", path);
        return -1;
    }
    if (fclose(f) != 0) {
        free(io);
        gc_set_error("关闭文件失败: %s", path);
        return -1;
    }
    free(io);
    return 0;
}

int gc_mkdirs(const char *path) {
    char tmp[1200];
    snprintf(tmp, sizeof(tmp), "%s", path);
    size_t len = strlen(tmp);
    if (len && tmp[len - 1] == '/') tmp[len - 1] = '\0';
    for (char *p = tmp + 1; *p; p++) {
        if (*p == '/') {
            *p = '\0';
            if (mkdir(tmp, 0755) != 0 && errno != EEXIST) return -1;
            *p = '/';
        }
    }
    if (mkdir(tmp, 0755) != 0 && errno != EEXIST) return -1;
    return 0;
}

int gc_file_exists(const char *path) {
    struct stat st;
    return stat(path, &st) == 0 && S_ISREG(st.st_mode);
}

int gc_dir_exists(const char *path) {
    struct stat st;
    return stat(path, &st) == 0 && S_ISDIR(st.st_mode);
}

int64_t gc_file_size(const char *path) {
    struct stat st;
    if (stat(path, &st) != 0) return -1;
    return (int64_t) st.st_size;
}

int64_t gc_file_mtime(const char *path) {
    struct stat st;
    if (stat(path, &st) != 0) return -1;
    return (int64_t) st.st_mtime;
}

/* ------------------------------------------------------------------ */

int gc_inflate(const void *src, size_t src_len, gc_buf *out) {
    z_stream zs;
    memset(&zs, 0, sizeof(zs));
    if (inflateInit(&zs) != Z_OK) {
        gc_set_error("inflateInit 失败");
        return -1;
    }
    zs.next_in = (Bytef *) src;
    zs.avail_in = (uInt) src_len;

    uint8_t chunk[16384];
    int rc;
    do {
        zs.next_out = chunk;
        zs.avail_out = sizeof(chunk);
        rc = inflate(&zs, Z_NO_FLUSH);
        if (rc != Z_OK && rc != Z_STREAM_END) {
            inflateEnd(&zs);
            gc_set_error("zlib 解压失败: %d", rc);
            return -1;
        }
        size_t produced = sizeof(chunk) - zs.avail_out;
        if (produced && gc_buf_append(out, chunk, produced) != 0) {
            inflateEnd(&zs);
            return -1;
        }
    } while (rc != Z_STREAM_END);
    inflateEnd(&zs);
    return 0;
}

int gc_inflate_from(const void *src, size_t src_len, gc_buf *out, size_t *consumed) {
    z_stream zs;
    memset(&zs, 0, sizeof(zs));
    if (inflateInit(&zs) != Z_OK) return -1;
    zs.next_in = (Bytef *) src;
    zs.avail_in = (uInt) src_len;

    uint8_t chunk[16384];
    int rc;
    do {
        zs.next_out = chunk;
        zs.avail_out = sizeof(chunk);
        rc = inflate(&zs, Z_NO_FLUSH);
        if (rc != Z_OK && rc != Z_STREAM_END) {
            inflateEnd(&zs);
            return -1;
        }
        size_t produced = sizeof(chunk) - zs.avail_out;
        if (produced && gc_buf_append(out, chunk, produced) != 0) {
            inflateEnd(&zs);
            return -1;
        }
    } while (rc != Z_STREAM_END);

    if (consumed) *consumed = src_len - zs.avail_in;
    inflateEnd(&zs);
    return 0;
}

int gc_deflate(const void *src, size_t src_len, gc_buf *out) {
    uLongf bound = compressBound((uLong) src_len);
    if (buf_reserve(out, bound) != 0) return -1;
    uLongf dest_len = bound;
    int rc = compress2(out->data + out->len, &dest_len, (const Bytef *) src,
                       (uLong) src_len, 6);
    if (rc != Z_OK) {
        gc_set_error("zlib 压缩失败: %d", rc);
        return -1;
    }
    out->len += dest_len;
    if (out->data) out->data[out->len] = '\0';
    return 0;
}