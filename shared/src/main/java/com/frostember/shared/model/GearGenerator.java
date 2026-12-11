package com.frostember.shared.model;

import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Generates randomized balanced gear for all 8 slots, starter race kits,
 * and 30-second PvP arena weapon drops (zero guns; Ice-only magic & Physical/Fire melee).
 */
public final class GearGenerator {
    private static final AtomicInteger NEXT_ID = new AtomicInteger(1000);

    private static final WeaponArchetype[] WEAPON_POOL = {
        WeaponArchetype.BROADSWORD,
        WeaponArchetype.TWIN_DAGGERS,
        WeaponArchetype.WAR_AXE,
        WeaponArchetype.HALBERD,
        WeaponArchetype.EMBER_BLADE,
        WeaponArchetype.MAGMA_GREATSWORD,
        WeaponArchetype.INFERNO_HAMMER,
        WeaponArchetype.FROST_WAND,
        WeaponArchetype.GLACIAL_STAFF,
        WeaponArchetype.CRYO_GRIMOIRE,
        WeaponArchetype.PERMAFROST_SCEPTER
    };

    private static final WeaponArchetype[] SHIELD_POOL = {
        WeaponArchetype.IRON_BUCKLER,
        WeaponArchetype.TOWER_SHIELD,
        WeaponArchetype.FROST_AEGIS,
        WeaponArchetype.EMBER_BULWARK
    };

    private static final String[] PREFIXES_COMMON = {"Sturdy", "Worn", "Tempered", "Runed", "Forged"};
    private static final String[] PREFIXES_RARE = {"Frostbound", "Cinder", "Tideforged", "Swiftwind", "Bloodmoon", "Seraphic"};
    private static final String[] PREFIXES_MYTHIC = {"Absolute", "Sovereign", "Eternal", "Cataclysmic", "Celestial"};

    private GearGenerator() {}

    public static String nextItemId() {
        return "g_" + System.currentTimeMillis() + "_" + NEXT_ID.incrementAndGet();
    }

    public static void populateStarterLoadout(SaveData save) {
        RaceType race = save.selectedRace;
        save.equipped.clear();

        WeaponArchetype starterWpn;
        WeaponArchetype starterShield;
        SetBonus starterSet;
        switch (race) {
            case SHARK:
                starterWpn = WeaponArchetype.WAR_AXE;
                starterShield = WeaponArchetype.TOWER_SHIELD;
                starterSet = SetBonus.ABYSSAL_LEVIATHAN;
                break;
            case MAGE:
                starterWpn = WeaponArchetype.FROST_WAND;
                starterShield = WeaponArchetype.FROST_AEGIS;
                starterSet = SetBonus.GLACIAL_MONARCH;
                break;
            case VAMPIRE:
                starterWpn = WeaponArchetype.EMBER_BLADE;
                starterShield = WeaponArchetype.IRON_BUCKLER;
                starterSet = SetBonus.CRIMSON_NOCTURNE;
                break;
            case RABBIT:
                starterWpn = WeaponArchetype.TWIN_DAGGERS;
                starterShield = WeaponArchetype.IRON_BUCKLER;
                starterSet = SetBonus.STORMHARE_STRIKER;
                break;
            case ANGEL:
                starterWpn = WeaponArchetype.GLACIAL_STAFF;
                starterShield = WeaponArchetype.FROST_AEGIS;
                starterSet = SetBonus.SERAPHIC_GALE;
                break;
            case WARRIOR:
            default:
                starterWpn = WeaponArchetype.EMBER_BLADE;
                starterShield = WeaponArchetype.EMBER_BULWARK;
                starterSet = SetBonus.EMBERFORGED_VANGUARD;
                break;
        }

        Random rng = new Random(race.ordinal() * 997L + 42L);
        save.equipped.put(GearSlot.WEAPON, createSpecific(rng, GearSlot.WEAPON, starterWpn, Rarity.UNCOMMON, 1, starterSet));
        save.equipped.put(GearSlot.SHIELD, createSpecific(rng, GearSlot.SHIELD, starterShield, Rarity.UNCOMMON, 1, starterSet));
        save.equipped.put(GearSlot.HELMET, createSpecific(rng, GearSlot.HELMET, WeaponArchetype.ARMOR_HELM, Rarity.COMMON, 1, SetBonus.NONE));
        save.equipped.put(GearSlot.CHESTPLATE, createSpecific(rng, GearSlot.CHESTPLATE, WeaponArchetype.ARMOR_CHEST, Rarity.COMMON, 1, SetBonus.NONE));
        save.equipped.put(GearSlot.LEGGINGS, createSpecific(rng, GearSlot.LEGGINGS, WeaponArchetype.ARMOR_LEGS, Rarity.COMMON, 1, SetBonus.NONE));
        save.equipped.put(GearSlot.BOOTS, createSpecific(rng, GearSlot.BOOTS, WeaponArchetype.ARMOR_BOOTS, Rarity.COMMON, 1, SetBonus.NONE));
        save.equipped.put(GearSlot.TRINKET, createSpecific(rng, GearSlot.TRINKET, WeaponArchetype.ARCANE_TRINKET, Rarity.UNCOMMON, 1, SetBonus.NONE));
        save.equipped.put(GearSlot.GEAR, createSpecific(rng, GearSlot.GEAR, WeaponArchetype.RUNIC_GEAR, Rarity.UNCOMMON, 1, SetBonus.NONE));

        // Put an alternate Ice/Fire weapon in inventory so player can experiment immediately
        WeaponArchetype alt = (starterWpn.isRangedIce()) ? WeaponArchetype.EMBER_BLADE : WeaponArchetype.FROST_WAND;
        save.inventory.clear();
        save.inventory.add(createSpecific(rng, GearSlot.WEAPON, alt, Rarity.UNCOMMON, 1, SetBonus.NONE));
    }

    public static GearItem generateLoot(Random rng, int itemLevel, Rarity minRarity) {
        GearSlot[] slots = GearSlot.values();
        GearSlot slot = slots[rng.nextInt(slots.length)];
        Rarity rarity = rollRarity(rng, itemLevel, minRarity);
        WeaponArchetype arch = pickArchetypeForSlot(rng, slot);
        SetBonus set = rarity.ordinal() >= Rarity.RARE.ordinal() && rng.nextFloat() < 0.65f
            ? pickSetForElement(rng, arch.defaultElement)
            : SetBonus.NONE;
        return createSpecific(rng, slot, arch, rarity, itemLevel, set);
    }

    /**
     * Generates a 30-second PvP Arena random weapon/shield drop with escalating power.
     */
    public static GearItem generatePvpArenaWeaponDrop(Random rng, int dropRound) {
        boolean isShield = rng.nextFloat() < 0.18f;
        GearSlot slot = isShield ? GearSlot.SHIELD : GearSlot.WEAPON;
        WeaponArchetype arch = isShield
            ? SHIELD_POOL[rng.nextInt(SHIELD_POOL.length)]
            : WEAPON_POOL[rng.nextInt(WEAPON_POOL.length)];

        Rarity rarity;
        if (dropRound >= 5) {
            rarity = rng.nextFloat() < 0.45f ? Rarity.MYTHIC : Rarity.LEGENDARY;
        } else if (dropRound >= 3) {
            rarity = rng.nextFloat() < 0.50f ? Rarity.LEGENDARY : Rarity.EPIC;
        } else {
            rarity = rng.nextFloat() < 0.55f ? Rarity.EPIC : Rarity.RARE;
        }

        int lvl = 5 + dropRound * 2;
        SetBonus set = pickSetForElement(rng, arch.defaultElement);
        return createSpecific(rng, slot, arch, rarity, lvl, set);
    }

    public static GearItem createSpecific(
        Random rng,
        GearSlot slot,
        WeaponArchetype arch,
        Rarity rarity,
        int itemLevel,
        SetBonus set
    ) {
        GearItem g = new GearItem();
        g.id = nextItemId();
        g.slot = slot;
        g.archetype = arch;
        g.element = arch.defaultElement;
        g.rarity = rarity;
        g.setBonus = set;
        g.itemLevel = Math.max(1, itemLevel);
        g.upgradeLevel = 0;
        g.visualVariant = (slot == GearSlot.WEAPON || slot == GearSlot.SHIELD)
            ? Math.min(7, rarity.ordinal() + rng.nextInt(3))
            : rng.nextInt(24);
        if ((slot == GearSlot.WEAPON || slot == GearSlot.SHIELD) && rarity.ordinal() >= Rarity.EPIC.ordinal()) {
            EnchantType[] ench = EnchantType.values();
            g.enchant = ench[1 + rng.nextInt(ench.length - 1)];
        }

        String prefix;
        if (rarity.ordinal() >= Rarity.LEGENDARY.ordinal()) {
            prefix = PREFIXES_MYTHIC[rng.nextInt(PREFIXES_MYTHIC.length)];
        } else if (rarity.ordinal() >= Rarity.RARE.ordinal()) {
            prefix = PREFIXES_RARE[rng.nextInt(PREFIXES_RARE.length)];
        } else {
            prefix = PREFIXES_COMMON[rng.nextInt(PREFIXES_COMMON.length)];
        }
        g.name = (set != SetBonus.NONE ? set.setName.split(" ")[0] + " " : prefix + " ") + arch.title;

        float scale = rarity.statScale * (1.0f + (g.itemLevel - 1) * 0.14f);
        float jitter = 0.90f + rng.nextFloat() * 0.22f;
        float mult = scale * jitter;

        switch (slot) {
            case WEAPON:
                if (arch.defaultElement == ElementType.ICE_MAGIC) {
                    g.magic = (14f + rng.nextFloat() * 5f) * mult * arch.damageCoefficient;
                    g.maxMana = (15f + rng.nextFloat() * 10f) * mult;
                    g.cooldownHastePct = 2f + rarity.ordinal() * 1.5f;
                } else {
                    g.attack = (14f + rng.nextFloat() * 5f) * mult * arch.damageCoefficient;
                    g.critPct = 3f + rarity.ordinal() * 2.0f;
                    if (arch.defaultElement == ElementType.FIRE_MELEE) {
                        g.attack *= 1.05f;
                    }
                }
                g.attackSpeedPct = (arch.baseAttackSpeed - 1f) * 20f + rarity.ordinal() * 2.5f;
                if (g.attackSpeedPct < 0f) g.attackSpeedPct = 0f;
                break;

            case SHIELD:
                g.defense = (9f + rng.nextFloat() * 4f) * mult;
                g.maxHp = (24f + rng.nextFloat() * 10f) * mult;
                g.blockPct = 8f + rarity.ordinal() * 3.5f;
                if (arch == WeaponArchetype.FROST_AEGIS) g.magic = 6f * mult;
                if (arch == WeaponArchetype.EMBER_BULWARK) g.attack = 6f * mult;
                break;

            case HELMET:
                g.defense = (6f + rng.nextFloat() * 3f) * mult;
                g.maxHp = (18f + rng.nextFloat() * 8f) * mult;
                g.maxMana = (10f + rng.nextFloat() * 6f) * mult;
                break;

            case CHESTPLATE:
                g.defense = (11f + rng.nextFloat() * 4f) * mult;
                g.maxHp = (34f + rng.nextFloat() * 12f) * mult;
                break;

            case LEGGINGS:
                g.defense = (8f + rng.nextFloat() * 3f) * mult;
                g.maxHp = (22f + rng.nextFloat() * 8f) * mult;
                g.moveSpeedPct = 2f + rarity.ordinal() * 1.2f;
                break;

            case BOOTS:
                g.defense = (5f + rng.nextFloat() * 2f) * mult;
                g.moveSpeedPct = 6f + rarity.ordinal() * 2.8f;
                g.cooldownHastePct = 1.5f + rarity.ordinal() * 1.2f;
                break;

            case TRINKET:
                g.lifestealPct = 1.5f + rarity.ordinal() * 1.2f;
                g.recoveryPerSec = (1.2f + rng.nextFloat() * 1.0f) * mult * 0.65f;
                g.magic = (5f + rng.nextFloat() * 4f) * mult;
                break;

            case GEAR:
                g.attack = (5f + rng.nextFloat() * 4f) * mult;
                g.critPct = 3f + rarity.ordinal() * 2.2f;
                g.attackSpeedPct = 3f + rarity.ordinal() * 2.0f;
                g.cooldownHastePct = 2f + rarity.ordinal() * 1.5f;
                break;
        }

        // Bonus random affix on Rare+ items
        if (rarity.ordinal() >= Rarity.RARE.ordinal()) {
            switch (rng.nextInt(5)) {
                case 0: g.lifestealPct += 1.5f + rarity.ordinal() * 0.6f; break;
                case 1: g.recoveryPerSec += 1.2f + rarity.ordinal() * 0.5f; break;
                case 2: g.critPct += 3f + rarity.ordinal(); break;
                case 3: g.moveSpeedPct += 3f + rarity.ordinal(); break;
                case 4: g.maxHp += 15f * mult; break;
            }
        }
        return g;
    }

    private static WeaponArchetype pickArchetypeForSlot(Random rng, GearSlot slot) {
        switch (slot) {
            case WEAPON: return WEAPON_POOL[rng.nextInt(WEAPON_POOL.length)];
            case SHIELD: return SHIELD_POOL[rng.nextInt(SHIELD_POOL.length)];
            case HELMET: return WeaponArchetype.ARMOR_HELM;
            case CHESTPLATE: return WeaponArchetype.ARMOR_CHEST;
            case LEGGINGS: return WeaponArchetype.ARMOR_LEGS;
            case BOOTS: return WeaponArchetype.ARMOR_BOOTS;
            case TRINKET: return WeaponArchetype.ARCANE_TRINKET;
            case GEAR: default: return WeaponArchetype.RUNIC_GEAR;
        }
    }

    private static SetBonus pickSetForElement(Random rng, ElementType el) {
        if (el == ElementType.ICE_MAGIC) {
            return rng.nextBoolean() ? SetBonus.GLACIAL_MONARCH : SetBonus.SERAPHIC_GALE;
        }
        if (el == ElementType.FIRE_MELEE) {
            return rng.nextBoolean() ? SetBonus.EMBERFORGED_VANGUARD : SetBonus.CRIMSON_NOCTURNE;
        }
        if (el == ElementType.SHIELD) {
            return SetBonus.ABYSSAL_LEVIATHAN;
        }
        SetBonus[] all = SetBonus.values();
        return all[1 + rng.nextInt(all.length - 1)];
    }

    private static Rarity rollRarity(Random rng, int itemLevel, Rarity minRarity) {
        float roll = rng.nextFloat();
        float lvlBoost = Math.min(0.25f, itemLevel * 0.015f);
        Rarity r;
        if (roll < 0.03f + lvlBoost * 0.25f) r = Rarity.MYTHIC;
        else if (roll < 0.11f + lvlBoost * 0.5f) r = Rarity.LEGENDARY;
        else if (roll < 0.26f + lvlBoost * 0.7f) r = Rarity.EPIC;
        else if (roll < 0.52f + lvlBoost) r = Rarity.RARE;
        else if (roll < 0.80f) r = Rarity.UNCOMMON;
        else r = Rarity.COMMON;

        return r.ordinal() < minRarity.ordinal() ? minRarity : r;
    }
}
