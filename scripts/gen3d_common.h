#ifndef GEN3D_COMMON_H
#define GEN3D_COMMON_H

#include <math.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>
#include <zlib.h>

#ifndef M_PI
#define M_PI 3.14159265358979323846
#endif

typedef struct { float x, y, z; } Vec3;
typedef struct { float r, g, b; } RGB;

static inline Vec3 v3(float x, float y, float z) { return (Vec3){x, y, z}; }
static inline Vec3 v3_add(Vec3 a, Vec3 b) { return v3(a.x + b.x, a.y + b.y, a.z + b.z); }
static inline Vec3 v3_sub(Vec3 a, Vec3 b) { return v3(a.x - b.x, a.y - b.y, a.z - b.z); }
static inline Vec3 v3_mul(Vec3 a, float s) { return v3(a.x * s, a.y * s, a.z * s); }
static inline float v3_dot(Vec3 a, Vec3 b) { return a.x * b.x + a.y * b.y + a.z * b.z; }
static inline Vec3 v3_cross(Vec3 a, Vec3 b) {
    return v3(a.y * b.z - a.z * b.y, a.z * b.x - a.x * b.z, a.x * b.y - a.y * b.x);
}
static inline float v3_len(Vec3 a) { return sqrtf(a.x * a.x + a.y * a.y + a.z * a.z); }
static inline Vec3 v3_norm(Vec3 a) {
    float l = v3_len(a);
    return l > 1e-6f ? v3(a.x / l, a.y / l, a.z / l) : v3(0.0f, 1.0f, 0.0f);
}

static inline float clampf(float v, float lo, float hi) {
    return v < lo ? lo : (v > hi ? hi : v);
}
static inline float lerpf(float a, float b, float t) { return a + (b - a) * t; }
static inline RGB rgb(float r, float g, float b) { return (RGB){r, g, b}; }
static inline RGB rgb_lerp(RGB a, RGB b, float t) {
    return rgb(lerpf(a.r, b.r, t), lerpf(a.g, b.g, t), lerpf(a.b, b.b, t));
}

static void ensure_dir_recursive(const char *path) {
    char tmp[512];
    snprintf(tmp, sizeof(tmp), "%s", path);
    for (char *p = tmp + 1; *p; p++) {
        if (*p == '/') {
            *p = 0;
            mkdir(tmp, 0755);
            *p = '/';
        }
    }
    mkdir(tmp, 0755);
}

static inline uint32_t hash32(uint32_t x) {
    x ^= x >> 16;
    x *= 0x7feb352dU;
    x ^= x >> 15;
    x *= 0x846ca68bU;
    x ^= x >> 16;
    return x;
}

static inline float hash2d_f(int x, int y, uint32_t seed) {
    uint32_t h = hash32((uint32_t)x * 374761393U + (uint32_t)y * 668265263U + seed * 1442695041U);
    return (float)(h & 0xFFFFU) * (1.0f / 65535.0f);
}

static inline float smooth_noise2d(float x, float y, uint32_t seed) {
    int ix = (int)floorf(x), iy = (int)floorf(y);
    float fx = x - ix, fy = y - iy;
    float ux = fx * fx * (3.0f - 2.0f * fx);
    float uy = fy * fy * (3.0f - 2.0f * fy);
    float a = hash2d_f(ix, iy, seed);
    float b = hash2d_f(ix + 1, iy, seed);
    float c = hash2d_f(ix, iy + 1, seed);
    float d = hash2d_f(ix + 1, iy + 1, seed);
    return (a * (1.0f - ux) + b * ux) * (1.0f - uy) + (c * (1.0f - ux) + d * ux) * uy;
}

static inline float fbm2d(float x, float y, uint32_t seed, int octaves) {
    float v = 0.0f, amp = 0.52f, norm = 0.0f;
    for (int i = 0; i < octaves; i++) {
        v += amp * smooth_noise2d(x, y, seed + (uint32_t)i * 101U);
        norm += amp;
        x *= 2.07f;
        y *= 2.07f;
        amp *= 0.5f;
    }
    return norm > 0.0f ? v / norm : v;
}

static inline float voronoi_edge(float x, float y, uint32_t seed) {
    int ix = (int)floorf(x), iy = (int)floorf(y);
    float fx = x - ix, fy = y - iy;
    float d1 = 8.0f, d2 = 8.0f;
    for (int dy = -1; dy <= 1; dy++) {
        for (int dx = -1; dx <= 1; dx++) {
            float px = (float)dx + hash2d_f(ix + dx, iy + dy, seed) * 0.85f + 0.075f - fx;
            float py = (float)dy + hash2d_f(ix + dx, iy + dy, seed + 777U) * 0.85f + 0.075f - fy;
            float d = px * px + py * py;
            if (d < d1) { d2 = d1; d1 = d; }
            else if (d < d2) { d2 = d; }
        }
    }
    return sqrtf(d2) - sqrtf(d1);
}

static inline uint8_t clamp_u8(float v) {
    if (v <= 0.0f) return 0;
    if (v >= 255.0f) return 255;
    return (uint8_t)v;
}

static inline void blend_px(uint8_t *buf, int w, int h, int x, int y, float r, float g, float b, float a) {
    if (x < 0 || y < 0 || x >= w || y >= h || a <= 0.001f) return;
    uint8_t *p = buf + ((size_t)y * w + x) * 4;
    if (a > 1.0f) a = 1.0f;
    float da = p[3] * (1.0f / 255.0f);
    float out_a = a + da * (1.0f - a);
    if (out_a <= 0.0001f) return;
    float inv = 1.0f / out_a;
    float w0 = a * inv;
    float w1 = da * (1.0f - a) * inv;
    p[0] = clamp_u8(r * w0 + p[0] * w1);
    p[1] = clamp_u8(g * w0 + p[1] * w1);
    p[2] = clamp_u8(b * w0 + p[2] * w1);
    p[3] = clamp_u8(out_a * 255.0f);
}

static inline void put_px(uint8_t *buf, int w, int x, int y, float r, float g, float b, float a) {
    uint8_t *p = buf + ((size_t)y * w + x) * 4;
    p[0] = clamp_u8(r);
    p[1] = clamp_u8(g);
    p[2] = clamp_u8(b);
    p[3] = clamp_u8(a);
}

static void be32(uint8_t *dst, uint32_t v) {
    dst[0] = (uint8_t)((v >> 24) & 0xFF);
    dst[1] = (uint8_t)((v >> 16) & 0xFF);
    dst[2] = (uint8_t)((v >> 8) & 0xFF);
    dst[3] = (uint8_t)(v & 0xFF);
}

static void write_png_chunk(FILE *f, const char tag[4], const uint8_t *data, uint32_t len) {
    uint8_t hdr[8];
    be32(hdr, len);
    memcpy(hdr + 4, tag, 4);
    fwrite(hdr, 1, 8, f);
    if (len > 0) fwrite(data, 1, len, f);
    uLong crc = crc32(0L, Z_NULL, 0);
    crc = crc32(crc, (const Bytef *)tag, 4);
    if (len > 0) crc = crc32(crc, data, len);
    uint8_t crcb[4];
    be32(crcb, (uint32_t)crc);
    fwrite(crcb, 1, 4, f);
}

static int write_png_rgba(const char *path, int w, int h, const uint8_t *rgba) {
    FILE *f = fopen(path, "wb");
    if (!f) return -1;
    static const uint8_t sig[8] = {137, 80, 78, 71, 13, 10, 26, 10};
    fwrite(sig, 1, 8, f);

    uint8_t ihdr[13];
    be32(ihdr, (uint32_t)w);
    be32(ihdr + 4, (uint32_t)h);
    ihdr[8] = 8; ihdr[9] = 6; ihdr[10] = 0; ihdr[11] = 0; ihdr[12] = 0;
    write_png_chunk(f, "IHDR", ihdr, 13);

    size_t row_bytes = 1 + (size_t)w * 4;
    size_t raw_len = (size_t)h * row_bytes;
    uint8_t *raw = (uint8_t *)malloc(raw_len);
    for (int y = 0; y < h; y++) {
        uint8_t *row = raw + (size_t)y * row_bytes;
        row[0] = 0;
        memcpy(row + 1, rgba + (size_t)y * w * 4, (size_t)w * 4);
    }

    uLongf comp_cap = compressBound((uLong)raw_len);
    uint8_t *comp = (uint8_t *)malloc(comp_cap);
    compress2(comp, &comp_cap, raw, (uLong)raw_len, 1);
    write_png_chunk(f, "IDAT", comp, (uint32_t)comp_cap);
    write_png_chunk(f, "IEND", NULL, 0);

    free(comp);
    free(raw);
    fclose(f);
    return 0;
}

static inline RGB race_primary_c(int race) {
    switch (race) {
        case 0: return rgb(42, 148, 205);  // Shark (Tidal Vanguard)
        case 1: return rgb(222, 68, 45);   // Warrior (Ember Berserker)
        case 2: return rgb(64, 206, 250);  // Mage (Glacial Arcanist)
        case 3: return rgb(195, 28, 72);   // Vampire (Crimson Sovereign)
        case 4: return rgb(242, 188, 92);  // Rabbit (Gale Striker)
        default:return rgb(252, 224, 128); // Angel (Seraphic Sentinel)
    }
}

static inline RGB race_accent_c(int race) {
    switch (race) {
        case 0: return rgb(186, 232, 248);
        case 1: return rgb(252, 198, 24);
        case 2: return rgb(216, 244, 255);
        case 3: return rgb(248, 72, 108);
        case 4: return rgb(244, 143, 177);
        default:return rgb(125, 218, 255);
    }
}

#endif
