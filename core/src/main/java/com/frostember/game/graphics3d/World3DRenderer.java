package com.frostember.game.graphics3d;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g3d.Environment;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.ModelBatch;
import com.badlogic.gdx.graphics.g3d.ModelCache;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.RenderableProvider;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.environment.DirectionalLight;
import com.badlogic.gdx.graphics.g3d.environment.DirectionalShadowLight;
import com.badlogic.gdx.graphics.g3d.environment.PointLight;
import com.badlogic.gdx.graphics.g3d.model.Node;
import com.badlogic.gdx.graphics.g3d.shaders.DefaultShader;
import com.badlogic.gdx.graphics.g3d.utils.DefaultShaderProvider;
import com.badlogic.gdx.graphics.g3d.utils.DepthShaderProvider;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.utils.Disposable;
import com.frostember.game.entities.GameEntities;
import com.frostember.shared.model.ElementType;
import com.frostember.shared.model.GearItem;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Core 2.5D / 3D rendering pipeline for Frost & Ember v2.0:
 * - PerspectiveCamera with configurable isometric-action pitch & zoom
 * - Real-time DirectionalShadowLight shadow mapping + dual directional lights
 * - 6 pooled dynamic PointLights (hero aura, spells, torches, shrines, drops)
 * - Chunked ModelCache 3D map geometry (floors, walls, pillars, ice, spikes)
 * - 3D interactive props, loot beams, telegraphed AoEs, and 1440p screen projection
 */
public class World3DRenderer implements Disposable {
    public static final int CHUNK_TILES = 16;

    public interface TileClassifier {
        int classify(int tx, int ty); // 0=void, 1=floor, 2=wall, 3=pillar, 4=ice, 5=spike
    }

    public final Assets3DRegistry assets;
    public final PerspectiveCamera cam;
    public final ModelBatch modelBatch;
    public ModelBatch shadowBatch;
    public DirectionalShadowLight shadowLight;
    public final Environment env;
    public final DirectionalLight keyLight;
    public final DirectionalLight rimLight;
    public final PointLight[] dynamicLights = new PointLight[6];
    private int nextDynamicLight = 1; // index 0 reserved for hero aura

    // Reusable prop & VFX instances
    private final ModelInstance propPortal;
    private final ModelInstance propChest;
    private final ModelInstance propShrine;
    private final ModelInstance propFountain;
    private final ModelInstance propForge;
    private final ModelInstance propBrazier;
    private final ModelInstance propGem;
    private final ModelInstance propPedestal;
    private final ModelInstance propIceLance;
    private final ModelInstance propAoeRing;

    private final Map<String, ModelInstance> lootModelCache = new HashMap<>();
    private final List<Vector2> lightSourcesStatic = new ArrayList<>();

    private ModelCache[][] mapChunks;
    private int chunkCols = 0, chunkRows = 0;

    private final Vector3 tmpV3 = new Vector3();
    private final Vector2 tmpV2 = new Vector2();
    private final Color tmpFog = new Color(0.04f, 0.08f, 0.14f, 1f);
    private boolean shadowsActive = true;

    @SuppressWarnings("deprecation")
    public World3DRenderer(Assets3DRegistry assets) {
        this.assets = assets;
        this.cam = new PerspectiveCamera(44f, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        this.cam.near = 1.5f;
        this.cam.far = 185f;
        this.cam.position.set(0f, 22f, 18f);
        this.cam.lookAt(0f, 0f, 0f);
        this.cam.update();

        DefaultShader.Config cfg = new DefaultShader.Config();
        cfg.numDirectionalLights = 2;
        cfg.numPointLights = 6;
        cfg.ignoreUnimplemented = true;
        this.modelBatch = new ModelBatch(new DefaultShaderProvider(cfg));

        try {
            this.shadowLight = new DirectionalShadowLight(1536, 1536, 52f, 52f, 2f, 92f);
            this.shadowLight.set(0.95f, 0.96f, 1.0f, -0.45f, -0.82f, -0.35f);
            this.shadowBatch = new ModelBatch(new DepthShaderProvider());
        } catch (Throwable ignored) {
            this.shadowLight = null;
            this.shadowBatch = null;
            this.shadowsActive = false;
        }

        this.env = new Environment();
        this.env.set(new ColorAttribute(ColorAttribute.AmbientLight, 0.44f, 0.50f, 0.64f, 1f));
        this.env.set(new ColorAttribute(ColorAttribute.Fog, tmpFog));

        this.keyLight = new DirectionalLight().set(0.92f, 0.94f, 1.0f, -0.45f, -0.82f, -0.35f);
        this.rimLight = new DirectionalLight().set(0.28f, 0.52f, 0.85f, 0.55f, -0.32f, 0.72f);
        if (this.shadowLight != null) {
            this.env.add(this.shadowLight);
            this.env.shadowMap = this.shadowLight;
        } else {
            this.env.add(this.keyLight);
        }
        this.env.add(this.rimLight);

        for (int i = 0; i < dynamicLights.length; i++) {
            dynamicLights[i] = new PointLight().set(0.35f, 0.85f, 1f, 0f, 4f, 0f, 0f);
            this.env.add(dynamicLights[i]);
        }

        this.propPortal = assets.instantiate("models/env/portal.f3d");
        this.propChest = assets.instantiateProp("chest");
        this.propShrine = assets.instantiateProp("shrine");
        this.propFountain = assets.instantiateProp("fountain");
        this.propForge = assets.instantiateProp("forge");
        this.propBrazier = assets.instantiateProp("brazier");
        this.propGem = assets.instantiateProp("blue_gem");
        this.propPedestal = assets.instantiateProp("pedestal");
        this.propIceLance = assets.instantiateProp("ice_lance");
        this.propAoeRing = assets.instantiateProp("aoe_ring");
    }

    public void setBiomeAtmosphere(int biomeIdx) {
        switch (Math.max(0, Math.min(5, biomeIdx))) {
            case 0: // Frost Caverns
                tmpFog.set(0.04f, 0.10f, 0.18f, 1f);
                rimLight.color.set(0.32f, 0.72f, 1.0f, 1f);
                break;
            case 1: // Glacial Vault
                tmpFog.set(0.06f, 0.06f, 0.20f, 1f);
                rimLight.color.set(0.55f, 0.52f, 1.0f, 1f);
                break;
            case 2: // Crimson Crypt
                tmpFog.set(0.14f, 0.04f, 0.10f, 1f);
                rimLight.color.set(0.95f, 0.28f, 0.45f, 1f);
                break;
            case 3: // Ember Citadel
                tmpFog.set(0.16f, 0.06f, 0.04f, 1f);
                rimLight.color.set(1.0f, 0.48f, 0.18f, 1f);
                break;
            case 4: // Town Hub Sanctuary
                tmpFog.set(0.05f, 0.10f, 0.17f, 1f);
                rimLight.color.set(0.45f, 0.78f, 1.0f, 1f);
                break;
            default: // PvP Colosseum
                tmpFog.set(0.08f, 0.08f, 0.14f, 1f);
                rimLight.color.set(0.95f, 0.62f, 0.25f, 1f);
                break;
        }
        env.set(new ColorAttribute(ColorAttribute.Fog, tmpFog));
    }

    public Color getClearColor() {
        return tmpFog;
    }

    public void buildMapChunks(int mapW, int mapH, int biomeIdx, TileClassifier classifier) {
        disposeChunks();
        lightSourcesStatic.clear();
        chunkCols = (mapW + CHUNK_TILES - 1) / CHUNK_TILES;
        chunkRows = (mapH + CHUNK_TILES - 1) / CHUNK_TILES;
        mapChunks = new ModelCache[chunkRows][chunkCols];

        ModelInstance fl0 = assets.instantiateEnvTile("floor", biomeIdx, "floor");
        ModelInstance fl1 = assets.instantiateEnvTile("floor", biomeIdx, "floor_alt");
        ModelInstance wl = assets.instantiateEnvTile("wall", biomeIdx, "wall");
        ModelInstance pil = assets.instantiateEnvTile("pillar", biomeIdx, "pillar");
        ModelInstance ice = assets.instantiateEnvTile("ice_patch", biomeIdx, "ice");
        ModelInstance spk = assets.instantiate("models/env/spike.f3d");

        float step = 4.0f; // 48 world px = 4.0 3D units
        for (int cy = 0; cy < chunkRows; cy++) {
            for (int cx = 0; cx < chunkCols; cx++) {
                boolean hasAny = false;
                for (int ty = cy * CHUNK_TILES; ty < Math.min(mapH, (cy + 1) * CHUNK_TILES) && !hasAny; ty++) {
                    for (int tx = cx * CHUNK_TILES; tx < Math.min(mapW, (cx + 1) * CHUNK_TILES); tx++) {
                        if (classifier.classify(tx, ty) != 0) { hasAny = true; break; }
                    }
                }
                if (!hasAny) continue;

                ModelCache mc = new ModelCache();
                mc.begin(cam);
                for (int ty = cy * CHUNK_TILES; ty < Math.min(mapH, (cy + 1) * CHUNK_TILES); ty++) {
                    for (int tx = cx * CHUNK_TILES; tx < Math.min(mapW, (cx + 1) * CHUNK_TILES); tx++) {
                        int kind = classifier.classify(tx, ty);
                        if (kind == 0) continue;
                        float x3 = (tx + 0.5f) * step;
                        float z3 = -(ty + 0.5f) * step;

                        if (kind == 2) {
                            wl.transform.idt().translate(x3, 0f, z3);
                            mc.add(wl);
                        } else {
                            ModelInstance f = ((tx + ty) % 3 == 0) ? fl1 : fl0;
                            f.transform.idt().translate(x3, 0f, z3);
                            mc.add(f);
                            if (kind == 3) {
                                pil.transform.idt().translate(x3, 0f, z3);
                                mc.add(pil);
                                if (((tx + ty) % 4) == 0) {
                                    lightSourcesStatic.add(new Vector2((tx + 0.5f) * 48f, (ty + 0.5f) * 48f));
                                }
                            } else if (kind == 4) {
                                ice.transform.idt().translate(x3, 0.02f, z3);
                                mc.add(ice);
                            } else if (kind == 5) {
                                spk.transform.idt().translate(x3, 0f, z3);
                                mc.add(spk);
                            }
                        }
                    }
                }
                mc.end();
                mapChunks[cy][cx] = mc;
            }
        }
    }

    public void updateCamera25D(
        float focusWx, float focusWy, float zoom, float pitchDeg,
        float shakeX, float shakeY
    ) {
        float x3 = (focusWx + shakeX) * Hero3DRig.WORLD_SCALE;
        float z3 = -(focusWy + shakeY) * Hero3DRig.WORLD_SCALE;
        float dist = 34.0f / Math.max(0.65f, Math.min(1.5f, zoom));
        float rad = (float) Math.toRadians(Math.max(30f, Math.min(72f, pitchDeg)));
        float camH = dist * (float) Math.sin(rad);
        float camBack = dist * (float) Math.cos(rad);

        cam.position.set(x3, camH, z3 + camBack);
        cam.lookAt(x3, 1.1f, z3);
        cam.up.set(0f, 1f, 0f);
        cam.update();
    }

    public void configureFrameLights(
        boolean shadowsEnabled, boolean dynLights,
        float heroWx, float heroWy, ElementType heroEl,
        float animTime
    ) {
        this.shadowsActive = shadowsEnabled && shadowLight != null && shadowBatch != null;
        if (this.shadowsActive) {
            if (!env.has(ColorAttribute.Fog)) env.set(new ColorAttribute(ColorAttribute.Fog, tmpFog));
            env.shadowMap = shadowLight;
            float hx = heroWx * Hero3DRig.WORLD_SCALE;
            float hz = -heroWy * Hero3DRig.WORLD_SCALE;
            shadowLight.update(tmpV3.set(hx, 0f, hz), shadowLight.direction);
        } else {
            env.shadowMap = null;
        }

        // Light 0: Hero dynamic glowing aura
        float hx = heroWx * Hero3DRig.WORLD_SCALE;
        float hz = -heroWy * Hero3DRig.WORLD_SCALE;
        if (dynLights) {
            if (heroEl == ElementType.FIRE_MELEE) {
                dynamicLights[0].set(1.0f, 0.52f, 0.18f, hx, 3.2f, hz, 34f);
            } else {
                dynamicLights[0].set(0.32f, 0.88f, 1.0f, hx, 3.2f, hz, 34f);
            }
        } else {
            dynamicLights[0].intensity = 0f;
        }

        for (int i = 1; i < dynamicLights.length; i++) {
            dynamicLights[i].intensity = 0f;
        }
        nextDynamicLight = 1;

        if (dynLights) {
            // Add closest static pillar torches automatically
            float pulse = 0.85f + 0.15f * (float) Math.sin(animTime * 7f);
            for (int i = 0; i < lightSourcesStatic.size() && nextDynamicLight < 4; i++) {
                Vector2 p = lightSourcesStatic.get(i);
                if (Math.hypot(p.x - heroWx, p.y - heroWy) < 420f) {
                    pushPointLight(p.x, p.y, 4.2f, 1.0f, 0.65f, 0.25f, 24f * pulse);
                }
            }
        }
    }

    public void pushPointLight(float wx, float wy, float h3, float r, float g, float b, float intensity) {
        if (nextDynamicLight >= dynamicLights.length) return;
        dynamicLights[nextDynamicLight++].set(r, g, b, wx * Hero3DRig.WORLD_SCALE, h3, -wy * Hero3DRig.WORLD_SCALE, intensity);
    }

    public boolean beginShadowPass() {
        if (!shadowsActive) return false;
        shadowLight.begin();
        shadowBatch.begin(shadowLight.getCamera());
        return true;
    }

    public void endShadowPass() {
        shadowBatch.end();
        shadowLight.end();
    }

    public void renderVisibleChunks(ModelBatch batch, float centerWx, float centerWy, boolean depthOnly) {
        if (mapChunks == null) return;
        int curCx = Math.max(0, Math.min(chunkCols - 1, (int) (centerWx / 48f) / CHUNK_TILES));
        int curCy = Math.max(0, Math.min(chunkRows - 1, (int) (centerWy / 48f) / CHUNK_TILES));
        for (int cy = Math.max(0, curCy - 1); cy <= Math.min(chunkRows - 1, curCy + 1); cy++) {
            for (int cx = Math.max(0, curCx - 1); cx <= Math.min(chunkCols - 1, curCx + 1); cx++) {
                ModelCache mc = mapChunks[cy][cx];
                if (mc != null) {
                    if (depthOnly) batch.render(mc);
                    else batch.render(mc, env);
                }
            }
        }
    }

    public void renderHubStation(String kind, float wx, float wy, float animTime) {
        float x3 = wx * Hero3DRig.WORLD_SCALE;
        float z3 = -wy * Hero3DRig.WORLD_SCALE;
        if ("PORTAL".equals(kind)) {
            propPortal.transform.idt().translate(x3, 0f, z3);
            Node ring = propPortal.getNode("portal_ring");
            if (ring != null) ring.rotation.setFromAxis(Vector3.X, animTime * 78f);
            propPortal.calculateTransforms();
            modelBatch.render(propPortal, env);
            pushPointLight(wx, wy, 3.0f, 0.25f, 0.88f, 1.0f, 38f);
        } else if ("FORGE".equals(kind)) {
            propForge.transform.idt().translate(x3, 0f, z3).rotate(Vector3.Y, -30f);
            modelBatch.render(propForge, env);
            pushPointLight(wx, wy, 2.4f, 1.0f, 0.48f, 0.15f, 34f);
        } else if ("ALTAR".equals(kind)) {
            propShrine.transform.idt().translate(x3, 0f, z3);
            Node cr = propShrine.getNode("crystal");
            if (cr != null) cr.rotation.setFromAxis(Vector3.Y, animTime * 65f);
            propShrine.calculateTransforms();
            modelBatch.render(propShrine, env);
            pushPointLight(wx, wy, 2.8f, 0.72f, 0.42f, 1.0f, 30f);
        } else {
            propChest.transform.idt().translate(x3, 0f, z3).rotate(Vector3.Y, 20f);
            Node lid = propChest.getNode("lid");
            if (lid != null) lid.rotation.setFromAxis(Vector3.Z, -55f);
            propChest.calculateTransforms();
            modelBatch.render(propChest, env);
        }
    }

    public void renderShrine(GameEntities.ShrineEntity sh, float animTime) {
        float x3 = sh.x * Hero3DRig.WORLD_SCALE;
        float z3 = -sh.y * Hero3DRig.WORLD_SCALE;
        if (sh.kind == GameEntities.ShrineEntity.Kind.EXIT_PORTAL) {
            propPortal.transform.idt().translate(x3, 0f, z3);
            Node ring = propPortal.getNode("portal_ring");
            if (ring != null) ring.rotation.setFromAxis(Vector3.X, animTime * 85f);
            propPortal.calculateTransforms();
            modelBatch.render(propPortal, env);
            pushPointLight(sh.x, sh.y, 3.2f, 0.28f, 0.90f, 1.0f, 40f);
        } else if (sh.kind == GameEntities.ShrineEntity.Kind.TREASURE_CHEST) {
            propChest.transform.idt().translate(x3, 0f, z3).rotate(Vector3.Y, -90f);
            Node lid = propChest.getNode("lid");
            if (lid != null) lid.rotation.setFromAxis(Vector3.Z, sh.used ? -78f : 0f);
            propChest.calculateTransforms();
            modelBatch.render(propChest, env);
        } else if (sh.kind == GameEntities.ShrineEntity.Kind.HEAL_FOUNTAIN) {
            propFountain.transform.idt().translate(x3, 0f, z3);
            modelBatch.render(propFountain, env);
            if (!sh.used) pushPointLight(sh.x, sh.y, 2.5f, 0.25f, 0.95f, 0.65f, 26f);
        } else {
            propShrine.transform.idt().translate(x3, 0f, z3);
            Node cr = propShrine.getNode("crystal");
            if (cr != null) cr.rotation.setFromAxis(Vector3.Y, animTime * 75f);
            propShrine.calculateTransforms();
            modelBatch.render(propShrine, env);
            if (!sh.used) pushPointLight(sh.x, sh.y, 2.6f, 0.32f, 0.85f, 1.0f, 28f);
        }
    }

    public void renderFloorLoot3D(float wx, float wy, GearItem item, int blueGems, float bobTime, float animTime) {
        float x3 = wx * Hero3DRig.WORLD_SCALE;
        float z3 = -wy * Hero3DRig.WORLD_SCALE;
        float bob = 0.55f + (float) Math.sin(bobTime * 4.5f) * 0.22f;

        if (blueGems > 0) {
            propGem.transform.idt().translate(x3, bob, z3).rotate(Vector3.Y, animTime * 110f).scale(0.85f, 0.85f, 0.85f);
            modelBatch.render(propGem, env);
        } else if (item != null) {
            Color rc = new Color(item.rarity.colorRgba);
            propAoeRing.transform.idt().translate(x3, 0.04f, z3).scale(1.1f, 1f, 1.1f);
            setRingColor(rc.r, rc.g, rc.b);
            modelBatch.render(propAoeRing, env);

            String key = item.slot.name() + "_" + item.archetype.name() + "_" + item.visualVariant + "_" + item.rarity.name();
            ModelInstance inst = lootModelCache.get(key);
            if (inst == null) {
                if (lootModelCache.size() > 36) lootModelCache.clear();
                inst = assets.instantiateGearDrop(item);
                lootModelCache.put(key, inst);
            }
            inst.transform.idt().translate(x3, bob + 0.35f, z3).rotate(Vector3.Y, animTime * 95f).rotate(Vector3.Z, -18f).scale(0.85f, 0.85f, 0.85f);
            modelBatch.render(inst, env);
        }
    }

    public void renderPet3D(com.frostember.shared.model.PetType pet, float wx, float wy, float aimDeg, float animTime) {
        if (pet == null) return;
        String key = "pet_" + pet.ordinal();
        ModelInstance inst = lootModelCache.get(key);
        if (inst == null) {
            inst = assets.instantiatePet(pet);
            lootModelCache.put(key, inst);
        }
        float hover = 0.95f + (float) Math.sin(animTime * 5f) * 0.24f;
        inst.transform.idt()
            .translate(wx * Hero3DRig.WORLD_SCALE, hover, -wy * Hero3DRig.WORLD_SCALE)
            .rotate(Vector3.Y, aimDeg)
            .scale(0.95f, 0.95f, 0.95f);
        modelBatch.render(inst, env);
    }

    public void renderBrazier(float wx, float wy, float animTime) {
        propBrazier.transform.idt().translate(wx * Hero3DRig.WORLD_SCALE, 0f, -wy * Hero3DRig.WORLD_SCALE).rotate(Vector3.Y, animTime * 30f);
        modelBatch.render(propBrazier, env);
    }

    public void renderPedestal(float wx, float wy, float scale) {
        propPedestal.transform.idt().translate(wx * Hero3DRig.WORLD_SCALE, 0f, -wy * Hero3DRig.WORLD_SCALE).scale(scale, scale, scale);
        modelBatch.render(propPedestal, env);
    }

    public void render3DVfx(
        List<GameEntities.TelegraphAoe> telegraphs,
        List<GameEntities.ProjectileEntity> projectiles,
        float animTime
    ) {
        for (GameEntities.TelegraphAoe t : telegraphs) {
            float prog = Math.min(1f, t.elapsed / Math.max(0.05f, t.duration));
            float x3 = t.x * Hero3DRig.WORLD_SCALE;
            float z3 = -t.y * Hero3DRig.WORLD_SCALE;
            float r3 = t.radius * Hero3DRig.WORLD_SCALE;
            if (t.element == ElementType.ICE_MAGIC) setRingColor(0.28f, 0.85f, 1.0f);
            else setRingColor(1.0f, 0.26f, 0.18f);

            propAoeRing.transform.idt().translate(x3, 0.05f, z3).scale(r3, 1.4f, r3);
            modelBatch.render(propAoeRing, env);
            propAoeRing.transform.idt().translate(x3, 0.08f, z3).scale(r3 * prog, 2.0f, r3 * prog);
            modelBatch.render(propAoeRing, env);
        }

        for (GameEntities.ProjectileEntity p : projectiles) {
            float x3 = p.x * Hero3DRig.WORLD_SCALE;
            float z3 = -p.y * Hero3DRig.WORLD_SCALE;
            float yaw = (float) Math.toDegrees(Math.atan2(p.vy, p.vx));
            propIceLance.transform.idt()
                .translate(x3, 1.35f, z3)
                .rotate(Vector3.Y, yaw)
                .rotate(Vector3.Z, -90f)
                .rotate(Vector3.Y, animTime * 360f)
                .scale(1.1f, 1.1f, 1.1f);
            modelBatch.render(propIceLance, env);
            if (p.fromPlayer) {
                pushPointLight(p.x, p.y, 1.5f, 0.35f, 0.88f, 1.0f, 18f);
            }
        }
    }

    private void setRingColor(float r, float g, float b) {
        if (propAoeRing.materials.size > 0) {
            Material m = propAoeRing.materials.get(0);
            m.set(ColorAttribute.createDiffuse(r, g, b, 1f));
            m.set(ColorAttribute.createEmissive(r, g, b, 1f));
        }
    }

    public Vector2 projectToStage(float wx, float height3D, float wy, Stage uiStage, Vector2 out) {
        tmpV3.set(wx * Hero3DRig.WORLD_SCALE, height3D, -wy * Hero3DRig.WORLD_SCALE);
        cam.project(tmpV3);
        // Check if behind camera
        if (tmpV3.z > 1.0f) {
            out.set(-9999f, -9999f);
            return out;
        }
        tmpV2.set(tmpV3.x, Gdx.graphics.getHeight() - tmpV3.y);
        uiStage.screenToStageCoordinates(tmpV2);
        out.set(tmpV2);
        return out;
    }

    public Vector2 pickWorldPlane(float screenX, float screenY, Vector2 outWorld) {
        com.badlogic.gdx.math.collision.Ray ray = cam.getPickRay(screenX, screenY);
        if (Math.abs(ray.direction.y) < 1e-4f) {
            outWorld.set(0f, 0f);
            return outWorld;
        }
        float t = -ray.origin.y / ray.direction.y;
        float x3 = ray.origin.x + ray.direction.x * t;
        float z3 = ray.origin.z + ray.direction.z * t;
        outWorld.set(x3 / Hero3DRig.WORLD_SCALE, -z3 / Hero3DRig.WORLD_SCALE);
        return outWorld;
    }

    public void resize(int w, int h) {
        cam.viewportWidth = w;
        cam.viewportHeight = h;
        cam.update();
    }

    public void disposeChunks() {
        if (mapChunks != null) {
            for (int cy = 0; cy < chunkRows; cy++) {
                for (int cx = 0; cx < chunkCols; cx++) {
                    if (mapChunks[cy][cx] != null) mapChunks[cy][cx].dispose();
                }
            }
            mapChunks = null;
        }
    }

    @Override
    public void dispose() {
        disposeChunks();
        lootModelCache.clear();
        if (modelBatch != null) modelBatch.dispose();
        if (shadowBatch != null) shadowBatch.dispose();
        if (shadowLight != null) shadowLight.dispose();
    }
}
