package com.frostember.shared.model;

/**
 * Equipment rarity tiers with balanced stat multipliers and salvage rewards.
 */
public enum Rarity {
    COMMON("Common", 1.00f, 5, 0xCBD5E1FF),
    UNCOMMON("Uncommon", 1.22f, 12, 0x4ADE80FF),
    RARE("Rare", 1.48f, 25, 0x38BDF8FF),
    EPIC("Epic", 1.82f, 55, 0xC084FCFF),
    LEGENDARY("Legendary", 2.25f, 120, 0xFACC15FF),
    MYTHIC("Mythic", 2.70f, 240, 0xFB7185FF);

    public final String label;
    public final float statScale;
    public final int salvageBlueGems;
    public final int colorRgba;

    Rarity(String label, float statScale, int salvageBlueGems, int colorRgba) {
        this.label = label;
        this.statScale = statScale;
        this.salvageBlueGems = salvageBlueGems;
        this.colorRgba = colorRgba;
    }

    public static Rarity fromOrdinalSafe(int idx) {
        Rarity[] vals = values();
        if (idx < 0 || idx >= vals.length) return COMMON;
        return vals[idx];
    }
}
