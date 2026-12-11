package com.frostember.shared.model;

/**
 * Blacksmith Forge weapon/shield enchantments in v2.0.
 */
public enum EnchantType {
    NONE("Unenchanted", "No enchant bonus.", 0x94A3B8FF, 0f, 0f, 0f, 0f, 0f),
    FROSTBITE("Frostbite", "+14% Ice Magic & +10% Crit Chance.", 0x38BDF8FF, 0f, 14f, 0f, 0f, 10f),
    HELLFIRE("Hellfire", "+14% Fire Melee Attack & +10% Crit.", 0xFF7030FF, 14f, 0f, 0f, 0f, 10f),
    VAMPIRIC("Vampiric", "+5% Lifesteal & +8% Attack.", 0xFB7185FF, 8f, 0f, 0f, 5f, 0f),
    TEMPEST("Tempest", "+15% Attack Speed & +12% Move Speed.", 0xFACC15FF, 5f, 0f, 0f, 0f, 8f),
    FORTRESS("Fortress", "+18% Armor & +10% Shield Block.", 0x60A5FAFF, 0f, 0f, 18f, 0f, 0f),
    ARCANE("Arcane", "+15% Cooldown Haste & +40 Max Mana.", 0xC084FCFF, 0f, 10f, 0f, 0f, 5f);

    public final String title;
    public final String description;
    public final int colorRgba;
    public final float atkPct;
    public final float magPct;
    public final float defPct;
    public final float lifestealPct;
    public final float critPct;

    EnchantType(
        String title, String description, int colorRgba,
        float atkPct, float magPct, float defPct, float lifestealPct, float critPct
    ) {
        this.title = title;
        this.description = description;
        this.colorRgba = colorRgba;
        this.atkPct = atkPct;
        this.magPct = magPct;
        this.defPct = defPct;
        this.lifestealPct = lifestealPct;
        this.critPct = critPct;
    }

    public static EnchantType fromOrdinalSafe(int idx) {
        EnchantType[] vals = values();
        if (idx < 0 || idx >= vals.length) return NONE;
        return vals[idx];
    }
}
