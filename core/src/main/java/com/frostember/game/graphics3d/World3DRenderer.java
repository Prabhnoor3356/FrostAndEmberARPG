package com.frostember.game.graphics3d;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.g3d.Environment;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.ModelBatch;
import com.badlogic.gdx.graphics.g3d.ModelCache;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.attributes.BlendingAttribute;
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
 * Full 3D & Free-Look Third-Person World Renderer:
 * - Moveable 360-degree orbit camera (yaw + pitch + wall-spring avoidance + camera-relative movement)
 * - Full-3D luminous SkyDome surrounding the entire arena/dungeon
 * - Bright Night-Vision lighting + dynamic PointLights + optional 1024x1024 PCF real-time shadows
 * - Chunked ModelCache geometry, 3D Props/Loot, and 6 Volumetric Additive 3D Spell Meshes
 */
public class World3DRenderer implements Disposable {
    public static final int CHUNK_TILES = 16;

    public interface TileClassifier {
        int classify(int tx, int ty); // 0=void, 1=floor, 2=wall, 3=pillar, 4=ice, 5=spike
    }

    public interface SolidChecker {
        boolean isWallAtWorld(float wx, float wy);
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
    private int nextDynamicLight = 1;

    // Live camera orbit state
    public float camYawDeg = 0f;

    private ModelInstance skyDome;
    private final ModelInstance propPortal;
    private final ModelInstance propChest;
    private final ModelInstance propShrine;
    private final ModelInstance propFountain;
    private final ModelInstance propForge;
    private final ModelInstance propBrazier;
    private final ModelInstance propGem;
    private final ModelInstance propPedestal;
    private final ModelInstance propIceLance;
    private final ModelInstance propRedShard;
    private final ModelInstance ringIce;
    private final ModelInstance ringFire;
    private final ModelInstance ringGold;
    private final ModelInstance ringViolet;
    private final ModelInstance ringEmerald;
    private final Map<Integer, ModelInstance> vfx3dPool = new HashMap<>();

    private final Map<String, ModelInstance> lootModelCache = new HashMap<>();
    private final List<Vector2> lightSourcesStatic = new ArrayList<>();

    private ModelCache[][] mapChunks;
    private int chunkCols = 0, chunkRows = 0;

    private final Vector3 tmpV3 = new Vector3();
    private final Vector2 tmpV2 = new Vector2();
    private final Color tmpFog = new Color(0.10f, 0.15f, 0.24f, 1f);
    private boolean shadowsActive = true;
    private boolean disposed = false;

    @SuppressWarnings("deprecation")
    public World3DRenderer(Assets3DRegistry assets) {
        this.assets = assets;
        this.cam = new PerspectiveCamera(52f, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        this.cam.near = 0.8f;
        this.cam.far = 260f;
        this.cam.position.set(0f, 8f, 14f);
        this.cam.lookAt(0f, 2f, 0f);
        this.cam.update();

        DefaultShader.Config cfg = new DefaultShader.Config();
        cfg.numDirectionalLights = 2;
        cfg.numPointLights = 6;
        cfg.ignoreUnimplemented = true;
        this.modelBatch = new ModelBatch(new DefaultShaderProvider(cfg));

        try {
            this.shadowLight = new DirectionalShadowLight(1024, 1024, 48f, 48f, 2f, 90f);
            this.shadowLight.set(0.76f, 0.78f, 0.84f, -0.48f, -0.82f, -0.35f);
            this.shadowBatch = new ModelBatch(new DepthShaderProvider());
        } catch (Throwable ignored) {
            this.shadowLight = null;
            this.shadowBatch = null;
            this.shadowsActive = false;
        }

        this.env = new Environment();
        this.env.set(new ColorAttribute(ColorAttribute.AmbientLight, 0.36f, 0.40f, 0.48f, 1f));

        this.keyLight = new DirectionalLight().set(0.76f, 0.78f, 0.84f, -0.48f, -0.82f, -0.35f);
        this.rimLight = new DirectionalLight().set(0.34f, 0.46f, 0.64f, 0.55f, -0.32f, 0.72f);
        if (this.shadowLight != null) {
            this.env.add(this.shadowLight);
            this.env.shadowMap = this.shadowLight;
        } else {
            this.env.add(this.keyLight);
        }
        this.env.add(this.rimLight);

        for (int i = 0; i < dynamicLights.length; i++) {
            dynamicLights[i] = new PointLight().set(0.55f, 0.90f, 1f, 0f, 4f, 0f, 0f);
            this.env.add(dynamicLights[i]);
        }

        this.skyDome = assets.instantiateSkyDome(0);
        this.propPortal = assets.instantiate("models/env/portal.f3d");
        this.propChest = assets.instantiateProp("chest");
        this.propShrine = assets.instantiateProp("shrine");
        this.propFountain = assets.instantiateProp("fountain");
        this.propForge = assets.instantiateProp("forge");
        this.propBrazier = assets.instantiateProp("brazier");
        this.propGem = assets.instantiateProp("blue_gem");
        this.propPedestal = assets.instantiateProp("pedestal");
        this.propIceLance = assets.instantiateProp("ice_lance");
        this.propRedShard = assets.instantiateProp("ice_lance");
        for (Material m : this.propRedShard.materials) {
            m.set(ColorAttribute.createDiffuse(1.0f, 0.14f, 0.28f, 1f));
            m.set(ColorAttribute.createEmissive(0.85f, 0.08f, 0.18f, 1f));
        }
        this.ringIce = buildColoredRing(assets, 0.28f, 0.92f, 1.0f);
        this.ringFire = buildColoredRing(assets, 1.0f, 0.34f, 0.20f);
        this.ringGold = buildColoredRing(assets, 1.0f, 0.84f, 0.28f);
        this.ringViolet = buildColoredRing(assets, 0.84f, 0.45f, 1.0f);
        this.ringEmerald = buildColoredRing(assets, 0.32f, 0.96f, 0.56f);
    }

    private static ModelInstance buildColoredRing(Assets3DRegistry assets, float r, float g, float b) {
        ModelInstance inst = assets.instantiateProp("aoe_ring");
        if (inst.materials.size > 0) {
            Material m = inst.materials.get(0);
            m.set(ColorAttribute.createDiffuse(r, g, b, 1f));
            m.set(ColorAttribute.createEmissive(r, g, b, 1f));
        }
        return inst;
    }

    private ModelInstance pickRingForRgba(int rgba) {
        int r = (rgba >>> 24) & 0xFF;
        int g = (rgba >>> 16) & 0xFF;
        int b = (rgba >>> 8) & 0xFF;
        if (r > 210 && g > 180 && b < 130) return ringGold;
        if (r > 200 && b < 130) return ringFire;
        if (g > 200 && r < 150) return ringEmerald;
        if (b > 200 && g > 170) return ringIce;
        return ringViolet;
    }

    public void setBiomeAtmosphere(int biomeIdx) {
        int bi = Math.max(0, Math.min(5, biomeIdx));
        this.skyDome = assets.instantiateSkyDome(bi);
        switch (bi) {
            case 0:
                tmpFog.set(0.14f, 0.24f, 0.36f, 1f);
                rimLight.color.set(0.55f, 0.85f, 1.0f, 1f);
                break;
            case 1:
                tmpFog.set(0.16f, 0.16f, 0.38f, 1f);
                rimLight.color.set(0.68f, 0.65f, 1.0f, 1f);
                break;
            case 2:
                tmpFog.set(0.28f, 0.12f, 0.20f, 1f);
                rimLight.color.set(1.0f, 0.45f, 0.62f, 1f);
                break;
            case 3:
                tmpFog.set(0.32f, 0.16f, 0.12f, 1f);
                rimLight.color.set(1.0f, 0.62f, 0.32f, 1f);
                break;
            case 4:
                tmpFog.set(0.14f, 0.22f, 0.34f, 1f);
                rimLight.color.set(0.60f, 0.85f, 1.0f, 1f);
                break;
            default:
                tmpFog.set(0.16f, 0.18f, 0.28f, 1f);
                rimLight.color.set(1.0f, 0.72f, 0.38f, 1f);
                break;
        }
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

        float step = 4.0f;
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

    /**
     * Converts screen-space joystick (joyX, joyY) into world-space direction
     * relative to current camYawDeg so character movement always matches camera look direction!
     */
    public void transformJoystickToWorld(float joyX, float joyY, Vector2 outWorldDir) {
        float yawRad = (float) Math.toRadians(camYawDeg);
        float fwdX = (float) Math.sin(yawRad);
        float fwdZ = -(float) Math.cos(yawRad);
        float rightX = -fwdZ;
        float rightZ = fwdX;

        float dx3 = joyX * rightX + joyY * fwdX;
        float dz3 = joyX * rightZ + joyY * fwdZ;
        outWorldDir.set(dx3, -dz3);
    }

    public float getCameraForwardWorldAngle() {
        float yawRad = (float) Math.toRadians(camYawDeg);
        float fwdX = (float) Math.sin(yawRad);
        float fwdZ = -(float) Math.cos(yawRad);
        return (float) Math.atan2(-fwdZ, fwdX);
    }

    public void updateOrbitCamera(
        float focusWx, float focusWy, float zoom, float pitchDeg, float yawDeg,
        float shakeX, float shakeY, SolidChecker wallCheck
    ) {
        this.camYawDeg = yawDeg;
        float x3 = (focusWx + shakeX) * Hero3DRig.WORLD_SCALE;
        float z3 = -(focusWy + shakeY) * Hero3DRig.WORLD_SCALE;
        float targetY3 = 2.0f;

        float clampedPitch = Math.max(12f, Math.min(68f, pitchDeg));
        float pitchRad = (float) Math.toRadians(clampedPitch);
        float yawRad = (float) Math.toRadians(yawDeg);

        float fwdX = (float) Math.sin(yawRad);
        float fwdZ = -(float) Math.cos(yawRad);

        // Distance smoothly blends from close 3rd-person orbit (~14 units) to elevated view (~26 units)
        float baseDist = (clampedPitch < 40f)
            ? 14.5f + (clampedPitch - 14f) * 0.22f
            : 20.5f + (clampedPitch - 40f) * 0.35f;
        float maxDist = baseDist / Math.max(0.65f, Math.min(1.5f, zoom));

        // Spring-arm wall obstruction check so walls never cover hero in 3rd-person view
        float actualDist = maxDist;
        if (wallCheck != null) {
            float cosP = (float) Math.cos(pitchRad);
            float sinP = (float) Math.sin(pitchRad);
            for (float d = 3.5f; d <= maxDist; d += 1.2f) {
                float sx3 = x3 - fwdX * (d * cosP);
                float sy3 = targetY3 + d * sinP;
                float sz3 = z3 - fwdZ * (d * cosP);
                if (sy3 < 5.0f && wallCheck.isWallAtWorld(sx3 / Hero3DRig.WORLD_SCALE, -sz3 / Hero3DRig.WORLD_SCALE)) {
                    actualDist = Math.max(3.8f, d - 1.0f);
                    break;
                }
            }
        }

        float horizDist = actualDist * (float) Math.cos(pitchRad);
        float camH = targetY3 + actualDist * (float) Math.sin(pitchRad);
        cam.position.set(x3 - fwdX * horizDist, camH, z3 - fwdZ * horizDist);
        cam.lookAt(x3, targetY3, z3);
        cam.up.set(0f, 1f, 0f);
        cam.update();
    }

    public void configureFrameLights(
        boolean shadowsEnabled, boolean dynLights, boolean nightVision,
        float heroWx, float heroWy, ElementType heroEl, float animTime
    ) {
        if (disposed) return;
        this.shadowsActive = shadowsEnabled && shadowLight != null && shadowLight.getFrameBuffer() != null && shadowBatch != null;
        if (nightVision) {
            // Crisp Night-Vision balance: visible rooms/walls/shadows without blowing out textures to white!
            env.set(new ColorAttribute(ColorAttribute.AmbientLight, 0.36f, 0.40f, 0.48f, 1f));
            env.remove(ColorAttribute.Fog);
        } else {
            env.set(new ColorAttribute(ColorAttribute.AmbientLight, 0.24f, 0.27f, 0.35f, 1f));
            env.set(new ColorAttribute(ColorAttribute.Fog, tmpFog));
        }

        if (this.shadowsActive) {
            env.shadowMap = shadowLight;
            float hx = heroWx * Hero3DRig.WORLD_SCALE;
            float hz = -heroWy * Hero3DRig.WORLD_SCALE;
            shadowLight.update(tmpV3.set(hx, 0f, hz), shadowLight.direction);
        } else {
            env.shadowMap = null;
        }

        float hx = heroWx * Hero3DRig.WORLD_SCALE;
        float hz = -heroWy * Hero3DRig.WORLD_SCALE;
        if (nightVision) {
            dynamicLights[0].set(0.90f, 0.94f, 1.0f, hx, 6.5f, hz, 16f);
        } else if (dynLights) {
            if (heroEl == ElementType.FIRE_MELEE) {
                dynamicLights[0].set(1.0f, 0.56f, 0.22f, hx, 5.5f, hz, 15f);
            } else {
                dynamicLights[0].set(0.40f, 0.86f, 1.0f, hx, 5.5f, hz, 15f);
            }
        } else {
            dynamicLights[0].intensity = 0f;
        }

        for (int i = 1; i < dynamicLights.length; i++) {
            dynamicLights[i].intensity = 0f;
        }
        nextDynamicLight = 1;

        if (dynLights) {
            float pulse = 0.88f + 0.12f * (float) Math.sin(animTime * 7f);
            for (int i = 0; i < lightSourcesStatic.size() && nextDynamicLight < 4; i++) {
                Vector2 p = lightSourcesStatic.get(i);
                if (Math.hypot(p.x - heroWx, p.y - heroWy) < 440f) {
                    pushPointLight(p.x, p.y, 4.8f, 1.0f, 0.68f, 0.30f, 12f * pulse);
                }
            }
        }
    }

    public void pushPointLight(float wx, float wy, float h3, float r, float g, float b, float intensity) {
        if (nextDynamicLight >= dynamicLights.length) return;
        dynamicLights[nextDynamicLight++].set(r, g, b, wx * Hero3DRig.WORLD_SCALE, h3, -wy * Hero3DRig.WORLD_SCALE, intensity);
    }

    public boolean beginShadowPass() {
        if (disposed || !shadowsActive || shadowLight == null || shadowLight.getFrameBuffer() == null || shadowBatch == null) {
            return false;
        }
        shadowLight.begin();
        shadowBatch.begin(shadowLight.getCamera());
        return true;
    }

    public void endShadowPass() {
        if (disposed || shadowBatch == null || shadowLight == null) return;
        shadowBatch.end();
        shadowLight.end();
    }

    public void renderSkyDome() {
        if (skyDome == null) return;
        skyDome.transform.idt().translate(cam.position.x, -10f, cam.position.z);
        modelBatch.render(skyDome);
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
            pushPointLight(wx, wy, 3.0f, 0.35f, 0.92f, 1.0f, 18f);
        } else if ("FORGE".equals(kind)) {
            propForge.transform.idt().translate(x3, 0f, z3).rotate(Vector3.Y, -30f);
            modelBatch.render(propForge, env);
            pushPointLight(wx, wy, 2.4f, 1.0f, 0.55f, 0.22f, 16f);
        } else if ("ALTAR".equals(kind)) {
            propShrine.transform.idt().translate(x3, 0f, z3);
            Node cr = propShrine.getNode("crystal");
            if (cr != null) cr.rotation.setFromAxis(Vector3.Y, animTime * 65f);
            propShrine.calculateTransforms();
            modelBatch.render(propShrine, env);
            pushPointLight(wx, wy, 2.8f, 0.78f, 0.52f, 1.0f, 15f);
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
            if (ring != null) ring.rotation.setFromAxis(Vector3.X, animTime * 110f);
            propPortal.calculateTransforms();
            modelBatch.render(propPortal, env);
            // Glowing vortex core inside portal archway
            ringIce.transform.idt().translate(x3, 2.6f, z3).rotate(Vector3.Z, 90f).rotate(Vector3.Y, animTime * 90f).scale(1.45f, 1.45f, 1.45f);
            modelBatch.render(ringIce, env);
            pushPointLight(sh.x, sh.y, 3.2f, 0.32f, 0.94f, 1.0f, 20f);
        } else if (sh.kind == GameEntities.ShrineEntity.Kind.TREASURE_CHEST) {
            propChest.transform.idt().translate(x3, 0f, z3).rotate(Vector3.Y, -90f);
            Node lid = propChest.getNode("lid");
            if (lid != null) lid.rotation.setFromAxis(Vector3.Z, sh.used ? -78f : 0f);
            propChest.calculateTransforms();
            modelBatch.render(propChest, env);
        } else if (sh.kind == GameEntities.ShrineEntity.Kind.HEAL_FOUNTAIN) {
            propFountain.transform.idt().translate(x3, 0f, z3);
            modelBatch.render(propFountain, env);
            if (!sh.used) pushPointLight(sh.x, sh.y, 2.5f, 0.30f, 0.98f, 0.70f, 15f);
        } else {
            propShrine.transform.idt().translate(x3, 0f, z3);
            Node cr = propShrine.getNode("crystal");
            if (cr != null) cr.rotation.setFromAxis(Vector3.Y, animTime * 75f);
            propShrine.calculateTransforms();
            modelBatch.render(propShrine, env);
            if (!sh.used) pushPointLight(sh.x, sh.y, 2.6f, 0.38f, 0.88f, 1.0f, 16f);
        }
    }

    public void renderFloorLoot3D(float wx, float wy, GearItem item, int blueGems, float bobTime, float animTime) {
        float x3 = wx * Hero3DRig.WORLD_SCALE;
        float z3 = -wy * Hero3DRig.WORLD_SCALE;
        float bob = 0.55f + (float) Math.sin(bobTime * 4.5f) * 0.22f;

        if (blueGems > 0) {
            propGem.transform.idt().translate(x3, bob, z3).rotate(Vector3.Y, animTime * 110f).scale(0.9f, 0.9f, 0.9f);
            modelBatch.render(propGem, env);
        } else if (item != null) {
            ModelInstance ring = pickRingForRgba(item.rarity.colorRgba);
            ring.transform.idt().translate(x3, 0.05f, z3).scale(1.15f, 1f, 1.15f);
            modelBatch.render(ring, env);

            String key = item.slot.name() + "_" + item.archetype.name() + "_" + item.visualVariant + "_" + item.rarity.name();
            ModelInstance inst = lootModelCache.get(key);
            if (inst == null) {
                if (lootModelCache.size() > 36) lootModelCache.clear();
                inst = assets.instantiateGearDrop(item);
                lootModelCache.put(key, inst);
            }
            inst.transform.idt().translate(x3, bob + 0.35f, z3).rotate(Vector3.Y, animTime * 95f).rotate(Vector3.Z, -18f).scale(0.88f, 0.88f, 0.88f);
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
        float hover = 1.05f + (float) Math.sin(animTime * 5f) * 0.24f;
        inst.transform.idt()
            .translate(wx * Hero3DRig.WORLD_SCALE, hover, -wy * Hero3DRig.WORLD_SCALE)
            .rotate(Vector3.Y, aimDeg)
            .scale(0.95f, 0.95f, 0.95f);
        modelBatch.render(inst, env);
    }

    public void renderPedestal(float wx, float wy, float scale) {
        propPedestal.transform.idt().translate(wx * Hero3DRig.WORLD_SCALE, 0f, -wy * Hero3DRig.WORLD_SCALE).scale(scale, scale, scale);
        modelBatch.render(propPedestal, env);
    }

    public void render3DVfxAndSpells(
        List<GameEntities.TelegraphAoe> telegraphs,
        List<GameEntities.ProjectileEntity> projectiles,
        List<GameEntities.Vfx3DEffect> vfx3d,
        List<GameEntities.Shard3DParticle> shards,
        float animTime
    ) {
        for (GameEntities.TelegraphAoe t : telegraphs) {
            float prog = Math.min(1f, t.elapsed / Math.max(0.05f, t.duration));
            float x3 = t.x * Hero3DRig.WORLD_SCALE;
            float z3 = -t.y * Hero3DRig.WORLD_SCALE;
            float r3 = t.radius * Hero3DRig.WORLD_SCALE;
            ModelInstance outerRing = (t.element == ElementType.ICE_MAGIC) ? ringIce : ringFire;
            ModelInstance innerRing = ringGold;

            outerRing.transform.idt().translate(x3, 0.06f, z3).scale(r3, 1.5f, r3);
            modelBatch.render(outerRing, env);
            innerRing.transform.idt().translate(x3, 0.09f, z3).scale(r3 * prog, 2.2f, r3 * prog);
            modelBatch.render(innerRing, env);
        }

        for (GameEntities.ProjectileEntity p : projectiles) {
            float x3 = p.x * Hero3DRig.WORLD_SCALE;
            float z3 = -p.y * Hero3DRig.WORLD_SCALE;
            float yaw = (float) Math.toDegrees(Math.atan2(p.vy, p.vx));
            propIceLance.transform.idt()
                .translate(x3, 1.45f, z3)
                .rotate(Vector3.Y, yaw)
                .rotate(Vector3.Z, -90f)
                .rotate(Vector3.Y, animTime * 420f)
                .scale(1.25f, 1.25f, 1.25f);
            modelBatch.render(propIceLance, env);
            if (p.fromPlayer) {
                pushPointLight(p.x, p.y, 1.6f, 0.38f, 0.90f, 1.0f, 22f);
            }
        }

        if (vfx3d != null) {
            for (GameEntities.Vfx3DEffect fx : vfx3d) {
                float prog = Math.min(1f, fx.elapsed / Math.max(0.05f, fx.duration));
                float sc = fx.startScale + (fx.endScale - fx.startScale) * prog;
                float y3 = fx.dropFromSky ? (14.0f * (1f - prog)) : fx.height3D;
                float fadeAlpha = (prog < 0.7f) ? 0.94f : Math.max(0.15f, 0.94f * (1f - (prog - 0.7f) / 0.3f));

                int cb = colorBucket(fx.tintRgba);
                int fb = fadeAlpha > 0.75f ? 0 : (fadeAlpha > 0.50f ? 1 : (fadeAlpha > 0.30f ? 2 : 3));
                int key = (fx.kind.ordinal() * 32) + (cb * 4 + fb);
                ModelInstance inst = vfx3dPool.get(key);
                if (inst == null) {
                    int bRgba = bucketRgba(cb);
                    inst = assets.instantiateVfx3D(fx.kind, bRgba);
                    float bucketOp = (fb == 0) ? 0.94f : (fb == 1 ? 0.68f : (fb == 2 ? 0.44f : 0.22f));
                    for (Material m : inst.materials) {
                        BlendingAttribute ba = (BlendingAttribute) m.get(BlendingAttribute.Type);
                        if (ba != null) ba.opacity = bucketOp;
                    }
                    vfx3dPool.put(key, inst);
                }

                inst.transform.idt()
                    .translate(fx.x * Hero3DRig.WORLD_SCALE, y3, -fx.y * Hero3DRig.WORLD_SCALE)
                    .rotate(Vector3.Y, fx.yawDeg + fx.elapsed * fx.spinSpeed)
                    .rotate(Vector3.X, fx.pitchDeg)
                    .scale(sc, sc, sc);
                modelBatch.render(inst);
                Color lc = bucketColor(cb);
                pushPointLight(fx.x, fx.y, 2.8f, lc.r, lc.g, lc.b, 14f * fadeAlpha);
            }
        }

        if (shards != null) {
            for (GameEntities.Shard3DParticle sh : shards) {
                float p = Math.max(0f, sh.life / sh.maxLife);
                float sc = sh.size * (0.4f + p * 0.6f);
                ModelInstance sm = colorBucket(sh.colorRgba) == 3 ? propRedShard : propIceLance;
                sm.transform.idt()
                    .translate(sh.x * Hero3DRig.WORLD_SCALE, sh.y3D, -sh.y * Hero3DRig.WORLD_SCALE)
                    .rotate(Vector3.Y, sh.life * 340f)
                    .rotate(Vector3.X, sh.life * 240f)
                    .scale(sc, sc, sc);
                modelBatch.render(sm, env);
            }
        }
    }

    private static int colorBucket(int rgba) {
        int r = (rgba >>> 24) & 0xFF;
        int g = (rgba >>> 16) & 0xFF;
        int b = (rgba >>> 8) & 0xFF;
        if (r > 165 && r > g * 1.85f && r > b * 1.25f) return 3; // Sanguine Crimson / Blood Red
        if (r > 215 && g > 190 && b < 130) return 2;              // Gold
        if (r > 205 && b < 115) return 1;                         // Fire / Ember
        if (b > 200 && g > 180 && r < 145) return 0;              // Ice / Frost
        if (g > 200 && r < 150) return 4;                         // Emerald / Healing
        return 5;                                                 // Violet / Arcane
    }

    private static int bucketRgba(int cb) {
        switch (cb) {
            case 0: return 0x4FE8FFFF;
            case 1: return 0xFF6B2BFF;
            case 2: return 0xFACC15FF;
            case 3: return 0xE11D48FF;
            case 4: return 0x4ADE80FF;
            default: return 0xC084FCFF;
        }
    }

    private static final Color[] BUCKET_COLORS = {
        new Color(0x4FE8FFFF), new Color(0xFF6B2BFF), new Color(0xFACC15FF),
        new Color(0xE11D48FF), new Color(0x4ADE80FF), new Color(0xC084FCFF)
    };

    private static Color bucketColor(int cb) {
        return BUCKET_COLORS[Math.max(0, Math.min(BUCKET_COLORS.length - 1, cb))];
    }

    public Vector2 projectToStage(float wx, float height3D, float wy, Stage uiStage, Vector2 out) {
        tmpV3.set(wx * Hero3DRig.WORLD_SCALE, height3D, -wy * Hero3DRig.WORLD_SCALE);
        cam.project(tmpV3);
        if (tmpV3.z > 1.0f) {
            out.set(-9999f, -9999f);
            return out;
        }
        tmpV2.set(tmpV3.x, Gdx.graphics.getHeight() - tmpV3.y);
        uiStage.screenToStageCoordinates(tmpV2);
        out.set(tmpV2);
        return out;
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
        disposed = true;
        shadowsActive = false;
        if (env != null) env.shadowMap = null;
        disposeChunks();
        lootModelCache.clear();
        vfx3dPool.clear();
        if (modelBatch != null) modelBatch.dispose();
        if (shadowBatch != null) shadowBatch.dispose();
        if (shadowLight != null) shadowLight.dispose();
    }
}
