package com.frostember.game.screens;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.frostember.game.FrostEmberGame;
import com.frostember.game.assets.ProceduralAudio;
import com.frostember.game.ui.UiHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Clean, Iconic Main Menu:
 * - Big "FROST & EMBER" title at the top
 * - ONLY 4 options centered below: SINGLE PLAYER, MULTIPLAYER, CLASSES, SETTINGS
 * - No avatar, no cluttered panels, zero-blocking startup
 */
public class MainMenuScreen extends ScreenAdapter {
    private final FrostEmberGame game;
    private final Stage stage;
    private final List<float[]> bgParticles = new ArrayList<>();
    private final Random rng = new Random();
    private boolean screenDisposed = false;

    public MainMenuScreen(FrostEmberGame game) {
        this.game = game;
        this.stage = new Stage(new ExtendViewport(1280f, 720f));

        for (int i = 0; i < 48; i++) {
            bgParticles.add(new float[] {
                rng.nextFloat() * 1280f,
                rng.nextFloat() * 720f,
                22f + rng.nextFloat() * 44f,
                rng.nextBoolean() ? 1f : -1f,
                2.5f + rng.nextFloat() * 5.0f
            });
        }

        buildUi();
    }

    private void buildUi() {
        Skin skin = game.ui.skin;
        Table root = new Table();
        root.setFillParent(true);
        root.pad(36f, 24f, 40f, 24f);

        Label title = UiHelper.label(skin, "FROST & EMBER", "large", 0x38BDF8FF);
        title.setFontScale(1.75f);
        title.setAlignment(Align.center);
        root.add(title).center().padTop(18f).padBottom(42f).row();

        Table menuCol = new Table();
        menuCol.defaults().width(390f).height(68f).padBottom(16f);

        TextButton btnSingle = UiHelper.coloredBtn(skin, "SINGLE PLAYER", 0x38BDF8FF);
        btnSingle.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                game.audio.play(ProceduralAudio.Sfx.PICKUP_GEM);
                List<String> tex = new ArrayList<>();
                List<String> mdl = new ArrayList<>();
                LoadingScreen.collectSceneAssets(0, game.save.selectedRace.ordinal(), 0, false, tex, mdl);
                game.setScreen(new LoadingScreen(game, "TOWN SANCTUARY", tex, mdl, () -> new TownHubScreen(game)));
                dispose();
            }
        });

        TextButton btnMulti = UiHelper.coloredBtn(skin, "MULTIPLAYER", 0xFB923CFF);
        btnMulti.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                game.audio.play(ProceduralAudio.Sfx.PICKUP_GEM);
                List<String> tex = new ArrayList<>();
                List<String> mdl = new ArrayList<>();
                LoadingScreen.collectSceneAssets(5, game.save.selectedRace.ordinal(), 0, true, tex, mdl);
                game.setScreen(new LoadingScreen(game, "PVP ARENA", tex, mdl, () -> new PvPArenaScreen(game)));
                dispose();
            }
        });

        TextButton btnClasses = UiHelper.coloredBtn(skin, "CLASSES", 0xC084FCFF);
        btnClasses.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                game.audio.play(ProceduralAudio.Sfx.PICKUP_GEM);
                List<String> tex = new ArrayList<>();
                List<String> mdl = new ArrayList<>();
                LoadingScreen.collectSceneAssets(0, game.save.selectedRace.ordinal(), 0, true, tex, mdl);
                game.setScreen(new LoadingScreen(game, "CLASS SANCTUARY", tex, mdl, () -> new ClassesScreen(game)));
                dispose();
            }
        });

        TextButton btnSettings = UiHelper.coloredBtn(skin, "SETTINGS", 0x94A3B8FF);
        btnSettings.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                game.audio.play(ProceduralAudio.Sfx.PICKUP_GEM);
                game.setScreen(new SettingsScreen(game));
                dispose();
            }
        });

        menuCol.add(btnSingle).row();
        menuCol.add(btnMulti).row();
        menuCol.add(btnClasses).row();
        menuCol.add(btnSettings).padBottom(0f).row();

        root.add(menuCol).center();
        stage.addActor(root);
    }

    @Override
    public void show() {
        Gdx.input.setInputProcessor(stage);
        if (game.save.audioEnabled) game.hdAssets.playMusic("bgm_hub");
    }

    @Override
    public void render(float dt) {
        if (screenDisposed) return;
        Gdx.gl.glClearColor(0.03f, 0.06f, 0.12f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);

        float sw = stage.getViewport().getWorldWidth();
        float sh = stage.getViewport().getWorldHeight();
        Texture bg = game.assets3d != null ? game.assets3d.getBackdrop(0) : null;

        game.batch.setProjectionMatrix(stage.getCamera().combined);
        game.batch.begin();
        if (bg != null) {
            game.batch.setColor(0.68f, 0.76f, 0.90f, 0.92f);
            game.batch.draw(bg, 0f, 0f, sw, sh);
        }
        for (float[] p : bgParticles) {
            p[1] += p[2] * dt;
            if (p[1] > sh + 20f) {
                p[1] = -20f;
                p[0] = rng.nextFloat() * sw;
            }
            if (p[3] > 0) game.batch.setColor(0.28f, 0.85f, 1f, 0.36f);
            else game.batch.setColor(1f, 0.48f, 0.18f, 0.36f);
            game.batch.draw(game.sprites.circleGlow, p[0], p[1], p[4] * 3f, p[4] * 3f);
        }
        game.batch.setColor(Color.WHITE);
        game.batch.end();

        stage.getViewport().apply();
        stage.act(dt);
        if (!screenDisposed) stage.draw();
    }

    @Override
    public void resize(int w, int h) {
        stage.getViewport().update(w, h, true);
    }

    @Override
    public void dispose() {
        if (screenDisposed) return;
        screenDisposed = true;
        stage.dispose();
    }
}
