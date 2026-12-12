package com.frostember.game.graphics3d;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.VertexAttributes;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.attributes.BlendingAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.DepthTestAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.FloatAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.IntAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.TextureAttribute;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.utils.Disposable;
import com.frostember.game.entities.GameEntities;
import com.frostember.shared.model.*;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Manages 3D sculpted .f3d models, mipmapped PBR GPU textures (diffuse/specular/emissive)
 * under an LRU budget, and single-active 2560x1440 backdrop streaming.
 */
public class Assets3DRegistry implements Disposable {
    private static final int MAX_3D_TEXTURES = 64;

    private static final class CachedModel {
        final Model model;
        final List<F3dModelLoader.MatTexSpec> texSpecs;

        CachedModel(Model model, List<F3dModelLoader.MatTexSpec> texSpecs) {
            this.model = model;
            this.texSpecs = texSpecs;
        }
    }

    private final Map<String, CachedModel> modelCache = new HashMap<>();
    private final Map<String, Texture> texCache = new LinkedHashMap<String, Texture>(80, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Texture> eldest) {
            if (size() > MAX_3D_TEXTURES) {
                Texture t = eldest.getValue();
                if (t != null) t.dispose();
                return true;
            }
            return false;
        }
    };

    private Model fallbackModel;
    private Texture activeBackdrop;
    private int activeBackdropId = -1;

    private Model getFallbackModel() {
        if (fallbackModel == null) {
            ModelBuilder mb = new ModelBuilder();
            fallbackModel = mb.createBox(1.5f, 1.5f, 1.5f,
                new Material(ColorAttribute.createDiffuse(Color.CYAN), ColorAttribute.createSpecular(Color.WHITE)),
                VertexAttributes.Usage.Position | VertexAttributes.Usage.Normal);
        }
        return fallbackModel;
    }

    public boolean hasModel(String relPath) {
        return modelCache.containsKey(relPath);
    }

    public boolean hasTexture(String relPath) {
        return texCache.containsKey(relPath);
    }

    public Texture stageDecodedTexture(String relPath, Pixmap pm, boolean mipmap) {
        if (relPath == null || pm == null) return null;
        Texture existing = texCache.get(relPath);
        if (existing != null) {
            pm.dispose();
            return existing;
        }
        Texture tex = new Texture(pm, mipmap);
        pm.dispose();
        if (mipmap) {
            tex.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
        } else {
            tex.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        }
        tex.setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.Repeat);
        texCache.put(relPath, tex);
        return tex;
    }

    public void stageParsedModel(String relPath, F3dModelLoader.ParsedModel pm) {
        if (relPath == null || pm == null || modelCache.containsKey(relPath)) return;
        Model m = new Model(pm.data);
        CachedModel cm = new CachedModel(m, pm.texSpecs);
        applySpecTextures(m, pm.texSpecs);
        modelCache.put(relPath, cm);
    }

    public Texture getMipmappedTexture(String relPath) {
        if (relPath == null || relPath.isEmpty()) return null;
        Texture tex = texCache.get(relPath);
        if (tex == null) {
            try {
                FileHandle fh = Gdx.files.internal(relPath);
                if (!fh.exists()) return null;
                tex = new Texture(fh, true);
                tex.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
                tex.setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.Repeat);
                texCache.put(relPath, tex);
            } catch (Exception ignored) {
                return null;
            }
        }
        return tex;
    }

    public Texture getBackdrop(int idx) {
        int clamped = ((idx % 10) + 10) % 10;
        if (activeBackdrop != null && activeBackdropId == clamped) {
            return activeBackdrop;
        }
        if (activeBackdrop != null) {
            activeBackdrop.dispose();
            activeBackdrop = null;
        }
        activeBackdropId = clamped;
        try {
            FileHandle fh = Gdx.files.internal("backdrops/bg_" + clamped + ".png");
            if (fh.exists()) {
                activeBackdrop = new Texture(fh);
                activeBackdrop.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            }
        } catch (Exception ignored) {
        }
        return activeBackdrop;
    }

    private CachedModel loadCachedModel(String relPath) {
        CachedModel cm = modelCache.get(relPath);
        if (cm != null) return cm;
        try {
            FileHandle fh = Gdx.files.internal(relPath);
            if (fh.exists()) {
                F3dModelLoader.ParsedModel pm = F3dModelLoader.loadData(fh);
                Model m = new Model(pm.data);
                cm = new CachedModel(m, pm.texSpecs);
                applySpecTextures(m, pm.texSpecs);
                modelCache.put(relPath, cm);
                return cm;
            }
        } catch (Exception e) {
            Gdx.app.error("Assets3D", "Failed to load " + relPath, e);
        }
        return null;
    }

    private void applySpecTextures(Model m, List<F3dModelLoader.MatTexSpec> specs) {
        for (int i = 0; i < Math.min(specs.size(), m.materials.size); i++) {
            F3dModelLoader.MatTexSpec sp = specs.get(i);
            Material mat = m.materials.get(i);
            bindTextureSet(mat, sp.diffusePath, sp.specularPath, sp.emissivePath);
        }
    }

    public void bindTextureSet(Material mat, String diffPath, String specPath, String emisPath) {
        Texture kd = getMipmappedTexture(diffPath);
        if (kd != null) mat.set(TextureAttribute.createDiffuse(kd));
        Texture ks = getMipmappedTexture(specPath);
        if (ks != null) mat.set(TextureAttribute.createSpecular(ks));
        Texture ke = getMipmappedTexture(emisPath);
        if (ke != null) mat.set(TextureAttribute.createEmissive(ke));
    }

    public void refreshModelTextures(ModelInstance inst, List<F3dModelLoader.MatTexSpec> specs) {
        if (inst == null || specs == null) return;
        for (int i = 0; i < Math.min(specs.size(), inst.materials.size); i++) {
            F3dModelLoader.MatTexSpec sp = specs.get(i);
            bindTextureSet(inst.materials.get(i), sp.diffusePath, sp.specularPath, sp.emissivePath);
        }
    }

    public ModelInstance instantiate(String relPath) {
        CachedModel cm = loadCachedModel(relPath);
        if (cm == null) return new ModelInstance(getFallbackModel());
        ModelInstance inst = new ModelInstance(cm.model);
        refreshModelTextures(inst, cm.texSpecs);
        return inst;
    }

    public ModelInstance instantiateRaceHero(RaceType race, int armorTier) {
        int r = race != null ? race.ordinal() : 1;
        ModelInstance inst = instantiate("models/races/race_" + r + ".f3d");
        String diff = armorTier >= 2
            ? "textures/races/race_" + r + "_t2_d.png"
            : (armorTier == 1 ? "textures/races/race_" + r + "_t1_d.png" : "textures/races/race_" + r + "_d.png");
        Texture kd = getMipmappedTexture(diff);
        if (kd != null) {
            for (Material m : inst.materials) {
                m.set(TextureAttribute.createDiffuse(kd));
            }
        }
        return inst;
    }

    public ModelInstance instantiateWeapon(WeaponArchetype arch, int variant, Rarity rarity) {
        int a = arch != null ? Math.min(14, Math.max(0, arch.ordinal())) : 0;
        ModelInstance inst = instantiate("models/weapons/wpn_" + a + ".f3d");
        int v = Math.abs(variant) % 4;
        String diff = v == 0 ? "textures/weapons/wpn_" + a + "_d.png" : "textures/weapons/wpn_" + a + "_v" + v + "_d.png";
        Texture kd = getMipmappedTexture(diff);
        if (kd != null && inst.materials.size > 0) {
            inst.materials.get(0).set(TextureAttribute.createDiffuse(kd));
        }
        if (rarity != null && inst.materials.size > 0 && rarity.ordinal() >= Rarity.RARE.ordinal()) {
            Color rc = new Color(rarity.colorRgba);
            inst.materials.get(0).set(ColorAttribute.createEmissive(rc.r * 0.45f, rc.g * 0.45f, rc.b * 0.45f, 1f));
        }
        return inst;
    }

    public ModelInstance instantiateGearDrop(GearItem item) {
        if (item == null) return instantiate("models/props/blue_gem.f3d");
        if (item.slot == GearSlot.WEAPON || item.slot == GearSlot.SHIELD) {
            return instantiateWeapon(item.archetype, item.visualVariant, item.rarity);
        }
        int g = Math.max(0, Math.min(5, item.slot.ordinal() - 2));
        ModelInstance inst = instantiate("models/gear/gear_" + g + ".f3d");
        if (item.rarity != null && inst.materials.size > 0) {
            Color rc = new Color(item.rarity.colorRgba);
            inst.materials.get(0).set(ColorAttribute.createEmissive(rc.r * 0.35f, rc.g * 0.35f, rc.b * 0.35f, 1f));
        }
        return inst;
    }

    public ModelInstance instantiateEnemy(int idx) {
        return instantiate("models/enemies/enemy_" + (Math.abs(idx) % 8) + ".f3d");
    }

    public ModelInstance instantiateBoss(int bossId1Based) {
        int b = Math.max(0, Math.min(11, bossId1Based - 1));
        return instantiate("models/bosses/boss_" + b + ".f3d");
    }

    public ModelInstance instantiatePet(PetType pet) {
        int p = pet != null ? Math.min(5, pet.ordinal()) : 0;
        return instantiate("models/pets/pet_" + p + ".f3d");
    }

    public ModelInstance instantiateEnvTile(String envName, int biomeIdx, String texKind) {
        ModelInstance inst = instantiate("models/env/" + envName + ".f3d");
        int b = Math.max(0, Math.min(5, biomeIdx));
        if (texKind != null && inst.materials.size > 0) {
            String diff = "textures/env/biome_" + b + "_" + texKind + "_d.png";
            String spec = "textures/env/biome_" + b + "_" + texKind + "_s.png";
            String emis = texKind.equals("ice") ? "textures/env/biome_" + b + "_ice_e.png" : null;
            bindTextureSet(inst.materials.get(0), diff, spec, emis);
        }
        return inst;
    }

    public ModelInstance instantiateProp(String propName) {
        return instantiate("models/props/" + propName + ".f3d");
    }

    public ModelInstance instantiateSkyDome(int biomeIdx) {
        int b = Math.max(0, Math.min(5, biomeIdx));
        ModelInstance inst = instantiate("models/env/skydome.f3d");
        Texture skyTex = getMipmappedTexture("textures/env/sky_" + b + ".png");
        if (inst.materials.size > 0) {
            Material m = inst.materials.get(0);
            m.remove(TextureAttribute.Emissive);
            m.set(ColorAttribute.createEmissive(0f, 0f, 0f, 1f));
            m.set(IntAttribute.createCullFace(0));
            m.set(new DepthTestAttribute(GL20.GL_LEQUAL, false));
            if (skyTex != null) {
                m.set(TextureAttribute.createDiffuse(skyTex));
            }
        }
        return inst;
    }

    public ModelInstance instantiateVfx3D(GameEntities.Vfx3DEffect.Kind kind, int colorRgba) {
        String fname;
        int texIdx = 0;
        switch (kind) {
            case SLASH_CRESCENT: fname = "slash_crescent"; break;
            case VORTEX_TORNADO: fname = "vortex_spiral"; break;
            case ICE_ERUPTION: fname = "ice_eruption"; break;
            case FIRE_PILLAR: fname = "fire_pillar"; texIdx = 1; break;
            case DOME_BURST: fname = "dome_burst"; break;
            case SANGUINE_CLAW: fname = "sanguine_claw"; texIdx = 3; break;
            case SANGUINE_TENDRIL: fname = "sanguine_tendril"; texIdx = 3; break;
            case RING_SHOCKWAVE: fname = "ring_shockwave"; break;
            case METEOR_DROP: default: fname = "meteor_core"; texIdx = 1; break;
        }
        ModelInstance inst = instantiate("models/vfx/" + fname + ".f3d");
        Color c = new Color(colorRgba);
        if (c.r > 0.72f && c.r > c.g * 1.9f && c.r > c.b * 1.35f) texIdx = 3; // Sanguine Crimson Red
        else if (c.r > 0.85f && c.b < 0.45f) texIdx = 1; // Fire glow
        else if (c.r > 0.85f && c.g > 0.75f && c.b < 0.5f) texIdx = 2; // Gold

        Texture t = getMipmappedTexture("textures/vfx/vfx3d_" + texIdx + ".png");
        for (Material m : inst.materials) {
            m.set(new BlendingAttribute(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA, 0.90f));
            m.set(IntAttribute.createCullFace(0));
            m.set(new DepthTestAttribute(GL20.GL_LEQUAL, false));
            m.set(ColorAttribute.createDiffuse(c));
            m.set(ColorAttribute.createEmissive(c.r * 0.78f, c.g * 0.78f, c.b * 0.78f, 1f));
            if (t != null) {
                m.set(TextureAttribute.createDiffuse(t));
                m.set(TextureAttribute.createEmissive(t));
            }
        }
        return inst;
    }

    public void clearTextureCache() {
        for (Texture t : texCache.values()) {
            if (t != null) t.dispose();
        }
        texCache.clear();
    }

    @Override
    public void dispose() {
        clearTextureCache();
        if (activeBackdrop != null) {
            activeBackdrop.dispose();
            activeBackdrop = null;
        }
        for (CachedModel cm : modelCache.values()) {
            if (cm.model != null) cm.model.dispose();
        }
        modelCache.clear();
        if (fallbackModel != null) {
            fallbackModel.dispose();
            fallbackModel = null;
        }
    }
}
