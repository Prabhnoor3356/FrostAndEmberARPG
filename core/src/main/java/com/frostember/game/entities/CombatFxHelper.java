package com.frostember.game.entities;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.frostember.game.FrostEmberGame;
import com.frostember.game.assets.ProceduralAudio;
import com.frostember.game.data.RaceSkillDef;
import com.frostember.game.graphics3d.Hero3DRig;
import com.frostember.game.graphics3d.World3DRenderer;
import com.frostember.shared.model.*;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Shared v2.0 combat engine:
 * - 3-hit Combo Chain + heavy Fire/Ice Finishers + hit-stop
 * - Race Awakening Ultimate moves with 8-frame UHD VFX
 * - 8-frame animated character/weapon/pet rendering via HdAssetRegistry
 */
public class CombatFxHelper {
    public interface DamageTarget {
        void onHeroHitEnemy(
            GameEntities.EnemyEntity enemy,
            float rawDamage,
            ElementType element,
            boolean isCrit,
            boolean applyChill,
            boolean applyFreeze,
            float knockAngle,
            float knockForce
        );
    }

    public static class UhdAnimVfx {
        public final int fxId;
        public final float x, y, size, angleDeg;
        public final float duration;
        public float elapsed = 0f;
        public final int tintRgba;

        public UhdAnimVfx(int fxId, float x, float y, float size, float angleDeg, float duration, int tintRgba) {
            this.fxId = fxId;
            this.x = x;
            this.y = y;
            this.size = size;
            this.angleDeg = angleDeg;
            this.duration = duration;
            this.tintRgba = tintRgba;
        }
    }

    private final FrostEmberGame game;
    private final Random rng = new Random();
    private final Vector2 tmpProj = new Vector2();

    public final List<GameEntities.ProjectileEntity> projectiles = new ArrayList<>();
    public final List<GameEntities.SlashArcVfx> slashes = new ArrayList<>();
    public final List<UhdAnimVfx> hdVfx = new ArrayList<>();
    public final List<GameEntities.TelegraphAoe> telegraphs = new ArrayList<>();
    public final List<GameEntities.ParticleFx> particles = new ArrayList<>();
    public final List<GameEntities.FloatingText> texts = new ArrayList<>();
    public final List<GameEntities.Vfx3DEffect> vfx3d = new ArrayList<>();
    public final List<GameEntities.Shard3DParticle> shards3d = new ArrayList<>();
    public final List<GameEntities.AfterimageGhost> afterimages = new ArrayList<>();

    public float screenShakeTimer = 0f;
    public float screenShakeStrength = 0f;
    public float camZoomPulse = 0f;

    public CombatFxHelper(FrostEmberGame game) {
        this.game = game;
    }

    public void clearAll() {
        projectiles.clear();
        slashes.clear();
        hdVfx.clear();
        telegraphs.clear();
        particles.clear();
        texts.clear();
        vfx3d.clear();
        shards3d.clear();
        afterimages.clear();
    }

    public void spawnVfx3D(
        GameEntities.Vfx3DEffect.Kind kind,
        float x, float y, float height3D,
        float yawDeg, float pitchDeg,
        float startScale, float endScale,
        float duration, float spinSpeed,
        int tintRgba, boolean dropFromSky
    ) {
        vfx3d.add(new GameEntities.Vfx3DEffect(
            kind, x, y, height3D,
            startScale, endScale, yawDeg, pitchDeg, spinSpeed,
            duration, tintRgba, dropFromSky
        ));
    }

    public void spawnShards3D(float x, float y, float startH, int count, float speed, int colorRgba, float size) {
        int actual = game.save.highParticles ? count : Math.max(3, count / 2);
        for (int i = 0; i < actual; i++) {
            float a = rng.nextFloat() * 6.28318f;
            float sp = speed * (0.45f + rng.nextFloat() * 0.75f);
            float vy3D = 5.5f + rng.nextFloat() * 9.5f;
            shards3d.add(new GameEntities.Shard3DParticle(
                x, startH, y,
                (float) Math.cos(a) * sp, vy3D, (float) Math.sin(a) * sp,
                size * (0.75f + rng.nextFloat() * 0.55f),
                0.48f + rng.nextFloat() * 0.35f, colorRgba
            ));
        }
    }

    public void spawnDashAfterimage(HeroController hero, float dur) {
        afterimages.add(new GameEntities.AfterimageGhost(
            hero.x, hero.y, (float) Math.toDegrees(hero.aimAngle), dur, game.save.selectedRace.colorRgba
        ));
        float deg = (float) Math.toDegrees(hero.aimAngle);
        spawnVfx3D(
            GameEntities.Vfx3DEffect.Kind.SLASH_CRESCENT,
            hero.x, hero.y, 1.3f, deg + 180f, 8f,
            0.7f, 1.85f, dur, 380f, game.save.selectedRace.colorRgba, false
        );
        spawnShards3D(hero.x, hero.y, 1.0f, 6, 160f, game.save.selectedRace.colorRgba, 0.48f);
    }

    public void addShake(float strength, float duration) {
        if (!game.save.screenShake) return;
        screenShakeStrength = Math.max(screenShakeStrength, strength);
        screenShakeTimer = Math.max(screenShakeTimer, duration);
    }

    public void addFloatingText(String msg, float x, float y, int colorRgba, float scale) {
        if (!game.save.showDamageNumbers && (msg.startsWith("-") || msg.endsWith("!"))) return;
        texts.add(new GameEntities.FloatingText(msg, x, y, colorRgba, scale));
    }

    public void spawnParticles(float x, float y, int count, int colorRgba, float speed, float size) {
        int actual = game.save.highParticles ? count : Math.max(2, count / 2);
        for (int i = 0; i < actual; i++) {
            float a = rng.nextFloat() * 6.28318f;
            float sp = speed * (0.4f + rng.nextFloat() * 0.8f);
            particles.add(new GameEntities.ParticleFx(
                x, y,
                (float) Math.cos(a) * sp,
                (float) Math.sin(a) * sp,
                size * (0.7f + rng.nextFloat() * 0.6f),
                0.28f + rng.nextFloat() * 0.25f,
                colorRgba
            ));
        }
    }

    public void spawnHdVfx(int fxId, float x, float y, float size, float angleDeg, float duration, int tintRgba) {
        hdVfx.add(new UhdAnimVfx(fxId, x, y, size, angleDeg, duration, tintRgba));
    }

    public void spawnAttackVisual(float x, float y, float angle, ElementType el, float radius) {
        float deg = (float) Math.toDegrees(angle);
        if (el == ElementType.ICE_MAGIC) {
            game.audio.play(ProceduralAudio.Sfx.ICE_CAST);
            game.hdAssets.playHdSfx(12, 1.0f);
            float spd = 430f;
            projectiles.add(new GameEntities.ProjectileEntity(
                x + (float) Math.cos(angle) * 16f,
                y + (float) Math.sin(angle) * 16f,
                (float) Math.cos(angle) * spd,
                (float) Math.sin(angle) * spd,
                radius / spd,
                14f, 0f, ElementType.ICE_MAGIC, false, false, false, false, false
            ));
            spawnHdVfx(14, x, y, 86f, deg, 0.28f, 0x5CE1FFFF);
        } else {
            game.audio.play(el == ElementType.FIRE_MELEE ? ProceduralAudio.Sfx.FIRE_SLASH : ProceduralAudio.Sfx.SLASH);
            game.hdAssets.playHdSfx(el == ElementType.FIRE_MELEE ? 5 : 1, 1.0f);
            slashes.add(new GameEntities.SlashArcVfx(x, y, angle, radius, 0.18f, el));
            spawnHdVfx(
                el == ElementType.FIRE_MELEE ? 1 : 0,
                x + (float) Math.cos(angle) * radius * 0.45f,
                y + (float) Math.sin(angle) * radius * 0.45f,
                radius * 1.55f, deg, 0.28f, el.colorRgba
            );
        }
    }

    /**
     * 3-Hit Combo Chain + Finisher basic attack (Melee / Fire Melee / Ice Magic).
     */
    public float performHeroBasicAttack(HeroController hero, SaveData save, List<GameEntities.EnemyEntity> enemies, DamageTarget targetCb) {
        WeaponArchetype wpn = hero.getActiveWeapon(save);
        ElementType el = wpn.defaultElement;
        float atkSpeed = hero.getEffectiveAttackSpeed() * wpn.baseAttackSpeed;
        hero.basicAtkCooldown = Math.max(0.16f, 0.46f / atkSpeed);
        hero.attackAnimTimer = 0.24f;

        int step = hero.comboStep;
        hero.comboStep = (hero.comboStep + 1) % 3;
        hero.comboChainTimer = 1.4f;
        boolean isFinisher = (step == 2);

        boolean crit = isFinisher || hero.stormhareCritReady > 0f || rng.nextFloat() < hero.stats.critChance;
        if (hero.stormhareCritReady > 0f) hero.stormhareCritReady = 0f;

        float statPower = (el == ElementType.ICE_MAGIC)
            ? (hero.stats.magic * 1.12f)
            : (hero.getEffectiveAttack() * 1.08f);
        float dmg = statPower * wpn.damageCoefficient * (isFinisher ? 1.42f : (step == 1 ? 1.10f : 1.0f));
        if (crit) dmg *= hero.stats.critDamage;

        hero.addAwakening(isFinisher ? 8f : 4f);
        float deg = (float) Math.toDegrees(hero.aimAngle);

        if (wpn.isRangedIce()) {
            hero.triggerAction(isFinisher ? HeroController.ActionAnimKind.STAFF_SUMMON : HeroController.ActionAnimKind.SLASH_0, isFinisher ? 0.36f : 0.24f);
            game.audio.play(ProceduralAudio.Sfx.ICE_CAST);
            game.hdAssets.playHdSfx(10 + step * 2, isFinisher ? 0.9f : 1.1f);
            float vel = 450f;
            if (CombatBalance.hasPair(save.selectedRace, save.hybridRune, RaceType.MAGE, RaceType.RABBIT)) {
                vel *= 1.30f;
            }
            int bolts = isFinisher ? 3 : 1;
            for (int b = 0; b < bolts; b++) {
                float a = hero.aimAngle + (b - (bolts - 1) * 0.5f) * 0.17f;
                projectiles.add(new GameEntities.ProjectileEntity(
                    hero.x + (float) Math.cos(a) * 18f,
                    hero.y + (float) Math.sin(a) * 18f,
                    (float) Math.cos(a) * vel,
                    (float) Math.sin(a) * vel,
                    wpn.baseRange / vel,
                    isFinisher ? 17f : 14f,
                    bolts > 1 ? dmg * 0.58f : dmg,
                    ElementType.ICE_MAGIC, true, isFinisher, isFinisher, true, crit
                ));
            }
            spawnVfx3D(
                GameEntities.Vfx3DEffect.Kind.SLASH_CRESCENT,
                hero.x + (float) Math.cos(hero.aimAngle) * 26f,
                hero.y + (float) Math.sin(hero.aimAngle) * 26f,
                1.5f, deg, 12f, 0.55f, isFinisher ? 1.55f : 1.1f, 0.26f, 240f, 0x4FE8FFFF, false
            );
            if (isFinisher) {
                spawnHdVfx(16, hero.x, hero.y, 120f, deg, 0.32f, 0x5CE1FFFF);
                spawnVfx3D(GameEntities.Vfx3DEffect.Kind.ICE_ERUPTION, hero.x, hero.y, 0.1f, deg, 0f, 0.4f, 1.45f, 0.36f, 180f, 0x4FE8FFFF, false);
                spawnShards3D(hero.x, hero.y, 1.2f, 8, 170f, 0x4FE8FFFF, 0.55f);
                addShake(3.2f, 0.12f);
            }
        } else {
            boolean isVamp = (save.selectedRace == RaceType.VAMPIRE);
            int swingColor = isVamp ? 0xE11D48FF : el.colorRgba;
            HeroController.ActionAnimKind actKind = isFinisher
                ? (isVamp ? HeroController.ActionAnimKind.SANGUINE_TEAR : HeroController.ActionAnimKind.LEAP_SLAM)
                : (step == 1 ? HeroController.ActionAnimKind.SLASH_1 : HeroController.ActionAnimKind.SLASH_0);
            hero.triggerAction(actKind, isFinisher ? (isVamp ? 0.56f : 0.46f) : 0.28f);
            game.audio.play(el == ElementType.FIRE_MELEE ? ProceduralAudio.Sfx.FIRE_SLASH : ProceduralAudio.Sfx.SLASH);
            game.hdAssets.playHdSfx(isFinisher ? 7 : (el == ElementType.FIRE_MELEE ? 4 : 2), 1.0f);
            float arcRadius = wpn.baseRange * (isFinisher ? 1.28f : 1.0f);
            slashes.add(new GameEntities.SlashArcVfx(hero.x, hero.y, hero.aimAngle, arcRadius, 0.20f, el));

            int fxId = isFinisher ? (el == ElementType.FIRE_MELEE ? 25 : 22) : (el == ElementType.FIRE_MELEE ? 1 : 0);
            float hitX = hero.x + (float) Math.cos(hero.aimAngle) * arcRadius * 0.45f;
            float hitY = hero.y + (float) Math.sin(hero.aimAngle) * arcRadius * 0.45f;
            spawnHdVfx(
                fxId, hitX, hitY,
                arcRadius * (isFinisher ? 2.1f : 1.6f),
                deg + (step == 1 ? 180f : 0f),
                0.30f, swingColor
            );
            spawnVfx3D(
                isVamp && isFinisher ? GameEntities.Vfx3DEffect.Kind.SANGUINE_CLAW : GameEntities.Vfx3DEffect.Kind.SLASH_CRESCENT,
                hitX, hitY, 1.4f,
                deg, step == 1 ? 165f : 14f,
                0.90f, isFinisher ? 2.35f : 1.55f, isFinisher ? 0.38f : 0.28f, step == 1 ? -460f : 460f, swingColor, false
            );

            if (isFinisher) {
                hero.hitStopTimer = 0.04f;
                addShake(4.8f, 0.16f);
                camZoomPulse = Math.max(camZoomPulse, 0.06f);
                addFloatingText(isVamp ? "SCARLET RIP!" : "FINISHER!", hero.x, hero.y + 38f, swingColor, 1.10f);
                spawnVfx3D(
                    isVamp ? GameEntities.Vfx3DEffect.Kind.RING_SHOCKWAVE
                        : (el == ElementType.FIRE_MELEE ? GameEntities.Vfx3DEffect.Kind.FIRE_PILLAR : GameEntities.Vfx3DEffect.Kind.DOME_BURST),
                    hitX, hitY, 0.06f, deg, 0f, 0.7f, 2.35f, 0.42f, 240f, swingColor, false
                );
                spawnShards3D(hitX, hitY, 0.8f, 14, 230f, swingColor, 0.68f);
            } else {
                spawnShards3D(hitX, hitY, 1.1f, 6, 155f, swingColor, 0.48f);
            }

            if (enemies != null && targetCb != null) {
                float cosA = (float) Math.cos(hero.aimAngle);
                float sinA = (float) Math.sin(hero.aimAngle);
                for (GameEntities.EnemyEntity en : enemies) {
                    if (!en.alive) continue;
                    float dx = en.x - hero.x;
                    float dy = en.y - hero.y;
                    float d = (float) Math.hypot(dx, dy);
                    if (d <= arcRadius + 24f) {
                        float dot = d < 8f ? 1f : (dx / d) * cosA + (dy / d) * sinA;
                        if (isFinisher || dot >= 0.12f) {
                            targetCb.onHeroHitEnemy(en, dmg, el, crit, false, false, hero.aimAngle, isFinisher ? 220f : 150f);
                            if (el == ElementType.FIRE_MELEE && en.chillTimer > 0f
                                && CombatBalance.hasPair(save.selectedRace, save.hybridRune, RaceType.WARRIOR, RaceType.MAGE)) {
                                spawnHdVfx(14, en.x, en.y, 130f, 0f, 0.32f, 0x5CE1FFFF);
                                targetCb.onHeroHitEnemy(en, dmg * 0.45f, ElementType.ICE_MAGIC, false, true, false, hero.aimAngle, 90f);
                            }
                        }
                    }
                }
            }
        }
        return dmg;
    }

    /**
     * Executes any of the 4 Active Race Skills with 8-frame UHD VFX.
     */
    public float performHeroSkill(
        int slot,
        HeroController hero,
        SaveData save,
        List<GameEntities.EnemyEntity> enemies,
        DamageTarget targetCb
    ) {
        RaceSkillDef.SkillInfo info = hero.consumeSkillCast(slot, save);
        hero.attackAnimTimer = 0.30f;
        hero.addAwakening(12f);

        int rank = Math.max(1, save.skillRanks[slot]);
        float rankMult = 1.0f + (rank - 1) * 0.16f;
        boolean crit = rng.nextFloat() < (hero.stats.critChance + 0.08f);

        float statPool = info.element == ElementType.ICE_MAGIC
            ? hero.stats.magic * 1.18f
            : (info.element == ElementType.SHIELD ? (hero.getEffectiveDefense() * 1.35f + hero.getEffectiveAttack() * 0.6f)
            : hero.getEffectiveAttack() * 1.12f);
        float dmg = statPool * info.damageMult * rankMult;
        if (crit) dmg *= hero.stats.critDamage;

        if (save.selectedRace == RaceType.WARRIOR && slot == 3) {
            hero.rageBuffTimer = 6.0f;
            addFloatingText("WARLORD RAGE!", hero.x, hero.y + 34f, 0xFF7030FF, 1.2f);
        } else if (save.selectedRace == RaceType.RABBIT && slot == 3) {
            hero.hyperBuffTimer = 6.0f;
            addFloatingText("HYPER OVERDRIVE!", hero.x, hero.y + 34f, 0xFACC15FF, 1.2f);
        } else if (save.selectedRace == RaceType.SHARK && slot == 3) {
            hero.aegisBuffTimer = 6.0f;
            hero.bloodShield = Math.min(hero.maxHp * 0.35f, hero.bloodShield + hero.maxHp * 0.18f);
            addFloatingText("ABYSSAL AEGIS!", hero.x, hero.y + 34f, 0x38BDF8FF, 1.2f);
        } else if (save.selectedRace == RaceType.VAMPIRE && slot == 3) {
            hero.feastBuffTimer = 5.5f;
            addFloatingText("NOCTURNE FEAST!", hero.x, hero.y + 34f, 0xFB7185FF, 1.2f);
        } else if (save.selectedRace == RaceType.ANGEL && slot == 1) {
            float heal = hero.maxHp * (0.24f + rank * 0.03f);
            hero.healWithOverhealShield(heal);
            hero.burnTimer = 0f;
            hero.chillTimer = 0f;
            if (save.skillRanks[6] > 0) hero.mana = Math.min(hero.maxMana, hero.mana + hero.maxMana * 0.25f);
            addFloatingText("+" + Math.round(heal) + " HALO", hero.x, hero.y + 32f, 0x4ADE80FF, 1.25f);
            spawnHdVfx(18, hero.x, hero.y, 190f, 0f, 0.45f, 0xFDE047FF);
        } else if (save.selectedRace == RaceType.ANGEL && slot == 3) {
            hero.invulnTimer = Math.max(hero.invulnTimer, 1.8f);
            hero.healWithOverhealShield(hero.maxHp * 0.18f);
            addFloatingText("SANCTUARY!", hero.x, hero.y + 34f, 0xFDE047FF, 1.25f);
        }

        if ((save.selectedRace == RaceType.SHARK && slot == 1)
            || (save.selectedRace == RaceType.VAMPIRE && slot == 0)
            || (save.selectedRace == RaceType.RABBIT && slot == 0)
            || (save.selectedRace == RaceType.WARRIOR && slot == 2)
            || (save.selectedRace == RaceType.ANGEL && slot == 2)) {
            hero.dashDirX = (float) Math.cos(hero.aimAngle);
            hero.dashDirY = (float) Math.sin(hero.aimAngle);
            hero.dashTimer = 0.16f;
            hero.invulnTimer = Math.max(hero.invulnTimer, 0.22f);
        }

        int vfxIdx = save.selectedRace.ordinal() * 4 + slot;
        float deg = (float) Math.toDegrees(hero.aimAngle);
        boolean isDashMove = (save.selectedRace == RaceType.SHARK && slot == 1)
            || (save.selectedRace == RaceType.VAMPIRE && slot == 0)
            || (save.selectedRace == RaceType.RABBIT && slot == 0)
            || (save.selectedRace == RaceType.WARRIOR && slot == 2)
            || (save.selectedRace == RaceType.ANGEL && slot == 2);

        HeroController.ActionAnimKind skillAct;
        float actDur;
        if (save.selectedRace == RaceType.VAMPIRE) {
            if (slot == 0) {
                skillAct = HeroController.ActionAnimKind.SANGUINE_DRAIN;
                actDur = 0.72f;
            } else if (slot == 1) {
                skillAct = HeroController.ActionAnimKind.SANGUINE_TEAR;
                actDur = 0.82f;
            } else if (slot == 2) {
                skillAct = HeroController.ActionAnimKind.SANGUINE_DEVOUR;
                actDur = 0.90f;
            } else {
                skillAct = HeroController.ActionAnimKind.SANGUINE_TEAR;
                actDur = 0.76f;
            }
        } else if (info.element == ElementType.SHIELD || (save.selectedRace == RaceType.SHARK && slot == 3) || (save.selectedRace == RaceType.ANGEL && slot == 3)) {
            skillAct = HeroController.ActionAnimKind.SHIELD_BASH;
            actDur = 0.68f;
        } else if (info.shortTag.equals("WHIRL") || info.shortTag.equals("NOVA") || slot == 2) {
            skillAct = HeroController.ActionAnimKind.WHIRLWIND_SPIN;
            actDur = 0.84f;
        } else if (isDashMove) {
            skillAct = HeroController.ActionAnimKind.DASH_BLITZ;
            actDur = 0.64f;
        } else if (info.element == ElementType.ICE_MAGIC || (save.selectedRace == RaceType.ANGEL && slot == 1)) {
            skillAct = HeroController.ActionAnimKind.STAFF_SUMMON;
            actDur = 0.72f;
        } else {
            skillAct = HeroController.ActionAnimKind.LEAP_SLAM;
            actDur = 0.74f;
        }
        hero.triggerAction(skillAct, actDur);
        if (isDashMove) {
            for (int g = 0; g < 3; g++) {
                float gx = hero.x - (float) Math.cos(hero.aimAngle) * (g * 22f);
                float gy = hero.y - (float) Math.sin(hero.aimAngle) * (g * 22f);
                afterimages.add(new GameEntities.AfterimageGhost(
                    gx, gy, deg, 0.36f + g * 0.08f,
                    save.selectedRace == RaceType.VAMPIRE ? 0xE11D48FF : save.selectedRace.colorRgba
                ));
            }
        }
        camZoomPulse = Math.max(camZoomPulse, 0.10f);

        int fxCol = (save.selectedRace == RaceType.VAMPIRE) ? 0xE11D48FF : info.element.colorRgba;
        if (info.element == ElementType.ICE_MAGIC && info.radiusOrRange >= 250f) {
            game.audio.play(ProceduralAudio.Sfx.ICE_CAST);
            game.hdAssets.playHdSfx(20 + slot, 1.0f);
            int count = (slot == 0) ? 5 : 1;
            float spread = (slot == 0) ? 0.16f : 0f;
            boolean piercing = (slot == 1);
            boolean freeze = (slot == 1 || slot == 2);
            for (int i = 0; i < count; i++) {
                float a = hero.aimAngle + (i - (count - 1) * 0.5f) * spread;
                float spd = piercing ? 540f : 420f;
                projectiles.add(new GameEntities.ProjectileEntity(
                    hero.x + (float) Math.cos(a) * 16f,
                    hero.y + (float) Math.sin(a) * 16f,
                    (float) Math.cos(a) * spd,
                    (float) Math.sin(a) * spd,
                    info.radiusOrRange / spd,
                    piercing ? 18f : 14f,
                    count > 1 ? dmg * 0.52f : dmg,
                    ElementType.ICE_MAGIC, true, piercing, freeze, true, crit
                ));
            }
            spawnHdVfx(vfxIdx, hero.x, hero.y, 130f, deg, 0.36f, fxCol);
            spawnVfx3D(GameEntities.Vfx3DEffect.Kind.ICE_ERUPTION, hero.x, hero.y, 0.05f, deg, 0f, 0.9f, 2.7f, 0.62f, 260f, fxCol, false);
            spawnVfx3D(GameEntities.Vfx3DEffect.Kind.VORTEX_TORNADO, hero.x, hero.y, 0.05f, deg, 0f, 0.8f, 2.2f, 0.68f, 480f, fxCol, false);
            spawnVfx3D(GameEntities.Vfx3DEffect.Kind.RING_SHOCKWAVE, hero.x, hero.y, 0.08f, deg, 0f, 0.8f, 2.5f, 0.55f, 220f, fxCol, false);
            spawnShards3D(hero.x, hero.y, 1.2f, 16, 250f, fxCol, 0.65f);
        } else {
            boolean radial = (slot >= 2 || info.shortTag.equals("WHIRL") || info.shortTag.equals("NOVA"));
            game.audio.play(info.element == ElementType.ICE_MAGIC ? ProceduralAudio.Sfx.SHATTER : ProceduralAudio.Sfx.FIRE_SLASH);
            game.hdAssets.playHdSfx(24 + vfxIdx, 1.0f);
            addShake(5.5f, 0.22f);

            float fxX = radial ? hero.x : hero.x + (float) Math.cos(hero.aimAngle) * info.radiusOrRange * 0.4f;
            float fxY = radial ? hero.y : hero.y + (float) Math.sin(hero.aimAngle) * info.radiusOrRange * 0.4f;
            spawnHdVfx(vfxIdx, fxX, fxY, info.radiusOrRange * 2.1f, deg, 0.42f, fxCol);

            float endSc = Math.max(2.2f, info.radiusOrRange * Hero3DRig.WORLD_SCALE * 0.82f);
            if (save.selectedRace == RaceType.VAMPIRE) {
                if (slot == 0) {
                    // Sanguine Drain: helical crimson siphon whip + shockwave
                    spawnVfx3D(GameEntities.Vfx3DEffect.Kind.SANGUINE_TENDRIL, hero.x, hero.y, 1.45f, deg, 0f, 1.1f, 2.55f, 0.65f, 0f, fxCol, false);
                    spawnVfx3D(GameEntities.Vfx3DEffect.Kind.RING_SHOCKWAVE, fxX, fxY, 0.08f, deg, 0f, 0.8f, 2.6f, 0.56f, 260f, fxCol, false);
                } else if (slot == 1) {
                    // Scarlet Tear: triple fanned Sanguine Claw demon slashes!
                    spawnVfx3D(GameEntities.Vfx3DEffect.Kind.SANGUINE_CLAW, fxX, fxY, 1.35f, deg, 12f, 1.15f, endSc * 1.18f, 0.65f, 180f, fxCol, false);
                    spawnVfx3D(GameEntities.Vfx3DEffect.Kind.SANGUINE_CLAW, fxX, fxY, 1.65f, deg + 24f, -18f, 1.0f, endSc * 1.10f, 0.62f, -180f, 0xFF2050FF, false);
                    spawnVfx3D(GameEntities.Vfx3DEffect.Kind.RING_SHOCKWAVE, fxX, fxY, 0.08f, deg, 0f, 0.9f, endSc, 0.56f, 240f, fxCol, false);
                } else if (slot == 2) {
                    // Devourer of Worlds: Blood Tornado + Vortex Dome + Helical Tendril
                    spawnVfx3D(GameEntities.Vfx3DEffect.Kind.VORTEX_TORNADO, hero.x, hero.y, 0.05f, deg, 0f, 1.0f, endSc * 1.25f, 0.78f, 620f, fxCol, false);
                    spawnVfx3D(GameEntities.Vfx3DEffect.Kind.DOME_BURST, hero.x, hero.y, 0.1f, 0f, 0f, 1.0f, endSc * 1.4f, 0.70f, 240f, fxCol, false);
                    spawnVfx3D(GameEntities.Vfx3DEffect.Kind.RING_SHOCKWAVE, hero.x, hero.y, 0.08f, 0f, 0f, 1.0f, endSc * 1.25f, 0.64f, 320f, fxCol, false);
                } else {
                    // Nocturne Feast: Swirling crimson aura + crossed Sanguine Claws
                    spawnVfx3D(GameEntities.Vfx3DEffect.Kind.VORTEX_TORNADO, hero.x, hero.y, 0.05f, deg, 0f, 0.9f, 2.8f, 0.72f, 520f, fxCol, false);
                    spawnVfx3D(GameEntities.Vfx3DEffect.Kind.SANGUINE_CLAW, hero.x, hero.y, 1.55f, deg, 22f, 1.1f, 2.65f, 0.62f, 340f, fxCol, false);
                    spawnVfx3D(GameEntities.Vfx3DEffect.Kind.RING_SHOCKWAVE, hero.x, hero.y, 0.08f, deg, 0f, 0.8f, 2.75f, 0.60f, 220f, fxCol, false);
                }
            } else {
                GameEntities.Vfx3DEffect.Kind primaryKind = (skillAct == HeroController.ActionAnimKind.WHIRLWIND_SPIN)
                    ? GameEntities.Vfx3DEffect.Kind.VORTEX_TORNADO
                    : (info.element == ElementType.ICE_MAGIC ? GameEntities.Vfx3DEffect.Kind.ICE_ERUPTION
                    : (info.element == ElementType.FIRE_MELEE ? GameEntities.Vfx3DEffect.Kind.FIRE_PILLAR : GameEntities.Vfx3DEffect.Kind.DOME_BURST));
                spawnVfx3D(primaryKind, fxX, fxY, 0.05f, deg, 0f, 0.85f, endSc * 1.15f, 0.66f, 420f, fxCol, false);
                spawnVfx3D(GameEntities.Vfx3DEffect.Kind.SLASH_CRESCENT, fxX, fxY, 1.4f, deg, 0f, 1.05f, endSc * 1.25f, 0.54f, 560f, fxCol, false);
                spawnVfx3D(GameEntities.Vfx3DEffect.Kind.RING_SHOCKWAVE, fxX, fxY, 0.08f, deg, 0f, 0.8f, endSc * 1.1f, 0.56f, 280f, fxCol, false);
            }
            spawnShards3D(fxX, fxY, 1.1f, 18, 280f, fxCol, 0.72f);

            if (enemies != null && targetCb != null) {
                float cosA = (float) Math.cos(hero.aimAngle);
                float sinA = (float) Math.sin(hero.aimAngle);
                for (GameEntities.EnemyEntity en : enemies) {
                    if (!en.alive) continue;
                    float dx = en.x - hero.x;
                    float dy = en.y - hero.y;
                    float d = (float) Math.hypot(dx, dy);
                    if (d <= info.radiusOrRange + 24f) {
                        if (!radial && d > 14f) {
                            float dot = (dx / d) * cosA + (dy / d) * sinA;
                            if (dot < 0.05f) continue;
                        }
                        float ang = (float) Math.atan2(dy, dx);
                        targetCb.onHeroHitEnemy(
                            en, dmg, info.element, crit,
                            info.element == ElementType.ICE_MAGIC,
                            slot >= 2 && info.element == ElementType.ICE_MAGIC,
                            ang, radial ? 240f : 170f
                        );
                    }
                }
            }
        }
        return dmg;
    }

    /**
     * v2.0 Race Ultimate Awakening Move!
     */
    public void performHeroUltimate(HeroController hero, SaveData save, List<GameEntities.EnemyEntity> enemies, DamageTarget targetCb) {
        if (!hero.canUseUltimate()) return;
        hero.awakeningCharge = 0f;
        hero.awakeningActiveTimer = 5.0f;
        hero.invulnTimer = Math.max(hero.invulnTimer, 1.4f);
        hero.hitStopTimer = 0.06f;
        addShake(9f, 0.35f);
        game.audio.play(ProceduralAudio.Sfx.BOSS_ROAR);
        game.hdAssets.playHdSfx(40 + save.selectedRace.ordinal(), 0.9f);
        game.triggerHaptic(55);

        ElementType el;
        String title;
        float radius = 260f;
        switch (save.selectedRace) {
            case SHARK:
                el = ElementType.ICE_MAGIC;
                title = "ABYSSAL MAELSTROM!";
                hero.aegisBuffTimer = 7f;
                hero.bloodShield = hero.maxHp * 0.35f;
                break;
            case WARRIOR:
                el = ElementType.FIRE_MELEE;
                title = "INFERNO CATACLYSM!";
                hero.rageBuffTimer = 7f;
                break;
            case MAGE:
                el = ElementType.ICE_MAGIC;
                title = "ABSOLUTE PERMAFROST!";
                radius = 300f;
                break;
            case VAMPIRE:
                el = ElementType.PHYSICAL;
                title = "BLOOD ECLIPSE!";
                hero.feastBuffTimer = 7f;
                hero.healWithOverhealShield(hero.maxHp * 0.30f);
                break;
            case RABBIT:
                el = ElementType.PHYSICAL;
                title = "PHANTOM BLITZ!";
                hero.hyperBuffTimer = 7f;
                break;
            case ANGEL:
            default:
                el = ElementType.ICE_MAGIC;
                title = "SERAPHIC JUDGMENT!";
                hero.healWithOverhealShield(hero.maxHp * 0.42f);
                hero.mana = hero.maxMana;
                break;
        }

        int ultCol = (save.selectedRace == RaceType.VAMPIRE) ? 0xE11D48FF : el.colorRgba;
        addFloatingText(title, hero.x, hero.y + 46f, 0xFACC15FF, 1.55f);
        spawnHdVfx(24 + save.selectedRace.ordinal(), hero.x, hero.y, radius * 2.3f, 0f, 0.65f, ultCol);
        spawnParticles(hero.x, hero.y, 32, ultCol, 280f, 8f);
        camZoomPulse = Math.max(camZoomPulse, 0.18f);

        hero.triggerAction(HeroController.ActionAnimKind.ULTIMATE_ASCEND, 0.96f);
        spawnVfx3D(GameEntities.Vfx3DEffect.Kind.DOME_BURST, hero.x, hero.y, 0.05f, 0f, 0f, 1.2f, 5.1f, 0.90f, 220f, ultCol, false);
        spawnVfx3D(GameEntities.Vfx3DEffect.Kind.RING_SHOCKWAVE, hero.x, hero.y, 0.08f, 0f, 0f, 1.2f, 4.6f, 0.86f, 340f, ultCol, false);
        spawnVfx3D(GameEntities.Vfx3DEffect.Kind.VORTEX_TORNADO, hero.x, hero.y, 0.05f, 0f, 0f, 1.2f, 4.1f, 0.92f, 580f, save.selectedRace == RaceType.VAMPIRE ? 0xE11D48FF : 0xFACC15FF, false);
        if (save.selectedRace == RaceType.VAMPIRE) {
            for (int c = 0; c < 3; c++) {
                float ca = (float) Math.toDegrees(hero.aimAngle) + c * 120f;
                spawnVfx3D(GameEntities.Vfx3DEffect.Kind.SANGUINE_CLAW, hero.x, hero.y, 1.5f, ca, 16f, 1.3f, 4.0f, 0.85f, 260f, 0xE11D48FF, false);
                spawnVfx3D(GameEntities.Vfx3DEffect.Kind.SANGUINE_TENDRIL, hero.x, hero.y, 1.4f, ca, 0f, 1.2f, 3.2f, 0.82f, 200f, 0xE11D48FF, false);
            }
        } else {
            spawnVfx3D(
                el == ElementType.ICE_MAGIC ? GameEntities.Vfx3DEffect.Kind.ICE_ERUPTION : GameEntities.Vfx3DEffect.Kind.FIRE_PILLAR,
                hero.x, hero.y, 0.05f, 0f, 0f, 1.4f, 4.4f, 0.88f, 320f, ultCol, false
            );
        }
        for (int m = 0; m < 3; m++) {
            float ma = hero.aimAngle + m * 2.094f;
            float mx = hero.x + (float) Math.cos(ma) * 90f;
            float my = hero.y + (float) Math.sin(ma) * 90f;
            spawnVfx3D(GameEntities.Vfx3DEffect.Kind.METEOR_DROP, mx, my, 0.2f, 0f, 0f, 1.3f, 2.4f, 0.65f, 360f, ultCol, true);
        }
        spawnShards3D(hero.x, hero.y, 1.8f, 32, 350f, ultCol, 0.88f);

        float ultDmg = (el == ElementType.ICE_MAGIC ? hero.stats.magic : hero.getEffectiveAttack()) * 3.6f;
        if (enemies != null && targetCb != null) {
            for (GameEntities.EnemyEntity en : enemies) {
                if (!en.alive) continue;
                float dx = en.x - hero.x;
                float dy = en.y - hero.y;
                float d = (float) Math.hypot(dx, dy);
                if (d <= radius) {
                    float ang = (float) Math.atan2(dy, dx);
                    targetCb.onHeroHitEnemy(en, ultDmg, el, true, el == ElementType.ICE_MAGIC, el == ElementType.ICE_MAGIC, ang, 310f);
                }
            }
        }
    }

    /**
     * Updates Companion Pet positioning & combat attacks/heals.
     */
    public void updatePetCompanion(float dt, HeroController hero, SaveData save, List<GameEntities.EnemyEntity> enemies, DamageTarget targetCb) {
        if (save.equippedPet == null) return;
        float targetX = hero.x - (float) Math.cos(hero.aimAngle) * 34f;
        float targetY = hero.y - (float) Math.sin(hero.aimAngle) * 34f + 16f;
        if (hero.petX == 0f && hero.petY == 0f) {
            hero.petX = targetX;
            hero.petY = targetY;
        }
        hero.petX += (targetX - hero.petX) * Math.min(1f, dt * 6f);
        hero.petY += (targetY - hero.petY) * Math.min(1f, dt * 6f);

        hero.petAttackTimer -= dt;
        if (hero.petAttackTimer <= 0f) {
            hero.petAttackTimer = 2.2f;
            if (save.equippedPet == PetType.MINI_CHERUB) {
                hero.healWithOverhealShield(hero.maxHp * 0.04f);
                spawnParticles(hero.x, hero.y, 6, 0x4ADE80FF, 80f, 4f);
            }
            if (enemies != null && targetCb != null) {
                GameEntities.EnemyEntity nearest = null;
                float best = 290f;
                for (GameEntities.EnemyEntity en : enemies) {
                    if (!en.alive) continue;
                    float d = (float) Math.hypot(en.x - hero.petX, en.y - hero.petY);
                    if (d < best) { best = d; nearest = en; }
                }
                if (nearest != null) {
                    float ang = (float) Math.atan2(nearest.y - hero.petY, nearest.x - hero.petX);
                    float petDmg = Math.max(12f, (hero.stats.magic + hero.getEffectiveAttack()) * 0.35f);
                    if (save.equippedPet == PetType.MINI_SHARK) {
                        spawnHdVfx(28, hero.petX, hero.petY, 120f, 0f, 0.28f, save.equippedPet.colorRgba);
                        targetCb.onHeroHitEnemy(nearest, petDmg, ElementType.ICE_MAGIC, false, true, false, ang, 110f);
                    } else {
                        projectiles.add(new GameEntities.ProjectileEntity(
                            hero.petX, hero.petY,
                            (float) Math.cos(ang) * 360f, (float) Math.sin(ang) * 360f,
                            0.9f, 11f, petDmg, save.equippedPet.element, true, false, false, true, false
                        ));
                    }
                }
            }
        }
    }

    public void updateVfx(float dt) {
        if (screenShakeTimer > 0f) {
            screenShakeTimer -= dt;
            if (screenShakeTimer <= 0f) screenShakeStrength = 0f;
        }
        if (camZoomPulse > 0f) {
            camZoomPulse = Math.max(0f, camZoomPulse - dt * 0.42f);
        }

        Iterator<UhdAnimVfx> hit = hdVfx.iterator();
        while (hit.hasNext()) {
            UhdAnimVfx v = hit.next();
            v.elapsed += dt;
            if (v.elapsed >= v.duration) hit.remove();
        }

        Iterator<GameEntities.SlashArcVfx> sit = slashes.iterator();
        while (sit.hasNext()) {
            GameEntities.SlashArcVfx s = sit.next();
            s.life -= dt;
            if (s.life <= 0f) sit.remove();
        }

        Iterator<GameEntities.ParticleFx> pit = particles.iterator();
        while (pit.hasNext()) {
            GameEntities.ParticleFx p = pit.next();
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.vx *= 0.92f;
            p.vy *= 0.92f;
            p.life -= dt;
            if (p.life <= 0f) pit.remove();
        }

        Iterator<GameEntities.FloatingText> tit = texts.iterator();
        while (tit.hasNext()) {
            GameEntities.FloatingText t = tit.next();
            t.y += t.vy * dt;
            t.life -= dt;
            if (t.life <= 0f) tit.remove();
        }

        Iterator<GameEntities.Vfx3DEffect> v3it = vfx3d.iterator();
        while (v3it.hasNext()) {
            GameEntities.Vfx3DEffect fx = v3it.next();
            fx.elapsed += dt;
            if (fx.elapsed >= fx.duration) v3it.remove();
        }

        Iterator<GameEntities.Shard3DParticle> shIt = shards3d.iterator();
        while (shIt.hasNext()) {
            GameEntities.Shard3DParticle sh = shIt.next();
            sh.x += sh.vx * dt;
            sh.y += sh.vy * dt;
            sh.vy3D += -28f * dt;
            sh.y3D += sh.vy3D * dt;
            if (sh.y3D <= 0.16f && sh.vy3D < 0f) {
                sh.y3D = 0.16f;
                sh.vy3D = -sh.vy3D * 0.42f;
                sh.vx *= 0.74f;
                sh.vy *= 0.74f;
            }
            sh.life -= dt;
            if (sh.life <= 0f) shIt.remove();
        }

        Iterator<GameEntities.AfterimageGhost> agIt = afterimages.iterator();
        while (agIt.hasNext()) {
            GameEntities.AfterimageGhost ag = agIt.next();
            ag.life -= dt;
            if (ag.life <= 0f) agIt.remove();
        }
    }

    public void renderWorldVfx(SpriteBatch batch) {
        for (GameEntities.TelegraphAoe t : telegraphs) {
            float prog = Math.min(1f, t.elapsed / Math.max(0.05f, t.duration));
            if (t.element == ElementType.ICE_MAGIC) {
                batch.setColor(0.22f, 0.78f, 0.98f, 0.22f + prog * 0.35f);
            } else {
                batch.setColor(0.95f, 0.25f, 0.20f, 0.22f + prog * 0.38f);
            }
            float outer = t.radius * 2f;
            batch.draw(game.sprites.circleGlow, t.x - t.radius, t.y - t.radius, outer, outer);
            float inner = outer * prog;
            batch.setColor(1f, 0.95f, 0.85f, 0.45f);
            batch.draw(game.sprites.circleGlow, t.x - inner * 0.5f, t.y - inner * 0.5f, inner, inner);
        }

        for (UhdAnimVfx v : hdVfx) {
            int frame = Math.min(7, (int) ((v.elapsed / Math.max(0.01f, v.duration)) * 8f));
            TextureRegion reg = game.hdAssets.getVfxFrame(v.fxId, frame);
            Color c = new Color(v.tintRgba);
            c.a = 0.92f;
            batch.setColor(c);
            batch.draw(
                reg,
                v.x - v.size * 0.5f, v.y - v.size * 0.5f,
                v.size * 0.5f, v.size * 0.5f,
                v.size, v.size, 1f, 1f, v.angleDeg
            );
        }

        for (GameEntities.ProjectileEntity p : projectiles) {
            batch.setColor(0.38f, 0.90f, 1f, 0.45f);
            batch.draw(game.sprites.circleGlow, p.x - p.radius * 1.6f, p.y - p.radius * 1.6f, p.radius * 3.2f, p.radius * 3.2f);
            batch.setColor(Color.WHITE);
            float deg = (float) Math.toDegrees(Math.atan2(p.vy, p.vx));
            TextureRegion bolt = p.element == ElementType.ICE_MAGIC
                ? game.hdAssets.getVfxFrame(14, (int) (p.life * 20f) % 8)
                : game.hdAssets.getVfxFrame(1, (int) (p.life * 20f) % 8);
            batch.draw(bolt, p.x - 18f, p.y - 18f, 18f, 18f, 36f, 36f, 1f, 1f, deg);
        }

        for (GameEntities.ParticleFx p : particles) {
            Color c = new Color(p.colorRgba);
            c.a *= Math.max(0f, p.life / p.maxLife);
            batch.setColor(c);
            batch.draw(game.sprites.circleGlow, p.x - p.size, p.y - p.size, p.size * 2f, p.size * 2f);
        }

        BitmapFont f = game.ui.fontSmall;
        float prevScaleX = f.getData().scaleX;
        float prevScaleY = f.getData().scaleY;
        for (GameEntities.FloatingText t : texts) {
            Color c = new Color(t.colorRgba);
            c.a = Math.min(1f, t.life / t.maxLife * 1.4f);
            f.setColor(c);
            f.getData().setScale(prevScaleX * t.scale, prevScaleY * t.scale);
            f.draw(batch, t.text, t.x - 16f, t.y);
        }
        f.getData().setScale(prevScaleX, prevScaleY);
        f.setColor(Color.WHITE);
        batch.setColor(Color.WHITE);
    }

    public void renderProjectedVfxAndTexts(
        SpriteBatch batch, Stage uiStage, World3DRenderer world3d, float camZoom
    ) {
        Vector2 p2 = tmpProj;
        float zScale = Math.max(0.75f, Math.min(1.65f, camZoom)) * 1.35f;

        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
        for (UhdAnimVfx v : hdVfx) {
            world3d.projectToStage(v.x, 1.4f, v.y, uiStage, p2);
            if (p2.x < -400f) continue;
            int frame = Math.min(7, (int) ((v.elapsed / Math.max(0.01f, v.duration)) * 8f));
            TextureRegion reg = game.hdAssets.getVfxFrame(v.fxId, frame);
            Color c = new Color(v.tintRgba);
            c.a = 0.88f;
            batch.setColor(c);
            float sz = v.size * zScale;
            batch.draw(
                reg,
                p2.x - sz * 0.5f, p2.y - sz * 0.5f,
                sz * 0.5f, sz * 0.5f,
                sz, sz, 1f, 1f, v.angleDeg
            );
        }

        for (GameEntities.ParticleFx p : particles) {
            world3d.projectToStage(p.x, 1.25f, p.y, uiStage, p2);
            if (p2.x < -200f) continue;
            Color c = new Color(p.colorRgba);
            c.a *= Math.max(0f, p.life / p.maxLife);
            batch.setColor(c);
            float sz = p.size * 2.1f * zScale;
            batch.draw(game.sprites.circleGlow, p2.x - sz * 0.5f, p2.y - sz * 0.5f, sz, sz);
        }
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);

        BitmapFont f = game.ui.fontMed;
        float prevScaleX = f.getData().scaleX;
        float prevScaleY = f.getData().scaleY;
        for (GameEntities.FloatingText t : texts) {
            world3d.projectToStage(t.x, 3.6f, t.y, uiStage, p2);
            if (p2.x < -200f) continue;
            Color c = new Color(t.colorRgba);
            c.a = Math.min(1f, t.life / t.maxLife * 1.4f);
            f.setColor(c);
            f.getData().setScale(prevScaleX * t.scale * 0.88f, prevScaleY * t.scale * 0.88f);
            f.draw(batch, t.text, p2.x - 24f, p2.y + (t.maxLife - t.life) * 28f);
        }
        f.getData().setScale(prevScaleX, prevScaleY);
        f.setColor(Color.WHITE);
        batch.setColor(Color.WHITE);
    }

    public static void drawHeroSprite(
        SpriteBatch batch,
        FrostEmberGame game,
        float x, float y, float aimAngle,
        RaceType race, WeaponArchetype weapon,
        boolean blocking, boolean dashing, boolean flying, float hitFlashTimer,
        float animTime
    ) {
        drawHeroSpriteHd(batch, game, x, y, aimAngle, race, weapon, 0, false, false, blocking, dashing, flying, hitFlashTimer, animTime);
    }

    public static void drawHeroSpriteHd(
        SpriteBatch batch,
        FrostEmberGame game,
        float x, float y, float aimAngle,
        RaceType race, WeaponArchetype weapon, int weaponVariant,
        boolean moving, boolean attacking,
        boolean blocking, boolean dashing, boolean flying, float hitFlashTimer,
        float animTime
    ) {
        float flyBob = flying ? (5f + (float) Math.sin(animTime * 5f) * 3.5f) : 0f;
        batch.setColor(0f, 0f, 0f, flying ? 0.28f : 0.45f);
        float sw = flying ? 28f : 38f;
        batch.draw(game.sprites.circleGlow, x - sw * 0.5f, y - 18f, sw, 14f);

        int animState = dashing ? 3 : (attacking ? 2 : (moving ? 1 : 0));
        int frame = ((int) (animTime * 11f)) % 8;
        TextureRegion reg = game.hdAssets.getRaceFrame(race, animState, frame);

        if (hitFlashTimer > 0f) batch.setColor(1f, 0.35f, 0.35f, 1f);
        else if (dashing) batch.setColor(0.65f, 0.92f, 1f, 0.78f);
        else batch.setColor(Color.WHITE);

        boolean flipX = Math.cos(aimAngle) < -0.1f;
        float drawX = flipX ? x + 28f : x - 28f;
        float drawW = flipX ? -56f : 56f;
        batch.draw(reg, drawX, y - 24f + flyBob, drawW, 56f);

        if (weapon != null) {
            TextureRegion wReg = game.hdAssets.getWeaponTexture(weapon, weaponVariant);
            float wx = x + (float) Math.cos(aimAngle) * 20f;
            float wy = y + (float) Math.sin(aimAngle) * 20f + flyBob;
            float deg = (float) Math.toDegrees(aimAngle) - 45f;
            batch.setColor(Color.WHITE);
            batch.draw(wReg, wx - 18f, wy - 18f, 18f, 18f, 36f, 36f, 1f, 1f, deg);
        }

        if (blocking) {
            TextureRegion shFx = game.hdAssets.getVfxFrame(30, frame);
            batch.setColor(0.38f, 0.85f, 1f, 0.55f);
            batch.draw(shFx, x - 34f, y - 34f + flyBob, 68f, 68f);
        }
        batch.setColor(Color.WHITE);
    }

    public static void drawPetCompanion(SpriteBatch batch, FrostEmberGame game, HeroController hero, SaveData save, float animTime) {
        if (save.equippedPet == null) return;
        float bob = (float) Math.sin(animTime * 4.5f) * 4f;
        TextureRegion pReg = game.hdAssets.getPetPortrait(save.equippedPet);
        batch.setColor(Color.WHITE);
        batch.draw(pReg, hero.petX - 15f, hero.petY - 15f + bob, 30f, 30f);
    }
}
