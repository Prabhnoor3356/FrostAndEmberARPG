package com.frostember.shared.model;

/**
 * Named gear sets conferring 2-piece and 3-piece combat bonuses.
 */
public enum SetBonus {
    NONE("No Set", "", ""),
    GLACIAL_MONARCH(
        "Glacial Monarch",
        "2pc: +18% Ice Magic Power & Chill duration +35%.",
        "3pc: Ice Crits spawn 3 homing frost splinters."
    ),
    EMBERFORGED_VANGUARD(
        "Emberforged Vanguard",
        "2pc: +18% Attack & Fire Melee burns deal +40% damage.",
        "3pc: Slaying burning foes erupts a 110px fire melee blast."
    ),
    ABYSSAL_LEVIATHAN(
        "Abyssal Leviathan",
        "2pc: +20% Armor & +12% Shield Block mitigation.",
        "3pc: Blocking reflects 35% of your Armor as Ice shockwave."
    ),
    CRIMSON_NOCTURNE(
        "Crimson Nocturne",
        "2pc: +6% Lifesteal & +15% Crit Damage.",
        "3pc: Overhealing converts into a Crimson Shield (up to 25% Max HP)."
    ),
    STORMHARE_STRIKER(
        "Stormhare Striker",
        "2pc: +14% Move Speed & +12% Attack Speed.",
        "3pc: Dashing guarantees a Critical Strike on next attack."
    ),
    SERAPHIC_GALE(
        "Seraphic Gale",
        "2pc: +50% HP/Mana Recovery & +10% Cooldown Haste.",
        "3pc: Emits a healing & frost-slowing halo pulse every 4s."
    );

    public final String setName;
    public final String bonus2Desc;
    public final String bonus3Desc;

    SetBonus(String setName, String bonus2Desc, String bonus3Desc) {
        this.setName = setName;
        this.bonus2Desc = bonus2Desc;
        this.bonus3Desc = bonus3Desc;
    }

    public static SetBonus fromOrdinalSafe(int idx) {
        SetBonus[] vals = values();
        if (idx < 0 || idx >= vals.length) return NONE;
        return vals[idx];
    }
}
