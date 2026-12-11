package com.frostember.shared.model;

import java.util.EnumMap;
import java.util.Map;

/**
 * Balanced RPG stat aggregation & combat damage resolution shared identically
 * between Story Mode client and Online PvP server.
 */
public final class CombatBalance {
    private CombatBalance() {}

    public static class DerivedStats {
        public float maxHp;
        public float maxMana;
        public float attack;
        public float magic;       // Strictly Ice Magic power
        public float defense;
        public float moveSpeed;
        public float lifesteal;   // 0.0 .. 0.40
        public float recovery;    // HP/sec
        public float manaRegen;   // MP/sec
        public float critChance;  // 0.0 .. 0.65
        public float critDamage;  // multiplier e.g. 1.65f
        public float blockMitigation; // 0.50 .. 0.85
        public float attackSpeed; // multiplier e.g. 1.0f .. 2.2f
        public float cooldownHaste; // 0.0 .. 0.50 reduction
        public boolean canFly;
        public Map<SetBonus, Integer> setCounts = new EnumMap<>(SetBonus.class);

        public boolean hasSet2(SetBonus bonus) {
            Integer c = setCounts.get(bonus);
            return c != null && c >= 2;
        }

        public boolean hasSet3(SetBonus bonus) {
            Integer c = setCounts.get(bonus);
            return c != null && c >= 3;
        }
    }

    public static DerivedStats computeStats(SaveData save) {
        RaceType primary = save.selectedRace;
        RaceType hybrid = save.hybridRune;
        int lvl = Math.max(1, save.heroLevel);

        DerivedStats s = new DerivedStats();
        float lvlScale = 1.0f + (lvl - 1) * 0.085f;

        s.maxHp = primary.baseHp * lvlScale + save.statDef * 12f + save.statAtk * 4f;
        s.maxMana = primary.baseMana * (1f + (lvl - 1) * 0.05f) + save.statMag * 9f;
        s.attack = primary.baseAttack * lvlScale + save.statAtk * 3.2f;
        s.magic = primary.baseMagic * lvlScale + save.statMag * 3.4f;
        s.defense = primary.baseDefense * lvlScale + save.statDef * 2.4f;
        s.moveSpeed = primary.baseMoveSpeed + Math.min(85f, save.statSpd * 3.2f);
        s.lifesteal = primary.baseLifesteal + save.statLeech * 0.008f;
        s.recovery = primary.baseRecovery + save.statRec * 0.85f;
        s.manaRegen = 4.5f + primary.baseMagic * 0.14f + save.statMag * 0.25f + save.statRec * 0.35f;
        s.critChance = 0.07f + save.statAtk * 0.004f + save.statSpd * 0.003f;
        s.critDamage = 1.60f;
        s.blockMitigation = 0.55f + (primary == RaceType.SHARK ? 0.12f : 0f);
        s.attackSpeed = 1.0f + save.statSpd * 0.015f;
        s.cooldownHaste = Math.min(0.45f, save.statSpd * 0.008f + (primary == RaceType.RABBIT ? 0.10f : 0f));
        s.canFly = primary.canFly;

        // Hybrid Rune secondary bonuses (balanced 40% stat resonance + unique fusion perks)
        if (hybrid != null && hybrid != primary) {
            s.maxHp += hybrid.baseHp * 0.18f;
            s.maxMana += hybrid.baseMana * 0.18f;
            s.attack += hybrid.baseAttack * 0.32f;
            s.magic += hybrid.baseMagic * 0.32f;
            s.defense += hybrid.baseDefense * 0.32f;
            s.moveSpeed += (hybrid.baseMoveSpeed - 140f) * 0.45f;
            s.lifesteal += hybrid.baseLifesteal * 0.45f;
            s.recovery += hybrid.baseRecovery * 0.45f;
            if (hybrid.canFly) {
                s.canFly = true;
            }
            if (hasPair(primary, hybrid, RaceType.SHARK, RaceType.WARRIOR)) {
                s.attack += s.defense * 0.15f;
            }
            if (hasPair(primary, hybrid, RaceType.SHARK, RaceType.MAGE)) {
                s.magic += s.defense * 0.18f;
            }
            if (hasPair(primary, hybrid, RaceType.WARRIOR, RaceType.RABBIT)) {
                s.attackSpeed += 0.20f;
            }
            if (hasPair(primary, hybrid, RaceType.MAGE, RaceType.RABBIT)) {
                s.cooldownHaste += 0.18f;
            }
            if (hasPair(primary, hybrid, RaceType.MAGE, RaceType.ANGEL)) {
                s.manaRegen *= 1.25f;
            }
            if (hasPair(primary, hybrid, RaceType.SHARK, RaceType.ANGEL)) {
                s.blockMitigation += 0.12f;
            }
        }

        // Aggregate all 8 gear slots
        for (GearSlot slot : GearSlot.values()) {
            GearItem item = save.equipped.get(slot);
            if (item == null) continue;
            s.attack += item.getEffectiveAttack();
            s.magic += item.getEffectiveMagic();
            s.defense += item.getEffectiveDefense();
            s.maxHp += item.getEffectiveHp();
            s.maxMana += item.getEffectiveMana();
            s.moveSpeed += item.moveSpeedPct * 1.6f;
            s.lifesteal += (item.lifestealPct + item.enchant.lifestealPct) * 0.01f;
            s.recovery += item.recoveryPerSec;
            s.critChance += (item.critPct + item.enchant.critPct) * 0.01f;
            s.blockMitigation += (item.blockPct + (item.enchant == EnchantType.FORTRESS ? 10f : 0f)) * 0.005f;
            s.attackSpeed += (item.attackSpeedPct + (item.enchant == EnchantType.TEMPEST ? 15f : 0f)) * 0.01f;
            s.cooldownHaste += (item.cooldownHastePct + (item.enchant == EnchantType.ARCANE ? 15f : 0f)) * 0.01f;
            if (item.enchant == EnchantType.TEMPEST) s.moveSpeed += 20f;

            if (item.setBonus != null && item.setBonus != SetBonus.NONE) {
                s.setCounts.put(item.setBonus, s.setCounts.getOrDefault(item.setBonus, 0) + 1);
            }
        }

        // Apply Companion Pet passive bonus
        if (save.equippedPet != null) {
            switch (save.equippedPet) {
                case FROST_WISP: s.magic += 12f; break;
                case EMBER_IMP: s.attack += 12f; break;
                case MINI_SHARK: s.defense += 16f; break;
                case BLOOD_BAT: s.lifesteal += 0.04f; break;
                case STAR_BUNNY: s.moveSpeed += 22f; s.attackSpeed += 0.12f; break;
                case MINI_CHERUB: s.recovery += 5f; break;
            }
        }

        // Apply Set 2pc passive bonuses
        if (s.hasSet2(SetBonus.GLACIAL_MONARCH)) {
            s.magic *= 1.18f;
        }
        if (s.hasSet2(SetBonus.EMBERFORGED_VANGUARD)) {
            s.attack *= 1.18f;
        }
        if (s.hasSet2(SetBonus.ABYSSAL_LEVIATHAN)) {
            s.defense *= 1.20f;
            s.blockMitigation += 0.12f;
        }
        if (s.hasSet2(SetBonus.CRIMSON_NOCTURNE)) {
            s.lifesteal += 0.06f;
            s.critDamage += 0.15f;
        }
        if (s.hasSet2(SetBonus.STORMHARE_STRIKER)) {
            s.moveSpeed *= 1.14f;
            s.attackSpeed += 0.12f;
        }
        if (s.hasSet2(SetBonus.SERAPHIC_GALE)) {
            s.recovery *= 1.50f;
            s.manaRegen *= 1.35f;
            s.cooldownHaste += 0.10f;
        }

        // Balanced hard caps
        s.moveSpeed = Math.min(340f, Math.max(125f, s.moveSpeed));
        s.lifesteal = Math.min(0.32f, Math.max(0f, s.lifesteal));
        s.critChance = Math.min(0.65f, Math.max(0.05f, s.critChance));
        s.blockMitigation = Math.min(0.85f, Math.max(0.45f, s.blockMitigation));
        s.attackSpeed = Math.min(2.35f, Math.max(0.65f, s.attackSpeed));
        s.cooldownHaste = Math.min(0.50f, Math.max(0f, s.cooldownHaste));

        return s;
    }

    public static boolean hasPair(RaceType a, RaceType b, RaceType x, RaceType y) {
        return (a == x && b == y) || (a == y && b == x);
    }

    /**
     * Armor mitigation with smooth diminishing returns so Defense scales fairly without invincibility.
     */
    public static float applyArmorMitigation(float rawDamage, float targetDefense, ElementType element) {
        float effectiveDef = element == ElementType.ICE_MAGIC ? targetDefense * 0.72f : targetDefense;
        float multiplier = 100f / (100f + Math.max(0f, effectiveDef) * 1.45f);
        return Math.max(1f, rawDamage * multiplier);
    }

    /**
     * Computes PvP-balanced hit damage so fast/lifesteal/tank builds are all competitive.
     */
    public static float computeSkillOrBasicDamage(
        DerivedStats attacker,
        float baseMultiplier,
        ElementType element,
        float targetDefense,
        boolean targetBlocking,
        boolean targetPerfectParry,
        float targetBlockMitigation,
        boolean isCrit,
        boolean targetChilled
    ) {
        float statPool = (element == ElementType.ICE_MAGIC)
            ? (attacker.magic * 1.12f + attacker.attack * 0.22f)
            : (attacker.attack * 1.08f + (element == ElementType.FIRE_MELEE ? attacker.magic * 0.18f : 0f));

        float raw = statPool * baseMultiplier;
        if (targetChilled && element == ElementType.ICE_MAGIC) {
            raw *= 1.18f;
        }
        if (isCrit) {
            raw *= attacker.critDamage;
        }

        float mitigated = applyArmorMitigation(raw, targetDefense, element);
        if (targetPerfectParry) {
            mitigated *= 0.10f;
        } else if (targetBlocking) {
            mitigated *= (1.0f - targetBlockMitigation);
        }
        return Math.max(1f, mitigated);
    }
}
