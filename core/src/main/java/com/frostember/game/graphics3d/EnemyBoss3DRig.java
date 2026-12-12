package com.frostember.game.graphics3d;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g3d.Environment;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.ModelBatch;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.model.Node;
import com.badlogic.gdx.math.Vector3;
import com.frostember.game.entities.GameEntities;

/**
 * Shared articulated 3D animation rig for Dungeon Enemies, Towering 12 Story Bosses,
 * and Companion Pets.
 */
public class EnemyBoss3DRig {
    public final ModelInstance inst;
    private final Node torso, head, armL, armR, legL, legR, wingL, wingR;
    private final Color tmpEmissive = new Color();
    private final float baseScale;
    private final boolean isBoss;

    public EnemyBoss3DRig(ModelInstance inst, float baseScale, boolean isBoss) {
        this.inst = inst;
        this.baseScale = baseScale;
        this.isBoss = isBoss;
        this.torso = inst.getNode("torso");
        this.head = inst.getNode("head");
        this.armL = inst.getNode("arm_l");
        this.armR = inst.getNode("arm_r");
        this.legL = inst.getNode("leg_l");
        this.legR = inst.getNode("leg_r");
        this.wingL = inst.getNode("wing_l");
        this.wingR = inst.getNode("wing_r");
    }

    public static EnemyBoss3DRig createEnemy(Assets3DRegistry assets, int enemyVisualIdx) {
        return new EnemyBoss3DRig(assets.instantiateEnemy(enemyVisualIdx), 1.0f, false);
    }

    public static EnemyBoss3DRig createBoss(Assets3DRegistry assets, int bossId1Based) {
        return new EnemyBoss3DRig(assets.instantiateBoss(bossId1Based), 1.15f, true);
    }

    public void updateAndRender(
        ModelBatch batch, Environment env,
        GameEntities.EnemyEntity en, float targetX, float targetY, float animTime
    ) {
        float sc = baseScale * (isBoss && en.bossPhase == 2 ? 1.15f : 1.0f);
        float x3 = en.x * Hero3DRig.WORLD_SCALE;
        float z3 = -en.y * Hero3DRig.WORLD_SCALE;
        float aimDeg = (float) Math.toDegrees(Math.atan2(targetY - en.y, targetX - en.x));

        boolean isFlyingBat = en.kind == GameEntities.EnemyKind.CRIMSON_BAT;
        float hoverY = isFlyingBat ? (0.85f + (float) Math.sin(animTime * 6.5f) * 0.25f) : 0f;
        float bob = (float) Math.abs(Math.sin(animTime * 8f + en.x * 0.05f)) * 0.09f;

        inst.transform.idt()
            .translate(x3, hoverY + bob, z3)
            .rotate(Vector3.Y, aimDeg)
            .scale(sc, sc, sc);

        float stride = (float) Math.sin(animTime * 9f + en.x * 0.1f) * 32f;
        if (legL != null) legL.rotation.setEulerAngles(0f, 0f, stride);
        if (legR != null) legR.rotation.setEulerAngles(0f, 0f, -stride);

        float swing = en.attackCooldown < 0.45f ? 115f : (float) Math.sin(animTime * 4f) * 22f;
        if (armR != null) armR.rotation.setEulerAngles(0f, 0f, swing);
        if (armL != null) armL.rotation.setEulerAngles(0f, 0f, en.attackCooldown < 0.45f ? 85f : -stride * 0.6f);
        if (torso != null) torso.rotation.setEulerAngles(0f, 0f, en.attackCooldown < 0.45f ? -24f : 0f);
        if (head != null) head.rotation.setEulerAngles(0f, 0f, (float) Math.sin(animTime * 3.5f) * 5f);

        if (wingL != null && wingR != null) {
            float flap = (float) Math.sin(animTime * (isFlyingBat ? 13f : 4.2f)) * 32f;
            wingL.rotation.setFromAxis(Vector3.X, flap);
            wingR.rotation.setFromAxis(Vector3.X, -flap);
        }

        if (en.hitFlashTimer > 0f) {
            tmpEmissive.set(0.95f, 0.16f, 0.14f, 1f);
        } else if (en.freezeTimer > 0f) {
            tmpEmissive.set(0.20f, 0.72f, 0.92f, 1f);
        } else if (en.chillTimer > 0f) {
            tmpEmissive.set(0.12f, 0.36f, 0.65f, 1f);
        } else if (en.burnTimer > 0f || (isBoss && en.bossPhase == 2)) {
            tmpEmissive.set(0.75f, 0.25f, 0.06f, 1f);
        } else if (isBoss) {
            tmpEmissive.set(0.08f, 0.06f, 0.14f, 1f);
        } else {
            tmpEmissive.set(0.02f, 0.03f, 0.04f, 1f);
        }

        for (Material m : inst.materials) {
            m.set(ColorAttribute.createEmissive(tmpEmissive));
        }
        inst.calculateTransforms();
        batch.render(inst, env);
    }
}
