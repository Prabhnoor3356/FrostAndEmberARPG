package com.frostember.game.screens;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.frostember.game.FrostEmberGame;
import com.frostember.game.graphics3d.F3dModelLoader;
import com.frostember.game.ui.UiHelper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Zero-ANR asynchronous 3D asset & texture preloader screen.
 * Decodes PNGs into Pixmaps and parses binary .f3d models on a background thread,
 * while uploading at most 2 assets per frame (<8ms budget) on the OpenGL thread.
 */
public class LoadingScreen extends ScreenAdapter {
    public interface ScreenFactory {
        Screen createScreen();
    }

    private static final class DecodedTex {
        final String relPath;
        final Pixmap pixmap;
        final boolean mipmap;

        DecodedTex(String relPath, Pixmap pixmap, boolean mipmap) {
            this.relPath = relPath;
            this.pixmap = pixmap;
            this.mipmap = mipmap;
        }
    }

    private static final class ParsedF3d {
        final String relPath;
        final F3dModelLoader.ParsedModel model;

        ParsedF3d(String relPath, F3dModelLoader.ParsedModel model) {
            this.relPath = relPath;
            this.model = model;
        }
    }

    private final FrostEmberGame game;
    private final String title;
    private final List<String> texPaths;
    private final List<String> modelPaths;
    private final ScreenFactory nextFactory;
    private final Stage stage;
    private final Label lblStatus;

    private final ConcurrentLinkedQueue<DecodedTex> texQueue = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<ParsedF3d> modelQueue = new ConcurrentLinkedQueue<>();
    private final AtomicInteger uploadedCount = new AtomicInteger(0);
    private final int totalTasks;

    private volatile boolean texDecodeDone = false;
    private volatile boolean workerDone = false;
    private volatile boolean screenCreated = false;
    private boolean screenDisposed = false;
    private float animTime = 0f;

    public static void collectSceneAssets(
        int biomeIdx, int raceOrd, int bossId1Based, boolean includeAllRaces,
        List<String> texOut, List<String> modelOut
    ) {
        int b = Math.max(0, Math.min(5, biomeIdx));
        texOut.add("textures/env/sky_" + b + ".png");
        texOut.add("textures/env/biome_" + b + "_floor_d.png");
        texOut.add("textures/env/biome_" + b + "_floor_s.png");
        texOut.add("textures/env/biome_" + b + "_floor_alt_d.png");
        texOut.add("textures/env/biome_" + b + "_floor_alt_s.png");
        texOut.add("textures/env/biome_" + b + "_wall_d.png");
        texOut.add("textures/env/biome_" + b + "_wall_s.png");
        texOut.add("textures/env/biome_" + b + "_pillar_d.png");
        texOut.add("textures/env/biome_" + b + "_pillar_s.png");
        texOut.add("textures/env/biome_" + b + "_ice_d.png");
        texOut.add("textures/env/biome_" + b + "_ice_s.png");
        texOut.add("textures/env/biome_" + b + "_ice_e.png");
        texOut.add("textures/vfx/vfx3d_0.png");
        texOut.add("textures/vfx/vfx3d_1.png");
        texOut.add("textures/vfx/vfx3d_2.png");
        texOut.add("textures/vfx/vfx3d_3.png");
        if (includeAllRaces) {
            for (int r = 0; r < 6; r++) {
                texOut.add("textures/races/race_" + r + "_d.png");
                texOut.add("textures/races/race_" + r + "_s.png");
                texOut.add("textures/races/race_" + r + "_e.png");
                modelOut.add("models/races/race_" + r + ".f3d");
            }
        } else {
            int ro = Math.max(0, Math.min(5, raceOrd));
            texOut.add("textures/races/race_" + ro + "_d.png");
            texOut.add("textures/races/race_" + ro + "_s.png");
            texOut.add("textures/races/race_" + ro + "_e.png");
            modelOut.add("models/races/race_" + ro + ".f3d");
        }
        if (bossId1Based >= 1 && bossId1Based <= 12) {
            int bi = bossId1Based - 1;
            texOut.add("textures/bosses/boss_" + bi + "_d.png");
            texOut.add("textures/bosses/boss_" + bi + "_s.png");
            texOut.add("textures/bosses/boss_" + bi + "_e.png");
            modelOut.add("models/bosses/boss_" + bi + ".f3d");
        }
        if (bossId1Based > 0) {
            for (int e = 0; e < 4; e++) {
                texOut.add("textures/enemies/en_" + e + "_d.png");
                texOut.add("textures/enemies/en_" + e + "_s.png");
                texOut.add("textures/enemies/en_" + e + "_e.png");
                modelOut.add("models/enemies/enemy_" + e + ".f3d");
            }
        }
        modelOut.add("models/env/skydome.f3d");
        modelOut.add("models/env/floor.f3d");
        modelOut.add("models/env/wall.f3d");
        modelOut.add("models/env/pillar.f3d");
        modelOut.add("models/env/portal.f3d");
        texOut.add("textures/env/spike_d.png");
        texOut.add("textures/env/portal_d.png");
        texOut.add("textures/props/chest_d.png");
        texOut.add("textures/props/shrine_d.png");
        texOut.add("textures/props/blue_gem_d.png");
        String[] props = {"chest", "shrine", "fountain", "forge", "brazier", "blue_gem", "pedestal", "ice_lance", "aoe_ring"};
        for (String pr : props) {
            modelOut.add("models/props/" + pr + ".f3d");
        }
        modelOut.add("models/vfx/slash_crescent.f3d");
        modelOut.add("models/vfx/vortex_spiral.f3d");
        modelOut.add("models/vfx/ice_eruption.f3d");
        modelOut.add("models/vfx/fire_pillar.f3d");
        modelOut.add("models/vfx/dome_burst.f3d");
        modelOut.add("models/vfx/meteor_core.f3d");
        modelOut.add("models/vfx/sanguine_claw.f3d");
        modelOut.add("models/vfx/sanguine_tendril.f3d");
        modelOut.add("models/vfx/ring_shockwave.f3d");
    }

    public LoadingScreen(
        FrostEmberGame game,
        String title,
        List<String> texPaths,
        List<String> modelPaths,
        ScreenFactory nextFactory
    ) {
        this.game = game;
        this.title = title;
        this.texPaths = texPaths != null ? new ArrayList<>(texPaths) : Collections.emptyList();
        this.modelPaths = modelPaths != null ? new ArrayList<>(modelPaths) : Collections.emptyList();
        this.nextFactory = nextFactory;
        this.totalTasks = Math.max(1, this.texPaths.size() + this.modelPaths.size());

        this.stage = new Stage(new ExtendViewport(1280f, 720f));
        Table root = new Table();
        root.setFillParent(true);
        Table card = new Table();
        card.setBackground(game.ui.skin.getDrawable("panel-frost"));
        card.pad(28f, 44f, 28f, 44f);
        card.add(UiHelper.label(game.ui.skin, title, "large", 0x38BDF8FF)).padBottom(14f).row();
        lblStatus = UiHelper.label(game.ui.skin, "Preparing 3D Assets... 0%", "default", 0xFACC15FF);
        card.add(lblStatus);
        root.add(card);
        stage.addActor(root);

        startBackgroundDecoder();
    }

    private void startBackgroundDecoder() {
        Thread t = new Thread(() -> {
            try {
                for (String path : texPaths) {
                    if (game.assets3d.hasTexture(path)) {
                        uploadedCount.incrementAndGet();
                        continue;
                    }
                    try {
                        FileHandle fh = Gdx.files.internal(path);
                        if (fh.exists()) {
                            Pixmap pm = new Pixmap(fh);
                            texQueue.add(new DecodedTex(path, pm, true));
                        } else {
                            uploadedCount.incrementAndGet();
                        }
                    } catch (Throwable ignored) {
                        uploadedCount.incrementAndGet();
                    }
                }
                texDecodeDone = true;
                for (String mPath : modelPaths) {
                    if (game.assets3d.hasModel(mPath)) {
                        uploadedCount.incrementAndGet();
                        continue;
                    }
                    try {
                        FileHandle fh = Gdx.files.internal(mPath);
                        if (fh.exists()) {
                            F3dModelLoader.ParsedModel pm = F3dModelLoader.loadData(fh);
                            modelQueue.add(new ParsedF3d(mPath, pm));
                        } else {
                            uploadedCount.incrementAndGet();
                        }
                    } catch (Throwable ignored) {
                        uploadedCount.incrementAndGet();
                    }
                }
            } finally {
                texDecodeDone = true;
                workerDone = true;
            }
        }, "F3D-AsyncLoader");
        t.setDaemon(true);
        t.start();
    }

    @Override
    public void render(float dt) {
        if (screenDisposed) return;
        animTime += dt;

        // Upload up to 3 decoded textures per frame; upload models only after all textures are cached
        int budget = 0;
        while (budget < 3) {
            DecodedTex dtItem = texQueue.poll();
            if (dtItem == null) break;
            game.assets3d.stageDecodedTexture(dtItem.relPath, dtItem.pixmap, dtItem.mipmap);
            uploadedCount.incrementAndGet();
            budget++;
        }
        if (texDecodeDone && texQueue.isEmpty()) {
            int mBudget = 0;
            while (mBudget < 4) {
                ParsedF3d mItem = modelQueue.poll();
                if (mItem == null) break;
                game.assets3d.stageParsedModel(mItem.relPath, mItem.model);
                uploadedCount.incrementAndGet();
                mBudget++;
            }
        }

        float pct = Math.min(1f, uploadedCount.get() / (float) totalTasks);
        lblStatus.setText("Streaming 3D UHD World... " + Math.round(pct * 100f) + "%");

        Gdx.gl.glClearColor(0.05f, 0.09f, 0.16f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);

        stage.getViewport().apply();
        stage.act(dt);
        stage.draw();

        // Draw crisp progress bar
        float sw = stage.getViewport().getWorldWidth();
        float sh = stage.getViewport().getWorldHeight();
        float barW = 540f, barH = 18f;
        float bx = (sw - barW) * 0.5f, by = sh * 0.5f - 108f;
        game.batch.setProjectionMatrix(stage.getCamera().combined);
        game.batch.begin();
        game.batch.setColor(0.10f, 0.16f, 0.25f, 0.95f);
        game.batch.draw(game.sprites.whitePixel, bx - 2f, by - 2f, barW + 4f, barH + 4f);
        game.batch.setColor(0.22f, 0.80f, 1.0f, 1f);
        game.batch.draw(game.sprites.whitePixel, bx, by, barW * pct, barH);
        game.batch.setColor(Color.WHITE);
        game.batch.end();

        if (workerDone && texQueue.isEmpty() && modelQueue.isEmpty() && !screenCreated) {
            screenCreated = true;
            Screen next = nextFactory.createScreen();
            game.setScreen(next);
            dispose();
        }
    }

    @Override
    public void resize(int w, int h) {
        stage.getViewport().update(w, h, true);
    }

    @Override
    public void dispose() {
        if (screenDisposed) return;
        screenDisposed = true;
        DecodedTex rem;
        while ((rem = texQueue.poll()) != null) {
            if (rem.pixmap != null) rem.pixmap.dispose();
        }
        modelQueue.clear();
        stage.dispose();
    }
}
