package com.frostember.game.net;

import com.frostember.shared.model.*;
import com.frostember.shared.net.Protocol;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Threaded non-blocking TCP client connecting the libGDX Android game to ArenaServer.
 */
public class MultiplayerClient {
    public static class RemotePlayer {
        public int id;
        public String name;
        public RaceType race = RaceType.WARRIOR;
        public RaceType hybrid;
        public float x, y, aimAngle;
        public float hp, maxHp, mana, maxMana;
        public int kills, deaths;
        public boolean blocking, dashing, flying, isBot;
        public WeaponArchetype weaponArch = WeaponArchetype.BROADSWORD;
        public Rarity weaponRarity = Rarity.COMMON;
        public float hitFlashTimer = 0f;
    }

    public static class RemoteDrop {
        public int dropId;
        public float x, y;
        public GearItem item;
    }

    public static class FxEvent {
        public int sourceId, kind;
        public float x, y, angle, radius;
        public ElementType element;
    }

    public static class HitEvent {
        public int attackerId, targetId;
        public float damage;
        public boolean crit, chill, burn, parried;
    }

    public volatile boolean connected = false;
    public volatile String statusText = "Disconnected";
    public volatile int localPlayerId = -1;
    public volatile long mapSeed = 0L;
    public volatile float dropCountdown = 30f;
    public volatile float nextDropX = 0f, nextDropY = 0f;
    public volatile float matchTimeLeft = 180f;
    public volatile int pingMs = 0;

    public final Map<Integer, RemotePlayer> players = new ConcurrentHashMap<>();
    public final Map<Integer, RemoteDrop> drops = new ConcurrentHashMap<>();
    public final ConcurrentLinkedQueue<FxEvent> fxEvents = new ConcurrentLinkedQueue<>();
    public final ConcurrentLinkedQueue<HitEvent> hitEvents = new ConcurrentLinkedQueue<>();
    public final ConcurrentLinkedQueue<String> feedMessages = new ConcurrentLinkedQueue<>();
    public final ConcurrentLinkedQueue<String> matchEndQueue = new ConcurrentLinkedQueue<>();
    public final ConcurrentLinkedQueue<Boolean> mapReloadQueue = new ConcurrentLinkedQueue<>();

    private Socket socket;
    private OutputStream out;
    private volatile boolean stopRequested = false;

    public void connect(String host, int port, SaveData save) {
        disconnect();
        stopRequested = false;
        statusText = "Connecting to " + host + ":" + port + "...";

        Thread t = new Thread(() -> {
            try {
                socket = new Socket();
                socket.connect(new InetSocketAddress(host, port), 4500);
                socket.setTcpNoDelay(true);
                out = socket.getOutputStream();
                BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                connected = true;
                statusText = "Connected";

                int hyb = save.hybridRune == null ? -1 : save.hybridRune.ordinal();
                sendLine(
                    Protocol.C_JOIN + "|" + Protocol.cleanField(save.playerName)
                    + "|" + save.selectedRace.ordinal()
                    + "|" + hyb
                    + "|" + save.getEquippedPower()
                );

                String line;
                while (!stopRequested && (line = in.readLine()) != null) {
                    parseLine(line);
                }
            } catch (Exception e) {
                statusText = "Connection failed: " + e.getMessage();
            } finally {
                connected = false;
            }
        }, "MultiplayerClient-Net");
        t.setDaemon(true);
        t.start();
    }

    public void disconnect() {
        stopRequested = true;
        connected = false;
        localPlayerId = -1;
        players.clear();
        drops.clear();
        try {
            if (socket != null) socket.close();
        } catch (IOException ignored) {}
    }

    public void sendState(
        float x, float y, float aim, float vx, float vy,
        boolean blocking, boolean dashing, boolean flying, WeaponArchetype arch
    ) {
        if (!connected) return;
        sendLine(
            Protocol.C_STATE + "|" + fmt(x) + "|" + fmt(y) + "|" + fmt(aim)
            + "|" + fmt(vx) + "|" + fmt(vy)
            + "|" + blocking + "|" + dashing + "|" + flying + "|" + arch.ordinal()
        );
    }

    public void sendAttack(float aimAngle, int kind, ElementType element, float range, float baseDamage) {
        if (!connected) return;
        sendLine(
            Protocol.C_ATTACK + "|" + fmt(aimAngle) + "|" + kind + "|" + element.ordinal()
            + "|" + fmt(range) + "|" + fmt(baseDamage)
        );
    }

    public void sendPickup(int dropId) {
        if (!connected) return;
        sendLine(Protocol.C_PICKUP + "|" + dropId);
    }

    public void sendPing() {
        if (!connected) return;
        sendLine(Protocol.C_PING + "|" + System.currentTimeMillis());
    }

    private synchronized void sendLine(String line) {
        if (out == null) return;
        try {
            out.write((line + "\n").getBytes(StandardCharsets.UTF_8));
            out.flush();
        } catch (IOException e) {
            connected = false;
            statusText = "Disconnected";
        }
    }

    private void parseLine(String line) {
        String[] p = line.split("\\|");
        if (p.length == 0) return;
        String cmd = p[0];

        if (Protocol.S_WELCOME.equals(cmd) && p.length >= 5) {
            localPlayerId = parseInt(p[1], -1);
            mapSeed = parseLong(p[2], 1L);
            dropCountdown = parseFloat(p[3], 30f);
            matchTimeLeft = parseFloat(p[4], 180f);
            drops.clear();
            mapReloadQueue.add(Boolean.TRUE);
        } else if (Protocol.S_DROP_TIMER.equals(cmd) && p.length >= 4) {
            dropCountdown = parseFloat(p[1], dropCountdown);
            nextDropX = parseFloat(p[2], nextDropX);
            nextDropY = parseFloat(p[3], nextDropY);
        } else if (Protocol.S_PLAYER.equals(cmd) && p.length >= 20) {
            int id = parseInt(p[1], -1);
            if (id < 0) return;
            RemotePlayer rp = players.computeIfAbsent(id, k -> new RemotePlayer());
            rp.id = id;
            rp.name = p[2];
            rp.race = RaceType.fromOrdinalSafe(parseInt(p[3], 1));
            int hyb = parseInt(p[4], -1);
            rp.hybrid = hyb >= 0 ? RaceType.fromOrdinalSafe(hyb) : null;
            rp.x = parseFloat(p[5], rp.x);
            rp.y = parseFloat(p[6], rp.y);
            rp.aimAngle = parseFloat(p[7], rp.aimAngle);
            rp.hp = parseFloat(p[8], rp.hp);
            rp.maxHp = parseFloat(p[9], rp.maxHp);
            rp.mana = parseFloat(p[10], rp.mana);
            rp.maxMana = parseFloat(p[11], rp.maxMana);
            rp.kills = parseInt(p[12], 0);
            rp.deaths = parseInt(p[13], 0);
            rp.blocking = Boolean.parseBoolean(p[14]);
            rp.dashing = Boolean.parseBoolean(p[15]);
            rp.flying = Boolean.parseBoolean(p[16]);
            rp.weaponArch = WeaponArchetype.fromOrdinalSafe(parseInt(p[17], 0));
            rp.weaponRarity = Rarity.fromOrdinalSafe(parseInt(p[18], 0));
            rp.isBot = Boolean.parseBoolean(p[19]);
        } else if (Protocol.S_REMOVE.equals(cmd) && p.length >= 2) {
            players.remove(parseInt(p[1], -1));
        } else if (Protocol.S_DROP.equals(cmd) && p.length >= 5) {
            int did = parseInt(p[1], -1);
            float dx = parseFloat(p[2], 0f);
            float dy = parseFloat(p[3], 0f);
            GearItem gi = GearItem.deserialize(p[4]);
            if (did >= 0 && gi != null) {
                RemoteDrop rd = new RemoteDrop();
                rd.dropId = did;
                rd.x = dx;
                rd.y = dy;
                rd.item = gi;
                drops.put(did, rd);
                pushFeed("WEAPON DROP: " + gi.rarity.label + " " + gi.name + "!");
            }
        } else if (Protocol.S_DROP_TAKEN.equals(cmd) && p.length >= 4) {
            int did = parseInt(p[1], -1);
            RemoteDrop removed = drops.remove(did);
            String who = p[3];
            if (removed != null) {
                pushFeed(who + " claimed " + removed.item.name + "!");
            }
        } else if (Protocol.S_FX.equals(cmd) && p.length >= 8) {
            FxEvent fx = new FxEvent();
            fx.sourceId = parseInt(p[1], 0);
            fx.kind = parseInt(p[2], 0);
            fx.x = parseFloat(p[3], 0f);
            fx.y = parseFloat(p[4], 0f);
            fx.angle = parseFloat(p[5], 0f);
            fx.element = ElementType.fromOrdinalSafe(parseInt(p[6], 0));
            fx.radius = parseFloat(p[7], 80f);
            fxEvents.add(fx);
        } else if (Protocol.S_HIT.equals(cmd) && p.length >= 8) {
            HitEvent h = new HitEvent();
            h.attackerId = parseInt(p[1], 0);
            h.targetId = parseInt(p[2], 0);
            h.damage = parseFloat(p[3], 0f);
            h.crit = Boolean.parseBoolean(p[4]);
            h.chill = Boolean.parseBoolean(p[5]);
            h.burn = Boolean.parseBoolean(p[6]);
            h.parried = Boolean.parseBoolean(p[7]);
            hitEvents.add(h);
        } else if (Protocol.S_KILL.equals(cmd) && p.length >= 6) {
            pushFeed(p[2] + " [" + p[5] + "] slain " + p[4]);
        } else if (Protocol.S_MATCH_END.equals(cmd) && p.length >= 3) {
            matchEndQueue.add(p[1] + "|" + p[2]);
        } else if (Protocol.S_PONG.equals(cmd) && p.length >= 2) {
            long sent = parseLong(p[1], System.currentTimeMillis());
            pingMs = (int) Math.max(0L, System.currentTimeMillis() - sent);
        }
    }

    private void pushFeed(String msg) {
        feedMessages.add(msg);
        while (feedMessages.size() > 6) {
            feedMessages.poll();
        }
    }

    private static String fmt(float v) {
        return String.valueOf(Math.round(v * 10f) / 10f);
    }

    private static int parseInt(String s, int def) {
        try { return Integer.parseInt(s); } catch (Exception e) { return def; }
    }

    private static long parseLong(String s, long def) {
        try { return Long.parseLong(s); } catch (Exception e) { return def; }
    }

    private static float parseFloat(String s, float def) {
        try { return Float.parseFloat(s); } catch (Exception e) { return def; }
    }
}
