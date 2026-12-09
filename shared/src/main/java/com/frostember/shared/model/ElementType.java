package com.frostember.shared.model;

/**
 * Combat element types strictly enforcing:
 * - Zero guns/firearms
 * - Magic is strictly Ice Magic
 * - Melee is Physical or Fire Melee
 */
public enum ElementType {
    PHYSICAL("Physical", 0xD8DCE4FF),
    FIRE_MELEE("Fire Melee", 0xFF7030FF),
    ICE_MAGIC("Ice Magic", 0x5CE1FFFF),
    SHIELD("Guard", 0x90B4D8FF);

    public final String label;
    public final int colorRgba;

    ElementType(String label, int colorRgba) {
        this.label = label;
        this.colorRgba = colorRgba;
    }

    public static ElementType fromOrdinalSafe(int idx) {
        ElementType[] vals = values();
        if (idx < 0 || idx >= vals.length) return PHYSICAL;
        return vals[idx];
    }
}
