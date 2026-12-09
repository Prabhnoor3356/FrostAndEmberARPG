package com.frostember.game;

import com.badlogic.gdx.Game;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.frostember.game.assets.PixelSpriteGenerator;
import com.frostember.game.assets.ProceduralAudio;
import com.frostember.game.screens.MainMenuScreen;
import com.frostember.game.ui.UiHelper;
import com.frostember.shared.model.GearGenerator;
import com.frostember.shared.model.RaceType;
import com.frostember.shared.model.SaveData;
import com.frostember.shared.net.ArenaServer;

/**
 * Top-level libGDX Game controller managing persistent SaveData, procedural assets,
 * audio synthesis, optional embedded LAN ArenaServer, and native Android bridge.
 */
public class FrostEmberGame extends Game {
    public interface PlatformBridge {
        void vibrate(int millis);
        String getLocalIpHint();
    }

    private static final String PREFS_NAME = "frost_and_ember_save_v1";
    private static final String KEY_DATA = "save_blob";

    public final PlatformBridge bridge;
    public SpriteBatch batch;
    public PixelSpriteGenerator sprites;
    public ProceduralAudio audio;
    public UiHelper ui;
    public SaveData save;
    public ArenaServer localHostedServer;

    public FrostEmberGame(PlatformBridge bridge) {
        this.bridge = bridge;
    }

    @Override
    public void create() {
        batch = new SpriteBatch();
        sprites = new PixelSpriteGenerator();
        audio = new ProceduralAudio();
        ui = new UiHelper();
        loadProgress();
        applyAudioSettings();
        setScreen(new MainMenuScreen(this));
    }

    public void loadProgress() {
        Preferences prefs = Gdx.app.getPreferences(PREFS_NAME);
        String raw = prefs.getString(KEY_DATA, "");
        if (raw == null || raw.isEmpty()) {
            save = new SaveData();
            GearGenerator.populateStarterLoadout(save);
            saveProgress();
        } else {
            save = SaveData.deserialize(raw);
            if (save.equipped.isEmpty()) {
                GearGenerator.populateStarterLoadout(save);
            }
        }
    }

    public void saveProgress() {
        if (save == null) return;
        Preferences prefs = Gdx.app.getPreferences(PREFS_NAME);
        prefs.putString(KEY_DATA, save.serialize());
        prefs.flush();
    }

    public void resetProgress(RaceType starterRace) {
        save = new SaveData();
        save.selectedRace = starterRace != null ? starterRace : RaceType.WARRIOR;
        GearGenerator.populateStarterLoadout(save);
        saveProgress();
        applyAudioSettings();
    }

    public void switchRaceKeepingProgress(RaceType newRace) {
        if (newRace == null || newRace == save.selectedRace) return;
        save.selectedRace = newRace;
        if (save.hybridRune == newRace) {
            save.hybridRune = null;
        }
        saveProgress();
    }

    public void applyAudioSettings() {
        if (audio != null && save != null) {
            audio.updateSettings(save.audioEnabled, save.masterVolume, save.sfxVolume);
        }
    }

    public void triggerHaptic(int ms) {
        if (bridge != null && save != null && save.hapticFeedback) {
            bridge.vibrate(ms);
        }
    }

    @Override
    public void dispose() {
        saveProgress();
        if (localHostedServer != null) {
            localHostedServer.stop();
        }
        super.dispose();
        if (getScreen() != null) getScreen().dispose();
        if (ui != null) ui.dispose();
        if (audio != null) audio.dispose();
        if (sprites != null) sprites.dispose();
        if (batch != null) batch.dispose();
    }
}
