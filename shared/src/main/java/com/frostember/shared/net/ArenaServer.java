package com.frostember.shared.net;

import com.frostember.shared.model.*;

import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Authoritative Dedicated Multiplayer PvP Arena Server.
 * - Generates random PvP arena maps per match
 * - Spawns random non-gun Melee / Fire-Melee / Ice-Magic / Shield drops every 30 seconds
 * - Supports multiple online/LAN clients simultaneously + optional AI bot backfill
 */
public class ArenaServer {
    public static final float MATCH_DURATION_SEC = 180f;
    public static final int TARGET_BOT_FILL = 4;

    private final int port;
    private final boolean fillBots;
    private volatile boolean running = false;
    private ServerSocket serverSocket;

    private final AtomicInteger idSeq = new AtomicInteger(1);
    private final AtomicInteger dropSeq = new AtomicInteger(1);
    private final Random rng = new Random();

    private long mapSeed;
    private ArenaMapLayout map;
    private float dropTimer = 6.0f;
    private int dropRound = 1;
    private float matchTimeLeft = MATCH_DURATION_SEC;
    private float nextDropX, nextDropY;

    private final Map<Integer, Combatant> combatants = new ConcurrentHashMap<>();
    private final Map<Integer, DropLoot> activeDrops = new ConcurrentHashMap<>();
    private final List<ClientSession> sessions = new CopyOnWriteArrayList<>();

    public static void main(String[] args) throws Exception {
        int port = Protocol.DEFAULT_PORT;
        boolean bots = true;
        if (args.length > 0) port = Integer.parseInt(args[0]);
        if (args.length > 1) bots = Boolean.parseBoolean(args[1]);
        ArenaServer server = new ArenaServer(port, bots);
        server.startBlocking();
    }

    public ArenaServer(int port, boolean fillBots) {
        this.port = port;
        this.fillBots = fillBots;
        resetArenaMatch();
    }

    public boolean isRunning() {
        return running;
    }

    public synchronized void resetArenaMatch() {
        this.mapSeed = rng.nextLong();
        this.map = new ArenaMapLayout(mapSeed);
        this.activeDrops.clear();
        this.dropRound = 1;
        this.dropTimer = 6.0f;
        this.matchTimeLeft = MATCH_DURATION_SEC;
        float[] nextPos = map.randomOpenWorldPos(rng);
        this.nextDropX = nextPos[0];
        this.nextDropY = nextPos[1];

        for (Combatant c : combatants.values()) {
            c.kills = 0;
            c.deaths = 0;
            respawnCombatant(c);
        }
        syncBotCount();
    }

    public void startInBackground() {
        if (running) return;
        Thread t = new Thread(() -> {
            try {
                startBlocking();
            } catch (Exception e) {
                System.err.println("[ArenaServer] Stopped: " + e.getMessage());
            }
        }, "ArenaServer-Main");
        t.setDaemon(true);
        t.start();
    }

    public void startBlocking() throws IOException {
        running = true;
        serverSocket = new ServerSocket(port);
        System.out.println("[ArenaServer] Listening on port " + port + " (seed=" + mapSeed + ")");

        Thread loopThread = new Thread(this::simulationLoop, "ArenaServer-Sim");
        loopThread.setDaemon(true);
        loopThread.start();

        while (running) {
            try {
                Socket sock = serverSocket.accept();
                sock.setTcpNoDelay(true);
                ClientSession session = new ClientSession(sock);
                sessions.add(session);
                new Thread(session, "ClientSession-" + sock.getPort()).start();
            } catch (IOException e) {
                if (running) System.err.println("[ArenaServer] Accept error: " + e.getMessage());
            }
        }
    }

    public void stop() {
        running = false;
        try {
            if (serverSocket != null) serverSocket.close();
        } catch (IOException ignored) {}
        for (ClientSession s : sessions) s.close();
        sessions.clear();
    }

    private void simulationLoop() {
        long last = System.nanoTime();
        float broadcastAccum = 0f;
        while (running) {
            long now = System.nanoTime();
            float dt = Math.min(0.08f, (now - last) / 1_000_000_000f);
            last = now;

            tickSimulation(dt);
            broadcastAccum += dt;
            if (broadcastAccum >= 0.05f) {
                broadcastAccum = 0f;
                broadcastSnapshots();
            }

            try {
                Thread.sleep(16);
            } catch (InterruptedException ignored) {
                break;
            }
        }
    }

    private synchronized void tickSimulation(float dt) {
        matchTimeLeft -= dt;
        dropTimer -= dt;

        // Every 30 seconds: drop a random weapon or shield onto the map
        if (dropTimer <= 0f) {
            spawnRandomWeaponDrop();
            dropTimer = Protocol.WEAPON_DROP_INTERVAL_SEC;
            dropRound++;
            float[] nextPos = map.randomOpenWorldPos(rng);
            nextDropX = nextPos[0];
            nextDropY = nextPos[1];
        }

        for (Combatant c : combatants.values()) {
            if (!c.alive) {
                c.respawnTimer -= dt;
                if (c.respawnTimer <= 0f) {
                    respawnCombatant(c);
                }
                continue;
            }

            c.mana = Math.min(c.maxMana, c.mana + (6f + c.race.baseMagic * 0.25f) * dt);
            if (c.race == RaceType.ANGEL || c.hybrid == RaceType.ANGEL) {
                c.hp = Math.min(c.maxHp, c.hp + 3.2f * dt);
            }
            if (c.chillTimer > 0f) c.chillTimer -= dt;
            if (c.stunTimer > 0f) c.stunTimer -= dt;
            if (c.burnTimer > 0f) {
                c.burnTimer -= dt;
                c.burnTickAccum += dt;
                if (c.burnTickAccum >= 0.6f) {
                    c.burnTickAccum = 0f;
                    applyRawDotDamage(c, c.lastAttackerId, c.burnDps * 0.6f);
                }
            }

            int tx = (int) Math.floor(c.x / Protocol.TILE_SIZE);
            int ty = (int) Math.floor(c.y / Protocol.TILE_SIZE);
            if (tx >= 0 && ty >= 0 && tx < map.size && ty < map.size) {
                int tile = map.tiles[ty][tx];
                if (tile == ArenaMapLayout.TILE_LAVA_CRACK && !c.flying) {
                    c.hazardTick += dt;
                    if (c.hazardTick >= 0.45f) {
                        c.hazardTick = 0f;
                        applyRawDotDamage(c, 0, 14f);
                    }
                } else if (tile == ArenaMapLayout.TILE_HEAL_PAD) {
                    c.hp = Math.min(c.maxHp, c.hp + 12f * dt);
                }
            }

            if (c.isBot) {
                updateBotAI(c, dt);
            }
        }

        if (matchTimeLeft <= 0f) {
            Combatant top = null;
            for (Combatant c : combatants.values()) {
                if (top == null || c.kills > top.kills) top = c;
            }
            String winner = top != null ? top.name : "Draw";
            int reward = top != null ? 45 + top.kills * 12 : 30;
            broadcastLine(Protocol.S_MATCH_END + "|" + Protocol.cleanField(winner) + "|" + reward);
            resetArenaMatch();
            for (ClientSession s : sessions) {
                s.sendWelcome();
            }
        }
    }

    private void updateBotAI(Combatant bot, float dt) {
        if (bot.stunTimer > 0f) return;
        bot.aiCooldown -= dt;
        bot.aiSkillCooldown -= dt;

        DropLoot nearestDrop = null;
        float bestDropDist = 360f;
        for (DropLoot d : activeDrops.values()) {
            float dist = dist(bot.x, bot.y, d.x, d.y);
            if (dist < bestDropDist) {
                bestDropDist = dist;
                nearestDrop = d;
            }
        }

        Combatant target = null;
        float bestDist = 99999f;
        for (Combatant other : combatants.values()) {
            if (other.id == bot.id || !other.alive) continue;
            float d = dist(bot.x, bot.y, other.x, other.y);
            if (d < bestDist) {
                bestDist = d;
                target = other;
            }
        }

        float goalX = bot.x, goalY = bot.y;
        boolean chasingDrop = nearestDrop != null && bestDropDist < 240f;
        if (chasingDrop) {
            goalX = nearestDrop.x;
            goalY = nearestDrop.y;
            if (bestDropDist < 36f) {
                tryPickupDrop(bot, nearestDrop.dropId);
            }
        } else if (target != null) {
            float desired = bot.weaponArch.isRangedIce() ? 210f : 56f;
            float dx = target.x - bot.x;
            float dy = target.y - bot.y;
            float len = (float) Math.hypot(dx, dy);
            if (len > 1f) {
                bot.aimAngle = (float) Math.atan2(dy, dx);
                if (len > desired) {
                    goalX = target.x;
                    goalY = target.y;
                } else if (bot.weaponArch.isRangedIce() && len < 130f) {
                    goalX = bot.x - dx;
                    goalY = bot.y - dy;
                }
            }
        }

        float moveSpd = bot.race.baseMoveSpeed * (bot.chillTimer > 0f ? 0.72f : 1f);
        float dx = goalX - bot.x;
        float dy = goalY - bot.y;
        float len = (float) Math.hypot(dx, dy);
        if (len > 12f) {
            float nx = bot.x + (dx / len) * moveSpd * dt;
            float ny = bot.y + (dy / len) * moveSpd * dt;
            if (!map.isSolidWorld(nx, bot.y)) bot.x = nx;
            if (!map.isSolidWorld(bot.x, ny)) bot.y = ny;
        }

        bot.blocking = (target != null && bestDist < 120f && bot.race == RaceType.SHARK && rng.nextFloat() < 0.25f);

        if (target != null && bot.aiCooldown <= 0f) {
            float atkRange = bot.weaponArch.isRangedIce() ? 310f : 86f;
            if (bestDist <= atkRange + 25f) {
                boolean useSkill = bot.aiSkillCooldown <= 0f && bot.mana >= 20f;
                int kind = useSkill ? (1 + rng.nextInt(4)) : 0;
                ElementType el = bot.weaponArch.defaultElement;
                if (bot.race == RaceType.MAGE) el = ElementType.ICE_MAGIC;
                if (useSkill) {
                    bot.mana -= 20f;
                    bot.aiSkillCooldown = 3.8f;
                }
                bot.aiCooldown = 0.78f / bot.weaponArch.baseAttackSpeed;
                resolveAttack(bot, bot.aimAngle, kind, el, atkRange, 22f + bot.weaponRarity.ordinal() * 7f);
            }
        }
    }

    private void spawnRandomWeaponDrop() {
        GearItem drop = GearGenerator.generatePvpArenaWeaponDrop(rng, dropRound);
        int did = dropSeq.getAndIncrement();
        DropLoot dl = new DropLoot(did, nextDropX, nextDropY, drop);
        activeDrops.put(did, dl);
        broadcastLine(Protocol.S_DROP + "|" + did + "|" + fmt(nextDropX) + "|" + fmt(nextDropY) + "|" + drop.serialize());
    }

    private synchronized void tryPickupDrop(Combatant c, int dropId) {
        if (!c.alive) return;
        DropLoot dl = activeDrops.get(dropId);
        if (dl == null) return;
        if (dist(c.x, c.y, dl.x, dl.y) > 88f) return;

        activeDrops.remove(dropId);
        if (dl.item.slot == GearSlot.WEAPON) {
            c.weaponArch = dl.item.archetype;
            c.weaponRarity = dl.item.rarity;
            c.weaponName = dl.item.name;
            c.weaponBonusDmg = dl.item.getEffectiveAttack() + dl.item.getEffectiveMagic();
        } else if (dl.item.slot == GearSlot.SHIELD) {
            c.armorBonus += dl.item.getEffectiveDefense();
        }
        broadcastLine(Protocol.S_DROP_TAKEN + "|" + dropId + "|" + c.id + "|" + Protocol.cleanField(c.name));
    }

    private synchronized void resolveAttack(
        Combatant atk,
        float aimAngle,
        int kind,
        ElementType el,
        float range,
        float clientSuggestedBase
    ) {
        if (!atk.alive || atk.stunTimer > 0f) return;
        if (el == ElementType.ICE_MAGIC && !atk.weaponArch.isRangedIce() && kind == 0) {
            el = atk.weaponArch.defaultElement;
        }
        float clampedRange = Math.min(350f, Math.max(68f, range));
        float basePower = Math.min(65f, Math.max(14f, clientSuggestedBase * 0.65f + atk.weaponBonusDmg * 0.4f));
        if (kind > 0) basePower *= 1.35f;

        broadcastLine(
            Protocol.S_FX + "|" + atk.id + "|" + kind + "|" + fmt(atk.x) + "|" + fmt(atk.y)
            + "|" + fmt(aimAngle) + "|" + el.ordinal() + "|" + fmt(clampedRange)
        );

        float cosAim = (float) Math.cos(aimAngle);
        float sinAim = (float) Math.sin(aimAngle);

        for (Combatant tgt : combatants.values()) {
            if (tgt.id == atk.id || !tgt.alive) continue;
            float dx = tgt.x - atk.x;
            float dy = tgt.y - atk.y;
            float d = (float) Math.hypot(dx, dy);
            if (d > clampedRange + 26f) continue;

            if (kind < 3 && d > 22f) {
                float dot = (dx / d) * cosAim + (dy / d) * sinAim;
                float minDot = (el == ElementType.ICE_MAGIC) ? 0.78f : 0.25f;
                if (dot < minDot) continue;
            }

            float raw = basePower;
            float def = tgt.race.baseDefense + tgt.armorBonus;
            float dmg = CombatBalance.applyArmorMitigation(raw, def, el);
            boolean crit = rng.nextFloat() < (0.10f + (atk.race == RaceType.WARRIOR ? 0.08f : 0f));
            if (crit) dmg *= 1.55f;

            boolean parried = false;
            if (tgt.blocking) {
                float blockMit = 0.55f + (tgt.race == RaceType.SHARK ? 0.14f : 0f);
                dmg *= (1f - blockMit);
            }

            tgt.hp -= dmg;
            tgt.lastAttackerId = atk.id;

            float ls = atk.race.baseLifesteal + (atk.hybrid == RaceType.VAMPIRE ? 0.06f : 0f);
            if (ls > 0f) {
                atk.hp = Math.min(atk.maxHp, atk.hp + Math.min(28f, dmg * ls));
            }

            boolean chill = el == ElementType.ICE_MAGIC;
            boolean burn = el == ElementType.FIRE_MELEE;
            if (chill) tgt.chillTimer = 2.4f;
            if (burn) {
                tgt.burnTimer = 2.8f;
                tgt.burnDps = Math.max(4f, dmg * 0.22f);
            }

            broadcastLine(
                Protocol.S_HIT + "|" + atk.id + "|" + tgt.id + "|" + fmt(dmg)
                + "|" + crit + "|" + chill + "|" + burn + "|" + parried
            );

            if (tgt.hp <= 0f) {
                handleKill(atk, tgt);
            }
        }
    }

    private void applyRawDotDamage(Combatant tgt, int attackerId, float dmg) {
        if (!tgt.alive) return;
        tgt.hp -= dmg;
        if (tgt.hp <= 0f) {
            Combatant atk = combatants.get(attackerId);
            handleKill(atk, tgt);
        }
    }

    private void handleKill(Combatant atk, Combatant victim) {
        victim.alive = false;
        victim.hp = 0f;
        victim.deaths++;
        victim.respawnTimer = 3.2f;
        if (atk != null && atk.id != victim.id) {
            atk.kills++;
        }
        String kName = atk != null ? atk.name : "Arena Hazard";
        String wpn = atk != null ? atk.weaponName : "Lava";
        int kId = atk != null ? atk.id : 0;
        broadcastLine(
            Protocol.S_KILL + "|" + kId + "|" + Protocol.cleanField(kName)
            + "|" + victim.id + "|" + Protocol.cleanField(victim.name)
            + "|" + Protocol.cleanField(wpn)
        );
    }

    private void respawnCombatant(Combatant c) {
        float[] pos = map.randomOpenWorldPos(rng);
        c.x = pos[0];
        c.y = pos[1];
        c.hp = c.maxHp;
        c.mana = c.maxMana;
        c.alive = true;
        c.chillTimer = 0f;
        c.burnTimer = 0f;
        c.stunTimer = 0f;
    }

    private synchronized void syncBotCount() {
        if (!fillBots) return;
        int humans = 0;
        int bots = 0;
        for (Combatant c : combatants.values()) {
            if (c.isBot) bots++;
            else humans++;
        }
        int desiredBots = Math.max(0, TARGET_BOT_FILL - humans);
        while (bots < desiredBots) {
            int id = idSeq.getAndIncrement();
            RaceType r = RaceType.values()[rng.nextInt(RaceType.values().length)];
            Combatant bot = new Combatant(id, r.displayName + "_Bot" + id, r, null, true);
            respawnCombatant(bot);
            combatants.put(id, bot);
            bots++;
        }
        if (bots > desiredBots) {
            for (Combatant c : new ArrayList<>(combatants.values())) {
                if (c.isBot && bots > desiredBots) {
                    combatants.remove(c.id);
                    broadcastLine(Protocol.S_REMOVE + "|" + c.id);
                    bots--;
                }
            }
        }
    }

    private void broadcastSnapshots() {
        StringBuilder batch = new StringBuilder();
        batch.append(Protocol.S_DROP_TIMER).append('|')
             .append(fmt(Math.max(0f, dropTimer))).append('|')
             .append(fmt(nextDropX)).append('|')
             .append(fmt(nextDropY)).append('\n');

        for (Combatant c : combatants.values()) {
            batch.append(Protocol.S_PLAYER).append('|')
                 .append(c.id).append('|')
                 .append(Protocol.cleanField(c.name)).append('|')
                 .append(c.race.ordinal()).append('|')
                 .append(c.hybrid == null ? -1 : c.hybrid.ordinal()).append('|')
                 .append(fmt(c.x)).append('|').append(fmt(c.y)).append('|')
                 .append(fmt(c.aimAngle)).append('|')
                 .append(fmt(c.hp)).append('|').append(fmt(c.maxHp)).append('|')
                 .append(fmt(c.mana)).append('|').append(fmt(c.maxMana)).append('|')
                 .append(c.kills).append('|').append(c.deaths).append('|')
                 .append(c.blocking).append('|').append(c.dashing).append('|')
                 .append(c.flying).append('|')
                 .append(c.weaponArch.ordinal()).append('|')
                 .append(c.weaponRarity.ordinal()).append('|')
                 .append(c.isBot).append('\n');
        }

        String payload = batch.toString();
        for (ClientSession s : sessions) {
            if (s.joined) s.sendRawBlock(payload);
        }
    }

    private void broadcastLine(String line) {
        String msg = line + "\n";
        for (ClientSession s : sessions) {
            if (s.joined) s.sendRawBlock(msg);
        }
    }

    private static float dist(float x1, float y1, float x2, float y2) {
        return (float) Math.hypot(x2 - x1, y2 - y1);
    }

    private static String fmt(float v) {
        return String.valueOf(Math.round(v * 10f) / 10f);
    }

    private class ClientSession implements Runnable {
        private final Socket socket;
        private BufferedReader in;
        private OutputStream out;
        private Combatant player;
        private volatile boolean joined = false;

        ClientSession(Socket socket) {
            this.socket = socket;
        }

        @Override
        public void run() {
            try {
                in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                out = socket.getOutputStream();

                String line;
                while (running && (line = in.readLine()) != null) {
                    handleLine(line);
                }
            } catch (IOException ignored) {
            } finally {
                cleanup();
            }
        }

        private void handleLine(String line) {
            String[] p = line.split("\\|");
            if (p.length == 0) return;
            String cmd = p[0];

            if (Protocol.C_JOIN.equals(cmd) && p.length >= 5) {
                String name = p[1];
                RaceType race = RaceType.fromOrdinalSafe(parseInt(p[2], 1));
                int hybOrd = parseInt(p[3], -1);
                RaceType hyb = hybOrd >= 0 ? RaceType.fromOrdinalSafe(hybOrd) : null;
                int pid = idSeq.getAndIncrement();
                player = new Combatant(pid, name, race, hyb, false);
                synchronized (ArenaServer.this) {
                    respawnCombatant(player);
                    combatants.put(pid, player);
                    syncBotCount();
                }
                sendWelcome();
                joined = true;
            } else if (Protocol.C_STATE.equals(cmd) && player != null && p.length >= 10) {
                if (player.alive) {
                    float nx = parseFloat(p[1], player.x);
                    float ny = parseFloat(p[2], player.y);
                    if (!map.isSolidWorld(nx, ny)) {
                        player.x = nx;
                        player.y = ny;
                    }
                    player.aimAngle = parseFloat(p[3], player.aimAngle);
                    player.blocking = Boolean.parseBoolean(p[6]);
                    player.dashing = Boolean.parseBoolean(p[7]);
                    player.flying = Boolean.parseBoolean(p[8]) || player.race.canFly || player.hybrid == RaceType.ANGEL;
                    WeaponArchetype clientWpn = WeaponArchetype.fromOrdinalSafe(parseInt(p[9], 0));
                    if (clientWpn.slot == GearSlot.WEAPON && player.weaponBonusDmg <= 1f) {
                        player.weaponArch = clientWpn;
                    }
                }
            } else if (Protocol.C_ATTACK.equals(cmd) && player != null && p.length >= 6) {
                float aim = parseFloat(p[1], player.aimAngle);
                int kind = parseInt(p[2], 0);
                ElementType el = ElementType.fromOrdinalSafe(parseInt(p[3], 0));
                float range = parseFloat(p[4], 80f);
                float dmg = parseFloat(p[5], 20f);
                resolveAttack(player, aim, kind, el, range, dmg);
            } else if (Protocol.C_PICKUP.equals(cmd) && player != null && p.length >= 2) {
                tryPickupDrop(player, parseInt(p[1], -1));
            } else if (Protocol.C_PING.equals(cmd) && p.length >= 2) {
                sendRawBlock(Protocol.S_PONG + "|" + p[1] + "\n");
            }
        }

        void sendWelcome() {
            if (player == null) return;
            sendRawBlock(
                Protocol.S_WELCOME + "|" + player.id + "|" + mapSeed + "|"
                + fmt(dropTimer) + "|" + fmt(matchTimeLeft) + "\n"
            );
            for (DropLoot dl : activeDrops.values()) {
                sendRawBlock(
                    Protocol.S_DROP + "|" + dl.dropId + "|" + fmt(dl.x) + "|" + fmt(dl.y)
                    + "|" + dl.item.serialize() + "\n"
                );
            }
        }

        synchronized void sendRawBlock(String raw) {
            if (out == null) return;
            try {
                out.write(raw.getBytes(StandardCharsets.UTF_8));
                out.flush();
            } catch (IOException e) {
                close();
            }
        }

        void close() {
            try { socket.close(); } catch (IOException ignored) {}
        }

        private void cleanup() {
            sessions.remove(this);
            if (player != null) {
                combatants.remove(player.id);
                broadcastLine(Protocol.S_REMOVE + "|" + player.id);
                synchronized (ArenaServer.this) {
                    syncBotCount();
                }
            }
            close();
        }
    }

    private static class Combatant {
        final int id;
        final String name;
        final RaceType race;
        final RaceType hybrid;
        final boolean isBot;

        float x, y, aimAngle;
        float hp, maxHp, mana, maxMana;
        int kills, deaths;
        boolean alive = true;
        boolean blocking, dashing, flying;
        float respawnTimer, chillTimer, burnTimer, burnTickAccum, burnDps, stunTimer, hazardTick;
        int lastAttackerId;

        WeaponArchetype weaponArch;
        Rarity weaponRarity = Rarity.UNCOMMON;
        String weaponName;
        float weaponBonusDmg = 0f;
        float armorBonus = 0f;

        float aiCooldown = 0.5f;
        float aiSkillCooldown = 2.0f;

        Combatant(int id, String name, RaceType race, RaceType hybrid, boolean isBot) {
            this.id = id;
            this.name = name;
            this.race = race;
            this.hybrid = hybrid;
            this.isBot = isBot;
            this.maxHp = 220f + race.baseHp * 0.7f;
            this.hp = maxHp;
            this.maxMana = 120f + race.baseMana * 0.5f;
            this.mana = maxMana;
            this.flying = race.canFly || hybrid == RaceType.ANGEL;
            this.weaponArch = (race == RaceType.MAGE || race == RaceType.ANGEL)
                ? WeaponArchetype.FROST_WAND
                : (race == RaceType.WARRIOR ? WeaponArchetype.EMBER_BLADE : WeaponArchetype.BROADSWORD);
            this.weaponName = weaponArch.title;
        }
    }

    private static class DropLoot {
        final int dropId;
        final float x, y;
        final GearItem item;

        DropLoot(int dropId, float x, float y, GearItem item) {
            this.dropId = dropId;
            this.x = x;
            this.y = y;
            this.item = item;
        }
    }

    private static int parseInt(String s, int def) {
        try { return Integer.parseInt(s); } catch (Exception e) { return def; }
    }

    private static float parseFloat(String s, float def) {
        try { return Float.parseFloat(s); } catch (Exception e) { return def; }
    }
}
