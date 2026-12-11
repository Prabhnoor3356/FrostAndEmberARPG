package com.frostember.shared.model;

/**
 * 6 Companion Pets unlockable with Blue Gems that follow the hero and assist in battle.
 */
public enum PetType {
    FROST_WISP("Frost Wisp", "Fires piercing Ice bolts every 2.2s & +12 Ice Magic.", 110, ElementType.ICE_MAGIC, 0x38BDF8FF),
    EMBER_IMP("Ember Imp", "Launches blazing Fire melee embers & +12 Attack.", 130, ElementType.FIRE_MELEE, 0xFF7030FF),
    MINI_SHARK("Mini Shark", "Grants +16 Armor & slams nearby foes with frost-tide.", 140, ElementType.SHIELD, 0x2D88B8FF),
    BLOOD_BAT("Blood Bat", "Siphons enemy life (+4% Lifesteal) with crimson bolts.", 160, ElementType.PHYSICAL, 0xFB7185FF),
    STAR_BUNNY("Star Bunny", "Boosts +12% Move/Atk Speed & dashes beside you.", 150, ElementType.PHYSICAL, 0xFACC15FF),
    MINI_CHERUB("Mini Cherub", "Heals +5 HP/s & cleanses burns during combat.", 180, ElementType.ICE_MAGIC, 0xFDE047FF);

    public final String displayName;
    public final String description;
    public final int gemCost;
    public final ElementType element;
    public final int colorRgba;

    PetType(String displayName, String description, int gemCost, ElementType element, int colorRgba) {
        this.displayName = displayName;
        this.description = description;
        this.gemCost = gemCost;
        this.element = element;
        this.colorRgba = colorRgba;
    }

    public static PetType fromOrdinalSafe(int idx) {
        PetType[] vals = values();
        if (idx < 0 || idx >= vals.length) return FROST_WISP;
        return vals[idx];
    }
}
