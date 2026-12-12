package com.frostember.game.graphics3d;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g3d.Environment;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.ModelBatch;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.attributes.BlendingAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.model.Node;
import com.badlogic.gdx.math.Vector3;
import com.frostember.game.entities.GameEntities;
import com.frostember.game.entities.HeroController;
import com.frostember.shared.model.*;

import java.util.List;

/**
 * Full-body articulated 3D Hero rig supporting dramatic combat choreography:
 * - SLASH_0 / SLASH_1 multi-axis torso twist & wide crescent sweeps
 * - LEAP_SLAM airborne parabolic leap + overhead weapon smash
 * - WHIRLWIND_SPIN 720-degree blade hurricane
 * - STAFF_SUMMON high cosmic casting stance
 * - SHIELD_BASH lunging fortress guard
 * - ULTIMATE_ASCEND aerial levitation with flared wings & halo glow
 */
public class Hero3DRig {
    public static final float WORLD_SCALE = 1f / 12f; // 48 world px = 4.0 3D units

    private final Assets3DRegistry assets;

    public ModelInstance body;
    public ModelInstance weapon;
    public ModelInstance shield;
    private ModelInstance ghostCrimson;
    private ModelInstance ghostCyan;

    private RaceType cachedRace;
    private int cachedArmorTier = -1;
    private WeaponArchetype cachedWeapon;
    private int cachedWpnVariant = -1;
    private Rarity cachedWpnRarity;
    private WeaponArchetype cachedShieldArch;
    private int cachedShieldVariant = -1;
    private Rarity cachedShieldRarity;

    private Node torso, head, armL, armR, legL, legR, wingL, wingR, earL, earR, weaponSocket, shieldSocket;
    private final Color tmpEmissive = new Color();

    public Hero3DRig(Assets3DRegistry assets) {
        this.assets = assets;
    }

    public void syncEquipment(
        RaceType race, int armorTier,
        WeaponArchetype weaponArch, int wpnVariant, Rarity wpnRarity,
        GearItem shieldItem
    ) {
        if (race == null) race = RaceType.WARRIOR;
        if (body == null || cachedRace != race || cachedArmorTier != armorTier) {
            cachedRace = race;
            cachedArmorTier = armorTier;
            body = assets.instantiateRaceHero(race, armorTier);
            cacheNodes();
            ghostCrimson = makeGhostCopy(body, 0.92f, 0.10f, 0.24f);
            ghostCyan = makeGhostCopy(body, 0.25f, 0.85f, 1.0f);
        }
        if (weaponArch != null && (weapon == null || cachedWeapon != weaponArch || cachedWpnVariant != wpnVariant || cachedWpnRarity != wpnRarity)) {
            cachedWeapon = weaponArch;
            cachedWpnVariant = wpnVariant;
            cachedWpnRarity = wpnRarity;
            weapon = assets.instantiateWeapon(weaponArch, wpnVariant, wpnRarity);
        } else if (weaponArch == null) {
            weapon = null;
            cachedWeapon = null;
        }

        WeaponArchetype shArch = shieldItem != null ? shieldItem.archetype : null;
        int shVar = shieldItem != null ? shieldItem.visualVariant : 0;
        Rarity shRar = shieldItem != null ? shieldItem.rarity : null;
        if (shArch != null && (shield == null || cachedShieldArch != shArch || cachedShieldVariant != shVar || cachedShieldRarity != shRar)) {
            cachedShieldArch = shArch;
            cachedShieldVariant = shVar;
            cachedShieldRarity = shRar;
            shield = assets.instantiateWeapon(shArch, shVar, shRar);
        } else if (shArch == null) {
            shield = null;
            cachedShieldArch = null;
        }
    }

    private void cacheNodes() {
        torso = body.getNode("torso");
        head = body.getNode("head");
        armL = body.getNode("arm_l");
        armR = body.getNode("arm_r");
        legL = body.getNode("leg_l");
        legR = body.getNode("leg_r");
        wingL = body.getNode("wing_l");
        wingR = body.getNode("wing_r");
        earL = body.getNode("ear_l");
        earR = body.getNode("ear_r");
        weaponSocket = body.getNode("weapon_socket");
        shieldSocket = body.getNode("shield_socket");
    }

    public void updatePose(
        float wx, float wy, float aimAngleRad, float scale,
        boolean moving, float attackAnimTimer, int comboStep,
        boolean blocking, boolean dashing, boolean flying,
        float hitFlashTimer, float animTime
    ) {
        updatePoseWithAction(
            wx, wy, aimAngleRad, scale, moving,
            HeroController.ActionAnimKind.NONE, attackAnimTimer, 0.25f, comboStep,
            blocking, dashing, flying, hitFlashTimer, animTime
        );
    }

    public void updatePoseWithAction(
        float wx, float wy, float aimAngleRad, float scale,
        boolean moving,
        HeroController.ActionAnimKind action, float attackAnimTimer, float actionDuration, int comboStep,
        boolean blocking, boolean dashing, boolean flying,
        float hitFlashTimer, float animTime
    ) {
        if (body == null) return;

        float x3 = wx * WORLD_SCALE;
        float z3 = -wy * WORLD_SCALE;
        float flyY = flying ? (0.72f + (float) Math.sin(animTime * 4.8f) * 0.22f) : 0f;
        float bob = moving ? (float) Math.abs(Math.sin(animTime * 11f)) * 0.14f : (float) Math.sin(animTime * 2.8f) * 0.04f;
        float yawDeg = (float) Math.toDegrees(aimAngleRad);

        float extraY = 0f;
        float extraYaw = 0f;
        float extraPitch = 0f;
        float wpnScale = 1.0f;
        float shieldScale = 1.0f;
        float torsoYaw = 0f;
        float torsoPitch = dashing ? -28f : (moving ? -10f : 0f);
        float armRZ = moving ? (float) Math.sin(animTime * 12f) * 24f : (float) Math.sin(animTime * 2.5f) * 5f;
        float armRY = 0f;
        float armRX = 0f;
        float armLZ = moving ? -(float) Math.sin(animTime * 12f) * 22f : 0f;
        float armLY = 0f;
        float armLX = 0f;
        float stride = moving && !flying ? (float) Math.sin(animTime * 12f) * 44f : (flying ? -22f : 0f);
        float legPitchBonus = 0f;

        if (attackAnimTimer > 0f) {
            float p = 1f - Math.max(0f, Math.min(1f, attackAnimTimer / Math.max(0.08f, actionDuration)));
            HeroController.ActionAnimKind eff = action;
            if (eff == HeroController.ActionAnimKind.NONE) {
                eff = (comboStep == 2) ? HeroController.ActionAnimKind.LEAP_SLAM
                    : (comboStep == 1 ? HeroController.ActionAnimKind.SLASH_1 : HeroController.ActionAnimKind.SLASH_0);
            }
            switch (eff) {
                case SLASH_0:
                    torsoYaw = -52f + p * 112f;
                    torsoPitch = -20f;
                    armRZ = 128f - p * 165f;
                    armRY = -58f + p * 128f;
                    wpnScale = 1.25f;
                    break;
                case SLASH_1:
                    torsoYaw = 52f - p * 112f;
                    torsoPitch = -16f;
                    armRZ = -32f + p * 168f;
                    armRY = 62f - p * 124f;
                    wpnScale = 1.25f;
                    break;
                case LEAP_SLAM:
                    extraY = (float) Math.sin(p * Math.PI) * 3.6f;
                    torsoPitch = p < 0.45f ? 14f : -38f;
                    armRZ = p < 0.45f ? (75f + p * 210f) : (170f - (p - 0.45f) * 340f);
                    armLZ = p < 0.45f ? 125f : -28f;
                    legPitchBonus = (float) Math.sin(p * Math.PI) * -48f;
                    wpnScale = 1.48f;
                    break;
                case WHIRLWIND_SPIN:
                    extraY = 0.55f + (float) Math.sin(p * Math.PI) * 0.45f;
                    extraYaw = p * 1080f;
                    torsoPitch = -26f;
                    armRZ = 86f;
                    armRY = -78f;
                    armLZ = 86f;
                    armLY = 78f;
                    wpnScale = 1.55f;
                    break;
                case STAFF_SUMMON:
                    extraY = (float) Math.sin(p * Math.PI) * 1.45f;
                    torsoPitch = 16f * (float) Math.sin(p * Math.PI);
                    armRZ = 154f * (float) Math.sin(Math.min(1f, p * 1.35f) * Math.PI * 0.5f);
                    armLZ = 142f * (float) Math.sin(Math.min(1f, p * 1.35f) * Math.PI * 0.5f);
                    armRX = 24f;
                    armLX = -24f;
                    wpnScale = 1.45f;
                    break;
                case SHIELD_BASH:
                    torsoYaw = -38f;
                    torsoPitch = -32f;
                    armLZ = 104f;
                    armLY = -52f;
                    armRZ = -36f;
                    shieldScale = 1.55f;
                    break;
                case DASH_BLITZ:
                    torsoPitch = -42f;
                    armRZ = -65f;
                    armLZ = -65f;
                    wpnScale = 1.35f;
                    break;
                case SANGUINE_DRAIN:
                    // Sanguine Art Z (Bloodbane Drain): crouched demonic siphon thrust -> surging claw snap
                    torsoPitch = p < 0.25f ? 14f : -44f;
                    torsoYaw = p < 0.25f ? -35f : 22f;
                    armRZ = p < 0.25f ? -45f : 96f;
                    armRY = p < 0.25f ? 42f : -12f;
                    armLZ = p < 0.25f ? 95f : -68f;
                    extraY = p < 0.25f ? -0.15f : 0.35f * (1f - p);
                    wpnScale = 1.55f;
                    break;
                case SANGUINE_TEAR:
                    // Sanguine Art X (Scarlet Tear): coil arms across chest -> explosive twin cross-claw rip!
                    if (p < 0.22f) {
                        torsoPitch = 16f;
                        armRZ = 75f; armRY = 68f;
                        armLZ = 75f; armLY = -68f;
                    } else if (p < 0.65f) {
                        float sp = (p - 0.22f) / 0.43f;
                        torsoPitch = -34f;
                        extraY = (float) Math.sin(sp * Math.PI) * 1.35f;
                        armRZ = 148f - sp * 45f;
                        armRY = 68f - sp * 165f;
                        armLZ = 148f - sp * 45f;
                        armLY = -68f + sp * 165f;
                    } else {
                        torsoPitch = -22f;
                        armRZ = 103f; armRY = -97f;
                        armLZ = 103f; armLY = 97f;
                    }
                    wpnScale = 1.65f;
                    break;
                case SANGUINE_DEVOUR:
                    // Sanguine Art C (Devourer): high aerial demonic spin + cataclysmic slam!
                    extraY = (float) Math.sin(p * Math.PI) * 2.85f;
                    extraYaw = p * 720f;
                    torsoPitch = p < 0.55f ? 14f : -38f;
                    armRZ = p < 0.55f ? 156f : 15f;
                    armLZ = p < 0.55f ? 156f : 15f;
                    armRX = 38f;
                    armLX = -38f;
                    legPitchBonus = -36f;
                    wpnScale = 1.72f;
                    break;
                case ULTIMATE_ASCEND:
                    extraY = 0.75f + (float) Math.sin(p * Math.PI) * 3.35f;
                    extraYaw = p * 540f;
                    torsoPitch = 18f * (float) Math.sin(p * Math.PI);
                    armRZ = 144f;
                    armRX = 38f;
                    armLZ = 144f;
                    armLX = -38f;
                    legPitchBonus = -32f;
                    wpnScale = 1.80f;
                    break;
                default:
                    break;
            }
        } else if (blocking) {
            armLZ = 66f;
            armLY = -46f;
            armRZ = -22f;
            shieldScale = 1.25f;
        }

        body.transform.idt()
            .translate(x3, flyY + bob + extraY, z3)
            .rotate(Vector3.Y, yawDeg + extraYaw)
            .rotate(Vector3.Z, extraPitch)
            .scale(scale, scale, scale);

        if (torso != null) torso.rotation.setEulerAngles(torsoYaw, 0f, torsoPitch);
        if (head != null) head.rotation.setEulerAngles(-torsoYaw * 0.4f, 0f, (float) Math.sin(animTime * 3.0f) * 3f);

        if (legL != null) legL.rotation.setEulerAngles(0f, 0f, stride + legPitchBonus);
        if (legR != null) legR.rotation.setEulerAngles(0f, 0f, -stride + legPitchBonus);
        if (armR != null) armR.rotation.setEulerAngles(armRY, armRX, armRZ);
        if (armL != null) armL.rotation.setEulerAngles(armLY, armLX, armLZ);

        if (wingL != null && wingR != null) {
            boolean highWing = action == HeroController.ActionAnimKind.ULTIMATE_ASCEND
                || action == HeroController.ActionAnimKind.SANGUINE_DEVOUR
                || action == HeroController.ActionAnimKind.SANGUINE_TEAR
                || flying || dashing;
            float speed = highWing ? 15f : 3.6f;
            float amp = highWing ? 42f : 15f;
            float flap = (float) Math.sin(animTime * speed) * amp;
            wingL.rotation.setFromAxis(Vector3.X, flap);
            wingR.rotation.setFromAxis(Vector3.X, -flap);
        }

        if (earL != null && earR != null) {
            float bounce = moving ? (float) Math.sin(animTime * 14f) * 16f : (float) Math.sin(animTime * 4f) * 5f;
            earL.rotation.setEulerAngles(0f, 0f, -8f + bounce);
            earR.rotation.setEulerAngles(0f, 0f, -8f - bounce);
        }

        if (hitFlashTimer > 0f) {
            tmpEmissive.set(0.95f, 0.20f, 0.18f, 1f);
        } else if (action == HeroController.ActionAnimKind.SANGUINE_TEAR
            || action == HeroController.ActionAnimKind.SANGUINE_DRAIN
            || action == HeroController.ActionAnimKind.SANGUINE_DEVOUR) {
            tmpEmissive.set(0.88f, 0.08f, 0.18f, 1f);
        } else if (action == HeroController.ActionAnimKind.ULTIMATE_ASCEND || dashing) {
            tmpEmissive.set(0.32f, 0.65f, 0.88f, 1f);
        } else {
            tmpEmissive.set(0.03f, 0.04f, 0.06f, 1f);
        }
        for (Material mat : body.materials) {
            mat.set(ColorAttribute.createEmissive(tmpEmissive));
        }

        body.calculateTransforms();

        if (weapon != null && weaponSocket != null) {
            weapon.transform.set(body.transform)
                .mul(weaponSocket.globalTransform)
                .rotate(Vector3.Z, -62f)
                .scale(wpnScale, wpnScale, wpnScale);
        }
        if (shield != null && shieldSocket != null) {
            shield.transform.set(body.transform)
                .mul(shieldSocket.globalTransform)
                .rotate(Vector3.Y, blocking || action == HeroController.ActionAnimKind.SHIELD_BASH ? 12f : -42f)
                .rotate(Vector3.Z, -18f)
                .scale(shieldScale, shieldScale, shieldScale);
        }
    }

    private static ModelInstance makeGhostCopy(ModelInstance src, float r, float g, float b) {
        ModelInstance ghost = new ModelInstance(src.model);
        for (Material m : ghost.materials) {
            m.set(new BlendingAttribute(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA, 0.42f));
            m.set(ColorAttribute.createDiffuse(r, g, b, 0.42f));
            m.set(ColorAttribute.createEmissive(r * 0.9f, g * 0.9f, b * 0.9f, 1f));
        }
        return ghost;
    }

    public void render(ModelBatch batch, Environment env) {
        if (body != null) batch.render(body, env);
        if (weapon != null) batch.render(weapon, env);
        if (shield != null) batch.render(shield, env);
    }

    public void renderAfterimages(ModelBatch batch, Environment env, List<GameEntities.AfterimageGhost> ghosts, float scale) {
        if (ghosts == null || ghosts.isEmpty() || ghostCrimson == null || ghostCyan == null) return;
        for (GameEntities.AfterimageGhost g : ghosts) {
            float r = ((g.tintRgba >>> 24) & 0xFF) / 255f;
            float gr = ((g.tintRgba >>> 16) & 0xFF) / 255f;
            boolean isCrimson = r > 0.65f && gr < 0.45f;
            ModelInstance gi = isCrimson ? ghostCrimson : ghostCyan;
            float fade = Math.max(0.55f, g.life / Math.max(0.05f, g.maxLife));
            gi.transform.idt()
                .translate(g.x * WORLD_SCALE, 0.12f, -g.y * WORLD_SCALE)
                .rotate(Vector3.Y, g.yawDeg)
                .scale(scale * fade, scale * fade, scale * fade);
            batch.render(gi, env);
        }
    }
}
