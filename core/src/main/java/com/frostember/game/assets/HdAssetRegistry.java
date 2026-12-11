package com.frostember.game.assets;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Music;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Disposable;
import com.frostember.shared.model.*;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Streams 1,180+ UHD PNG sprites, portraits, tiles, VFX frames, and stereo WAV music/SFX
 * lazily from internal Android assets using a bounded LRU GPU cache to prevent OOM.
 */
public class HdAssetRegistry implements Disposable {
    private static final int MAX_CACHED_TEXTURES = 180;

    private final PixelSpriteGenerator fallback;
    private final Map<String, Texture> portraitCache = new HashMap<>();
    private final Map<String, TextureRegion> regionCache = new HashMap<>();
    private final Map<String, Texture> texCache = new LinkedHashMap<String, Texture>(220, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Texture> eldest) {
            if (size() > MAX_CACHED_TEXTURES) {
                regionCache.remove(eldest.getKey());
                Texture t = eldest.getValue();
                if (t != null) t.dispose();
                return true;
            }
            return false;
        }
    };
    private final Map<Integer, Sound> hdSfxCache = new HashMap<>();

    private Music currentMusic;
    private String currentTrackName = "";
    private boolean audioEnabled = true;
    private float masterVol = 0.8f;
    private float musicVol = 0.65f;
    private float sfxVol = 0.85f;

    public HdAssetRegistry(PixelSpriteGenerator fallback) {
        this.fallback = fallback;
    }

    public void updateAudioSettings(boolean enabled, float master, float music, float sfx) {
        this.audioEnabled = enabled;
        this.masterVol = master;
        this.musicVol = music;
        this.sfxVol = sfx;
        if (currentMusic != null) {
            float v = enabled ? Math.max(0f, Math.min(1f, master * music)) : 0f;
            currentMusic.setVolume(v);
        }
    }

    public void playMusic(String trackBaseName) {
        if (trackBaseName == null || trackBaseName.equals(currentTrackName)) return;
        currentTrackName = trackBaseName;
        if (currentMusic != null) {
            try {
                currentMusic.stop();
                currentMusic.dispose();
            } catch (Exception ignored) {}
            currentMusic = null;
        }
        try {
            FileHandle fh = Gdx.files.internal("audio/" + trackBaseName + ".wav");
            if (fh.exists()) {
                currentMusic = Gdx.audio.newMusic(fh);
                currentMusic.setLooping(true);
                float v = audioEnabled ? Math.max(0f, Math.min(1f, masterVol * musicVol)) : 0f;
                currentMusic.setVolume(v);
                currentMusic.play();
            }
        } catch (Exception ignored) {
        }
    }

    public void playHdSfx(int idx, float pitch) {
        if (!audioEnabled) return;
        float vol = Math.max(0f, Math.min(1f, masterVol * sfxVol));
        if (vol <= 0.01f) return;
        try {
            Sound s = hdSfxCache.get(idx);
            if (s == null && hdSfxCache.size() < 24) {
                FileHandle fh = Gdx.files.internal("audio/sfx_" + (idx % 64) + ".wav");
                if (fh.exists()) {
                    s = Gdx.audio.newSound(fh);
                    hdSfxCache.put(idx, s);
                }
            }
            if (s != null) {
                s.play(vol, pitch, 0f);
            }
        } catch (Exception ignored) {
        }
    }

    private TextureRegion loadCached(String relPath, TextureRegion fb) {
        return loadFromMap(relPath, fb, texCache);
    }

    private TextureRegion loadPortraitCached(String relPath, TextureRegion fb) {
        return loadFromMap(relPath, fb, portraitCache);
    }

    private TextureRegion loadFromMap(String relPath, TextureRegion fb, Map<String, Texture> map) {
        Texture tex = map.get(relPath);
        if (tex == null) {
            try {
                FileHandle fh = Gdx.files.internal(relPath);
                if (!fh.exists()) return fb;
                tex = new Texture(fh);
                tex.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
                map.put(relPath, tex);
                TextureRegion reg = new TextureRegion(tex);
                regionCache.put(relPath, reg);
                return reg;
            } catch (Exception e) {
                return fb;
            }
        }
        TextureRegion reg = regionCache.get(relPath);
        if (reg == null || reg.getTexture() != tex) {
            reg = new TextureRegion(tex);
            regionCache.put(relPath, reg);
        }
        return reg;
    }

    public TextureRegion getRacePortrait(RaceType race) {
        return loadPortraitCached("portraits/race_" + race.ordinal() + ".png", fallback.raceSprites.get(race));
    }

    public TextureRegion getBossPortrait(int level1To12) {
        int idx = Math.max(0, Math.min(11, level1To12 - 1));
        return loadPortraitCached("portraits/boss_" + idx + ".png", fallback.bossSprite);
    }

    public TextureRegion getPetPortrait(PetType pet) {
        return loadPortraitCached("portraits/pet_" + pet.ordinal() + ".png", fallback.shrineFrost);
    }

    public TextureRegion getRaceFrame(RaceType race, int state, int frame) {
        int s = Math.max(0, Math.min(3, state));
        int f = ((frame % 8) + 8) % 8;
        return loadCached("races/race_" + race.ordinal() + "_s" + s + "_f" + f + ".png", fallback.raceSprites.get(race));
    }

    public TextureRegion getWeaponTexture(WeaponArchetype arch, int variant) {
        int a = Math.min(15, arch.ordinal());
        int v = ((variant % 8) + 8) % 8;
        return loadCached("weapons/wpn_" + a + "_v" + v + ".png", fallback.weaponIcons.get(arch));
    }

    public TextureRegion getGearTexture(GearItem item) {
        if (item == null) return fallback.whitePixel;
        if (item.slot == GearSlot.WEAPON || item.slot == GearSlot.SHIELD) {
            return getWeaponTexture(item.archetype, item.visualVariant);
        }
        int cat = Math.max(0, Math.min(5, item.slot.ordinal() - 2));
        int maxV = (cat == 1) ? 28 : (cat >= 4 ? 30 : 24);
        int v = ((item.visualVariant % maxV) + maxV) % maxV;
        return loadCached("gear/gear_" + cat + "_v" + v + ".png", fallback.weaponIcons.get(item.archetype));
    }

    public TextureRegion getVfxFrame(int fxId, int frame) {
        int id = ((fxId % 32) + 32) % 32;
        int f = ((frame % 8) + 8) % 8;
        return loadCached("vfx/fx_" + id + "_f" + f + ".png", fallback.circleGlow);
    }

    public TextureRegion getEnemyFrame(int enemyKindOrd, int frame) {
        int e = ((enemyKindOrd % 8) + 8) % 8;
        int f = ((frame % 8) + 8) % 8;
        return loadCached("enemies/en_" + e + "_f" + f + ".png", fallback.enemyKnight);
    }

    public TextureRegion getBossFrame(int level1To12, int frame) {
        int b = Math.max(0, Math.min(11, level1To12 - 1));
        int f = ((frame % 8) + 8) % 8;
        return loadCached("enemies/boss_" + b + "_f" + f + ".png", fallback.bossSprite);
    }

    public TextureRegion getTile(int tileIdx) {
        int t = ((tileIdx % 96) + 96) % 96;
        return loadCached("tiles/tile_" + t + ".png", fallback.tileFloor);
    }

    public TextureRegion getUiIcon(int uiIdx) {
        int u = ((uiIdx % 96) + 96) % 96;
        return loadCached("ui/ui_" + u + ".png", fallback.blueGem);
    }

    @Override
    public void dispose() {
        if (currentMusic != null) {
            try {
                currentMusic.stop();
                currentMusic.dispose();
            } catch (Exception ignored) {}
            currentMusic = null;
        }
        for (Sound s : hdSfxCache.values()) {
            try { s.dispose(); } catch (Exception ignored) {}
        }
        hdSfxCache.clear();
        for (Texture t : portraitCache.values()) {
            try { t.dispose(); } catch (Exception ignored) {}
        }
        portraitCache.clear();
        for (Texture t : texCache.values()) {
            try { t.dispose(); } catch (Exception ignored) {}
        }
        texCache.clear();
        regionCache.clear();
    }
}
