#ifndef GEN3D_TEX_H
#define GEN3D_TEX_H

#include "gen3d_common.h"

// High-detail micro-textured PBR material generator (Diffuse + Specular + Emissive)
// Uses heightfield-to-normal shading, Voronoi crack/scale relief, and micro-grain.
static void paint_pbr_surface(
    uint8_t *diff, uint8_t *spec, uint8_t *emis, int sz,
    int pattern, RGB base_c, RGB accent_c, RGB glow_c, uint32_t seed
) {
    float freq = (sz >= 2048) ? 0.018f : 0.032f;
    float micro_f = 0.28f;
    for (int y = 0; y < sz; y++) {
        for (int x = 0; x < sz; x++) {
            float u = x / (float)sz;
            float v = y / (float)sz;
            float n1 = fbm2d(x * freq, y * freq, seed, 4);
            float n2 = fbm2d(x * freq * 3.1f + 7.0f, y * freq * 3.1f, seed + 31U, 3);
            // High-frequency crisp surface grain at pixel scale (prevents smooth plastic look)
            float grain = hash2d_f(x, y, seed + 991U) * 0.14f + smooth_noise2d(x * micro_f, y * micro_f, seed + 409U) * 0.16f;

            float h = n1 * 0.58f + n2 * 0.28f + grain * 0.5f;
            float edge = 1.0f;
            float sp = 0.35f;
            float em = 0.0f;

            if (pattern == 0) {
                // Carved Stone / Cobble Tiles with dark mortar veins
                float ve = voronoi_edge(u * 5.0f + n1 * 0.35f, v * 5.0f + n2 * 0.35f, seed + 17U);
                float mortar = smooth_noise2d(u * 12.0f, v * 12.0f, seed + 5U);
                if (ve < 0.065f) {
                    edge = 0.42f + (ve / 0.065f) * 0.48f;
                    sp = 0.12f;
                } else {
                    edge = 0.88f + mortar * 0.22f;
                    sp = 0.28f + n2 * 0.25f;
                }
                // Tile border bevel
                float bx = fminf(u, 1.0f - u), by = fminf(v, 1.0f - v);
                if (fminf(bx, by) < 0.035f) edge *= 0.72f;
            } else if (pattern == 1) {
                // Brushed / Damascus Steel & Armor Plate
                float wave = sinf((u * 18.0f + v * 6.0f + n1 * 4.5f) * (float)M_PI) * 0.5f + 0.5f;
                float streak = smooth_noise2d(x * 0.02f, y * 0.35f, seed + 19U);
                h = h * 0.55f + wave * 0.25f + streak * 0.20f;
                sp = 0.58f + wave * 0.38f;
                if (n2 > 0.76f) em = (n2 - 0.76f) * 2.2f;
            } else if (pattern == 2) {
                // Crystalline Ice / Arcane Crystal Facets
                float ve = voronoi_edge(u * 6.5f, v * 6.5f, seed + 53U);
                float facet = fminf(1.0f, ve * 4.5f);
                h = 0.55f + facet * 0.35f + grain * 0.3f;
                sp = 0.72f + (1.0f - facet) * 0.28f;
                em = (ve < 0.09f) ? (1.0f - ve / 0.09f) * 0.92f : (n1 > 0.68f ? 0.35f : 0.08f);
            } else if (pattern == 3) {
                // Dragon/Beast Scales & Molten Fissures
                float sx = u * 10.0f + 0.5f * floorf(v * 10.0f);
                float sy = v * 10.0f;
                float fx = sx - floorf(sx) - 0.5f;
                float fy = sy - floorf(sy) - 0.5f;
                float sd = sqrtf(fx * fx + fy * fy);
                edge = (sd > 0.44f) ? 0.62f : 1.06f - sd * 0.45f;
                sp = 0.42f + (1.0f - sd) * 0.42f;
                float crack = voronoi_edge(u * 4.5f + n1 * 0.4f, v * 4.5f + n2 * 0.4f, seed + 88U);
                if (crack < 0.055f) em = (1.0f - crack / 0.055f);
            } else {
                // Ornate Gold/Runic Portal & Shrine Marble
                float ring = fabsf(hypotf(u - 0.5f, v - 0.5f) - 0.36f);
                float runes = sinf(atan2f(v - 0.5f, u - 0.5f) * 16.0f + n1 * 2.0f) * 0.5f + 0.5f;
                sp = 0.62f + runes * 0.30f;
                if (ring < 0.05f && runes > 0.45f) em = 0.95f;
                else if (n1 > 0.72f) em = (n1 - 0.72f) * 1.8f;
            }

            float shade = clampf((0.62f + h * 0.40f) * edge + (grain - 0.12f) * 0.30f, 0.28f, 1.00f);
            RGB col = rgb_lerp(base_c, accent_c, clampf(n2 * 0.85f, 0.0f, 1.0f));
            if (diff) {
                put_px(diff, sz, x, y, col.r * shade + glow_c.r * em * 0.36f,
                       col.g * shade + glow_c.g * em * 0.36f,
                       col.b * shade + glow_c.b * em * 0.36f, 255.0f);
            }
            if (spec) {
                float sv = clampf(sp * 255.0f * (0.75f + grain), 20.0f, 255.0f);
                put_px(spec, sz, x, y, sv, sv, sv, 255.0f);
            }
            if (emis) {
                float ev = clampf(em, 0.0f, 1.0f);
                put_px(emis, sz, x, y, glow_c.r * ev, glow_c.g * ev, glow_c.b * ev, 255.0f);
            }
        }
    }
}

// =========================================================================
// REAL 3D SDF RAYMARCHED PORTRAITS (1440x1440 Studio Quality!)
// =========================================================================

static inline float sd_ellipsoid(Vec3 p, Vec3 c, Vec3 r) {
    Vec3 q = v3((p.x - c.x) / r.x, (p.y - c.y) / r.y, (p.z - c.z) / r.z);
    float k0 = v3_len(q);
    if (k0 < 1e-5f) return -fminf(r.x, fminf(r.y, r.z));
    float k1 = v3_len(v3(q.x / r.x, q.y / r.y, q.z / r.z));
    return k0 * (k0 - 1.0f) / fmaxf(k1, 1e-5f);
}

static inline float sd_torus_y(Vec3 p, Vec3 c, float R, float r) {
    Vec3 d = v3_sub(p, c);
    float qx = sqrtf(d.x * d.x + d.z * d.z) - R;
    return sqrtf(qx * qx + d.y * d.y) - r;
}

static inline float sd_box(Vec3 p, Vec3 c, Vec3 b) {
    Vec3 d = v3(fabsf(p.x - c.x) - b.x, fabsf(p.y - c.y) - b.y, fabsf(p.z - c.z) - b.z);
    Vec3 m = v3(fmaxf(d.x, 0.0f), fmaxf(d.y, 0.0f), fmaxf(d.z, 0.0f));
    return v3_len(m) + fminf(fmaxf(d.x, fmaxf(d.y, d.z)), 0.0f);
}

static inline float smin_f(float a, float b, float k) {
    float h = clampf(0.5f + 0.5f * (b - a) / k, 0.0f, 1.0f);
    return lerpf(b, a, h) - k * h * (1.0f - h);
}

// kind: 0=race(0..5), 1=boss(0..11), 2=pet(0..5)
static float portrait_map(Vec3 p, int kind, int id, int *mat_hit) {
    // Rotate slightly heroically 3/4 view toward camera (+Z front, +Y up)
    float yaw = 0.34f;
    float cy = cosf(yaw), sy = sinf(yaw);
    Vec3 q = v3(p.x * cy + p.z * sy, p.y, -p.x * sy + p.z * cy);

    float d = 99.0f;
    int m = 0; // 0=primary armor, 1=accent/gold/crystal, 2=glow eyes/core

    if (kind == 0) {
        // 6 RACES 3D PORTRAIT BUST
        float torso = sd_ellipsoid(q, v3(0, -0.58f, 0), v3(0.46f, 0.44f, 0.32f));
        float paul_l = sd_ellipsoid(q, v3(-0.46f, -0.26f, 0), v3(0.22f, 0.19f, 0.22f));
        float paul_r = sd_ellipsoid(q, v3(0.46f, -0.26f, 0), v3(0.22f, 0.19f, 0.22f));
        float armor = smin_f(torso, fminf(paul_l, paul_r), 0.08f);
        float head = sd_ellipsoid(q, v3(0, 0.12f, 0.02f), v3(0.26f, 0.28f, 0.27f));
        float crest = 99.0f;

        if (id == 0) { // Shark snout & tall curved dorsal fin
            float snout = sd_ellipsoid(q, v3(0, 0.06f, 0.24f), v3(0.18f, 0.12f, 0.24f));
            head = smin_f(head, snout, 0.06f);
            crest = sd_ellipsoid(q, v3(0, 0.48f, -0.10f), v3(0.06f, 0.34f, 0.22f));
        } else if (id == 1) { // Warrior bull horns & helmet ridge
            float h1 = sd_ellipsoid(q, v3(-0.34f, 0.36f, 0.05f), v3(0.16f, 0.08f, 0.08f));
            float h2 = sd_ellipsoid(q, v3(0.34f, 0.36f, 0.05f), v3(0.16f, 0.08f, 0.08f));
            float h1t = sd_ellipsoid(q, v3(-0.44f, 0.54f, 0.10f), v3(0.06f, 0.16f, 0.06f));
            float h2t = sd_ellipsoid(q, v3(0.44f, 0.54f, 0.10f), v3(0.06f, 0.16f, 0.06f));
            crest = fminf(smin_f(h1, h1t, 0.06f), smin_f(h2, h2t, 0.06f));
        } else if (id == 2) { // Mage pointed wide-brim wizard hat
            float brim = sd_ellipsoid(q, v3(0, 0.32f, 0), v3(0.56f, 0.05f, 0.56f));
            float cone = sd_ellipsoid(q, v3(-0.04f, 0.62f, -0.04f), v3(0.24f, 0.36f, 0.24f));
            crest = smin_f(brim, cone, 0.08f);
        } else if (id == 3) { // Vampire high wing collar & ruby crest
            float col1 = sd_box(q, v3(-0.30f, 0.08f, -0.18f), v3(0.14f, 0.28f, 0.05f)) - 0.02f;
            float col2 = sd_box(q, v3(0.30f, 0.08f, -0.18f), v3(0.14f, 0.28f, 0.05f)) - 0.02f;
            crest = fminf(col1, col2);
        } else if (id == 4) { // Rabbit tall bunny ears
            float e1 = sd_ellipsoid(q, v3(-0.14f, 0.56f, -0.02f), v3(0.08f, 0.30f, 0.06f));
            float e2 = sd_ellipsoid(q, v3(0.14f, 0.56f, -0.02f), v3(0.08f, 0.30f, 0.06f));
            crest = fminf(e1, e2);
        } else { // Angel glowing halo & twin sculpted wings
            float halo = sd_torus_y(q, v3(0, 0.56f, 0.02f), 0.28f, 0.038f);
            float w1 = sd_ellipsoid(q, v3(-0.62f, 0.14f, -0.22f), v3(0.36f, 0.42f, 0.06f));
            float w2 = sd_ellipsoid(q, v3(0.62f, 0.14f, -0.22f), v3(0.36f, 0.42f, 0.06f));
            crest = fminf(halo, fminf(w1, w2));
        }

        // Glowing eyes
        float eL = sd_ellipsoid(q, v3(-0.10f, 0.14f, 0.25f), v3(0.045f, 0.032f, 0.04f));
        float eR = sd_ellipsoid(q, v3(0.10f, 0.14f, 0.25f), v3(0.045f, 0.032f, 0.04f));
        float eyes = fminf(eL, eR);

        float body = smin_f(armor, head, 0.06f);
        d = body; m = 0;
        if (crest < d) { d = crest; m = 1; }
        if (eyes < d) { d = eyes; m = 2; }
    } else if (kind == 1) {
        // 12 STORY BOSSES 3D RAYMARCHED SCULPTURE
        float body = sd_ellipsoid(q, v3(0, -0.35f, 0), v3(0.56f, 0.52f, 0.44f));
        float head = sd_ellipsoid(q, v3(0, 0.18f, 0.06f), v3(0.32f, 0.30f, 0.32f));
        body = smin_f(body, head, 0.10f);
        float spikes = 99.0f;
        int n_sp = 4 + (id % 3);
        for (int s = 0; s < n_sp; s++) {
            float ang = (s - (n_sp - 1) * 0.5f) * 0.48f;
            float sp = sd_ellipsoid(q, v3(sinf(ang) * 0.34f, 0.50f + (s % 2) * 0.10f, cosf(ang) * 0.12f - 0.08f),
                                    v3(0.07f, 0.28f, 0.07f));
            spikes = fminf(spikes, sp);
        }
        float wingL = sd_ellipsoid(q, v3(-0.62f, 0.06f, -0.22f), v3(0.32f, 0.44f, 0.08f));
        float wingR = sd_ellipsoid(q, v3(0.62f, 0.06f, -0.22f), v3(0.32f, 0.44f, 0.08f));
        if (id % 2 == 1) spikes = fminf(spikes, fminf(wingL, wingR));

        float eyes = fminf(
            sd_ellipsoid(q, v3(-0.12f, 0.22f, 0.34f), v3(0.055f, 0.036f, 0.04f)),
            sd_ellipsoid(q, v3(0.12f, 0.22f, 0.34f), v3(0.055f, 0.036f, 0.04f))
        );
        d = body; m = 0;
        if (spikes < d) { d = spikes; m = 1; }
        if (eyes < d) { d = eyes; m = 2; }
    } else {
        // 6 COMPANION PETS
        float orb = sd_ellipsoid(q, v3(0, 0.02f, 0), v3(0.36f, 0.32f, 0.34f));
        float wL = sd_ellipsoid(q, v3(-0.42f, 0.14f, -0.08f), v3(0.22f, 0.14f, 0.06f));
        float wR = sd_ellipsoid(q, v3(0.42f, 0.14f, -0.08f), v3(0.22f, 0.14f, 0.06f));
        float eyes = fminf(
            sd_ellipsoid(q, v3(-0.12f, 0.06f, 0.31f), v3(0.05f, 0.055f, 0.04f)),
            sd_ellipsoid(q, v3(0.12f, 0.06f, 0.31f), v3(0.05f, 0.055f, 0.04f))
        );
        d = orb; m = 0;
        if (fminf(wL, wR) < d) { d = fminf(wL, wR); m = 1; }
        if (eyes < d) { d = eyes; m = 2; }
    }
    if (mat_hit) *mat_hit = m;
    return d;
}

static Vec3 portrait_normal(Vec3 p, int kind, int id) {
    const float e = 0.003f;
    float d = portrait_map(p, kind, id, NULL);
    return v3_norm(v3(
        portrait_map(v3_add(p, v3(e, 0, 0)), kind, id, NULL) - d,
        portrait_map(v3_add(p, v3(0, e, 0)), kind, id, NULL) - d,
        portrait_map(v3_add(p, v3(0, 0, e)), kind, id, NULL) - d
    ));
}

static void render_raymarched_portrait(uint8_t *buf, int sz, int kind, int id) {
    RGB pri = (kind == 1)
        ? rgb(85 + ((id * 59) % 155), 70 + ((id * 97) % 150), 115 + ((id * 131) % 135))
        : race_primary_c(id);
    RGB acc = (kind == 1)
        ? ((id >= 9) ? rgb(255, 130, 38) : rgb(86, 224, 255))
        : race_accent_c(id);
    if (kind == 1 && id >= 9) pri = rgb(215, 58, 32);
    if (kind == 1 && id <= 2) pri = rgb(52, 185, 245);

    Vec3 cam = v3(0.0f, 0.08f, 2.35f);
    Vec3 l_key = v3_norm(v3(0.65f, 0.85f, 0.75f));
    Vec3 l_rim = v3_norm(v3(-0.75f, 0.35f, -0.65f));
    uint32_t seed = (uint32_t)(kind * 9001 + id * 313 + 42);

    for (int y = 0; y < sz; y++) {
        float ny = 1.0f - 2.0f * (y / (float)(sz - 1));
        for (int x = 0; x < sz; x++) {
            float nx = 2.0f * (x / (float)(sz - 1)) - 1.0f;
            // Atmospheric background studio gradient + glowing rune ring halo
            float r2d = hypotf(nx, ny);
            float n = fbm2d(nx * 3.0f, ny * 3.0f, seed, 3);
            float n_fine = hash2d_f(x, y, seed + 17U) * 0.08f;
            float ring = expf(-powf((r2d - 0.68f) * 9.0f, 2.0f));
            float bg_glow = expf(-r2d * r2d * 2.2f);
            float bg_r = 10.0f + pri.r * 0.22f * bg_glow + acc.r * ring * 0.38f + n * 18.0f + n_fine * 24.0f;
            float bg_g = 14.0f + pri.g * 0.24f * bg_glow + acc.g * ring * 0.38f + n * 18.0f + n_fine * 24.0f;
            float bg_b = 26.0f + pri.b * 0.30f * bg_glow + acc.b * ring * 0.42f + n * 24.0f + n_fine * 28.0f;

            // Fast bounding-sphere test around origin R=1.22 (skips empty outer bg pixels!)
            Vec3 rd = v3_norm(v3(nx * 0.85f, ny * 0.85f, -1.65f));
            float b = v3_dot(cam, rd);
            float c = v3_dot(cam, cam) - 1.24f * 1.24f;
            float disc = b * b - c;

            float out_r = bg_r, out_g = bg_g, out_b = bg_b;
            if (disc > 0.0f) {
                float t = fmaxf(0.1f, -b - sqrtf(disc));
                float t_max = -b + sqrtf(disc);
                int hit = 0, mat = 0;
                for (int st = 0; st < 28 && t < t_max; st++) {
                    Vec3 p = v3_add(cam, v3_mul(rd, t));
                    float ds = portrait_map(p, kind, id, &mat);
                    if (ds < 0.004f) { hit = 1; break; }
                    t += ds;
                }
                if (hit) {
                    Vec3 p = v3_add(cam, v3_mul(rd, t));
                    Vec3 nrm = portrait_normal(p, kind, id);
                    Vec3 view = v3_mul(rd, -1.0f);
                    float diff_k = clampf(v3_dot(nrm, l_key), 0.0f, 1.0f);
                    float diff_r = clampf(v3_dot(nrm, l_rim), 0.0f, 1.0f);
                    Vec3 halfv = v3_norm(v3_add(l_key, view));
                    float spec = powf(clampf(v3_dot(nrm, halfv), 0.0f, 1.0f), 36.0f);
                    float fresnel = powf(clampf(1.0f - v3_dot(nrm, view), 0.0f, 1.0f), 3.0f);

                    float micro = smooth_noise2d(p.x * 26.0f + p.y * 18.0f, p.z * 26.0f, seed + 55U);
                    RGB base = (mat == 2) ? rgb(255, 255, 255)
                             : (mat == 1 ? acc : rgb_lerp(pri, rgb(pri.r * 0.72f, pri.g * 0.72f, pri.b * 0.78f), micro));
                    if (mat == 2) {
                        out_r = lerpf(acc.r, 255.0f, 0.7f);
                        out_g = lerpf(acc.g, 255.0f, 0.7f);
                        out_b = lerpf(acc.b, 255.0f, 0.7f);
                    } else {
                        float lit = 0.24f + diff_k * 0.88f;
                        out_r = base.r * lit + acc.r * diff_r * 0.42f + 255.0f * spec * 0.65f + acc.r * fresnel * 0.75f;
                        out_g = base.g * lit + acc.g * diff_r * 0.42f + 250.0f * spec * 0.65f + acc.g * fresnel * 0.75f;
                        out_b = base.b * lit + acc.b * diff_r * 0.48f + 255.0f * spec * 0.68f + acc.b * fresnel * 0.82f;
                    }
                }
            }
            // Crisp dark-gold portrait frame vignette border
            float border = fmaxf(fabsf(nx), fabsf(ny));
            if (border > 0.94f) {
                float mrg = (border - 0.94f) / 0.06f;
                out_r = lerpf(out_r, acc.r * 0.75f, mrg);
                out_g = lerpf(out_g, acc.g * 0.75f, mrg);
                out_b = lerpf(out_b, acc.b * 0.75f, mrg);
            }
            put_px(buf, sz, x, y, out_r, out_g, out_b, 255.0f);
        }
    }
}

// =========================================================================
// 2560x1440 STUDIO BIOME SPLASH BACKDROPS
// =========================================================================

static void render_backdrop_1440p(uint8_t *buf, int w, int h, int scene_id) {
    static const RGB top_cols[10] = {
        {6, 12, 26}, {8, 16, 34}, {6, 20, 42}, {12, 10, 38}, {24, 6, 16},
        {32, 10, 6}, {18, 6, 14}, {14, 18, 36}, {8, 22, 40}, {8, 14, 24}
    };
    static const RGB hor_cols[10] = {
        {24, 88, 138}, {32, 92, 128}, {36, 135, 195}, {68, 56, 158}, {142, 24, 58},
        {195, 68, 24}, {165, 28, 62}, {158, 72, 28}, {45, 165, 220}, {24, 72, 118}
    };
    RGB tc = top_cols[scene_id % 10];
    RGB hc = hor_cols[scene_id % 10];
    uint32_t seed = (uint32_t)(scene_id * 773 + 91);

    for (int y = 0; y < h; y++) {
        float v = y / (float)(h - 1); // 0 top .. 1 bottom
        float grad = clampf(v * 1.15f, 0.0f, 1.0f);
        for (int x = 0; x < w; x++) {
            float u = x / (float)(w - 1);
            float n = fbm2d(u * 4.5f, v * 3.0f, seed, 4);
            float micro = hash2d_f(x, y, seed + 55U) * 0.08f + smooth_noise2d(x * 0.08f, y * 0.08f, seed + 123U) * 0.10f;

            // Sky + Moon/Eclipse + Aurora wave
            float moon_d = hypotf((u - 0.72f) * 1.777f, v - 0.26f);
            float moon = expf(-moon_d * moon_d * 48.0f);
            float aura = sinf(u * 9.0f + n * 4.5f) * 0.5f + 0.5f;
            float aurora = expf(-powf((v - 0.34f - 0.06f * sinf(u * 6.0f)) * 5.0f, 2.0f)) * aura;

            // Layered distant jagged mountain silhouettes
            float m1 = 0.56f + 0.14f * fbm2d(u * 5.5f, 1.0f, seed + 11U, 3);
            float m2 = 0.70f + 0.10f * fbm2d(u * 10.0f, 2.0f, seed + 29U, 3);

            float r = lerpf(tc.r, hc.r, grad * (0.75f + n * 0.35f)) + aurora * 32.0f + moon * 145.0f;
            float g = lerpf(tc.g, hc.g, grad * (0.75f + n * 0.35f)) + aurora * 85.0f + moon * 175.0f;
            float b = lerpf(tc.b, hc.b, grad * (0.75f + n * 0.35f)) + aurora * 120.0f + moon * 215.0f;

            if (v > m1) {
                float df = clampf((v - m1) * 4.0f, 0.0f, 1.0f);
                r = lerpf(hc.r * 0.48f, 12.0f + n * 18.0f, df);
                g = lerpf(hc.g * 0.48f, 16.0f + n * 22.0f, df);
                b = lerpf(hc.b * 0.55f, 28.0f + n * 30.0f, df);
            }
            if (v > m2) {
                float ridge = smooth_noise2d(u * 38.0f, v * 38.0f, seed + 77U);
                r = lerpf(r, 8.0f + hc.r * 0.14f + ridge * 18.0f, 0.85f);
                g = lerpf(g, 11.0f + hc.g * 0.14f + ridge * 18.0f, 0.85f);
                b = lerpf(b, 18.0f + hc.b * 0.18f + ridge * 24.0f, 0.85f);
            }
            r += micro * 42.0f; g += micro * 42.0f; b += micro * 48.0f;
            put_px(buf, w, x, y, r, g, b, 255.0f);
        }
    }
}

// =========================================================================
// 512x512 VFX SPRITE & GEAR/WEAPON UI ICONS
// =========================================================================

static void paint_vfx_512(uint8_t *buf, int sz, int fx_id, int frame) {
    memset(buf, 0, (size_t)sz * sz * 4);
    float t = frame / 7.0f;
    int is_fire = (fx_id % 3 == 1);
    int is_crimson = (fx_id % 5 == 4);
    RGB c = is_crimson ? rgb(248, 52, 92) : (is_fire ? rgb(255, 118, 34) : rgb(72, 220, 255));
    uint32_t seed = (uint32_t)(fx_id * 97 + frame * 13 + 3);

    for (int y = 0; y < sz; y++) {
        float ny = (y / (float)sz) * 2.0f - 1.0f;
        for (int x = 0; x < sz; x++) {
            float nx = (x / (float)sz) * 2.0f - 1.0f;
            float rad = hypotf(nx, ny);
            if (rad > 0.98f) continue;
            float ang = atan2f(ny, nx);
            float n = fbm2d(x * 0.045f + t * 2.2f, y * 0.045f, seed, 3);
            float intensity = 0.0f;
            if (fx_id < 10) {
                float ring = expf(-powf((rad - (0.34f + t * 0.50f)) * 7.2f, 2.0f));
                float arc = (cosf(ang - (t - 0.5f) * 2.5f) > -0.2f) ? 1.0f : 0.25f;
                intensity = ring * arc * (0.65f + n * 0.65f);
            } else if (fx_id < 22) {
                float spiral = sinf(ang * 5.0f + rad * 10.0f - t * 6.28f) * 0.5f + 0.5f;
                float fall = fmaxf(0.0f, 1.0f - rad / (0.55f + t * 0.42f));
                intensity = fall * (0.45f + spiral * 0.55f) * (0.6f + n * 0.7f);
            } else {
                float rays = powf(fabsf(cosf(ang * 4.0f + t * 2.0f)), 3.0f);
                float core = expf(-rad * rad * (6.0f - t * 3.5f));
                intensity = (core + rays * fmaxf(0.0f, 1.0f - rad) * 0.65f) * (0.7f + n * 0.6f);
            }
            if (intensity > 0.03f) {
                float hot = fminf(1.0f, intensity);
                blend_px(buf, sz, sz, x, y,
                    c.r + (255 - c.r) * hot * 0.45f,
                    c.g + (255 - c.g) * hot * 0.45f,
                    c.b + (255 - c.b) * hot * 0.45f,
                    fminf(1.0f, intensity * (1.15f - t * 0.28f)));
            }
        }
    }
}

static void paint_item_icon_512(uint8_t *buf, int sz, int cat, int sub_id, int variant) {
    // cat 0=weapon(arch 0..14), 1=gear(slot 0..5), 2=ui(crest 0..31)
    memset(buf, 0, (size_t)sz * sz * 4);
    uint32_t seed = (uint32_t)(cat * 997 + sub_id * 131 + variant * 29 + 11);
    RGB mat = {135 + (variant % 5) * 24, 165 + ((variant * 3) % 5) * 18, 215 + (variant % 3) * 14};
    if (cat == 0 && sub_id >= 4 && sub_id <= 6) mat = rgb(255, 112 + (variant % 4) * 18, 42);
    else if (cat == 0 && sub_id >= 7 && sub_id <= 10) mat = rgb(68, 212 + (variant % 3) * 14, 255);
    else if (variant % 6 == 2) mat = rgb(245, 110, 45);
    else if (variant % 6 == 3) mat = rgb(60, 210, 250);
    else if (variant % 6 == 4) mat = rgb(215, 55, 95);
    else if (variant % 6 == 5) mat = rgb(250, 204, 42);

    for (int y = 0; y < sz; y++) {
        float ny = (y / (float)sz) * 2.0f - 1.0f;
        for (int x = 0; x < sz; x++) {
            float nx = (x / (float)sz) * 2.0f - 1.0f;
            float n = fbm2d(x * 0.045f, y * 0.045f, seed, 3);
            float d = 99.0f;
            int part = 0;

            if (cat == 0) {
                float rx = (nx + ny) * 0.7071f, ry = (ny - nx) * 0.7071f;
                if (sub_id >= 11) {
                    d = hypotf(nx / (sub_id == 12 ? 0.66f : 0.54f), ny / 0.68f) - 1.0f;
                    part = (hypotf(nx / 0.35f, ny / 0.45f) < 1.0f) ? 1 : 2;
                } else if (sub_id >= 7) {
                    float shaft = fmaxf(fabsf(rx) - 0.055f, fabsf(ry - 0.14f) - 0.72f);
                    float orb = hypotf(rx / 0.24f, (ry + 0.52f) / 0.24f) - 1.0f;
                    d = fminf(shaft, orb);
                    part = (orb < shaft) ? 1 : 2;
                } else if (sub_id == 6 || sub_id == 2) {
                    float shaft = fmaxf(fabsf(rx) - 0.055f, fabsf(ry - 0.14f) - 0.70f);
                    float head = fmaxf(fabsf(rx) - 0.36f, fabsf(ry + 0.48f) - 0.20f);
                    d = fminf(shaft, head);
                    part = (head < shaft) ? 1 : 2;
                } else {
                    float w = (sub_id == 5) ? 0.14f : (sub_id == 1 ? 0.05f : 0.095f);
                    float b_d = fmaxf(fabsf(rx) - w * (1.0f - fmaxf(0.0f, -ry) * 0.35f), fabsf(ry + 0.10f) - 0.62f);
                    float guard = fmaxf(fabsf(rx) - 0.26f, fabsf(ry - 0.42f) - 0.055f);
                    float grip = fmaxf(fabsf(rx) - 0.045f, fabsf(ry - 0.62f) - 0.18f);
                    d = fminf(b_d, fminf(guard, grip));
                    part = (b_d <= guard && b_d <= grip) ? 1 : 2;
                }
            } else if (cat == 1) {
                if (sub_id == 0) {
                    d = hypotf(nx / 0.52f, (ny + 0.05f) / 0.56f) - 1.0f;
                    if (fabsf(nx) < 0.25f && ny > 0.0f && ny < 0.16f) d = 0.08f;
                } else if (sub_id == 1) {
                    float body = fmaxf(fabsf(nx) - 0.48f, fabsf(ny) - 0.56f);
                    float paul = hypotf((fabsf(nx) - 0.48f) / 0.24f, (ny + 0.30f) / 0.24f) - 1.0f;
                    d = fminf(body, paul);
                } else if (sub_id == 2) {
                    float l1 = fmaxf(fabsf(nx + 0.22f) - 0.18f, fabsf(ny - 0.12f) - 0.52f);
                    float l2 = fmaxf(fabsf(nx - 0.22f) - 0.18f, fabsf(ny - 0.12f) - 0.52f);
                    float belt = fmaxf(fabsf(nx) - 0.44f, fabsf(ny + 0.42f) - 0.14f);
                    d = fminf(belt, fminf(l1, l2));
                } else if (sub_id == 3) {
                    d = fminf(hypotf((nx + 0.26f) / 0.22f, (ny - 0.12f) / 0.48f) - 1.0f,
                              hypotf((nx - 0.26f) / 0.22f, (ny - 0.12f) / 0.48f) - 1.0f);
                } else if (sub_id == 4) {
                    d = fminf(hypotf(nx / 0.36f, (ny - 0.10f) / 0.44f) - 1.0f,
                              fabsf(hypotf(nx / 0.18f, (ny + 0.52f) / 0.18f) - 1.0f) - 0.08f);
                } else {
                    float ang = atan2f(ny, nx), rad = hypotf(nx, ny);
                    d = fabsf(rad - (0.58f + 0.12f * sinf(ang * 8.0f)) * 0.72f) - 0.18f;
                }
                part = 1;
            } else {
                d = fmaxf(fabsf(nx), fabsf(ny)) - 0.84f;
                part = (hypotf(nx, ny) < 0.42f) ? 2 : 1;
            }

            if (d < 0.045f) {
                if (d > 0.0f) {
                    put_px(buf, sz, x, y, 8, 12, 22, 255);
                } else {
                    float l = 0.74f - nx * 0.36f - ny * 0.32f + (n - 0.5f) * 0.34f;
                    RGB cc = (part == 2) ? rgb(235, 185, 78) : mat;
                    put_px(buf, sz, x, y, cc.r * l, cc.g * l, cc.b * l, 255);
                }
            } else if (d < 0.20f) {
                float glow = (0.20f - d) / 0.20f;
                put_px(buf, sz, x, y, mat.r, mat.g, mat.b, glow * 72.0f);
            }
        }
    }
}

// =========================================================================
// BRIGHT NIGHT-VISION 3D SKY DOME & VOLUMETRIC 3D VFX TEXTURES
// =========================================================================

static void paint_skydome_tex(uint8_t *buf, int w, int h, int biome) {
    static const RGB zenith_c[6] = {
        {22, 46, 86}, {32, 28, 92}, {58, 18, 42}, {74, 24, 16}, {26, 52, 92}, {28, 44, 78}
    };
    static const RGB horizon_c[6] = {
        {78, 162, 224}, {108, 94, 225}, {178, 52, 96}, {235, 102, 44}, {96, 178, 232}, {182, 118, 68}
    };
    static const RGB aura_c[6] = {
        {86, 238, 255}, {165, 148, 255}, {248, 72, 128}, {255, 165, 62}, {108, 235, 255}, {255, 212, 96}
    };
    RGB zc = zenith_c[biome % 6];
    RGB hc = horizon_c[biome % 6];
    RGB ac = aura_c[biome % 6];
    uint32_t seed = (uint32_t)(biome * 409 + 19);

    for (int y = 0; y < h; y++) {
        float v = y / (float)(h - 1); // 0=zenith .. 1=bottom horizon
        float hband = clampf(powf(v, 1.35f), 0.0f, 1.0f);
        for (int x = 0; x < w; x++) {
            float u = x / (float)(w - 1);
            // Seamless periodic X via cosine/sine lookup on azimuth
            float ang = u * 2.0f * (float)M_PI;
            float sx = cosf(ang) * 2.4f + 4.0f;
            float sz = sinf(ang) * 2.4f + 4.0f;
            float n = fbm2d(sx, v * 3.5f + sz * 0.4f, seed, 4);
            float aur = powf(sinf(ang * 3.0f + n * 4.2f) * 0.5f + 0.5f, 2.0f)
                      * expf(-powf((v - 0.44f) * 4.5f, 2.0f));
            float star = (hash2d_f(x, y, seed + 17U) > 0.9965f && v < 0.65f) ? 1.0f : 0.0f;
            float ridge = 0.78f + 0.09f * fbm2d(sx * 2.2f, sz * 2.2f, seed + 77U, 3);

            float r = lerpf(zc.r, hc.r, hband) + ac.r * aur * 0.58f + star * 210.0f + n * 18.0f;
            float g = lerpf(zc.g, hc.g, hband) + ac.g * aur * 0.58f + star * 225.0f + n * 18.0f;
            float b = lerpf(zc.b, hc.b, hband) + ac.b * aur * 0.62f + star * 255.0f + n * 22.0f;

            if (v > ridge) {
                float df = clampf((v - ridge) * 7.0f, 0.0f, 1.0f);
                r = lerpf(hc.r * 0.65f, zc.r * 1.15f + 24.0f, df);
                g = lerpf(hc.g * 0.65f, zc.g * 1.15f + 26.0f, df);
                b = lerpf(hc.b * 0.70f, zc.b * 1.18f + 36.0f, df);
            }
            put_px(buf, w, x, y, r, g, b, 255.0f);
        }
    }
}

static void paint_vfx_3d_tex(uint8_t *buf, int sz, int kind) {
    // Rich saturated glowing ribbons for 3D spells (0=Ice Cyan, 1=Hellfire Orange, 2=Seraph Gold, 3=Sanguine Art Crimson)
    static const RGB cores[4] = {
        {42, 204, 255}, {255, 86, 22}, {255, 198, 38}, {220, 14, 48}
    };
    static const RGB edge_rim[4] = {
        {178, 245, 255}, {255, 212, 118}, {255, 246, 175}, {255, 68, 92}
    };
    RGB c = cores[kind % 4];
    RGB rc = edge_rim[kind % 4];
    uint32_t seed = (uint32_t)(kind * 521 + 33);
    for (int y = 0; y < sz; y++) {
        float v = y / (float)(sz - 1);
        float edge_fade = sinf(v * (float)M_PI);
        for (int x = 0; x < sz; x++) {
            float u = x / (float)(sz - 1);
            float streak = sinf((u * 14.0f + v * 7.0f) * (float)M_PI) * 0.5f + 0.5f;
            float n = fbm2d(u * 6.5f, v * 6.5f, seed, 3);
            float intensity = clampf((0.40f + streak * 0.45f + n * 0.35f) * (0.42f + 0.58f * edge_fade), 0.14f, 1.0f);
            float core_hi = powf(intensity, 2.2f);
            float r = lerpf(c.r * 0.48f, rc.r, core_hi);
            float g = lerpf(c.g * 0.48f, rc.g, core_hi);
            float b = lerpf(c.b * 0.48f, rc.b, core_hi);
            put_px(buf, sz, x, y, r, g, b, clampf(intensity * 255.0f, 38.0f, 255.0f));
        }
    }
}

#endif
