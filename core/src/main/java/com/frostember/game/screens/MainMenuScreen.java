package com.frostember.game.screens;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.*;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.frostember.game.FrostEmberGame;
import com.frostember.game.assets.ProceduralAudio;
import com.frostember.game.graphics3d.Hero3DRig;
import com.frostember.game.graphics3d.World3DRenderer;
import com.frostember.game.ui.HeroInspectModal;
import com.frostember.game.ui.UiHelper;
import com.frostember.shared.model.ElementType;
import com.frostember.shared.model.GearItem;
import com.frostember.shared.model.GearSlot;
import com.frostember.shared.model.RaceType;
import com.frostember.shared.model.WeaponArchetype;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 1440p 3D Showcase Main Menu with:
 * - 3 Core Options: Single Player, Multiplayer, Settings
 * - Interactive 6-Race Selector with live articulated 3D Hero + Weapon + Shield diorama podium
 */
public class MainMenuScreen extends ScreenAdapter {
    private final FrostEmberGame game;
    private final Stage stage;
    private final HeroInspectModal inspectModal;
    private final World3DRenderer world3d;
    private final Hero3DRig showcaseHero;

    private final List<float[]> bgParticles = new ArrayList<>();
    private final Random rng = new Random();

    private Label lblRaceTitle;
    private Label lblRaceSpec;
    private Label lblRaceDesc;
    private Label lblHeroSummary;
    private Image imgRacePreview;
    private float animTime = 0f;

    public MainMenuScreen(FrostEmberGame game) {
        this.game = game;
        this.stage = new Stage(new ExtendViewport(1280f, 720f));
        this.world3d = new World3DRenderer(game.assets3d);
        this.showcaseHero = new Hero3DRig(game.assets3d);
        this.inspectModal = new HeroInspectModal(game, this::refreshRaceCard);

        for (int i = 0; i < 56; i++) {
            bgParticles.add(new float[] {
                rng.nextFloat() * 1280f,
                rng.nextFloat() * 720f,
                20f + rng.nextFloat() * 44f,
                rng.nextBoolean() ? 1f : -1f,
                2.5f + rng.nextFloat() * 5.5f
            });
        }

        buildUi();
        syncShowcaseModel();
    }

    private void buildUi() {
        Skin skin = game.ui.skin;
        Table root = new Table();
        root.setFillParent(true);
        root.pad(18f, 22f, 18f, 22f);

        // Header Banner
        Table header = new Table();
        header.add(UiHelper.label(skin, "FROST & EMBER: 3D ARENA v2.0", "large", 0x38BDF8FF)).row();
        header.add(UiHelper.label(skin, "True 2.5D/3D 1440p Engine  |  6 Races  |  Ice Magic & Fire Melee  |  Story, Boss Rush & PvP", "small", 0xFACC15FF)).padTop(2f);
        root.add(header).colspan(2).padBottom(12f).row();

        // Left column: 3 Core Menu Options
        Table leftCol = new Table();
        leftCol.setBackground(skin.getDrawable("panel-dark"));
        leftCol.pad(16f);

        lblHeroSummary = UiHelper.label(skin, "", "small", 0xE2E8F0FF);
        leftCol.add(lblHeroSummary).left().padBottom(12f).row();

        TextButton btnSingle = UiHelper.coloredBtn(skin, "SINGLE PLAYER\n(3D Town Hub & 12-Level Story)", 0x38BDF8FF);
        btnSingle.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                game.audio.play(ProceduralAudio.Sfx.PICKUP_GEM);
                game.setScreen(new TownHubScreen(game));
                dispose();
            }
        });

        TextButton btnMulti = UiHelper.coloredBtn(skin, "MULTIPLAYER\n(Online 3D PvP & 30s Random Drops)", 0xF97316FF);
        btnMulti.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                game.audio.play(ProceduralAudio.Sfx.PICKUP_GEM);
                game.setScreen(new PvPArenaScreen(game));
                dispose();
            }
        });

        TextButton btnSettings = UiHelper.coloredBtn(skin, "SETTINGS\n(3D Shadows, Camera Tilt, Audio, Net)", 0x94A3B8FF);
        btnSettings.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                game.audio.play(ProceduralAudio.Sfx.PICKUP_GEM);
                game.setScreen(new SettingsScreen(game));
                dispose();
            }
        });

        TextButton btnArsenal = UiHelper.smallBtn(skin, "HERO GEAR, SKILLS & HYBRID RUNES", 0xFACC15FF);
        btnArsenal.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                inspectModal.show(stage, HeroInspectModal.Tab.GEAR);
            }
        });

        leftCol.add(btnSingle).growX().height(76f).padBottom(10f).row();
        leftCol.add(btnMulti).growX().height(76f).padBottom(10f).row();
        leftCol.add(btnSettings).growX().height(68f).padBottom(12f).row();
        leftCol.add(btnArsenal).growX().height(46f);

        // Right column: Top Spacer exposes Live 3D Hero Stage; Bottom holds Race Selector & Stats
        Table rightCol = new Table();

        // Top spacer over open 3D hero podium
        Table topShowcaseLabel = new Table();
        topShowcaseLabel.add(UiHelper.label(skin, "LIVE 3D HERO SHOWCASE", "small", 0x7DD3FCFF)).expand().bottom().left().pad(8f);
        rightCol.add(topShowcaseLabel).grow().row();

        Table bottomCard = new Table();
        bottomCard.setBackground(skin.getDrawable("panel-frost"));
        bottomCard.pad(12f);

        Table raceGrid = new Table();
        RaceType[] races = RaceType.values();
        for (int i = 0; i < races.length; i++) {
            final RaceType r = races[i];
            TextButton rb = UiHelper.smallBtn(skin, r.displayName + "\n(" + r.specialty + ")", r.colorRgba);
            rb.addListener(new ClickListener() {
                @Override public void clicked(InputEvent e, float x, float y) {
                    game.switchRaceKeepingProgress(r);
                    game.audio.play(ProceduralAudio.Sfx.PARRY);
                    refreshRaceCard();
                }
            });
            raceGrid.add(rb).growX().height(48f).pad(3f);
            if ((i + 1) % 3 == 0) raceGrid.row();
        }
        bottomCard.add(raceGrid).growX().colspan(2).padBottom(8f).row();

        imgRacePreview = new Image(new TextureRegionDrawable(game.hdAssets.getRacePortrait(game.save.selectedRace)));
        lblRaceTitle = UiHelper.label(skin, "", "default", 0xFFFFFFFF);
        lblRaceSpec = UiHelper.label(skin, "", "small", 0x38BDF8FF);
        lblRaceDesc = UiHelper.label(skin, "", "small", 0xCBD5E1FF);
        lblRaceDesc.setWrap(true);

        Table textCol = new Table();
        textCol.add(lblRaceTitle).left().row();
        textCol.add(lblRaceSpec).left().padBottom(4f).row();
        textCol.add(lblRaceDesc).growX().left();

        bottomCard.add(imgRacePreview).size(96f, 96f).padRight(14f);
        bottomCard.add(textCol).growX().left();

        rightCol.add(bottomCard).growX().bottom();

        root.add(leftCol).width(440f).growY().padRight(16f);
        root.add(rightCol).grow();

        stage.addActor(root);
        refreshRaceCard();
    }

    private void syncShowcaseModel() {
        GearItem wpn = game.save.equipped.get(GearSlot.WEAPON);
        GearItem shd = game.save.equipped.get(GearSlot.SHIELD);
        WeaponArchetype wArch = wpn != null ? wpn.archetype : WeaponArchetype.BROADSWORD;
        int wVar = wpn != null ? wpn.visualVariant : 0;
        int armorTier = game.save.getEquippedPower() >= 480 ? 2 : (game.save.getEquippedPower() >= 240 ? 1 : 0);
        showcaseHero.syncEquipment(
            game.save.selectedRace, armorTier, wArch, wVar,
            wpn != null ? wpn.rarity : null, shd
        );
    }

    private void refreshRaceCard() {
        RaceType r = game.save.selectedRace;
        syncShowcaseModel();
        imgRacePreview.setDrawable(new TextureRegionDrawable(game.hdAssets.getRacePortrait(r)));
        String hyb = (game.save.hybridRune != null && game.save.hybridRune != r)
            ? " + " + game.save.hybridRune.displayName + " (" + RaceType.getHybridTitle(r, game.save.hybridRune) + ")"
            : "";
        lblRaceTitle.setText(r.displayName + hyb);
        lblRaceTitle.setColor(new Color(r.colorRgba));
        lblRaceSpec.setText("Specialty: " + r.specialty + (r.canFly ? " | Aerial Flight" : ""));
        lblRaceDesc.setText(
            r.description + "\nHP " + Math.round(r.baseHp)
            + " | ATK " + Math.round(r.baseAttack)
            + " | ICE " + Math.round(r.baseMagic)
            + " | DEF " + Math.round(r.baseDefense)
            + " | SPD " + Math.round(r.baseMoveSpeed)
            + " | LEECH " + Math.round(r.baseLifesteal * 100f) + "%"
        );
        lblHeroSummary.setText(
            "Hero: " + game.save.playerName
            + "  |  Lv." + game.save.heroLevel
            + "  |  Gems: " + game.save.blueGems
            + "  |  Power: " + game.save.getEquippedPower()
        );
    }

    @Override
    public void show() {
        Gdx.input.setInputProcessor(stage);
        game.hdAssets.playMusic("bgm_menu");
    }

    @Override
    public void render(float delta) {
        animTime += delta;

        // Position 3D Hero Podium so it stands cleanly on the upper-right open viewport!
        // Looking slightly shifted left (-X) pushes the 3D Hero into right-top screen area cleanly!
        showcaseHero.updatePose(
            0f, 0f, -0.55f + animTime * 0.65f, 1.35f,
            false, (animTime % 4.5f) < 0.25f ? 0.22f : 0f, 0,
            false, false, game.save.selectedRace.canFly, 0f, animTime
        );
        world3d.setBiomeAtmosphere(0);
        world3d.cam.position.set(-2.3f, 2.8f, 9.8f);
        world3d.cam.lookAt(-2.3f, 0.75f, 0f);
        world3d.cam.up.set(0f, 1f, 0f);
        world3d.cam.update();

        GearItem wpn = game.save.equipped.get(GearSlot.WEAPON);
        ElementType el = wpn != null ? wpn.archetype.defaultElement : ElementType.ICE_MAGIC;
        world3d.configureFrameLights(game.save.realTimeShadows, true, 0f, 0f, el, animTime);
        world3d.pushPointLight(-35f, 25f, 3.5f, 0.25f, 0.85f, 1.0f, 45f);
        world3d.pushPointLight(35f, -20f, 3.5f, 1.0f, 0.45f, 0.16f, 42f);

        if (world3d.beginShadowPass()) {
            world3d.shadowBatch.render(showcaseHero.body);
            if (showcaseHero.weapon != null) world3d.shadowBatch.render(showcaseHero.weapon);
            if (showcaseHero.shield != null) world3d.shadowBatch.render(showcaseHero.shield);
            world3d.endShadowPass();
        }

        Gdx.gl.glViewport(0, 0, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
        Gdx.gl.glClearColor(0.03f, 0.06f, 0.12f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);

        // 1. 1440p Vista Backdrop + glowing embers
        stage.getViewport().apply();
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
        game.batch.setProjectionMatrix(stage.getCamera().combined);
        game.batch.begin();
        Texture bg = game.assets3d.getBackdrop(0);
        if (bg != null) {
            game.batch.setColor(0.85f, 0.90f, 1.0f, 1f);
            game.batch.draw(bg, 0f, 0f, stage.getViewport().getWorldWidth(), stage.getViewport().getWorldHeight());
        }
        game.batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
        for (float[] p : bgParticles) {
            p[1] += p[2] * delta * p[3];
            p[0] += (float) Math.sin(animTime + p[1] * 0.02f) * 14f * delta;
            if (p[1] > 740f) p[1] = -20f;
            if (p[1] < -20f) p[1] = 740f;
            if (p[3] > 0f) game.batch.setColor(0.22f, 0.78f, 0.98f, 0.40f);
            else game.batch.setColor(0.98f, 0.45f, 0.15f, 0.40f);
            float sz = p[4] * 4f;
            game.batch.draw(game.sprites.circleGlow, p[0] - sz * 0.5f, p[1] - sz * 0.5f, sz, sz);
        }
        game.batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        game.batch.setColor(Color.WHITE);
        game.batch.end();

        // 2. Render Live 3D Hero + Sculpted Rune Pedestal
        Gdx.gl.glClear(GL20.GL_DEPTH_BUFFER_BIT);
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
        world3d.modelBatch.begin(world3d.cam);
        world3d.renderPedestal(0f, 0f, 1.25f);
        showcaseHero.render(world3d.modelBatch, world3d.env);
        world3d.modelBatch.end();
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);

        // 3. Draw 1440p UI Stage
        stage.act(delta);
        stage.draw();
    }

    @Override
    public void resize(int w, int h) {
        stage.getViewport().update(w, h, true);
        world3d.resize(w, h);
    }

    @Override
    public void dispose() {
        stage.dispose();
        world3d.dispose();
        game.assets3d.clearTextureCache();
    }
}
