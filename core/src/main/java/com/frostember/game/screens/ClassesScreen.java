package com.frostember.game.screens;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.ui.*;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.frostember.game.FrostEmberGame;
import com.frostember.game.assets.ProceduralAudio;
import com.frostember.game.data.RaceSkillDef;
import com.frostember.game.entities.CombatFxHelper;
import com.frostember.game.entities.GameEntities;
import com.frostember.game.entities.HeroController;
import com.frostember.game.graphics3d.Hero3DRig;
import com.frostember.game.graphics3d.World3DRenderer;
import com.frostember.game.ui.HeroInspectModal;
import com.frostember.game.ui.UiHelper;
import com.frostember.shared.model.*;

import java.util.ArrayList;
import java.util.List;

/**
 * Dedicated 3D Classes & Race Showcase Sanctuary:
 * - Full-3D drag-to-orbit character turntable surrounded by illuminated SkyDome
 * - All 6 Races (Shark, Warrior, Mage, Vampire, Rabbit, Angel) + Hybrid Class Rune Fusion
 * - Live 3D Move Preview buttons (Combo / Race Skill / Awakening Ultimate)
 */
public class ClassesScreen extends ScreenAdapter {
    private final FrostEmberGame game;
    private final Stage stage;
    private final World3DRenderer world3d;
    private final Hero3DRig showcaseRig;
    private final HeroController hero;
    private final CombatFxHelper combatFx;
    private final HeroInspectModal inspectModal;

    private Label lblRaceHeader;
    private Label lblRaceRole;
    private Label lblRaceDesc;
    private Label lblStats;
    private Label lblSkillsPreview;
    private TextButton btnHybrid;

    private float orbitYawDeg = -28f;
    private float orbitPitchDeg = 20f;
    private int previewSkillIdx = 0;
    private float animTime = 0f;
    private boolean screenDisposed = false;

    public ClassesScreen(FrostEmberGame game) {
        this.game = game;
        this.stage = new Stage(new ExtendViewport(1280f, 720f));
        this.world3d = new World3DRenderer(game.assets3d);
        this.world3d.setBiomeAtmosphere(0);
        this.showcaseRig = new Hero3DRig(game.assets3d);
        this.hero = new HeroController(game.save);
        this.hero.x = -56f;
        this.hero.y = 0f;
        this.hero.aimAngle = -0.35f;
        this.combatFx = new CombatFxHelper(game);
        this.inspectModal = new HeroInspectModal(game, this::refreshHeroAndLabels);

        buildUi();
        refreshHeroAndLabels();
    }

    private void buildUi() {
        Skin skin = game.ui.skin;

        // Left-side 3D turntable orbit drag zone
        Actor turntableDrag = new Actor();
        turntableDrag.setBounds(0f, 0f, 700f, 720f);
        turntableDrag.addListener(new InputListener() {
            private float lastX, lastY;
            @Override public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                lastX = x;
                lastY = y;
                return true;
            }
            @Override public void touchDragged(InputEvent event, float x, float y, int pointer) {
                float dx = x - lastX;
                float dy = y - lastY;
                lastX = x;
                lastY = y;
                orbitYawDeg -= dx * 0.42f;
                orbitPitchDeg = Math.max(12f, Math.min(52f, orbitPitchDeg - dy * 0.22f));
            }
        });
        stage.addActor(turntableDrag);

        Table root = new Table();
        root.setFillParent(true);
        root.setTouchable(Touchable.childrenOnly);
        root.pad(16f, 20f, 16f, 20f);

        // Top Header Bar
        Table topBar = new Table();
        TextButton btnBack = UiHelper.smallBtn(skin, "< MAIN MENU", 0x94A3B8FF);
        btnBack.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                game.audio.play(ProceduralAudio.Sfx.PICKUP_GEM);
                game.saveProgress();
                game.setScreen(new MainMenuScreen(game));
                dispose();
            }
        });
        Label hdr = UiHelper.label(skin, "CLASSES & HYBRID RUNES", "large", 0x38BDF8FF);
        TextButton btnPlay = UiHelper.smallBtn(skin, "ENTER WORLD >", 0x4ADE80FF);
        btnPlay.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                game.audio.play(ProceduralAudio.Sfx.PICKUP_GEM);
                game.saveProgress();
                List<String> tex = new ArrayList<>();
                List<String> mdl = new ArrayList<>();
                LoadingScreen.collectSceneAssets(0, game.save.selectedRace.ordinal(), 0, false, tex, mdl);
                game.setScreen(new LoadingScreen(game, "ENTERING TOWN SANCTUARY", tex, mdl, () -> new TownHubScreen(game)));
                dispose();
            }
        });
        topBar.add(btnBack).height(44f).padRight(16f);
        topBar.add(hdr).expandX().left();
        topBar.add(btnPlay).height(44f);
        root.add(topBar).colspan(2).growX().padBottom(8f).row();

        // Left Spacer over 3D Turntable + bottom Move Preview Controls
        Table leftCol = new Table();
        leftCol.setTouchable(Touchable.childrenOnly);
        leftCol.add(UiHelper.label(skin, "Drag hero stage to rotate 360 deg", "small", 0xCBD5E1FF)).top().left().expand().row();

        Table previewRow = new Table();
        TextButton btnCombo = UiHelper.smallBtn(skin, "TEST COMBO", 0xF97316FF);
        btnCombo.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                combatFx.performHeroBasicAttack(hero, game.save, null, null);
            }
        });
        TextButton btnSkill = UiHelper.smallBtn(skin, "TEST SKILL", 0x38BDF8FF);
        btnSkill.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                hero.mana = hero.maxMana;
                hero.skillCooldowns[previewSkillIdx] = 0f;
                combatFx.performHeroSkill(previewSkillIdx, hero, game.save, null, null);
                previewSkillIdx = (previewSkillIdx + 1) % 4;
            }
        });
        TextButton btnUlt = UiHelper.smallBtn(skin, "TEST ULTIMATE", 0xC084FCFF);
        btnUlt.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                hero.awakeningCharge = 100f;
                combatFx.performHeroUltimate(hero, game.save, null, null);
            }
        });
        previewRow.add(btnCombo).height(44f).padRight(8f);
        previewRow.add(btnSkill).height(44f).padRight(8f);
        previewRow.add(btnUlt).height(44f);
        leftCol.add(previewRow).bottom().left();

        // Right Class Selection & Details Panel
        Table rightPanel = new Table();
        rightPanel.setBackground(skin.getDrawable("panel-dark"));
        rightPanel.pad(14f);

        lblRaceHeader = UiHelper.label(skin, "WARRIOR", "large", 0xFACC15FF);
        lblRaceRole = UiHelper.label(skin, "Specialty: Attack", "small", 0x38BDF8FF);
        lblRaceDesc = UiHelper.label(skin, "", "small", 0xE2E8F0FF);
        lblRaceDesc.setWrap(true);
        lblStats = UiHelper.label(skin, "", "small", 0xCBD5E1FF);
        lblStats.setWrap(true);
        lblSkillsPreview = UiHelper.label(skin, "", "small", 0x94A3B8FF);
        lblSkillsPreview.setWrap(true);

        rightPanel.add(lblRaceHeader).left().row();
        rightPanel.add(lblRaceRole).left().padBottom(4f).row();
        rightPanel.add(lblRaceDesc).growX().padBottom(8f).row();
        rightPanel.add(lblStats).growX().padBottom(8f).row();
        rightPanel.add(lblSkillsPreview).growX().padBottom(10f).row();

        Table raceGrid = new Table();
        int idx = 0;
        for (final RaceType r : RaceType.values()) {
            TextButton rBtn = UiHelper.smallBtn(skin, r.displayName + "\n(" + r.specialty + ")", r.colorRgba);
            rBtn.addListener(new ClickListener() {
                @Override public void clicked(InputEvent e, float x, float y) {
                    game.audio.play(ProceduralAudio.Sfx.PICKUP_GEM);
                    game.save.selectedRace = r;
                    combatFx.clearAll();
                    refreshHeroAndLabels();
                    combatFx.spawnVfx3D(GameEntities.Vfx3DEffect.Kind.DOME_BURST, hero.x, hero.y, 0.05f, 0f, 0f, 0.6f, 2.2f, 0.45f, 260f, r.colorRgba, false);
                }
            });
            raceGrid.add(rBtn).growX().height(48f).pad(3f);
            idx++;
            if (idx % 2 == 0) raceGrid.row();
        }
        rightPanel.add(raceGrid).growX().padBottom(10f).row();

        Table bottomActions = new Table();
        btnHybrid = UiHelper.smallBtn(skin, "HYBRID RUNE: NONE", 0xC084FCFF);
        btnHybrid.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                game.audio.play(ProceduralAudio.Sfx.PICKUP_GEM);
                cycleHybridRune();
                refreshHeroAndLabels();
            }
        });
        TextButton btnInspect = UiHelper.smallBtn(skin, "GEAR & SKILL TREE", 0xF59E0BFF);
        btnInspect.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                inspectModal.show(stage, HeroInspectModal.Tab.GEAR);
            }
        });
        bottomActions.add(btnHybrid).growX().height(44f).padRight(8f);
        bottomActions.add(btnInspect).growX().height(44f);
        rightPanel.add(bottomActions).growX();

        root.add(leftCol).grow().padRight(16f);
        root.add(rightPanel).width(560f).growY();

        stage.addActor(root);
    }

    private void cycleHybridRune() {
        RaceType[] vals = RaceType.values();
        if (game.save.hybridRune == null) {
            game.save.hybridRune = vals[0] == game.save.selectedRace ? vals[1] : vals[0];
        } else {
            int next = game.save.hybridRune.ordinal() + 1;
            if (next >= vals.length) {
                game.save.hybridRune = null;
            } else {
                if (vals[next] == game.save.selectedRace) next++;
                game.save.hybridRune = (next >= vals.length) ? null : vals[next];
            }
        }
    }

    private void refreshHeroAndLabels() {
        hero.recomputeFromSave(game.save, true);
        RaceType r = game.save.selectedRace;
        if (game.save.hybridRune == r) game.save.hybridRune = null;

        GearItem wpn = game.save.equipped.get(GearSlot.WEAPON);
        GearItem sh = game.save.equipped.get(GearSlot.SHIELD);
        GearItem chest = game.save.equipped.get(GearSlot.CHESTPLATE);
        int armorTier = chest != null ? Math.min(2, chest.rarity.ordinal() / 2) : 0;
        showcaseRig.syncEquipment(
            r, armorTier,
            wpn != null ? wpn.archetype : WeaponArchetype.BROADSWORD,
            wpn != null ? wpn.visualVariant : 0,
            wpn != null ? wpn.rarity : Rarity.COMMON,
            sh
        );

        String hyb = game.save.hybridRune != null
            ? "  +  " + RaceType.getHybridTitle(r, game.save.hybridRune)
            : "";
        lblRaceHeader.setText(r.displayName.toUpperCase() + hyb);
        lblRaceRole.setText("Specialty: " + r.specialty + (r.canFly ? "  |  Aerial Glide" : ""));
        lblRaceDesc.setText(r.description);

        lblStats.setText(String.format(
            "HP %d  |  MP %d  |  ATK %d  |  ICE MAG %d  |  DEF %d  |  SPD %d  |  LS %.0f%%",
            Math.round(hero.maxHp), Math.round(hero.maxMana),
            Math.round(hero.stats.attack), Math.round(hero.stats.magic),
            Math.round(hero.stats.defense), Math.round(hero.stats.moveSpeed),
            hero.stats.lifesteal * 100f
        ));

        RaceSkillDef.SkillInfo[] sk = RaceSkillDef.getSkills(r);
        StringBuilder sb = new StringBuilder("Active Kit: ");
        for (int i = 0; i < 4; i++) {
            sb.append(sk[i].name);
            if (i < 3) sb.append("  •  ");
        }
        lblSkillsPreview.setText(sb.toString());

        btnHybrid.setText(game.save.hybridRune != null
            ? "HYBRID: " + game.save.hybridRune.displayName.toUpperCase()
            : "HYBRID: NONE");
    }

    @Override
    public void show() {
        Gdx.input.setInputProcessor(stage);
    }

    @Override
    public void render(float dt) {
        if (screenDisposed) return;
        animTime += dt;
        hero.updateTimers(dt);
        combatFx.updateVfx(dt);
        orbitYawDeg += dt * 7.5f;

        Gdx.gl.glClearColor(0.05f, 0.08f, 0.14f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);

        float dynZoom = Math.max(0.85f, 1.32f - combatFx.camZoomPulse);
        world3d.updateOrbitCamera(hero.x + 28f, hero.y, dynZoom, orbitPitchDeg, orbitYawDeg, 0f, 0f, null);
        world3d.configureFrameLights(
            game.save.realTimeShadows, game.save.dynamicLights, true,
            hero.x, hero.y, hero.getActiveWeapon(game.save).defaultElement, animTime
        );
        world3d.pushPointLight(hero.x - 16f, hero.y + 18f, 4.5f, 0.42f, 0.85f, 1.0f, 15f);

        Gdx.gl.glViewport(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        world3d.modelBatch.begin(world3d.cam);
        world3d.renderSkyDome();
        world3d.renderPedestal(hero.x, hero.y, 1.85f);

        showcaseRig.updatePoseWithAction(
            hero.x, hero.y, hero.aimAngle, 1.42f, false,
            hero.activeAction, hero.attackAnimTimer, hero.activeActionDuration,
            hero.comboStep, false, hero.dashTimer > 0f, hero.stats.canFly, hero.hitFlashTimer, animTime
        );
        showcaseRig.render(world3d.modelBatch, world3d.env);
        showcaseRig.renderAfterimages(world3d.modelBatch, world3d.env, combatFx.afterimages, 1.42f);
        world3d.render3DVfxAndSpells(combatFx.telegraphs, combatFx.projectiles, combatFx.vfx3d, combatFx.shards3d, animTime);
        world3d.modelBatch.end();

        stage.getViewport().apply();
        stage.act(dt);
        if (!screenDisposed) stage.draw();
    }

    @Override
    public void resize(int w, int h) {
        world3d.resize(w, h);
        stage.getViewport().update(w, h, true);
    }

    @Override
    public void dispose() {
        if (screenDisposed) return;
        screenDisposed = true;
        stage.dispose();
        world3d.dispose();
    }
}
