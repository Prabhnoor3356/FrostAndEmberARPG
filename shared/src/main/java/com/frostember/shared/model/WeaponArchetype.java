package com.frostember.shared.model;

/**
 * Distinct non-gun weapon, shield, and gear archetypes used for procedural sprites and attack patterns.
 */
public enum WeaponArchetype {
    // Melee Physical & Fire Melee (No guns!)
    BROADSWORD(GearSlot.WEAPON, ElementType.PHYSICAL, "Broadsword", 68f, 1.00f, 1.15f),
    TWIN_DAGGERS(GearSlot.WEAPON, ElementType.PHYSICAL, "Twin Daggers", 54f, 1.45f, 0.85f),
    WAR_AXE(GearSlot.WEAPON, ElementType.PHYSICAL, "War Axe", 74f, 0.84f, 1.32f),
    HALBERD(GearSlot.WEAPON, ElementType.PHYSICAL, "Halberd", 96f, 0.92f, 1.18f),
    EMBER_BLADE(GearSlot.WEAPON, ElementType.FIRE_MELEE, "Ember Blade", 72f, 1.05f, 1.24f),
    MAGMA_GREATSWORD(GearSlot.WEAPON, ElementType.FIRE_MELEE, "Magma Greatsword", 86f, 0.78f, 1.52f),
    INFERNO_HAMMER(GearSlot.WEAPON, ElementType.FIRE_MELEE, "Inferno Hammer", 78f, 0.72f, 1.62f),

    // Strictly Ice Magic (Only Ice Magic allowed!)
    FROST_WAND(GearSlot.WEAPON, ElementType.ICE_MAGIC, "Frost Wand", 260f, 1.25f, 0.95f),
    GLACIAL_STAFF(GearSlot.WEAPON, ElementType.ICE_MAGIC, "Glacial Staff", 310f, 0.95f, 1.25f),
    CRYO_GRIMOIRE(GearSlot.WEAPON, ElementType.ICE_MAGIC, "Cryo Grimoire", 285f, 1.10f, 1.18f),
    PERMAFROST_SCEPTER(GearSlot.WEAPON, ElementType.ICE_MAGIC, "Permafrost Scepter", 320f, 0.88f, 1.38f),

    // Shields
    IRON_BUCKLER(GearSlot.SHIELD, ElementType.SHIELD, "Buckler", 0f, 1f, 1f),
    TOWER_SHIELD(GearSlot.SHIELD, ElementType.SHIELD, "Tower Shield", 0f, 1f, 1f),
    FROST_AEGIS(GearSlot.SHIELD, ElementType.ICE_MAGIC, "Frost Aegis", 0f, 1f, 1f),
    EMBER_BULWARK(GearSlot.SHIELD, ElementType.FIRE_MELEE, "Ember Bulwark", 0f, 1f, 1f),

    // Armor & Accessories
    ARMOR_HELM(GearSlot.HELMET, ElementType.PHYSICAL, "Helm", 0f, 1f, 1f),
    ARMOR_CHEST(GearSlot.CHESTPLATE, ElementType.PHYSICAL, "Chestplate", 0f, 1f, 1f),
    ARMOR_LEGS(GearSlot.LEGGINGS, ElementType.PHYSICAL, "Leggings", 0f, 1f, 1f),
    ARMOR_BOOTS(GearSlot.BOOTS, ElementType.PHYSICAL, "Boots", 0f, 1f, 1f),
    ARCANE_TRINKET(GearSlot.TRINKET, ElementType.ICE_MAGIC, "Trinket", 0f, 1f, 1f),
    RUNIC_GEAR(GearSlot.GEAR, ElementType.PHYSICAL, "Runic Gear", 0f, 1f, 1f);

    public final GearSlot slot;
    public final ElementType defaultElement;
    public final String title;
    public final float baseRange;
    public final float baseAttackSpeed;
    public final float damageCoefficient;

    WeaponArchetype(
        GearSlot slot,
        ElementType defaultElement,
        String title,
        float baseRange,
        float baseAttackSpeed,
        float damageCoefficient
    ) {
        this.slot = slot;
        this.defaultElement = defaultElement;
        this.title = title;
        this.baseRange = baseRange;
        this.baseAttackSpeed = baseAttackSpeed;
        this.damageCoefficient = damageCoefficient;
    }

    public boolean isRangedIce() {
        return slot == GearSlot.WEAPON && defaultElement == ElementType.ICE_MAGIC;
    }

    public boolean isMelee() {
        return slot == GearSlot.WEAPON && defaultElement != ElementType.ICE_MAGIC;
    }

    public static WeaponArchetype fromOrdinalSafe(int idx) {
        WeaponArchetype[] vals = values();
        if (idx < 0 || idx >= vals.length) return BROADSWORD;
        return vals[idx];
    }
}
