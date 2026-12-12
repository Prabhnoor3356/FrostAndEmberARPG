package com.frostember.game.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.frostember.game.FrostEmberGame;
import com.frostember.game.data.RaceSkillDef;
import com.frostember.game.entities.HeroController;
import com.frostember.shared.model.RaceType;
import com.frostember.shared.model.SaveData;
import com.frostember.shared.model.WeaponArchetype;

/**
 * Multi-touch twin-stick action RPG HUD with:
 * - Dynamic left movement joystick (+ WASD keyboard support)
 * - Right aim/attack pad, 4 active skill buttons with cooldown text, Dash, Shield Block/Parry, and Interact
 * - Top status bars (HP, Crimson Shield, Mana, XP, Blue Gems, Race/Hybrid badge, Combo)
 */
public class VirtualControlsHud implements Disposable {
    public interface ActionCallback {
        void onSkillPressed(int slot);
        void onUltimatePressed();
        void onDashPressed();
        void onInteractPressed();
        void onOpenBag();
        void onOpenSkills();
        void onPauseOrMenu();
    }

    public final Stage stage;
    private final FrostEmberGame game;
    private final ActionCallback callback;

    // Movement joystick state
    private int movePointer = -1;
    private final Vector2 joyCenter = new Vector2(150f, 150f);
    private final Vector2 joyKnob = new Vector2(150f, 150f);
    public float moveX = 0f, moveY = 0f;

    // Free-look 3D orbit camera state (consumed & cleared each frame by world screen)
    private int camPointer = -1;
    private float lastCamX = 0f, lastCamY = 0f;
    public float camDeltaYawDeg = 0f;
    public float camDeltaPitchDeg = 0f;
    public boolean resetCamRequested = false;
    private final Actor camOrbitZone;

    // Action hold states
    public boolean attackHeld = false;
    public boolean shieldHeld = false;
    public boolean aimDragging = false;
    public float manualAimAngle = 0f;
    private boolean wasKeyAtk = false;

    // UI references
    private final Label lblNameBadge;
    private final Label lblHpText;
    private final Label lblManaText;
    private final Label lblGems;
    private final Label lblCombo;
    private final Label lblStageInfo;
    private final Label lblFps;
    private final TextButton[] skillBtns = new TextButton[4];
    private final TextButton btnUltimate;
    private final TextButton btnDash;
    private final TextButton btnShield;
    private final TextButton btnAttack;
    private final TextButton btnInteract;
    private final Table rightPad;

    private float hpRatio = 1f, shieldRatio = 0f, manaRatio = 1f, xpRatio = 0f, ultRatio = 0f;

    public VirtualControlsHud(FrostEmberGame game, ActionCallback callback) {
        this.game = game;
        this.callback = callback;
        this.stage = new Stage(new ExtendViewport(1280f, 720f));

        Skin skin = game.ui.skin;

        // Full-screen background free-look 3D orbit zone (captures drag anywhere outside buttons & joystick)
        camOrbitZone = new Actor();
        camOrbitZone.setBounds(0, 0, 1600f, 900f);
        camOrbitZone.addListener(new InputListener() {
            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                if (!game.save.freeOrbitCam) return false;
                if (camPointer != -1 || pointer == movePointer) return false;
                camPointer = pointer;
                lastCamX = x;
                lastCamY = y;
                return true;
            }

            @Override
            public void touchDragged(InputEvent event, float x, float y, int pointer) {
                if (pointer != camPointer || !game.save.freeOrbitCam) return;
                float sens = Math.max(0.4f, Math.min(2.2f, game.save.cameraSensitivity));
                float dx = x - lastCamX;
                float dy = y - lastCamY;
                lastCamX = x;
                lastCamY = y;
                camDeltaYawDeg -= dx * 0.28f * sens;
                camDeltaPitchDeg -= dy * 0.16f * sens;
            }

            @Override
            public void touchUp(InputEvent event, float x, float y, int pointer, int button) {
                if (pointer == camPointer) camPointer = -1;
            }
        });
        stage.addActor(camOrbitZone);

        // Left-bottom dynamic joystick capture zone (leaves upper screen & right half free for camera look)
        Actor joyZone = new Actor();
        joyZone.setBounds(0, 0, 480, 430);
        joyZone.addListener(new InputListener() {
            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                if (movePointer != -1) return false;
                movePointer = pointer;
                joyCenter.set(x, y);
                joyKnob.set(x, y);
                updateJoyVector();
                return true;
            }

            @Override
            public void touchDragged(InputEvent event, float x, float y, int pointer) {
                if (pointer != movePointer) return;
                float maxR = 68f * game.save.joystickScale;
                float dx = x - joyCenter.x;
                float dy = y - joyCenter.y;
                float len = (float) Math.hypot(dx, dy);
                if (len > maxR && len > 0.001f) {
                    dx = dx / len * maxR;
                    dy = dy / len * maxR;
                }
                joyKnob.set(joyCenter.x + dx, joyCenter.y + dy);
                updateJoyVector();
            }

            @Override
            public void touchUp(InputEvent event, float x, float y, int pointer, int button) {
                if (pointer != movePointer) return;
                movePointer = -1;
                moveX = 0f;
                moveY = 0f;
                joyKnob.set(joyCenter);
            }
        });
        stage.addActor(joyZone);

        // Top HUD Table
        Table root = new Table();
        root.setFillParent(true);
        root.setTouchable(Touchable.childrenOnly);
        root.pad(12f);

        Table topLeft = new Table();
        topLeft.setBackground(skin.getDrawable("panel-dark"));
        topLeft.pad(8f, 12f, 8f, 12f);

        lblNameBadge = UiHelper.label(skin, "Lv.1 Warrior", "small", 0xFACC15FF);
        lblHpText = UiHelper.label(skin, "HP 150/150", "small", 0xFCA5A5FF);
        lblManaText = UiHelper.label(skin, "MP 80/80", "small", 0x7DD3FCFF);

        topLeft.add(lblNameBadge).left().colspan(2).row();
        topLeft.add(lblHpText).left().padRight(18f);
        topLeft.add(lblManaText).right().row();

        Table topMid = new Table();
        lblStageInfo = UiHelper.label(skin, "", "small", 0xE2E8F0FF);
        lblCombo = UiHelper.label(skin, "", "default", 0xFB923CFF);
        lblFps = UiHelper.label(skin, "", "small", 0x94A3B8FF);
        topMid.add(lblStageInfo).row();
        topMid.add(lblCombo).row();
        topMid.add(lblFps);

        Table topRight = new Table();
        Table gemPill = new Table();
        gemPill.setBackground(skin.getDrawable("panel-frost"));
        gemPill.pad(6f, 10f, 6f, 10f);
        lblGems = UiHelper.label(skin, "0 Gems", "small", 0x38BDF8FF);
        gemPill.add(new Image(new TextureRegionDrawable(game.sprites.blueGem))).size(20f, 20f).padRight(6f);
        gemPill.add(lblGems);

        TextButton btnCamRst = UiHelper.smallBtn(skin, "CAM", 0x22D3EEFF);
        btnCamRst.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) { resetCamRequested = true; }
        });
        TextButton btnBag = UiHelper.smallBtn(skin, "GEAR", 0xF59E0BFF);
        btnBag.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) { callback.onOpenBag(); }
        });
        TextButton btnSk = UiHelper.smallBtn(skin, "SKILLS", 0x38BDF8FF);
        btnSk.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) { callback.onOpenSkills(); }
        });
        TextButton btnMenu = UiHelper.smallBtn(skin, "MENU", 0xCBD5E1FF);
        btnMenu.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) { callback.onPauseOrMenu(); }
        });

        topRight.add(gemPill).padRight(8f);
        topRight.add(btnCamRst).height(38f).padRight(6f);
        topRight.add(btnBag).height(38f).padRight(6f);
        topRight.add(btnSk).height(38f).padRight(6f);
        topRight.add(btnMenu).height(38f);

        root.add(topLeft).top().left().minWidth(285f);
        root.add(topMid).top().expandX();
        root.add(topRight).top().right().row();

        // Spacer pushing bottom controls down
        root.add().expand().colspan(3).row();

        // Bottom right combat controls
        rightPad = new Table();
        for (int i = 0; i < 4; i++) {
            final int slot = i;
            skillBtns[i] = UiHelper.smallBtn(skin, "S" + (i + 1), 0x38BDF8FF);
            skillBtns[i].addListener(new ClickListener() {
                @Override public void clicked(InputEvent e, float x, float y) { callback.onSkillPressed(slot); }
            });
        }

        btnDash = UiHelper.smallBtn(skin, "DASH", 0xFDE047FF);
        btnDash.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) { callback.onDashPressed(); }
        });

        btnUltimate = UiHelper.smallBtn(skin, "ULT\n0%", 0xC084FCFF);
        btnUltimate.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) { callback.onUltimatePressed(); }
        });

        btnShield = UiHelper.smallBtn(skin, "SHIELD", 0x93C5FDFF);
        btnShield.addListener(new InputListener() {
            @Override public boolean touchDown(InputEvent e, float x, float y, int p, int b) {
                shieldHeld = true;
                return true;
            }
            @Override public void touchUp(InputEvent e, float x, float y, int p, int b) {
                shieldHeld = false;
            }
        });

        btnAttack = UiHelper.coloredBtn(skin, "ATK", 0xF97316FF);
        btnAttack.addListener(new InputListener() {
            private float ox, oy;
            @Override public boolean touchDown(InputEvent e, float x, float y, int p, int b) {
                attackHeld = true;
                aimDragging = false;
                ox = x;
                oy = y;
                return true;
            }
            @Override public void touchDragged(InputEvent e, float x, float y, int p) {
                float dx = x - ox;
                float dy = y - oy;
                if (dx * dx + dy * dy > 144f) {
                    aimDragging = true;
                    manualAimAngle = (float) Math.atan2(dy, dx);
                }
            }
            @Override public void touchUp(InputEvent e, float x, float y, int p, int b) {
                attackHeld = false;
                aimDragging = false;
            }
        });

        btnInteract = UiHelper.smallBtn(skin, "INTERACT", 0x4ADE80FF);
        btnInteract.setVisible(false);
        btnInteract.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) { callback.onInteractPressed(); }
        });

        Table skillArc = new Table();
        skillArc.add(btnInteract).width(150f).height(44f).colspan(5).right().padBottom(8f).row();
        skillArc.add(btnUltimate).size(78f, 62f).pad(4f);
        skillArc.add(skillBtns[0]).size(78f, 62f).pad(4f);
        skillArc.add(skillBtns[1]).size(78f, 62f).pad(4f);
        skillArc.add(skillBtns[2]).size(78f, 62f).pad(4f);
        skillArc.add(skillBtns[3]).size(78f, 62f).pad(4f).row();

        Table bottomCombatRow = new Table();
        bottomCombatRow.add(btnShield).size(86f, 70f).pad(6f);
        bottomCombatRow.add(btnDash).size(86f, 70f).pad(6f);
        bottomCombatRow.add(btnAttack).size(116f, 92f).pad(6f);

        rightPad.add(skillArc).right().row();
        rightPad.add(bottomCombatRow).right();

        root.add().left();
        root.add();
        root.add(rightPad).bottom().right();

        stage.addActor(root);
    }

    private void updateJoyVector() {
        float maxR = 68f * game.save.joystickScale;
        moveX = (joyKnob.x - joyCenter.x) / maxR;
        moveY = (joyKnob.y - joyCenter.y) / maxR;
        float mag = (float) Math.hypot(moveX, moveY);
        if (mag < 0.12f) {
            moveX = 0f;
            moveY = 0f;
        }
    }

    public void setInteractPrompt(String label) {
        if (label == null || label.isEmpty()) {
            btnInteract.setVisible(false);
            btnInteract.setTouchable(Touchable.disabled);
        } else {
            btnInteract.setText(label);
            btnInteract.setVisible(true);
            btnInteract.setTouchable(Touchable.enabled);
        }
    }

    public void setStageInfo(String text) {
        lblStageInfo.setText(text);
    }

    public void update(float dt, HeroController hero, SaveData save) {
        // Keyboard support seamlessly layered alongside mobile touch
        float kx = 0f, ky = 0f;
        if (Gdx.input.isKeyPressed(Input.Keys.A) || Gdx.input.isKeyPressed(Input.Keys.LEFT)) kx -= 1f;
        if (Gdx.input.isKeyPressed(Input.Keys.D) || Gdx.input.isKeyPressed(Input.Keys.RIGHT)) kx += 1f;
        if (Gdx.input.isKeyPressed(Input.Keys.S) || Gdx.input.isKeyPressed(Input.Keys.DOWN)) ky -= 1f;
        if (Gdx.input.isKeyPressed(Input.Keys.W) || Gdx.input.isKeyPressed(Input.Keys.UP)) ky += 1f;
        if (kx != 0f || ky != 0f) {
            float l = (float) Math.hypot(kx, ky);
            moveX = kx / l;
            moveY = ky / l;
        } else if (movePointer == -1) {
            moveX = 0f;
            moveY = 0f;
        }

        if (Gdx.input.isKeyJustPressed(Input.Keys.SPACE)) callback.onDashPressed();
        if (Gdx.input.isKeyJustPressed(Input.Keys.NUM_1)) callback.onSkillPressed(0);
        if (Gdx.input.isKeyJustPressed(Input.Keys.NUM_2)) callback.onSkillPressed(1);
        if (Gdx.input.isKeyJustPressed(Input.Keys.NUM_3)) callback.onSkillPressed(2);
        if (Gdx.input.isKeyJustPressed(Input.Keys.NUM_4)) callback.onSkillPressed(3);
        if (Gdx.input.isKeyJustPressed(Input.Keys.R) || Gdx.input.isKeyJustPressed(Input.Keys.Q)) callback.onUltimatePressed();
        if (Gdx.input.isKeyJustPressed(Input.Keys.E)) callback.onInteractPressed();
        boolean keyAtk = Gdx.input.isKeyPressed(Input.Keys.J) || Gdx.input.isKeyPressed(Input.Keys.ENTER);
        boolean keyBlk = Gdx.input.isKeyPressed(Input.Keys.K) || Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT);
        hero.startBlock(shieldHeld || keyBlk);
        if (keyAtk) {
            attackHeld = true;
        } else if (wasKeyAtk) {
            attackHeld = false;
        }
        wasKeyAtk = keyAtk;

        // Refresh labels
        String hybStr = (save.hybridRune != null && save.hybridRune != save.selectedRace)
            ? " [" + RaceType.getHybridTitle(save.selectedRace, save.hybridRune) + "]"
            : "";
        lblNameBadge.setText("Lv." + save.heroLevel + " " + save.selectedRace.displayName + hybStr);
        lblHpText.setText("HP " + Math.max(0, Math.round(hero.hp)) + "/" + Math.round(hero.maxHp)
            + (hero.bloodShield > 1f ? " (+" + Math.round(hero.bloodShield) + ")" : ""));
        lblManaText.setText("MP " + Math.round(hero.mana) + "/" + Math.round(hero.maxMana));
        lblGems.setText(save.blueGems + " Gems");
        lblCombo.setText(hero.comboCount >= 2 ? "COMBO x" + hero.comboCount : "");
        lblFps.setText(save.showFps ? ("FPS " + Gdx.graphics.getFramesPerSecond()) : "");

        hpRatio = Math.max(0f, Math.min(1f, hero.hp / Math.max(1f, hero.maxHp)));
        shieldRatio = Math.max(0f, Math.min(1f, hero.bloodShield / Math.max(1f, hero.maxHp)));
        manaRatio = Math.max(0f, Math.min(1f, hero.mana / Math.max(1f, hero.maxMana)));
        xpRatio = Math.max(0f, Math.min(1f, save.xp / (float) save.getXpToNextLevel()));
        ultRatio = Math.max(0f, Math.min(1f, hero.awakeningCharge / 100f));

        if (hero.canUseUltimate()) {
            btnUltimate.setText("AWAKEN\nREADY!");
            btnUltimate.setColor(new Color(0xFACC15FF));
        } else {
            btnUltimate.setText("ULT\n" + Math.round(hero.awakeningCharge) + "%");
            btnUltimate.setColor(0.55f, 0.42f, 0.72f, 0.85f);
        }

        RaceSkillDef.SkillInfo[] defs = RaceSkillDef.getSkills(save.selectedRace);
        for (int i = 0; i < 4; i++) {
            float cd = hero.skillCooldowns[i];
            if (cd > 0.05f) {
                skillBtns[i].setText(String.format("%.1fs", cd));
                skillBtns[i].setColor(0.45f, 0.48f, 0.55f, 0.85f);
            } else {
                skillBtns[i].setText(defs[i].shortTag + "\n" + Math.round(defs[i].manaCost) + "MP");
                if (hero.mana < defs[i].manaCost) {
                    skillBtns[i].setColor(0.6f, 0.35f, 0.35f, 0.85f);
                } else {
                    skillBtns[i].setColor(new Color(defs[i].element.colorRgba));
                }
            }
        }

        if (hero.dashCooldown > 0.05f) {
            btnDash.setText(String.format("%.1fs", hero.dashCooldown));
            btnDash.setColor(0.5f, 0.5f, 0.5f, 0.85f);
        } else {
            btnDash.setText("DASH");
            btnDash.setColor(new Color(0xFDE047FF));
        }

        btnShield.setText(hero.blocking ? "GUARDING" : "SHIELD");
        btnShield.setColor(hero.blocking ? new Color(0x38BDF8FF) : new Color(0x93C5FDFF));

        WeaponArchetype wpn = hero.getActiveWeapon(save);
        btnAttack.setText(wpn.isRangedIce() ? "ICE\nCAST" : "MELEE\nATK");

        stage.act(dt);
    }

    public void render() {
        stage.draw();

        // Draw crisp virtual joystick & vitals progress bars over HUD viewport
        SpriteBatch batch = game.batch;
        batch.setProjectionMatrix(stage.getCamera().combined);
        batch.begin();

        TextureRegion px = game.sprites.whitePixel;
        float barX = 16f;
        float barY = stage.getViewport().getWorldHeight() - 106f;
        float barW = 276f;

        // HP Bar + Crimson Shield overlay
        batch.setColor(0.12f, 0.14f, 0.20f, 0.9f);
        batch.draw(px, barX, barY, barW, 10f);
        batch.setColor(0.92f, 0.22f, 0.26f, 1f);
        batch.draw(px, barX, barY, barW * hpRatio, 10f);
        if (shieldRatio > 0f) {
            batch.setColor(0.95f, 0.55f, 0.72f, 0.9f);
            batch.draw(px, barX, barY, barW * Math.min(1f, shieldRatio), 4f);
        }

        // Mana Bar
        batch.setColor(0.12f, 0.14f, 0.20f, 0.9f);
        batch.draw(px, barX, barY - 13f, barW, 8f);
        batch.setColor(0.22f, 0.74f, 0.97f, 1f);
        batch.draw(px, barX, barY - 13f, barW * manaRatio, 8f);

        // XP + Awakening Bars
        batch.setColor(0.10f, 0.12f, 0.16f, 0.9f);
        batch.draw(px, barX, barY - 21f, barW, 5f);
        batch.setColor(0.98f, 0.80f, 0.10f, 1f);
        batch.draw(px, barX, barY - 21f, barW * xpRatio, 5f);

        batch.setColor(0.10f, 0.12f, 0.16f, 0.9f);
        batch.draw(px, barX, barY - 28f, barW, 5f);
        batch.setColor(0.75f, 0.52f, 0.99f, 1f);
        batch.draw(px, barX, barY - 28f, barW * ultRatio, 5f);

        // Left Virtual Joystick visual
        float jR = 68f * game.save.joystickScale;
        float cx = movePointer != -1 ? joyCenter.x : 145f;
        float cy = movePointer != -1 ? joyCenter.y : 145f;
        float kx = movePointer != -1 ? joyKnob.x : cx + moveX * jR * 0.85f;
        float ky = movePointer != -1 ? joyKnob.y : cy + moveY * jR * 0.85f;

        batch.setColor(0.22f, 0.74f, 0.97f, movePointer != -1 ? 0.28f : 0.14f);
        batch.draw(game.sprites.circleGlow, cx - jR, cy - jR, jR * 2f, jR * 2f);
        batch.setColor(0.88f, 0.96f, 1f, movePointer != -1 ? 0.75f : 0.38f);
        batch.draw(game.sprites.circleGlow, kx - 28f, ky - 28f, 56f, 56f);

        batch.setColor(Color.WHITE);
        batch.end();
    }

    public void resize(int w, int h) {
        stage.getViewport().update(w, h, true);
        camOrbitZone.setBounds(0f, 0f, stage.getViewport().getWorldWidth(), stage.getViewport().getWorldHeight());
    }

    @Override
    public void dispose() {
        stage.dispose();
    }
}
