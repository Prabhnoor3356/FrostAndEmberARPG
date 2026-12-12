package com.frostember.shared.model;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Full persistent hero, progression, currency, gear, skill tree, and settings data.
 */
public class SaveData {
    public String playerName = "FrostHero";
    public RaceType selectedRace = RaceType.WARRIOR;
    public RaceType hybridRune = null; // Secondary unlocked Race Soul Rune
    public Set<RaceType> unlockedHybridRunes = new HashSet<>();

    public int heroLevel = 1;
    public int xp = 0;
    public int blueGems = 120; // Starting Blue Gems currency
    public int highestStoryLevelUnlocked = 1; // 1 .. 12
    public int[] levelStars = new int[13]; // 1..12 stars

    public int unspentStatPoints = 3;
    public int unspentSkillPoints = 2;

    // Allocated stat points
    public int statAtk = 0;
    public int statMag = 0;
    public int statDef = 0;
    public int statSpd = 0;
    public int statLeech = 0;
    public int statRec = 0;

    // 4 Active skill ranks (1..5) + 3 Passive skill ranks (0..3) per race
    public int[] skillRanks = new int[] {1, 1, 1, 1, 1, 0, 0};

    public Map<GearSlot, GearItem> equipped = new EnumMap<>(GearSlot.class);
    public List<GearItem> inventory = new ArrayList<>();

    // Stats / records
    public int totalKills = 0;
    public int pvpWins = 0;
    public int pvpKills = 0;
    public int bossRushBestWave = 0;
    public int endlessBestWave = 0;
    public int defeatedBossMask = 0;

    // Companion Pets (v2.0)
    public Set<PetType> unlockedPets = new HashSet<>();
    public PetType equippedPet = null;

    // Game Settings
    public float masterVolume = 0.80f;
    public float musicVolume = 0.65f;
    public float sfxVolume = 0.85f;
    public boolean audioEnabled = true;
    public boolean showDamageNumbers = true;
    public boolean screenShake = true;
    public boolean showFps = false;
    public boolean autoAimAssist = true;
    public boolean hapticFeedback = true;
    public boolean highParticles = true;
    public boolean realTimeShadows = true;
    public boolean dynamicLights = true;
    public boolean nightVision = true;
    public boolean freeOrbitCam = true;
    public float cameraZoom = 1.0f;
    public float cameraPitchDeg = 28.0f;
    public float cameraSensitivity = 1.0f;
    public float joystickScale = 1.0f;
    public String serverHost = "127.0.0.1";
    public int serverPort = 7777;

    public int getXpToNextLevel() {
        return 75 + heroLevel * 45 + heroLevel * heroLevel * 6;
    }

    public boolean addXp(int amount) {
        xp += amount;
        boolean leveled = false;
        while (xp >= getXpToNextLevel() && heroLevel < 50) {
            xp -= getXpToNextLevel();
            heroLevel++;
            unspentStatPoints += 3;
            unspentSkillPoints += 1;
            leveled = true;
        }
        return leveled;
    }

    public int getEquippedPower() {
        CombatBalance.DerivedStats d = CombatBalance.computeStats(this);
        return Math.round(d.attack * 2.1f + d.magic * 2.1f + d.defense * 1.8f + d.maxHp * 0.45f + d.moveSpeed * 0.4f);
    }

    public String serialize() {
        StringBuilder sb = new StringBuilder();
        sb.append("v1|")
          .append(clean(playerName)).append('|')
          .append(selectedRace.ordinal()).append('|')
          .append(hybridRune == null ? -1 : hybridRune.ordinal()).append('|')
          .append(heroLevel).append('|')
          .append(xp).append('|')
          .append(blueGems).append('|')
          .append(highestStoryLevelUnlocked).append('|')
          .append(unspentStatPoints).append('|')
          .append(unspentSkillPoints).append('|')
          .append(statAtk).append(',').append(statMag).append(',').append(statDef).append(',')
          .append(statSpd).append(',').append(statLeech).append(',').append(statRec).append('|');

        for (int i = 0; i < skillRanks.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(skillRanks[i]);
        }
        sb.append('|');

        for (int i = 1; i <= 12; i++) {
            if (i > 1) sb.append(',');
            sb.append(levelStars[i]);
        }
        sb.append('|');

        int rMask = 0;
        for (RaceType rt : unlockedHybridRunes) rMask |= (1 << rt.ordinal());
        sb.append(rMask).append('|');

        sb.append(totalKills).append(',').append(pvpWins).append(',').append(pvpKills)
          .append(',').append(bossRushBestWave).append(',').append(endlessBestWave)
          .append(',').append(defeatedBossMask).append('|');

        // Settings + Pets
        int pMask = 0;
        for (PetType pt : unlockedPets) pMask |= (1 << pt.ordinal());
        sb.append(masterVolume).append(',').append(sfxVolume).append(',').append(audioEnabled).append(',')
          .append(showDamageNumbers).append(',').append(screenShake).append(',').append(showFps).append(',')
          .append(autoAimAssist).append(',').append(hapticFeedback).append(',').append(highParticles).append(',')
          .append(cameraZoom).append(',').append(joystickScale).append(',')
          .append(clean(serverHost)).append(',').append(serverPort).append(',')
          .append(musicVolume).append(',').append(pMask).append(',')
          .append(equippedPet == null ? -1 : equippedPet.ordinal()).append(',')
          .append(realTimeShadows).append(',').append(dynamicLights).append(',').append(cameraPitchDeg).append(',')
          .append(nightVision).append(',').append(freeOrbitCam).append(',').append(cameraSensitivity).append('|');

        // Equipped
        boolean firstEq = true;
        for (GearSlot slot : GearSlot.values()) {
            GearItem g = equipped.get(slot);
            if (g != null) {
                if (!firstEq) sb.append(';');
                sb.append(g.serialize());
                firstEq = false;
            }
        }
        sb.append('|');

        // Inventory
        for (int i = 0; i < inventory.size(); i++) {
            if (i > 0) sb.append(';');
            sb.append(inventory.get(i).serialize());
        }
        return sb.toString();
    }

    public static SaveData deserialize(String raw) {
        SaveData d = new SaveData();
        if (raw == null || !raw.startsWith("v1|")) return d;
        try {
            String[] p = raw.split("\\|", -1);
            if (p.length < 16) return d;
            d.playerName = p[1];
            d.selectedRace = RaceType.fromOrdinalSafe(Integer.parseInt(p[2]));
            int hyb = Integer.parseInt(p[3]);
            d.hybridRune = hyb >= 0 ? RaceType.fromOrdinalSafe(hyb) : null;
            d.heroLevel = Math.max(1, Integer.parseInt(p[4]));
            d.xp = Math.max(0, Integer.parseInt(p[5]));
            d.blueGems = Math.max(0, Integer.parseInt(p[6]));
            d.highestStoryLevelUnlocked = Math.max(1, Math.min(12, Integer.parseInt(p[7])));
            d.unspentStatPoints = Math.max(0, Integer.parseInt(p[8]));
            d.unspentSkillPoints = Math.max(0, Integer.parseInt(p[9]));

            String[] st = p[10].split(",");
            if (st.length >= 6) {
                d.statAtk = Integer.parseInt(st[0]);
                d.statMag = Integer.parseInt(st[1]);
                d.statDef = Integer.parseInt(st[2]);
                d.statSpd = Integer.parseInt(st[3]);
                d.statLeech = Integer.parseInt(st[4]);
                d.statRec = Integer.parseInt(st[5]);
            }

            String[] sk = p[11].split(",");
            for (int i = 0; i < Math.min(sk.length, d.skillRanks.length); i++) {
                d.skillRanks[i] = Integer.parseInt(sk[i]);
            }

            String[] stars = p[12].split(",");
            for (int i = 0; i < Math.min(stars.length, 12); i++) {
                d.levelStars[i + 1] = Integer.parseInt(stars[i]);
            }

            int rMask = Integer.parseInt(p[13]);
            d.unlockedHybridRunes.clear();
            for (RaceType rt : RaceType.values()) {
                if ((rMask & (1 << rt.ordinal())) != 0) d.unlockedHybridRunes.add(rt);
            }

            String[] rec = p[14].split(",");
            if (rec.length >= 3) {
                d.totalKills = Integer.parseInt(rec[0]);
                d.pvpWins = Integer.parseInt(rec[1]);
                d.pvpKills = Integer.parseInt(rec[2]);
            }
            if (rec.length >= 6) {
                d.bossRushBestWave = Integer.parseInt(rec[3]);
                d.endlessBestWave = Integer.parseInt(rec[4]);
                d.defeatedBossMask = Integer.parseInt(rec[5]);
            }

            String[] cfg = p[15].split(",");
            if (cfg.length >= 13) {
                d.masterVolume = Float.parseFloat(cfg[0]);
                d.sfxVolume = Float.parseFloat(cfg[1]);
                d.audioEnabled = Boolean.parseBoolean(cfg[2]);
                d.showDamageNumbers = Boolean.parseBoolean(cfg[3]);
                d.screenShake = Boolean.parseBoolean(cfg[4]);
                d.showFps = Boolean.parseBoolean(cfg[5]);
                d.autoAimAssist = Boolean.parseBoolean(cfg[6]);
                d.hapticFeedback = Boolean.parseBoolean(cfg[7]);
                d.highParticles = Boolean.parseBoolean(cfg[8]);
                d.cameraZoom = Float.parseFloat(cfg[9]);
                d.joystickScale = Float.parseFloat(cfg[10]);
                d.serverHost = cfg[11];
                d.serverPort = Integer.parseInt(cfg[12]);
            }
            if (cfg.length >= 16) {
                d.musicVolume = Float.parseFloat(cfg[13]);
                int pMask = Integer.parseInt(cfg[14]);
                d.unlockedPets.clear();
                for (PetType pt : PetType.values()) {
                    if ((pMask & (1 << pt.ordinal())) != 0) d.unlockedPets.add(pt);
                }
                int eqPet = Integer.parseInt(cfg[15]);
                d.equippedPet = eqPet >= 0 ? PetType.fromOrdinalSafe(eqPet) : null;
            }
            if (cfg.length >= 19) {
                d.realTimeShadows = Boolean.parseBoolean(cfg[16]);
                d.dynamicLights = Boolean.parseBoolean(cfg[17]);
                d.cameraPitchDeg = Math.max(14f, Math.min(68f, Float.parseFloat(cfg[18])));
            }
            if (cfg.length >= 22) {
                d.nightVision = Boolean.parseBoolean(cfg[19]);
                d.freeOrbitCam = Boolean.parseBoolean(cfg[20]);
                d.cameraSensitivity = Math.max(0.4f, Math.min(2.2f, Float.parseFloat(cfg[21])));
            }

            if (p.length > 16 && !p[16].isEmpty()) {
                for (String itemStr : p[16].split(";")) {
                    GearItem gi = GearItem.deserialize(itemStr);
                    if (gi != null) d.equipped.put(gi.slot, gi);
                }
            }
            if (p.length > 17 && !p[17].isEmpty()) {
                for (String itemStr : p[17].split(";")) {
                    GearItem gi = GearItem.deserialize(itemStr);
                    if (gi != null) d.inventory.add(gi);
                }
            }
        } catch (Exception ignored) {
        }
        return d;
    }

    private static String clean(String s) {
        if (s == null || s.trim().isEmpty()) return "Player";
        return s.replace("|", "").replace(",", "").replace(";", "").trim();
    }
}
