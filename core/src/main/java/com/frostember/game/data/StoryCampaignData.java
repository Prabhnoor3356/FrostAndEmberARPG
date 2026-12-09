package com.frostember.game.data;

import com.frostember.shared.model.Rarity;

/**
 * 12 escalating Story Mode levels across 4 atmospheric biomes and 4 distinct Bosses.
 */
public final class StoryCampaignData {
    public enum Biome {
        FROST_RUINS("Frostbitten Ruins", 0x263B54FF, 0x3A5A78FF, 0x172436FF),
        SUNKEN_VAULT("Sunken Shark Vault", 0x163847FF, 0x24586CFF, 0x0E222CFF),
        CRIMSON_CRYPT("Crimson Crypts", 0x3D1C2BFF, 0x5C283EFF, 0x210D16FF),
        EMBER_CITADEL("Emberpeak Citadel", 0x452218FF, 0x6E3320FF, 0x24100BFF);

        public final String name;
        public final int floorColor;
        public final int wallColor;
        public final int bgColor;

        Biome(String name, int floorColor, int wallColor, int bgColor) {
            this.name = name;
            this.floorColor = floorColor;
            this.wallColor = wallColor;
            this.bgColor = bgColor;
        }
    }

    public static class LevelConfig {
        public final int levelNumber; // 1 .. 12
        public final String title;
        public final Biome biome;
        public final int roomCount;
        public final float difficultyScale;
        public final int recommendedPower;
        public final int blueGemReward;
        public final int xpReward;
        public final String bossName;
        public final Rarity guaranteedMinDrop;

        public LevelConfig(
            int levelNumber, String title, Biome biome, int roomCount,
            float difficultyScale, int recommendedPower, int blueGemReward,
            int xpReward, String bossName, Rarity guaranteedMinDrop
        ) {
            this.levelNumber = levelNumber;
            this.title = title;
            this.biome = biome;
            this.roomCount = roomCount;
            this.difficultyScale = difficultyScale;
            this.recommendedPower = recommendedPower;
            this.blueGemReward = blueGemReward;
            this.xpReward = xpReward;
            this.bossName = bossName;
            this.guaranteedMinDrop = guaranteedMinDrop;
        }
    }

    private static final LevelConfig[] LEVELS = {
        new LevelConfig(1,  "1. Frozen Outskirts",      Biome.FROST_RUINS,   4, 1.00f,  90,  35,  90,  "Icefang Alpha",         Rarity.COMMON),
        new LevelConfig(2,  "2. Shattered Courtyard",   Biome.FROST_RUINS,   4, 1.25f, 130,  45, 130,  "Rime Construct",        Rarity.UNCOMMON),
        new LevelConfig(3,  "3. Sanctum of Permafrost", Biome.FROST_RUINS,   5, 1.55f, 175,  70, 190,  "Glacial Warden",        Rarity.RARE),
        new LevelConfig(4,  "4. Coral Trench",          Biome.SUNKEN_VAULT,  5, 1.90f, 225,  80, 250,  "Abyssal Hammerhead",    Rarity.UNCOMMON),
        new LevelConfig(5,  "5. Flooded Armory",        Biome.SUNKEN_VAULT,  5, 2.30f, 280,  95, 320,  "Tidecaller Sentinel",   Rarity.RARE),
        new LevelConfig(6,  "6. Leviathan Throne",      Biome.SUNKEN_VAULT,  6, 2.75f, 345, 130, 420,  "Tidal Juggernaut",      Rarity.RARE),
        new LevelConfig(7,  "7. Bloodmoon Gate",        Biome.CRIMSON_CRYPT, 6, 3.25f, 415, 145, 520,  "Dusk Fang Knight",      Rarity.RARE),
        new LevelConfig(8,  "8. Sanguine Catacombs",    Biome.CRIMSON_CRYPT, 6, 3.85f, 495, 165, 640,  "Countess Frostvein",    Rarity.EPIC),
        new LevelConfig(9,  "9. Cathedral of Thirst",   Biome.CRIMSON_CRYPT, 7, 4.50f, 580, 210, 790,  "Nosferatu Bloodlord",   Rarity.EPIC),
        new LevelConfig(10, "10. Cinder Stairway",      Biome.EMBER_CITADEL, 7, 5.25f, 675, 240, 960,  "Magma Forgemaster",     Rarity.EPIC),
        new LevelConfig(11, "11. Frostfire Crucible",   Biome.EMBER_CITADEL, 7, 6.10f, 780, 290, 1180, "Twin-Soul Colossus",    Rarity.LEGENDARY),
        new LevelConfig(12, "12. Eternal Abyss Throne", Biome.EMBER_CITADEL, 8, 7.20f, 920, 420, 1600, "Ignis-Cryo Sovereign",  Rarity.LEGENDARY)
    };

    private StoryCampaignData() {}

    public static LevelConfig getLevel(int levelNumber) {
        int idx = Math.max(0, Math.min(LEVELS.length - 1, levelNumber - 1));
        return LEVELS[idx];
    }

    public static int getLevelCount() {
        return LEVELS.length;
    }
}
