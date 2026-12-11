package com.frostember.game.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.*;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.frostember.game.FrostEmberGame;
import com.frostember.game.assets.ProceduralAudio;
import com.frostember.game.data.RaceSkillDef;
import com.frostember.shared.model.*;

import java.util.Map;
import java.util.Random;

/**
 * Full-featured tabbed modal for 8-slot Equipment, Set Bonuses, Blacksmith Upgrades,
 * Blue Gem Salvage & Shop, Race Skill Tree, Stat Points, and Hybrid Rune Fusion.
 */
public class HeroInspectModal {
    public enum Tab { GEAR, SKILLS, PETS_ENCHANT, SHOP }

    private final FrostEmberGame game;
    private final Runnable onStatsChanged;
    private final Window window;
    private final Table body;
    private final Label gemHeader;
    private Tab activeTab = Tab.GEAR;
    private final Random rng = new Random();

    public HeroInspectModal(FrostEmberGame game, Runnable onStatsChanged) {
        this.game = game;
        this.onStatsChanged = onStatsChanged;

        Skin skin = game.ui.skin;
        this.window = new Window("HERO ARSENAL & RUNE FORGE", skin);
        this.window.setModal(true);
        this.window.setMovable(false);

        Table topTabs = new Table();
        TextButton tabGear = UiHelper.smallBtn(skin, "GEAR & SETS", 0xF59E0BFF);
        TextButton tabSkills = UiHelper.smallBtn(skin, "SKILLS & HYBRID", 0x38BDF8FF);
        TextButton tabPets = UiHelper.smallBtn(skin, "PETS & ENCHANT", 0xC084FCFF);
        TextButton tabShop = UiHelper.smallBtn(skin, "BLUE GEM SHOP", 0x4ADE80FF);
        gemHeader = UiHelper.label(skin, "", "small", 0x38BDF8FF);
        TextButton btnClose = UiHelper.smallBtn(skin, "CLOSE", 0xF87171FF);

        tabGear.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) { activeTab = Tab.GEAR; rebuild(); }
        });
        tabSkills.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) { activeTab = Tab.SKILLS; rebuild(); }
        });
        tabPets.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) { activeTab = Tab.PETS_ENCHANT; rebuild(); }
        });
        tabShop.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) { activeTab = Tab.SHOP; rebuild(); }
        });
        btnClose.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) { window.remove(); }
        });

        topTabs.add(tabGear).height(40f).padRight(6f);
        topTabs.add(tabSkills).height(40f).padRight(6f);
        topTabs.add(tabPets).height(40f).padRight(6f);
        topTabs.add(tabShop).height(40f).padRight(10f);
        topTabs.add(gemHeader).expandX().right().padRight(10f);
        topTabs.add(btnClose).size(90f, 40f);

        this.body = new Table();
        window.add(topTabs).growX().pad(6f).row();
        window.add(body).grow().pad(6f);
    }

    public void show(com.badlogic.gdx.scenes.scene2d.Stage stage, Tab startTab) {
        this.activeTab = startTab;
        rebuild();
        float w = Math.min(1160f, stage.getViewport().getWorldWidth() - 40f);
        float h = Math.min(650f, stage.getViewport().getWorldHeight() - 36f);
        window.setSize(w, h);
        window.setPosition(
            (stage.getViewport().getWorldWidth() - w) * 0.5f,
            (stage.getViewport().getWorldHeight() - h) * 0.5f
        );
        stage.addActor(window);
    }

    private void notifyRefresh() {
        game.saveProgress();
        if (onStatsChanged != null) onStatsChanged.run();
        rebuild();
    }

    private void rebuild() {
        SaveData s = game.save;
        gemHeader.setText("Blue Gems: " + s.blueGems + "   |   Power: " + s.getEquippedPower());
        body.clear();

        if (activeTab == Tab.GEAR) buildGearTab();
        else if (activeTab == Tab.SKILLS) buildSkillsAndHybridTab();
        else if (activeTab == Tab.PETS_ENCHANT) buildPetsAndEnchantTab();
        else buildShopTab();
    }

    private void buildGearTab() {
        Skin skin = game.ui.skin;
        SaveData s = game.save;
        CombatBalance.DerivedStats d = CombatBalance.computeStats(s);

        // Left: 8 Equipped Slots + Set Bonuses + Derived Stats
        Table left = new Table();
        left.setBackground(skin.getDrawable("panel-dark"));
        left.pad(8f);

        left.add(UiHelper.label(skin, "EQUIPPED (8 SLOTS) & SET BONUSES", "small", 0xFACC15FF)).left().colspan(2).padBottom(6f).row();

        Table eqList = new Table();
        for (GearSlot slot : GearSlot.values()) {
            GearItem item = s.equipped.get(slot);
            Table row = new Table();
            row.setBackground(skin.getDrawable("panel-frost"));
            row.pad(4f);

            TextureRegion iconReg = item != null
                ? game.hdAssets.getGearTexture(item)
                : game.sprites.slotIcons.get(slot);
            Image img = new Image(new TextureRegionDrawable(iconReg));
            row.add(img).size(28f, 28f).padRight(6f);

            if (item != null) {
                Table info = new Table();
                info.add(UiHelper.label(skin, "[" + slot.shortTag + "] " + item.getDisplayName(), "small", item.rarity.colorRgba)).left().row();
                String setTag = item.setBonus != SetBonus.NONE ? (" {" + item.setBonus.setName + "}") : "";
                info.add(UiHelper.label(skin, item.getStatsSummary() + setTag, "small", 0xCBD5E1FF)).left();
                row.add(info).expandX().left();

                if (item.upgradeLevel < 10) {
                    int cost = item.getUpgradeCostGems();
                    TextButton upBtn = UiHelper.smallBtn(skin, "+" + (item.upgradeLevel + 1) + " (" + cost + "G)", 0x38BDF8FF);
                    upBtn.addListener(new ClickListener() {
                        @Override public void clicked(InputEvent e, float x, float y) {
                            if (s.blueGems >= cost) {
                                s.blueGems -= cost;
                                item.upgradeLevel++;
                                game.audio.play(ProceduralAudio.Sfx.PARRY);
                                notifyRefresh();
                            }
                        }
                    });
                    row.add(upBtn).height(34f).padLeft(4f);
                }
            } else {
                row.add(UiHelper.label(skin, "[" + slot.displayName + "] Empty", "small", 0x64748BFF)).expandX().left();
            }
            eqList.add(row).growX().padBottom(4f).row();
        }

        // Active Set Bonuses
        StringBuilder setsText = new StringBuilder();
        for (Map.Entry<SetBonus, Integer> en : d.setCounts.entrySet()) {
            if (en.getValue() >= 2) {
                setsText.append(en.getKey().setName).append(" (").append(en.getValue()).append("pc): ")
                        .append(en.getKey().bonus2Desc);
                if (en.getValue() >= 3) setsText.append(" | ").append(en.getKey().bonus3Desc);
                setsText.append("\n");
            }
        }
        if (setsText.length() == 0) setsText.append("Equip 2+ matching Set items to trigger Set Bonuses.");
        Label setLbl = UiHelper.label(skin, setsText.toString().trim(), "small", 0x4ADE80FF);
        setLbl.setWrap(true);

        String statLine = String.format(
            "HP %d | MP %d | ATK %d | ICE %d | DEF %d | SPD %d | LEECH %.0f%% | REC %.1f/s | BLK %.0f%%",
            Math.round(d.maxHp), Math.round(d.maxMana), Math.round(d.attack), Math.round(d.magic),
            Math.round(d.defense), Math.round(d.moveSpeed), d.lifesteal * 100f, d.recovery, d.blockMitigation * 100f
        );
        Label statLbl = UiHelper.label(skin, statLine, "small", 0xE2E8F0FF);
        statLbl.setWrap(true);

        ScrollPane eqScroll = new ScrollPane(eqList, skin);
        left.add(eqScroll).grow().colspan(2).row();
        left.add(setLbl).growX().colspan(2).padTop(4f).row();
        left.add(statLbl).growX().colspan(2).padTop(4f);

        // Right: Inventory
        Table right = new Table();
        right.setBackground(skin.getDrawable("panel-dark"));
        right.pad(8f);
        right.add(UiHelper.label(skin, "BAG (" + s.inventory.size() + " ITEMS)", "small", 0x38BDF8FF)).left().padBottom(6f).row();

        Table invList = new Table();
        for (int i = 0; i < s.inventory.size(); i++) {
            final int idx = i;
            GearItem item = s.inventory.get(i);
            Table row = new Table();
            row.setBackground(skin.getDrawable("panel-frost"));
            row.pad(5f);

            Image img = new Image(new TextureRegionDrawable(game.hdAssets.getGearTexture(item)));
            row.add(img).size(26f, 26f).padRight(6f);

            Table info = new Table();
            info.add(UiHelper.label(skin, item.getDisplayName() + " [" + item.slot.shortTag + "]", "small", item.rarity.colorRgba)).left().row();
            info.add(UiHelper.label(skin, item.getStatsSummary()
                + (item.setBonus != SetBonus.NONE ? " {" + item.setBonus.setName + "}" : ""), "small", 0xCBD5E1FF)).left();
            row.add(info).expandX().left();

            TextButton eqBtn = UiHelper.smallBtn(skin, "EQUIP", 0x4ADE80FF);
            eqBtn.addListener(new ClickListener() {
                @Override public void clicked(InputEvent e, float x, float y) {
                    GearItem prev = s.equipped.put(item.slot, item);
                    s.inventory.remove(idx);
                    if (prev != null) s.inventory.add(prev);
                    game.audio.play(ProceduralAudio.Sfx.PICKUP_GEM);
                    notifyRefresh();
                }
            });

            int salGems = item.getSalvageGems();
            TextButton salBtn = UiHelper.smallBtn(skin, "+" + salGems + "G", 0x38BDF8FF);
            salBtn.addListener(new ClickListener() {
                @Override public void clicked(InputEvent e, float x, float y) {
                    s.blueGems += salGems;
                    s.inventory.remove(idx);
                    game.audio.play(ProceduralAudio.Sfx.PICKUP_GEM);
                    notifyRefresh();
                }
            });

            row.add(eqBtn).height(34f).padLeft(4f);
            row.add(salBtn).height(34f).padLeft(4f);
            invList.add(row).growX().padBottom(4f).row();
        }
        if (s.inventory.isEmpty()) {
            invList.add(UiHelper.label(skin, "Loot drops from Dungeons & Chests appear here.", "small", 0x94A3B8FF)).pad(20f);
        }
        ScrollPane invScroll = new ScrollPane(invList, skin);
        right.add(invScroll).grow();

        body.add(left).grow().uniformX().padRight(8f);
        body.add(right).grow().uniformX();
    }

    private void buildSkillsAndHybridTab() {
        Skin skin = game.ui.skin;
        SaveData s = game.save;
        RaceType race = s.selectedRace;

        // Left: 4 Active Skills + 3 Passives + Stat Allocator
        Table left = new Table();
        left.setBackground(skin.getDrawable("panel-dark"));
        left.pad(8f);

        left.add(UiHelper.label(
            skin,
            race.displayName + " Skill Tree (Skill Pts: " + s.unspentSkillPoints + " | Stat Pts: " + s.unspentStatPoints + ")",
            "small", 0xFACC15FF
        )).left().padBottom(6f).row();

        Table skList = new Table();
        RaceSkillDef.SkillInfo[] skills = RaceSkillDef.getSkills(race);
        for (int i = 0; i < skills.length; i++) {
            final int slot = i;
            RaceSkillDef.SkillInfo info = skills[i];
            int rank = s.skillRanks[slot];
            Table r = new Table();
            r.setBackground(skin.getDrawable("panel-frost"));
            r.pad(5f);
            Table tx = new Table();
            tx.add(UiHelper.label(skin, info.name + " [Rk " + rank + "/5] (" + info.element.label + ")", "small", info.element.colorRgba)).left().row();
            Label desc = UiHelper.label(skin, info.description, "small", 0xCBD5E1FF);
            desc.setWrap(true);
            tx.add(desc).growX().left();
            r.add(tx).growX().left();
            if (rank < 5) {
                TextButton up = UiHelper.smallBtn(skin, "UPGRADE", 0x38BDF8FF);
                up.addListener(new ClickListener() {
                    @Override public void clicked(InputEvent e, float x, float y) {
                        if (s.unspentSkillPoints > 0) {
                            s.unspentSkillPoints--;
                            s.skillRanks[slot]++;
                            game.audio.play(ProceduralAudio.Sfx.LEVEL_UP);
                            notifyRefresh();
                        }
                    }
                });
                r.add(up).height(34f).padLeft(6f);
            }
            skList.add(r).growX().padBottom(4f).row();
        }

        RaceSkillDef.PassiveInfo[] passives = RaceSkillDef.getPassives(race);
        for (int i = 0; i < passives.length; i++) {
            final int idx = 4 + i;
            int rank = s.skillRanks[idx];
            Table r = new Table();
            r.setBackground(skin.getDrawable("panel-dark"));
            r.pad(5f);
            Table tx = new Table();
            tx.add(UiHelper.label(skin, "Passive: " + passives[i].name + " [Rk " + rank + "/3]", "small", 0x4ADE80FF)).left().row();
            tx.add(UiHelper.label(skin, passives[i].description, "small", 0x94A3B8FF)).left();
            r.add(tx).growX().left();
            if (rank < 3) {
                TextButton up = UiHelper.smallBtn(skin, "+1", 0x4ADE80FF);
                up.addListener(new ClickListener() {
                    @Override public void clicked(InputEvent e, float x, float y) {
                        if (s.unspentSkillPoints > 0) {
                            s.unspentSkillPoints--;
                            s.skillRanks[idx]++;
                            game.audio.play(ProceduralAudio.Sfx.LEVEL_UP);
                            notifyRefresh();
                        }
                    }
                });
                r.add(up).height(34f).padLeft(6f);
            }
            skList.add(r).growX().padBottom(4f).row();
        }

        // Stat Allocator row
        Table statRow = new Table();
        addStatBtn(statRow, "ATK:" + s.statAtk, () -> s.statAtk++);
        addStatBtn(statRow, "ICE:" + s.statMag, () -> s.statMag++);
        addStatBtn(statRow, "DEF:" + s.statDef, () -> s.statDef++);
        addStatBtn(statRow, "SPD:" + s.statSpd, () -> s.statSpd++);
        addStatBtn(statRow, "LCH:" + s.statLeech, () -> s.statLeech++);
        addStatBtn(statRow, "REC:" + s.statRec, () -> s.statRec++);

        left.add(new ScrollPane(skList, skin)).grow().row();
        left.add(statRow).growX().padTop(6f);

        // Right: Hybrid Rune Fusion
        Table right = new Table();
        right.setBackground(skin.getDrawable("panel-dark"));
        right.pad(8f);
        String hybHeader = s.hybridRune != null
            ? "HYBRID: " + RaceType.getHybridTitle(s.selectedRace, s.hybridRune)
            : "HYBRID RUNE FUSION (SELECT SECONDARY RACE)";
        right.add(UiHelper.label(skin, hybHeader, "small", 0xC084FCFF)).left().padBottom(6f).row();

        Table hybList = new Table();
        for (RaceType candidate : RaceType.values()) {
            if (candidate == s.selectedRace) continue;
            Table r = new Table();
            r.setBackground(skin.getDrawable("panel-frost"));
            r.pad(6f);

            boolean unlocked = s.unlockedHybridRunes.contains(candidate);
            boolean active = s.hybridRune == candidate;

            Table tx = new Table();
            tx.add(UiHelper.label(
                skin,
                candidate.displayName + " Rune -> " + RaceType.getHybridTitle(s.selectedRace, candidate),
                "small", active ? 0xFACC15FF : candidate.colorRgba
            )).left().row();
            Label perk = UiHelper.label(skin, RaceType.getHybridPerkDescription(s.selectedRace, candidate), "small", 0xCBD5E1FF);
            perk.setWrap(true);
            tx.add(perk).growX().left();
            r.add(tx).growX().left();

            if (active) {
                r.add(UiHelper.label(skin, "FUSED", "small", 0x4ADE80FF)).padLeft(6f);
            } else if (unlocked) {
                TextButton fuse = UiHelper.smallBtn(skin, "FUSE", 0xC084FCFF);
                fuse.addListener(new ClickListener() {
                    @Override public void clicked(InputEvent e, float x, float y) {
                        s.hybridRune = candidate;
                        game.audio.play(ProceduralAudio.Sfx.LEVEL_UP);
                        notifyRefresh();
                    }
                });
                r.add(fuse).height(34f).padLeft(6f);
            } else {
                TextButton unlock = UiHelper.smallBtn(skin, "140 GEMS", 0x38BDF8FF);
                unlock.addListener(new ClickListener() {
                    @Override public void clicked(InputEvent e, float x, float y) {
                        if (s.blueGems >= 140) {
                            s.blueGems -= 140;
                            s.unlockedHybridRunes.add(candidate);
                            s.hybridRune = candidate;
                            game.audio.play(ProceduralAudio.Sfx.LEVEL_UP);
                            notifyRefresh();
                        }
                    }
                });
                r.add(unlock).height(34f).padLeft(6f);
            }
            hybList.add(r).growX().padBottom(5f).row();
        }
        right.add(new ScrollPane(hybList, skin)).grow();

        body.add(left).grow().uniformX().padRight(8f);
        body.add(right).grow().uniformX();
    }

    private void addStatBtn(Table parent, String text, Runnable inc) {
        TextButton b = UiHelper.smallBtn(game.ui.skin, text + " +", 0xF59E0BFF);
        b.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                if (game.save.unspentStatPoints > 0) {
                    game.save.unspentStatPoints--;
                    inc.run();
                    game.audio.play(ProceduralAudio.Sfx.PICKUP_GEM);
                    notifyRefresh();
                }
            }
        });
        parent.add(b).expandX().fillX().height(36f).pad(2f);
    }

    private void buildShopTab() {
        Skin skin = game.ui.skin;
        SaveData s = game.save;

        Table shop = new Table();
        shop.setBackground(skin.getDrawable("panel-dark"));
        shop.pad(14f);

        shop.add(UiHelper.label(skin, "BLUE GEM FORGE & MYSTERY CHESTS (ZERO GUNS — PURE MELEE, FIRE & ICE)", "small", 0x38BDF8FF))
            .colspan(2).left().padBottom(12f).row();

        addShopRow(shop, "Frostforged Rare Chest", "Guaranteed Rare+ Weapon, Shield, Armor, Trinket, or Gear.", 60, () -> {
            GearItem drop = GearGenerator.generateLoot(rng, Math.max(1, s.heroLevel), Rarity.RARE);
            s.inventory.add(drop);
        });
        addShopRow(shop, "Glacial-Ember Epic Chest", "Guaranteed Epic+ gear with high Set Bonus chance.", 140, () -> {
            GearItem drop = GearGenerator.generateLoot(rng, Math.max(3, s.heroLevel + 1), Rarity.EPIC);
            s.inventory.add(drop);
        });
        addShopRow(shop, "Sovereign Legendary Relic", "Guaranteed Legendary or Mythic endgame piece!", 280, () -> {
            GearItem drop = GearGenerator.generateLoot(rng, Math.max(6, s.heroLevel + 3), Rarity.LEGENDARY);
            s.inventory.add(drop);
        });
        addShopRow(shop, "Scroll of Rebirth (Respec)", "Refunds all allocated Stat & Skill points immediately.", 50, () -> {
            int refundedStats = s.statAtk + s.statMag + s.statDef + s.statSpd + s.statLeech + s.statRec;
            s.unspentStatPoints += refundedStats;
            s.statAtk = s.statMag = s.statDef = s.statSpd = s.statLeech = s.statRec = 0;
            int refundedSk = 0;
            for (int i = 0; i < 4; i++) { refundedSk += (s.skillRanks[i] - 1); s.skillRanks[i] = 1; }
            for (int i = 4; i < 7; i++) { refundedSk += s.skillRanks[i]; s.skillRanks[i] = 0; }
            s.unspentSkillPoints += refundedSk;
        });

        body.add(shop).grow();
    }

    private void buildPetsAndEnchantTab() {
        Skin skin = game.ui.skin;
        SaveData s = game.save;

        Table left = new Table();
        left.setBackground(skin.getDrawable("panel-dark"));
        left.pad(8f);
        left.add(UiHelper.label(skin, "COMPANION PETS (6 UHD SPIRITS)", "small", 0xFACC15FF)).left().padBottom(6f).row();

        Table petList = new Table();
        for (PetType pt : PetType.values()) {
            Table row = new Table();
            row.setBackground(skin.getDrawable("panel-frost"));
            row.pad(5f);

            Image img = new Image(new TextureRegionDrawable(game.hdAssets.getPetPortrait(pt)));
            row.add(img).size(44f, 44f).padRight(8f);

            Table info = new Table();
            info.add(UiHelper.label(skin, pt.displayName, "small", pt.colorRgba)).left().row();
            Label desc = UiHelper.label(skin, pt.description, "small", 0xCBD5E1FF);
            desc.setWrap(true);
            info.add(desc).growX().left();
            row.add(info).growX().left();

            boolean owned = s.unlockedPets.contains(pt);
            boolean eq = s.equippedPet == pt;
            if (eq) {
                row.add(UiHelper.label(skin, "ACTIVE", "small", 0x4ADE80FF)).padLeft(6f);
            } else if (owned) {
                TextButton btn = UiHelper.smallBtn(skin, "EQUIP", 0x4ADE80FF);
                btn.addListener(new ClickListener() {
                    @Override public void clicked(InputEvent e, float x, float y) {
                        s.equippedPet = pt;
                        game.audio.play(ProceduralAudio.Sfx.PICKUP_GEM);
                        notifyRefresh();
                    }
                });
                row.add(btn).height(34f).padLeft(6f);
            } else {
                TextButton buy = UiHelper.smallBtn(skin, pt.gemCost + "G", 0x38BDF8FF);
                buy.addListener(new ClickListener() {
                    @Override public void clicked(InputEvent e, float x, float y) {
                        if (s.blueGems >= pt.gemCost) {
                            s.blueGems -= pt.gemCost;
                            s.unlockedPets.add(pt);
                            s.equippedPet = pt;
                            game.audio.play(ProceduralAudio.Sfx.LEVEL_UP);
                            notifyRefresh();
                        }
                    }
                });
                row.add(buy).height(34f).padLeft(6f);
            }
            petList.add(row).growX().padBottom(4f).row();
        }
        left.add(new ScrollPane(petList, skin)).grow();

        Table right = new Table();
        right.setBackground(skin.getDrawable("panel-dark"));
        right.pad(8f);
        right.add(UiHelper.label(skin, "BLACKSMITH ENCHANTING & RECORDS", "small", 0xC084FCFF)).left().padBottom(6f).row();

        GearItem wpn = s.equipped.get(GearSlot.WEAPON);
        GearItem shd = s.equipped.get(GearSlot.SHIELD);
        Table enchBox = new Table();
        enchBox.setBackground(skin.getDrawable("panel-frost"));
        enchBox.pad(8f);
        enchBox.add(UiHelper.label(
            skin,
            "Active Weapon: " + (wpn != null ? wpn.getDisplayName() : "None"),
            "small", 0xFACC15FF
        )).left().colspan(2).row();
        enchBox.add(UiHelper.label(
            skin,
            "Active Shield: " + (shd != null ? shd.getDisplayName() : "None"),
            "small", 0x93C5FDFF
        )).left().colspan(2).padBottom(8f).row();

        for (EnchantType et : EnchantType.values()) {
            if (et == EnchantType.NONE) continue;
            Table erow = new Table();
            erow.add(UiHelper.label(skin, et.title + ": " + et.description, "small", et.colorRgba)).expandX().left();
            TextButton applyWpn = UiHelper.smallBtn(skin, "WPN 45G", et.colorRgba);
            applyWpn.addListener(new ClickListener() {
                @Override public void clicked(InputEvent e, float x, float y) {
                    if (wpn != null && s.blueGems >= 45) {
                        s.blueGems -= 45;
                        wpn.enchant = et;
                        game.audio.play(ProceduralAudio.Sfx.PARRY);
                        notifyRefresh();
                    }
                }
            });
            TextButton applyShd = UiHelper.smallBtn(skin, "SHD 45G", et.colorRgba);
            applyShd.addListener(new ClickListener() {
                @Override public void clicked(InputEvent e, float x, float y) {
                    if (shd != null && s.blueGems >= 45) {
                        s.blueGems -= 45;
                        shd.enchant = et;
                        game.audio.play(ProceduralAudio.Sfx.PARRY);
                        notifyRefresh();
                    }
                }
            });
            erow.add(applyWpn).height(34f).padLeft(4f);
            erow.add(applyShd).height(34f).padLeft(4f);
            enchBox.add(erow).growX().colspan(2).padBottom(4f).row();
        }

        int bossDefeated = Integer.bitCount(s.defeatedBossMask);
        Label records = UiHelper.label(
            skin,
            "Bestiary Bosses Slain: " + bossDefeated + "/12  |  Boss Rush Best: " + s.bossRushBestWave
            + "  |  Endless Best Wave: " + s.endlessBestWave + "\nTotal Kills: " + s.totalKills
            + "  |  PvP Wins: " + s.pvpWins,
            "small", 0xE2E8F0FF
        );
        records.setWrap(true);

        right.add(new ScrollPane(enchBox, skin)).grow().row();
        right.add(records).growX().padTop(8f);

        body.add(left).grow().uniformX().padRight(8f);
        body.add(right).grow().uniformX();
    }

    private void addShopRow(Table parent, String title, String desc, int cost, Runnable onBuy) {
        Skin skin = game.ui.skin;
        Table row = new Table();
        row.setBackground(skin.getDrawable("panel-frost"));
        row.pad(10f);

        Table tx = new Table();
        tx.add(UiHelper.label(skin, title, "default", 0xFACC15FF)).left().row();
        tx.add(UiHelper.label(skin, desc, "small", 0xCBD5E1FF)).left();
        row.add(tx).expandX().left();

        TextButton buy = UiHelper.coloredBtn(skin, "BUY " + cost + " GEMS", 0x38BDF8FF);
        buy.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                if (game.save.blueGems >= cost) {
                    game.save.blueGems -= cost;
                    onBuy.run();
                    game.audio.play(ProceduralAudio.Sfx.LEVEL_UP);
                    notifyRefresh();
                }
            }
        });
        row.add(buy).size(190f, 48f).padLeft(10f);
        parent.add(row).growX().padBottom(8f).row();
    }
}
