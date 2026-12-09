package com.frostember.game.assets;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Disposable;
import com.frostember.shared.model.GearSlot;
import com.frostember.shared.model.RaceType;
import com.frostember.shared.model.WeaponArchetype;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Synthesizes crisp, shaded pixel-art textures in memory at startup with zero external files.
 */
public class PixelSpriteGenerator implements Disposable {
    private final List<Texture> allTextures = new ArrayList<>();

    public final Map<RaceType, TextureRegion> raceSprites = new EnumMap<>(RaceType.class);
    public final Map<WeaponArchetype, TextureRegion> weaponIcons = new EnumMap<>(WeaponArchetype.class);
    public final Map<GearSlot, TextureRegion> slotIcons = new EnumMap<>(GearSlot.class);

    public final TextureRegion whitePixel;
    public final TextureRegion circleGlow;
    public final TextureRegion blueGem;
    public final TextureRegion portalTex;
    public final TextureRegion chestClosed;
    public final TextureRegion chestOpen;
    public final TextureRegion shrineFrost;
    public final TextureRegion shrineHeal;

    public final TextureRegion enemySlime;
    public final TextureRegion enemyMage;
    public final TextureRegion enemyKnight;
    public final TextureRegion enemyBat;
    public final TextureRegion bossSprite;

    public final TextureRegion tileFloor;
    public final TextureRegion tileWall;
    public final TextureRegion tilePillar;
    public final TextureRegion tileIce;
    public final TextureRegion tileLava;
    public final TextureRegion tileSpike;
    public final TextureRegion tileSpeed;
    public final TextureRegion tileHeal;

    public final TextureRegion frostBolt;
    public final TextureRegion flameArc;

    public PixelSpriteGenerator() {
        whitePixel = makeSolid(1, 1, Color.WHITE);
        circleGlow = makeRadialGlow(64);
        blueGem = makeBlueGem();
        portalTex = makePortal();
        chestClosed = makeChest(false);
        chestOpen = makeChest(true);
        shrineFrost = makeShrine(0x38BDF8FF);
        shrineHeal = makeShrine(0x4ADE80FF);

        for (RaceType r : RaceType.values()) {
            raceSprites.put(r, makeRaceSprite(r));
        }
        for (WeaponArchetype w : WeaponArchetype.values()) {
            weaponIcons.put(w, makeWeaponOrGearSprite(w));
        }
        slotIcons.put(GearSlot.WEAPON, weaponIcons.get(WeaponArchetype.EMBER_BLADE));
        slotIcons.put(GearSlot.SHIELD, weaponIcons.get(WeaponArchetype.FROST_AEGIS));
        slotIcons.put(GearSlot.HELMET, weaponIcons.get(WeaponArchetype.ARMOR_HELM));
        slotIcons.put(GearSlot.CHESTPLATE, weaponIcons.get(WeaponArchetype.ARMOR_CHEST));
        slotIcons.put(GearSlot.LEGGINGS, weaponIcons.get(WeaponArchetype.ARMOR_LEGS));
        slotIcons.put(GearSlot.BOOTS, weaponIcons.get(WeaponArchetype.ARMOR_BOOTS));
        slotIcons.put(GearSlot.TRINKET, weaponIcons.get(WeaponArchetype.ARCANE_TRINKET));
        slotIcons.put(GearSlot.GEAR, weaponIcons.get(WeaponArchetype.RUNIC_GEAR));

        enemySlime = makeEnemySprite(0);
        enemyMage = makeEnemySprite(1);
        enemyKnight = makeEnemySprite(2);
        enemyBat = makeEnemySprite(3);
        bossSprite = makeBossSprite();

        tileFloor = makeTileFloor();
        tileWall = makeTileWall();
        tilePillar = makeTilePillar();
        tileIce = makeTileIce();
        tileLava = makeTileLava();
        tileSpike = makeTileSpike();
        tileSpeed = makeTileRune(0xFACC15FF);
        tileHeal = makeTileRune(0x4ADE80FF);

        frostBolt = makeFrostBolt();
        flameArc = makeFlameArc();
    }

    private TextureRegion wrap(Pixmap pm) {
        Texture tex = new Texture(pm);
        tex.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        pm.dispose();
        allTextures.add(tex);
        return new TextureRegion(tex);
    }

    private TextureRegion makeSolid(int w, int h, Color c) {
        Pixmap pm = new Pixmap(w, h, Pixmap.Format.RGBA8888);
        pm.setColor(c);
        pm.fill();
        return wrap(pm);
    }

    private TextureRegion makeRadialGlow(int size) {
        Pixmap pm = new Pixmap(size, size, Pixmap.Format.RGBA8888);
        float c = size / 2f;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float dist = (float) Math.hypot(x - c, y - c) / c;
                float a = Math.max(0f, 1f - dist);
                a = a * a;
                pm.setColor(1f, 1f, 1f, a);
                pm.drawPixel(x, y);
            }
        }
        Texture tex = new Texture(pm);
        tex.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        pm.dispose();
        allTextures.add(tex);
        return new TextureRegion(tex);
    }

    private static void px(Pixmap pm, int x, int y, int rgba) {
        if (x < 0 || y < 0 || x >= pm.getWidth() || y >= pm.getHeight()) return;
        pm.setColor(rgba);
        pm.drawPixel(x, y);
    }

    private static void rect(Pixmap pm, int x, int y, int w, int h, int rgba) {
        pm.setColor(rgba);
        pm.fillRectangle(x, y, w, h);
    }

    private static void outlinedRect(Pixmap pm, int x, int y, int w, int h, int fillRgba, int borderRgba) {
        rect(pm, x - 1, y - 1, w + 2, h + 2, borderRgba);
        rect(pm, x, y, w, h, fillRgba);
    }

    private TextureRegion makeRaceSprite(RaceType race) {
        Pixmap pm = new Pixmap(24, 24, Pixmap.Format.RGBA8888);
        int dark = 0x10141FFF;

        switch (race) {
            case SHARK: {
                int body = 0x2F84B5FF, belly = 0xB8E2F2FF, fin = 0x1D5C82FF;
                // Dorsal fin
                rect(pm, 10, 1, 4, 4, dark);
                rect(pm, 11, 2, 2, 3, fin);
                // Torso & head
                outlinedRect(pm, 6, 5, 12, 13, body, dark);
                rect(pm, 8, 10, 8, 7, belly);
                // Eyes & teeth
                px(pm, 8, 7, 0xFFF3B0FF);
                px(pm, 15, 7, 0xFFF3B0FF);
                px(pm, 9, 10, 0xFFFFFFFF);
                px(pm, 11, 10, 0xFFFFFFFF);
                px(pm, 13, 10, 0xFFFFFFFF);
                px(pm, 15, 10, 0xFFFFFFFF);
                // Armored shoulder fins & feet
                outlinedRect(pm, 3, 9, 3, 6, fin, dark);
                outlinedRect(pm, 18, 9, 3, 6, fin, dark);
                outlinedRect(pm, 7, 19, 4, 3, fin, dark);
                outlinedRect(pm, 13, 19, 4, 3, fin, dark);
                break;
            }
            case WARRIOR: {
                int steel = 0x94A3B8FF, crimson = 0xD9483BFF, gold = 0xFACC15FF, skin = 0xF1C29BFF;
                // Red cape behind
                outlinedRect(pm, 5, 8, 14, 11, 0x991B1BFF, dark);
                // Horned helm
                outlinedRect(pm, 7, 4, 10, 7, steel, dark);
                rect(pm, 5, 3, 2, 4, gold);
                rect(pm, 17, 3, 2, 4, gold);
                rect(pm, 9, 7, 6, 3, skin);
                px(pm, 10, 8, dark);
                px(pm, 13, 8, dark);
                // Chestplate
                outlinedRect(pm, 6, 11, 12, 8, crimson, dark);
                rect(pm, 10, 12, 4, 5, steel);
                rect(pm, 7, 16, 10, 2, gold);
                // Boots
                outlinedRect(pm, 7, 19, 4, 3, steel, dark);
                outlinedRect(pm, 13, 19, 4, 3, steel, dark);
                break;
            }
            case MAGE: {
                int robe = 0x1E4E79FF, frost = 0x5CE1FFFF, trim = 0xE2E8F0FF;
                // Pointed cryo wizard hat
                outlinedRect(pm, 9, 1, 6, 4, robe, dark);
                outlinedRect(pm, 7, 4, 10, 4, robe, dark);
                rect(pm, 5, 7, 14, 2, frost);
                // Shadowed face with glowing ice eyes
                rect(pm, 8, 8, 8, 4, 0x0F172AFF);
                px(pm, 10, 10, frost);
                px(pm, 13, 10, frost);
                // Robes & frost core
                outlinedRect(pm, 6, 12, 12, 9, robe, dark);
                rect(pm, 10, 13, 4, 6, trim);
                px(pm, 11, 15, frost);
                px(pm, 12, 15, frost);
                outlinedRect(pm, 7, 20, 4, 2, trim, dark);
                outlinedRect(pm, 13, 20, 4, 2, trim, dark);
                break;
            }
            case VAMPIRE: {
                int cloak = 0x2B1124FF, crimson = 0xC81E4DFF, pale = 0xE2DCE8FF;
                // High bat collar
                outlinedRect(pm, 5, 4, 3, 6, cloak, dark);
                outlinedRect(pm, 16, 4, 3, 6, cloak, dark);
                // Pale head & red eyes
                outlinedRect(pm, 8, 5, 8, 7, pale, dark);
                rect(pm, 8, 4, 8, 2, dark);
                px(pm, 10, 8, crimson);
                px(pm, 13, 8, crimson);
                px(pm, 10, 10, 0xFFFFFFFF);
                px(pm, 13, 10, 0xFFFFFFFF);
                // Aristocrat vest + flowing cape
                outlinedRect(pm, 6, 12, 12, 8, crimson, dark);
                rect(pm, 5, 13, 3, 7, cloak);
                rect(pm, 16, 13, 3, 7, cloak);
                outlinedRect(pm, 8, 20, 3, 2, dark, dark);
                outlinedRect(pm, 13, 20, 3, 2, dark, dark);
                break;
            }
            case RABBIT: {
                int fur = 0xF1E8DCFF, earIn = 0xF48FB1FF, scarf = 0xF59E0BFF, tunic = 0x3F6288FF;
                // Tall agile ears
                outlinedRect(pm, 7, 1, 3, 6, fur, dark);
                outlinedRect(pm, 14, 1, 3, 6, fur, dark);
                rect(pm, 8, 2, 1, 4, earIn);
                rect(pm, 15, 2, 1, 4, earIn);
                // Head
                outlinedRect(pm, 7, 7, 10, 6, fur, dark);
                px(pm, 9, 9, 0xE11D48FF);
                px(pm, 14, 9, 0xE11D48FF);
                // Scarf & nimble tunic
                rect(pm, 6, 12, 12, 2, scarf);
                outlinedRect(pm, 7, 14, 10, 6, tunic, dark);
                outlinedRect(pm, 7, 20, 4, 3, fur, dark);
                outlinedRect(pm, 13, 20, 4, 3, fur, dark);
                break;
            }
            case ANGEL:
            default: {
                int gold = 0xFDE047FF, wing = 0xF8FAFCFF, wingShade = 0xBAE6FDFF, robe = 0xE0F2FEFF, skin = 0xFFE0BDFF;
                // Halo
                rect(pm, 8, 1, 8, 2, gold);
                // Feathered Wings
                outlinedRect(pm, 1, 8, 5, 9, wing, dark);
                outlinedRect(pm, 18, 8, 5, 9, wing, dark);
                rect(pm, 2, 12, 3, 4, wingShade);
                rect(pm, 19, 12, 3, 4, wingShade);
                // Head & radiant eyes
                outlinedRect(pm, 8, 4, 8, 7, skin, dark);
                rect(pm, 8, 4, 8, 2, gold);
                px(pm, 10, 8, 0x38BDF8FF);
                px(pm, 13, 8, 0x38BDF8FF);
                // Seraphic tunic
                outlinedRect(pm, 7, 11, 10, 9, robe, dark);
                rect(pm, 10, 12, 4, 7, gold);
                outlinedRect(pm, 8, 20, 3, 2, gold, dark);
                outlinedRect(pm, 13, 20, 3, 2, gold, dark);
                break;
            }
        }
        return wrap(pm);
    }

    private TextureRegion makeWeaponOrGearSprite(WeaponArchetype w) {
        Pixmap pm = new Pixmap(20, 20, Pixmap.Format.RGBA8888);
        int dark = 0x0F172AFF;
        int steel = 0xCBD5E1FF, edge = 0xF8FAFCFF, hilt = 0x92400EFF, gold = 0xFACC15FF;
        int fire = 0xFF6B2BFF, ember = 0xFDE047FF, ice = 0x38BDF8FF, frost = 0xE0F2FEFF;

        switch (w) {
            case BROADSWORD:
            case EMBER_BLADE: {
                int blade = (w == WeaponArchetype.EMBER_BLADE) ? fire : steel;
                int tip = (w == WeaponArchetype.EMBER_BLADE) ? ember : edge;
                for (int i = 0; i < 11; i++) {
                    rect(pm, 4 + i, 14 - i, 2, 2, dark);
                    px(pm, 4 + i, 14 - i, blade);
                    px(pm, 5 + i, 13 - i, tip);
                }
                rect(pm, 2, 13, 5, 2, gold);
                rect(pm, 2, 15, 3, 3, hilt);
                break;
            }
            case TWIN_DAGGERS:
                for (int i = 0; i < 7; i++) {
                    px(pm, 3 + i, 14 - i, edge);
                    px(pm, 9 + i, 16 - i, edge);
                }
                rect(pm, 2, 14, 3, 2, gold);
                rect(pm, 8, 16, 3, 2, gold);
                break;
            case WAR_AXE:
                rect(pm, 9, 4, 2, 14, hilt);
                outlinedRect(pm, 4, 4, 6, 6, steel, dark);
                outlinedRect(pm, 11, 5, 5, 5, steel, dark);
                rect(pm, 4, 5, 2, 4, edge);
                break;
            case HALBERD:
                rect(pm, 9, 2, 2, 16, hilt);
                outlinedRect(pm, 8, 1, 4, 5, edge, dark);
                outlinedRect(pm, 11, 4, 5, 5, steel, dark);
                break;
            case MAGMA_GREATSWORD:
            case INFERNO_HAMMER:
                if (w == WeaponArchetype.MAGMA_GREATSWORD) {
                    for (int i = 0; i < 12; i++) {
                        rect(pm, 3 + i, 15 - i, 3, 3, fire);
                        px(pm, 4 + i, 14 - i, ember);
                    }
                    rect(pm, 2, 13, 6, 3, gold);
                } else {
                    rect(pm, 9, 7, 2, 11, hilt);
                    outlinedRect(pm, 3, 3, 14, 6, fire, dark);
                    rect(pm, 5, 4, 10, 3, ember);
                }
                break;
            case FROST_WAND:
            case GLACIAL_STAFF:
            case PERMAFROST_SCEPTER:
                rect(pm, 9, 5, 2, 13, 0x475569FF);
                outlinedRect(pm, 6, 2, 8, 6, ice, dark);
                rect(pm, 8, 3, 4, 4, frost);
                break;
            case CRYO_GRIMOIRE:
                outlinedRect(pm, 4, 3, 12, 14, 0x1E3A8AFF, dark);
                rect(pm, 6, 5, 8, 10, ice);
                rect(pm, 8, 7, 4, 6, frost);
                break;
            case IRON_BUCKLER:
            case TOWER_SHIELD:
            case FROST_AEGIS:
            case EMBER_BULWARK: {
                int shColor = w == WeaponArchetype.FROST_AEGIS ? ice
                    : (w == WeaponArchetype.EMBER_BULWARK ? fire : steel);
                int shRim = w == WeaponArchetype.TOWER_SHIELD ? gold : frost;
                outlinedRect(pm, 4, 3, 12, 14, shColor, dark);
                rect(pm, 6, 5, 8, 10, shRim);
                rect(pm, 8, 7, 4, 6, shColor);
                break;
            }
            case ARMOR_HELM:
                outlinedRect(pm, 5, 4, 10, 11, steel, dark);
                rect(pm, 7, 10, 6, 3, dark);
                rect(pm, 8, 3, 4, 2, gold);
                break;
            case ARMOR_CHEST:
                outlinedRect(pm, 4, 4, 12, 12, steel, dark);
                rect(pm, 7, 5, 6, 8, 0x475569FF);
                rect(pm, 8, 7, 4, 4, ice);
                break;
            case ARMOR_LEGS:
                outlinedRect(pm, 5, 4, 10, 5, 0x64748BFF, dark);
                outlinedRect(pm, 5, 9, 4, 7, steel, dark);
                outlinedRect(pm, 11, 9, 4, 7, steel, dark);
                break;
            case ARMOR_BOOTS:
                outlinedRect(pm, 4, 7, 5, 9, 0x78350FFF, dark);
                outlinedRect(pm, 11, 7, 5, 9, 0x78350FFF, dark);
                rect(pm, 4, 13, 6, 3, gold);
                rect(pm, 11, 13, 6, 3, gold);
                break;
            case ARCANE_TRINKET:
                outlinedRect(pm, 7, 2, 6, 4, gold, dark);
                outlinedRect(pm, 5, 6, 10, 10, ice, dark);
                rect(pm, 8, 9, 4, 4, frost);
                break;
            case RUNIC_GEAR:
            default:
                outlinedRect(pm, 4, 4, 12, 12, gold, dark);
                rect(pm, 7, 7, 6, 6, dark);
                rect(pm, 8, 8, 4, 4, fire);
                break;
        }
        return wrap(pm);
    }

    private TextureRegion makeBlueGem() {
        Pixmap pm = new Pixmap(16, 16, Pixmap.Format.RGBA8888);
        int dark = 0x0C4A6EFF, mid = 0x0284C7FF, light = 0x38BDF8FF, shine = 0xE0F2FEFF;
        outlinedRect(pm, 5, 2, 6, 12, mid, dark);
        rect(pm, 3, 5, 10, 6, mid);
        rect(pm, 5, 4, 6, 8, light);
        rect(pm, 6, 5, 3, 4, shine);
        return wrap(pm);
    }

    private TextureRegion makePortal() {
        Pixmap pm = new Pixmap(32, 32, Pixmap.Format.RGBA8888);
        for (int y = 0; y < 32; y++) {
            for (int x = 0; x < 32; x++) {
                float d = (float) Math.hypot(x - 16, y - 16);
                if (d < 14f && d > 10f) pm.setColor(0x38BDF8FF);
                else if (d <= 10f && d > 5f) pm.setColor(0x818CF8FF);
                else if (d <= 5f) pm.setColor(0xE0F2FEFF);
                else continue;
                pm.drawPixel(x, y);
            }
        }
        return wrap(pm);
    }

    private TextureRegion makeChest(boolean open) {
        Pixmap pm = new Pixmap(20, 20, Pixmap.Format.RGBA8888);
        int dark = 0x1C1917FF, wood = 0x92400EFF, gold = 0xFACC15FF;
        outlinedRect(pm, 3, 6, 14, 10, wood, dark);
        rect(pm, 3, 9, 14, 2, gold);
        rect(pm, 9, 8, 2, 4, 0xE0F2FEFF);
        if (open) {
            rect(pm, 4, 4, 12, 4, 0x38BDF8FF);
        }
        return wrap(pm);
    }

    private TextureRegion makeShrine(int glowColor) {
        Pixmap pm = new Pixmap(24, 24, Pixmap.Format.RGBA8888);
        int dark = 0x0F172AFF, stone = 0x64748BFF;
        outlinedRect(pm, 5, 14, 14, 7, stone, dark);
        outlinedRect(pm, 8, 6, 8, 8, glowColor, dark);
        rect(pm, 10, 8, 4, 4, 0xFFFFFFFF);
        return wrap(pm);
    }

    private TextureRegion makeEnemySprite(int kind) {
        Pixmap pm = new Pixmap(20, 20, Pixmap.Format.RGBA8888);
        int dark = 0x0F172AFF;
        if (kind == 0) { // Frost Slime
            outlinedRect(pm, 3, 7, 14, 9, 0x38BDF8FF, dark);
            rect(pm, 5, 8, 10, 4, 0xBAE6FDFF);
            px(pm, 7, 11, dark);
            px(pm, 12, 11, dark);
        } else if (kind == 1) { // Ice Cultist Mage
            outlinedRect(pm, 6, 2, 8, 7, 0x1D4ED8FF, dark);
            outlinedRect(pm, 5, 9, 10, 9, 0x1E3A8AFF, dark);
            px(pm, 8, 6, 0x67E8F9FF);
            px(pm, 11, 6, 0x67E8F9FF);
        } else if (kind == 2) { // Ember Knight
            outlinedRect(pm, 5, 3, 10, 7, 0x991B1BFF, dark);
            outlinedRect(pm, 4, 10, 12, 8, 0xDC2626FF, dark);
            rect(pm, 7, 6, 6, 2, 0xFACC15FF);
        } else { // Crimson Vampire Bat
            outlinedRect(pm, 2, 6, 5, 5, 0x7F1D1DFF, dark);
            outlinedRect(pm, 13, 6, 5, 5, 0x7F1D1DFF, dark);
            outlinedRect(pm, 7, 5, 6, 9, 0xBE123CFF, dark);
            px(pm, 8, 8, 0xFDE047FF);
            px(pm, 11, 8, 0xFDE047FF);
        }
        return wrap(pm);
    }

    private TextureRegion makeBossSprite() {
        Pixmap pm = new Pixmap(36, 36, Pixmap.Format.RGBA8888);
        int dark = 0x090D16FF;
        outlinedRect(pm, 6, 4, 24, 12, 0x38BDF8FF, dark);
        outlinedRect(pm, 4, 14, 28, 18, 0xDC2626FF, dark);
        rect(pm, 11, 8, 14, 6, 0x0F172AFF);
        rect(pm, 13, 10, 3, 3, 0xFDE047FF);
        rect(pm, 20, 10, 3, 3, 0xFDE047FF);
        rect(pm, 10, 17, 16, 10, 0x7C2D12FF);
        rect(pm, 15, 19, 6, 6, 0x67E8F9FF);
        return wrap(pm);
    }

    private TextureRegion makeTileFloor() {
        Pixmap pm = new Pixmap(24, 24, Pixmap.Format.RGBA8888);
        pm.setColor(0xFFFFFFFF);
        pm.fill();
        pm.setColor(0xEAEDF2FF);
        pm.drawRectangle(0, 0, 24, 24);
        pm.drawPixel(6, 7);
        pm.drawPixel(17, 16);
        return wrap(pm);
    }

    private TextureRegion makeTileWall() {
        Pixmap pm = new Pixmap(24, 24, Pixmap.Format.RGBA8888);
        pm.setColor(0xFFFFFFFF);
        pm.fill();
        pm.setColor(0xD8E0EBFF);
        pm.fillRectangle(1, 1, 22, 10);
        pm.setColor(0x94A3B8FF);
        pm.drawLine(0, 12, 23, 12);
        pm.drawLine(12, 0, 12, 12);
        return wrap(pm);
    }

    private TextureRegion makeTilePillar() {
        Pixmap pm = new Pixmap(24, 24, Pixmap.Format.RGBA8888);
        outlinedRect(pm, 3, 2, 18, 20, 0x64748BFF, 0x1E293BFF);
        rect(pm, 5, 4, 14, 6, 0x94A3B8FF);
        return wrap(pm);
    }

    private TextureRegion makeTileIce() {
        Pixmap pm = new Pixmap(24, 24, Pixmap.Format.RGBA8888);
        rect(pm, 0, 0, 24, 24, 0x38BDF8AA);
        rect(pm, 3, 4, 8, 2, 0xE0F2FEFF);
        rect(pm, 13, 15, 7, 2, 0xE0F2FEFF);
        return wrap(pm);
    }

    private TextureRegion makeTileLava() {
        Pixmap pm = new Pixmap(24, 24, Pixmap.Format.RGBA8888);
        rect(pm, 0, 0, 24, 24, 0x451A12FF);
        rect(pm, 2, 4, 18, 4, 0xEA580CFF);
        rect(pm, 5, 13, 15, 5, 0xF97316FF);
        rect(pm, 8, 14, 8, 2, 0xFDE047FF);
        return wrap(pm);
    }

    private TextureRegion makeTileSpike() {
        Pixmap pm = new Pixmap(24, 24, Pixmap.Format.RGBA8888);
        rect(pm, 0, 0, 24, 24, 0x1E293BFF);
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                outlinedRect(pm, 3 + i * 7, 3 + j * 7, 4, 4, 0xE2E8F0FF, 0x0F172AFF);
            }
        }
        return wrap(pm);
    }

    private TextureRegion makeTileRune(int col) {
        Pixmap pm = new Pixmap(24, 24, Pixmap.Format.RGBA8888);
        rect(pm, 0, 0, 24, 24, 0x1E293BFF);
        outlinedRect(pm, 5, 5, 14, 14, col, 0x0F172AFF);
        rect(pm, 9, 9, 6, 6, 0xFFFFFFFF);
        return wrap(pm);
    }

    private TextureRegion makeFrostBolt() {
        Pixmap pm = new Pixmap(14, 14, Pixmap.Format.RGBA8888);
        outlinedRect(pm, 2, 5, 10, 4, 0x38BDF8FF, 0x0C4A6EFF);
        rect(pm, 5, 6, 6, 2, 0xE0F2FEFF);
        return wrap(pm);
    }

    private TextureRegion makeFlameArc() {
        Pixmap pm = new Pixmap(18, 18, Pixmap.Format.RGBA8888);
        rect(pm, 4, 2, 10, 3, 0xFF6B2BFF);
        rect(pm, 11, 5, 4, 8, 0xF97316FF);
        rect(pm, 4, 13, 10, 3, 0xFDE047FF);
        return wrap(pm);
    }

    @Override
    public void dispose() {
        for (Texture t : allTextures) {
            t.dispose();
        }
        allTextures.clear();
    }
}
