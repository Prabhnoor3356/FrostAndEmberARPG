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

static void ensure_dir(const char *path) {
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

static uint32_t hash32(uint32_t x) {
    x ^= x >> 16;
    x *= 0x7feb352dU;
    x ^= x >> 15;
    x *= 0x846ca68bU;
    x ^= x >> 16;
    return x;
}

static float noise2d(int x, int y, uint32_t seed) {
    uint32_t h = hash32((uint32_t)x * 374761393U + (uint32_t)y * 668265263U + seed * 1442695041U);
    return (float)(h & 0xFFFFU) / 65535.0f;
}

static float smooth_noise(float x, float y, uint32_t seed) {
    int ix = (int)floorf(x), iy = (int)floorf(y);
    float fx = x - ix, fy = y - iy;
    float ux = fx * fx * (3.0f - 2.0f * fx);
    float uy = fy * fy * (3.0f - 2.0f * fy);
    float a = noise2d(ix, iy, seed);
    float b = noise2d(ix + 1, iy, seed);
    float c = noise2d(ix, iy + 1, seed);
    float d = noise2d(ix + 1, iy + 1, seed);
    return (a * (1 - ux) + b * ux) * (1 - uy) + (c * (1 - ux) + d * ux) * uy;
}

static float fbm(float x, float y, uint32_t seed) {
    float v = 0.0f, amp = 0.55f;
    for (int i = 0; i < 4; i++) {
        v += amp * smooth_noise(x, y, seed + (uint32_t)i * 97U);
        x *= 2.05f;
        y *= 2.05f;
        amp *= 0.48f;
    }
    return v;
}

static void be32(uint8_t *dst, uint32_t v) {
    dst[0] = (uint8_t)((v >> 24) & 0xFF);
    dst[1] = (uint8_t)((v >> 16) & 0xFF);
    dst[2] = (uint8_t)((v >> 8) & 0xFF);
    dst[3] = (uint8_t)(v & 0xFF);
}

static void write_chunk(FILE *f, const char tag[4], const uint8_t *data, uint32_t len) {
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
    ihdr[8] = 8;
    ihdr[9] = 6;
    ihdr[10] = 0;
    ihdr[11] = 0;
    ihdr[12] = 0;
    write_chunk(f, "IHDR", ihdr, 13);

    size_t raw_len = (size_t)h * (1 + (size_t)w * 4);
    uint8_t *raw = (uint8_t *)malloc(raw_len);
    for (int y = 0; y < h; y++) {
        uint8_t *row = raw + (size_t)y * (1 + (size_t)w * 4);
        row[0] = 0;
        memcpy(row + 1, rgba + (size_t)y * w * 4, (size_t)w * 4);
    }

    uLongf comp_cap = compressBound((uLong)raw_len);
    uint8_t *comp = (uint8_t *)malloc(comp_cap);
    compress2(comp, &comp_cap, raw, (uLong)raw_len, 1);
    write_chunk(f, "IDAT", comp, (uint32_t)comp_cap);
    write_chunk(f, "IEND", NULL, 0);

    free(comp);
    free(raw);
    fclose(f);
    return 0;
}

static uint8_t clamp_u8(float v) {
    if (v <= 0.0f) return 0;
    if (v >= 255.0f) return 255;
    return (uint8_t)v;
}

static void blend_px(uint8_t *buf, int w, int h, int x, int y, float r, float g, float b, float a) {
    if (x < 0 || y < 0 || x >= w || y >= h || a <= 0.0f) return;
    uint8_t *p = buf + ((size_t)y * w + x) * 4;
    if (a > 1.0f) a = 1.0f;
    float da = p[3] / 255.0f;
    float out_a = a + da * (1.0f - a);
    if (out_a <= 0.0001f) return;
    p[0] = clamp_u8((r * a + p[0] * da * (1.0f - a)) / out_a);
    p[1] = clamp_u8((g * a + p[1] * da * (1.0f - a)) / out_a);
    p[2] = clamp_u8((b * a + p[2] * da * (1.0f - a)) / out_a);
    p[3] = clamp_u8(out_a * 255.0f);
}

typedef struct { float r, g, b; } RGB;

static RGB race_primary(int race) {
    switch (race) {
        case 0: return (RGB){45, 136, 184};  // Shark
        case 1: return (RGB){217, 72, 59};   // Warrior
        case 2: return (RGB){74, 200, 245};  // Mage
        case 3: return (RGB){190, 34, 74};   // Vampire
        case 4: return (RGB){232, 184, 104}; // Rabbit
        default:return (RGB){248, 224, 130}; // Angel
    }
}

static RGB race_accent(int race) {
    switch (race) {
        case 0: return (RGB){184, 226, 242};
        case 1: return (RGB){250, 204, 21};
        case 2: return (RGB){224, 242, 254};
        case 3: return (RGB){244, 63, 94};
        case 4: return (RGB){244, 143, 177};
        default:return (RGB){125, 211, 252};
    }
}

static void draw_character_hd(
    uint8_t *buf, int size, int race, int state, int frame, uint32_t seed, int with_bg
) {
    memset(buf, 0, (size_t)size * size * 4);
    float phase = (frame / 8.0f) * 2.0f * (float)M_PI;
    float bob = (state == 1) ? sinf(phase * 2.0f) * 0.045f : sinf(phase) * 0.025f;
    float lean = (state == 2) ? sinf(phase) * 0.14f : (state == 3 ? 0.18f : 0.0f);
    RGB pri = race_primary(race);
    RGB acc = race_accent(race);

    for (int y = 0; y < size; y++) {
        for (int x = 0; x < size; x++) {
            float nx = (x / (float)size) * 2.0f - 1.0f;
            float ny = (y / (float)size) * 2.0f - 1.0f;
            float n = fbm(x * 0.055f, y * 0.055f, seed);
            float n2 = fbm(x * 0.14f, y * 0.14f, seed + 55);

            if (with_bg) {
                float radial = 1.0f - fminf(1.0f, hypotf(nx, ny));
                float bg_r = 12 + pri.r * 0.20f * radial + n * 18.0f;
                float bg_g = 18 + pri.g * 0.22f * radial + n * 18.0f;
                float bg_b = 30 + pri.b * 0.28f * radial + n * 24.0f;
                blend_px(buf, size, size, x, y, bg_r, bg_g, bg_b, 1.0f);
            }

            float sx = nx - lean * (0.3f - ny);
            float sy = ny - bob;

            // Body SDF
            float torso_d = hypotf(sx / 0.34f, (sy - 0.18f) / 0.42f) - 1.0f;
            float head_d = hypotf(sx / 0.24f, (sy + 0.34f) / 0.24f) - 1.0f;
            float special_d = 99.0f;

            if (race == 0) { // Shark dorsal fin
                float fin = hypotf((sx) / 0.12f, (sy + 0.66f) / 0.22f) - 1.0f;
                special_d = fminf(special_d, fin);
            } else if (race == 1) { // Warrior horns
                float h1 = hypotf((sx + 0.26f) / 0.09f, (sy + 0.56f) / 0.18f) - 1.0f;
                float h2 = hypotf((sx - 0.26f) / 0.09f, (sy + 0.56f) / 0.18f) - 1.0f;
                special_d = fminf(h1, h2);
            } else if (race == 2) { // Mage pointed hat
                float hat = fabsf(sx) * 1.4f + (sy + 0.72f) * 0.75f;
                if (sy < -0.35f && sy > -0.84f) special_d = fminf(special_d, hat - 0.32f);
            } else if (race == 3) { // Vampire bat collar
                float c1 = hypotf((sx + 0.32f) / 0.14f, (sy + 0.18f) / 0.28f) - 1.0f;
                float c2 = hypotf((sx - 0.32f) / 0.14f, (sy + 0.18f) / 0.28f) - 1.0f;
                special_d = fminf(c1, c2);
            } else if (race == 4) { // Rabbit tall ears
                float e1 = hypotf((sx + 0.14f) / 0.08f, (sy + 0.68f) / 0.24f) - 1.0f;
                float e2 = hypotf((sx - 0.14f) / 0.08f, (sy + 0.68f) / 0.24f) - 1.0f;
                special_d = fminf(e1, e2);
            } else { // Angel feathered wings + halo
                float wingFlap = sinf(phase * 2.0f) * 0.06f;
                float w1 = hypotf((sx + 0.52f) / 0.26f, (sy - 0.05f + wingFlap) / 0.38f) - 1.0f;
                float w2 = hypotf((sx - 0.52f) / 0.26f, (sy - 0.05f + wingFlap) / 0.38f) - 1.0f;
                float halo = fabsf(hypotf(sx / 0.25f, (sy + 0.68f) / 0.07f) - 1.0f) - 0.12f;
                special_d = fminf(fminf(w1, w2), halo);
            }

            float d = fminf(fminf(torso_d, head_d), special_d);
            if (d < 0.06f) {
                if (d > 0.0f) {
                    // Crisp dark ink outline
                    blend_px(buf, size, size, x, y, 10, 14, 24, 1.0f);
                } else {
                    float light = 0.68f - sx * 0.38f - sy * 0.35f + (n - 0.5f) * 0.28f + (n2 - 0.5f) * 0.12f;
                    RGB col = (special_d < torso_d && special_d < head_d) ? acc : pri;
                    float cr = col.r * light;
                    float cg = col.g * light;
                    float cb = col.b * light;
                    // Glowing eyes
                    float eye1 = hypotf(sx + 0.09f, sy + 0.35f);
                    float eye2 = hypotf(sx - 0.09f, sy + 0.35f);
                    if (eye1 < 0.045f || eye2 < 0.045f) {
                        cr = acc.r * 1.15f; cg = acc.g * 1.15f; cb = acc.b * 1.15f;
                    }
                    float alpha = (state == 3) ? 0.72f : 1.0f;
                    blend_px(buf, size, size, x, y, cr, cg, cb, alpha);
                }
            } else if (d < 0.18f && (with_bg || state >= 2)) {
                float glow = (0.18f - d) / 0.18f;
                blend_px(buf, size, size, x, y, acc.r, acc.g, acc.b, glow * 0.38f);
            }
        }
    }
}

static void draw_weapon_hd(uint8_t *buf, int size, int arch, int variant) {
    memset(buf, 0, (size_t)size * size * 4);
    uint32_t seed = (uint32_t)(arch * 131 + variant * 17 + 7);

    // Palette per variant tier 0..7
    RGB palettes[8] = {
        {185, 198, 214}, {96, 200, 248}, {255, 118, 48}, {48, 175, 225},
        {225, 55, 95}, {250, 204, 21}, {210, 140, 255}, {255, 235, 160}
    };
    RGB blade = palettes[variant % 8];
    if (arch >= 4 && arch <= 6) blade = (RGB){255, 108 + (variant % 4) * 20, 38}; // Fire melee
    if (arch >= 7 && arch <= 10) blade = (RGB){76, 210 + (variant % 3) * 15, 255}; // Ice magic

    int is_shield = (arch >= 11 && arch <= 14);
    int is_staff = (arch >= 7 && arch <= 10);
    int is_hammer = (arch == 6 || arch == 2);

    for (int y = 0; y < size; y++) {
        for (int x = 0; x < size; x++) {
            float nx = (x / (float)size) * 2.0f - 1.0f;
            float ny = (y / (float)size) * 2.0f - 1.0f;
            float n = fbm(x * 0.08f, y * 0.08f, seed);

            // Rotate 45 deg for weapon pose
            float rx = (nx + ny) * 0.7071f;
            float ry = (ny - nx) * 0.7071f;

            float d = 99.0f;
            int part = 0; // 1=blade/head, 2=hilt/guard

            if (is_shield) {
                float sh = hypotf(nx / (0.52f + (arch == 12 ? 0.14f : 0.0f)), ny / 0.66f) - 1.0f;
                d = sh;
                part = (hypotf(nx / 0.34f, ny / 0.44f) < 1.0f) ? 1 : 2;
            } else if (is_staff) {
                float shaft = fmaxf(fabsf(rx) - 0.055f, fabsf(ry - 0.15f) - 0.72f);
                float orb = hypotf(rx / (0.22f + variant * 0.01f), (ry + 0.54f) / 0.24f) - 1.0f;
                d = fminf(shaft, orb);
                part = (orb < shaft) ? 1 : 2;
            } else if (is_hammer) {
                float shaft = fmaxf(fabsf(rx) - 0.055f, fabsf(ry - 0.15f) - 0.70f);
                float head = fmaxf(fabsf(rx) - 0.36f, fabsf(ry + 0.50f) - 0.20f);
                d = fminf(shaft, head);
                part = (head < shaft) ? 1 : 2;
            } else {
                // Swords, Greatswords, Daggers, Halberd
                float width = (arch == 5) ? 0.14f : (arch == 1 ? 0.05f : 0.095f);
                float b_d = fmaxf(fabsf(rx) - width * (1.0f - fmaxf(0.0f, -ry) * 0.35f), fabsf(ry + 0.12f) - 0.62f);
                float guard = fmaxf(fabsf(rx) - 0.26f, fabsf(ry - 0.42f) - 0.055f);
                float grip = fmaxf(fabsf(rx) - 0.045f, fabsf(ry - 0.62f) - 0.18f);
                d = fminf(b_d, fminf(guard, grip));
                part = (b_d <= guard && b_d <= grip) ? 1 : 2;
            }

            if (d < 0.05f) {
                if (d > 0.0f) {
                    blend_px(buf, size, size, x, y, 8, 12, 22, 1.0f);
                } else {
                    float light = 0.72f - rx * 0.45f - ry * 0.25f + (n - 0.5f) * 0.34f;
                    if (part == 1) {
                        blend_px(buf, size, size, x, y, blade.r * light, blade.g * light, blade.b * light, 1.0f);
                    } else {
                        blend_px(buf, size, size, x, y, 220 * light, 170 * light, 70 * light, 1.0f);
                    }
                }
            } else if (d < 0.22f) {
                float glow = (0.22f - d) / 0.22f;
                blend_px(buf, size, size, x, y, blade.r, blade.g, blade.b, glow * 0.30f);
            }
        }
    }
}

static void draw_gear_hd(uint8_t *buf, int size, int slot_cat, int variant) {
    memset(buf, 0, (size_t)size * size * 4);
    uint32_t seed = (uint32_t)(slot_cat * 211 + variant * 29 + 19);
    RGB mat = {130 + (variant % 5) * 24, 155 + ((variant * 3) % 5) * 18, 210 + (variant % 3) * 15};
    if (variant % 6 == 2) mat = (RGB){245, 110, 45};
    if (variant % 6 == 3) mat = (RGB){60, 210, 250};
    if (variant % 6 == 4) mat = (RGB){210, 55, 95};
    if (variant % 6 == 5) mat = (RGB){250, 204, 40};

    for (int y = 0; y < size; y++) {
        for (int x = 0; x < size; x++) {
            float nx = (x / (float)size) * 2.0f - 1.0f;
            float ny = (y / (float)size) * 2.0f - 1.0f;
            float n = fbm(x * 0.08f, y * 0.08f, seed);
            float d = 99.0f;
            if (slot_cat == 0) { // Helmet
                d = hypotf(nx / 0.52f, (ny + 0.05f) / 0.56f) - 1.0f;
                if (fabsf(nx) < 0.25f && ny > 0.0f && ny < 0.16f) d = 0.08f; // Visor slit
            } else if (slot_cat == 1) { // Chestplate
                float body = fmaxf(fabsf(nx) - 0.48f, fabsf(ny) - 0.56f);
                float paul = hypotf((fabsf(nx) - 0.48f) / 0.24f, (ny + 0.30f) / 0.24f) - 1.0f;
                d = fminf(body, paul);
            } else if (slot_cat == 2) { // Leggings
                float l1 = fmaxf(fabsf(nx + 0.22f) - 0.18f, fabsf(ny - 0.12f) - 0.52f);
                float l2 = fmaxf(fabsf(nx - 0.22f) - 0.18f, fabsf(ny - 0.12f) - 0.52f);
                float belt = fmaxf(fabsf(nx) - 0.44f, fabsf(ny + 0.42f) - 0.14f);
                d = fminf(belt, fminf(l1, l2));
            } else if (slot_cat == 3) { // Boots
                float b1 = hypotf((nx + 0.26f) / 0.22f, (ny - 0.12f) / 0.48f) - 1.0f;
                float b2 = hypotf((nx - 0.26f) / 0.22f, (ny - 0.12f) / 0.48f) - 1.0f;
                d = fminf(b1, b2);
            } else if (slot_cat == 4) { // Trinket gem amulet
                d = hypotf(nx / 0.36f, (ny - 0.10f) / 0.44f) - 1.0f;
                float ring = fabsf(hypotf(nx / 0.18f, (ny + 0.52f) / 0.18f) - 1.0f) - 0.08f;
                d = fminf(d, ring);
            } else { // Mechanical/Runic Gear cog
                float ang = atan2f(ny, nx);
                float rad = hypotf(nx, ny);
                float teeth = 0.58f + 0.12f * sinf(ang * 8.0f);
                d = fabsf(rad - teeth * 0.72f) - 0.18f;
            }

            if (d < 0.05f) {
                if (d > 0.0f) blend_px(buf, size, size, x, y, 8, 12, 22, 1.0f);
                else {
                    float light = 0.74f - nx * 0.35f - ny * 0.35f + (n - 0.5f) * 0.35f;
                    blend_px(buf, size, size, x, y, mat.r * light, mat.g * light, mat.b * light, 1.0f);
                }
            }
        }
    }
}

static void draw_vfx_hd(uint8_t *buf, int size, int fx_id, int frame) {
    memset(buf, 0, (size_t)size * size * 4);
    float t = frame / 7.0f;
    int is_fire = (fx_id % 3 == 1);
    int is_crimson = (fx_id % 5 == 4);
    RGB c = is_crimson ? (RGB){244, 52, 92} : (is_fire ? (RGB){255, 118, 34} : (RGB){76, 218, 255});
    uint32_t seed = (uint32_t)(fx_id * 97 + frame * 13 + 3);

    for (int y = 0; y < size; y++) {
        for (int x = 0; x < size; x++) {
            float nx = (x / (float)size) * 2.0f - 1.0f;
            float ny = (y / (float)size) * 2.0f - 1.0f;
            float rad = hypotf(nx, ny);
            float ang = atan2f(ny, nx);
            float n = fbm(x * 0.09f + t * 2.0f, y * 0.09f, seed);

            float intensity = 0.0f;
            if (fx_id < 10) { // Expanding slash/shockwave arc
                float ring = expf(-powf((rad - (0.35f + t * 0.52f)) * 7.0f, 2.0f));
                float arc = (cosf(ang - (t - 0.5f) * 2.5f) > -0.2f) ? 1.0f : 0.25f;
                intensity = ring * arc * (0.65f + n * 0.65f);
            } else if (fx_id < 22) { // Swirling vortex / blizzard / nova
                float spiral = sinf(ang * 5.0f + rad * 10.0f - t * 6.28f) * 0.5f + 0.5f;
                float falloff = fmaxf(0.0f, 1.0f - rad / (0.55f + t * 0.42f));
                intensity = falloff * (0.45f + spiral * 0.55f) * (0.6f + n * 0.7f);
            } else { // Ultimate / explosion star
                float rays = powf(fabsf(cosf(ang * 4.0f + t * 2.0f)), 3.0f);
                float core = expf(-rad * rad * (6.0f - t * 3.5f));
                intensity = (core + rays * fmaxf(0.0f, 1.0f - rad) * 0.65f) * (0.7f + n * 0.6f);
            }

            if (intensity > 0.03f) {
                float hot = fminf(1.0f, intensity);
                blend_px(
                    buf, size, size, x, y,
                    c.r + (255 - c.r) * hot * 0.45f,
                    c.g + (255 - c.g) * hot * 0.45f,
                    c.b + (255 - c.b) * hot * 0.45f,
                    fminf(1.0f, intensity * (1.15f - t * 0.28f))
                );
            }
        }
    }
}

static void draw_enemy_or_boss_hd(uint8_t *buf, int size, int id, int is_boss, int frame, int with_bg) {
    memset(buf, 0, (size_t)size * size * 4);
    float phase = (frame / 8.0f) * 2.0f * (float)M_PI;
    float pulse = sinf(phase) * 0.04f;
    RGB col = {
        70 + ((id * 53) % 175),
        80 + ((id * 97) % 160),
        110 + ((id * 131) % 140)
    };
    if (is_boss && id >= 9) col = (RGB){225, 68, 38};
    else if (is_boss && id <= 2) col = (RGB){58, 195, 248};
    uint32_t seed = (uint32_t)(id * 313 + (is_boss ? 9000 : 100));

    for (int y = 0; y < size; y++) {
        for (int x = 0; x < size; x++) {
            float nx = (x / (float)size) * 2.0f - 1.0f;
            float ny = (y / (float)size) * 2.0f - 1.0f;
            float n = fbm(x * 0.06f, y * 0.06f, seed);

            if (with_bg) {
                float r = 1.0f - fminf(1.0f, hypotf(nx, ny));
                blend_px(buf, size, size, x, y, 14 + col.r * 0.25f * r + n * 16, 12 + col.g * 0.2f * r + n * 14, 24 + col.b * 0.28f * r + n * 20, 1.0f);
            }

            float sy = ny - pulse;
            float spikes = 0.08f * sinf(atan2f(sy, nx) * (4 + (id % 5)));
            float body = hypotf(nx / (0.56f + spikes), sy / (0.54f + spikes * 0.5f)) - 1.0f;
            if (is_boss) {
                float crown = hypotf((fabsf(nx) - 0.34f) / 0.14f, (sy + 0.58f) / 0.24f) - 1.0f;
                body = fminf(body, crown);
            }
            if (body < 0.05f) {
                if (body > 0.0f) blend_px(buf, size, size, x, y, 8, 10, 18, 1.0f);
                else {
                    float light = 0.72f - nx * 0.35f - sy * 0.32f + (n - 0.5f) * 0.35f;
                    float cr = col.r * light, cg = col.g * light, cb = col.b * light;
                    if (hypotf(nx + 0.16f, sy + 0.12f) < 0.07f || hypotf(nx - 0.16f, sy + 0.12f) < 0.07f) {
                        cr = 255; cg = 230; cb = 75;
                    }
                    blend_px(buf, size, size, x, y, cr, cg, cb, 1.0f);
                }
            }
        }
    }
}

static void draw_tile_or_ui_hd(uint8_t *buf, int size, int cat, int idx) {
    memset(buf, 0, (size_t)size * size * 4);
    uint32_t seed = (uint32_t)(cat * 701 + idx * 43 + 11);
    RGB base = {
        48 + ((idx * 37) % 160),
        68 + ((idx * 73) % 160),
        96 + ((idx * 109) % 150)
    };
    for (int y = 0; y < size; y++) {
        for (int x = 0; x < size; x++) {
            float nx = (x / (float)size) * 2.0f - 1.0f;
            float ny = (y / (float)size) * 2.0f - 1.0f;
            float n = fbm(x * 0.075f, y * 0.075f, seed);
            float n2 = fbm(x * 0.20f, y * 0.20f, seed + 17);
            if (cat == 0) { // Tiles (full square with mortar/detail)
                float edge = (x < 6 || y < 6 || x >= size - 6 || y >= size - 6) ? 0.72f : 1.0f;
                float r = (base.r * 0.65f + n * 75.0f + n2 * 28.0f) * edge;
                float g = (base.g * 0.65f + n * 75.0f + n2 * 28.0f) * edge;
                float b = (base.b * 0.65f + n * 82.0f + n2 * 30.0f) * edge;
                blend_px(buf, size, size, x, y, r, g, b, 1.0f);
            } else { // UI crest / icon
                float d = fmaxf(fabsf(nx), fabsf(ny)) - 0.84f;
                if (d < 0.0f) {
                    float rim = (d > -0.10f) ? 1.35f : 0.82f;
                    float sym = hypotf(nx, ny);
                    float glow = sym < 0.42f ? 1.35f : 1.0f;
                    blend_px(
                        buf, size, size, x, y,
                        (base.r * rim * glow + (n - 0.5f) * 55.0f),
                        (base.g * rim * glow + (n - 0.5f) * 55.0f),
                        (base.b * rim * glow + (n - 0.5f) * 60.0f),
                        1.0f
                    );
                }
            }
        }
    }
}

static void write_wav_header(FILE *f, uint32_t data_bytes, int sample_rate, int channels) {
    uint8_t h[44];
    memcpy(h, "RIFF", 4);
    uint32_t chunk_sz = 36 + data_bytes;
    uint32_t byte_rate = (uint32_t)(sample_rate * channels * 2);
    uint16_t block_align = (uint16_t)(channels * 2);
    memcpy(h + 4, &chunk_sz, 4);
    memcpy(h + 8, "WAVEfmt ", 8);
    uint32_t sub1 = 16; uint16_t fmt = 1; uint16_t ch = (uint16_t)channels;
    uint32_t sr = (uint32_t)sample_rate; uint16_t bps = 16;
    memcpy(h + 16, &sub1, 4);
    memcpy(h + 20, &fmt, 2);
    memcpy(h + 22, &ch, 2);
    memcpy(h + 24, &sr, 4);
    memcpy(h + 28, &byte_rate, 4);
    memcpy(h + 32, &block_align, 2);
    memcpy(h + 34, &bps, 2);
    memcpy(h + 36, "data", 4);
    memcpy(h + 40, &data_bytes, 4);
    fwrite(h, 1, 44, f);
}

static void write_music_track(const char *path, int track_idx, float seconds) {
    int sr = 44100;
    uint32_t frames = (uint32_t)(sr * seconds);
    FILE *f = fopen(path, "wb");
    if (!f) return;
    write_wav_header(f, frames * 4U, sr, 2);

    static const float roots[8] = {110.0f, 130.81f, 98.0f, 87.31f, 123.47f, 146.83f, 82.41f, 116.54f};
    float base_f = roots[track_idx % 8];
    double p_bass = 0, p_pad = 0, p_arp = 0;

    int16_t chunk[4096];
    uint32_t pos = 0;
    uint32_t rng = 1234567U + (uint32_t)track_idx * 911U;

    while (pos < frames) {
        uint32_t batch = frames - pos;
        if (batch > 2048) batch = 2048;
        for (uint32_t i = 0; i < batch; i++) {
            uint32_t n = pos + i;
            float t = n / (float)sr;
            int bar = (int)(t * 2.0f) % 8;
            int step = (int)(t * 8.0f) % 4;
            float bar_mult = (bar == 0 || bar == 4) ? 1.0f : (bar % 2 == 1 ? 1.1892f : (bar == 2 ? 1.3348f : 1.4983f));
            float arp_mult = (step == 0) ? 2.0f : (step == 1 ? 2.378f : (step == 2 ? 2.996f : 3.563f));

            p_bass += 2.0 * M_PI * (base_f * bar_mult) / sr;
            p_pad += 2.0 * M_PI * (base_f * bar_mult * 1.5f) / sr;
            p_arp += 2.0 * M_PI * (base_f * bar_mult * arp_mult) / sr;

            float beat_phase = fmodf(t * 2.0f, 1.0f);
            float kick = (beat_phase < 0.14f) ? sinf(2.0f * (float)M_PI * (120.0f - beat_phase * 520.0f) * beat_phase) * expf(-beat_phase * 22.0f) : 0.0f;

            rng = rng * 1664525U + 1013904223U;
            float hat = (fmodf(t * 4.0f, 1.0f) < 0.04f) ? (((rng >> 16) & 0xFFFF) / 32768.0f - 1.0f) * 0.12f : 0.0f;

            float arp_env = expf(-fmodf(t * 8.0f, 1.0f) * 3.5f);
            double l = sin(p_bass) * 0.28 + sin(p_pad) * 0.18 + sin(p_arp) * 0.18 * arp_env + kick * 0.35 + hat;
            double r = sin(p_bass * 1.001) * 0.28 + cos(p_pad) * 0.18 + sin(p_arp + 0.4) * 0.18 * arp_env + kick * 0.35 - hat;

            // Smooth loop fade at edges
            float fade = 1.0f;
            if (t < 0.25f) fade = t / 0.25f;
            else if (t > seconds - 0.25f) fade = (seconds - t) / 0.25f;

            chunk[i * 2] = (int16_t)(fmax(-0.95, fmin(0.95, l * fade)) * 22000.0);
            chunk[i * 2 + 1] = (int16_t)(fmax(-0.95, fmin(0.95, r * fade)) * 22000.0);
        }
        fwrite(chunk, sizeof(int16_t), batch * 2U, f);
        pos += batch;
    }
    fclose(f);
}

static void write_sfx_track(const char *path, int idx) {
    int sr = 44100;
    float dur = 0.65f + (idx % 5) * 0.25f;
    uint32_t frames = (uint32_t)(sr * dur);
    FILE *f = fopen(path, "wb");
    if (!f) return;
    write_wav_header(f, frames * 4U, sr, 2);

    float f0 = 240.0f + (idx % 12) * 75.0f;
    float f1 = (idx % 2 == 0) ? f0 * 0.35f : f0 * 1.65f;
    double ph = 0;
    uint32_t rng = 98765U + (uint32_t)idx * 53U;
    int16_t *pcm = (int16_t *)malloc((size_t)frames * 4U);
    for (uint32_t i = 0; i < frames; i++) {
        float t = i / (float)frames;
        float fq = f0 + (f1 - f0) * t;
        ph += 2.0 * M_PI * fq / sr;
        rng = rng * 1664525U + 1013904223U;
        double noise = (((rng >> 16) & 0xFFFF) / 32768.0 - 1.0) * 0.28;
        float env = (1.0f - t) * (1.0f - t);
        double sig = (sin(ph) * 0.72 + noise) * env;
        pcm[i * 2] = (int16_t)(sig * 21000.0);
        pcm[i * 2 + 1] = (int16_t)(sig * 0.94 * 21000.0);
    }
    fwrite(pcm, sizeof(int16_t), frames * 2U, f);
    free(pcm);
    fclose(f);
}

int main(int argc, char **argv) {
    if (argc < 2) {
        fprintf(stderr, "Usage: %s <assets_dir>\n", argv[0]);
        return 1;
    }
    const char *root = argv[1];
    char dir[512], path[512];
    const char *subdirs[] = {"portraits", "races", "weapons", "gear", "vfx", "enemies", "tiles", "ui", "audio", "fonts"};
    for (int i = 0; i < 10; i++) {
        snprintf(dir, sizeof(dir), "%s/%s", root, subdirs[i]);
        ensure_dir(dir);
    }

    uint8_t *buf768 = (uint8_t *)malloc(768 * 768 * 4);
    uint8_t *buf512 = (uint8_t *)malloc(512 * 512 * 4);
    uint8_t *buf384 = (uint8_t *)malloc(384 * 384 * 4);
    uint8_t *buf256 = (uint8_t *)malloc(256 * 256 * 4);
    int total_assets = 0;

    // 1. 24 UHD 768x768 Portraits (6 Races + 12 Bosses + 6 Pets)
    for (int r = 0; r < 6; r++) {
        draw_character_hd(buf768, 768, r, 0, 0, (uint32_t)(r + 1), 1);
        snprintf(path, sizeof(path), "%s/portraits/race_%d.png", root, r);
        write_png_rgba(path, 768, 768, buf768);
        total_assets++;
    }
    for (int b = 0; b < 12; b++) {
        draw_enemy_or_boss_hd(buf768, 768, b, 1, 0, 1);
        snprintf(path, sizeof(path), "%s/portraits/boss_%d.png", root, b);
        write_png_rgba(path, 768, 768, buf768);
        total_assets++;
    }
    for (int p = 0; p < 6; p++) {
        draw_character_hd(buf768, 768, p, 1, p, (uint32_t)(p + 70), 1);
        snprintf(path, sizeof(path), "%s/portraits/pet_%d.png", root, p);
        write_png_rgba(path, 768, 768, buf768);
        total_assets++;
    }

    // 2. 192 UHD 384x384 Race Sprite Animation Frames (6 races x 4 states x 8 frames)
    for (int r = 0; r < 6; r++) {
        for (int s = 0; s < 4; s++) {
            for (int f = 0; f < 8; f++) {
                draw_character_hd(buf384, 384, r, s, f, (uint32_t)(r * 40 + s * 9 + f), 0);
                snprintf(path, sizeof(path), "%s/races/race_%d_s%d_f%d.png", root, r, s, f);
                write_png_rgba(path, 384, 384, buf384);
                total_assets++;
            }
        }
    }

    // 3. 128 UHD 384x384 Weapon & Shield variants (16 archetypes x 8 variants)
    for (int a = 0; a < 16; a++) {
        for (int v = 0; v < 8; v++) {
            draw_weapon_hd(buf384, 384, a, v);
            snprintf(path, sizeof(path), "%s/weapons/wpn_%d_v%d.png", root, a, v);
            write_png_rgba(path, 384, 384, buf384);
            total_assets++;
        }
    }

    // 4. 160 UHD 384x384 Armor & Accessory variants (6 slots x ~27 variants)
    int gear_counts[6] = {24, 28, 24, 24, 30, 30};
    for (int g = 0; g < 6; g++) {
        for (int v = 0; v < gear_counts[g]; v++) {
            draw_gear_hd(buf384, 384, g, v);
            snprintf(path, sizeof(path), "%s/gear/gear_%d_v%d.png", root, g, v);
            write_png_rgba(path, 384, 384, buf384);
            total_assets++;
        }
    }

    // 5. 256 UHD 384x384 8-frame Skill & Ultimate VFX (32 effects x 8 frames)
    for (int fx = 0; fx < 32; fx++) {
        for (int f = 0; f < 8; f++) {
            draw_vfx_hd(buf384, 384, fx, f);
            snprintf(path, sizeof(path), "%s/vfx/fx_%d_f%d.png", root, fx, f);
            write_png_rgba(path, 384, 384, buf384);
            total_assets++;
        }
    }

    // 6. 160 Enemy & 12-Boss Animated Sprites (8 standard x 8f @384 + 12 bosses x 8f @512)
    for (int e = 0; e < 8; e++) {
        for (int f = 0; f < 8; f++) {
            draw_enemy_or_boss_hd(buf384, 384, e, 0, f, 0);
            snprintf(path, sizeof(path), "%s/enemies/en_%d_f%d.png", root, e, f);
            write_png_rgba(path, 384, 384, buf384);
            total_assets++;
        }
    }
    for (int b = 0; b < 12; b++) {
        for (int f = 0; f < 8; f++) {
            draw_enemy_or_boss_hd(buf512, 512, b, 1, f, 0);
            snprintf(path, sizeof(path), "%s/enemies/boss_%d_f%d.png", root, b, f);
            write_png_rgba(path, 512, 512, buf512);
            total_assets++;
        }
    }

    // 7. 96 UHD 256x256 Environment Tiles & Props
    for (int t = 0; t < 96; t++) {
        draw_tile_or_ui_hd(buf256, 256, 0, t);
        snprintf(path, sizeof(path), "%s/tiles/tile_%d.png", root, t);
        write_png_rgba(path, 256, 256, buf256);
        total_assets++;
    }

    // 8. 96 UHD 256x256 UI Crests, Skill Icons & Badges
    for (int u = 0; u < 96; u++) {
        draw_tile_or_ui_hd(buf256, 256, 1, u);
        snprintf(path, sizeof(path), "%s/ui/ui_%d.png", root, u);
        write_png_rgba(path, 256, 256, buf256);
        total_assets++;
    }

    // 9. 8 Full Stereo Music Tracks (~92s each) + 64 Stereo HD SFX
    const char *bgm_names[8] = {
        "bgm_menu", "bgm_hub", "bgm_frost", "bgm_vault",
        "bgm_crypt", "bgm_ember", "bgm_boss", "bgm_pvp"
    };
    for (int m = 0; m < 8; m++) {
        snprintf(path, sizeof(path), "%s/audio/%s.wav", root, bgm_names[m]);
        write_music_track(path, m, 92.0f);
        total_assets++;
    }
    for (int s = 0; s < 64; s++) {
        snprintf(path, sizeof(path), "%s/audio/sfx_%d.wav", root, s);
        write_sfx_track(path, s);
        total_assets++;
    }

    free(buf768);
    free(buf512);
    free(buf384);
    free(buf256);
    printf("Generated %d UHD assets cleanly in %s\n", total_assets, root);
    return 0;
}
