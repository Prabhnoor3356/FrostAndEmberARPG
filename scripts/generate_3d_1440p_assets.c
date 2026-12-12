#include "gen3d_common.h"
#include "gen3d_mesh.h"
#include "gen3d_tex.h"
#include "gen3d_fonts_audio.h"

#include <pthread.h>
#include <stdatomic.h>

static const char *G_ROOT = NULL;
static atomic_int G_COUNT = 0;

typedef struct {
    int worker_id;
    int num_workers;
} WorkerArg;

static void gen_pbr_trio(
    const char *dir, const char *prefix,
    int diff_sz, int spec_sz, int emis_sz,
    int pattern, RGB base_c, RGB acc_c, RGB glow_c, uint32_t seed,
    uint8_t *b_d, uint8_t *b_s, uint8_t *b_e
) {
    char p_d[512], p_s[512], p_e[512];
    snprintf(p_d, sizeof(p_d), "%s/%s_d.png", dir, prefix);
    paint_pbr_surface(b_d, NULL, NULL, diff_sz, pattern, base_c, acc_c, glow_c, seed);
    write_png_rgba(p_d, diff_sz, diff_sz, b_d);
    atomic_fetch_add(&G_COUNT, 1);

    if (spec_sz > 0) {
        snprintf(p_s, sizeof(p_s), "%s/%s_s.png", dir, prefix);
        paint_pbr_surface(NULL, b_s, NULL, spec_sz, pattern, base_c, acc_c, glow_c, seed);
        write_png_rgba(p_s, spec_sz, spec_sz, b_s);
        atomic_fetch_add(&G_COUNT, 1);
    }
    if (emis_sz > 0) {
        snprintf(p_e, sizeof(p_e), "%s/%s_e.png", dir, prefix);
        paint_pbr_surface(NULL, NULL, b_e, emis_sz, pattern, base_c, acc_c, glow_c, seed);
        write_png_rgba(p_e, emis_sz, emis_sz, b_e);
        atomic_fetch_add(&G_COUNT, 1);
    }
}

static void *worker_textures_and_audio(void *arg_ptr) {
    WorkerArg *wa = (WorkerArg *)arg_ptr;
    int wid = wa->worker_id;
    int nw = wa->num_workers;
    char dir[512], name[128], path[512];

    uint8_t *buf2560 = (uint8_t *)malloc(2560U * 1440U * 4U);
    uint8_t *buf2048 = (uint8_t *)malloc(2048U * 2048U * 4U);
    uint8_t *buf1440 = (uint8_t *)malloc(1440U * 1440U * 4U);
    uint8_t *buf1024 = (uint8_t *)malloc(1024U * 1024U * 4U);
    uint8_t *buf1024b = (uint8_t *)malloc(1024U * 1024U * 4U);
    uint8_t *buf512  = (uint8_t *)malloc(512U * 512U * 4U);

    // 1. 10 Studio 2560x1440 Backdrops
    snprintf(dir, sizeof(dir), "%s/backdrops", G_ROOT);
    for (int i = wid; i < 10; i += nw) {
        render_backdrop_1440p(buf2560, 2560, 1440, i);
        snprintf(path, sizeof(path), "%s/bg_%d.png", dir, i);
        write_png_rgba(path, 2560, 1440, buf2560);
        atomic_fetch_add(&G_COUNT, 1);
    }

    // 2. 24 Ray-Marched 1440x1440 Portraits (6 Races + 12 Bosses + 6 Pets)
    snprintf(dir, sizeof(dir), "%s/portraits", G_ROOT);
    for (int i = wid; i < 24; i += nw) {
        if (i < 6) {
            render_raymarched_portrait(buf1440, 1440, 0, i);
            snprintf(path, sizeof(path), "%s/race_%d.png", dir, i);
        } else if (i < 18) {
            render_raymarched_portrait(buf1440, 1440, 1, i - 6);
            snprintf(path, sizeof(path), "%s/boss_%d.png", dir, i - 6);
        } else {
            render_raymarched_portrait(buf1440, 1440, 2, i - 18);
            snprintf(path, sizeof(path), "%s/pet_%d.png", dir, i - 18);
        }
        write_png_rgba(path, 1440, 1440, buf1440);
        atomic_fetch_add(&G_COUNT, 1);
    }

    // 3. 12 Story Bosses PBR Maps (2048x2048 diffuse + 1024x1024 spec & emis)
    snprintf(dir, sizeof(dir), "%s/textures/bosses", G_ROOT);
    for (int b = wid; b < 12; b += nw) {
        RGB pri = (b >= 9) ? rgb(215, 58, 32) : (b <= 2 ? rgb(56, 188, 246)
            : rgb(85 + ((b * 59) % 150), 70 + ((b * 97) % 145), 115 + ((b * 131) % 130)));
        RGB acc = (b >= 9) ? rgb(255, 165, 52) : rgb(155, 228, 255);
        RGB glow = (b >= 9) ? rgb(255, 95, 22) : ((b >= 6 && b <= 8) ? rgb(244, 42, 85) : rgb(75, 225, 255));
        snprintf(name, sizeof(name), "boss_%d", b);
        gen_pbr_trio(dir, name, 2048, 1024, 1024, (b % 2 == 0) ? 3 : 1, pri, acc, glow, 5000U + (uint32_t)b * 97U, buf2048, buf1024, buf1024b);
    }

    // 4. 6 Biomes PBR Environment Maps (2048x2048 floor/wall/floor_alt + 1024x1024 pillar/ice/spec)
    static const RGB b_floor[6] = {
        {58, 108, 152}, {68, 72, 138}, {72, 44, 62}, {92, 42, 32}, {52, 76, 108}, {46, 62, 88}
    };
    static const RGB b_wall[6] = {
        {86, 135, 178}, {96, 102, 172}, {108, 62, 84}, {122, 56, 42}, {78, 104, 142}, {72, 88, 120}
    };
    static const RGB b_glow[6] = {
        {64, 215, 255}, {148, 128, 255}, {235, 48, 88}, {255, 112, 28}, {68, 205, 255}, {250, 175, 48}
    };
    snprintf(dir, sizeof(dir), "%s/textures/env", G_ROOT);
    for (int bi = wid; bi < 6; bi += nw) {
        RGB fl = b_floor[bi], fl2 = rgb(fl.r * 1.25f, fl.g * 1.25f, fl.b * 1.30f);
        RGB wl = b_wall[bi], wl2 = rgb(wl.r * 0.78f, wl.g * 0.82f, wl.b * 0.88f);
        RGB gl = b_glow[bi];
        snprintf(name, sizeof(name), "biome_%d_floor", bi);
        gen_pbr_trio(dir, name, 2048, 1024, 0, 0, fl, fl2, gl, 7100U + (uint32_t)bi * 31U, buf2048, buf1024, NULL);
        snprintf(name, sizeof(name), "biome_%d_floor_alt", bi);
        gen_pbr_trio(dir, name, 2048, 0, 0, 2, rgb(fl.r * 0.9f, fl.g * 1.05f, fl.b * 1.15f), fl2, gl, 7200U + (uint32_t)bi * 31U, buf2048, NULL, NULL);
        snprintf(name, sizeof(name), "biome_%d_wall", bi);
        gen_pbr_trio(dir, name, 2048, 1024, 0, 0, wl, wl2, gl, 7300U + (uint32_t)bi * 31U, buf2048, buf1024, NULL);
        snprintf(name, sizeof(name), "biome_%d_pillar", bi);
        gen_pbr_trio(dir, name, 1024, 1024, 0, 4, wl, fl2, gl, 7400U + (uint32_t)bi * 31U, buf1024, buf1024b, NULL);
        snprintf(name, sizeof(name), "biome_%d_ice", bi);
        gen_pbr_trio(dir, name, 1024, 512, 512, 2, rgb(64, 185, 240), rgb(195, 242, 255), rgb(72, 225, 255), 7500U + (uint32_t)bi * 31U, buf1024, buf512, buf512);
    }
    if (wid == 0) {
        gen_pbr_trio(dir, "spike", 1024, 512, 0, 1, rgb(148, 156, 168), rgb(225, 232, 242), rgb(255, 65, 65), 8001U, buf1024, buf512, NULL);
        gen_pbr_trio(dir, "portal", 1024, 1024, 1024, 4, rgb(42, 168, 228), rgb(165, 238, 255), rgb(56, 215, 255), 8002U, buf1024, buf1024b, buf1024b);
        snprintf(dir, sizeof(dir), "%s/textures/props", G_ROOT);
        gen_pbr_trio(dir, "chest", 1024, 1024, 1024, 1, rgb(138, 92, 48), rgb(245, 198, 65), rgb(250, 204, 21), 8100U, buf1024, buf1024b, buf1024b);
        gen_pbr_trio(dir, "shrine", 1024, 1024, 1024, 2, rgb(118, 148, 182), rgb(186, 235, 255), rgb(64, 218, 255), 8101U, buf1024, buf1024b, buf1024b);
        gen_pbr_trio(dir, "blue_gem", 1024, 1024, 1024, 2, rgb(45, 175, 248), rgb(215, 248, 255), rgb(78, 228, 255), 8102U, buf1024, buf1024b, buf1024b);
    }

    // 5. 6 Races PBR Skins (Base + Tier1 + Tier2 = 18 Armor Skins @2048 + Spec/Emis)
    snprintf(dir, sizeof(dir), "%s/textures/races", G_ROOT);
    for (int r = wid; r < 6; r += nw) {
        RGB pri = race_primary_c(r), acc = race_accent_c(r);
        snprintf(name, sizeof(name), "race_%d", r);
        gen_pbr_trio(dir, name, 2048, 1024, 512, 1, pri, acc, acc, 1000U + (uint32_t)r * 59U, buf2048, buf1024, buf512);
        // Armor Upgrade Skins (Tier 1 Runic & Tier 2 Mythic Gold)
        snprintf(name, sizeof(name), "race_%d_t1", r);
        gen_pbr_trio(dir, name, 2048, 0, 0, 4, rgb_lerp(pri, acc, 0.35f), rgb(225, 245, 255), acc, 1200U + (uint32_t)r * 59U, buf2048, NULL, NULL);
        snprintf(name, sizeof(name), "race_%d_t2", r);
        gen_pbr_trio(dir, name, 2048, 0, 0, 3, rgb_lerp(pri, rgb(250, 198, 48), 0.40f), rgb(255, 235, 155), rgb(255, 200, 50), 1400U + (uint32_t)r * 59U, buf2048, NULL, NULL);
    }

    // 6. 8 Enemies & 6 Pets & 15 Weapons & 6 Gear Slots PBR Maps
    snprintf(dir, sizeof(dir), "%s/textures/enemies", G_ROOT);
    for (int e = wid; e < 8; e += nw) {
        RGB base = rgb(75 + (e * 47) % 165, 88 + (e * 83) % 150, 122 + (e * 113) % 128);
        RGB acc = rgb(185, 225, 255);
        RGB glow = (e == 2 || e == 6) ? rgb(255, 105, 32) : ((e == 3 || e == 5) ? rgb(244, 52, 92) : rgb(68, 225, 255));
        snprintf(name, sizeof(name), "en_%d", e);
        gen_pbr_trio(dir, name, 1024, 1024, 512, (e % 2 == 0) ? 2 : 3, base, acc, glow, 3000U + (uint32_t)e * 73U, buf1024, buf1024b, buf512);
    }
    snprintf(dir, sizeof(dir), "%s/textures/pets", G_ROOT);
    for (int p = wid; p < 6; p += nw) {
        snprintf(name, sizeof(name), "pet_%d", p);
        gen_pbr_trio(dir, name, 1024, 0, 512, 2, race_primary_c(p), race_accent_c(p), race_accent_c(p), 3500U + (uint32_t)p * 41U, buf1024, NULL, buf512);
    }
    snprintf(dir, sizeof(dir), "%s/textures/weapons", G_ROOT);
    for (int w = wid; w < 15; w += nw) {
        RGB blade = rgb(188, 204, 222), acc = rgb(245, 204, 65), glow = rgb(95, 195, 255);
        if (w >= 4 && w <= 6) { blade = rgb(248, 102, 34); glow = rgb(255, 138, 32); }
        else if (w >= 7 && w <= 10) { blade = rgb(72, 212, 255); glow = rgb(125, 238, 255); }
        else if (w >= 11) { blade = rgb(118, 148, 196); glow = rgb(105, 210, 255); }
        snprintf(name, sizeof(name), "wpn_%d", w);
        gen_pbr_trio(dir, name, 2048, 512, 512, 1, blade, acc, glow, 4000U + (uint32_t)w * 67U, buf2048, buf512, buf512);
        // 3 variant finishes
        for (int v = 1; v <= 3; v++) {
            snprintf(name, sizeof(name), "wpn_%d_v%d", w, v);
            RGB vb = rgb_lerp(blade, rgb(250 - v * 40, 120 + v * 35, 80 + v * 50), 0.45f);
            gen_pbr_trio(dir, name, 2048, 0, 0, 1, vb, acc, glow, 4200U + (uint32_t)w * 67U + (uint32_t)v * 13U, buf2048, NULL, NULL);
        }
    }
    snprintf(dir, sizeof(dir), "%s/textures/gear", G_ROOT);
    for (int g = wid; g < 6; g += nw) {
        snprintf(name, sizeof(name), "gear_%d", g);
        gen_pbr_trio(dir, name, 1024, 512, 0, 1, rgb(142, 178, 224), rgb(248, 205, 72), rgb(64, 212, 255), 4800U + (uint32_t)g * 37U, buf1024, buf512, NULL);
    }

    // 7. 512x512 UI Inventory Icons & VFX Sprites
    snprintf(dir, sizeof(dir), "%s/weapons", G_ROOT);
    for (int idx = wid; idx < 15 * 8; idx += nw) {
        int a = idx / 8, v = idx % 8;
        paint_item_icon_512(buf512, 512, 0, a, v);
        snprintf(path, sizeof(path), "%s/wpn_%d_v%d.png", dir, a, v);
        write_png_rgba(path, 512, 512, buf512);
        atomic_fetch_add(&G_COUNT, 1);
    }
    snprintf(dir, sizeof(dir), "%s/gear", G_ROOT);
    for (int idx = wid; idx < 6 * 16; idx += nw) {
        int g = idx / 16, v = idx % 16;
        paint_item_icon_512(buf512, 512, 1, g, v);
        snprintf(path, sizeof(path), "%s/gear_%d_v%d.png", dir, g, v);
        write_png_rgba(path, 512, 512, buf512);
        atomic_fetch_add(&G_COUNT, 1);
    }
    snprintf(dir, sizeof(dir), "%s/ui", G_ROOT);
    for (int u = wid; u < 32; u += nw) {
        paint_item_icon_512(buf512, 512, 2, u, u);
        snprintf(path, sizeof(path), "%s/ui_%d.png", dir, u);
        write_png_rgba(path, 512, 512, buf512);
        atomic_fetch_add(&G_COUNT, 1);
    }
    snprintf(dir, sizeof(dir), "%s/vfx", G_ROOT);
    for (int idx = wid; idx < 32 * 8; idx += nw) {
        int fx = idx / 8, fr = idx % 8;
        paint_vfx_512(buf512, 512, fx, fr);
        snprintf(path, sizeof(path), "%s/fx_%d_f%d.png", dir, fx, fr);
        write_png_rgba(path, 512, 512, buf512);
        atomic_fetch_add(&G_COUNT, 1);
    }

    // 8. Studio Stereo BGM Tracks & HD SFX
    snprintf(dir, sizeof(dir), "%s/audio", G_ROOT);
    static const char *bgm_names[8] = {
        "bgm_menu", "bgm_hub", "bgm_frost", "bgm_vault",
        "bgm_crypt", "bgm_ember", "bgm_boss", "bgm_pvp"
    };
    for (int m = wid; m < 8; m += nw) {
        snprintf(path, sizeof(path), "%s/%s.wav", dir, bgm_names[m]);
        write_bgm_track(path, m, 92.0f);
        atomic_fetch_add(&G_COUNT, 1);
    }
    for (int s = wid; s < 64; s += nw) {
        snprintf(path, sizeof(path), "%s/sfx_%d.wav", dir, s);
        write_sfx_wav(path, s);
        atomic_fetch_add(&G_COUNT, 1);
    }

    free(buf2560);
    free(buf2048);
    free(buf1440);
    free(buf1024);
    free(buf1024b);
    free(buf512);
    return NULL;
}

int main(int argc, char **argv) {
    if (argc < 2) {
        fprintf(stderr, "Usage: %s <assets_dir>\n", argv[0]);
        return 1;
    }
    G_ROOT = argv[1];

    const char *subdirs[] = {
        "fonts", "models/races", "models/weapons", "models/gear",
        "models/enemies", "models/bosses", "models/pets", "models/env", "models/props",
        "textures/races", "textures/weapons", "textures/gear",
        "textures/enemies", "textures/bosses", "textures/pets", "textures/env", "textures/props",
        "portraits", "backdrops", "weapons", "gear", "vfx", "ui", "audio"
    };
    char dir[512], path[512];
    for (int i = 0; i < (int)(sizeof(subdirs) / sizeof(subdirs[0])); i++) {
        snprintf(dir, sizeof(dir), "%s/%s", G_ROOT, subdirs[i]);
        ensure_dir_recursive(dir);
    }

    printf("[1/3] Rasterizing Native 1440p TrueType Font Atlases via FreeType2...\n");
    fflush(stdout);
    const char *ttf_disp = "/system/fonts/CarroisGothicSC-Regular.ttf";
    const char *ttf_body = "/system/fonts/Roboto-Regular.ttf";
    char fnt_p[512], png_p[512];

    snprintf(fnt_p, sizeof(fnt_p), "%s/fonts/ui_large.fnt", G_ROOT);
    snprintf(png_p, sizeof(png_p), "%s/fonts/ui_large.png", G_ROOT);
    generate_fnt_atlas(ttf_disp, ttf_body, fnt_p, png_p, "ui_large.png", 74, 2048, 2048, 3);

    snprintf(fnt_p, sizeof(fnt_p), "%s/fonts/ui_med.fnt", G_ROOT);
    snprintf(png_p, sizeof(png_p), "%s/fonts/ui_med.png", G_ROOT);
    generate_fnt_atlas(ttf_body, ttf_disp, fnt_p, png_p, "ui_med.png", 46, 1024, 1024, 2);

    snprintf(fnt_p, sizeof(fnt_p), "%s/fonts/ui_small.fnt", G_ROOT);
    snprintf(png_p, sizeof(png_p), "%s/fonts/ui_small.png", G_ROOT);
    generate_fnt_atlas(ttf_body, ttf_disp, fnt_p, png_p, "ui_small.png", 32, 1024, 1024, 2);
    atomic_fetch_add(&G_COUNT, 6);

    printf("[2/3] Sculpting 68 Multi-Part Articulated 3D .f3d Meshes...\n");
    fflush(stdout);
    for (int r = 0; r < 6; r++) {
        snprintf(path, sizeof(path), "%s/models/races/race_%d.f3d", G_ROOT, r);
        sculpt_hero_race(path, r);
        atomic_fetch_add(&G_COUNT, 1);
    }
    for (int w = 0; w < 15; w++) {
        snprintf(path, sizeof(path), "%s/models/weapons/wpn_%d.f3d", G_ROOT, w);
        sculpt_weapon(path, w);
        atomic_fetch_add(&G_COUNT, 1);
    }
    for (int e = 0; e < 8; e++) {
        snprintf(path, sizeof(path), "%s/models/enemies/enemy_%d.f3d", G_ROOT, e);
        sculpt_enemy_or_boss(path, e, 0);
        atomic_fetch_add(&G_COUNT, 1);
    }
    for (int b = 0; b < 12; b++) {
        snprintf(path, sizeof(path), "%s/models/bosses/boss_%d.f3d", G_ROOT, b);
        sculpt_enemy_or_boss(path, b, 1);
        atomic_fetch_add(&G_COUNT, 1);
    }
    snprintf(dir, sizeof(dir), "%s/models", G_ROOT);
    sculpt_environment_and_props(dir);
    atomic_fetch_add(&G_COUNT, 27);

    printf("[3/3] Generating 1440p Backdrops, Ray-Marched Portraits, 2048p PBR Maps & Studio Audio (4 threads)...\n");
    fflush(stdout);
    const int NW = 4;
    pthread_t th[4];
    WorkerArg wa[4];
    for (int i = 0; i < NW; i++) {
        wa[i].worker_id = i;
        wa[i].num_workers = NW;
        pthread_create(&th[i], NULL, worker_textures_and_audio, &wa[i]);
    }
    for (int i = 0; i < NW; i++) {
        pthread_join(th[i], NULL);
    }

    printf("SUCCESS: Generated %d 3D & 1440p UHD assets in %s\n", atomic_load(&G_COUNT), G_ROOT);
    return 0;
}
