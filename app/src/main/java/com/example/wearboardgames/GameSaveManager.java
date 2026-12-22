package com.example.wearboardgames;

import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;

/**
 * Versioned per-game multi-slot save store.
 *
 * Each persistable game owns:
 * - Slot 0 ({@link #SLOT_AUTO}): automatic save slot (also mirrored to legacy single-slot keys).
 * - Slot 1 ({@link #SLOT_MANUAL_1}): manual save slot 1.
 * - Slot 2 ({@link #SLOT_MANUAL_2}): manual save slot 2.
 *
 * Critical mutations use {@code commit()} so Wear OS ambient kills or rapid exits never drop
 * pending asynchronous SharedPreferences writes.
 */
public final class GameSaveManager {
    private static final int FORMAT = 1;
    private static final String KEY_INDEX = "save_slots_index";

    public static final int SLOT_AUTO = 0;
    public static final int SLOT_MANUAL_1 = 1;
    public static final int SLOT_MANUAL_2 = 2;
    public static final int SLOT_COUNT = 3;

    private static final ThreadLocal<Integer> ACTIVE_SLOT = new ThreadLocal<Integer>() {
        @Override protected Integer initialValue() { return SLOT_AUTO; }
    };

    private GameSaveManager() {}

    /** Runs {@code action} with {@code save}/{@code load} transparently routed to {@code slot}. */
    public static void runWithSlot(int slot, Runnable action) {
        int prev = activeSlot();
        ACTIVE_SLOT.set(clampSlot(slot));
        try {
            action.run();
        } finally {
            ACTIVE_SLOT.set(prev);
        }
    }

    public static int activeSlot() {
        Integer v = ACTIVE_SLOT.get();
        return v == null ? SLOT_AUTO : v;
    }

    private static int clampSlot(int slot) {
        if (slot < 0) return SLOT_AUTO;
        if (slot >= SLOT_COUNT) return SLOT_COUNT - 1;
        return slot;
    }

    public static void save(SharedPreferences prefs, int gameId, int saveVersion, boolean ai, String payload) {
        saveToSlot(prefs, gameId, activeSlot(), saveVersion, ai, payload);
    }

    public static void saveToSlot(SharedPreferences prefs, int gameId, int slot, int saveVersion, boolean ai, String payload) {
        int s = clampSlot(slot);
        String safePayload = payload == null ? "" : payload;
        long ts = System.currentTimeMillis();

        if (s == SLOT_AUTO) {
            List<Integer> index = readIndex(prefs);
            index.remove(Integer.valueOf(gameId));
            index.add(0, gameId);

            prefs.edit()
                    .putBoolean(slotHasKey(gameId), true)
                    .putInt(slotVerKey(gameId), saveVersion)
                    .putBoolean(slotAiKey(gameId), ai)
                    .putString(slotDataKey(gameId), safePayload)
                    .putLong(slotTsKey(gameId), ts)
                    .putString(KEY_INDEX, joinIndex(index))
                    // Mirror most recent auto-save to legacy single-slot keys.
                    .putBoolean("has_save", true)
                    .putInt("last_mode", gameId)
                    .putInt("save_version", saveVersion)
                    .putBoolean("save_ai", ai)
                    .putString("save_data", safePayload)
                    .putInt("save_format", FORMAT)
                    .putLong("save_timestamp", ts)
                    .commit();
        } else {
            prefs.edit()
                    .putBoolean(manualHasKey(gameId, s), true)
                    .putInt(manualVerKey(gameId, s), saveVersion)
                    .putBoolean(manualAiKey(gameId, s), ai)
                    .putString(manualDataKey(gameId, s), safePayload)
                    .putLong(manualTsKey(gameId, s), ts)
                    .commit();
        }
    }

    public static SaveRecord load(SharedPreferences prefs, int gameId) {
        return loadFromSlot(prefs, gameId, activeSlot());
    }

    public static SaveRecord loadFromSlot(SharedPreferences prefs, int gameId, int slot) {
        int s = clampSlot(slot);
        if (s == SLOT_AUTO) {
            if (prefs.getBoolean(slotHasKey(gameId), false)) {
                return new SaveRecord(
                        gameId,
                        prefs.getInt(slotVerKey(gameId), 1),
                        prefs.getBoolean(slotAiKey(gameId), true),
                        prefs.getString(slotDataKey(gameId), ""),
                        prefs.getLong(slotTsKey(gameId), 0L));
            }
            if (prefs.getBoolean("has_save", false) && prefs.getInt("last_mode", -1) == gameId) {
                return new SaveRecord(
                        gameId,
                        prefs.getInt("save_version", 1),
                        prefs.getBoolean("save_ai", true),
                        prefs.getString("save_data", ""),
                        prefs.getLong("save_timestamp", 0L));
            }
            return null;
        }
        if (prefs.getBoolean(manualHasKey(gameId, s), false)) {
            return new SaveRecord(
                    gameId,
                    prefs.getInt(manualVerKey(gameId, s), 1),
                    prefs.getBoolean(manualAiKey(gameId, s), true),
                    prefs.getString(manualDataKey(gameId, s), ""),
                    prefs.getLong(manualTsKey(gameId, s), 0L));
        }
        return null;
    }

    public static boolean hasSave(SharedPreferences prefs, int gameId) {
        return hasSlot(prefs, gameId, SLOT_AUTO);
    }

    public static boolean hasSlot(SharedPreferences prefs, int gameId, int slot) {
        int s = clampSlot(slot);
        if (s == SLOT_AUTO) {
            if (prefs.getBoolean(slotHasKey(gameId), false)) return true;
            return prefs.getBoolean("has_save", false) && prefs.getInt("last_mode", -1) == gameId;
        }
        return prefs.getBoolean(manualHasKey(gameId, s), false);
    }

    public static long slotTimestamp(SharedPreferences prefs, int gameId, int slot) {
        int s = clampSlot(slot);
        if (s == SLOT_AUTO) {
            if (prefs.getBoolean(slotHasKey(gameId), false)) return prefs.getLong(slotTsKey(gameId), 0L);
            if (prefs.getBoolean("has_save", false) && prefs.getInt("last_mode", -1) == gameId) {
                return prefs.getLong("save_timestamp", 0L);
            }
            return 0L;
        }
        return prefs.getBoolean(manualHasKey(gameId, s), false) ? prefs.getLong(manualTsKey(gameId, s), 0L) : 0L;
    }

    public static void clearSlot(SharedPreferences prefs, int gameId, int slot) {
        int s = clampSlot(slot);
        if (s == SLOT_AUTO) {
            clearIfGame(prefs, gameId);
            return;
        }
        if (!prefs.getBoolean(manualHasKey(gameId, s), false)) return;
        prefs.edit()
                .putBoolean(manualHasKey(gameId, s), false)
                .remove(manualVerKey(gameId, s))
                .remove(manualAiKey(gameId, s))
                .remove(manualDataKey(gameId, s))
                .remove(manualTsKey(gameId, s))
                .commit();
    }

    /** Returns all auto-saved game modes ordered from most recently saved to oldest. */
    public static List<Integer> savedGameIds(SharedPreferences prefs) {
        List<Integer> result = new ArrayList<>();
        for (int id : readIndex(prefs)) {
            if (prefs.getBoolean(slotHasKey(id), false) && !result.contains(id)) {
                result.add(id);
            }
        }
        if (prefs.getBoolean("has_save", false)) {
            int legacyMode = prefs.getInt("last_mode", -1);
            if (legacyMode >= 0 && !result.contains(legacyMode)) {
                result.add(0, legacyMode);
            }
        }
        return result;
    }

    public static void clearIfGame(SharedPreferences prefs, int gameId) {
        boolean hadSlot = prefs.getBoolean(slotHasKey(gameId), false);
        boolean wasLegacy = prefs.getBoolean("has_save", false) && prefs.getInt("last_mode", -1) == gameId;
        if (!hadSlot && !wasLegacy) return;

        List<Integer> index = readIndex(prefs);
        index.remove(Integer.valueOf(gameId));

        SharedPreferences.Editor e = prefs.edit();
        if (hadSlot) {
            e.putBoolean(slotHasKey(gameId), false)
                    .remove(slotVerKey(gameId))
                    .remove(slotAiKey(gameId))
                    .remove(slotDataKey(gameId))
                    .remove(slotTsKey(gameId));
        }
        e.putString(KEY_INDEX, joinIndex(index));

        if (wasLegacy) {
            Integer next = findFirstActive(prefs, index, gameId);
            if (next != null) {
                e.putBoolean("has_save", true)
                        .putInt("last_mode", next)
                        .putInt("save_version", prefs.getInt(slotVerKey(next), 1))
                        .putBoolean("save_ai", prefs.getBoolean(slotAiKey(next), true))
                        .putString("save_data", prefs.getString(slotDataKey(next), ""))
                        .putInt("save_format", FORMAT)
                        .putLong("save_timestamp", prefs.getLong(slotTsKey(next), 0L));
            } else {
                e.putBoolean("has_save", false).remove("save_timestamp");
            }
        }
        e.commit();
    }

    private static Integer findFirstActive(SharedPreferences prefs, List<Integer> index, int excluded) {
        for (int id : index) {
            if (id != excluded && prefs.getBoolean(slotHasKey(id), false)) return id;
        }
        return null;
    }

    private static List<Integer> readIndex(SharedPreferences prefs) {
        List<Integer> list = new ArrayList<>();
        String raw = prefs.getString(KEY_INDEX, "");
        if (raw == null || raw.isEmpty()) return list;
        for (String part : raw.split(",")) {
            if (part.isEmpty()) continue;
            try {
                int id = Integer.parseInt(part.trim());
                if (!list.contains(id)) list.add(id);
            } catch (NumberFormatException ignored) { }
        }
        return list;
    }

    private static String joinIndex(List<Integer> ids) {
        if (ids.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(ids.get(i));
        }
        return sb.toString();
    }

    private static String slotHasKey(int gameId) { return "save_slot_has_" + gameId; }
    private static String slotVerKey(int gameId) { return "save_slot_ver_" + gameId; }
    private static String slotAiKey(int gameId) { return "save_slot_ai_" + gameId; }
    private static String slotDataKey(int gameId) { return "save_slot_data_" + gameId; }
    private static String slotTsKey(int gameId) { return "save_slot_ts_" + gameId; }

    private static String manualHasKey(int gameId, int slot) { return "save_mslot_" + slot + "_has_" + gameId; }
    private static String manualVerKey(int gameId, int slot) { return "save_mslot_" + slot + "_ver_" + gameId; }
    private static String manualAiKey(int gameId, int slot) { return "save_mslot_" + slot + "_ai_" + gameId; }
    private static String manualDataKey(int gameId, int slot) { return "save_mslot_" + slot + "_data_" + gameId; }
    private static String manualTsKey(int gameId, int slot) { return "save_mslot_" + slot + "_ts_" + gameId; }

    public static final class SaveRecord {
        public final int gameId, version;
        public final boolean ai;
        public final String payload;
        public final long timestamp;
        SaveRecord(int gameId, int version, boolean ai, String payload, long timestamp) {
            this.gameId = gameId; this.version = version; this.ai = ai; this.payload = payload; this.timestamp = timestamp;
        }
    }
}
