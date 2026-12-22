package com.example.wearboardgames;

import android.content.SharedPreferences;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.*;

/** Locks the user-visible settings to behavior that can be verified without Android UI. */
public class AppSettingsTest {
    @Test public void performanceModesHaveDistinctFrameBudgets() {
        FakePrefs p = new FakePrefs();
        assertEquals(24L, AppSettings.frameDelayMs(p));
        p.edit().putString(AppSettings.KEY_PERFORMANCE, "smooth").apply();
        assertEquals(0L, AppSettings.frameDelayMs(p));
        p.edit().putString(AppSettings.KEY_PERFORMANCE, "saver").apply();
        assertEquals(40L, AppSettings.frameDelayMs(p));
    }

    @Test public void rotarySensitivityAndAiDifficultyDefaultAndSwitchCleanly() {
        FakePrefs p = new FakePrefs();
        assertEquals(1.0f, AppSettings.rotaryScale(p), 0.001f);
        p.edit().putString(AppSettings.KEY_ROTARY_SENSITIVITY, "low").apply();
        assertEquals(0.65f, AppSettings.rotaryScale(p), 0.001f);
        p.edit().putString(AppSettings.KEY_ROTARY_SENSITIVITY, "high").apply();
        assertEquals(1.45f, AppSettings.rotaryScale(p), 0.001f);

        assertEquals(AppSettings.AI_NORMAL, AppSettings.aiDifficulty(p));
        p.edit().putString(AppSettings.KEY_AI_DIFFICULTY, "easy").apply();
        assertEquals(AppSettings.AI_EASY, AppSettings.aiDifficulty(p));
        p.edit().putString(AppSettings.KEY_AI_DIFFICULTY, "master").apply();
        assertEquals(AppSettings.AI_MASTER, AppSettings.aiDifficulty(p));
    }

    @Test public void moveConfirmationDefaultsOnAndCanBeDisabled() {
        FakePrefs p = new FakePrefs();
        assertTrue(AppSettings.moveConfirm(p));
        p.edit().putBoolean(AppSettings.KEY_MOVE_CONFIRM, false).apply();
        assertFalse(AppSettings.moveConfirm(p));
    }

    @Test public void richEffectsRespectAnimationAndSaverSettings() {
        FakePrefs p = new FakePrefs();
        assertTrue(AppSettings.richEffects(p));
        p.edit().putBoolean(AppSettings.KEY_ANIMATIONS, false).apply();
        assertFalse(AppSettings.richEffects(p));
        p.edit().putBoolean(AppSettings.KEY_ANIMATIONS, true)
                .putString(AppSettings.KEY_PERFORMANCE, "saver").apply();
        assertFalse(AppSettings.richEffects(p));
    }

    private static final class FakePrefs implements SharedPreferences {
        private final Map<String,Object> values = new HashMap<>();
        @Override public Map<String, ?> getAll() { return Collections.unmodifiableMap(values); }
        @Override public String getString(String key, String defValue) { Object v=values.get(key); return v instanceof String?(String)v:defValue; }
        @SuppressWarnings("unchecked") @Override public Set<String> getStringSet(String key, Set<String> defValue) { Object v=values.get(key); return v instanceof Set?(Set<String>)v:defValue; }
        @Override public int getInt(String key, int defValue) { Object v=values.get(key); return v instanceof Integer?(Integer)v:defValue; }
        @Override public long getLong(String key, long defValue) { Object v=values.get(key); return v instanceof Long?(Long)v:defValue; }
        @Override public float getFloat(String key, float defValue) { Object v=values.get(key); return v instanceof Float?(Float)v:defValue; }
        @Override public boolean getBoolean(String key, boolean defValue) { Object v=values.get(key); return v instanceof Boolean?(Boolean)v:defValue; }
        @Override public boolean contains(String key) { return values.containsKey(key); }
        @Override public Editor edit() { return new FakeEditor(); }
        @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) { }
        @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) { }

        private final class FakeEditor implements Editor {
            private final Map<String,Object> puts=new HashMap<>(); private final Set<String> removes=new HashSet<>(); private boolean clear;
            @Override public Editor putString(String key,String value){puts.put(key,value);return this;}
            @Override public Editor putStringSet(String key,Set<String> value){puts.put(key,value==null?null:new HashSet<>(value));return this;}
            @Override public Editor putInt(String key,int value){puts.put(key,value);return this;}
            @Override public Editor putLong(String key,long value){puts.put(key,value);return this;}
            @Override public Editor putFloat(String key,float value){puts.put(key,value);return this;}
            @Override public Editor putBoolean(String key,boolean value){puts.put(key,value);return this;}
            @Override public Editor remove(String key){removes.add(key);return this;}
            @Override public Editor clear(){clear=true;return this;}
            @Override public boolean commit(){apply();return true;}
            @Override public void apply(){if(clear)values.clear();for(String k:removes)values.remove(k);values.putAll(puts);}
        }
    }
}
