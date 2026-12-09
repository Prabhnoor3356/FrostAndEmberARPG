package com.frostember.shared.net;

/**
 * Text-framed TCP protocol shared between the Android client and Java ArenaServer.
 * Messages are newline-delimited frames with pipe-separated fields for zero-dependency reliability.
 */
public final class Protocol {
    private Protocol() {}

    public static final int DEFAULT_PORT = 7777;
    public static final float WEAPON_DROP_INTERVAL_SEC = 30.0f;
    public static final int ARENA_MAP_TILES = 42;
    public static final float TILE_SIZE = 48f;

    // Client -> Server commands
    public static final String C_JOIN = "JOIN";       // JOIN|name|raceOrd|hybridOrd|powerScore
    public static final String C_STATE = "STATE";     // STATE|x|y|aimAngle|vx|vy|blocking|dashing|flying|weaponArchOrd
    public static final String C_ATTACK = "ATTACK";   // ATTACK|aimAngle|kind(0=basic,1..4=skill)|elementOrd|range|damage
    public static final String C_PICKUP = "PICKUP";   // PICKUP|dropId
    public static final String C_PING = "PING";       // PING|clientMs

    // Server -> Client commands
    public static final String S_WELCOME = "WELCOME"; // WELCOME|playerId|mapSeed|dropCountdown|matchTimeLeft
    public static final String S_PLAYER = "PLAYER";   // PLAYER|id|name|raceOrd|hybridOrd|x|y|aim|hp|maxHp|mana|maxMana|kills|deaths|blocking|dashing|flying|weaponArchOrd|weaponRarityOrd|isBot
    public static final String S_REMOVE = "REMOVE";   // REMOVE|playerId
    public static final String S_DROP = "DROP";       // DROP|dropId|x|y|gearSerialized
    public static final String S_DROP_TAKEN = "TAKEN";// TAKEN|dropId|byPlayerId|byName
    public static final String S_DROP_TIMER = "DTIMER";// DTIMER|secondsRemaining|nextDropX|nextDropY
    public static final String S_FX = "FX";           // FX|sourceId|kind|x|y|angle|elementOrd|radius
    public static final String S_HIT = "HIT";         // HIT|attackerId|targetId|damage|crit|chill|burn|parried
    public static final String S_KILL = "KILL";       // KILL|killerId|killerName|victimId|victimName|weaponName
    public static final String S_MATCH_END = "MEND";  // MEND|winnerName|gemsReward
    public static final String S_PONG = "PONG";       // PONG|clientMs

    public static String cleanField(String s) {
        if (s == null) return "";
        return s.replace("|", " ").replace("\n", "").replace("\r", "");
    }
}
