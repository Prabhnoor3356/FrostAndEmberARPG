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
import com.frostember.shared.model.ElementType;
import com.frostember.shared.model.GearItem;
import com.frostember.shared.model.GearSlot;
import com.frostember.shared.model.RaceType;
import com.frostember.shared.model.WeaponArchetype;
import com.frostember.shared.net.Protocol;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Walkable Town Hub sanctuary where players test builds on a training dummy,
 * access the Blacksmith Forge, Rune Altar, Gem Merchant, and enter the 12-Level Story Portal.
 */
public class TownHubScreen extends ScreenAdapter {
    private static final int HUB_TILES = 22;
    private static final float TILE = Protocol.TILE_SIZE;

    private final FrostEmberGame game;
    private final World3DRenderer world3d;
    private final Hero3DRig heroRig;
    private final EnemyBoss3DRig dummyRig;
    private final HeroController hero;
    private final CombatFxHelper fx;
    private final VirtualControlsHud hud;
    private final HeroInspectModal inspectModal;
    private final List<GameEntities.EnemyEntity> dummyList;
    private final Vector2 tmpProj = new Vector2();
    private final Vector2 moveWorld = new Vector2();

    private float animTime = 0f;
    private boolean screenDisposed = false;
    private Window storyPortalModal;
    private String nearStation = "";

    // Station world coords
    private final float forgeX = 6f * TILE, forgeY = 14f * TILE;
    private final float altarX = 16f * TILE, altarY = 14f * TILE;
    private final float shopX = 6f * TILE, shopY = 7f * TILE;
    private final float portalX = 11f * TILE, portalY = 17f * TILE;

    public TownHubScreen(FrostEmberGame game) {
        this.game = game;
        this.world3d = new World3DRenderer(game.assets3d);
        this.world3d.setBiomeAtmosphere(4);
        this.world3d.buildMapChunks(HUB_TILES, HUB_TILES, 4, (tx, ty) -> {
            if (tx == 0 || ty == 0 || tx == HUB_TILES - 1 || ty == HUB_TILES - 1) return 2;
            if ((tx == 4 || tx == HUB_TILES - 5) && (ty == 4 || ty == HUB_TILES - 5)) return 3;
            return 1;
        });
        this.heroRig = new Hero3DRig(game.assets3d);
        this.dummyRig = EnemyBoss3DRig.createEnemy(game.assets3d, 2);
        this.hero = new HeroController(game.save);
        this.hero.x = 11f * TILE;
        this.hero.y = 10f * TILE;
        this.fx = new CombatFxHelper(game);

        GameEntities.EnemyEntity dummy = new GameEntities.EnemyEntity(
            GameEntities.EnemyKind.FROST_SLIME, "Training Dummy", 16f * TILE, 8f * TILE, 1f, false
        );
        dummy.maxHp = 99999f;
        dummy.hp = 99999f;
        this.dummyList = Collections.singletonList(dummy);

        this.inspectModal = new HeroInspectModal(game, () -> hero.recomputeFromSave(game.save, false));

        this.hud = new VirtualControlsHud(game, new VirtualControlsHud.ActionCallback() {
            @Override public void onSkillPressed(int slot) {
                if (hero.canCastSkill(slot, game.save)) {
                    fx.performHeroSkill(slot, hero, game.save, dummyList, TownHubScreen.this::onHitDummy);
                }
            }
            @Override public void onUltimatePressed() {
                if (hero.canUseUltimate()) {
                    fx.performHeroUltimate(hero, game.save, dummyList, TownHubScreen.this::onHitDummy);
                }
            }
            @Override public void onDashPressed() {
                world3d.transformJoystickToWorld(hud.moveX, hud.moveY, moveWorld);
                float dx = moveWorld.len2() > 0.01f ? moveWorld.x : (float) Math.cos(hero.aimAngle);
                float dy = moveWorld.len2() > 0.01f ? moveWorld.y : (float) Math.sin(hero.aimAngle);
                if (hero.tryDash(dx, dy, game.save)) {
                    hero.triggerAction(HeroController.ActionAnimKind.DASH_BLITZ, 0.24f);
                    fx.spawnDashAfterimage(hero, 0.30f);
                    game.audio.play(ProceduralAudio.Sfx.DASH);
                }
            }
            @Override public void onInteractPressed() {
                handleInteract();
            }
            @Override public void onOpenBag() {
                inspectModal.show(hud.stage, HeroInspectModal.Tab.GEAR);
            }
            @Override public void onOpenSkills() {
                inspectModal.show(hud.stage, HeroInspectModal.Tab.SKILLS);
            }
            @Override public void onPauseOrMenu() {
                game.saveProgress();
                game.setScreen(new MainMenuScreen(game));
                dispose();
            }
        });
        hud.setStageInfo("TOWN HUB  |  Walk to Forge, Altar, Shop or Story Portal");
    }

    private void onHitDummy(
        GameEntities.EnemyEntity dummy, float rawDmg, ElementType el,
        boolean crit, boolean chill, boolean freeze, float angle, float force
    ) {
        dummy.hitFlashTimer = 0.14f;
        if (chill) dummy.chillTimer = 2f;
        fx.addFloatingText(
            Math.round(rawDmg) + (crit ? "!" : ""),
            dummy.x, dummy.y + 24f,
            crit ? 0xFACC15FF : el.colorRgba,
            crit ? 1.25f : 1.0f
        );
        game.audio.play(ProceduralAudio.Sfx.HIT);
    }

    private void handleInteract() {
        if ("FORGE".equals(nearStation)) {
            inspectModal.show(hud.stage, HeroInspectModal.Tab.GEAR);
        } else if ("ALTAR".equals(nearStation)) {
            inspectModal.show(hud.stage, HeroInspectModal.Tab.SKILLS);
        } else if ("SHOP".equals(nearStation)) {
            inspectModal.show(hud.stage, HeroInspectModal.Tab.SHOP);
        } else if ("PORTAL".equals(nearStation)) {
            openStoryPortalModal();
        }
    }

    private void openStoryPortalModal() {
        Skin skin = game.ui.skin;
        if (storyPortalModal != null) storyPortalModal.remove();

        storyPortalModal = new Window("ADVENTURE PORTAL (STORY, BOSS RUSH & ENDLESS)", skin);
        storyPortalModal.setModal(true);

        Table specialRow = new Table();
        TextButton btnBossRush = UiHelper.coloredBtn(skin, "BOSS RUSH (12 BOSSES)\nBest: Boss " + game.save.bossRushBestWave, 0xFB7185FF);
        btnBossRush.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                storyPortalModal.remove();
                game.audio.play(ProceduralAudio.Sfx.BOSS_ROAR);
                launchDungeon(1, DungeonScreen.GameMode.BOSS_RUSH, StoryCampaignData.getLevel(1).biome.ordinal());
            }
        });
        TextButton btnEndless = UiHelper.coloredBtn(skin, "ENDLESS ABYSS\nBest: Wave " + game.save.endlessBestWave, 0xC084FCFF);
        btnEndless.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                storyPortalModal.remove();
                game.audio.play(ProceduralAudio.Sfx.LEVEL_UP);
                launchDungeon(1, DungeonScreen.GameMode.ENDLESS_ABYSS, 0);
            }
        });
        specialRow.add(btnBossRush).growX().height(64f).padRight(8f);
        specialRow.add(btnEndless).growX().height(64f);
        storyPortalModal.add(specialRow).growX().pad(8f).row();

        Table list = new Table();
        for (int i = 1; i <= StoryCampaignData.getLevelCount(); i++) {
            final StoryCampaignData.LevelConfig cfg = StoryCampaignData.getLevel(i);
            boolean unlocked = i <= game.save.highestStoryLevelUnlocked;
            int stars = game.save.levelStars[i];

            Table row = new Table();
            row.setBackground(skin.getDrawable(unlocked ? "panel-frost" : "panel-dark"));
            row.pad(8f);

            Table info = new Table();
            StringBuilder starSb = new StringBuilder();
            for (int st = 0; st < stars; st++) starSb.append('*');
            String starStr = stars > 0 ? ("  [" + starSb + "]") : "";
            info.add(UiHelper.label(skin, cfg.title + starStr, "default", unlocked ? 0xFACC15FF : 0x64748BFF)).left().row();
            info.add(UiHelper.label(
                skin,
                cfg.biome.name + "  |  Boss: " + cfg.bossName
                + "  |  Rec Power: " + cfg.recommendedPower
                + "  |  Reward: " + cfg.blueGemReward + " Gems",
                "small", unlocked ? 0xCBD5E1FF : 0x475569FF
            )).left();
            row.add(info).expandX().left();

            if (unlocked) {
                TextButton enter = UiHelper.coloredBtn(skin, "ENTER LV." + i, 0x38BDF8FF);
                enter.addListener(new ClickListener() {
                    @Override public void clicked(InputEvent e, float x, float y) {
                        storyPortalModal.remove();
                        game.audio.play(ProceduralAudio.Sfx.LEVEL_UP);
                        launchDungeon(cfg.levelNumber, DungeonScreen.GameMode.STORY, cfg.biome.ordinal());
                    }
                });
                row.add(enter).size(140f, 44f).padLeft(8f);
            } else {
                row.add(UiHelper.label(skin, "LOCKED", "small", 0xF87171FF)).padLeft(10f);
            }
            list.add(row).growX().padBottom(6f).row();
        }

        ScrollPane sp = new ScrollPane(list, skin);
        TextButton close = UiHelper.smallBtn(skin, "CLOSE", 0xF87171FF);
        close.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                storyPortalModal.remove();
            }
        });

        storyPortalModal.add(sp).grow().pad(8f).row();
        storyPortalModal.add(close).size(140f, 42f).padBottom(6f);

        float w = Math.min(1080f, hud.stage.getViewport().getWorldWidth() - 60f);
        float h = Math.min(620f, hud.stage.getViewport().getWorldHeight() - 50f);
        storyPortalModal.setSize(w, h);
        storyPortalModal.setPosition(
            (hud.stage.getViewport().getWorldWidth() - w) * 0.5f,
            (hud.stage.getViewport().getWorldHeight() - h) * 0.5f
        );
        hud.stage.addActor(storyPortalModal);
    }

    private void launchDungeon(int levelNum, DungeonScreen.GameMode mode, int biomeIdx) {
        List<String> tex = new ArrayList<>();
        List<String> mdl = new ArrayList<>();
        LoadingScreen.collectSceneAssets(biomeIdx, game.save.selectedRace.ordinal(), levelNum, false, tex, mdl);
        String label = mode == DungeonScreen.GameMode.BOSS_RUSH ? "BOSS RUSH"
            : (mode == DungeonScreen.GameMode.ENDLESS_ABYSS ? "ENDLESS ABYSS" : ("LEVEL " + levelNum));
        game.setScreen(new LoadingScreen(game, "ENTERING " + label, tex, mdl, () -> new DungeonScreen(game, levelNum, mode)));
        dispose();
    }

    @Override
    public void show() {
        Gdx.input.setInputProcessor(hud.stage);
        game.hdAssets.playMusic("bgm_hub");
    }

    @Override
    public void render(float dt) {
        if (screenDisposed) return;
        animTime += dt;
        hud.update(dt, hero, game.save);
        if (screenDisposed) return;
        if (hud.resetCamRequested) {
            hud.resetCamRequested = false;
            world3d.camYawDeg = 0f;
            game.save.cameraPitchDeg = 28f;
        }
        world3d.camYawDeg += hud.camDeltaYawDeg;
        hud.camDeltaYawDeg = 0f;
        game.save.cameraPitchDeg = Math.max(14f, Math.min(68f, game.save.cameraPitchDeg + hud.camDeltaPitchDeg));
        hud.camDeltaPitchDeg = 0f;

        hero.updateTimers(dt);
        fx.updatePetCompanion(dt, hero, game.save, dummyList, this::onHitDummy);

        // Camera-relative 3D Movement & dash
        world3d.transformJoystickToWorld(hud.moveX, hud.moveY, moveWorld);
        float spd = hero.dashTimer > 0f ? hero.getEffectiveMoveSpeed() * 2.8f : hero.getEffectiveMoveSpeed();
        float vx = hero.dashTimer > 0f ? hero.dashDirX * spd : moveWorld.x * spd;
        float vy = hero.dashTimer > 0f ? hero.dashDirY * spd : moveWorld.y * spd;
        float nx = Math.max(TILE * 1.5f, Math.min((HUB_TILES - 1.5f) * TILE, hero.x + vx * dt));
        float ny = Math.max(TILE * 1.5f, Math.min((HUB_TILES - 1.5f) * TILE, hero.y + vy * dt));
        hero.x = nx;
        hero.y = ny;

        if (hud.aimDragging) {
            hero.aimAngle = hud.manualAimAngle - (float) Math.toRadians(world3d.camYawDeg);
        } else if (moveWorld.len2() > 0.01f) {
            hero.aimAngle = (float) Math.atan2(moveWorld.y, moveWorld.x);
        }

        if (hud.attackHeld && hero.basicAtkCooldown <= 0f) {
            fx.performHeroBasicAttack(hero, game.save, dummyList, this::onHitDummy);
        }

        // Update projectiles vs dummy
        java.util.Iterator<GameEntities.ProjectileEntity> pit = fx.projectiles.iterator();
        while (pit.hasNext()) {
            GameEntities.ProjectileEntity p = pit.next();
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.life -= dt;
            GameEntities.EnemyEntity d = dummyList.get(0);
            if (Math.hypot(p.x - d.x, p.y - d.y) < 28f) {
                onHitDummy(d, p.damage, ElementType.ICE_MAGIC, p.isCrit, true, p.applyFreeze, 0f, 0f);
                if (!p.piercing) p.life = 0f;
            }
            if (p.life <= 0f) pit.remove();
        }
        for (GameEntities.EnemyEntity d : dummyList) {
            if (d.hitFlashTimer > 0f) d.hitFlashTimer -= dt;
            if (d.chillTimer > 0f) d.chillTimer -= dt;
        }
        fx.updateVfx(dt);

        // Station proximity
        nearStation = "";
        if (dist(hero.x, hero.y, forgeX, forgeY) < 72f) {
            nearStation = "FORGE";
            hud.setInteractPrompt("BLACKSMITH FORGE");
        } else if (dist(hero.x, hero.y, altarX, altarY) < 72f) {
            nearStation = "ALTAR";
            hud.setInteractPrompt("RUNE & SKILL ALTAR");
        } else if (dist(hero.x, hero.y, shopX, shopY) < 72f) {
            nearStation = "SHOP";
            hud.setInteractPrompt("GEM MERCHANT");
        } else if (dist(hero.x, hero.y, portalX, portalY) < 82f) {
            nearStation = "PORTAL";
            hud.setInteractPrompt("ENTER STORY PORTAL");
        } else {
            hud.setInteractPrompt(null);
        }

        world3d.updateOrbitCamera(hero.x, hero.y, game.save.cameraZoom, game.save.cameraPitchDeg, world3d.camYawDeg, 0f, 0f, (wx, wy) -> {
            int tx = (int) (wx / TILE);
            int ty = (int) (wy / TILE);
            return tx <= 0 || ty <= 0 || tx >= HUB_TILES - 1 || ty >= HUB_TILES - 1;
        });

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
        boolean flying = hero.stats.canFly || game.save.selectedRace == RaceType.ANGEL;
        heroRig.updatePoseWithAction(
            hero.x, hero.y, hero.aimAngle, 1.0f,
            moving, hero.activeAction, hero.attackAnimTimer, hero.activeActionDuration,
            hero.comboStep, hero.blocking, hero.dashTimer > 0f, flying, hero.hitFlashTimer, animTime
        );

        world3d.configureFrameLights(
            game.save.realTimeShadows, game.save.dynamicLights, game.save.nightVision,
            hero.x, hero.y, wArch.defaultElement, animTime
        );

        if (world3d.beginShadowPass()) {
            world3d.renderVisibleChunks(world3d.shadowBatch, hero.x, hero.y, true);
            heroRig.render(world3d.shadowBatch, world3d.env);
            dummyRig.updateAndRender(world3d.shadowBatch, world3d.env, dummyList.get(0), hero.x, hero.y, animTime);
            world3d.endShadowPass();
        }

        Color clr = world3d.getClearColor();
        Gdx.gl.glViewport(0, 0, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
        Gdx.gl.glClearColor(clr.r, clr.g, clr.b, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);

        // Full 3D World Render Pass with SkyDome Horizon
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
        world3d.modelBatch.begin(world3d.cam);
        world3d.renderSkyDome();
        world3d.renderVisibleChunks(world3d.modelBatch, hero.x, hero.y, false);
        world3d.renderHubStation("FORGE", forgeX, forgeY, animTime);
        world3d.renderHubStation("ALTAR", altarX, altarY, animTime);
        world3d.renderHubStation("SHOP", shopX, shopY, animTime);
        world3d.renderHubStation("PORTAL", portalX, portalY, animTime);
        dummyRig.updateAndRender(world3d.modelBatch, world3d.env, dummyList.get(0), hero.x, hero.y, animTime);
        heroRig.render(world3d.modelBatch, world3d.env);
        heroRig.renderAfterimages(world3d.modelBatch, world3d.env, fx.afterimages, 1.0f);
        world3d.renderPet3D(game.save.equippedPet, hero.petX, hero.petY, (float) Math.toDegrees(hero.aimAngle), animTime);
        world3d.render3DVfxAndSpells(fx.telegraphs, fx.projectiles, fx.vfx3d, fx.shards3d, animTime);
        world3d.modelBatch.end();
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);

        SpriteBatch batch = game.batch;
        hud.stage.getViewport().apply();

        // 1440p Projected Station Titles & Combat VFX
        batch.setProjectionMatrix(hud.stage.getCamera().combined);
        batch.begin();
        drawStationTag(batch, forgeX, forgeY, "FORGE (GEAR)", 0xF59E0BFF);
        drawStationTag(batch, altarX, altarY, "RUNE ALTAR", 0xC084FCFF);
        drawStationTag(batch, shopX, shopY, "GEM SHOP", 0x38BDF8FF);
        drawStationTag(batch, portalX, portalY, "STORY PORTAL (12 LVLS)", 0x38BDF8FF);
        GameEntities.EnemyEntity dummy = dummyList.get(0);
        drawStationTag(batch, dummy.x, dummy.y, "TRAINING DUMMY", 0xCBD5E1FF);
        fx.renderProjectedVfxAndTexts(batch, hud.stage, world3d, game.save.cameraZoom);
        batch.end();

        hud.render();
    }

    private void drawStationTag(SpriteBatch batch, float x, float y, String title, int colorRgba) {
        world3d.projectToStage(x, 4.4f, y, hud.stage, tmpProj);
        if (tmpProj.x < -300f) return;
        game.ui.fontSmall.setColor(new Color(colorRgba));
        game.ui.fontSmall.draw(batch, title, tmpProj.x - title.length() * 4.5f, tmpProj.y);
    }

    private static float dist(float x1, float y1, float x2, float y2) {
        return (float) Math.hypot(x2 - x1, y2 - y1);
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
        hud.dispose();
        world3d.dispose();
        game.assets3d.clearTextureCache();
    }
}
