package com.frostember.shared.model;

/**
 * All 8 equipment slots supported by heroes.
 */
public enum GearSlot {
    WEAPON("Weapon", "WPN"),
    SHIELD("Shield", "SHD"),
    HELMET("Helmet", "HLM"),
    CHESTPLATE("Chestplate", "CHT"),
    LEGGINGS("Leggings", "LEG"),
    BOOTS("Boots", "BTS"),
    TRINKET("Trinket", "TRK"),
    GEAR("Gear", "GER");

    public final String displayName;
    public final String shortTag;

    GearSlot(String displayName, String shortTag) {
        this.displayName = displayName;
        this.shortTag = shortTag;
    }

    public static GearSlot fromOrdinalSafe(int idx) {
        GearSlot[] vals = values();
        if (idx < 0 || idx >= vals.length) return WEAPON;
        return vals[idx];
    }
}
