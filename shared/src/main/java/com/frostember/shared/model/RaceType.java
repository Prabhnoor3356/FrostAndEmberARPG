package com.frostember.shared.model;

/**
 * The 6 playable races, each defining core stat identity, passives,
 * active skill trees, and hybrid rune fusion synergies.
 */
public enum RaceType {
    SHARK(
        "Shark",
        "Defence",
        "Abyssal bruiser with massive armor, shield mastery, and frost-tide slams.",
        175f, 65f, 16f, 8f, 22f, 145f, 0.02f, 1.5f, false,
        0x2D88B8FF
    ),
    WARRIOR(
        "Warrior",
        "Attack",
        "Relentless frontline blademaster wielding physical & blazing fire melee.",
        145f, 60f, 24f, 10f, 14f, 160f, 0.03f, 1.5f, false,
        0xD95338FF
    ),
    MAGE(
        "Mage",
        "Magic",
        "Cryomancer archmage mastering pure Ice Magic, frostbolts, and blizzards.",
        115f, 130f, 10f, 28f, 9f, 155f, 0.01f, 3.0f, false,
        0x4AC8F5FF
    ),
    VAMPIRE(
        "Vampire",
        "Life Steal",
        "Crimson duelist sustaining through combat via blood siphon & frost-blood arts.",
        130f, 80f, 20f, 16f, 11f, 168f, 0.14f, 1.2f, false,
        0xB8254AFF
    ),
    RABBIT(
        "Rabbit",
        "Speed",
        "Hyper-agile striker with unmatched dash frequency, haste, and flurry combos.",
        120f, 75f, 18f, 12f, 10f, 215f, 0.03f, 1.8f, false,
        0xE8B868FF
    ),
    ANGEL(
        "Angel",
        "Flying / Recovery",
        "Winged seraph gliding safely above floor hazards with constant regeneration.",
        135f, 105f, 15f, 20f, 13f, 174f, 0.04f, 6.0f, true,
        0xF5E69AFF
    );

    public final String displayName;
    public final String specialty;
    public final String description;
    public final float baseHp;
    public final float baseMana;
    public final float baseAttack;
    public final float baseMagic;
    public final float baseDefense;
    public final float baseMoveSpeed;
    public final float baseLifesteal;
    public final float baseRecovery;
    public final boolean canFly;
    public final int colorRgba;

    RaceType(
        String displayName,
        String specialty,
        String description,
        float baseHp,
        float baseMana,
        float baseAttack,
        float baseMagic,
        float baseDefense,
        float baseMoveSpeed,
        float baseLifesteal,
        float baseRecovery,
        boolean canFly,
        int colorRgba
    ) {
        this.displayName = displayName;
        this.specialty = specialty;
        this.description = description;
        this.baseHp = baseHp;
        this.baseMana = baseMana;
        this.baseAttack = baseAttack;
        this.baseMagic = baseMagic;
        this.baseDefense = baseDefense;
        this.baseMoveSpeed = baseMoveSpeed;
        this.baseLifesteal = baseLifesteal;
        this.baseRecovery = baseRecovery;
        this.canFly = canFly;
        this.colorRgba = colorRgba;
    }

    public static RaceType fromOrdinalSafe(int idx) {
        RaceType[] vals = values();
        if (idx < 0 || idx >= vals.length) return WARRIOR;
        return vals[idx];
    }

    /**
     * Returns the Prestige Hybrid Rune title when combining primary and secondary races.
     */
    public static String getHybridTitle(RaceType a, RaceType b) {
        if (a == null || b == null || a == b) return a != null ? a.displayName : "Pureblood";
        int lo = Math.min(a.ordinal(), b.ordinal());
        int hi = Math.max(a.ordinal(), b.ordinal());
        String key = lo + "_" + hi;
        switch (key) {
            case "0_1": return "Dreadnought Leviathan";   // Shark + Warrior
            case "0_2": return "Glacial Tidewarden";     // Shark + Mage
            case "0_3": return "Abyssal Bloodjaw";       // Shark + Vampire
            case "0_4": return "Riptide Skirmisher";     // Shark + Rabbit
            case "0_5": return "Pelagic Guardian";       // Shark + Angel
            case "1_2": return "Frostfire Spellblade";   // Warrior + Mage
            case "1_3": return "Crimson Berserker";      // Warrior + Vampire
            case "1_4": return "Blazing Cyclone";        // Warrior + Rabbit
            case "1_5": return "Solar Paladin";          // Warrior + Angel
            case "2_3": return "Frostblood Lich";        // Mage + Vampire
            case "2_4": return "Cryo Zephyr";            // Mage + Rabbit
            case "2_5": return "Astral Cryoseraph";      // Mage + Angel
            case "3_4": return "Phantom Fang";           // Vampire + Rabbit
            case "3_5": return "Twilight Archangel";     // Vampire + Angel
            case "4_5": return "Tempest Seraph";         // Rabbit + Angel
            default:    return "Hybrid Ascendant";
        }
    }

    /**
     * Short gameplay description of the hybrid rune bonus between two races.
     */
    public static String getHybridPerkDescription(RaceType a, RaceType b) {
        if (a == null || b == null || a == b) return "Equip a secondary Race Soul Rune to unlock Hybrid Fusion.";
        int lo = Math.min(a.ordinal(), b.ordinal());
        int hi = Math.max(a.ordinal(), b.ordinal());
        String key = lo + "_" + hi;
        switch (key) {
            case "0_1": return "+15% Attack converted from Armor & fiery counter-bash on block.";
            case "0_2": return "Shield blocks emit freezing waves; Armor boosts Ice Magic power.";
            case "0_3": return "Thorns hits trigger Blood Siphon healing & +6% Lifesteal.";
            case "0_4": return "Dashing grants brief Fortress Armor & +15% dash impact damage.";
            case "0_5": return "Winged poise: fly over hazards + +25% Shield mitigation & regen.";
            case "1_2": return "Fire Melee hits detonate Ice Shatter explosions on Chilled foes.";
            case "1_3": return "Crit melee hits unleash Blood Flame arcs with +8% Lifesteal.";
            case "1_4": return "+20% Attack Speed & dashing empowers next Fire Melee strike.";
            case "1_5": return "Melee kills restore 8% HP/Mana & unlock aerial hazard glide.";
            case "2_3": return "Ice Magic damage leeches 7% HP & Chill lasts 40% longer.";
            case "2_4": return "-18% Skill Cooldowns & Ice Bolts gain +30% projectile velocity.";
            case "2_5": return "Flight + +25% Mana Regen & Healing Halo freezes nearby foes.";
            case "3_4": return "Lifesteal crits grant +25% Move Speed burst for 2s.";
            case "3_5": return "Flight + Overhealing turns into a regenerating Sacred Blood Shield.";
            case "4_5": return "Flight + Double dash haste & gale shockwaves on landing.";
            default:    return "Fused race synergy.";
        }
    }
}
