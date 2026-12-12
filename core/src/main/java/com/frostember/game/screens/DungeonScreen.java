package com.frostember.game.screens;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.*;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.frostember.game.FrostEmberGame;
import com.frostember.game.assets.ProceduralAudio;
import com.frostember.game.data.StoryCampaignData;
import com.frostember.game.entities.CombatFxHelper;
import com.frostember.game.entities.GameEntities;
import com.frostember.game.entities.HeroController;
import com.frostember.game.graphics3d.EnemyBoss3DRig;
import com.frostember.game.graphics3d.Hero3DRig;
import com.frostember.game.graphics3d.World3DRenderer;
import com.frostember.game.ui.HeroInspectModal;
import com.frostember.game.ui.UiHelper;
import com.frostember.game.ui.VirtualControlsHud;
import com.frostember.game.world.DungeonMap;
import com.frostember.shared.model.*;
import com.frostember.shared.net.Protocol;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * v2.0 UHD Dungeon Screen supporting:
 * - 12-Level Story Campaign across 4 biomes with 12 unique UHD Bosses
 * - Boss Rush Mode (all 12 Story Bosses back-to-back)
 * - Endless Abyss Survival Mode (infinite scaling waves)
 */
public class DungeonScreen extends ScreenAdapter {
    public enum GameMode { STORY, BOSS_RUSH, ENDLESS_ABYSS }

    private static final float TILE = Protocol.TILE_SIZE;

    private final FrostEmberGame game;
    private final GameMode mode;
    private final StoryCampaignData.LevelConfig levelCfg;
    private final DungeonMap map;
    private final World3DRenderer world3d;
    private final Hero3DRig heroRig;
    private final Map<GameEntities.EnemyEntity, EnemyBoss3DRig> enemyRigs = new HashMap<>();
    private final Vector2 tmpProj = new Vector2();
    private final Vector2 moveWorld = new Vector2();
    private final HeroController hero;
    private final CombatFxHelper fx;
    private final VirtualControlsHud hud;
    private final HeroInspectModal inspectModal;
    private final Random rng = new Random();

    private final List<GameEntities.EnemyEntity> enemies = new ArrayList<>();
    private final List<GameEntities.FloorLootEntity> floorLoot = new ArrayList<>();
    private final List<GameEntities.ShrineEntity> shrines = new ArrayList<>();

    private DungeonMap.Room activeCombatRoom = null;
    private GameEntities.EnemyEntity activeBoss = null;
    private GameEntities.ShrineEntity nearInteractable = null;

    private int rushOrEndlessWave = 1;
    private float nextWaveDelay = 0f;
    private int currentBossId = 1;
    private float bossBannerTimer = 0f;

    private boolean stageEnded = false;
    private boolean paused = false;
    private boolean screenDisposed = false;
    private float animTime = 0f;
    private float portalWarmupTimer = 0f;
    private int gemsEarnedThisRun = 0;
    private int killsThisRun = 0;

    public DungeonScreen(FrostEmberGame game, int levelNumber) {
        this(game, levelNumber, GameMode.STORY);
    }

    public DungeonScreen(FrostEmberGame game, int levelNumber, GameMode mode) {
        this.game = game;
        this.mode = mode;
        this.currentBossId = levelNumber;
        this.levelCfg = StoryCampaignData.getLevel(levelNumber);
        this.map = new DungeonMap(mode == GameMode.STORY ? levelNumber : 1, System.nanoTime());
        this.world3d = new World3DRenderer(game.assets3d);
        int bIdx = levelCfg.biome.ordinal();
        this.world3d.setBiomeAtmosphere(bIdx);
        this.world3d.buildMapChunks(map.width, map.height, bIdx, (tx, ty) -> {
            int t = map.tiles[ty][tx];
            if (t == DungeonMap.VOID) return 0;
            if (t == DungeonMap.WALL) return 2;
            if (t == DungeonMap.PILLAR) return 3;
            if (t == DungeonMap.ICE_PATCH) return 4;
            if (t == DungeonMap.HAZARD_SPIKE) return 5;
            return 1;
        });
        this.heroRig = new Hero3DRig(game.assets3d);
        this.hero = new HeroController(game.save);
        this.hero.x = map.startRoom.centerWorldX();
        this.hero.y = map.startRoom.centerWorldY();
        this.fx = new CombatFxHelper(game);
        this.inspectModal = new HeroInspectModal(game, () -> hero.recomputeFromSave(game.save, false));

        if (mode == GameMode.STORY) {
            populateShrinesAndChests();
        } else {
            // In Boss Rush / Endless Abyss, fight inside a big open Boss room arena directly!
            this.hero.x = map.bossRoom.centerWorldX();
            this.hero.y = map.bossRoom.centerWorldY() - 120f;
            this.activeCombatRoom = map.bossRoom;
            map.bossRoom.entered = true;
            shrines.add(new GameEntities.ShrineEntity(
                GameEntities.ShrineEntity.Kind.HEAL_FOUNTAIN,
                map.bossRoom.centerWorldX() - 180f, map.bossRoom.centerWorldY()
            ));
            spawnArenaModeWave();
        }

        this.hud = new VirtualControlsHud(game, new VirtualControlsHud.ActionCallback() {
            @Override public void onSkillPressed(int slot) {
                if (!paused && !stageEnded && hero.canCastSkill(slot, game.save)) {
                    fx.performHeroSkill(slot, hero, game.save, enemies, DungeonScreen.this::onHeroHitEnemy);
                }
            }
            @Override public void onUltimatePressed() {
                if (!paused && !stageEnded && hero.canUseUltimate()) {
                    fx.performHeroUltimate(hero, game.save, enemies, DungeonScreen.this::onHeroHitEnemy);
                }
            }
            @Override public void onDashPressed() {
                if (!paused && !stageEnded) {
                    world3d.transformJoystickToWorld(hud.moveX, hud.moveY, moveWorld);
                    float dx = moveWorld.len2() > 0.01f ? moveWorld.x : (float) Math.cos(hero.aimAngle);
                    float dy = moveWorld.len2() > 0.01f ? moveWorld.y : (float) Math.sin(hero.aimAngle);
                    if (hero.tryDash(dx, dy, game.save)) {
                        hero.triggerAction(HeroController.ActionAnimKind.DASH_BLITZ, 0.24f);
                        fx.spawnDashAfterimage(hero, 0.30f);
                        game.audio.play(ProceduralAudio.Sfx.DASH);
                        fx.spawnHdVfx(29, hero.x, hero.y, 110f, 0f, 0.25f, 0x38BDF8FF);
                    }
                }
            }
            @Override public void onInteractPressed() {
                interactWithNearby();
            }
            @Override public void onOpenBag() {
                if (mode == GameMode.STORY && activeCombatRoom == null) inspectModal.show(hud.stage, HeroInspectModal.Tab.GEAR);
                else fx.addFloatingText("Clear current wave first!", hero.x, hero.y + 34f, 0xF59E0BFF, 1.1f);
            }
            @Override public void onOpenSkills() {
                if (mode == GameMode.STORY && activeCombatRoom == null) inspectModal.show(hud.stage, HeroInspectModal.Tab.SKILLS);
                else fx.addFloatingText("Clear current wave first!", hero.x, hero.y + 34f, 0xF59E0BFF, 1.1f);
            }
            @Override public void onPauseOrMenu() {
                showPauseModal();
            }
        });

        updateStageHeader();
        map.revealAroundWorld(hero.x, hero.y, 11);
    }

    private void updateStageHeader() {
        if (mode == GameMode.BOSS_RUSH) {
            StoryCampaignData.LevelConfig bcfg = StoryCampaignData.getLevel(rushOrEndlessWave);
            hud.setStageInfo("BOSS RUSH  |  Boss " + rushOrEndlessWave + "/12: " + bcfg.bossName);
        } else if (mode == GameMode.ENDLESS_ABYSS) {
            hud.setStageInfo("ENDLESS ABYSS  |  Wave " + rushOrEndlessWave + "  |  Slain: " + killsThisRun);
        } else {
            hud.setStageInfo(levelCfg.title + "  |  Boss: " + levelCfg.bossName);
        }
    }

    private void spawnArenaModeWave() {
        if (mode == GameMode.BOSS_RUSH) {
            StoryCampaignData.LevelConfig bcfg = StoryCampaignData.getLevel(rushOrEndlessWave);
            currentBossId = rushOrEndlessWave;
            game.audio.play(ProceduralAudio.Sfx.BOSS_ROAR);
            game.hdAssets.playMusic("bgm_boss");
            GameEntities.EnemyEntity boss = new GameEntities.EnemyEntity(
                GameEntities.EnemyKind.BOSS, bcfg.bossName,
                map.bossRoom.centerWorldX(), map.bossRoom.centerWorldY() + 90f,
                bcfg.difficultyScale * 0.92f, true
            );
            enemies.add(boss);
            activeBoss = boss;
            bossBannerTimer = 3.0f;
            updateStageHeader();
        } else {
            float scale = 1.0f + (rushOrEndlessWave - 1) * 0.35f;
            int count = 4 + Math.min(10, rushOrEndlessWave);
            for (int i = 0; i < count; i++) {
                float ex = map.bossRoom.centerWorldX() + (rng.nextFloat() - 0.5f) * 320f;
                float ey = map.bossRoom.centerWorldY() + (rng.nextFloat() - 0.5f) * 240f;
                GameEntities.EnemyKind kind = GameEntities.EnemyKind.values()[rng.nextInt(4)];
                enemies.add(new GameEntities.EnemyEntity(kind, "Abyssal " + kind.name(), ex, ey, scale, false));
            }
            if (rushOrEndlessWave % 3 == 0) {
                currentBossId = 1 + ((rushOrEndlessWave / 3 - 1) % 12);
                StoryCampaignData.LevelConfig bcfg = StoryCampaignData.getLevel(currentBossId);
                GameEntities.EnemyEntity boss = new GameEntities.EnemyEntity(
                    GameEntities.EnemyKind.BOSS, bcfg.bossName,
                    map.bossRoom.centerWorldX(), map.bossRoom.centerWorldY() + 100f,
                    scale * 1.15f, true
                );
                enemies.add(boss);
                activeBoss = boss;
                bossBannerTimer = 2.6f;
                game.hdAssets.playMusic("bgm_boss");
            }
            updateStageHeader();
        }
    }

    private void populateShrinesAndChests() {
        for (DungeonMap.Room r : map.rooms) {
            if (r.type == DungeonMap.RoomType.SHRINE) {
                shrines.add(new GameEntities.ShrineEntity(
                    rng.nextBoolean() ? GameEntities.ShrineEntity.Kind.HEAL_FOUNTAIN : GameEntities.ShrineEntity.Kind.FROST_SHRINE,
                    r.centerWorldX(), r.centerWorldY()
                ));
            } else if (r.type == DungeonMap.RoomType.TREASURE) {
                shrines.add(new GameEntities.ShrineEntity(
                    GameEntities.ShrineEntity.Kind.TREASURE_CHEST,
                    r.centerWorldX(), r.centerWorldY()
                ));
            }
        }
    }

    private void interactWithNearby() {
        if (nearInteractable == null || nearInteractable.used) return;
        nearInteractable.used = true;
        if (nearInteractable.kind == GameEntities.ShrineEntity.Kind.HEAL_FOUNTAIN) {
            hero.hp = hero.maxHp;
            hero.mana = hero.maxMana;
            game.audio.play(ProceduralAudio.Sfx.LEVEL_UP);
            fx.addFloatingText("FULL RECOVERY!", hero.x, hero.y + 30f, 0x4ADE80FF, 1.3f);
        } else if (nearInteractable.kind == GameEntities.ShrineEntity.Kind.FROST_SHRINE) {
            hero.rageBuffTimer = 14f;
            hero.hyperBuffTimer = 14f;
            game.audio.play(ProceduralAudio.Sfx.PARRY);
            fx.addFloatingText("SHRINE BLESSING!", hero.x, hero.y + 30f, 0x38BDF8FF, 1.3f);
        } else if (nearInteractable.kind == GameEntities.ShrineEntity.Kind.TREASURE_CHEST) {
            game.audio.play(ProceduralAudio.Sfx.PICKUP_GEM);
            int gems = 22 + levelCfg.levelNumber * 6;
            floorLoot.add(GameEntities.FloorLootEntity.gems(nearInteractable.x - 20f, nearInteractable.y - 16f, gems));
            GearItem gear = GearGenerator.generateLoot(rng, Math.max(1, levelCfg.levelNumber), levelCfg.guaranteedMinDrop);
            floorLoot.add(GameEntities.FloorLootEntity.gear(-1, nearInteractable.x + 22f, nearInteractable.y - 16f, gear));
        } else if (nearInteractable.kind == GameEntities.ShrineEntity.Kind.EXIT_PORTAL) {
            completeStoryLevelAndTeleport();
        }
    }

    private void spawnRoomWave(DungeonMap.Room r) {
        r.waveSpawned = true;
        if (r.type == DungeonMap.RoomType.BOSS) {
            currentBossId = levelCfg.levelNumber;
            game.audio.play(ProceduralAudio.Sfx.BOSS_ROAR);
            game.hdAssets.playMusic("bgm_boss");
            GameEntities.EnemyEntity boss = new GameEntities.EnemyEntity(
                GameEntities.EnemyKind.BOSS, levelCfg.bossName,
                r.centerWorldX(), r.centerWorldY(), levelCfg.difficultyScale, true
            );
            enemies.add(boss);
            activeBoss = boss;
            bossBannerTimer = 3.2f;
            fx.addFloatingText("BOSS: " + levelCfg.bossName.toUpperCase() + "!", boss.x, boss.y + 52f, 0xFB7185FF, 1.4f);
            return;
        }

        int count = 4 + levelCfg.levelNumber / 2 + r.waveIndex * 2;
        for (int i = 0; i < count; i++) {
            float ex = (r.tx + 2 + rng.nextFloat() * (r.tw - 4)) * TILE;
            float ey = (r.ty + 2 + rng.nextFloat() * (r.th - 4)) * TILE;
            if (map.isSolidWorld(ex, ey)) {
                ex = r.centerWorldX();
                ey = r.centerWorldY();
            }
            GameEntities.EnemyKind kind = GameEntities.EnemyKind.values()[rng.nextInt(4)];
            String ename = kind == GameEntities.EnemyKind.ICE_CULTIST ? "Cryo Cultist"
                : (kind == GameEntities.EnemyKind.EMBER_KNIGHT ? "Ember Knight"
                : (kind == GameEntities.EnemyKind.CRIMSON_BAT ? "Crimson Bat" : "Frost Slime"));
            enemies.add(new GameEntities.EnemyEntity(kind, ename, ex, ey, levelCfg.difficultyScale, false));
        }
    }

    private void onHeroHitEnemy(
        GameEntities.EnemyEntity en, float rawDmg, ElementType el,
        boolean crit, boolean applyChill, boolean applyFreeze,
        float knockAngle, float knockForce
    ) {
        if (!en.alive) return;
        float dmg = rawDmg;
        if (en.chillTimer > 0f && el == ElementType.ICE_MAGIC && game.save.selectedRace == RaceType.MAGE) {
            dmg *= 1.18f;
        }
        en.hp -= dmg;
        en.hitFlashTimer = 0.14f;
        en.knockVx += (float) Math.cos(knockAngle) * knockForce;
        en.knockVy += (float) Math.sin(knockAngle) * knockForce;
        hero.addAwakening(3.5f);

        if (el == ElementType.ICE_MAGIC || applyChill) {
            float chillDur = hero.stats.hasSet2(SetBonus.GLACIAL_MONARCH) ? 3.8f : 2.6f;
            en.chillTimer = Math.max(en.chillTimer, chillDur);
            if (applyFreeze && en.freezeImmunityTimer <= 0f) {
                en.freezeTimer = en.kind == GameEntities.EnemyKind.BOSS ? 0.9f : 1.8f;
                en.freezeImmunityTimer = 4.2f;
                fx.addFloatingText("FROZEN!", en.x, en.y + 36f, 0x5CE1FFFF, 1.15f);
            }
        }
        if (el == ElementType.FIRE_MELEE) {
            float burnMult = hero.stats.hasSet2(SetBonus.EMBERFORGED_VANGUARD) ? 0.35f : 0.22f;
            en.burnTimer = 3.0f;
            en.burnDps = Math.max(4f, dmg * burnMult);
        }

        float ls = hero.getEffectiveLifesteal();
        if (ls > 0f) {
            hero.healWithOverhealShield(Math.min(hero.maxHp * 0.12f, dmg * ls));
        }
        if (game.save.selectedRace == RaceType.WARRIOR) {
            hero.rageStacks = Math.min(5f, hero.rageStacks + 1f);
        }

        if (crit && el == ElementType.ICE_MAGIC && hero.stats.hasSet3(SetBonus.GLACIAL_MONARCH)) {
            for (int i = 0; i < 3; i++) {
                float a = knockAngle + (i - 1) * 0.45f;
                fx.projectiles.add(new GameEntities.ProjectileEntity(
                    en.x, en.y, (float) Math.cos(a) * 320f, (float) Math.sin(a) * 320f,
                    0.5f, 10f, dmg * 0.35f, ElementType.ICE_MAGIC, true, false, false, false, false
                ));
            }
        }

        hero.comboCount++;
        hero.comboResetTimer = 3.2f;
        if (crit) fx.addShake(3.5f, 0.12f);

        fx.addFloatingText(
            String.valueOf(Math.round(dmg)) + (crit ? "!" : ""),
            en.x + (rng.nextFloat() - 0.5f) * 14f,
            en.y + 26f,
            crit ? 0xFACC15FF : el.colorRgba,
            crit ? 1.28f : 1.0f
        );
        game.audio.play(ProceduralAudio.Sfx.HIT, crit ? 1.2f : 1.0f);

        if (en.hp <= 0f) {
            handleEnemyKilled(en);
        }
    }

    private void handleEnemyKilled(GameEntities.EnemyEntity en) {
        if (!en.alive) return;
        en.alive = false;
        killsThisRun++;
        game.save.totalKills++;
        hero.addAwakening(en.kind == GameEntities.EnemyKind.BOSS ? 45f : 10f);
        fx.spawnHdVfx(en.kind == GameEntities.EnemyKind.BOSS ? 26 : 22, en.x, en.y, en.kind == GameEntities.EnemyKind.BOSS ? 190f : 96f, 0f, 0.36f, 0x38BDF8FF);
        fx.spawnShards3D(en.x, en.y, 1.2f, en.kind == GameEntities.EnemyKind.BOSS ? 24 : 8, 220f, 0x4FE8FFFF, 0.6f);
        if (en.kind == GameEntities.EnemyKind.BOSS) {
            fx.spawnVfx3D(GameEntities.Vfx3DEffect.Kind.DOME_BURST, en.x, en.y, 0.1f, 0f, 0f, 1.0f, 4.4f, 0.65f, 240f, 0xFACC15FF, false);
        }

        if (en.burnTimer > 0f && hero.stats.hasSet3(SetBonus.EMBERFORGED_VANGUARD)) {
            fx.spawnHdVfx(25, en.x, en.y, 170f, 0f, 0.36f, 0xFF7030FF);
            for (GameEntities.EnemyEntity other : enemies) {
                if (other.alive && Math.hypot(other.x - en.x, other.y - en.y) <= 110f) {
                    other.hp -= hero.getEffectiveAttack() * 1.1f;
                    if (other.hp <= 0f) other.alive = false;
                }
            }
        }

        boolean lvlUp = game.save.addXp(en.kind == GameEntities.EnemyKind.BOSS ? levelCfg.xpReward : 22 + rushOrEndlessWave * 8);
        if (lvlUp) {
            hero.recomputeFromSave(game.save, true);
            game.audio.play(ProceduralAudio.Sfx.LEVEL_UP);
            fx.addFloatingText("LEVEL UP!", hero.x, hero.y + 42f, 0xFACC15FF, 1.5f);
        }

        int gemDrop = en.kind == GameEntities.EnemyKind.BOSS
            ? (mode == GameMode.STORY ? levelCfg.blueGemReward : 45 + rushOrEndlessWave * 15)
            : (3 + rng.nextInt(5) + (hero.comboCount >= 5 ? 3 : 0));
        floorLoot.add(GameEntities.FloorLootEntity.gems(en.x, en.y, gemDrop));

        if (en.kind == GameEntities.EnemyKind.BOSS || rng.nextFloat() < 0.38f) {
            Rarity minR = en.kind == GameEntities.EnemyKind.BOSS ? Rarity.RARE : Rarity.COMMON;
            int itemLvl = mode == GameMode.STORY ? levelCfg.levelNumber : Math.max(1, rushOrEndlessWave + 2);
            GearItem gi = GearGenerator.generateLoot(rng, itemLvl, minR);
            floorLoot.add(GameEntities.FloorLootEntity.gear(-1, en.x + 18f, en.y, gi));
        }

        if (en == activeBoss) {
            activeBoss = null;
            game.save.defeatedBossMask |= (1 << (Math.max(1, currentBossId) - 1));
            if (mode == GameMode.STORY) {
                float px = map.bossRoom.centerWorldX();
                float py = map.bossRoom.centerWorldY();
                if (Math.hypot(hero.x - px, hero.y - py) < 70f) {
                    float altY = py + 115f;
                    if (!map.isSolidWorld(px, altY)) py = altY;
                }
                portalWarmupTimer = 1.5f;
                shrines.add(new GameEntities.ShrineEntity(
                    GameEntities.ShrineEntity.Kind.EXIT_PORTAL, px, py
                ));
                fx.spawnVfx3D(GameEntities.Vfx3DEffect.Kind.ICE_ERUPTION, px, py, 0.05f, 0f, 0f, 1.0f, 2.8f, 0.70f, 200f, 0x4FE8FFFF, false);
                fx.addFloatingText("PORTAL TO LEVEL " + Math.min(12, levelCfg.levelNumber + 1) + " OPEN!", px, py + 44f, 0x4ADE80FF, 1.45f);
            }
        }
    }

    @Override
    public void show() {
        Gdx.input.setInputProcessor(hud.stage);
        playBiomeMusic();
    }

    private void playBiomeMusic() {
        if (activeBoss != null) {
            game.hdAssets.playMusic("bgm_boss");
            return;
        }
        switch (levelCfg.biome) {
            case SUNKEN_VAULT: game.hdAssets.playMusic("bgm_vault"); break;
            case CRIMSON_CRYPT: game.hdAssets.playMusic("bgm_crypt"); break;
            case EMBER_CITADEL: game.hdAssets.playMusic("bgm_ember"); break;
            case FROST_RUINS: default: game.hdAssets.playMusic("bgm_frost"); break;
        }
    }

    @Override
    public void render(float dt) {
        if (screenDisposed) return;
        animTime += dt;
        if (bossBannerTimer > 0f) bossBannerTimer -= dt;
        if (!paused && !stageEnded) {
            if (hero.hitStopTimer > 0f) {
                hero.hitStopTimer -= dt;
                hud.update(dt, hero, game.save);
            } else {
                tickGameplay(dt);
            }
        } else {
            hud.stage.act(dt);
        }
        if (screenDisposed) return;

        Color clr = world3d.getClearColor();
        Gdx.gl.glViewport(0, 0, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
        Gdx.gl.glClearColor(clr.r, clr.g, clr.b, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);

        renderWorld();
        hud.render();
        renderMinimapAndBossBanner();
    }

    private void tickGameplay(float dt) {
        hud.update(dt, hero, game.save);
        if (hud.resetCamRequested) {
            hud.resetCamRequested = false;
            world3d.camYawDeg = 0f;
            game.save.cameraPitchDeg = 28f;
        }
        world3d.camYawDeg += hud.camDeltaYawDeg;
        hud.camDeltaYawDeg = 0f;
        game.save.cameraPitchDeg = Math.max(14f, Math.min(68f, game.save.cameraPitchDeg + hud.camDeltaPitchDeg));
        hud.camDeltaPitchDeg = 0f;
        if (portalWarmupTimer > 0f) portalWarmupTimer -= dt;

        hero.updateTimers(dt);
        fx.updatePetCompanion(dt, hero, game.save, enemies, this::onHeroHitEnemy);

        if (hero.stats.hasSet3(SetBonus.SERAPHIC_GALE)) {
            hero.seraphPulseTimer += dt;
            if (hero.seraphPulseTimer >= 4.0f) {
                hero.seraphPulseTimer = 0f;
                hero.healWithOverhealShield(hero.maxHp * 0.06f);
                fx.spawnHdVfx(18, hero.x, hero.y, 170f, 0f, 0.38f, 0xFDE047FF);
                for (GameEntities.EnemyEntity e : enemies) {
                    if (e.alive && Math.hypot(e.x - hero.x, e.y - hero.y) < 140f) {
                        e.chillTimer = 2.0f;
                    }
                }
            }
        }

        world3d.transformJoystickToWorld(hud.moveX, hud.moveY, moveWorld);
        float spd = hero.dashTimer > 0f ? hero.getEffectiveMoveSpeed() * 2.85f : hero.getEffectiveMoveSpeed();
        float vx = hero.dashTimer > 0f ? hero.dashDirX * spd : moveWorld.x * spd;
        float vy = hero.dashTimer > 0f ? hero.dashDirY * spd : moveWorld.y * spd;
        float nx = hero.x + vx * dt;
        float ny = hero.y + vy * dt;
        if (!map.isSolidWorld(nx, hero.y)) hero.x = nx;
        if (!map.isSolidWorld(hero.x, ny)) hero.y = ny;

        map.revealAroundWorld(hero.x, hero.y, 9);

        int tile = map.tileAtWorld(hero.x, hero.y);
        if (tile == DungeonMap.HAZARD_SPIKE && !hero.stats.canFly) {
            hero.hazardTickTimer += dt;
            if (hero.hazardTickTimer >= 0.48f) {
                hero.hazardTickTimer = 0f;
                float dealt = hero.absorbDamage(14f * levelCfg.difficultyScale * 0.55f, ElementType.PHYSICAL, game.save);
                if (dealt > 0f) fx.addFloatingText("-" + Math.round(dealt), hero.x, hero.y + 24f, 0xF87171FF, 1f);
            }
        }

        if (hud.aimDragging) {
            hero.aimAngle = hud.manualAimAngle - (float) Math.toRadians(world3d.camYawDeg);
        } else if (game.save.autoAimAssist && !enemies.isEmpty()) {
            GameEntities.EnemyEntity nearest = null;
            float best = 380f;
            for (GameEntities.EnemyEntity e : enemies) {
                if (!e.alive) continue;
                float d = (float) Math.hypot(e.x - hero.x, e.y - hero.y);
                if (d < best) { best = d; nearest = e; }
            }
            if (nearest != null) {
                hero.aimAngle = (float) Math.atan2(nearest.y - hero.y, nearest.x - hero.x);
            } else if (moveWorld.len2() > 0.01f) {
                hero.aimAngle = (float) Math.atan2(moveWorld.y, moveWorld.x);
            }
        } else if (moveWorld.len2() > 0.01f) {
            hero.aimAngle = (float) Math.atan2(moveWorld.y, moveWorld.x);
        }

        if (hud.attackHeld && hero.basicAtkCooldown <= 0f) {
            fx.performHeroBasicAttack(hero, game.save, enemies, this::onHeroHitEnemy);
        }

        // Wave progression across Story / Boss Rush / Endless Abyss
        if (mode == GameMode.STORY) {
            if (activeCombatRoom == null) {
                for (DungeonMap.Room r : map.rooms) {
                    if (!r.cleared && r.containsWorld(hero.x, hero.y)) {
                        activeCombatRoom = r;
                        r.entered = true;
                        spawnRoomWave(r);
                        break;
                    }
                }
            } else if (!hasAliveEnemies()) {
                activeCombatRoom.waveIndex++;
                if (activeCombatRoom.waveIndex < activeCombatRoom.maxWaves) {
                    spawnRoomWave(activeCombatRoom);
                } else {
                    activeCombatRoom.cleared = true;
                    floorLoot.add(GameEntities.FloorLootEntity.gems(activeCombatRoom.centerWorldX(), activeCombatRoom.centerWorldY(), 8 + levelCfg.levelNumber * 2));
                    activeCombatRoom = null;
                }
            }
        } else {
            if (!hasAliveEnemies()) {
                if (mode == GameMode.BOSS_RUSH && rushOrEndlessWave >= 12) {
                    game.save.bossRushBestWave = 12;
                    finishStage(true);
                } else {
                    if (nextWaveDelay <= 0f) {
                        nextWaveDelay = 2.5f;
                        if (mode == GameMode.BOSS_RUSH) {
                            game.save.bossRushBestWave = Math.max(game.save.bossRushBestWave, rushOrEndlessWave);
                        } else {
                            game.save.endlessBestWave = Math.max(game.save.endlessBestWave, rushOrEndlessWave);
                        }
                        fx.addFloatingText("WAVE CLEARED! NEXT INBOUND...", hero.x, hero.y + 42f, 0x4ADE80FF, 1.25f);
                    } else {
                        nextWaveDelay -= dt;
                        if (nextWaveDelay <= 0f) {
                            rushOrEndlessWave++;
                            spawnArenaModeWave();
                        }
                    }
                }
            }
        }

        updateEnemies(dt);
        updateProjectilesAndTelegraphs(dt);
        updateLootAndShrines(dt);
        fx.updateVfx(dt);

        if (hero.hp <= 0f) {
            finishStage(false);
        }

        float sx = fx.screenShakeTimer > 0f ? (rng.nextFloat() - 0.5f) * fx.screenShakeStrength * 2f : 0f;
        float sy = fx.screenShakeTimer > 0f ? (rng.nextFloat() - 0.5f) * fx.screenShakeStrength * 2f : 0f;
        float dynZoom = Math.max(0.68f, game.save.cameraZoom - fx.camZoomPulse);
        world3d.updateOrbitCamera(hero.x, hero.y, dynZoom, game.save.cameraPitchDeg, world3d.camYawDeg, sx, sy, map::isSolidWorld);
    }

    private boolean hasAliveEnemies() {
        for (GameEntities.EnemyEntity e : enemies) {
            if (e.alive) return true;
        }
        return false;
    }

    private void updateEnemies(float dt) {
        Iterator<GameEntities.EnemyEntity> it = enemies.iterator();
        while (it.hasNext()) {
            GameEntities.EnemyEntity en = it.next();
            if (!en.alive) {
                enemyRigs.remove(en);
                it.remove();
                continue;
            }

            if (en.hitFlashTimer > 0f) en.hitFlashTimer -= dt;
            if (en.chillTimer > 0f) en.chillTimer -= dt;
            if (en.freezeTimer > 0f) en.freezeTimer -= dt;
            if (en.freezeImmunityTimer > 0f) en.freezeImmunityTimer -= dt;
            if (en.burnTimer > 0f) {
                en.burnTimer -= dt;
                en.burnTick += dt;
                if (en.burnTick >= 0.6f) {
                    en.burnTick = 0f;
                    en.hp -= en.burnDps * 0.6f;
                    fx.addFloatingText(String.valueOf(Math.round(en.burnDps * 0.6f)), en.x, en.y + 20f, 0xFF7030FF, 0.85f);
                    if (en.hp <= 0f) { handleEnemyKilled(en); continue; }
                }
            }

            if (Math.abs(en.knockVx) > 2f || Math.abs(en.knockVy) > 2f) {
                float knx = en.x + en.knockVx * dt;
                float kny = en.y + en.knockVy * dt;
                if (!map.isSolidWorld(knx, en.y)) en.x = knx;
                if (!map.isSolidWorld(en.x, kny)) en.y = kny;
                en.knockVx *= 0.84f;
                en.knockVy *= 0.84f;
            }

            if (en.freezeTimer > 0f) continue;

            float dx = hero.x - en.x;
            float dy = hero.y - en.y;
            float dist = (float) Math.hypot(dx, dy);
            float spd = en.speed * (en.chillTimer > 0f ? 0.65f : 1f);

            if (en.kind == GameEntities.EnemyKind.BOSS) {
                updateBossBehavior(en, dx, dy, dist, spd, dt);
            } else if (en.kind == GameEntities.EnemyKind.ICE_CULTIST) {
                if (dist > 235f) moveEnemy(en, dx / dist * spd * dt, dy / dist * spd * dt);
                else if (dist < 130f) moveEnemy(en, -dx / dist * spd * 0.7f * dt, -dy / dist * spd * 0.7f * dt);
                en.attackCooldown -= dt;
                if (en.attackCooldown <= 0f && dist < 340f) {
                    en.attackCooldown = 1.65f;
                    float a = (float) Math.atan2(dy, dx);
                    fx.projectiles.add(new GameEntities.ProjectileEntity(
                        en.x, en.y, (float) Math.cos(a) * 260f, (float) Math.sin(a) * 260f,
                        1.5f, 12f, en.attackDamage, ElementType.ICE_MAGIC, false, false, false, false, false
                    ));
                }
            } else {
                if (dist > 34f) {
                    moveEnemy(en, dx / dist * spd * dt, dy / dist * spd * dt);
                } else {
                    en.attackCooldown -= dt;
                    if (en.attackCooldown <= 0f) {
                        en.attackCooldown = 1.05f;
                        damageHeroFromEnemy(en, en.attackDamage, en.kind == GameEntities.EnemyKind.EMBER_KNIGHT ? ElementType.FIRE_MELEE : ElementType.PHYSICAL);
                    }
                }
            }
        }
    }

    private void updateBossBehavior(GameEntities.EnemyEntity boss, float dx, float dy, float dist, float spd, float dt) {
        if (boss.hp < boss.maxHp * 0.5f && boss.bossPhase == 1) {
            boss.bossPhase = 2;
            fx.addFloatingText("BOSS ENRAGED!", boss.x, boss.y + 48f, 0xFF7030FF, 1.4f);
            game.audio.play(ProceduralAudio.Sfx.BOSS_ROAR);
        }
        float phaseMult = boss.bossPhase == 2 ? 1.28f : 1f;
        if (dist > 60f) {
            moveEnemy(boss, dx / dist * spd * phaseMult * dt, dy / dist * spd * phaseMult * dt);
        } else {
            boss.attackCooldown -= dt;
            if (boss.attackCooldown <= 0f) {
                boss.attackCooldown = 0.95f;
                damageHeroFromEnemy(boss, boss.attackDamage, ElementType.FIRE_MELEE);
            }
        }

        boss.specialCooldown -= dt * phaseMult;
        if (boss.specialCooldown <= 0f) {
            boss.specialCooldown = 2.9f;
            int pattern = rng.nextInt(3);
            if (pattern == 0) {
                fx.telegraphs.add(new GameEntities.TelegraphAoe(
                    hero.x, hero.y, 96f, 1.05f, boss.attackDamage * 1.45f,
                    rng.nextBoolean() ? ElementType.ICE_MAGIC : ElementType.FIRE_MELEE, false
                ));
                if (boss.bossPhase == 2) {
                    fx.telegraphs.add(new GameEntities.TelegraphAoe(
                        boss.x, boss.y, 136f, 1.15f, boss.attackDamage * 1.5f, ElementType.ICE_MAGIC, false
                    ));
                }
            } else if (pattern == 1) {
                for (int i = 0; i < 8; i++) {
                    float a = (float) (i * Math.PI / 4.0) + animTime;
                    fx.projectiles.add(new GameEntities.ProjectileEntity(
                        boss.x, boss.y, (float) Math.cos(a) * 240f, (float) Math.sin(a) * 240f,
                        1.8f, 14f, boss.attackDamage * 0.9f, ElementType.ICE_MAGIC, false, false, false, false, false
                    ));
                }
                game.audio.play(ProceduralAudio.Sfx.ICE_CAST);
            } else {
                float a = (float) Math.atan2(dy, dx);
                boss.knockVx = (float) Math.cos(a) * 320f;
                boss.knockVy = (float) Math.sin(a) * 320f;
                fx.spawnHdVfx(1, boss.x, boss.y, 170f, (float) Math.toDegrees(a), 0.30f, 0xFF7030FF);
            }
        }
    }

    private void moveEnemy(GameEntities.EnemyEntity en, float dx, float dy) {
        if (!map.isSolidWorld(en.x + dx, en.y)) en.x += dx;
        if (!map.isSolidWorld(en.x, en.y + dy)) en.y += dy;
    }

    private void damageHeroFromEnemy(GameEntities.EnemyEntity source, float rawDmg, ElementType el) {
        boolean parried = hero.blocking && hero.perfectParryTimer > 0f;
        float dealt = hero.absorbDamage(rawDmg, el, game.save);
        if (parried && source != null) {
            game.audio.play(ProceduralAudio.Sfx.PARRY);
            game.triggerHaptic(35);
            hero.addAwakening(18f);
            fx.spawnHdVfx(22, hero.x, hero.y, 140f, 0f, 0.28f, 0x38BDF8FF);
            fx.addFloatingText("PARRIED!", hero.x, hero.y + 34f, 0x38BDF8FF, 1.35f);
            float ang = (float) Math.atan2(source.y - hero.y, source.x - hero.x);
            onHeroHitEnemy(source, hero.getEffectiveDefense() * 1.6f, ElementType.ICE_MAGIC, true, true, true, ang, 280f);
        } else if (dealt > 0f) {
            game.triggerHaptic(18);
            hero.addAwakening(4f);
            fx.addFloatingText("-" + Math.round(dealt), hero.x, hero.y + 24f, 0xF87171FF, 1.0f);
            if (hero.stats.hasSet3(SetBonus.ABYSSAL_LEVIATHAN) && hero.blocking && source != null) {
                onHeroHitEnemy(source, hero.getEffectiveDefense() * 0.45f, ElementType.ICE_MAGIC, false, true, false, 0f, 90f);
            }
        }
    }

    private void updateProjectilesAndTelegraphs(float dt) {
        Iterator<GameEntities.ProjectileEntity> pit = fx.projectiles.iterator();
        while (pit.hasNext()) {
            GameEntities.ProjectileEntity p = pit.next();
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.life -= dt;
            if (map.isSolidWorld(p.x, p.y)) {
                fx.spawnParticles(p.x, p.y, 4, 0x5CE1FFFF, 70f, 3f);
                pit.remove();
                continue;
            }
            if (p.fromPlayer) {
                for (GameEntities.EnemyEntity en : enemies) {
                    if (en.alive && Math.hypot(p.x - en.x, p.y - en.y) <= p.radius + 18f) {
                        float ang = (float) Math.atan2(p.vy, p.vx);
                        onHeroHitEnemy(en, p.damage, p.element, p.isCrit, true, p.applyFreeze, ang, 110f);
                        if (!p.piercing) { p.life = 0f; break; }
                    }
                }
            } else {
                if (Math.hypot(p.x - hero.x, p.y - hero.y) <= p.radius + 16f) {
                    damageHeroFromEnemy(null, p.damage, p.element);
                    p.life = 0f;
                }
            }
            if (p.life <= 0f) pit.remove();
        }

        Iterator<GameEntities.TelegraphAoe> tit = fx.telegraphs.iterator();
        while (tit.hasNext()) {
            GameEntities.TelegraphAoe t = tit.next();
            t.elapsed += dt;
            if (t.elapsed >= t.duration) {
                game.audio.play(t.element == ElementType.ICE_MAGIC ? ProceduralAudio.Sfx.SHATTER : ProceduralAudio.Sfx.FIRE_SLASH);
                fx.spawnHdVfx(t.element == ElementType.ICE_MAGIC ? 16 : 25, t.x, t.y, t.radius * 2.1f, 0f, 0.36f, t.element.colorRgba);
                fx.spawnVfx3D(
                    t.element == ElementType.ICE_MAGIC ? GameEntities.Vfx3DEffect.Kind.ICE_ERUPTION : GameEntities.Vfx3DEffect.Kind.FIRE_PILLAR,
                    t.x, t.y, 0.05f, 0f, 0f, 0.7f, Math.max(1.6f, t.radius * Hero3DRig.WORLD_SCALE * 0.85f),
                    0.46f, 240f, t.element.colorRgba, false
                );
                fx.spawnShards3D(t.x, t.y, 0.8f, 10, 210f, t.element.colorRgba, 0.55f);
                fx.addShake(6f, 0.22f);
                if (!t.fromPlayer && Math.hypot(hero.x - t.x, hero.y - t.y) <= t.radius) {
                    damageHeroFromEnemy(activeBoss, t.damage, t.element);
                }
                tit.remove();
            }
        }
    }

    private void updateLootAndShrines(float dt) {
        Iterator<GameEntities.FloorLootEntity> lit = floorLoot.iterator();
        while (lit.hasNext()) {
            GameEntities.FloorLootEntity fl = lit.next();
            fl.bobTime += dt;
            float d = (float) Math.hypot(hero.x - fl.x, hero.y - fl.y);
            if (d < 95f && fl.blueGems > 0) {
                fl.x += (hero.x - fl.x) * 6f * dt;
                fl.y += (hero.y - fl.y) * 6f * dt;
            }
            if (d < 34f) {
                if (fl.blueGems > 0) {
                    game.save.blueGems += fl.blueGems;
                    gemsEarnedThisRun += fl.blueGems;
                    game.audio.play(ProceduralAudio.Sfx.PICKUP_GEM);
                    fx.addFloatingText("+" + fl.blueGems + " GEMS", fl.x, fl.y + 18f, 0x38BDF8FF, 1.05f);
                    lit.remove();
                } else if (fl.item != null) {
                    game.save.inventory.add(fl.item);
                    game.audio.play(ProceduralAudio.Sfx.PICKUP_GEM);
                    fx.addFloatingText("LOOT: " + fl.item.name, fl.x, fl.y + 22f, fl.item.rarity.colorRgba, 1.05f);
                    lit.remove();
                }
            }
        }

        nearInteractable = null;
        String prompt = null;
        for (GameEntities.ShrineEntity sh : shrines) {
            if (sh.used) continue;
            double d = Math.hypot(hero.x - sh.x, hero.y - sh.y);
            if (sh.kind == GameEntities.ShrineEntity.Kind.EXIT_PORTAL && portalWarmupTimer <= 0f && d < 52f) {
                sh.used = true;
                completeStoryLevelAndTeleport();
                return;
            }
            if (d < 62f) {
                nearInteractable = sh;
                switch (sh.kind) {
                    case HEAL_FOUNTAIN: prompt = "DRINK HEAL FOUNTAIN"; break;
                    case FROST_SHRINE: prompt = "ACTIVATE FROST SHRINE"; break;
                    case TREASURE_CHEST: prompt = "OPEN CHEST"; break;
                    case EXIT_PORTAL:
                        prompt = levelCfg.levelNumber < 12
                            ? ("WARP TO LEVEL " + (levelCfg.levelNumber + 1))
                            : ("FINISH STORY");
                        break;
                }
                break;
            }
        }
        hud.setInteractPrompt(prompt);
    }

    private void completeStoryLevelAndTeleport() {
        if (stageEnded) return;
        if (mode == GameMode.STORY && levelCfg.levelNumber < 12) {
            stageEnded = true;
            int stars = hero.hp >= hero.maxHp * 0.6f ? 3 : 2;
            game.save.levelStars[levelCfg.levelNumber] = Math.max(game.save.levelStars[levelCfg.levelNumber], stars);
            int nextLvl = levelCfg.levelNumber + 1;
            if (levelCfg.levelNumber >= game.save.highestStoryLevelUnlocked) {
                game.save.highestStoryLevelUnlocked = nextLvl;
            }
            game.audio.play(ProceduralAudio.Sfx.LEVEL_UP);
            game.saveProgress();
            StoryCampaignData.LevelConfig nextCfg = StoryCampaignData.getLevel(nextLvl);
            List<String> tex = new ArrayList<>();
            List<String> mdl = new ArrayList<>();
            LoadingScreen.collectSceneAssets(nextCfg.biome.ordinal(), game.save.selectedRace.ordinal(), nextLvl, false, tex, mdl);
            game.setScreen(new LoadingScreen(game, "PORTAL TO LEVEL " + nextLvl, tex, mdl, () -> new DungeonScreen(game, nextLvl)));
            dispose();
        } else {
            finishStage(true);
        }
    }

    private EnemyBoss3DRig getOrCreateEnemyRig(GameEntities.EnemyEntity en) {
        EnemyBoss3DRig rig = enemyRigs.get(en);
        if (rig == null) {
            if (en.kind == GameEntities.EnemyKind.BOSS) {
                rig = EnemyBoss3DRig.createBoss(game.assets3d, currentBossId);
            } else {
                int visIdx = en.kind.ordinal() + (levelCfg.biome.ordinal() % 2) * 4;
                rig = EnemyBoss3DRig.createEnemy(game.assets3d, visIdx);
            }
            enemyRigs.put(en, rig);
        }
        return rig;
    }

    private void renderWorld() {
        GearItem wpnItem = hero.getActiveWeaponItem(game.save);
        WeaponArchetype wArch = hero.getActiveWeapon(game.save);
        int wVar = wpnItem != null ? wpnItem.visualVariant : 0;
        int armorTier = game.save.getEquippedPower() >= 480 ? 2 : (game.save.getEquippedPower() >= 240 ? 1 : 0);
        heroRig.syncEquipment(
            game.save.selectedRace, armorTier, wArch, wVar,
            wpnItem != null ? wpnItem.rarity : null,
            game.save.equipped.get(GearSlot.SHIELD)
        );
        boolean moving = moveWorld.len2() > 0.01f;
        heroRig.updatePoseWithAction(
            hero.x, hero.y, hero.aimAngle, 1.0f,
            moving, hero.activeAction, hero.attackAnimTimer, hero.activeActionDuration,
            hero.comboStep, hero.blocking, hero.dashTimer > 0f, hero.stats.canFly,
            hero.hitFlashTimer, animTime
        );

        world3d.configureFrameLights(
            game.save.realTimeShadows, game.save.dynamicLights, game.save.nightVision,
            hero.x, hero.y, wArch.defaultElement, animTime
        );

        // 1. Real-Time Shadow Map Pass
        if (world3d.beginShadowPass()) {
            world3d.renderVisibleChunks(world3d.shadowBatch, hero.x, hero.y, true);
            heroRig.render(world3d.shadowBatch, world3d.env);
            for (GameEntities.EnemyEntity en : enemies) {
                if (en.alive) {
                    getOrCreateEnemyRig(en).updateAndRender(world3d.shadowBatch, world3d.env, en, hero.x, hero.y, animTime);
                }
            }
            world3d.endShadowPass();
        }

        Color clr = world3d.getClearColor();
        Gdx.gl.glViewport(0, 0, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
        Gdx.gl.glClearColor(clr.r, clr.g, clr.b, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);

        // 2. Full 3D Scene Pass (360 SkyDome + Dungeon Chunks + Shrines + Loot + Enemies + Boss + Hero + Pet + Volumetric 3D Spells)
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
        world3d.modelBatch.begin(world3d.cam);
        world3d.renderSkyDome();
        world3d.renderVisibleChunks(world3d.modelBatch, hero.x, hero.y, false);
        for (GameEntities.ShrineEntity sh : shrines) {
            world3d.renderShrine(sh, animTime);
        }
        for (GameEntities.FloorLootEntity fl : floorLoot) {
            world3d.renderFloorLoot3D(fl.x, fl.y, fl.item, fl.blueGems, fl.bobTime, animTime);
        }
        for (GameEntities.EnemyEntity en : enemies) {
            if (en.alive) {
                getOrCreateEnemyRig(en).updateAndRender(world3d.modelBatch, world3d.env, en, hero.x, hero.y, animTime);
            }
        }
        heroRig.render(world3d.modelBatch, world3d.env);
        heroRig.renderAfterimages(world3d.modelBatch, world3d.env, fx.afterimages, 1.0f);
        world3d.renderPet3D(game.save.equippedPet, hero.petX, hero.petY, (float) Math.toDegrees(hero.aimAngle), animTime);
        world3d.render3DVfxAndSpells(fx.telegraphs, fx.projectiles, fx.vfx3d, fx.shards3d, animTime);
        world3d.modelBatch.end();
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);

        SpriteBatch batch = game.batch;
        hud.stage.getViewport().apply();

        // 4. 1440p Projected Overhead Enemy/Boss HP Bars, Additive Spell Bursts & Floating Damage Numbers
        batch.setProjectionMatrix(hud.stage.getCamera().combined);
        batch.begin();
        for (GameEntities.EnemyEntity en : enemies) {
            if (!en.alive) continue;
            boolean isBoss = en.kind == GameEntities.EnemyKind.BOSS;
            world3d.projectToStage(en.x, isBoss ? 6.8f : 3.6f, en.y, hud.stage, tmpProj);
            if (tmpProj.x < -200f) continue;
            float hpW = isBoss ? 140f : 56f;
            float hpH = isBoss ? 10f : 6f;
            float hpPct = Math.max(0f, en.hp / Math.max(1f, en.maxHp));
            batch.setColor(0.08f, 0.08f, 0.14f, 0.88f);
            batch.draw(game.sprites.whitePixel, tmpProj.x - hpW * 0.5f - 1f, tmpProj.y - 1f, hpW + 2f, hpH + 2f);
            batch.setColor(isBoss ? new Color(0xFB7185FF) : Color.RED);
            batch.draw(game.sprites.whitePixel, tmpProj.x - hpW * 0.5f, tmpProj.y, hpW * hpPct, hpH);
            if (isBoss) {
                game.ui.fontSmall.setColor(new Color(0xFACC15FF));
                game.ui.fontSmall.draw(batch, en.name, tmpProj.x - en.name.length() * 4.5f, tmpProj.y + 28f);
            }
        }
        fx.renderProjectedVfxAndTexts(batch, hud.stage, world3d, game.save.cameraZoom);
        batch.end();
    }

    private void renderMinimapAndBossBanner() {
        SpriteBatch batch = game.batch;
        batch.setProjectionMatrix(hud.stage.getCamera().combined);
        batch.begin();
        float mw = 132f;
        float mx = hud.stage.getViewport().getWorldWidth() - mw - 16f;
        float my = hud.stage.getViewport().getWorldHeight() - mw - 72f;
        batch.setColor(0.04f, 0.06f, 0.10f, 0.78f);
        batch.draw(game.sprites.whitePixel, mx - 3f, my - 3f, mw + 6f, mw + 6f);

        float cell = mw / map.width;
        for (int y = 0; y < map.height; y += 2) {
            for (int x = 0; x < map.width; x += 2) {
                if (!map.explored[y][x]) continue;
                int t = map.tiles[y][x];
                if (t == DungeonMap.VOID) continue;
                batch.setColor(t == DungeonMap.WALL ? 0.45f : 0.22f, t == DungeonMap.WALL ? 0.55f : 0.35f, 0.65f, 0.85f);
                batch.draw(game.sprites.whitePixel, mx + x * cell, my + y * cell, cell * 2f, cell * 2f);
            }
        }
        batch.setColor(1f, 0.25f, 0.35f, 0.95f);
        batch.draw(game.sprites.whitePixel, mx + (map.bossRoom.tx + map.bossRoom.tw * 0.5f) * cell - 3f, my + (map.bossRoom.ty + map.bossRoom.th * 0.5f) * cell - 3f, 6f, 6f);
        batch.setColor(0.22f, 0.90f, 1f, 1f);
        batch.draw(game.sprites.whitePixel, mx + (hero.x / TILE) * cell - 3f, my + (hero.y / TILE) * cell - 3f, 6f, 6f);

        // UHD Boss Portrait Intro Banner
        if (bossBannerTimer > 0f && activeBoss != null) {
            float sw = hud.stage.getViewport().getWorldWidth();
            float sh = hud.stage.getViewport().getWorldHeight();
            batch.setColor(0.05f, 0.08f, 0.15f, 0.88f);
            batch.draw(game.sprites.whitePixel, sw * 0.5f - 210f, sh - 160f, 420f, 92f);
            batch.setColor(Color.WHITE);
            batch.draw(game.hdAssets.getBossPortrait(currentBossId), sw * 0.5f - 198f, sh - 154f, 80f, 80f);
            game.ui.fontMed.setColor(new Color(0xFB7185FF));
            game.ui.fontMed.draw(batch, activeBoss.name.toUpperCase(), sw * 0.5f - 104f, sh - 98f);
            game.ui.fontSmall.setColor(new Color(0xFACC15FF));
            game.ui.fontSmall.draw(batch, "BOSS ENCOUNTER", sw * 0.5f - 104f, sh - 128f);
        }

        batch.setColor(Color.WHITE);
        batch.end();
    }

    private void showPauseModal() {
        paused = true;
        Skin skin = game.ui.skin;
        Window w = new Window("DUNGEON PAUSED", skin);
        w.setModal(true);
        TextButton resume = UiHelper.coloredBtn(skin, "RESUME", 0x4ADE80FF);
        TextButton retreat = UiHelper.coloredBtn(skin, "RETURN TO TOWN HUB", 0xF87171FF);
        resume.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) { paused = false; w.remove(); }
        });
        retreat.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                game.saveProgress();
                List<String> tex = new ArrayList<>();
                List<String> mdl = new ArrayList<>();
                LoadingScreen.collectSceneAssets(4, game.save.selectedRace.ordinal(), 0, false, tex, mdl);
                game.setScreen(new LoadingScreen(game, "RETURNING TO TOWN HUB", tex, mdl, () -> new TownHubScreen(game)));
                dispose();
            }
        });
        w.add(resume).size(260f, 52f).pad(10f).row();
        w.add(retreat).size(260f, 52f).pad(10f);
        w.pack();
        w.setPosition((hud.stage.getViewport().getWorldWidth() - w.getWidth()) * 0.5f, (hud.stage.getViewport().getWorldHeight() - w.getHeight()) * 0.5f);
        hud.stage.addActor(w);
    }

    private void finishStage(boolean won) {
        if (stageEnded) return;
        stageEnded = true;

        if (won && mode == GameMode.STORY) {
            int stars = hero.hp >= hero.maxHp * 0.6f ? 3 : 2;
            game.save.levelStars[levelCfg.levelNumber] = Math.max(game.save.levelStars[levelCfg.levelNumber], stars);
            if (levelCfg.levelNumber >= game.save.highestStoryLevelUnlocked && levelCfg.levelNumber < 12) {
                game.save.highestStoryLevelUnlocked = levelCfg.levelNumber + 1;
            }
            game.audio.play(ProceduralAudio.Sfx.LEVEL_UP);
        } else if (mode == GameMode.BOSS_RUSH) {
            game.save.bossRushBestWave = Math.max(game.save.bossRushBestWave, rushOrEndlessWave);
        } else if (mode == GameMode.ENDLESS_ABYSS) {
            game.save.endlessBestWave = Math.max(game.save.endlessBestWave, rushOrEndlessWave);
        }
        game.saveProgress();

        Skin skin = game.ui.skin;
        String heading = won ? (mode == GameMode.BOSS_RUSH ? "BOSS RUSH CONQUERED!" : "STAGE CLEARED!") : "HERO FALLEN";
        Window w = new Window(heading, skin);
        w.setModal(true);
        w.add(UiHelper.label(skin, mode == GameMode.STORY ? levelCfg.title : ("Wave Reached: " + rushOrEndlessWave), "default", won ? 0xFACC15FF : 0xF87171FF)).pad(8f).row();
        w.add(UiHelper.label(skin, "Enemies Slain: " + killsThisRun + "   |   Blue Gems Earned: " + gemsEarnedThisRun, "small", 0x38BDF8FF)).pad(8f).row();

        Table btns = new Table();
        TextButton hub = UiHelper.coloredBtn(skin, "TOWN HUB", 0x38BDF8FF);
        hub.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                List<String> tex = new ArrayList<>();
                List<String> mdl = new ArrayList<>();
                LoadingScreen.collectSceneAssets(4, game.save.selectedRace.ordinal(), 0, false, tex, mdl);
                game.setScreen(new LoadingScreen(game, "RETURNING TO TOWN HUB", tex, mdl, () -> new TownHubScreen(game)));
                dispose();
            }
        });
        btns.add(hub).size(180f, 50f).pad(6f);

        if (won && mode == GameMode.STORY && levelCfg.levelNumber < 12) {
            TextButton next = UiHelper.coloredBtn(skin, "NEXT LEVEL " + (levelCfg.levelNumber + 1), 0x4ADE80FF);
            next.addListener(new ClickListener() {
                @Override public void clicked(InputEvent e, float x, float y) {
                    int nextLvl = levelCfg.levelNumber + 1;
                    StoryCampaignData.LevelConfig nc = StoryCampaignData.getLevel(nextLvl);
                    List<String> tex = new ArrayList<>();
                    List<String> mdl = new ArrayList<>();
                    LoadingScreen.collectSceneAssets(nc.biome.ordinal(), game.save.selectedRace.ordinal(), nextLvl, false, tex, mdl);
                    game.setScreen(new LoadingScreen(game, "ENTERING LEVEL " + nextLvl, tex, mdl, () -> new DungeonScreen(game, nextLvl)));
                    dispose();
                }
            });
            btns.add(next).size(200f, 50f).pad(6f);
        } else {
            TextButton retry = UiHelper.coloredBtn(skin, "RETRY", 0xF59E0BFF);
            retry.addListener(new ClickListener() {
                @Override public void clicked(InputEvent e, float x, float y) {
                    List<String> tex = new ArrayList<>();
                    List<String> mdl = new ArrayList<>();
                    LoadingScreen.collectSceneAssets(levelCfg.biome.ordinal(), game.save.selectedRace.ordinal(), levelCfg.levelNumber, false, tex, mdl);
                    game.setScreen(new LoadingScreen(game, "RELOADING STAGE", tex, mdl, () -> new DungeonScreen(game, levelCfg.levelNumber, mode)));
                    dispose();
                }
            });
            btns.add(retry).size(180f, 50f).pad(6f);
        }
        w.add(btns).pad(8f);
        w.pack();
        w.setPosition((hud.stage.getViewport().getWorldWidth() - w.getWidth()) * 0.5f, (hud.stage.getViewport().getWorldHeight() - w.getHeight()) * 0.5f);
        hud.stage.addActor(w);
    }

    @Override
    public void resize(int w, int h) {
        world3d.resize(w, h);
        hud.resize(w, h);
    }

    @Override
    public void dispose() {
        if (screenDisposed) return;
        screenDisposed = true;
        enemyRigs.clear();
        hud.dispose();
        world3d.dispose();
        game.assets3d.clearTextureCache();
    }
}
