package com.frostember.game.entities;

import com.frostember.shared.model.ElementType;
import com.frostember.shared.model.GearItem;

/**
 * Lightweight pooled-style entity data structures for enemies, bosses,
 * Ice Magic projectiles, Fire/Physical melee slash arcs, telegraphed AoEs,
 * floating combat numbers, loot drops, and dungeon shrines.
 */
public final class GameEntities {
    private GameEntities() {}

    public enum EnemyKind {
        FROST_SLIME,   // Melee rusher
        ICE_CULTIST,   // Ranged Ice Magic caster
        EMBER_KNIGHT,  // Heavy Fire Melee charger
        CRIMSON_BAT,   // Fast flanker with minor lifesteal
        BOSS           // Multi-pattern Boss with telegraphed AoEs
    }

    public static class EnemyEntity {
        public final EnemyKind kind;
        public final String name;
        public float x, y, vx, vy;
        public float hp, maxHp;
        public float speed;
        public float attackDamage;
        public float attackCooldown;
        public float specialCooldown;
        public float hitFlashTimer;
        public float chillTimer;
        public float freezeTimer;
        public float freezeImmunityTimer;
        public float burnTimer, burnDps, burnTick;
        public float knockVx, knockVy;
        public int bossPhase = 1;
        public boolean alive = true;

        public EnemyEntity(EnemyKind kind, String name, float x, float y, float diffScale, boolean isBoss) {
            this.kind = kind;
            this.name = name;
            this.x = x;
            this.y = y;

            if (isBoss) {
                this.maxHp = 520f * diffScale;
                this.speed = 92f;
                this.attackDamage = 24f * (float) Math.pow(diffScale, 0.72);
                this.specialCooldown = 2.4f;
            } else if (kind == EnemyKind.EMBER_KNIGHT) {
                this.maxHp = 135f * diffScale;
                this.speed = 88f;
                this.attackDamage = 18f * (float) Math.pow(diffScale, 0.70);
            } else if (kind == EnemyKind.ICE_CULTIST) {
                this.maxHp = 85f * diffScale;
                this.speed = 76f;
                this.attackDamage = 15f * (float) Math.pow(diffScale, 0.70);
            } else if (kind == EnemyKind.CRIMSON_BAT) {
                this.maxHp = 75f * diffScale;
                this.speed = 135f;
                this.attackDamage = 13f * (float) Math.pow(diffScale, 0.68);
            } else {
                this.maxHp = 95f * diffScale;
                this.speed = 98f;
                this.attackDamage = 14f * (float) Math.pow(diffScale, 0.68);
            }
            this.hp = this.maxHp;
            this.attackCooldown = 0.6f;
        }
    }

    public static class ProjectileEntity {
        public float x, y, vx, vy;
        public float life;
        public float radius;
        public float damage;
        public ElementType element; // Strictly ICE_MAGIC for spells!
        public boolean fromPlayer;
        public boolean piercing;
        public boolean applyFreeze;
        public boolean lifesteal;
        public boolean isCrit;

        public ProjectileEntity(
            float x, float y, float vx, float vy, float life,
            float radius, float damage, ElementType element,
            boolean fromPlayer, boolean piercing, boolean applyFreeze,
            boolean lifesteal, boolean isCrit
        ) {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.life = life;
            this.radius = radius;
            this.damage = damage;
            this.element = element;
            this.fromPlayer = fromPlayer;
            this.piercing = piercing;
            this.applyFreeze = applyFreeze;
            this.lifesteal = lifesteal;
            this.isCrit = isCrit;
        }
    }

    public static class SlashArcVfx {
        public float x, y, angle, radius, life, maxLife;
        public ElementType element;

        public SlashArcVfx(float x, float y, float angle, float radius, float life, ElementType element) {
            this.x = x;
            this.y = y;
            this.angle = angle;
            this.radius = radius;
            this.life = life;
            this.maxLife = life;
            this.element = element;
        }
    }

    public static class TelegraphAoe {
        public float x, y, radius, elapsed, duration, damage;
        public ElementType element;
        public boolean triggered = false;
        public boolean fromPlayer = false;

        public TelegraphAoe(float x, float y, float radius, float duration, float damage, ElementType element, boolean fromPlayer) {
            this.x = x;
            this.y = y;
            this.radius = radius;
            this.duration = duration;
            this.damage = damage;
            this.element = element;
            this.fromPlayer = fromPlayer;
        }
    }

    public static class ParticleFx {
        public float x, y, vx, vy, size, life, maxLife;
        public int colorRgba;

        public ParticleFx(float x, float y, float vx, float vy, float size, float life, int colorRgba) {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.size = size;
            this.life = life;
            this.maxLife = life;
            this.colorRgba = colorRgba;
        }
    }

    public static class FloatingText {
        public String text;
        public float x, y, vy, life, maxLife;
        public int colorRgba;
        public float scale;

        public FloatingText(String text, float x, float y, int colorRgba, float scale) {
            this.text = text;
            this.x = x;
            this.y = y;
            this.vy = 38f;
            this.life = 0.85f;
            this.maxLife = 0.85f;
            this.colorRgba = colorRgba;
            this.scale = scale;
        }
    }

    public static class FloorLootEntity {
        public int dropId = -1; // >=0 for networked PvP drops
        public float x, y;
        public int blueGems;
        public GearItem item;
        public float bobTime = 0f;

        public static FloorLootEntity gems(float x, float y, int amount) {
            FloorLootEntity fl = new FloorLootEntity();
            fl.x = x;
            fl.y = y;
            fl.blueGems = amount;
            return fl;
        }

        public static FloorLootEntity gear(int dropId, float x, float y, GearItem item) {
            FloorLootEntity fl = new FloorLootEntity();
            fl.dropId = dropId;
            fl.x = x;
            fl.y = y;
            fl.item = item;
            return fl;
        }
    }

    public static class ShrineEntity {
        public enum Kind { HEAL_FOUNTAIN, FROST_SHRINE, TREASURE_CHEST, EXIT_PORTAL }
        public Kind kind;
        public float x, y;
        public boolean used = false;

        public ShrineEntity(Kind kind, float x, float y) {
            this.kind = kind;
            this.x = x;
            this.y = y;
        }
    }
}
