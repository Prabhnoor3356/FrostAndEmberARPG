package com.frostember.shared.model;

/**
 * Serializable randomized gear item supporting all 8 slots, rarities,
 * set bonus tags, forge upgrades, and strict Fire-Melee / Ice-Magic rules.
 */
public class GearItem {
    public String id;
    public String name;
    public GearSlot slot;
    public ElementType element;
    public Rarity rarity;
    public SetBonus setBonus;
    public WeaponArchetype archetype;
    public int itemLevel;
    public int upgradeLevel; // +0 .. +10 in Blacksmith Forge
    public int visualVariant = 0;
    public EnchantType enchant = EnchantType.NONE;

    // Rolled stats
    public float attack;
    public float magic;
    public float defense;
    public float maxHp;
    public float maxMana;
    public float moveSpeedPct;
    public float lifestealPct;
    public float recoveryPerSec;
    public float critPct;
    public float blockPct;
    public float attackSpeedPct;
    public float cooldownHastePct;

    public GearItem() {
        this.id = "item_0";
        this.name = "Iron Broadsword";
        this.slot = GearSlot.WEAPON;
        this.element = ElementType.PHYSICAL;
        this.rarity = Rarity.COMMON;
        this.setBonus = SetBonus.NONE;
        this.archetype = WeaponArchetype.BROADSWORD;
        this.itemLevel = 1;
        this.upgradeLevel = 0;
    }

    public float forgeMultiplier() {
        return 1.0f + upgradeLevel * 0.08f;
    }

    public int getUpgradeCostGems() {
        return (int) (12 * (upgradeLevel + 1) * (1f + rarity.ordinal() * 0.35f));
    }

    public int getSalvageGems() {
        return rarity.salvageBlueGems + upgradeLevel * 6 + itemLevel * 2;
    }

    public float getEffectiveAttack() { return attack * forgeMultiplier() * (1f + enchant.atkPct * 0.01f); }
    public float getEffectiveMagic() { return magic * forgeMultiplier() * (1f + enchant.magPct * 0.01f); }
    public float getEffectiveDefense() { return defense * forgeMultiplier() * (1f + enchant.defPct * 0.01f); }
    public float getEffectiveHp() { return maxHp * forgeMultiplier(); }
    public float getEffectiveMana() { return maxMana * forgeMultiplier() + (enchant == EnchantType.ARCANE ? 40f : 0f); }

    public int getPowerScore() {
        float m = forgeMultiplier();
        return Math.round(
            (attack * 2.2f + magic * 2.2f + defense * 2.0f + maxHp * 0.35f + maxMana * 0.25f) * m
            + moveSpeedPct * 1.4f + lifestealPct * 4.0f + recoveryPerSec * 3.0f
            + critPct * 2.0f + blockPct * 2.2f + attackSpeedPct * 1.6f + cooldownHastePct * 1.8f
        );
    }

    public String getDisplayName() {
        String prefix = (enchant != null && enchant != EnchantType.NONE) ? ("[" + enchant.title + "] ") : "";
        return upgradeLevel > 0 ? prefix + name + " +" + upgradeLevel : prefix + name;
    }

    public String getStatsSummary() {
        StringBuilder sb = new StringBuilder();
        if (attack > 0.1f) sb.append("ATK +").append(Math.round(getEffectiveAttack())).append("  ");
        if (magic > 0.1f) sb.append("ICE +").append(Math.round(getEffectiveMagic())).append("  ");
        if (defense > 0.1f) sb.append("DEF +").append(Math.round(getEffectiveDefense())).append("  ");
        if (maxHp > 0.1f) sb.append("HP +").append(Math.round(getEffectiveHp())).append("  ");
        if (maxMana > 0.1f) sb.append("MP +").append(Math.round(getEffectiveMana())).append("  ");
        if (moveSpeedPct > 0.1f) sb.append("SPD +").append(Math.round(moveSpeedPct)).append("%  ");
        if (lifestealPct > 0.1f) sb.append("LEECH +").append(String.format("%.1f%%", lifestealPct)).append("  ");
        if (recoveryPerSec > 0.1f) sb.append("REC +").append(String.format("%.1f/s", recoveryPerSec)).append("  ");
        if (critPct > 0.1f) sb.append("CRIT +").append(Math.round(critPct)).append("%  ");
        if (blockPct > 0.1f) sb.append("BLK +").append(Math.round(blockPct)).append("%  ");
        if (attackSpeedPct > 0.1f) sb.append("ASPD +").append(Math.round(attackSpeedPct)).append("%  ");
        if (cooldownHastePct > 0.1f) sb.append("CDR +").append(Math.round(cooldownHastePct)).append("%  ");
        return sb.toString().trim();
    }

    /**
     * Compact pipe-free serialization safe for network & preferences persistence.
     */
    public String serialize() {
        String safeName = name.replace("~", " ").replace("^", " ").replace(";", " ");
        return String.join("~",
            id,
            safeName,
            String.valueOf(slot.ordinal()),
            String.valueOf(element.ordinal()),
            String.valueOf(rarity.ordinal()),
            String.valueOf(setBonus.ordinal()),
            String.valueOf(archetype.ordinal()),
            String.valueOf(itemLevel),
            String.valueOf(upgradeLevel),
            fmt(attack), fmt(magic), fmt(defense), fmt(maxHp), fmt(maxMana),
            fmt(moveSpeedPct), fmt(lifestealPct), fmt(recoveryPerSec),
            fmt(critPct), fmt(blockPct), fmt(attackSpeedPct), fmt(cooldownHastePct),
            String.valueOf(visualVariant),
            String.valueOf(enchant != null ? enchant.ordinal() : 0)
        );
    }

    public static GearItem deserialize(String raw) {
        if (raw == null || raw.isEmpty()) return null;
        String[] p = raw.split("~");
        if (p.length < 21) return null;
        GearItem g = new GearItem();
        g.id = p[0];
        g.name = p[1];
        g.slot = GearSlot.fromOrdinalSafe(parseInt(p[2], 0));
        g.element = ElementType.fromOrdinalSafe(parseInt(p[3], 0));
        g.rarity = Rarity.fromOrdinalSafe(parseInt(p[4], 0));
        g.setBonus = SetBonus.fromOrdinalSafe(parseInt(p[5], 0));
        g.archetype = WeaponArchetype.fromOrdinalSafe(parseInt(p[6], 0));
        g.itemLevel = parseInt(p[7], 1);
        g.upgradeLevel = parseInt(p[8], 0);
        g.attack = parseFloat(p[9], 0f);
        g.magic = parseFloat(p[10], 0f);
        g.defense = parseFloat(p[11], 0f);
        g.maxHp = parseFloat(p[12], 0f);
        g.maxMana = parseFloat(p[13], 0f);
        g.moveSpeedPct = parseFloat(p[14], 0f);
        g.lifestealPct = parseFloat(p[15], 0f);
        g.recoveryPerSec = parseFloat(p[16], 0f);
        g.critPct = parseFloat(p[17], 0f);
        g.blockPct = parseFloat(p[18], 0f);
        g.attackSpeedPct = parseFloat(p[19], 0f);
        g.cooldownHastePct = parseFloat(p[20], 0f);
        if (p.length >= 23) {
            g.visualVariant = parseInt(p[21], 0);
            g.enchant = EnchantType.fromOrdinalSafe(parseInt(p[22], 0));
        }
        return g;
    }

    private static String fmt(float v) {
        return String.valueOf(Math.round(v * 100f) / 100f);
    }

    private static int parseInt(String s, int def) {
        try { return Integer.parseInt(s); } catch (Exception e) { return def; }
    }

    private static float parseFloat(String s, float def) {
        try { return Float.parseFloat(s); } catch (Exception e) { return def; }
    }
}
