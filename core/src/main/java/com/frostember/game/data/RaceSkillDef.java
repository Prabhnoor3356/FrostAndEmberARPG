package com.frostember.game.data;

import com.frostember.shared.model.ElementType;
import com.frostember.shared.model.RaceType;

/**
 * Defines all 6 Races' 4 Active Skills and 3 Passive Nodes.
 * Strictly enforces: zero guns, Ice-only magic, Physical or Fire melee.
 */
public final class RaceSkillDef {
    public static class SkillInfo {
        public final String name;
        public final String shortTag;
        public final String description;
        public final ElementType element;
        public final float manaCost;
        public final float baseCooldown;
        public final float damageMult;
        public final float radiusOrRange;

        public SkillInfo(
            String name, String shortTag, String description,
            ElementType element, float manaCost, float baseCooldown,
            float damageMult, float radiusOrRange
        ) {
            this.name = name;
            this.shortTag = shortTag;
            this.description = description;
            this.element = element;
            this.manaCost = manaCost;
            this.baseCooldown = baseCooldown;
            this.damageMult = damageMult;
            this.radiusOrRange = radiusOrRange;
        }
    }

    public static class PassiveInfo {
        public final String name;
        public final String description;

        public PassiveInfo(String name, String description) {
            this.name = name;
            this.description = description;
        }
    }

    private RaceSkillDef() {}

    public static SkillInfo[] getSkills(RaceType race) {
        switch (race) {
            case SHARK:
                return new SkillInfo[] {
                    new SkillInfo("Jaws Crush", "JAWS", "Lunging bite dealing heavy melee damage + bleed.", ElementType.PHYSICAL, 16f, 4.0f, 1.85f, 105f),
                    new SkillInfo("Razor Fin", "FIN", "Armored surge slashing everything in your path.", ElementType.PHYSICAL, 20f, 5.5f, 1.65f, 175f),
                    new SkillInfo("Tide Slam", "TIDE", "Frost-tide slam slowing enemies; scales with Defense.", ElementType.ICE_MAGIC, 24f, 7.0f, 1.95f, 145f),
                    new SkillInfo("Abyssal Aegis", "AEGIS", "Grants +45% Armor & knocks back nearby enemies.", ElementType.SHIELD, 28f, 12.0f, 1.25f, 155f)
                };
            case WARRIOR:
                return new SkillInfo[] {
                    new SkillInfo("Ember Cleave", "CLEAVE", "Wide blazing fire-melee arc igniting all foes.", ElementType.FIRE_MELEE, 15f, 3.8f, 1.75f, 125f),
                    new SkillInfo("Whirlwind", "WHIRL", "Spinning storm of physical & ember sword slashes.", ElementType.FIRE_MELEE, 22f, 6.0f, 2.15f, 130f),
                    new SkillInfo("Magma Leap", "LEAP", "Slam down with molten fire melee shockwave.", ElementType.FIRE_MELEE, 24f, 7.5f, 2.30f, 150f),
                    new SkillInfo("Warlord Rage", "RAGE", "+35% Attack & +25% Attack Speed for 6s.", ElementType.FIRE_MELEE, 26f, 13.0f, 1.20f, 110f)
                };
            case MAGE:
                return new SkillInfo[] {
                    new SkillInfo("Frost Volley", "BOLTS", "Fires 5 piercing Ice Magic shards applying Chill.", ElementType.ICE_MAGIC, 16f, 3.2f, 1.35f, 320f),
                    new SkillInfo("Glacial Lance", "LANCE", "High-velocity Ice spear freezing targets on hit.", ElementType.ICE_MAGIC, 22f, 5.5f, 2.25f, 360f),
                    new SkillInfo("Cryo Nova", "NOVA", "Radial permafrost burst freezing nearby enemies.", ElementType.ICE_MAGIC, 25f, 7.5f, 1.95f, 165f),
                    new SkillInfo("Absolute Zero", "BLIZZ", "Summons an Ice Blizzard hailstorm around you.", ElementType.ICE_MAGIC, 34f, 12.5f, 2.75f, 195f)
                };
            case VAMPIRE:
                return new SkillInfo[] {
                    new SkillInfo("Crimson Fang", "FANG", "Lifesteal lunge biting enemies and restoring HP.", ElementType.PHYSICAL, 16f, 3.8f, 1.70f, 150f),
                    new SkillInfo("Sanguine Scythe", "SCYTHE", "Fire-blood sweeping arc draining life per hit.", ElementType.FIRE_MELEE, 22f, 5.8f, 2.00f, 130f),
                    new SkillInfo("Frost-Blood Orb", "ORB", "Launches chilling ice-blood sphere siphoning HP.", ElementType.ICE_MAGIC, 24f, 7.2f, 1.85f, 290f),
                    new SkillInfo("Nocturne Feast", "FEAST", "Radial blood pulse granting +15% Lifesteal for 5s.", ElementType.PHYSICAL, 28f, 13.0f, 2.10f, 175f)
                };
            case RABBIT:
                return new SkillInfo[] {
                    new SkillInfo("Flash Step", "FLASH", "Ultra-fast dash strike hitting all passed foes.", ElementType.PHYSICAL, 12f, 2.6f, 1.55f, 195f),
                    new SkillInfo("Rapid Flurry", "FLURRY", "Unleashes rapid melee combos with flame sparks.", ElementType.FIRE_MELEE, 18f, 4.5f, 2.10f, 110f),
                    new SkillInfo("Cyclone Kick", "KICK", "Spinning gale kick blasting enemies backward.", ElementType.ICE_MAGIC, 20f, 6.2f, 1.80f, 145f),
                    new SkillInfo("Hyper Overdrive", "HYPER", "+40% Speed, +30% Crit & rapid cooldowns for 6s.", ElementType.PHYSICAL, 24f, 11.5f, 1.15f, 100f)
                };
            case ANGEL:
            default:
                return new SkillInfo[] {
                    new SkillInfo("Frost Feathers", "FEATHR", "Fans 5 radiant Ice Magic feathers at targets.", ElementType.ICE_MAGIC, 16f, 3.4f, 1.45f, 310f),
                    new SkillInfo("Healing Halo", "HALO", "Restores 26% Max HP & purges Burn/Chill.", ElementType.ICE_MAGIC, 24f, 8.0f, 0.90f, 130f),
                    new SkillInfo("Radiant Dive", "DIVE", "Aerial swoop slamming with frost-light burst.", ElementType.FIRE_MELEE, 22f, 6.5f, 2.10f, 155f),
                    new SkillInfo("Sanctuary", "SANC", "Protective recovery aura + 1.8s invulnerability.", ElementType.ICE_MAGIC, 32f, 14.0f, 1.75f, 175f)
                };
        }
    }

    public static PassiveInfo[] getPassives(RaceType race) {
        switch (race) {
            case SHARK:
                return new PassiveInfo[] {
                    new PassiveInfo("Tidal Carapace", "+8% Armor & +6% Max HP per rank."),
                    new PassiveInfo("Counter Riposte", "Shield blocks emit frost thorns damage."),
                    new PassiveInfo("Deep Pressure", "Increases Shield Block & Tide Slam radius.")
                };
            case WARRIOR:
                return new PassiveInfo[] {
                    new PassiveInfo("Battle Rage", "Hits build up to +20% Attack bonus."),
                    new PassiveInfo("Ember Mastery", "Fire Melee burns deal +25% more DoT."),
                    new PassiveInfo("Executioner", "+12% Crit Damage & +4% Crit Chance per rank.")
                };
            case MAGE:
                return new PassiveInfo[] {
                    new PassiveInfo("Cryo Resonance", "Chilled foes take +18% Ice Magic shatter dmg."),
                    new PassiveInfo("Arcane Wellspring", "+20% Max Mana & faster Mana Regen."),
                    new PassiveInfo("Permafrost Core", "Ice spells apply longer Chill & higher Freeze chance.")
                };
            case VAMPIRE:
                return new PassiveInfo[] {
                    new PassiveInfo("Blood Siphon", "+3.5% Lifesteal per rank on all attacks."),
                    new PassiveInfo("Crimson Fervor", "Melee crits restore extra HP & +10% Crit."),
                    new PassiveInfo("Night Stalker", "Kills grant 2.5s burst of Speed & Lifesteal.")
                };
            case RABBIT:
                return new PassiveInfo[] {
                    new PassiveInfo("Nimble Footwork", "+10% Move Speed & +8% Dodge chance per rank."),
                    new PassiveInfo("Momentum Surge", "Dashing empowers next attack for +30% Crit."),
                    new PassiveInfo("Quick Tempo", "-10% Skill & Dash cooldowns per rank.")
                };
            case ANGEL:
            default:
                return new PassiveInfo[] {
                    new PassiveInfo("Seraphic Wings", "Fly over floor traps/lava + +15% Recovery."),
                    new PassiveInfo("Grace Revive", "Once per stage/match, cheat death with 35% HP."),
                    new PassiveInfo("Mana Hymn", "Healing Halo & Sanctuary restore +25% Mana.")
                };
        }
    }
}
