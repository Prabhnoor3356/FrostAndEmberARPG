package com.frostember.game.screens;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.*;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.frostember.game.FrostEmberGame;
import com.frostember.game.assets.ProceduralAudio;
import com.frostember.game.ui.UiHelper;
import com.frostember.shared.model.SaveData;

/**
 * Full game Settings screen covering Audio, Controls, Graphics, Network, and Save Management.
 */
public class SettingsScreen extends ScreenAdapter {
    private final FrostEmberGame game;
    private final Stage stage;
    private Label lblStatus;
    private boolean screenDisposed = false;

    public SettingsScreen(FrostEmberGame game) {
        this.game = game;
        this.stage = new Stage(new ExtendViewport(1280f, 720f));
        buildUi();
    }

    private void buildUi() {
        Skin skin = game.ui.skin;
        SaveData s = game.save;

        Table root = new Table();
        root.setFillParent(true);
        root.pad(22f);

        Table top = new Table();
        top.add(UiHelper.label(skin, "GAME SETTINGS", "large", 0x38BDF8FF)).expandX().left();
        TextButton btnBack = UiHelper.coloredBtn(skin, "SAVE & BACK", 0x4ADE80FF);
        btnBack.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                game.saveProgress();
                game.applyAudioSettings();
                game.audio.play(ProceduralAudio.Sfx.PICKUP_GEM);
                game.setScreen(new MainMenuScreen(game));
                dispose();
            }
        });
        top.add(btnBack).size(180f, 48f);
        root.add(top).growX().padBottom(12f).row();

        Table grid = new Table();

        // Audio & Controls
        Table left = new Table();
        left.setBackground(skin.getDrawable("panel-dark"));
        left.pad(14f);
        left.add(UiHelper.label(skin, "AUDIO & CONTROLS", "default", 0xFACC15FF)).colspan(2).left().padBottom(10f).row();

        CheckBox cbAudio = new CheckBox(" Enable Procedural Audio", skin);
        cbAudio.setChecked(s.audioEnabled);
        cbAudio.addListener(new ChangeListener() {
            @Override public void changed(ChangeEvent event, Actor actor) {
                s.audioEnabled = cbAudio.isChecked();
                game.applyAudioSettings();
            }
        });
        left.add(cbAudio).colspan(2).left().padBottom(8f).row();

        addSliderRow(left, "Master Volume", 0f, 1f, 0.05f, s.masterVolume, v -> {
            s.masterVolume = v;
            game.applyAudioSettings();
        });
        addSliderRow(left, "Music Volume", 0f, 1f, 0.05f, s.musicVolume, v -> {
            s.musicVolume = v;
            game.applyAudioSettings();
        });
        addSliderRow(left, "SFX Volume", 0f, 1f, 0.05f, s.sfxVolume, v -> {
            s.sfxVolume = v;
            game.applyAudioSettings();
        });
        addSliderRow(left, "Joystick Size", 0.7f, 1.4f, 0.05f, s.joystickScale, v -> s.joystickScale = v);

        CheckBox cbAutoAim = new CheckBox(" Auto-Aim Nearest Enemy", skin);
        cbAutoAim.setChecked(s.autoAimAssist);
        cbAutoAim.addListener(new ChangeListener() {
            @Override public void changed(ChangeEvent e, Actor a) { s.autoAimAssist = cbAutoAim.isChecked(); }
        });
        left.add(cbAutoAim).colspan(2).left().padTop(6f).row();

        CheckBox cbHaptic = new CheckBox(" Haptic Vibration Feedback", skin);
        cbHaptic.setChecked(s.hapticFeedback);
        cbHaptic.addListener(new ChangeListener() {
            @Override public void changed(ChangeEvent e, Actor a) {
                s.hapticFeedback = cbHaptic.isChecked();
                if (s.hapticFeedback) game.triggerHaptic(30);
            }
        });
        left.add(cbHaptic).colspan(2).left().padTop(6f).row();

        CheckBox cbFreeCam = new CheckBox(" Free-Look 3D Camera (Drag Orbit)", skin);
        cbFreeCam.setChecked(s.freeOrbitCam);
        cbFreeCam.addListener(new ChangeListener() {
            @Override public void changed(ChangeEvent e, Actor a) { s.freeOrbitCam = cbFreeCam.isChecked(); }
        });
        left.add(cbFreeCam).colspan(2).left().padTop(6f).row();

        addSliderRow(left, "Camera Look Speed", 0.45f, 2.0f, 0.05f, s.cameraSensitivity, v -> s.cameraSensitivity = v);

        // Graphics & Network
        Table right = new Table();
        right.setBackground(skin.getDrawable("panel-frost"));
        right.pad(14f);
        right.add(UiHelper.label(skin, "GRAPHICS, NETWORK & SAVE", "default", 0x38BDF8FF)).colspan(2).left().padBottom(10f).row();

        CheckBox cbDmg = new CheckBox(" Show Floating Damage Numbers", skin);
        cbDmg.setChecked(s.showDamageNumbers);
        cbDmg.addListener(new ChangeListener() {
            @Override public void changed(ChangeEvent e, Actor a) { s.showDamageNumbers = cbDmg.isChecked(); }
        });
        right.add(cbDmg).colspan(2).left().padBottom(6f).row();

        CheckBox cbShake = new CheckBox(" Screen Shake on Crits & Bosses", skin);
        cbShake.setChecked(s.screenShake);
        cbShake.addListener(new ChangeListener() {
            @Override public void changed(ChangeEvent e, Actor a) { s.screenShake = cbShake.isChecked(); }
        });
        right.add(cbShake).colspan(2).left().padBottom(6f).row();

        CheckBox cbParticles = new CheckBox(" High Particle VFX Density", skin);
        cbParticles.setChecked(s.highParticles);
        cbParticles.addListener(new ChangeListener() {
            @Override public void changed(ChangeEvent e, Actor a) { s.highParticles = cbParticles.isChecked(); }
        });
        right.add(cbParticles).colspan(2).left().padBottom(6f).row();

        CheckBox cbFps = new CheckBox(" Show FPS Counter in HUD", skin);
        cbFps.setChecked(s.showFps);
        cbFps.addListener(new ChangeListener() {
            @Override public void changed(ChangeEvent e, Actor a) { s.showFps = cbFps.isChecked(); }
        });
        right.add(cbFps).colspan(2).left().padBottom(8f).row();

        CheckBox cbShadows = new CheckBox(" Real-Time 3D Shadow Maps", skin);
        cbShadows.setChecked(s.realTimeShadows);
        cbShadows.addListener(new ChangeListener() {
            @Override public void changed(ChangeEvent e, Actor a) { s.realTimeShadows = cbShadows.isChecked(); }
        });
        right.add(cbShadows).colspan(2).left().padBottom(6f).row();

        CheckBox cbDynLights = new CheckBox(" Dynamic Spell & Torch Lights", skin);
        cbDynLights.setChecked(s.dynamicLights);
        cbDynLights.addListener(new ChangeListener() {
            @Override public void changed(ChangeEvent e, Actor a) { s.dynamicLights = cbDynLights.isChecked(); }
        });
        right.add(cbDynLights).colspan(2).left().padBottom(6f).row();

        CheckBox cbNightVision = new CheckBox(" Night Vision Clarity (Bright 3D)", skin);
        cbNightVision.setChecked(s.nightVision);
        cbNightVision.addListener(new ChangeListener() {
            @Override public void changed(ChangeEvent e, Actor a) { s.nightVision = cbNightVision.isChecked(); }
        });
        right.add(cbNightVision).colspan(2).left().padBottom(8f).row();

        addSliderRow(right, "Camera Zoom", 0.75f, 1.35f, 0.05f, s.cameraZoom, v -> s.cameraZoom = v);
        addSliderRow(right, "3D Camera Pitch", 14f, 68f, 2f, s.cameraPitchDeg, v -> s.cameraPitchDeg = v);

        TextField tfName = new TextField(s.playerName, skin);
        TextField tfHost = new TextField(s.serverHost, skin);
        TextField tfPort = new TextField(String.valueOf(s.serverPort), skin);

        tfName.setTextFieldListener((f, c) -> s.playerName = f.getText().trim().isEmpty() ? "Hero" : f.getText().trim());
        tfHost.setTextFieldListener((f, c) -> s.serverHost = f.getText().trim().isEmpty() ? "127.0.0.1" : f.getText().trim());
        tfPort.setTextFieldListener((f, c) -> {
            try { s.serverPort = Integer.parseInt(f.getText().trim()); } catch (Exception ignored) {}
        });

        right.add(UiHelper.label(skin, "Player Name:", "small", 0xCBD5E1FF)).left().padTop(6f);
        right.add(tfName).growX().height(38f).padTop(6f).row();
        right.add(UiHelper.label(skin, "Default Server IP:", "small", 0xCBD5E1FF)).left().padTop(6f);
        right.add(tfHost).growX().height(38f).padTop(6f).row();
        right.add(UiHelper.label(skin, "Server Port:", "small", 0xCBD5E1FF)).left().padTop(6f);
        right.add(tfPort).growX().height(38f).padTop(6f).row();

        TextButton btnReset = UiHelper.smallBtn(skin, "RESET SAVE PROGRESS", 0xF87171FF);
        btnReset.addListener(new ClickListener() {
            private boolean armed = false;
            @Override public void clicked(InputEvent e, float x, float y) {
                if (!armed) {
                    armed = true;
                    btnReset.setText("TAP AGAIN TO CONFIRM RESET");
                    lblStatus.setText("Warning: Tap Reset again to wipe story & inventory.");
                } else {
                    game.resetProgress(s.selectedRace);
                    lblStatus.setText("Save data reset to fresh starter kit.");
                    game.setScreen(new SettingsScreen(game));
                    dispose();
                }
            }
        });
        right.add(btnReset).colspan(2).growX().height(42f).padTop(12f);

        ScrollPane spLeft = new ScrollPane(left, skin);
        spLeft.setFadeScrollBars(false);
        ScrollPane spRight = new ScrollPane(right, skin);
        spRight.setFadeScrollBars(false);
        grid.add(spLeft).grow().padRight(14f);
        grid.add(spRight).grow();
        root.add(grid).grow().row();

        lblStatus = UiHelper.label(skin, "Changes auto-save when you return.", "small", 0x94A3B8FF);
        root.add(lblStatus).left().padTop(8f);

        stage.addActor(root);
    }

    private interface FloatSetter { void set(float v); }

    private void addSliderRow(Table t, String title, float min, float max, float step, float cur, FloatSetter setter) {
        Skin skin = game.ui.skin;
        Label lbl = UiHelper.label(skin, title + ": " + String.format("%.2f", cur), "small", 0xE2E8F0FF);
        Slider sl = new Slider(min, max, step, false, skin);
        sl.setValue(cur);
        sl.addListener(new ChangeListener() {
            @Override public void changed(ChangeEvent event, Actor actor) {
                float val = sl.getValue();
                lbl.setText(title + ": " + String.format("%.2f", val));
                setter.set(val);
            }
        });
        t.add(lbl).left().padRight(10f).padTop(4f);
        t.add(sl).growX().height(34f).padTop(4f).row();
    }

    @Override
    public void show() {
        Gdx.input.setInputProcessor(stage);
    }

    @Override
    public void render(float delta) {
        if (screenDisposed) return;
        Gdx.gl.glClearColor(0.04f, 0.07f, 0.13f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
        Texture bg = game.assets3d != null ? game.assets3d.getBackdrop(9) : null;
        if (bg != null) {
            game.batch.setProjectionMatrix(stage.getCamera().combined);
            game.batch.begin();
            game.batch.setColor(0.65f, 0.72f, 0.85f, 0.92f);
            game.batch.draw(bg, 0f, 0f, stage.getViewport().getWorldWidth(), stage.getViewport().getWorldHeight());
            game.batch.setColor(Color.WHITE);
            game.batch.end();
        }
        stage.act(delta);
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
