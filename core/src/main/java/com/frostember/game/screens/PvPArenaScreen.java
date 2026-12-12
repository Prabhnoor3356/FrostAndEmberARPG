package com.frostember.game.screens;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.*;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.frostember.game.FrostEmberGame;
import com.frostember.game.assets.ProceduralAudio;
import com.frostember.game.data.RaceSkillDef;
import com.frostember.game.entities.CombatFxHelper;
import com.frostember.game.entities.HeroController;
import com.frostember.game.graphics3d.Hero3DRig;
import com.frostember.game.graphics3d.World3DRenderer;
import com.frostember.game.net.MultiplayerClient;
import com.frostember.game.ui.UiHelper;
import com.frostember.game.ui.VirtualControlsHud;
import com.frostember.shared.model.*;
import com.frostember.shared.net.ArenaServer;
import com.frostember.shared.net.Protocol;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Online Multiplayer Lobby + Live PvP Arena:
 * - Connects to dedicated ArenaServer (or hosts local/LAN ArenaServer on-device)
 * - Random seeded arena map per match
 * - Spawns random non-gun Melee / Fire-Melee / Ice-Magic / Shield drops every 30s
 * - Real-time PvP sync, kill feed, scoreboard, and Blue Gem rewards
 */
public class PvPArenaScreen extends ScreenAdapter {
    private static final float TILE = Protocol.TILE_SIZE;

    private final FrostEmberGame game;
    private final MultiplayerClient client = new MultiplayerClient();
    private final HeroController hero;
    private final CombatFxHelper fx;
    private final World3DRenderer world3d;
    private final Map<Integer, Hero3DRig> playerRigs = new HashMap<>();
    private final Vector2 tmpProj = new Vector2();
    private final Vector2 moveWorld = new Vector2();

    private Stage lobbyStage;
    private VirtualControlsHud hud;
    private Label lblLobbyStatus;
    private TextField tfHost, tfPort, tfName;
    private boolean inArena = false;
    private boolean screenDisposed = false;

    private ArenaMapLayout arenaMap;
    private float animTime = 0f;
    private float stateSendAccum = 0f;
    private float pingAccum = 0f;
    private MultiplayerClient.RemoteDrop nearDrop = null;

    // Local temporary PvP weapon override when picking up 30s arena drops
    private WeaponArchetype arenaWeaponOverride = null;
    private Rarity arenaWeaponRarity = Rarity.UNCOMMON;
    private int arenaWeaponVariant = 0;
    private String arenaWeaponTitle = null;
    private int localKillsLast = 0;
    private int localStreak = 0;
    private String killstreakText = "";
    private float killstreakTimer = 0f;

    public PvPArenaScreen(FrostEmberGame game) {
        this.game = game;
        this.hero = new HeroController(game.save);
        this.fx = new CombatFxHelper(game);
        this.world3d = new World3DRenderer(game.assets3d);
        this.world3d.setBiomeAtmosphere(5);

        buildLobbyUi();
        buildArenaHud();
    }

    private void buildLobbyUi() {
        lobbyStage = new Stage(new ExtendViewport(1280f, 720f));
        Skin skin = game.ui.skin;

        Table root = new Table();
        root.setFillParent(true);
        root.pad(28f);

        Table card = new Table();
        card.setBackground(skin.getDrawable("panel-frost"));
        card.pad(24f);

        card.add(UiHelper.label(skin, "MULTIPLAYER PVP ARENA", "large", 0xF97316FF)).colspan(2).padBottom(6f).row();
        card.add(UiHelper.label(
            skin,
            "Random Map  |  30s Random Weapon Drops  |  6 Races & Ice/Fire Melee Combat",
            "small", 0x38BDF8FF
        )).colspan(2).padBottom(18f).row();

        tfName = new TextField(game.save.playerName, skin);
        tfHost = new TextField(game.save.serverHost, skin);
        tfPort = new TextField(String.valueOf(game.save.serverPort), skin);

        card.add(UiHelper.label(skin, "Hero Name:", "default", 0xE2E8F0FF)).left().padRight(12f).padBottom(10f);
        card.add(tfName).growX().height(42f).padBottom(10f).row();

        card.add(UiHelper.label(skin, "Server IP / Host:", "default", 0xE2E8F0FF)).left().padRight(12f).padBottom(10f);
        card.add(tfHost).growX().height(42f).padBottom(10f).row();

        card.add(UiHelper.label(skin, "Server Port:", "default", 0xE2E8F0FF)).left().padRight(12f).padBottom(12f);
        card.add(tfPort).growX().height(42f).padBottom(12f).row();

        String ipHint = game.bridge != null ? game.bridge.getLocalIpHint() : "127.0.0.1";
        lblLobbyStatus = UiHelper.label(
            skin,
            "Device IP hint: " + ipHint + "  |  Race: " + game.save.selectedRace.displayName,
            "small", 0x94A3B8FF
        );
        lblLobbyStatus.setWrap(true);
        card.add(lblLobbyStatus).colspan(2).growX().padBottom(16f).row();

        TextButton btnJoin = UiHelper.coloredBtn(skin, "JOIN ONLINE SERVER", 0x38BDF8FF);
        btnJoin.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                applyInputsToSave();
                client.connect(game.save.serverHost, game.save.serverPort, game.save);
            }
        });

        TextButton btnHost = UiHelper.coloredBtn(skin, "HOST LOCAL/LAN SERVER & JOIN", 0xF97316FF);
        btnHost.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                applyInputsToSave();
                if (game.localHostedServer == null || !game.localHostedServer.isRunning()) {
                    game.localHostedServer = new ArenaServer(game.save.serverPort, true);
                    game.localHostedServer.startInBackground();
                }
                client.connect("127.0.0.1", game.save.serverPort, game.save);
            }
        });

        TextButton btnBack = UiHelper.smallBtn(skin, "BACK TO MENU", 0x94A3B8FF);
        btnBack.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                client.disconnect();
                game.setScreen(new MainMenuScreen(game));
                dispose();
            }
        });

        Table rowBtns = new Table();
        rowBtns.add(btnJoin).growX().height(64f).padRight(12f);
        rowBtns.add(btnHost).growX().height(64f);
        card.add(rowBtns).colspan(2).growX().padBottom(12f).row();
        card.add(btnBack).colspan(2).width(220f).height(44f);

        root.add(card).width(780f);
        lobbyStage.addActor(root);
    }

    private void applyInputsToSave() {
        String nm = tfName.getText().trim();
        if (!nm.isEmpty()) game.save.playerName = nm;
        String h = tfHost.getText().trim();
        if (!h.isEmpty()) game.save.serverHost = h;
        try { game.save.serverPort = Integer.parseInt(tfPort.getText().trim()); } catch (Exception ignored) {}
        game.saveProgress();
    }

    private void buildArenaHud() {
        hud = new VirtualControlsHud(game, new VirtualControlsHud.ActionCallback() {
            @Override public void onSkillPressed(int slot) {
                if (!inArena || !hero.canCastSkill(slot, game.save)) return;
                RaceSkillDef.SkillInfo info = hero.consumeSkillCast(slot, game.save);
                hero.addAwakening(12f);
                if (game.save.selectedRace == RaceType.ANGEL && slot == 1) {
                    hero.healWithOverhealShield(hero.maxHp * 0.2f);
                }
                if ((game.save.selectedRace == RaceType.SHARK && slot == 1)
                    || (game.save.selectedRace == RaceType.VAMPIRE && slot == 0)
                    || (game.save.selectedRace == RaceType.RABBIT && slot == 0)) {
                    hero.dashDirX = (float) Math.cos(hero.aimAngle);
                    hero.dashDirY = (float) Math.sin(hero.aimAngle);
                    hero.dashTimer = 0.16f;
                    hero.invulnTimer = 0.22f;
                }
                HeroController.ActionAnimKind act = info.element == ElementType.ICE_MAGIC
                    ? HeroController.ActionAnimKind.STAFF_SUMMON
                    : (slot >= 2 ? HeroController.ActionAnimKind.WHIRLWIND_SPIN : HeroController.ActionAnimKind.LEAP_SLAM);
                hero.triggerAction(act, 0.45f);
                float deg = (float) Math.toDegrees(hero.aimAngle);
                fx.spawnVfx3D(
                    info.element == ElementType.ICE_MAGIC ? com.frostember.game.entities.GameEntities.Vfx3DEffect.Kind.ICE_ERUPTION : com.frostember.game.entities.GameEntities.Vfx3DEffect.Kind.FIRE_PILLAR,
                    hero.x, hero.y, 0.05f, deg, 0f, 0.7f, 2.2f, 0.45f, 340f, info.element.colorRgba, false
                );
                fx.spawnShards3D(hero.x, hero.y, 1.1f, 12, 230f, info.element.colorRgba, 0.55f);
                client.sendAttack(hero.aimAngle, slot + 1, info.element, info.radiusOrRange, 28f * info.damageMult);
            }

            @Override public void onUltimatePressed() {
                if (!inArena || !hero.canUseUltimate()) return;
                hero.awakeningCharge = 0f;
                hero.invulnTimer = Math.max(hero.invulnTimer, 1.0f);
                hero.triggerAction(HeroController.ActionAnimKind.ULTIMATE_ASCEND, 0.70f);
                fx.spawnHdVfx(24 + game.save.selectedRace.ordinal(), hero.x, hero.y, 460f, 0f, 0.55f, game.save.selectedRace.colorRgba);
                ElementType ultEl = (game.save.selectedRace == RaceType.MAGE || game.save.selectedRace == RaceType.ANGEL)
                    ? ElementType.ICE_MAGIC : ElementType.FIRE_MELEE;
                fx.spawnVfx3D(com.frostember.game.entities.GameEntities.Vfx3DEffect.Kind.DOME_BURST, hero.x, hero.y, 0.05f, 0f, 0f, 1.0f, 4.5f, 0.68f, 220f, ultEl.colorRgba, false);
                fx.spawnVfx3D(com.frostember.game.entities.GameEntities.Vfx3DEffect.Kind.VORTEX_TORNADO, hero.x, hero.y, 0.05f, 0f, 0f, 1.1f, 3.4f, 0.72f, 520f, 0xFACC15FF, false);
                fx.spawnShards3D(hero.x, hero.y, 1.5f, 22, 300f, ultEl.colorRgba, 0.75f);
                client.sendAttack(hero.aimAngle, 4, ultEl, 250f, 62f);
                fx.addFloatingText("AWAKENING!", hero.x, hero.y + 42f, 0xFACC15FF, 1.45f);
            }

            @Override public void onDashPressed() {
                if (!inArena) return;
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
                if (inArena && nearDrop != null) {
                    client.sendPickup(nearDrop.dropId);
                    if (nearDrop.item.slot == GearSlot.WEAPON) {
                        arenaWeaponOverride = nearDrop.item.archetype;
                        arenaWeaponRarity = nearDrop.item.rarity;
                        arenaWeaponVariant = nearDrop.item.visualVariant;
                        arenaWeaponTitle = nearDrop.item.name;
                    }
                    game.audio.play(ProceduralAudio.Sfx.LEVEL_UP);
                    String msg = nearDrop.item.slot == GearSlot.SHIELD
                        ? ("SHIELD UPGRADE: " + nearDrop.item.name)
                        : ("EQUIPPED: " + nearDrop.item.name);
                    fx.addFloatingText(msg, hero.x, hero.y + 34f, nearDrop.item.rarity.colorRgba, 1.2f);
                }
            }

            @Override public void onOpenBag() {
                fx.addFloatingText("Grab 30s Arena Drops to upgrade weapons!", hero.x, hero.y + 34f, 0x38BDF8FF, 1.1f);
            }
            @Override public void onOpenSkills() {
                fx.addFloatingText("Skills & Ultimates ready in HUD!", hero.x, hero.y + 34f, 0xFACC15FF, 1.1f);
            }

            @Override public void onPauseOrMenu() {
                client.disconnect();
                inArena = false;
                Gdx.input.setInputProcessor(lobbyStage);
            }
        });
    }

    @Override
    public void show() {
        Gdx.input.setInputProcessor(inArena ? hud.stage : lobbyStage);
    }

    @Override
    public void render(float dt) {
        if (screenDisposed) return;
        animTime += dt;

        if (!inArena) {
            if (client.localPlayerId > 0 && client.mapReloadQueue.poll() != null) {
                enterArenaWithMap();
            } else {
                lblLobbyStatus.setText(
                    "Status: " + client.statusText
                    + "   |   Device IP: " + (game.bridge != null ? game.bridge.getLocalIpHint() : "127.0.0.1")
                );
            }
            Gdx.gl.glClearColor(0.04f, 0.07f, 0.12f, 1f);
            Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
            Texture bg = game.assets3d != null ? game.assets3d.getBackdrop(7) : null;
            if (bg != null) {
                game.batch.setProjectionMatrix(lobbyStage.getCamera().combined);
                game.batch.begin();
                game.batch.setColor(0.68f, 0.72f, 0.85f, 0.94f);
                game.batch.draw(bg, 0f, 0f, lobbyStage.getViewport().getWorldWidth(), lobbyStage.getViewport().getWorldHeight());
                game.batch.setColor(Color.WHITE);
                game.batch.end();
            }
            lobbyStage.act(dt);
            if (!screenDisposed) lobbyStage.draw();
            return;
        }

        // Check if match rotated to a new random map seed
        if (client.mapReloadQueue.poll() != null) {
            enterArenaWithMap();
        }
        String endMsg = client.matchEndQueue.poll();
        if (endMsg != null) {
            String[] p = endMsg.split("\\|");
            String winner = p.length > 0 ? p[0] : "Champion";
            int reward = 40;
            if (p.length > 1) {
                try { reward = Integer.parseInt(p[1]); } catch (Exception ignored) {}
            }
            game.save.blueGems += reward;
            if (winner.equals(game.save.playerName)) game.save.pvpWins++;
            game.saveProgress();
            fx.addFloatingText("WINNER: " + winner + " (+" + reward + " GEMS!)", hero.x, hero.y + 44f, 0xFACC15FF, 1.45f);
            game.audio.play(ProceduralAudio.Sfx.LEVEL_UP);
        }

        tickArena(dt);

        Gdx.gl.glClearColor(0.06f, 0.08f, 0.13f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
        renderArenaWorld();
        hud.render();
        renderArenaOverlays();
    }

    private void enterArenaWithMap() {
        inArena = true;
        arenaMap = new ArenaMapLayout(client.mapSeed);
        playerRigs.clear();
        world3d.setBiomeAtmosphere(5);
        world3d.buildMapChunks(arenaMap.size, arenaMap.size, 5, (tx, ty) -> {
            int t = arenaMap.tiles[ty][tx];
            if (t == ArenaMapLayout.TILE_WALL) return 2;
            if (t == ArenaMapLayout.TILE_PILLAR) return 3;
            if (t == ArenaMapLayout.TILE_ICE_PATCH) return 4;
            return 1;
        });
        arenaWeaponOverride = null;
        arenaWeaponVariant = 0;
        arenaWeaponTitle = null;
        localKillsLast = 0;
        localStreak = 0;
        hero.x = arenaMap.size * 0.5f * TILE;
        hero.y = arenaMap.size * 0.5f * TILE;
        game.hdAssets.playMusic("bgm_pvp");
        Gdx.input.setInputProcessor(hud.stage);
    }

    private void tickArena(float dt) {
        hud.update(dt, hero, game.save);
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

        // Sync local HP/Mana & position from authoritative server snapshot
        if (killstreakTimer > 0f) killstreakTimer -= dt;
        MultiplayerClient.RemotePlayer me = client.players.get(client.localPlayerId);
        if (me != null) {
            hero.hp = me.hp;
            hero.maxHp = Math.max(1f, me.maxHp);
            hero.mana = me.mana;
            hero.maxMana = Math.max(1f, me.maxMana);
            if (me.hp <= 0f) localStreak = 0;
            if (me.kills > localKillsLast) {
                int gained = me.kills - localKillsLast;
                localKillsLast = me.kills;
                localStreak += gained;
                hero.addAwakening(25f);
                if (localStreak >= 2) {
                    killstreakText = localStreak == 2 ? "DOUBLE KILL!"
                        : (localStreak == 3 ? "TRIPLE KILL!"
                        : (localStreak == 4 ? "RAMPAGE!" : "FROSTFIRE GODLIKE!"));
                    killstreakTimer = 2.8f;
                    game.audio.play(ProceduralAudio.Sfx.LEVEL_UP);
                }
            }
            if (me.hp > 0f && Math.hypot(me.x - hero.x, me.y - hero.y) > 170f) {
                hero.x = me.x;
                hero.y = me.y;
            }
        }

        boolean alive = me == null || me.hp > 0f;
        world3d.transformJoystickToWorld(hud.moveX, hud.moveY, moveWorld);
        if (alive) {
            float spd = hero.dashTimer > 0f ? hero.getEffectiveMoveSpeed() * 2.85f : hero.getEffectiveMoveSpeed();
            float vx = hero.dashTimer > 0f ? hero.dashDirX * spd : moveWorld.x * spd;
            float vy = hero.dashTimer > 0f ? hero.dashDirY * spd : moveWorld.y * spd;
            float nx = hero.x + vx * dt;
            float ny = hero.y + vy * dt;
            if (!arenaMap.isSolidWorld(nx, hero.y)) hero.x = nx;
            if (!arenaMap.isSolidWorld(hero.x, ny)) hero.y = ny;

            // Aim
            if (hud.aimDragging) {
                hero.aimAngle = hud.manualAimAngle - (float) Math.toRadians(world3d.camYawDeg);
            } else if (game.save.autoAimAssist) {
                MultiplayerClient.RemotePlayer nearest = null;
                float best = 360f;
                for (MultiplayerClient.RemotePlayer rp : client.players.values()) {
                    if (rp.id == client.localPlayerId || rp.hp <= 0f) continue;
                    float d = (float) Math.hypot(rp.x - hero.x, rp.y - hero.y);
                    if (d < best) { best = d; nearest = rp; }
                }
                if (nearest != null) {
                    hero.aimAngle = (float) Math.atan2(nearest.y - hero.y, nearest.x - hero.x);
                } else if (moveWorld.len2() > 0.01f) {
                    hero.aimAngle = (float) Math.atan2(moveWorld.y, moveWorld.x);
                }
            } else if (moveWorld.len2() > 0.01f) {
                hero.aimAngle = (float) Math.atan2(moveWorld.y, moveWorld.x);
            }

            if (hud.attackHeld && hero.basicAtkCooldown <= 0f) {
                WeaponArchetype wpn = getActiveArenaWeapon();
                hero.basicAtkCooldown = Math.max(0.22f, 0.50f / (hero.getEffectiveAttackSpeed() * wpn.baseAttackSpeed));
                HeroController.ActionAnimKind atkAct = (hero.comboStep % 2 == 1)
                    ? HeroController.ActionAnimKind.SLASH_1
                    : HeroController.ActionAnimKind.SLASH_0;
                hero.triggerAction(atkAct, 0.24f);
                hero.comboStep = (hero.comboStep + 1) % 3;
                hero.addAwakening(5f);
                fx.spawnVfx3D(
                    com.frostember.game.entities.GameEntities.Vfx3DEffect.Kind.SLASH_CRESCENT,
                    hero.x, hero.y, 1.35f, (float) Math.toDegrees(hero.aimAngle),
                    atkAct == HeroController.ActionAnimKind.SLASH_1 ? 165f : 12f,
                    0.8f, 1.65f, 0.24f, 460f, wpn.defaultElement.colorRgba, false
                );
                float baseDmg = (wpn.isRangedIce() ? hero.stats.magic : hero.getEffectiveAttack()) * 0.45f * wpn.damageCoefficient;
                client.sendAttack(hero.aimAngle, 0, wpn.defaultElement, wpn.baseRange, baseDmg);
            }
        }

        // Check nearby 30s weapon drops
        nearDrop = null;
        for (MultiplayerClient.RemoteDrop d : client.drops.values()) {
            if (Math.hypot(d.x - hero.x, d.y - hero.y) < 72f) {
                nearDrop = d;
                break;
            }
        }
        hud.setInteractPrompt(nearDrop != null ? "PICK UP " + nearDrop.item.name.toUpperCase() : null);

        // Drain server VFX & Hit events
        MultiplayerClient.FxEvent fxe;
        while ((fxe = client.fxEvents.poll()) != null) {
            fx.spawnAttackVisual(fxe.x, fxe.y, fxe.angle, fxe.element, fxe.radius);
        }
        MultiplayerClient.HitEvent he;
        while ((he = client.hitEvents.poll()) != null) {
            MultiplayerClient.RemotePlayer tgt = client.players.get(he.targetId);
            if (tgt != null) {
                tgt.hitFlashTimer = 0.14f;
                int col = he.crit ? 0xFACC15FF : (he.chill ? 0x5CE1FFFF : (he.burn ? 0xFF7030FF : 0xFFFFFFCC));
                fx.addFloatingText(
                    Math.round(he.damage) + (he.crit ? "!" : ""),
                    tgt.x, tgt.y + 26f, col, he.crit ? 1.25f : 1.0f
                );
                if (he.targetId == client.localPlayerId) {
                    game.triggerHaptic(18);
                    fx.addShake(3.5f, 0.12f);
                }
            }
        }

        for (MultiplayerClient.RemotePlayer rp : client.players.values()) {
            if (rp.hitFlashTimer > 0f) rp.hitFlashTimer -= dt;
        }

        // Update decorative projectiles
        java.util.Iterator<com.frostember.game.entities.GameEntities.ProjectileEntity> pit = fx.projectiles.iterator();
        while (pit.hasNext()) {
            com.frostember.game.entities.GameEntities.ProjectileEntity p = pit.next();
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.life -= dt;
            if (arenaMap.isSolidWorld(p.x, p.y) || p.life <= 0f) pit.remove();
        }
        fx.updateVfx(dt);

        // Send state updates at 20Hz
        stateSendAccum += dt;
        if (stateSendAccum >= 0.05f) {
            stateSendAccum = 0f;
            client.sendState(
                hero.x, hero.y, hero.aimAngle, moveWorld.x, moveWorld.y,
                hero.blocking, hero.dashTimer > 0f, hero.stats.canFly, getActiveArenaWeapon()
            );
        }
        pingAccum += dt;
        if (pingAccum >= 2.0f) {
            pingAccum = 0f;
            client.sendPing();
        }

        String wpnLabel = arenaWeaponTitle != null ? arenaWeaponTitle : getActiveArenaWeapon().title;
        hud.setStageInfo(
            String.format("PVP ARENA | Next Weapon Drop: %.0fs | Wpn: %s | Ping: %dms",
                client.dropCountdown, wpnLabel, client.pingMs)
        );

        world3d.updateOrbitCamera(hero.x, hero.y, game.save.cameraZoom, game.save.cameraPitchDeg, world3d.camYawDeg, 0f, 0f, arenaMap::isSolidWorld);
    }

    private WeaponArchetype getActiveArenaWeapon() {
        return arenaWeaponOverride != null ? arenaWeaponOverride : hero.getActiveWeapon(game.save);
    }

    private Hero3DRig getOrCreatePlayerRig(MultiplayerClient.RemotePlayer rp) {
        Hero3DRig rig = playerRigs.get(rp.id);
        if (rig == null) {
            rig = new Hero3DRig(game.assets3d);
            playerRigs.put(rp.id, rig);
        }
        return rig;
    }

    private void renderArenaWorld() {
        // Prepare all combatants' 3D articulated poses
        for (MultiplayerClient.RemotePlayer rp : client.players.values()) {
            if (rp.hp <= 0f) continue;
            boolean isSelf = rp.id == client.localPlayerId;
            float rx = isSelf ? hero.x : rp.x;
            float ry = isSelf ? hero.y : rp.y;
            float aim = isSelf ? hero.aimAngle : rp.aimAngle;
            boolean blk = isSelf ? hero.blocking : rp.blocking;
            boolean dash = isSelf ? hero.dashTimer > 0f : rp.dashing;
            boolean fly = isSelf ? hero.stats.canFly : rp.flying;
            WeaponArchetype wpn = isSelf ? getActiveArenaWeapon() : rp.weaponArch;
            int wVar = isSelf ? arenaWeaponVariant : rp.weaponRarity.ordinal();
            boolean mv = isSelf && (Math.abs(hud.moveX) > 0.1f || Math.abs(hud.moveY) > 0.1f);
            float atkT = isSelf ? hero.attackAnimTimer : 0f;

            Hero3DRig rig = getOrCreatePlayerRig(rp);
            rig.syncEquipment(
                rp.race, 1, wpn, wVar,
                isSelf ? arenaWeaponRarity : rp.weaponRarity,
                isSelf ? game.save.equipped.get(GearSlot.SHIELD) : null
            );
            boolean selfMoving = isSelf && moveWorld.len2() > 0.01f;
            rig.updatePoseWithAction(
                rx, ry, aim, 1.0f,
                isSelf ? selfMoving : mv,
                isSelf ? hero.activeAction : HeroController.ActionAnimKind.NONE,
                atkT, isSelf ? hero.activeActionDuration : 0.24f, hero.comboStep,
                blk, dash, fly, rp.hitFlashTimer, animTime
            );
        }

        world3d.configureFrameLights(
            game.save.realTimeShadows, game.save.dynamicLights, game.save.nightVision,
            hero.x, hero.y, getActiveArenaWeapon().defaultElement, animTime
        );
        for (MultiplayerClient.RemoteDrop d : client.drops.values()) {
            world3d.pushPointLight(d.x, d.y, 2.2f, 0.98f, 0.78f, 0.22f, 26f);
        }

        // 1. Shadow Pass
        if (world3d.beginShadowPass()) {
            world3d.renderVisibleChunks(world3d.shadowBatch, hero.x, hero.y, true);
            for (MultiplayerClient.RemotePlayer rp : client.players.values()) {
                if (rp.hp > 0f) {
                    Hero3DRig rig = playerRigs.get(rp.id);
                    if (rig != null) rig.render(world3d.shadowBatch, world3d.env);
                }
            }
            world3d.endShadowPass();
        }

        Color clr = world3d.getClearColor();
        Gdx.gl.glViewport(0, 0, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
        Gdx.gl.glClearColor(clr.r, clr.g, clr.b, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);

        // 2. Full 3D Colosseum Pass (360 SkyDome + Arena + 30s Random Drops + 3D Combatants + 3D Volumetric VFX)
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
        world3d.modelBatch.begin(world3d.cam);
        world3d.renderSkyDome();
        world3d.renderVisibleChunks(world3d.modelBatch, hero.x, hero.y, false);
        for (MultiplayerClient.RemoteDrop d : client.drops.values()) {
            world3d.renderFloorLoot3D(d.x, d.y, d.item, 0, animTime + d.dropId, animTime);
        }
        for (MultiplayerClient.RemotePlayer rp : client.players.values()) {
            if (rp.hp > 0f) {
                Hero3DRig rig = playerRigs.get(rp.id);
                if (rig != null) {
                    rig.render(world3d.modelBatch, world3d.env);
                    if (rp.id == client.localPlayerId) {
                        rig.renderAfterimages(world3d.modelBatch, world3d.env, fx.afterimages, 1.0f);
                    }
                }
            }
        }
        world3d.render3DVfxAndSpells(fx.telegraphs, fx.projectiles, fx.vfx3d, fx.shards3d, animTime);
        world3d.modelBatch.end();
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);

        SpriteBatch batch = game.batch;
        hud.stage.getViewport().apply();

        // 4. 1440p Projected Overhead Player Nameplates, Drop Rarity Tags, and Combat Numbers
        batch.setProjectionMatrix(hud.stage.getCamera().combined);
        batch.begin();
        for (MultiplayerClient.RemoteDrop d : client.drops.values()) {
            world3d.projectToStage(d.x, 3.0f, d.y, hud.stage, tmpProj);
            if (tmpProj.x < -200f) continue;
            String lbl = d.item.rarity.label + " " + d.item.name;
            game.ui.fontSmall.setColor(new Color(d.item.rarity.colorRgba));
            game.ui.fontSmall.draw(batch, lbl, tmpProj.x - lbl.length() * 4.2f, tmpProj.y);
        }
        for (MultiplayerClient.RemotePlayer rp : client.players.values()) {
            if (rp.hp <= 0f) continue;
            boolean isSelf = rp.id == client.localPlayerId;
            float rx = isSelf ? hero.x : rp.x;
            float ry = isSelf ? hero.y : rp.y;
            world3d.projectToStage(rx, 4.1f, ry, hud.stage, tmpProj);
            if (tmpProj.x < -200f) continue;

            float hpW = 64f;
            float hpPct = Math.max(0f, rp.hp / Math.max(1f, rp.maxHp));
            batch.setColor(0.08f, 0.08f, 0.14f, 0.88f);
            batch.draw(game.sprites.whitePixel, tmpProj.x - hpW * 0.5f - 1f, tmpProj.y - 1f, hpW + 2f, 7f);
            batch.setColor(isSelf ? new Color(0x4ADE80FF) : new Color(0xFB7185FF));
            batch.draw(game.sprites.whitePixel, tmpProj.x - hpW * 0.5f, tmpProj.y, hpW * hpPct, 5f);

            String tag = rp.name + " [" + rp.kills + "]";
            game.ui.fontSmall.setColor(isSelf ? new Color(0x4ADE80FF) : Color.WHITE);
            game.ui.fontSmall.draw(batch, tag, tmpProj.x - tag.length() * 4.2f, tmpProj.y + 24f);
        }
        fx.renderProjectedVfxAndTexts(batch, hud.stage, world3d, game.save.cameraZoom);
        batch.end();
    }

    private void renderArenaOverlays() {
        SpriteBatch batch = game.batch;
        batch.setProjectionMatrix(hud.stage.getCamera().combined);
        batch.begin();

        float sw = hud.stage.getViewport().getWorldWidth();
        float sh = hud.stage.getViewport().getWorldHeight();

        // Top-right Scoreboard & Kill Feed
        List<MultiplayerClient.RemotePlayer> sorted = new ArrayList<>(client.players.values());
        sorted.sort(Comparator.comparingInt((MultiplayerClient.RemotePlayer p) -> p.kills).reversed());

        float sbX = sw - 235f;
        float sbY = sh - 80f;
        batch.setColor(0.05f, 0.08f, 0.14f, 0.78f);
        batch.draw(game.sprites.whitePixel, sbX - 8f, sbY - 125f, 228f, 136f);

        game.ui.fontSmall.setColor(new Color(0xFACC15FF));
        game.ui.fontSmall.draw(batch, "ARENA SCOREBOARD", sbX, sbY);
        int row = 0;
        for (MultiplayerClient.RemotePlayer rp : sorted) {
            if (row >= 5) break;
            game.ui.fontSmall.setColor(rp.id == client.localPlayerId ? new Color(0x4ADE80FF) : Color.WHITE);
            game.ui.fontSmall.draw(batch, (row + 1) + ". " + rp.name + "  " + rp.kills + "K/" + rp.deaths + "D", sbX, sbY - 22f - row * 20f);
            row++;
        }

        // Left-top Kill & Drop Feed
        int fy = 0;
        for (String msg : client.feedMessages) {
            game.ui.fontSmall.setColor(new Color(0x38BDF8FF));
            game.ui.fontSmall.draw(batch, msg, 24f, sh - 135f - fy * 20f);
            fy++;
        }

        // Minimap showing arena, enemies, and glowing 30s drops
        float mw = 112f;
        float mx = sw - mw - 18f;
        float my = sh - 332f;
        batch.setColor(0.04f, 0.06f, 0.12f, 0.8f);
        batch.draw(game.sprites.whitePixel, mx, my, mw, mw);
        float scale = mw / (arenaMap.size * TILE);
        for (MultiplayerClient.RemoteDrop d : client.drops.values()) {
            batch.setColor(new Color(d.item.rarity.colorRgba));
            batch.draw(game.sprites.whitePixel, mx + d.x * scale - 3f, my + d.y * scale - 3f, 7f, 7f);
        }
        for (MultiplayerClient.RemotePlayer rp : client.players.values()) {
            if (rp.hp <= 0f) continue;
            batch.setColor(rp.id == client.localPlayerId ? Color.CYAN : Color.RED);
            float px = rp.id == client.localPlayerId ? hero.x : rp.x;
            float py = rp.id == client.localPlayerId ? hero.y : rp.y;
            batch.draw(game.sprites.whitePixel, mx + px * scale - 2f, my + py * scale - 2f, 5f, 5f);
        }

        if (killstreakTimer > 0f && !killstreakText.isEmpty()) {
            game.ui.fontLarge.setColor(new Color(0xFACC15FF));
            game.ui.fontLarge.draw(batch, killstreakText, sw * 0.5f - 140f, sh - 115f);
        }

        batch.setColor(Color.WHITE);
        batch.end();
    }

    @Override
    public void resize(int w, int h) {
        world3d.resize(w, h);
        lobbyStage.getViewport().update(w, h, true);
        hud.resize(w, h);
    }

    @Override
    public void dispose() {
        if (screenDisposed) return;
        screenDisposed = true;
        playerRigs.clear();
        client.disconnect();
        lobbyStage.dispose();
        hud.dispose();
        world3d.dispose();
        game.assets3d.clearTextureCache();
    }
}
