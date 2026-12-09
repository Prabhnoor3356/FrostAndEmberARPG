package com.frostember.game.screens;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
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
import com.frostember.game.world.DungeonMap;
import com.frostember.shared.model.*;
import com.frostember.shared.net.Protocol;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Full 12-level Story Mode Dungeon crawler with procedural connected rooms,
 * wave encounters, shrines, chests, Boss telegraphed AoEs, loot drops, and minimap.
 */
public class DungeonScreen extends ScreenAdapter {
    private static final float TILE = Protocol.TILE_SIZE;

    private final FrostEmberGame game;
    private final StoryCampaignData.LevelConfig levelCfg;
    private final DungeonMap map;
    private final OrthographicCamera worldCam;
    private final ExtendViewport worldViewport;
    private final HeroController hero;
    private final CombatFxHelper fx;
    private final VirtualControlsHud hud;
    private final HeroInspectModal inspectModal;
    private final Random rng = new Random();

    private final List<GameEntities.EnemyEntity> enemies = new ArrayList<>();
    private final List<GameEntities.FloorLootEntity> floorLoot = new ArrayList<>();
    private final List<GameEntities.ShrineEntity> shrines = new ArrayList<>();

    private DungeonMap.Room activeCombatRoom = null;
    private GameEntities.EnemyEntity activeBoss = null;
    private GameEntities.ShrineEntity nearInteractable = null;

    private boolean stageEnded = false;
    private boolean victory = false;
    private boolean paused = false;
    private float animTime = 0f;
    private int gemsEarnedThisRun = 0;
    private int killsThisRun = 0;

    public DungeonScreen(FrostEmberGame game, int levelNumber) {
        this.game = game;
        this.levelCfg = StoryCampaignData.getLevel(levelNumber);
        this.map = new DungeonMap(levelNumber, System.nanoTime());
        this.worldCam = new OrthographicCamera();
        this.worldViewport = new ExtendViewport(960f / game.save.cameraZoom, 560f / game.save.cameraZoom, worldCam);
        this.hero = new HeroController(game.save);
        this.hero.x = map.startRoom.centerWorldX();
        this.hero.y = map.startRoom.centerWorldY();
        this.fx = new CombatFxHelper(game);
        this.inspectModal = new HeroInspectModal(game, () -> hero.recomputeFromSave(game.save, false));

        populateShrinesAndChests();

        this.hud = new VirtualControlsHud(game, new VirtualControlsHud.ActionCallback() {
            @Override public void onSkillPressed(int slot) {
                if (!paused && !stageEnded && hero.canCastSkill(slot, game.save)) {
                    fx.performHeroSkill(slot, hero, game.save, enemies, DungeonScreen.this::onHeroHitEnemy);
                }
            }
            @Override public void onDashPressed() {
                if (!paused && !stageEnded && hero.tryDash(hud.moveX, hud.moveY, game.save)) {
                    game.audio.play(ProceduralAudio.Sfx.DASH);
                    fx.spawnParticles(hero.x, hero.y, 10, 0x38BDF8FF, 120f, 5f);
                }
            }
            @Override public void onInteractPressed() {
                interactWithNearby();
            }
            @Override public void onOpenBag() {
                if (activeCombatRoom == null) inspectModal.show(hud.stage, HeroInspectModal.Tab.GEAR);
            }
            @Override public void onOpenSkills() {
                if (activeCombatRoom == null) inspectModal.show(hud.stage, HeroInspectModal.Tab.SKILLS);
            }
            @Override public void onPauseOrMenu() {
                showPauseModal();
            }
        });
        hud.setStageInfo(levelCfg.title + "  |  Boss: " + levelCfg.bossName);
        map.revealAroundWorld(hero.x, hero.y, 9);
    }

    private void populateShrinesAndChests() {
        for (DungeonMap.Room r : map.rooms) {
            if (r.type == DungeonMap.RoomType.SHRINE) {
                shrines.add(new GameEntities.ShrineEntity(
                    rng.nextBoolean() ? GameEntities.ShrineEntity.Kind.HEAL_FOUNTAIN : GameEntities.ShrineEntity.Kind.FROST_SHRINE,
                    r.centerWorldX(), r.centerWorldY()
                ));
            } else if (r.type == DungeonMap.RoomType.TREASURE) {
                shrines.add(new GameEntities.ShrineEntity(
                    GameEntities.ShrineEntity.Kind.TREASURE_CHEST,
                    r.centerWorldX(), r.centerWorldY()
                ));
            }
        }
    }

    private void interactWithNearby() {
        if (nearInteractable == null || nearInteractable.used) return;
        nearInteractable.used = true;
        if (nearInteractable.kind == GameEntities.ShrineEntity.Kind.HEAL_FOUNTAIN) {
            hero.hp = hero.maxHp;
            hero.mana = hero.maxMana;
            game.audio.play(ProceduralAudio.Sfx.LEVEL_UP);
            fx.addFloatingText("FULL RECOVERY!", hero.x, hero.y + 30f, 0x4ADE80FF, 1.3f);
        } else if (nearInteractable.kind == GameEntities.ShrineEntity.Kind.FROST_SHRINE) {
            hero.rageBuffTimer = 14f;
            hero.hyperBuffTimer = 14f;
            game.audio.play(ProceduralAudio.Sfx.PARRY);
            fx.addFloatingText("SHRINE BLESSING!", hero.x, hero.y + 30f, 0x38BDF8FF, 1.3f);
        } else if (nearInteractable.kind == GameEntities.ShrineEntity.Kind.TREASURE_CHEST) {
            game.audio.play(ProceduralAudio.Sfx.PICKUP_GEM);
            int gems = 18 + levelCfg.levelNumber * 5;
            floorLoot.add(GameEntities.FloorLootEntity.gems(nearInteractable.x - 20f, nearInteractable.y - 16f, gems));
            GearItem gear = GearGenerator.generateLoot(rng, Math.max(1, levelCfg.levelNumber), levelCfg.guaranteedMinDrop);
            floorLoot.add(GameEntities.FloorLootEntity.gear(-1, nearInteractable.x + 22f, nearInteractable.y - 16f, gear));
        } else if (nearInteractable.kind == GameEntities.ShrineEntity.Kind.EXIT_PORTAL) {
            finishStage(true);
        }
    }

    private void spawnRoomWave(DungeonMap.Room r) {
        r.waveSpawned = true;
        if (r.type == DungeonMap.RoomType.BOSS) {
            game.audio.play(ProceduralAudio.Sfx.BOSS_ROAR);
            GameEntities.EnemyEntity boss = new GameEntities.EnemyEntity(
                GameEntities.EnemyKind.BOSS, levelCfg.bossName,
                r.centerWorldX(), r.centerWorldY(), levelCfg.difficultyScale, true
            );
            enemies.add(boss);
            activeBoss = boss;
            fx.addFloatingText("BOSS: " + levelCfg.bossName.toUpperCase() + "!", boss.x, boss.y + 52f, 0xFB7185FF, 1.4f);
            return;
        }

        int count = 4 + levelCfg.levelNumber / 2 + r.waveIndex * 2;
        for (int i = 0; i < count; i++) {
            float ex = (r.tx + 2 + rng.nextFloat() * (r.tw - 4)) * TILE;
            float ey = (r.ty + 2 + rng.nextFloat() * (r.th - 4)) * TILE;
            if (map.isSolidWorld(ex, ey)) {
                ex = r.centerWorldX();
                ey = r.centerWorldY();
            }
            GameEntities.EnemyKind kind = GameEntities.EnemyKind.values()[rng.nextInt(4)];
            String ename = kind == GameEntities.EnemyKind.ICE_CULTIST ? "Cryo Cultist"
                : (kind == GameEntities.EnemyKind.EMBER_KNIGHT ? "Ember Knight"
                : (kind == GameEntities.EnemyKind.CRIMSON_BAT ? "Crimson Bat" : "Frost Slime"));
            enemies.add(new GameEntities.EnemyEntity(kind, ename, ex, ey, levelCfg.difficultyScale, false));
        }
    }

    private void onHeroHitEnemy(
        GameEntities.EnemyEntity en, float rawDmg, ElementType el,
        boolean crit, boolean applyChill, boolean applyFreeze,
        float knockAngle, float knockForce
    ) {
        if (!en.alive) return;
        float dmg = rawDmg;
        if (en.chillTimer > 0f && el == ElementType.ICE_MAGIC && game.save.selectedRace == RaceType.MAGE) {
            dmg *= 1.18f;
        }
        en.hp -= dmg;
        en.hitFlashTimer = 0.14f;
        en.knockVx += (float) Math.cos(knockAngle) * knockForce;
        en.knockVy += (float) Math.sin(knockAngle) * knockForce;

        // Status effects
        if (el == ElementType.ICE_MAGIC || applyChill) {
            float chillDur = hero.stats.hasSet2(SetBonus.GLACIAL_MONARCH) ? 3.8f : 2.6f;
            en.chillTimer = Math.max(en.chillTimer, chillDur);
            if (applyFreeze && en.freezeImmunityTimer <= 0f) {
                en.freezeTimer = en.kind == GameEntities.EnemyKind.BOSS ? 0.9f : 1.8f;
                en.freezeImmunityTimer = 4.2f;
                fx.addFloatingText("FROZEN!", en.x, en.y + 36f, 0x5CE1FFFF, 1.15f);
            }
        }
        if (el == ElementType.FIRE_MELEE) {
            float burnMult = hero.stats.hasSet2(SetBonus.EMBERFORGED_VANGUARD) ? 0.35f : 0.22f;
            en.burnTimer = 3.0f;
            en.burnDps = Math.max(4f, dmg * burnMult);
        }

        // Lifesteal + Warrior Rage stacks
        float ls = hero.getEffectiveLifesteal();
        if (ls > 0f) {
            hero.healWithOverhealShield(Math.min(hero.maxHp * 0.12f, dmg * ls));
        }
        if (game.save.selectedRace == RaceType.WARRIOR) {
            hero.rageStacks = Math.min(5f, hero.rageStacks + 1f);
        }

        // Glacial Monarch 3pc: Ice crits fire extra homing splinters
        if (crit && el == ElementType.ICE_MAGIC && hero.stats.hasSet3(SetBonus.GLACIAL_MONARCH)) {
            for (int i = 0; i < 3; i++) {
                float a = knockAngle + (i - 1) * 0.45f;
                fx.projectiles.add(new GameEntities.ProjectileEntity(
                    en.x, en.y, (float) Math.cos(a) * 320f, (float) Math.sin(a) * 320f,
                    0.5f, 10f, dmg * 0.35f, ElementType.ICE_MAGIC, true, false, false, false, false
                ));
            }
        }

        hero.comboCount++;
        hero.comboResetTimer = 3.2f;
        if (crit) fx.addShake(3.5f, 0.12f);

        fx.addFloatingText(
            String.valueOf(Math.round(dmg)) + (crit ? "!" : ""),
            en.x + (rng.nextFloat() - 0.5f) * 14f,
            en.y + 26f,
            crit ? 0xFACC15FF : el.colorRgba,
            crit ? 1.28f : 1.0f
        );
        game.audio.play(ProceduralAudio.Sfx.HIT, crit ? 1.2f : 1.0f);

        if (en.hp <= 0f) {
            handleEnemyKilled(en);
        }
    }

    private void handleEnemyKilled(GameEntities.EnemyEntity en) {
        if (!en.alive) return;
        en.alive = false;
        killsThisRun++;
        game.save.totalKills++;
        fx.spawnParticles(en.x, en.y, en.kind == GameEntities.EnemyKind.BOSS ? 36 : 14, 0x38BDF8FF, 190f, 6f);

        // Emberforged Vanguard 3pc explosion on burning kill
        if (en.burnTimer > 0f && hero.stats.hasSet3(SetBonus.EMBERFORGED_VANGUARD)) {
            fx.spawnParticles(en.x, en.y, 18, 0xFF7030FF, 220f, 7f);
            for (GameEntities.EnemyEntity other : enemies) {
                if (other.alive && Math.hypot(other.x - en.x, other.y - en.y) <= 110f) {
                    other.hp -= hero.getEffectiveAttack() * 1.1f;
                    if (other.hp <= 0f) other.alive = false;
                }
            }
        }

        // XP + Drops
        boolean lvlUp = game.save.addXp(en.kind == GameEntities.EnemyKind.BOSS ? levelCfg.xpReward : 18 + levelCfg.levelNumber * 5);
        if (lvlUp) {
            hero.recomputeFromSave(game.save, true);
            game.audio.play(ProceduralAudio.Sfx.LEVEL_UP);
            fx.addFloatingText("LEVEL UP!", hero.x, hero.y + 42f, 0xFACC15FF, 1.5f);
        }

        int gemDrop = en.kind == GameEntities.EnemyKind.BOSS
            ? levelCfg.blueGemReward
            : (2 + rng.nextInt(4) + (hero.comboCount >= 5 ? 2 : 0));
        floorLoot.add(GameEntities.FloorLootEntity.gems(en.x, en.y, gemDrop));

        if (en.kind == GameEntities.EnemyKind.BOSS || rng.nextFloat() < 0.34f) {
            Rarity minR = en.kind == GameEntities.EnemyKind.BOSS ? levelCfg.guaranteedMinDrop : Rarity.COMMON;
            GearItem gi = GearGenerator.generateLoot(rng, levelCfg.levelNumber, minR);
            floorLoot.add(GameEntities.FloorLootEntity.gear(-1, en.x + 18f, en.y, gi));
        }

        if (en == activeBoss) {
            activeBoss = null;
            shrines.add(new GameEntities.ShrineEntity(
                GameEntities.ShrineEntity.Kind.EXIT_PORTAL,
                map.bossRoom.centerWorldX(), map.bossRoom.centerWorldY()
            ));
            fx.addFloatingText("PORTAL OPENED!", map.bossRoom.centerWorldX(), map.bossRoom.centerWorldY() + 40f, 0x4ADE80FF, 1.4f);
        }
    }

    @Override
    public void show() {
        Gdx.input.setInputProcessor(hud.stage);
    }

    @Override
    public void render(float dt) {
        animTime += dt;
        if (!paused && !stageEnded) {
            tickGameplay(dt);
        } else {
            hud.stage.act(dt);
        }

        Gdx.gl.glClearColor(
            ((levelCfg.biome.bgColor >> 24) & 0xFF) / 255f,
            ((levelCfg.biome.bgColor >> 16) & 0xFF) / 255f,
            ((levelCfg.biome.bgColor >> 8) & 0xFF) / 255f,
            1f
        );
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);

        renderWorld();
        hud.render();
        renderMinimap();
    }

    private void tickGameplay(float dt) {
        hud.update(dt, hero, game.save);
        hero.updateTimers(dt);

        // Seraphic Gale 3pc periodic heal & chill pulse
        if (hero.stats.hasSet3(SetBonus.SERAPHIC_GALE)) {
            hero.seraphPulseTimer += dt;
            if (hero.seraphPulseTimer >= 4.0f) {
                hero.seraphPulseTimer = 0f;
                hero.healWithOverhealShield(hero.maxHp * 0.06f);
                fx.spawnParticles(hero.x, hero.y, 12, 0xFDE047FF, 130f, 5f);
                for (GameEntities.EnemyEntity e : enemies) {
                    if (e.alive && Math.hypot(e.x - hero.x, e.y - hero.y) < 140f) {
                        e.chillTimer = 2.0f;
                    }
                }
            }
        }

        // Movement + collision
        float spd = hero.dashTimer > 0f ? hero.getEffectiveMoveSpeed() * 2.85f : hero.getEffectiveMoveSpeed();
        float vx = hero.dashTimer > 0f ? hero.dashDirX * spd : hud.moveX * spd;
        float vy = hero.dashTimer > 0f ? hero.dashDirY * spd : hud.moveY * spd;
        float nx = hero.x + vx * dt;
        float ny = hero.y + vy * dt;
        if (!map.isSolidWorld(nx, hero.y)) hero.x = nx;
        if (!map.isSolidWorld(hero.x, ny)) hero.y = ny;

        map.revealAroundWorld(hero.x, hero.y, 9);

        // Floor hazard check (Angel & Angel-hybrid fly cleanly over spikes!)
        int tile = map.tileAtWorld(hero.x, hero.y);
        if (tile == DungeonMap.HAZARD_SPIKE && !hero.stats.canFly) {
            hero.hazardTickTimer += dt;
            if (hero.hazardTickTimer >= 0.48f) {
                hero.hazardTickTimer = 0f;
                float dealt = hero.absorbDamage(14f * levelCfg.difficultyScale * 0.55f, ElementType.PHYSICAL, game.save);
                if (dealt > 0f) fx.addFloatingText("-" + Math.round(dealt), hero.x, hero.y + 24f, 0xF87171FF, 1f);
            }
        }

        // Aim (Auto-aim nearest enemy unless manually dragging)
        if (hud.aimDragging) {
            hero.aimAngle = hud.manualAimAngle;
        } else if (game.save.autoAimAssist && !enemies.isEmpty()) {
            GameEntities.EnemyEntity nearest = null;
            float best = 380f;
            for (GameEntities.EnemyEntity e : enemies) {
                if (!e.alive) continue;
                float d = (float) Math.hypot(e.x - hero.x, e.y - hero.y);
                if (d < best) { best = d; nearest = e; }
            }
            if (nearest != null) {
                hero.aimAngle = (float) Math.atan2(nearest.y - hero.y, nearest.x - hero.x);
            } else if (Math.abs(hud.moveX) > 0.1f || Math.abs(hud.moveY) > 0.1f) {
                hero.aimAngle = (float) Math.atan2(hud.moveY, hud.moveX);
            }
        } else if (Math.abs(hud.moveX) > 0.1f || Math.abs(hud.moveY) > 0.1f) {
            hero.aimAngle = (float) Math.atan2(hud.moveY, hud.moveX);
        }

        if (hud.attackHeld && hero.basicAtkCooldown <= 0f) {
            fx.performHeroBasicAttack(hero, game.save, enemies, this::onHeroHitEnemy);
        }

        // Room encounter trigger
        if (activeCombatRoom == null) {
            for (DungeonMap.Room r : map.rooms) {
                if (!r.cleared && r.containsWorld(hero.x, hero.y)) {
                    activeCombatRoom = r;
                    r.entered = true;
                    spawnRoomWave(r);
                    break;
                }
            }
        } else {
            boolean anyAlive = false;
            for (GameEntities.EnemyEntity e : enemies) {
                if (e.alive) { anyAlive = true; break; }
            }
            if (!anyAlive) {
                activeCombatRoom.waveIndex++;
                if (activeCombatRoom.waveIndex < activeCombatRoom.maxWaves) {
                    spawnRoomWave(activeCombatRoom);
                } else {
                    activeCombatRoom.cleared = true;
                    floorLoot.add(GameEntities.FloorLootEntity.gems(activeCombatRoom.centerWorldX(), activeCombatRoom.centerWorldY(), 8 + levelCfg.levelNumber * 2));
                    activeCombatRoom = null;
                }
            }
        }

        updateEnemies(dt);
        updateProjectilesAndTelegraphs(dt);
        updateLootAndShrines(dt);
        fx.updateVfx(dt);

        if (hero.hp <= 0f) {
            finishStage(false);
        }

        // Camera follow + screen shake
        float sx = fx.screenShakeTimer > 0f ? (rng.nextFloat() - 0.5f) * fx.screenShakeStrength * 2f : 0f;
        float sy = fx.screenShakeTimer > 0f ? (rng.nextFloat() - 0.5f) * fx.screenShakeStrength * 2f : 0f;
        worldCam.position.set(hero.x + sx, hero.y + sy, 0f);
        worldCam.update();
    }

    private void updateEnemies(float dt) {
        Iterator<GameEntities.EnemyEntity> it = enemies.iterator();
        while (it.hasNext()) {
            GameEntities.EnemyEntity en = it.next();
            if (!en.alive) { it.remove(); continue; }

            if (en.hitFlashTimer > 0f) en.hitFlashTimer -= dt;
            if (en.chillTimer > 0f) en.chillTimer -= dt;
            if (en.freezeTimer > 0f) en.freezeTimer -= dt;
            if (en.freezeImmunityTimer > 0f) en.freezeImmunityTimer -= dt;
            if (en.burnTimer > 0f) {
                en.burnTimer -= dt;
                en.burnTick += dt;
                if (en.burnTick >= 0.6f) {
                    en.burnTick = 0f;
                    en.hp -= en.burnDps * 0.6f;
                    fx.addFloatingText(String.valueOf(Math.round(en.burnDps * 0.6f)), en.x, en.y + 20f, 0xFF7030FF, 0.85f);
                    if (en.hp <= 0f) { handleEnemyKilled(en); continue; }
                }
            }

            // Knockback decay
            if (Math.abs(en.knockVx) > 2f || Math.abs(en.knockVy) > 2f) {
                float knx = en.x + en.knockVx * dt;
                float kny = en.y + en.knockVy * dt;
                if (!map.isSolidWorld(knx, en.y)) en.x = knx;
                if (!map.isSolidWorld(en.x, kny)) en.y = kny;
                en.knockVx *= 0.84f;
                en.knockVy *= 0.84f;
            }

            if (en.freezeTimer > 0f) continue;

            float dx = hero.x - en.x;
            float dy = hero.y - en.y;
            float dist = (float) Math.hypot(dx, dy);
            float spd = en.speed * (en.chillTimer > 0f ? 0.65f : 1f);

            if (en.kind == GameEntities.EnemyKind.BOSS) {
                updateBossBehavior(en, dx, dy, dist, spd, dt);
            } else if (en.kind == GameEntities.EnemyKind.ICE_CULTIST) {
                if (dist > 235f) moveEnemy(en, dx / dist * spd * dt, dy / dist * spd * dt);
                else if (dist < 130f) moveEnemy(en, -dx / dist * spd * 0.7f * dt, -dy / dist * spd * 0.7f * dt);
                en.attackCooldown -= dt;
                if (en.attackCooldown <= 0f && dist < 340f) {
                    en.attackCooldown = 1.65f;
                    float a = (float) Math.atan2(dy, dx);
                    fx.projectiles.add(new GameEntities.ProjectileEntity(
                        en.x, en.y, (float) Math.cos(a) * 260f, (float) Math.sin(a) * 260f,
                        1.5f, 12f, en.attackDamage, ElementType.ICE_MAGIC, false, false, false, false, false
                    ));
                }
            } else {
                if (dist > 34f) {
                    moveEnemy(en, dx / dist * spd * dt, dy / dist * spd * dt);
                } else {
                    en.attackCooldown -= dt;
                    if (en.attackCooldown <= 0f) {
                        en.attackCooldown = 1.05f;
                        damageHeroFromEnemy(en, en.attackDamage, en.kind == GameEntities.EnemyKind.EMBER_KNIGHT ? ElementType.FIRE_MELEE : ElementType.PHYSICAL);
                    }
                }
            }
        }
    }

    private void updateBossBehavior(GameEntities.EnemyEntity boss, float dx, float dy, float dist, float spd, float dt) {
        if (boss.hp < boss.maxHp * 0.5f && boss.bossPhase == 1) {
            boss.bossPhase = 2;
            fx.addFloatingText("BOSS ENRAGED!", boss.x, boss.y + 48f, 0xFF7030FF, 1.4f);
            game.audio.play(ProceduralAudio.Sfx.BOSS_ROAR);
        }
        float phaseMult = boss.bossPhase == 2 ? 1.28f : 1f;
        if (dist > 60f) {
            moveEnemy(boss, dx / dist * spd * phaseMult * dt, dy / dist * spd * phaseMult * dt);
        } else {
            boss.attackCooldown -= dt;
            if (boss.attackCooldown <= 0f) {
                boss.attackCooldown = 0.95f;
                damageHeroFromEnemy(boss, boss.attackDamage, ElementType.FIRE_MELEE);
            }
        }

        boss.specialCooldown -= dt * phaseMult;
        if (boss.specialCooldown <= 0f) {
            boss.specialCooldown = 2.9f;
            int pattern = rng.nextInt(3);
            if (pattern == 0) {
                // Telegraphed Frost/Ember AoE Slam around hero!
                fx.telegraphs.add(new GameEntities.TelegraphAoe(
                    hero.x, hero.y, 92f, 1.05f, boss.attackDamage * 1.45f,
                    rng.nextBoolean() ? ElementType.ICE_MAGIC : ElementType.FIRE_MELEE, false
                ));
                if (boss.bossPhase == 2) {
                    fx.telegraphs.add(new GameEntities.TelegraphAoe(
                        boss.x, boss.y, 130f, 1.15f, boss.attackDamage * 1.5f, ElementType.ICE_MAGIC, false
                    ));
                }
            } else if (pattern == 1) {
                // 8-way Ice Orb Volley
                for (int i = 0; i < 8; i++) {
                    float a = (float) (i * Math.PI / 4.0) + animTime;
                    fx.projectiles.add(new GameEntities.ProjectileEntity(
                        boss.x, boss.y, (float) Math.cos(a) * 240f, (float) Math.sin(a) * 240f,
                        1.8f, 14f, boss.attackDamage * 0.9f, ElementType.ICE_MAGIC, false, false, false, false, false
                    ));
                }
                game.audio.play(ProceduralAudio.Sfx.ICE_CAST);
            } else {
                // Boss Dash Slash toward Hero
                float a = (float) Math.atan2(dy, dx);
                boss.knockVx = (float) Math.cos(a) * 320f;
                boss.knockVy = (float) Math.sin(a) * 320f;
                fx.slashes.add(new GameEntities.SlashArcVfx(boss.x, boss.y, a, 120f, 0.25f, ElementType.FIRE_MELEE));
            }
        }
    }

    private void moveEnemy(GameEntities.EnemyEntity en, float dx, float dy) {
        if (!map.isSolidWorld(en.x + dx, en.y)) en.x += dx;
        if (!map.isSolidWorld(en.x, en.y + dy)) en.y += dy;
    }

    private void damageHeroFromEnemy(GameEntities.EnemyEntity source, float rawDmg, ElementType el) {
        boolean parried = hero.blocking && hero.perfectParryTimer > 0f;
        float dealt = hero.absorbDamage(rawDmg, el, game.save);
        if (parried && source != null) {
            game.audio.play(ProceduralAudio.Sfx.PARRY);
            game.triggerHaptic(35);
            fx.addFloatingText("PARRIED!", hero.x, hero.y + 34f, 0x38BDF8FF, 1.35f);
            float ang = (float) Math.atan2(source.y - hero.y, source.x - hero.x);
            onHeroHitEnemy(source, hero.getEffectiveDefense() * 1.6f, ElementType.ICE_MAGIC, true, true, true, ang, 280f);
        } else if (dealt > 0f) {
            game.triggerHaptic(18);
            fx.addFloatingText("-" + Math.round(dealt), hero.x, hero.y + 24f, 0xF87171FF, 1.0f);
            if (hero.stats.hasSet3(SetBonus.ABYSSAL_LEVIATHAN) && hero.blocking && source != null) {
                onHeroHitEnemy(source, hero.getEffectiveDefense() * 0.45f, ElementType.ICE_MAGIC, false, true, false, 0f, 90f);
            }
        }
    }

    private void updateProjectilesAndTelegraphs(float dt) {
        Iterator<GameEntities.ProjectileEntity> pit = fx.projectiles.iterator();
        while (pit.hasNext()) {
            GameEntities.ProjectileEntity p = pit.next();
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.life -= dt;
            if (map.isSolidWorld(p.x, p.y)) {
                fx.spawnParticles(p.x, p.y, 4, 0x5CE1FFFF, 70f, 3f);
                pit.remove();
                continue;
            }
            if (p.fromPlayer) {
                for (GameEntities.EnemyEntity en : enemies) {
                    if (en.alive && Math.hypot(p.x - en.x, p.y - en.y) <= p.radius + 18f) {
                        float ang = (float) Math.atan2(p.vy, p.vx);
                        onHeroHitEnemy(en, p.damage, p.element, p.isCrit, true, p.applyFreeze, ang, 110f);
                        if (!p.piercing) { p.life = 0f; break; }
                    }
                }
            } else {
                if (Math.hypot(p.x - hero.x, p.y - hero.y) <= p.radius + 16f) {
                    damageHeroFromEnemy(null, p.damage, p.element);
                    p.life = 0f;
                }
            }
            if (p.life <= 0f) pit.remove();
        }

        Iterator<GameEntities.TelegraphAoe> tit = fx.telegraphs.iterator();
        while (tit.hasNext()) {
            GameEntities.TelegraphAoe t = tit.next();
            t.elapsed += dt;
            if (t.elapsed >= t.duration) {
                game.audio.play(t.element == ElementType.ICE_MAGIC ? ProceduralAudio.Sfx.SHATTER : ProceduralAudio.Sfx.FIRE_SLASH);
                fx.spawnParticles(t.x, t.y, 20, t.element.colorRgba, 210f, 7f);
                fx.addShake(6f, 0.22f);
                if (!t.fromPlayer && Math.hypot(hero.x - t.x, hero.y - t.y) <= t.radius) {
                    damageHeroFromEnemy(activeBoss, t.damage, t.element);
                }
                tit.remove();
            }
        }
    }

    private void updateLootAndShrines(float dt) {
        Iterator<GameEntities.FloorLootEntity> lit = floorLoot.iterator();
        while (lit.hasNext()) {
            GameEntities.FloorLootEntity fl = lit.next();
            fl.bobTime += dt;
            float d = (float) Math.hypot(hero.x - fl.x, hero.y - fl.y);
            if (d < 95f && fl.blueGems > 0) {
                fl.x += (hero.x - fl.x) * 6f * dt;
                fl.y += (hero.y - fl.y) * 6f * dt;
            }
            if (d < 34f) {
                if (fl.blueGems > 0) {
                    game.save.blueGems += fl.blueGems;
                    gemsEarnedThisRun += fl.blueGems;
                    game.audio.play(ProceduralAudio.Sfx.PICKUP_GEM);
                    fx.addFloatingText("+" + fl.blueGems + " GEMS", fl.x, fl.y + 18f, 0x38BDF8FF, 1.05f);
                    lit.remove();
                } else if (fl.item != null) {
                    game.save.inventory.add(fl.item);
                    game.audio.play(ProceduralAudio.Sfx.PICKUP_GEM);
                    fx.addFloatingText("LOOT: " + fl.item.name, fl.x, fl.y + 22f, fl.item.rarity.colorRgba, 1.05f);
                    lit.remove();
                }
            }
        }

        nearInteractable = null;
        String prompt = null;
        for (GameEntities.ShrineEntity sh : shrines) {
            if (sh.used) continue;
            if (Math.hypot(hero.x - sh.x, hero.y - sh.y) < 62f) {
                nearInteractable = sh;
                switch (sh.kind) {
                    case HEAL_FOUNTAIN: prompt = "DRINK HEAL FOUNTAIN"; break;
                    case FROST_SHRINE: prompt = "ACTIVATE FROST SHRINE"; break;
                    case TREASURE_CHEST: prompt = "OPEN CHEST"; break;
                    case EXIT_PORTAL: prompt = "COMPLETE LEVEL " + levelCfg.levelNumber; break;
                }
                break;
            }
        }
        hud.setInteractPrompt(prompt);
    }

    private void renderWorld() {
        SpriteBatch batch = game.batch;
        batch.setProjectionMatrix(worldCam.combined);
        batch.begin();

        int minTx = Math.max(0, (int) ((worldCam.position.x - worldViewport.getWorldWidth() * 0.6f) / TILE));
        int maxTx = Math.min(map.width - 1, (int) ((worldCam.position.x + worldViewport.getWorldWidth() * 0.6f) / TILE) + 1);
        int minTy = Math.max(0, (int) ((worldCam.position.y - worldViewport.getWorldHeight() * 0.6f) / TILE));
        int maxTy = Math.min(map.height - 1, (int) ((worldCam.position.y + worldViewport.getWorldHeight() * 0.6f) / TILE) + 1);

        Color floorCol = new Color(levelCfg.biome.floorColor);
        Color wallCol = new Color(levelCfg.biome.wallColor);

        for (int ty = minTy; ty <= maxTy; ty++) {
            for (int tx = minTx; tx <= maxTx; tx++) {
                int t = map.tiles[ty][tx];
                if (t == DungeonMap.VOID) continue;
                float wx = tx * TILE, wy = ty * TILE;
                if (t == DungeonMap.WALL) {
                    batch.setColor(wallCol);
                    batch.draw(game.sprites.tileWall, wx, wy, TILE, TILE);
                } else {
                    batch.setColor(floorCol);
                    batch.draw(game.sprites.tileFloor, wx, wy, TILE, TILE);
                    batch.setColor(Color.WHITE);
                    if (t == DungeonMap.PILLAR) batch.draw(game.sprites.tilePillar, wx, wy, TILE, TILE);
                    else if (t == DungeonMap.ICE_PATCH) batch.draw(game.sprites.tileIce, wx, wy, TILE, TILE);
                    else if (t == DungeonMap.HAZARD_SPIKE) batch.draw(game.sprites.tileSpike, wx, wy, TILE, TILE);
                }
            }
        }
        batch.setColor(Color.WHITE);

        // Shrines & Chests & Exit Portal
        for (GameEntities.ShrineEntity sh : shrines) {
            TextureRegion reg = sh.kind == GameEntities.ShrineEntity.Kind.EXIT_PORTAL ? game.sprites.portalTex
                : (sh.kind == GameEntities.ShrineEntity.Kind.TREASURE_CHEST ? (sh.used ? game.sprites.chestOpen : game.sprites.chestClosed)
                : (sh.kind == GameEntities.ShrineEntity.Kind.HEAL_FOUNTAIN ? game.sprites.shrineHeal : game.sprites.shrineFrost));
            batch.setColor(sh.used && sh.kind != GameEntities.ShrineEntity.Kind.TREASURE_CHEST ? Color.GRAY : Color.WHITE);
            float sz = sh.kind == GameEntities.ShrineEntity.Kind.EXIT_PORTAL ? 64f : 44f;
            batch.draw(reg, sh.x - sz * 0.5f, sh.y - sz * 0.5f, sz, sz);
        }

        // Floor loot
        for (GameEntities.FloorLootEntity fl : floorLoot) {
            float bob = (float) Math.sin(fl.bobTime * 5f) * 4f;
            if (fl.blueGems > 0) {
                batch.setColor(Color.WHITE);
                batch.draw(game.sprites.blueGem, fl.x - 12f, fl.y - 12f + bob, 24f, 24f);
            } else if (fl.item != null) {
                Color rc = new Color(fl.item.rarity.colorRgba);
                rc.a = 0.45f;
                batch.setColor(rc);
                batch.draw(game.sprites.circleGlow, fl.x - 22f, fl.y - 22f, 44f, 44f);
                batch.setColor(Color.WHITE);
                batch.draw(game.sprites.weaponIcons.get(fl.item.archetype), fl.x - 16f, fl.y - 16f + bob, 32f, 32f);
            }
        }

        // Enemies
        for (GameEntities.EnemyEntity en : enemies) {
            if (!en.alive) continue;
            boolean isBoss = en.kind == GameEntities.EnemyKind.BOSS;
            float sz = isBoss ? 72f : 38f;
            batch.setColor(0f, 0f, 0f, 0.45f);
            batch.draw(game.sprites.circleGlow, en.x - sz * 0.4f, en.y - sz * 0.4f, sz * 0.8f, 14f);

            if (en.hitFlashTimer > 0f) batch.setColor(Color.RED);
            else if (en.freezeTimer > 0f) batch.setColor(0.35f, 0.90f, 1f, 1f);
            else if (en.chillTimer > 0f) batch.setColor(0.65f, 0.88f, 1f, 1f);
            else if (en.burnTimer > 0f) batch.setColor(1f, 0.65f, 0.45f, 1f);
            else batch.setColor(Color.WHITE);

            TextureRegion reg = isBoss ? game.sprites.bossSprite
                : (en.kind == GameEntities.EnemyKind.ICE_CULTIST ? game.sprites.enemyMage
                : (en.kind == GameEntities.EnemyKind.EMBER_KNIGHT ? game.sprites.enemyKnight
                : (en.kind == GameEntities.EnemyKind.CRIMSON_BAT ? game.sprites.enemyBat : game.sprites.enemySlime)));
            batch.draw(reg, en.x - sz * 0.5f, en.y - sz * 0.4f, sz, sz);

            // Enemy HP Bar
            float hpW = isBoss ? 86f : 36f;
            float hpPct = Math.max(0f, en.hp / en.maxHp);
            batch.setColor(0.1f, 0.1f, 0.14f, 0.85f);
            batch.draw(game.sprites.whitePixel, en.x - hpW * 0.5f, en.y + sz * 0.55f, hpW, 5f);
            batch.setColor(isBoss ? new Color(0xFB7185FF) : Color.RED);
            batch.draw(game.sprites.whitePixel, en.x - hpW * 0.5f, en.y + sz * 0.55f, hpW * hpPct, 5f);
        }

        // Hero
        CombatFxHelper.drawHeroSprite(
            batch, game, hero.x, hero.y, hero.aimAngle,
            game.save.selectedRace, hero.getActiveWeapon(game.save),
            hero.blocking, hero.dashTimer > 0f, hero.stats.canFly,
            hero.hitFlashTimer, animTime
        );

        fx.renderWorldVfx(batch);
        batch.end();
    }

    private void renderMinimap() {
        SpriteBatch batch = game.batch;
        batch.setProjectionMatrix(hud.stage.getCamera().combined);
        batch.begin();
        float mw = 132f;
        float mx = hud.stage.getViewport().getWorldWidth() - mw - 16f;
        float my = hud.stage.getViewport().getWorldHeight() - mw - 72f;
        batch.setColor(0.04f, 0.06f, 0.10f, 0.78f);
        batch.draw(game.sprites.whitePixel, mx - 3f, my - 3f, mw + 6f, mw + 6f);

        float cell = mw / map.width;
        for (int y = 0; y < map.height; y += 2) {
            for (int x = 0; x < map.width; x += 2) {
                if (!map.explored[y][x]) continue;
                int t = map.tiles[y][x];
                if (t == DungeonMap.VOID) continue;
                batch.setColor(t == DungeonMap.WALL ? 0.45f : 0.22f, t == DungeonMap.WALL ? 0.55f : 0.35f, 0.65f, 0.85f);
                batch.draw(game.sprites.whitePixel, mx + x * cell, my + y * cell, cell * 2f, cell * 2f);
            }
        }
        // Boss room marker
        batch.setColor(1f, 0.25f, 0.35f, 0.95f);
        batch.draw(game.sprites.whitePixel, mx + (map.bossRoom.tx + map.bossRoom.tw * 0.5f) * cell - 3f, my + (map.bossRoom.ty + map.bossRoom.th * 0.5f) * cell - 3f, 6f, 6f);
        // Hero dot
        batch.setColor(0.22f, 0.90f, 1f, 1f);
        batch.draw(game.sprites.whitePixel, mx + (hero.x / TILE) * cell - 3f, my + (hero.y / TILE) * cell - 3f, 6f, 6f);
        batch.setColor(Color.WHITE);
        batch.end();
    }

    private void showPauseModal() {
        paused = true;
        Skin skin = game.ui.skin;
        Window w = new Window("DUNGEON PAUSED", skin);
        w.setModal(true);
        TextButton resume = UiHelper.coloredBtn(skin, "RESUME", 0x4ADE80FF);
        TextButton retreat = UiHelper.coloredBtn(skin, "RETURN TO TOWN HUB", 0xF87171FF);
        resume.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) { paused = false; w.remove(); }
        });
        retreat.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                game.saveProgress();
                game.setScreen(new TownHubScreen(game));
                dispose();
            }
        });
        w.add(resume).size(260f, 52f).pad(10f).row();
        w.add(retreat).size(260f, 52f).pad(10f);
        w.pack();
        w.setPosition((hud.stage.getViewport().getWorldWidth() - w.getWidth()) * 0.5f, (hud.stage.getViewport().getWorldHeight() - w.getHeight()) * 0.5f);
        hud.stage.addActor(w);
    }

    private void finishStage(boolean won) {
        if (stageEnded) return;
        stageEnded = true;
        victory = won;

        if (won) {
            int stars = hero.hp >= hero.maxHp * 0.6f ? 3 : 2;
            game.save.levelStars[levelCfg.levelNumber] = Math.max(game.save.levelStars[levelCfg.levelNumber], stars);
            if (levelCfg.levelNumber >= game.save.highestStoryLevelUnlocked && levelCfg.levelNumber < 12) {
                game.save.highestStoryLevelUnlocked = levelCfg.levelNumber + 1;
            }
            game.audio.play(ProceduralAudio.Sfx.LEVEL_UP);
        }
        game.saveProgress();

        Skin skin = game.ui.skin;
        Window w = new Window(won ? "STAGE CLEARED!" : "HERO FALLEN", skin);
        w.setModal(true);
        w.add(UiHelper.label(skin, levelCfg.title, "default", won ? 0xFACC15FF : 0xF87171FF)).pad(8f).row();
        w.add(UiHelper.label(skin, "Enemies Slain: " + killsThisRun + "   |   Blue Gems Earned: " + gemsEarnedThisRun, "small", 0x38BDF8FF)).pad(8f).row();

        Table btns = new Table();
        TextButton hub = UiHelper.coloredBtn(skin, "TOWN HUB", 0x38BDF8FF);
        hub.addListener(new ClickListener() {
            @Override public void clicked(InputEvent e, float x, float y) {
                game.setScreen(new TownHubScreen(game));
                dispose();
            }
        });
        btns.add(hub).size(180f, 50f).pad(6f);

        if (won && levelCfg.levelNumber < 12) {
            TextButton next = UiHelper.coloredBtn(skin, "NEXT LEVEL " + (levelCfg.levelNumber + 1), 0x4ADE80FF);
            next.addListener(new ClickListener() {
                @Override public void clicked(InputEvent e, float x, float y) {
                    game.setScreen(new DungeonScreen(game, levelCfg.levelNumber + 1));
                    dispose();
                }
            });
            btns.add(next).size(200f, 50f).pad(6f);
        } else {
            TextButton retry = UiHelper.coloredBtn(skin, "RETRY LEVEL", 0xF59E0BFF);
            retry.addListener(new ClickListener() {
                @Override public void clicked(InputEvent e, float x, float y) {
                    game.setScreen(new DungeonScreen(game, levelCfg.levelNumber));
                    dispose();
                }
            });
            btns.add(retry).size(180f, 50f).pad(6f);
        }
        w.add(btns).pad(8f);
        w.pack();
        w.setPosition((hud.stage.getViewport().getWorldWidth() - w.getWidth()) * 0.5f, (hud.stage.getViewport().getWorldHeight() - w.getHeight()) * 0.5f);
        hud.stage.addActor(w);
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
