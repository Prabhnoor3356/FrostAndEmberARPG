package com.frostember.game.entities;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.frostember.game.FrostEmberGame;
import com.frostember.game.assets.ProceduralAudio;
import com.frostember.game.data.RaceSkillDef;
import com.frostember.shared.model.*;

import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Shared combat VFX, projectile, slash arc, particle, and hero skill execution engine
 * reused across TownHubScreen, DungeonScreen, and PvPArenaScreen.
 */
public class CombatFxHelper {
    public interface DamageTarget {
        void onHeroHitEnemy(
            GameEntities.EnemyEntity enemy,
            float rawDamage,
            ElementType element,
            boolean isCrit,
            boolean applyChill,
            boolean applyFreeze,
            float knockAngle,
            float knockForce
        );
    }

    private final FrostEmberGame game;
    private final Random rng = new Random();

    public final List<GameEntities.ProjectileEntity> projectiles = new java.util.ArrayList<>();
    public final List<GameEntities.SlashArcVfx> slashes = new java.util.ArrayList<>();
    public final List<GameEntities.TelegraphAoe> telegraphs = new java.util.ArrayList<>();
    public final List<GameEntities.ParticleFx> particles = new java.util.ArrayList<>();
    public final List<GameEntities.FloatingText> texts = new java.util.ArrayList<>();

    public float screenShakeTimer = 0f;
    public float screenShakeStrength = 0f;

    public CombatFxHelper(FrostEmberGame game) {
        this.game = game;
    }

    public void addShake(float strength, float duration) {
        if (!game.save.screenShake) return;
        screenShakeStrength = Math.max(screenShakeStrength, strength);
        screenShakeTimer = Math.max(screenShakeTimer, duration);
    }

    public void addFloatingText(String msg, float x, float y, int colorRgba, float scale) {
        if (!game.save.showDamageNumbers && (msg.startsWith("-") || msg.endsWith("!"))) return;
        texts.add(new GameEntities.FloatingText(msg, x, y, colorRgba, scale));
    }

    public void spawnParticles(float x, float y, int count, int colorRgba, float speed, float size) {
        int actual = game.save.highParticles ? count : Math.max(2, count / 2);
        for (int i = 0; i < actual; i++) {
            float a = rng.nextFloat() * 6.28318f;
            float sp = speed * (0.4f + rng.nextFloat() * 0.8f);
            particles.add(new GameEntities.ParticleFx(
                x, y,
                (float) Math.cos(a) * sp,
                (float) Math.sin(a) * sp,
                size * (0.7f + rng.nextFloat() * 0.6f),
                0.28f + rng.nextFloat() * 0.25f,
                colorRgba
            ));
        }
    }

    public void spawnAttackVisual(float x, float y, float angle, ElementType el, float radius) {
        if (el == ElementType.ICE_MAGIC) {
            game.audio.play(ProceduralAudio.Sfx.ICE_CAST);
            float spd = 420f;
            projectiles.add(new GameEntities.ProjectileEntity(
                x + (float) Math.cos(angle) * 16f,
                y + (float) Math.sin(angle) * 16f,
                (float) Math.cos(angle) * spd,
                (float) Math.sin(angle) * spd,
                radius / spd,
                14f, 0f, ElementType.ICE_MAGIC, false, false, false, false, false
            ));
            spawnParticles(x, y, 6, 0x5CE1FFFF, 90f, 5f);
        } else {
            game.audio.play(el == ElementType.FIRE_MELEE ? ProceduralAudio.Sfx.FIRE_SLASH : ProceduralAudio.Sfx.SLASH);
            slashes.add(new GameEntities.SlashArcVfx(x, y, angle, radius, 0.18f, el));
            int col = el == ElementType.FIRE_MELEE ? 0xFF7030FF : 0xE2E8F0FF;
            spawnParticles(x + (float) Math.cos(angle) * radius * 0.5f, y + (float) Math.sin(angle) * radius * 0.5f, 8, col, 130f, 5f);
        }
    }

    /**
     * Executes hero's basic melee / fire-melee / ice-magic attack against local enemies.
     */
    public float performHeroBasicAttack(HeroController hero, SaveData save, List<GameEntities.EnemyEntity> enemies, DamageTarget targetCb) {
        WeaponArchetype wpn = hero.getActiveWeapon(save);
        ElementType el = wpn.defaultElement;
        if (save.selectedRace == RaceType.MAGE && !wpn.isRangedIce()) {
            // Mage empowers even melee into frost-infused if desired, or uses weapon element
        }
        float atkSpeed = hero.getEffectiveAttackSpeed() * wpn.baseAttackSpeed;
        hero.basicAtkCooldown = Math.max(0.18f, 0.48f / atkSpeed);

        boolean crit = hero.stormhareCritReady > 0f || rng.nextFloat() < hero.stats.critChance;
        if (hero.stormhareCritReady > 0f) hero.stormhareCritReady = 0f;

        float statPower = (el == ElementType.ICE_MAGIC)
            ? (hero.stats.magic * 1.12f)
            : (hero.getEffectiveAttack() * 1.08f);
        float dmg = statPower * wpn.damageCoefficient;
        if (crit) dmg *= hero.stats.critDamage;

        if (wpn.isRangedIce()) {
            game.audio.play(ProceduralAudio.Sfx.ICE_CAST);
            float vel = 440f;
            if (CombatBalance.hasPair(save.selectedRace, save.hybridRune, RaceType.MAGE, RaceType.RABBIT)) {
                vel *= 1.30f;
            }
            projectiles.add(new GameEntities.ProjectileEntity(
                hero.x + (float) Math.cos(hero.aimAngle) * 16f,
                hero.y + (float) Math.sin(hero.aimAngle) * 16f,
                (float) Math.cos(hero.aimAngle) * vel,
                (float) Math.sin(hero.aimAngle) * vel,
                wpn.baseRange / vel,
                14f, dmg, ElementType.ICE_MAGIC, true, false, false, true, crit
            ));
            spawnParticles(hero.x, hero.y, 5, 0x5CE1FFFF, 95f, 4f);
        } else {
            game.audio.play(el == ElementType.FIRE_MELEE ? ProceduralAudio.Sfx.FIRE_SLASH : ProceduralAudio.Sfx.SLASH);
            slashes.add(new GameEntities.SlashArcVfx(hero.x, hero.y, hero.aimAngle, wpn.baseRange, 0.18f, el));
            int col = el == ElementType.FIRE_MELEE ? 0xFF7030FF : 0xF8FAFCFF;
            spawnParticles(
                hero.x + (float) Math.cos(hero.aimAngle) * wpn.baseRange * 0.55f,
                hero.y + (float) Math.sin(hero.aimAngle) * wpn.baseRange * 0.55f,
                7, col, 120f, 5f
            );

            if (enemies != null && targetCb != null) {
                float cosA = (float) Math.cos(hero.aimAngle);
                float sinA = (float) Math.sin(hero.aimAngle);
                for (GameEntities.EnemyEntity en : enemies) {
                    if (!en.alive) continue;
                    float dx = en.x - hero.x;
                    float dy = en.y - hero.y;
                    float d = (float) Math.hypot(dx, dy);
                    if (d <= wpn.baseRange + 22f) {
                        float dot = d < 8f ? 1f : (dx / d) * cosA + (dy / d) * sinA;
                        if (dot >= 0.15f) {
                            targetCb.onHeroHitEnemy(en, dmg, el, crit, false, false, hero.aimAngle, 150f);
                            // Hybrid Frostfire Spellblade synergy: Fire Melee triggers Ice burst on Chilled foes!
                            if (el == ElementType.FIRE_MELEE && en.chillTimer > 0f
                                && CombatBalance.hasPair(save.selectedRace, save.hybridRune, RaceType.WARRIOR, RaceType.MAGE)) {
                                spawnParticles(en.x, en.y, 12, 0x5CE1FFFF, 180f, 6f);
                                targetCb.onHeroHitEnemy(en, dmg * 0.45f, ElementType.ICE_MAGIC, false, true, false, hero.aimAngle, 90f);
                            }
                        }
                    }
                }
            }
        }
        return dmg;
    }

    /**
     * Executes any of the 4 Active Race Skills cleanly in both Dungeons and PvP.
     */
    public float performHeroSkill(
        int slot,
        HeroController hero,
        SaveData save,
        List<GameEntities.EnemyEntity> enemies,
        DamageTarget targetCb
    ) {
        RaceSkillDef.SkillInfo info = hero.consumeSkillCast(slot, save);
        int rank = Math.max(1, save.skillRanks[slot]);
        float rankMult = 1.0f + (rank - 1) * 0.16f;
        boolean crit = rng.nextFloat() < (hero.stats.critChance + 0.08f);

        float statPool = info.element == ElementType.ICE_MAGIC
            ? hero.stats.magic * 1.18f
            : (info.element == ElementType.SHIELD ? (hero.getEffectiveDefense() * 1.35f + hero.getEffectiveAttack() * 0.6f)
            : hero.getEffectiveAttack() * 1.12f);
        float dmg = statPool * info.damageMult * rankMult;
        if (crit) dmg *= hero.stats.critDamage;

        // Race-specific special buffs & movement bursts
        if (save.selectedRace == RaceType.WARRIOR && slot == 3) {
            hero.rageBuffTimer = 6.0f;
            addFloatingText("WARLORD RAGE!", hero.x, hero.y + 34f, 0xFF7030FF, 1.2f);
        } else if (save.selectedRace == RaceType.RABBIT && slot == 3) {
            hero.hyperBuffTimer = 6.0f;
            addFloatingText("HYPER OVERDRIVE!", hero.x, hero.y + 34f, 0xFACC15FF, 1.2f);
        } else if (save.selectedRace == RaceType.SHARK && slot == 3) {
            hero.aegisBuffTimer = 6.0f;
            hero.bloodShield = Math.min(hero.maxHp * 0.35f, hero.bloodShield + hero.maxHp * 0.18f);
            addFloatingText("ABYSSAL AEGIS!", hero.x, hero.y + 34f, 0x38BDF8FF, 1.2f);
        } else if (save.selectedRace == RaceType.VAMPIRE && slot == 3) {
            hero.feastBuffTimer = 5.5f;
            addFloatingText("NOCTURNE FEAST!", hero.x, hero.y + 34f, 0xFB7185FF, 1.2f);
        } else if (save.selectedRace == RaceType.ANGEL && slot == 1) {
            float heal = hero.maxHp * (0.24f + rank * 0.03f);
            hero.healWithOverhealShield(heal);
            hero.burnTimer = 0f;
            hero.chillTimer = 0f;
            if (save.skillRanks[6] > 0) hero.mana = Math.min(hero.maxMana, hero.mana + hero.maxMana * 0.25f);
            addFloatingText("+" + Math.round(heal) + " HALO", hero.x, hero.y + 32f, 0x4ADE80FF, 1.25f);
            spawnParticles(hero.x, hero.y, 16, 0xFDE047FF, 140f, 6f);
        } else if (save.selectedRace == RaceType.ANGEL && slot == 3) {
            hero.invulnTimer = Math.max(hero.invulnTimer, 1.8f);
            hero.healWithOverhealShield(hero.maxHp * 0.18f);
            addFloatingText("SANCTUARY!", hero.x, hero.y + 34f, 0xFDE047FF, 1.25f);
        }

        // Dash-style forward lunge skills
        if ((save.selectedRace == RaceType.SHARK && slot == 1)
            || (save.selectedRace == RaceType.VAMPIRE && slot == 0)
            || (save.selectedRace == RaceType.RABBIT && slot == 0)
            || (save.selectedRace == RaceType.WARRIOR && slot == 2)
            || (save.selectedRace == RaceType.ANGEL && slot == 2)) {
            hero.dashDirX = (float) Math.cos(hero.aimAngle);
            hero.dashDirY = (float) Math.sin(hero.aimAngle);
            hero.dashTimer = 0.16f;
            hero.invulnTimer = Math.max(hero.invulnTimer, 0.22f);
        }

        // Visual & Hit delivery
        if (info.element == ElementType.ICE_MAGIC && info.radiusOrRange >= 250f) {
            game.audio.play(ProceduralAudio.Sfx.ICE_CAST);
            int count = (slot == 0) ? 5 : 1;
            float spread = (slot == 0) ? 0.16f : 0f;
            boolean piercing = (slot == 1);
            boolean freeze = (slot == 1 || slot == 2);
            for (int i = 0; i < count; i++) {
                float a = hero.aimAngle + (i - (count - 1) * 0.5f) * spread;
                float spd = piercing ? 540f : 420f;
                projectiles.add(new GameEntities.ProjectileEntity(
                    hero.x + (float) Math.cos(a) * 16f,
                    hero.y + (float) Math.sin(a) * 16f,
                    (float) Math.cos(a) * spd,
                    (float) Math.sin(a) * spd,
                    info.radiusOrRange / spd,
                    piercing ? 18f : 14f,
                    count > 1 ? dmg * 0.52f : dmg,
                    ElementType.ICE_MAGIC, true, piercing, freeze, true, crit
                ));
            }
        } else {
            // Radial AoE or sweeping slash
            boolean radial = (slot >= 2 || info.shortTag.equals("WHIRL") || info.shortTag.equals("NOVA"));
            game.audio.play(info.element == ElementType.ICE_MAGIC ? ProceduralAudio.Sfx.SHATTER : ProceduralAudio.Sfx.FIRE_SLASH);
            addShake(5f, 0.18f);

            if (radial) {
                spawnParticles(hero.x, hero.y, 24, info.element.colorRgba, 210f, 7f);
                slashes.add(new GameEntities.SlashArcVfx(hero.x, hero.y, hero.aimAngle, info.radiusOrRange, 0.24f, info.element));
                slashes.add(new GameEntities.SlashArcVfx(hero.x, hero.y, hero.aimAngle + 3.14f, info.radiusOrRange, 0.24f, info.element));
            } else {
                slashes.add(new GameEntities.SlashArcVfx(hero.x, hero.y, hero.aimAngle, info.radiusOrRange, 0.22f, info.element));
                spawnParticles(
                    hero.x + (float) Math.cos(hero.aimAngle) * info.radiusOrRange * 0.5f,
                    hero.y + (float) Math.sin(hero.aimAngle) * info.radiusOrRange * 0.5f,
                    14, info.element.colorRgba, 160f, 6f
                );
            }

            if (enemies != null && targetCb != null) {
                float cosA = (float) Math.cos(hero.aimAngle);
                float sinA = (float) Math.sin(hero.aimAngle);
                for (GameEntities.EnemyEntity en : enemies) {
                    if (!en.alive) continue;
                    float dx = en.x - hero.x;
                    float dy = en.y - hero.y;
                    float d = (float) Math.hypot(dx, dy);
                    if (d <= info.radiusOrRange + 24f) {
                        if (!radial && d > 14f) {
                            float dot = (dx / d) * cosA + (dy / d) * sinA;
                            if (dot < 0.05f) continue;
                        }
                        float ang = (float) Math.atan2(dy, dx);
                        targetCb.onHeroHitEnemy(
                            en, dmg, info.element, crit,
                            info.element == ElementType.ICE_MAGIC,
                            slot >= 2 && info.element == ElementType.ICE_MAGIC,
                            ang, radial ? 240f : 170f
                        );
                    }
                }
            }
        }
        return dmg;
    }

    public void updateVfx(float dt) {
        if (screenShakeTimer > 0f) {
            screenShakeTimer -= dt;
            if (screenShakeTimer <= 0f) screenShakeStrength = 0f;
        }

        Iterator<GameEntities.SlashArcVfx> sit = slashes.iterator();
        while (sit.hasNext()) {
            GameEntities.SlashArcVfx s = sit.next();
            s.life -= dt;
            if (s.life <= 0f) sit.remove();
        }

        Iterator<GameEntities.ParticleFx> pit = particles.iterator();
        while (pit.hasNext()) {
            GameEntities.ParticleFx p = pit.next();
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.vx *= 0.92f;
            p.vy *= 0.92f;
            p.life -= dt;
            if (p.life <= 0f) pit.remove();
        }

        Iterator<GameEntities.FloatingText> tit = texts.iterator();
        while (tit.hasNext()) {
            GameEntities.FloatingText t = tit.next();
            t.y += t.vy * dt;
            t.life -= dt;
            if (t.life <= 0f) tit.remove();
        }
    }

    public void renderWorldVfx(SpriteBatch batch) {
        // Telegraphed AoE ground rings
        for (GameEntities.TelegraphAoe t : telegraphs) {
            float prog = Math.min(1f, t.elapsed / Math.max(0.05f, t.duration));
            if (t.element == ElementType.ICE_MAGIC) {
                batch.setColor(0.22f, 0.78f, 0.98f, 0.22f + prog * 0.35f);
            } else {
                batch.setColor(0.95f, 0.25f, 0.20f, 0.22f + prog * 0.38f);
            }
            float outer = t.radius * 2f;
            batch.draw(game.sprites.circleGlow, t.x - t.radius, t.y - t.radius, outer, outer);
            float inner = outer * prog;
            batch.setColor(1f, 0.95f, 0.85f, 0.45f);
            batch.draw(game.sprites.circleGlow, t.x - inner * 0.5f, t.y - inner * 0.5f, inner, inner);
        }

        // Slash arcs
        for (GameEntities.SlashArcVfx s : slashes) {
            float alpha = Math.max(0f, s.life / s.maxLife);
            if (s.element == ElementType.FIRE_MELEE) {
                batch.setColor(1f, 0.50f, 0.18f, alpha * 0.9f);
            } else if (s.element == ElementType.ICE_MAGIC) {
                batch.setColor(0.36f, 0.88f, 1f, alpha * 0.85f);
            } else {
                batch.setColor(0.92f, 0.96f, 1f, alpha * 0.85f);
            }
            float deg = (float) Math.toDegrees(s.angle);
            float sz = s.radius * 1.4f;
            batch.draw(
                game.sprites.flameArc,
                s.x - sz * 0.3f, s.y - sz * 0.5f,
                sz * 0.3f, sz * 0.5f,
                sz, sz, 1f, 1f, deg
            );
        }

        // Ice Projectiles
        for (GameEntities.ProjectileEntity p : projectiles) {
            batch.setColor(0.38f, 0.90f, 1f, 0.45f);
            batch.draw(game.sprites.circleGlow, p.x - p.radius * 1.6f, p.y - p.radius * 1.6f, p.radius * 3.2f, p.radius * 3.2f);
            batch.setColor(Color.WHITE);
            float deg = (float) Math.toDegrees(Math.atan2(p.vy, p.vx));
            batch.draw(
                game.sprites.frostBolt,
                p.x - 14f, p.y - 14f,
                14f, 14f, 28f, 28f,
                1f, 1f, deg
            );
        }

        // Particles
        for (GameEntities.ParticleFx p : particles) {
            Color c = new Color(p.colorRgba);
            c.a *= Math.max(0f, p.life / p.maxLife);
            batch.setColor(c);
            batch.draw(game.sprites.circleGlow, p.x - p.size, p.y - p.size, p.size * 2f, p.size * 2f);
        }

        // Floating damage & status texts
        BitmapFont f = game.ui.fontSmall;
        float prevScaleX = f.getData().scaleX;
        float prevScaleY = f.getData().scaleY;
        for (GameEntities.FloatingText t : texts) {
            Color c = new Color(t.colorRgba);
            c.a = Math.min(1f, t.life / t.maxLife * 1.4f);
            f.setColor(c);
            f.getData().setScale(prevScaleX * t.scale, prevScaleY * t.scale);
            f.draw(batch, t.text, t.x - 16f, t.y);
        }
        f.getData().setScale(prevScaleX, prevScaleY);
        f.setColor(Color.WHITE);
        batch.setColor(Color.WHITE);
    }

    public static void drawHeroSprite(
        SpriteBatch batch,
        FrostEmberGame game,
        float x, float y, float aimAngle,
        RaceType race, WeaponArchetype weapon,
        boolean blocking, boolean dashing, boolean flying, float hitFlashTimer,
        float animTime
    ) {
        float flyBob = flying ? (4f + (float) Math.sin(animTime * 5f) * 3f) : 0f;
        // Ground shadow (smaller when Angel is flying!)
        batch.setColor(0f, 0f, 0f, flying ? 0.30f : 0.45f);
        float sw = flying ? 26f : 34f;
        batch.draw(game.sprites.circleGlow, x - sw * 0.5f, y - 16f, sw, 14f);

        // Hero race pixel sprite
        if (hitFlashTimer > 0f) batch.setColor(1f, 0.35f, 0.35f, 1f);
        else if (dashing) batch.setColor(0.65f, 0.92f, 1f, 0.72f);
        else batch.setColor(Color.WHITE);

        boolean flipX = Math.cos(aimAngle) < -0.1f;
        TextureRegion reg = game.sprites.raceSprites.get(race);
        float drawX = flipX ? x + 22f : x - 22f;
        float drawW = flipX ? -44f : 44f;
        batch.draw(reg, drawX, y - 18f + flyBob, drawW, 44f);

        // Held Weapon sprite
        if (weapon != null) {
            TextureRegion wReg = game.sprites.weaponIcons.get(weapon);
            float wx = x + (float) Math.cos(aimAngle) * 18f;
            float wy = y + (float) Math.sin(aimAngle) * 18f + flyBob;
            float deg = (float) Math.toDegrees(aimAngle) - 45f;
            batch.setColor(Color.WHITE);
            batch.draw(wReg, wx - 14f, wy - 14f, 14f, 14f, 28f, 28f, 1f, 1f, deg);
        }

        // Active Shield barrier visual
        if (blocking) {
            batch.setColor(0.38f, 0.82f, 1f, 0.48f);
            batch.draw(game.sprites.circleGlow, x - 28f, y - 28f + flyBob, 56f, 56f);
        }
        batch.setColor(Color.WHITE);
    }
}
