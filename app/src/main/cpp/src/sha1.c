#include "git_core.h"

#include <string.h>

#define ROL(v, n) (((v) << (n)) | ((v) >> (32 - (n))))

static void sha1_transform(uint32_t state[5], const uint8_t block[64]) {
    uint32_t w[80];
    for (int i = 0; i < 16; i++) {
        w[i] = ((uint32_t) block[i * 4] << 24) |
               ((uint32_t) block[i * 4 + 1] << 16) |
               ((uint32_t) block[i * 4 + 2] << 8) |
               ((uint32_t) block[i * 4 + 3]);
    }
    for (int i = 16; i < 80; i++) {
        w[i] = ROL(w[i - 3] ^ w[i - 8] ^ w[i - 14] ^ w[i - 16], 1);
    }

    uint32_t a = state[0], b = state[1], c = state[2], d = state[3], e = state[4];

    for (int i = 0; i < 80; i++) {
        uint32_t f, k;
        if (i < 20) {
            f = (b & c) | ((~b) & d);
            k = 0x5A827999u;
        } else if (i < 40) {
            f = b ^ c ^ d;
            k = 0x6ED9EBA1u;
        } else if (i < 60) {
            f = (b & c) | (b & d) | (c & d);
            k = 0x8F1BBCDCu;
        } else {
            f = b ^ c ^ d;
            k = 0xCA62C1D6u;
        }
        uint32_t tmp = ROL(a, 5) + f + e + k + w[i];
        e = d;
        d = c;
        c = ROL(b, 30);
        b = a;
        a = tmp;
    }

    state[0] += a;
    state[1] += b;
    state[2] += c;
    state[3] += d;
    state[4] += e;
}

void gc_sha1_init(gc_sha1_ctx *ctx) {
    ctx->state[0] = 0x67452301u;
    ctx->state[1] = 0xEFCDAB89u;
    ctx->state[2] = 0x98BADCFEu;
    ctx->state[3] = 0x10325476u;
    ctx->state[4] = 0xC3D2E1F0u;
    ctx->bits = 0;
    ctx->used = 0;
}

void gc_sha1_update(gc_sha1_ctx *ctx, const void *data, size_t len) {
    const uint8_t *p = (const uint8_t *) data;
    ctx->bits += (uint64_t) len * 8;

    if (ctx->used) {
        size_t need = 64 - ctx->used;
        size_t take = len < need ? len : need;
        memcpy(ctx->buffer + ctx->used, p, take);
        ctx->used += take;
        p += take;
        len -= take;
        if (ctx->used == 64) {
            sha1_transform(ctx->state, ctx->buffer);
            ctx->used = 0;
        }
    }

    while (len >= 64) {
        sha1_transform(ctx->state, p);
        p += 64;
        len -= 64;
    }

    if (len) {
        memcpy(ctx->buffer, p, len);
        ctx->used = len;
    }
}

void gc_sha1_final(gc_sha1_ctx *ctx, uint8_t out[20]) {
    uint64_t bits = ctx->bits;
    uint8_t pad[72];
    size_t pad_len;
    memset(pad, 0, sizeof(pad));
    pad[0] = 0x80;
    pad_len = (ctx->used < 56) ? (56 - ctx->used) : (120 - ctx->used);
    gc_sha1_update(ctx, pad, pad_len);

    uint8_t len_be[8];
    for (int i = 0; i < 8; i++) {
        len_be[i] = (uint8_t) (bits >> (56 - i * 8));
    }
    gc_sha1_update(ctx, len_be, 8);

    for (int i = 0; i < 5; i++) {
        out[i * 4] = (uint8_t) (ctx->state[i] >> 24);
        out[i * 4 + 1] = (uint8_t) (ctx->state[i] >> 16);
        out[i * 4 + 2] = (uint8_t) (ctx->state[i] >> 8);
        out[i * 4 + 3] = (uint8_t) (ctx->state[i]);
    }
}

void gc_sha1(const void *data, size_t len, uint8_t out[20]) {
    gc_sha1_ctx ctx;
    gc_sha1_init(&ctx);
    gc_sha1_update(&ctx, data, len);
    gc_sha1_final(&ctx, out);
}