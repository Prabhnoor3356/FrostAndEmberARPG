package com.frostember.game.screens;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.*;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.frostember.game.FrostEmberGame;
import com.frostember.game.assets.ProceduralAudio;
import com.frostember.game.ui.HeroInspectModal;
import com.frostember.game.ui.UiHelper;
import com.frostember.shared.model.RaceType;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Animated dark-fantasy starting menu with the 3 requested options:
 * Single Player, Multiplayer, and Settings — plus an interactive 6-Race preview & selector.
 */
public class MainMenuScreen extends ScreenAdapter {
    private final FrostEmberGame game;
    private final Stage stage;
    private final HeroInspectModal inspectModal;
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
        this.inspectModal = new HeroInspectModal(game, this::refreshRaceCard);

        for (int i = 0; i < 48; i++) {
            bgParticles.add(new float[] {
                rng.nextFloat() * 1280f,
                rng.nextFloat() * 720f,
                22f + rng.nextFloat() * 48f,
                rng.nextBoolean() ? 1f : -1f, // 1 = ice cyan, -1 = ember orange
                3f + rng.nextFloat() * 6f
            });
        }

        buildUi();
    }

    private void buildUi() {
        Skin skin = game.ui.skin;
        Table root = new Table();
        root.setFillParent(true);
        root.pad(24f);

        // Header Banner
        Table header = new Table();
        header.add(UiHelper.label(skin, "FROST & EMBER: PREQUEL ARENA v2.0", "large", 0x38BDF8FF)).row();
        header.add(UiHelper.label(skin, "6 Races  |  1,180+ UHD Assets  |  Ice Magic & Fire Melee  |  Story, Boss Rush & 30s-Drop PvP", "small", 0xFACC15FF)).padTop(4f);
        root.add(header).colspan(2).padBottom(18f).row();

        // Left column: 3 Core Menu Options + Hero Summary
        Table leftCol = new Table();
        leftCol.setBackground(skin.getDrawable("panel-dark"));
        leftCol.pad(18f);

        lblHeroSummary = UiHelper.label(skin, "", "small", 0xE2E8F0FF);
        leftCol.add(lblHeroSummary).left().padBottom(14f).row();

        TextButton btnSingle = UiHelper.coloredBtn(skin, "SINGLE PLAYER\n(Town Hub & 12-Level Story)", 0x38BDF8FF);
        btnSingle.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                game.audio.play(ProceduralAudio.Sfx.PICKUP_GEM);
                game.setScreen(new TownHubScreen(game));
                dispose();
            }
        });

        TextButton btnMulti = UiHelper.coloredBtn(skin, "MULTIPLAYER\n(Online PvP & 30s Random Drops)", 0xF97316FF);
        btnMulti.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                game.audio.play(ProceduralAudio.Sfx.PICKUP_GEM);
                game.setScreen(new PvPArenaScreen(game));
                dispose();
            }
        });

        TextButton btnSettings = UiHelper.coloredBtn(skin, "SETTINGS\n(Audio, Controls, Graphics, Network)", 0x94A3B8FF);
        btnSettings.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                game.audio.play(ProceduralAudio.Sfx.PICKUP_GEM);
                game.setScreen(new SettingsScreen(game));
                dispose();
            }
        });

        TextButton btnArsenal = UiHelper.smallBtn(skin, "OPEN HERO GEAR, SKILLS & HYBRID RUNES", 0xFACC15FF);
        btnArsenal.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                inspectModal.show(stage, HeroInspectModal.Tab.GEAR);
            }
        });

        leftCol.add(btnSingle).growX().height(84f).padBottom(12f).row();
        leftCol.add(btnMulti).growX().height(84f).padBottom(12f).row();
        leftCol.add(btnSettings).growX().height(74f).padBottom(14f).row();
        leftCol.add(btnArsenal).growX().height(46f);

        // Right column: 6-Race Selector & Preview Card
        Table rightCol = new Table();
        rightCol.setBackground(skin.getDrawable("panel-frost"));
        rightCol.pad(16f);

        rightCol.add(UiHelper.label(skin, "CHOOSE YOUR RACE (6 RACES)", "default", 0xFACC15FF)).colspan(3).padBottom(10f).row();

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
            raceGrid.add(rb).growX().height(54f).pad(4f);
            if ((i + 1) % 3 == 0) raceGrid.row();
        }
        rightCol.add(raceGrid).growX().colspan(3).padBottom(12f).row();

        Table previewBox = new Table();
        previewBox.setBackground(skin.getDrawable("panel-dark"));
        previewBox.pad(14f);

        imgRacePreview = new Image(new TextureRegionDrawable(game.hdAssets.getRacePortrait(game.save.selectedRace)));
        lblRaceTitle = UiHelper.label(skin, "", "large", 0xFFFFFFFF);
        lblRaceSpec = UiHelper.label(skin, "", "default", 0x38BDF8FF);
        lblRaceDesc = UiHelper.label(skin, "", "small", 0xCBD5E1FF);
        lblRaceDesc.setWrap(true);

        Table textCol = new Table();
        textCol.add(lblRaceTitle).left().row();
        textCol.add(lblRaceSpec).left().padBottom(6f).row();
        textCol.add(lblRaceDesc).growX().left();

        previewBox.add(imgRacePreview).size(116f, 116f).padRight(18f);
        previewBox.add(textCol).growX().left();

        rightCol.add(previewBox).grow().colspan(3);

        root.add(leftCol).width(470f).growY().padRight(18f);
        root.add(rightCol).grow();

        stage.addActor(root);
        refreshRaceCard();
    }

    private void refreshRaceCard() {
        RaceType r = game.save.selectedRace;
        imgRacePreview.setDrawable(new TextureRegionDrawable(game.hdAssets.getRacePortrait(r)));
        String hyb = (game.save.hybridRune != null && game.save.hybridRune != r)
            ? " + " + game.save.hybridRune.displayName + " (" + RaceType.getHybridTitle(r, game.save.hybridRune) + ")"
            : "";
        lblRaceTitle.setText(r.displayName + hyb);
        lblRaceTitle.setColor(new Color(r.colorRgba));
        lblRaceSpec.setText("Specialty: " + r.specialty + (r.canFly ? " | Aerial Flight" : ""));
        lblRaceDesc.setText(
            r.description + "\n\nBase Stats: HP " + Math.round(r.baseHp)
            + " | ATK " + Math.round(r.baseAttack)
            + " | ICE " + Math.round(r.baseMagic)
            + " | DEF " + Math.round(r.baseDefense)
            + " | SPD " + Math.round(r.baseMoveSpeed)
            + " | LEECH " + Math.round(r.baseLifesteal * 100f) + "%"
        );
        lblHeroSummary.setText(
            "Hero: " + game.save.playerName
            + "  |  Lv." + game.save.heroLevel
            + "  |  Blue Gems: " + game.save.blueGems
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
        Gdx.gl.glClearColor(0.05f, 0.08f, 0.14f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);

        // Ambient frost & ember particles in background
        game.batch.setProjectionMatrix(stage.getCamera().combined);
        game.batch.begin();
        for (float[] p : bgParticles) {
            p[1] += p[2] * delta * p[3];
            p[0] += (float) Math.sin(animTime + p[1] * 0.02f) * 14f * delta;
            if (p[1] > 740f) p[1] = -20f;
            if (p[1] < -20f) p[1] = 740f;
            if (p[3] > 0f) game.batch.setColor(0.22f, 0.78f, 0.98f, 0.35f);
            else game.batch.setColor(0.98f, 0.45f, 0.15f, 0.35f);
            float sz = p[4] * 4f;
            game.batch.draw(game.sprites.circleGlow, p[0] - sz * 0.5f, p[1] - sz * 0.5f, sz, sz);
        }
        game.batch.setColor(Color.WHITE);
        game.batch.end();

        stage.act(delta);
        stage.draw();
    }

    @Override
    public void resize(int w, int h) {
        stage.getViewport().update(w, h, true);
    }

    @Override
    public void dispose() {
        stage.dispose();
    }
}
