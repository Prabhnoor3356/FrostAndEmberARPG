package com.frostember.game.screens;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.*;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.frostember.game.FrostEmberGame;
import com.frostember.game.assets.ProceduralAudio;
import com.frostember.game.data.StoryCampaignData;
import com.frostember.game.entities.CombatFxHelper;
import com.frostember.game.entities.GameEntities;
import com.frostember.game.entities.HeroController;
import com.frostember.game.ui.HeroInspectModal;
import com.frostember.game.ui.UiHelper;
import com.frostember.game.ui.VirtualControlsHud;
import com.frostember.shared.model.ElementType;
import com.frostember.shared.model.GearItem;
import com.frostember.shared.model.RaceType;
import com.frostember.shared.net.Protocol;

import java.util.Collections;
import java.util.List;

/**
 * Walkable Town Hub sanctuary where players test builds on a training dummy,
 * access the Blacksmith Forge, Rune Altar, Gem Merchant, and enter the 12-Level Story Portal.
 */
public class TownHubScreen extends ScreenAdapter {
    private static final int HUB_TILES = 22;
    private static final float TILE = Protocol.TILE_SIZE;

    private static final Color COL_HUB_WALL = new Color(0x3B4E68FF);
    private static final Color COL_HUB_FLOOR = new Color(0x23344BFF);

    private final FrostEmberGame game;
    private final OrthographicCamera worldCam;
    private final ExtendViewport worldViewport;
    private final HeroController hero;
    private final CombatFxHelper fx;
    private final VirtualControlsHud hud;
    private final HeroInspectModal inspectModal;
    private final List<GameEntities.EnemyEntity> dummyList;

    private float animTime = 0f;
    private Window storyPortalModal;
    private String nearStation = "";

    // Station world coords
    private final float forgeX = 6f * TILE, forgeY = 14f * TILE;
    private final float altarX = 16f * TILE, altarY = 14f * TILE;
    private final float shopX = 6f * TILE, shopY = 7f * TILE;
    private final float portalX = 11f * TILE, portalY = 17f * TILE;

    public TownHubScreen(FrostEmberGame game) {
        this.game = game;
        this.worldCam = new OrthographicCamera();
        this.worldViewport = new ExtendViewport(920f / game.save.cameraZoom, 540f / game.save.cameraZoom, worldCam);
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
                if (hero.tryDash(hud.moveX, hud.moveY, game.save)) {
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
                game.setScreen(new DungeonScreen(game, 1, DungeonScreen.GameMode.BOSS_RUSH));
                dispose();
            }
        });
        TextButton btnEndless = UiHelper.coloredBtn(skin, "ENDLESS ABYSS\nBest: Wave " + game.save.endlessBestWave, 0xC084FCFF);
        btnEndless.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                storyPortalModal.remove();
                game.audio.play(ProceduralAudio.Sfx.LEVEL_UP);
                game.setScreen(new DungeonScreen(game, 1, DungeonScreen.GameMode.ENDLESS_ABYSS));
                dispose();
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
                        game.setScreen(new DungeonScreen(game, cfg.levelNumber));
                        dispose();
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

    @Override
    public void show() {
        Gdx.input.setInputProcessor(hud.stage);
        game.hdAssets.playMusic("bgm_hub");
    }

    @Override
    public void render(float dt) {
        animTime += dt;
        hud.update(dt, hero, game.save);
        hero.updateTimers(dt);
        fx.updatePetCompanion(dt, hero, game.save, dummyList, this::onHitDummy);

        // Movement & dash
        float spd = hero.dashTimer > 0f ? hero.getEffectiveMoveSpeed() * 2.8f : hero.getEffectiveMoveSpeed();
        float vx = hero.dashTimer > 0f ? hero.dashDirX * spd : hud.moveX * spd;
        float vy = hero.dashTimer > 0f ? hero.dashDirY * spd : hud.moveY * spd;
        float nx = Math.max(TILE * 1.5f, Math.min((HUB_TILES - 1.5f) * TILE, hero.x + vx * dt));
        float ny = Math.max(TILE * 1.5f, Math.min((HUB_TILES - 1.5f) * TILE, hero.y + vy * dt));
        hero.x = nx;
        hero.y = ny;

        if (hud.aimDragging) {
            hero.aimAngle = hud.manualAimAngle;
        } else if (Math.abs(hud.moveX) > 0.1f || Math.abs(hud.moveY) > 0.1f) {
            hero.aimAngle = (float) Math.atan2(hud.moveY, hud.moveX);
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

        worldCam.position.set(hero.x, hero.y, 0f);
        worldCam.update();

        Gdx.gl.glClearColor(0.06f, 0.10f, 0.16f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);

        SpriteBatch batch = game.batch;
        batch.setProjectionMatrix(worldCam.combined);
        batch.begin();

        for (int ty = 0; ty < HUB_TILES; ty++) {
            for (int tx = 0; tx < HUB_TILES; tx++) {
                boolean border = tx == 0 || ty == 0 || tx == HUB_TILES - 1 || ty == HUB_TILES - 1;
                batch.setColor(border ? COL_HUB_WALL : COL_HUB_FLOOR);
                batch.draw(game.hdAssets.getTile(border ? 8 : ((tx + ty) % 3)), tx * TILE, ty * TILE, TILE, TILE);
            }
        }
        batch.setColor(Color.WHITE);

        // Draw Hub Stations
        drawStation(forgeX, forgeY, game.sprites.shrineHeal, "FORGE (GEAR)", 0xF59E0BFF);
        drawStation(altarX, altarY, game.sprites.shrineFrost, "RUNE ALTAR", 0xC084FCFF);
        drawStation(shopX, shopY, game.sprites.chestClosed, "GEM SHOP", 0x38BDF8FF);
        batch.setColor(0.22f, 0.80f, 1f, 0.45f);
        batch.draw(game.sprites.circleGlow, portalX - 55f, portalY - 55f, 110f, 110f);
        batch.setColor(Color.WHITE);
        batch.draw(game.sprites.portalTex, portalX - 36f, portalY - 36f, 72f, 72f);
        game.ui.fontSmall.setColor(new Color(0x38BDF8FF));
        game.ui.fontSmall.draw(batch, "STORY PORTAL (12 LVLS)", portalX - 88f, portalY + 52f);

        // Training Dummy (UHD)
        GameEntities.EnemyEntity dummy = dummyList.get(0);
        batch.setColor(dummy.hitFlashTimer > 0f ? Color.RED : (dummy.chillTimer > 0f ? Color.CYAN : Color.WHITE));
        batch.draw(game.hdAssets.getEnemyFrame(2, ((int)(animTime * 8f)) % 8), dummy.x - 26f, dummy.y - 24f, 52f, 52f);
        game.ui.fontSmall.setColor(Color.LIGHT_GRAY);
        game.ui.fontSmall.draw(batch, "TRAINING DUMMY", dummy.x - 56f, dummy.y + 34f);

        // Hero + Companion Pet (UHD)
        GearItem wpnItem = hero.getActiveWeaponItem(game.save);
        boolean moving = Math.abs(hud.moveX) > 0.1f || Math.abs(hud.moveY) > 0.1f;
        CombatFxHelper.drawHeroSpriteHd(
            batch, game, hero.x, hero.y, hero.aimAngle,
            game.save.selectedRace, hero.getActiveWeapon(game.save),
            wpnItem != null ? wpnItem.visualVariant : 0,
            moving, hero.attackAnimTimer > 0f,
            hero.blocking, hero.dashTimer > 0f,
            hero.stats.canFly || game.save.selectedRace == RaceType.ANGEL,
            hero.hitFlashTimer, animTime
        );
        CombatFxHelper.drawPetCompanion(batch, game, hero, game.save, animTime);

        fx.renderWorldVfx(batch);
        batch.end();

        hud.render();
    }

    private void drawStation(float x, float y, com.badlogic.gdx.graphics.g2d.TextureRegion tex, String title, int colorRgba) {
        Color c = new Color(colorRgba);
        c.a = 0.28f;
        game.batch.setColor(c);
        game.batch.draw(game.sprites.circleGlow, x - 44f, y - 44f, 88f, 88f);
        game.batch.setColor(Color.WHITE);
        game.batch.draw(tex, x - 24f, y - 24f, 48f, 48f);
        game.ui.fontSmall.setColor(new Color(colorRgba));
        game.ui.fontSmall.draw(game.batch, title, x - 48f, y + 38f);
    }

    private static float dist(float x1, float y1, float x2, float y2) {
        return (float) Math.hypot(x2 - x1, y2 - y1);
    }

    @Override
    public void resize(int w, int h) {
        worldViewport.update(w, h);
        hud.resize(w, h);
    }

    @Override
    public void dispose() {
        hud.dispose();
    }
}
