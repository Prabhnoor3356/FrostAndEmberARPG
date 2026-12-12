package com.frostember.game.entities;

import com.frostember.game.data.RaceSkillDef;
import com.frostember.shared.model.*;

/**
 * Live runtime hero state & combat controller shared between Story Dungeons,
 * Town Hub, and PvP Arena.
 */
public class HeroController {
    public float x, y;
    public float vx, vy;
    public float aimAngle = 0f;

    public float hp, maxHp;
    public float mana, maxMana;
    public float bloodShield = 0f; // Crimson Nocturne 3pc / Shark Aegis shield

    public CombatBalance.DerivedStats stats;

    // Cooldowns & active state timers
    public float basicAtkCooldown = 0f;
    public float dashCooldown = 0f;
    public float dashTimer = 0f;
    public float dashDirX = 1f, dashDirY = 0f;
    public float invulnTimer = 0f;

    public boolean blocking = false;
    public float perfectParryTimer = 0f;

    public final float[] skillCooldowns = new float[4];
    public final float[] skillMaxCooldowns = new float[4];

    // Buff timers
    public float rageBuffTimer = 0f;
    public float hyperBuffTimer = 0f;
    public float aegisBuffTimer = 0f;
    public float feastBuffTimer = 0f;
    public float stormhareCritReady = 0f;
    public float rageStacks = 0f;
    public float seraphPulseTimer = 0f;
    public float hazardTickTimer = 0f;
    public float chillTimer = 0f;
    public float burnTimer = 0f;
    public float burnTick = 0f;
    public float hitFlashTimer = 0f;
    public boolean graceReviveUsed = false;

    public int comboCount = 0;
    public float comboResetTimer = 0f;

    // v2.0 Combo chain, Crazy 3D Action Animations, Awakening Ultimate, Hit-Stop & Companion Pet state
    public enum ActionAnimKind {
        NONE, SLASH_0, SLASH_1, LEAP_SLAM, WHIRLWIND_SPIN, STAFF_SUMMON, SHIELD_BASH,
        DASH_BLITZ, ULTIMATE_ASCEND, SANGUINE_TEAR, SANGUINE_DRAIN, SANGUINE_DEVOUR
    }
    public ActionAnimKind activeAction = ActionAnimKind.NONE;
    public float activeActionDuration = 0.25f;
    public int comboStep = 0;
    public float comboChainTimer = 0f;
    public float attackAnimTimer = 0f;
    public float awakeningCharge = 45f; // 0..100
    public float awakeningActiveTimer = 0f;
    public float hitStopTimer = 0f;
    public float petX, petY, petAttackTimer = 1.5f;

    public void triggerAction(ActionAnimKind kind, float duration) {
        this.activeAction = kind;
        this.activeActionDuration = Math.max(0.14f, duration);
        this.attackAnimTimer = this.activeActionDuration;
    }

    public HeroController(SaveData save) {
        recomputeFromSave(save, true);
    }

    public void recomputeFromSave(SaveData save, boolean refillVitals) {
        this.stats = CombatBalance.computeStats(save);

        // Apply Race Passive Ranks from skillRanks[4..6]
        int p0 = save.skillRanks.length > 4 ? save.skillRanks[4] : 0;
        int p1 = save.skillRanks.length > 5 ? save.skillRanks[5] : 0;
        int p2 = save.skillRanks.length > 6 ? save.skillRanks[6] : 0;

        switch (save.selectedRace) {
            case SHARK:
                stats.defense *= (1f + p0 * 0.08f);
                stats.maxHp *= (1f + p0 * 0.06f);
                stats.blockMitigation = Math.min(0.88f, stats.blockMitigation + p2 * 0.05f);
                break;
            case WARRIOR:
                stats.critDamage += p2 * 0.12f;
                stats.critChance = Math.min(0.70f, stats.critChance + p2 * 0.04f);
                break;
            case MAGE:
                stats.maxMana *= (1f + p1 * 0.12f);
                stats.manaRegen *= (1f + p1 * 0.12f);
                break;
            case VAMPIRE:
                stats.lifesteal = Math.min(0.36f, stats.lifesteal + p0 * 0.035f);
                stats.critChance = Math.min(0.70f, stats.critChance + p1 * 0.05f);
                break;
            case RABBIT:
                stats.moveSpeed = Math.min(370f, stats.moveSpeed * (1f + p0 * 0.07f));
                stats.cooldownHaste = Math.min(0.55f, stats.cooldownHaste + p2 * 0.06f);
                break;
            case ANGEL:
                stats.recovery *= (1f + p0 * 0.15f);
                stats.canFly = true;
                break;
        }

        this.maxHp = stats.maxHp;
        this.maxMana = stats.maxMana;
        if (refillVitals) {
            this.hp = this.maxHp;
            this.mana = this.maxMana;
            this.bloodShield = 0f;
            this.graceReviveUsed = false;
        } else {
            this.hp = Math.min(this.hp, this.maxHp);
            this.mana = Math.min(this.mana, this.maxMana);
        }
    }

    public void updateTimers(float dt) {
        if (basicAtkCooldown > 0f) basicAtkCooldown -= dt;
        if (dashCooldown > 0f) dashCooldown -= dt;
        if (dashTimer > 0f) dashTimer -= dt;
        if (invulnTimer > 0f) invulnTimer -= dt;
        if (perfectParryTimer > 0f) perfectParryTimer -= dt;
        if (hitFlashTimer > 0f) hitFlashTimer -= dt;
        if (chillTimer > 0f) chillTimer -= dt;
        if (burnTimer > 0f) burnTimer -= dt;
        if (rageBuffTimer > 0f) rageBuffTimer -= dt;
        if (hyperBuffTimer > 0f) hyperBuffTimer -= dt;
        if (aegisBuffTimer > 0f) aegisBuffTimer -= dt;
        if (feastBuffTimer > 0f) feastBuffTimer -= dt;
        if (stormhareCritReady > 0f) stormhareCritReady -= dt;
        if (attackAnimTimer > 0f) {
            attackAnimTimer -= dt;
            if (attackAnimTimer <= 0f) activeAction = ActionAnimKind.NONE;
        }
        if (awakeningActiveTimer > 0f) awakeningActiveTimer -= dt;
        if (hitStopTimer > 0f) hitStopTimer -= dt;
        if (comboChainTimer > 0f) {
            comboChainTimer -= dt;
            if (comboChainTimer <= 0f) comboStep = 0;
        }
        if (comboResetTimer > 0f) {
            comboResetTimer -= dt;
            if (comboResetTimer <= 0f) comboCount = 0;
        }

        float cdRate = hyperBuffTimer > 0f ? 1.55f : 1.0f;
        for (int i = 0; i < 4; i++) {
            if (skillCooldowns[i] > 0f) skillCooldowns[i] = Math.max(0f, skillCooldowns[i] - dt * cdRate);
        }

        // Passive recovery & mana regen
        float hpRec = stats.recovery;
        if (hp > 0f && hp < maxHp) {
            hp = Math.min(maxHp, hp + hpRec * dt);
        }
        mana = Math.min(maxMana, mana + stats.manaRegen * dt);
    }

    public float getEffectiveMoveSpeed() {
        float spd = stats.moveSpeed;
        if (hyperBuffTimer > 0f) spd *= 1.38f;
        if (blocking) spd *= 0.56f;
        if (chillTimer > 0f) spd *= 0.72f;
        return spd;
    }

    public float getEffectiveAttack() {
        float a = stats.attack * (1f + rageStacks * 0.04f);
        if (rageBuffTimer > 0f) a *= 1.35f;
        return a;
    }

    public float getEffectiveDefense() {
        return aegisBuffTimer > 0f ? stats.defense * 1.45f : stats.defense;
    }

    public float getEffectiveLifesteal() {
        return feastBuffTimer > 0f ? Math.min(0.45f, stats.lifesteal + 0.15f) : stats.lifesteal;
    }

    public float getEffectiveAttackSpeed() {
        float s = stats.attackSpeed;
        if (rageBuffTimer > 0f) s += 0.25f;
        if (hyperBuffTimer > 0f) s += 0.35f;
        return s;
    }

    public void startBlock(boolean active) {
        if (active && !blocking) {
            perfectParryTimer = 0.26f; // Timed Perfect Parry window!
        }
        blocking = active;
    }

    public boolean tryDash(float moveX, float moveY, SaveData save) {
        if (dashCooldown > 0f || dashTimer > 0f) return false;
        float len = (float) Math.hypot(moveX, moveY);
        if (len > 0.1f) {
            dashDirX = moveX / len;
            dashDirY = moveY / len;
        } else {
            dashDirX = (float) Math.cos(aimAngle);
            dashDirY = (float) Math.sin(aimAngle);
        }
        dashTimer = 0.19f;
        invulnTimer = 0.25f;
        float baseCd = save.selectedRace == RaceType.RABBIT ? 1.15f : 1.75f;
        dashCooldown = baseCd * (1f - stats.cooldownHaste);
        if (stats.hasSet3(SetBonus.STORMHARE_STRIKER) || (save.selectedRace == RaceType.RABBIT && save.skillRanks[5] > 0)) {
            stormhareCritReady = 2.5f;
        }
        return true;
    }

    public boolean canCastSkill(int idx, SaveData save) {
        if (idx < 0 || idx > 3) return false;
        RaceSkillDef.SkillInfo[] defs = RaceSkillDef.getSkills(save.selectedRace);
        return skillCooldowns[idx] <= 0f && mana >= defs[idx].manaCost;
    }

    public RaceSkillDef.SkillInfo consumeSkillCast(int idx, SaveData save) {
        RaceSkillDef.SkillInfo info = RaceSkillDef.getSkills(save.selectedRace)[idx];
        mana = Math.max(0f, mana - info.manaCost);
        float cd = info.baseCooldown * (1f - stats.cooldownHaste);
        skillCooldowns[idx] = cd;
        skillMaxCooldowns[idx] = cd;
        return info;
    }

    public void healWithOverhealShield(float amount) {
        if (amount <= 0f) return;
        float prev = hp;
        hp = Math.min(maxHp, hp + amount);
        float overflow = (prev + amount) - maxHp;
        if (overflow > 0f && stats.hasSet3(SetBonus.CRIMSON_NOCTURNE)) {
            bloodShield = Math.min(maxHp * 0.25f, bloodShield + overflow * 0.85f);
        }
    }

    public float absorbDamage(float rawDmg, ElementType el, SaveData save) {
        if (invulnTimer > 0f) return 0f;
        boolean parried = blocking && perfectParryTimer > 0f;
        float dmg = CombatBalance.applyArmorMitigation(rawDmg, getEffectiveDefense(), el);
        if (parried) {
            dmg *= 0.10f;
        } else if (blocking) {
            dmg *= (1f - stats.blockMitigation);
        }

        if (bloodShield > 0f) {
            float absorbed = Math.min(bloodShield, dmg);
            bloodShield -= absorbed;
            dmg -= absorbed;
        }
        hp -= dmg;
        hitFlashTimer = 0.14f;

        // Angel Grace Revive passive
        if (hp <= 0f && !graceReviveUsed && (save.selectedRace == RaceType.ANGEL || save.hybridRune == RaceType.ANGEL)) {
            int p1 = save.skillRanks.length > 5 ? save.skillRanks[5] : 0;
            if (p1 > 0 || save.selectedRace == RaceType.ANGEL) {
                graceReviveUsed = true;
                hp = maxHp * 0.35f;
                invulnTimer = 2.0f;
            }
        }
        return dmg;
    }

    public void addAwakening(float amount) {
        awakeningCharge = Math.min(100f, awakeningCharge + amount);
    }

    public boolean canUseUltimate() {
        return awakeningCharge >= 100f;
    }

    public GearItem getActiveWeaponItem(SaveData save) {
        return save.equipped.get(GearSlot.WEAPON);
    }

    public WeaponArchetype getActiveWeapon(SaveData save) {
        GearItem w = save.equipped.get(GearSlot.WEAPON);
        return w != null ? w.archetype : WeaponArchetype.BROADSWORD;
    }
}
