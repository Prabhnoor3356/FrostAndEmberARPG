package com.frostember.game.graphics3d;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g3d.Environment;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.ModelBatch;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.model.Node;
import com.badlogic.gdx.math.Vector3;
import com.frostember.game.entities.HeroController;
import com.frostember.shared.model.*;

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
                    torsoYaw = -45f + p * 95f;
                    torsoPitch = -18f;
                    armRZ = 115f - p * 150f;
                    armRY = -50f + p * 115f;
                    break;
                case SLASH_1:
                    torsoYaw = 45f - p * 95f;
                    torsoPitch = -14f;
                    armRZ = -25f + p * 155f;
                    armRY = 55f - p * 110f;
                    break;
                case LEAP_SLAM:
                    extraY = (float) Math.sin(p * Math.PI) * 3.1f;
                    torsoPitch = p < 0.55f ? -12f : -34f;
                    armRZ = p < 0.50f ? (60f + p * 200f) : (160f - (p - 0.50f) * 350f);
                    armLZ = p < 0.50f ? 110f : -20f;
                    legPitchBonus = (float) Math.sin(p * Math.PI) * -42f;
                    break;
                case WHIRLWIND_SPIN:
                    extraY = 0.45f;
                    extraYaw = p * 720f;
                    torsoPitch = -22f;
                    armRZ = 78f;
                    armRY = -72f;
                    armLZ = 78f;
                    armLY = 72f;
                    break;
                case STAFF_SUMMON:
                    extraY = (float) Math.sin(p * Math.PI) * 1.15f;
                    torsoPitch = 12f * (float) Math.sin(p * Math.PI);
                    armRZ = 148f * (float) Math.sin(Math.min(1f, p * 1.4f) * Math.PI * 0.5f);
                    armLZ = 135f * (float) Math.sin(Math.min(1f, p * 1.4f) * Math.PI * 0.5f);
                    armRX = 18f;
                    armLX = -18f;
                    break;
                case SHIELD_BASH:
                    torsoYaw = -35f;
                    torsoPitch = -26f;
                    armLZ = 96f;
                    armLY = -48f;
                    armRZ = -32f;
                    break;
                case DASH_BLITZ:
                    torsoPitch = -36f;
                    armRZ = -58f;
                    armLZ = -58f;
                    break;
                case ULTIMATE_ASCEND:
                    extraY = 0.65f + (float) Math.sin(p * Math.PI) * 2.95f;
                    extraYaw = p * 360f;
                    torsoPitch = 15f * (float) Math.sin(p * Math.PI);
                    armRZ = 135f;
                    armRX = 35f;
                    armLZ = 135f;
                    armLX = -35f;
                    legPitchBonus = -28f;
                    break;
                default:
                    break;
            }
        } else if (blocking) {
            armLZ = 62f;
            armLY = -42f;
            armRZ = -22f;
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
            float speed = (action == HeroController.ActionAnimKind.ULTIMATE_ASCEND || flying || dashing) ? 14f : 3.6f;
            float amp = (action == HeroController.ActionAnimKind.ULTIMATE_ASCEND || flying || dashing) ? 38f : 15f;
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
            tmpEmissive.set(1f, 0.25f, 0.20f, 1f);
        } else if (action == HeroController.ActionAnimKind.ULTIMATE_ASCEND || dashing) {
            tmpEmissive.set(0.45f, 0.90f, 1.0f, 1f);
        } else {
            tmpEmissive.set(0.24f, 0.30f, 0.40f, 1f);
        }
        for (Material mat : body.materials) {
            mat.set(ColorAttribute.createEmissive(tmpEmissive));
        }

        body.calculateTransforms();

        if (weapon != null && weaponSocket != null) {
            weapon.transform.set(body.transform)
                .mul(weaponSocket.globalTransform)
                .rotate(Vector3.Z, -62f);
        }
        if (shield != null && shieldSocket != null) {
            shield.transform.set(body.transform)
                .mul(shieldSocket.globalTransform)
                .rotate(Vector3.Y, blocking || action == HeroController.ActionAnimKind.SHIELD_BASH ? 12f : -42f)
                .rotate(Vector3.Z, -18f);
        }
    }

    public void render(ModelBatch batch, Environment env) {
        if (body != null) batch.render(body, env);
        if (weapon != null) batch.render(weapon, env);
        if (shield != null) batch.render(shield, env);
    }
}
