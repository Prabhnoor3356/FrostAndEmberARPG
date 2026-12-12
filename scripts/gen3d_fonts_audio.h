#ifndef GEN3D_FONTS_AUDIO_H
#define GEN3D_FONTS_AUDIO_H

#include "gen3d_common.h"
#include <ft2build.h>
#include FT_FREETYPE_H

static int generate_fnt_atlas(
    const char *ttf_path,
    const char *fallback_ttf,
    const char *out_fnt_path,
    const char *out_png_path,
    const char *png_basename,
    int px_size,
    int tex_w,
    int tex_h,
    int outline_px
) {
    FT_Library ft;
    if (FT_Init_FreeType(&ft) != 0) return -1;
    FT_Face face = NULL;
    if (FT_New_Face(ft, ttf_path, 0, &face) != 0) {
        if (!fallback_ttf || FT_New_Face(ft, fallback_ttf, 0, &face) != 0) {
            FT_Done_FreeType(ft);
            return -1;
        }
    }
    FT_Set_Pixel_Sizes(face, 0, (FT_UInt)px_size);

    uint8_t *atlas = (uint8_t *)calloc((size_t)tex_w * tex_h * 4, 1);
    FILE *fnt = fopen(out_fnt_path, "w");
    if (!fnt || !atlas) {
        free(atlas);
        if (fnt) fclose(fnt);
        FT_Done_Face(face);
        FT_Done_FreeType(ft);
        return -1;
    }

    int ascender = (int)(face->size->metrics.ascender >> 6);
    int descender = (int)(face->size->metrics.descender >> 6);
    int line_h = (int)(face->size->metrics.height >> 6);
    if (line_h < px_size) line_h = (int)(px_size * 1.25f);
    if (ascender <= 0) ascender = px_size;

    fprintf(fnt, "info face=\"FrostUI\" size=%d bold=1 italic=0 charset=\"\" unicode=1 stretchH=100 smooth=1 aa=1 padding=2,2,2,2 spacing=4,4 outline=%d\n",
            px_size, outline_px);
    fprintf(fnt, "common lineHeight=%d base=%d scaleW=%d scaleH=%d pages=1 packed=0 alphaChnl=0 redChnl=4 greenChnl=4 blueChnl=4\n",
            line_h + outline_px * 2, ascender + outline_px, tex_w, tex_h);
    fprintf(fnt, "page id=0 file=\"%s\"\n", png_basename);
    fprintf(fnt, "chars count=95\n");

    int cursor_x = 6, cursor_y = 6, row_max_h = 0;

    for (int ch = 32; ch <= 126; ch++) {
        if (FT_Load_Char(face, (FT_ULong)ch, FT_LOAD_RENDER) != 0) {
            fprintf(fnt, "char id=%d x=0 y=0 width=0 height=0 xoffset=0 yoffset=0 xadvance=%d page=0 chnl=15\n",
                    ch, px_size / 3);
            continue;
        }
        FT_GlyphSlot g = face->glyph;
        int gw = (int)g->bitmap.width;
        int gh = (int)g->bitmap.rows;
        int xadv = (int)(g->advance.x >> 6);
        if (gw == 0 || gh == 0 || ch == 32) {
            fprintf(fnt, "char id=%d x=0 y=0 width=0 height=0 xoffset=0 yoffset=0 xadvance=%d page=0 chnl=15\n",
                    ch, xadv > 0 ? xadv : px_size / 3);
            continue;
        }

        int pad = outline_px + 1;
        int cw = gw + pad * 2;
        int chh = gh + pad * 2;

        if (cursor_x + cw + 4 >= tex_w) {
            cursor_x = 6;
            cursor_y += row_max_h + 6;
            row_max_h = 0;
        }
        if (cursor_y + chh + 4 >= tex_h) break;
        if (chh > row_max_h) row_max_h = chh;

        // First pass: dark outline border
        if (outline_px > 0) {
            for (int oy = -outline_px; oy <= outline_px; oy++) {
                for (int ox = -outline_px; ox <= outline_px; ox++) {
                    if (ox * ox + oy * oy > outline_px * outline_px + 1) continue;
                    for (int y = 0; y < gh; y++) {
                        for (int x = 0; x < gw; x++) {
                            uint8_t a = g->bitmap.buffer[y * g->bitmap.pitch + x];
                            if (a < 16) continue;
                            int dx = cursor_x + pad + x + ox;
                            int dy = cursor_y + pad + y + oy;
                            float alpha = (a / 255.0f) * 0.88f;
                            blend_px(atlas, tex_w, tex_h, dx, dy, 8, 12, 20, alpha);
                        }
                    }
                }
            }
        }

        // Second pass: crisp bright white glyph body (tintable via LabelStyle color)
        for (int y = 0; y < gh; y++) {
            for (int x = 0; x < gw; x++) {
                uint8_t a = g->bitmap.buffer[y * g->bitmap.pitch + x];
                if (a == 0) continue;
                int dx = cursor_x + pad + x;
                int dy = cursor_y + pad + y;
                float fg = a / 255.0f;
                float shade = 248.0f + 7.0f * (1.0f - (float)y / (float)(gh + 1));
                blend_px(atlas, tex_w, tex_h, dx, dy, shade, shade, 255.0f, fg);
            }
        }

        int xoff = g->bitmap_left - pad;
        int yoff = ascender - g->bitmap_top;
        fprintf(fnt, "char id=%d x=%d y=%d width=%d height=%d xoffset=%d yoffset=%d xadvance=%d page=0 chnl=15\n",
                ch, cursor_x, cursor_y, cw, chh, xoff, yoff, xadv + (outline_px > 0 ? 1 : 0));

        cursor_x += cw + 5;
    }
    (void)descender;

    fclose(fnt);
    write_png_rgba(out_png_path, tex_w, tex_h, atlas);
    free(atlas);
    FT_Done_Face(face);
    FT_Done_FreeType(ft);
    return 0;
}

static void write_wav_hdr(FILE *f, uint32_t data_bytes, int sample_rate, int channels) {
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

static void write_bgm_track(const char *path, int track_idx, float seconds) {
    const int sr = 44100;
    uint32_t frames = (uint32_t)(sr * seconds);
    FILE *f = fopen(path, "wb");
    if (!f) return;
    write_wav_hdr(f, frames * 4U, sr, 2);

    static const float roots[8] = {110.0f, 130.81f, 98.0f, 87.31f, 123.47f, 146.83f, 82.41f, 116.54f};
    static const float mode_scales[4][4] = {
        {1.0f, 1.1892f, 1.3348f, 1.4983f}, // Aeolian minor heroics
        {1.0f, 1.1225f, 1.4142f, 1.4983f}, // Dark frost dungeon
        {1.0f, 1.0595f, 1.3348f, 1.4983f}, // Phrygian boss epic
        {1.0f, 1.2599f, 1.4983f, 1.7818f}  // PvP intense arena
    };
    int mode = track_idx % 4;
    float base_f = roots[track_idx % 8];
    double p_bass = 0, p_sub = 0, p_pad1 = 0, p_pad2 = 0, p_arp = 0, p_lead = 0;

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
            int step = (int)(t * 8.0f) % 8;
            float chord = mode_scales[mode][(bar / 2) % 4];
            float arp_note = mode_scales[mode][step % 4] * (step >= 4 ? 4.0f : 2.0f);
            float lead_note = mode_scales[mode][(bar + step / 2) % 4] * 3.0f;

            p_sub  += 2.0 * M_PI * (base_f * 0.5f * chord) / sr;
            p_bass += 2.0 * M_PI * (base_f * chord) / sr;
            p_pad1 += 2.0 * M_PI * (base_f * chord * 1.4983f) / sr;
            p_pad2 += 2.0 * M_PI * (base_f * chord * 2.0f) / sr;
            p_arp  += 2.0 * M_PI * (base_f * chord * arp_note * 0.5f) / sr;
            p_lead += 2.0 * M_PI * (base_f * lead_note) / sr;

            float beat_ph = fmodf(t * 2.0f, 1.0f);
            float kick = (beat_ph < 0.14f) ? sinf(2.0f * (float)M_PI * (128.0f - beat_ph * 540.0f) * beat_ph) * expf(-beat_ph * 22.0f) : 0.0f;

            rng = rng * 1664525U + 1013904223U;
            float n0 = (((rng >> 16) & 0xFFFF) / 32768.0f - 1.0f);
            float hat = (fmodf(t * 4.0f, 1.0f) < 0.045f) ? n0 * 0.10f : 0.0f;
            float snare_ph = fmodf(t * 2.0f + 0.5f, 1.0f);
            float snare = (snare_ph < 0.12f) ? n0 * 0.18f * expf(-snare_ph * 28.0f) : 0.0f;

            float arp_env = expf(-fmodf(t * 8.0f, 1.0f) * 3.8f);
            float section_swell = 0.72f + 0.28f * sinf(t * 0.35f);

            double bass_s = (sin(p_sub) * 0.24 + sin(p_bass) * 0.20 + sin(p_bass * 2.0) * 0.05);
            double pad_s  = (sin(p_pad1) * 0.14 + sin(p_pad2) * 0.10) * section_swell;
            double arp_s  = (sin(p_arp) * 0.14 + sin(p_arp * 2.0) * 0.05) * arp_env;
            double lead_s = sin(p_lead) * 0.08 * (0.5 + 0.5 * sin(t * 1.2f));

            double l = bass_s + pad_s + arp_s + lead_s + kick * 0.32 + hat + snare;
            double r = bass_s + cos(p_pad1) * 0.14 + sin(p_pad2 + 0.3) * 0.10 * section_swell + arp_s * 0.9 - hat + snare * 0.85 + sin(p_lead + 0.5) * 0.08;

            float fade = 1.0f;
            if (t < 0.3f) fade = t / 0.3f;
            else if (t > seconds - 0.3f) fade = (seconds - t) / 0.3f;

            chunk[i * 2]     = (int16_t)(clampf((float)(l * fade), -0.95f, 0.95f) * 23500.0f);
            chunk[i * 2 + 1] = (int16_t)(clampf((float)(r * fade), -0.95f, 0.95f) * 23500.0f);
        }
        fwrite(chunk, sizeof(int16_t), batch * 2U, f);
        pos += batch;
    }
    fclose(f);
}

static void write_sfx_wav(const char *path, int idx) {
    const int sr = 44100;
    float dur = 0.65f + (idx % 5) * 0.22f;
    uint32_t frames = (uint32_t)(sr * dur);
    FILE *f = fopen(path, "wb");
    if (!f) return;
    write_wav_hdr(f, frames * 4U, sr, 2);

    float f0 = 190.0f + (idx % 16) * 65.0f;
    float f1 = (idx % 3 == 0) ? f0 * 0.28f : (idx % 3 == 1 ? f0 * 1.85f : f0 * 0.65f);
    double ph = 0, ph2 = 0;
    uint32_t rng = 98765U + (uint32_t)idx * 53U;
    int16_t *pcm = (int16_t *)malloc((size_t)frames * 4U);
    for (uint32_t i = 0; i < frames; i++) {
        float t = i / (float)frames;
        float fq = f0 + (f1 - f0) * t;
        ph += 2.0 * M_PI * fq / sr;
        ph2 += 2.0 * M_PI * (fq * 1.498f) / sr;
        rng = rng * 1664525U + 1013904223U;
        double noise = (((rng >> 16) & 0xFFFF) / 32768.0 - 1.0) * 0.25;
        float env = (1.0f - t) * (1.0f - t);
        double sig = (sin(ph) * 0.62 + sin(ph2) * 0.22 + noise) * env;
        pcm[i * 2] = (int16_t)(clampf((float)sig, -0.95f, 0.95f) * 22000.0f);
        pcm[i * 2 + 1] = (int16_t)(clampf((float)(sig * 0.94), -0.95f, 0.95f) * 22000.0f);
    }
    fwrite(pcm, sizeof(int16_t), frames * 2U, f);
    free(pcm);
    fclose(f);
}

#endif
