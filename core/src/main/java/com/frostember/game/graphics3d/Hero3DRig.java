package com.frostember.game.graphics3d;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.ModelBatch;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.Environment;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.model.Node;
import com.badlogic.gdx.math.Vector3;
import com.frostember.shared.model.*;

/**
 * Articulated multi-part 3D Hero rig supporting live Race swapping, Armor Tier skinning,
 * right-hand Weapon attachment, left-hand Shield attachment, flying/dashing/blocking poses,
 * 3-hit combo swings, Angel dual-wing beats, and Rabbit ear bounce.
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
        if (body == null) return;

        float x3 = wx * WORLD_SCALE;
        float z3 = -wy * WORLD_SCALE;
        float flyY = flying ? (0.72f + (float) Math.sin(animTime * 4.8f) * 0.22f) : 0f;
        float bob = moving ? (float) Math.abs(Math.sin(animTime * 11f)) * 0.14f : (float) Math.sin(animTime * 2.8f) * 0.04f;
        float yawDeg = (float) Math.toDegrees(aimAngleRad);

        body.transform.idt()
            .translate(x3, flyY + bob, z3)
            .rotate(Vector3.Y, yawDeg)
            .scale(scale, scale, scale);

        // Torso pitch lean when running/dashing
        if (torso != null) {
            float pitch = dashing ? -28f : (moving ? -10f : 0f);
            float yawTwist = 0f;
            if (attackAnimTimer > 0f) {
                float p = Math.min(1f, attackAnimTimer / 0.22f);
                yawTwist = (comboStep == 1 ? -1f : 1f) * (float) Math.sin(p * Math.PI) * 32f;
            }
            torso.rotation.setEulerAngles(yawTwist, 0f, pitch);
        }

        if (head != null) {
            float headBob = (float) Math.sin(animTime * 3.0f) * 3f;
            head.rotation.setEulerAngles(0f, 0f, headBob);
        }

        // Legs stride
        float stride = moving && !flying ? (float) Math.sin(animTime * 12f) * 42f : (flying ? -22f : 0f);
        if (legL != null) legL.rotation.setEulerAngles(0f, 0f, stride);
        if (legR != null) legR.rotation.setEulerAngles(0f, 0f, -stride);

        // Right arm & weapon swing arc
        if (armR != null) {
            float swingZ = moving ? -stride * 0.55f : (float) Math.sin(animTime * 2.5f) * 5f;
            float swingY = 0f;
            if (attackAnimTimer > 0f) {
                float prog = 1f - Math.min(1f, attackAnimTimer / 0.22f);
                swingZ = (float) Math.sin(prog * Math.PI) * 85f + 25f;
                swingY = (comboStep == 1 ? 1f : -1f) * (prog - 0.5f) * 75f;
            } else if (blocking) {
                swingZ = -20f;
            }
            armR.rotation.setEulerAngles(swingY, 0f, swingZ);
        }

        // Left arm & shield guard stance
        if (armL != null) {
            if (blocking) {
                armL.rotation.setEulerAngles(-42f, 0f, 58f);
            } else {
                armL.rotation.setEulerAngles(0f, 0f, moving ? stride * 0.55f : 0f);
            }
        }

        // Angel & Vampire articulated wingbeat
        if (wingL != null && wingR != null) {
            float flap = (flying || dashing)
                ? (float) Math.sin(animTime * 12f) * 34f
                : (float) Math.sin(animTime * 3.2f) * 14f;
            wingL.rotation.setEulerAngles(0f, 0f, 0f).setFromAxis(Vector3.X, flap);
            wingR.rotation.setEulerAngles(0f, 0f, 0f).setFromAxis(Vector3.X, -flap);
        }

        // Rabbit tall ear spring bounce
        if (earL != null && earR != null) {
            float bounce = moving ? (float) Math.sin(animTime * 14f) * 16f : (float) Math.sin(animTime * 4f) * 5f;
            earL.rotation.setEulerAngles(0f, 0f, -8f + bounce);
            earR.rotation.setEulerAngles(0f, 0f, -8f - bounce);
        }

        // Hit flash & Awakening glow tint
        if (hitFlashTimer > 0f) {
            tmpEmissive.set(1f, 0.25f, 0.20f, 1f);
        } else if (dashing) {
            tmpEmissive.set(0.32f, 0.85f, 1.0f, 1f);
        } else {
            tmpEmissive.set(0.18f, 0.24f, 0.34f, 1f);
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
                .rotate(Vector3.Y, blocking ? 12f : -42f)
                .rotate(Vector3.Z, -18f);
        }
    }

    public void render(ModelBatch batch, Environment env) {
        if (body != null) batch.render(body, env);
        if (weapon != null) batch.render(weapon, env);
        if (shield != null) batch.render(shield, env);
    }
}
