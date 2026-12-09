package com.frostember.game.assets;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.Disposable;

import java.io.ByteArrayOutputStream;
import java.util.EnumMap;
import java.util.Map;

/**
 * Generates procedural PCM WAV sound effects at startup so the game has tactile
 * audio feedback with zero external media files.
 */
public class ProceduralAudio implements Disposable {
    public enum Sfx {
        SLASH,
        FIRE_SLASH,
        ICE_CAST,
        SHATTER,
        DASH,
        PARRY,
        PICKUP_GEM,
        LEVEL_UP,
        HIT,
        BOSS_ROAR
    }

    private final Map<Sfx, Sound> sounds = new EnumMap<>(Sfx.class);
    private boolean enabled = true;
    private float masterVol = 0.8f;
    private float sfxVol = 0.85f;

    public ProceduralAudio() {
        try {
            FileHandle dir = Gdx.files.local("sfx_cache");
            if (!dir.exists()) dir.mkdirs();

            loadOrBuild(dir, Sfx.SLASH, synthSweep(520f, 180f, 0.11f, true, false));
            loadOrBuild(dir, Sfx.FIRE_SLASH, synthSweep(390f, 110f, 0.17f, true, true));
            loadOrBuild(dir, Sfx.ICE_CAST, synthSweep(980f, 520f, 0.15f, false, false));
            loadOrBuild(dir, Sfx.SHATTER, synthSweep(1400f, 340f, 0.16f, true, true));
            loadOrBuild(dir, Sfx.DASH, synthSweep(260f, 760f, 0.12f, true, false));
            loadOrBuild(dir, Sfx.PARRY, synthChime(880f, 1320f, 0.20f));
            loadOrBuild(dir, Sfx.PICKUP_GEM, synthChime(784f, 1175f, 0.14f));
            loadOrBuild(dir, Sfx.LEVEL_UP, synthChime(523f, 1046f, 0.32f));
            loadOrBuild(dir, Sfx.HIT, synthSweep(220f, 75f, 0.09f, true, false));
            loadOrBuild(dir, Sfx.BOSS_ROAR, synthSweep(160f, 52f, 0.38f, true, true));
        } catch (Exception ignored) {
        }
    }

    public void updateSettings(boolean enabled, float masterVol, float sfxVol) {
        this.enabled = enabled;
        this.masterVol = masterVol;
        this.sfxVol = sfxVol;
    }

    public void play(Sfx sfx) {
        play(sfx, 1.0f);
    }

    public void play(Sfx sfx, float pitch) {
        if (!enabled) return;
        Sound s = sounds.get(sfx);
        if (s != null) {
            float vol = Math.max(0f, Math.min(1f, masterVol * sfxVol));
            if (vol > 0.01f) {
                s.play(vol, pitch, 0f);
            }
        }
    }

    private void loadOrBuild(FileHandle dir, Sfx sfx, byte[] wavBytes) {
        FileHandle f = dir.child(sfx.name().toLowerCase() + ".wav");
        if (!f.exists()) {
            f.writeBytes(wavBytes, false);
        }
        sounds.put(sfx, Gdx.audio.newSound(f));
    }

    private static byte[] synthSweep(float fStart, float fEnd, float duration, boolean addNoise, boolean harsh) {
        int sr = 22050;
        int samples = (int) (sr * duration);
        short[] pcm = new short[samples];
        double phase = 0.0;
        long seed = 12345L;

        for (int i = 0; i < samples; i++) {
            float t = i / (float) samples;
            float freq = fStart + (fEnd - fStart) * t;
            phase += 2.0 * Math.PI * freq / sr;
            double osc = harsh ? Math.signum(Math.sin(phase)) * 0.65 : Math.sin(phase);
            if (addNoise) {
                seed = seed * 1664525L + 1013904223L;
                double noise = ((seed >> 16) & 0xFFFF) / 32768.0 - 1.0;
                osc = osc * 0.68 + noise * 0.32;
            }
            float env = (1f - t) * (1f - t);
            pcm[i] = (short) (osc * env * 18000);
        }
        return encodeWav(pcm, sr);
    }

    private static byte[] synthChime(float f1, float f2, float duration) {
        int sr = 22050;
        int samples = (int) (sr * duration);
        short[] pcm = new short[samples];
        double p1 = 0, p2 = 0;
        for (int i = 0; i < samples; i++) {
            float t = i / (float) samples;
            float f = t < 0.45f ? f1 : f2;
            p1 += 2.0 * Math.PI * f / sr;
            p2 += 2.0 * Math.PI * (f * 1.5f) / sr;
            double v = Math.sin(p1) * 0.7 + Math.sin(p2) * 0.3;
            float env = (1f - t);
            pcm[i] = (short) (v * env * 18000);
        }
        return encodeWav(pcm, sr);
    }

    private static byte[] encodeWav(short[] pcm, int sampleRate) {
        int dataLen = pcm.length * 2;
        ByteArrayOutputStream out = new ByteArrayOutputStream(44 + dataLen);
        try {
            out.write("RIFF".getBytes("US-ASCII"));
            writeIntLE(out, 36 + dataLen);
            out.write("WAVEfmt ".getBytes("US-ASCII"));
            writeIntLE(out, 16);
            writeShortLE(out, (short) 1);
            writeShortLE(out, (short) 1);
            writeIntLE(out, sampleRate);
            writeIntLE(out, sampleRate * 2);
            writeShortLE(out, (short) 2);
            writeShortLE(out, (short) 16);
            out.write("data".getBytes("US-ASCII"));
            writeIntLE(out, dataLen);
            for (short s : pcm) {
                writeShortLE(out, s);
            }
        } catch (Exception ignored) {
        }
        return out.toByteArray();
    }

    private static void writeIntLE(ByteArrayOutputStream o, int v) {
        o.write(v & 0xFF);
        o.write((v >> 8) & 0xFF);
        o.write((v >> 16) & 0xFF);
        o.write((v >> 24) & 0xFF);
    }

    private static void writeShortLE(ByteArrayOutputStream o, short v) {
        o.write(v & 0xFF);
        o.write((v >> 8) & 0xFF);
    }

    @Override
    public void dispose() {
        for (Sound s : sounds.values()) {
            s.dispose();
        }
        sounds.clear();
    }
}
