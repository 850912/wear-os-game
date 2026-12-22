package com.example.wearboardgames;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;

import java.util.Random;

/**
 * Pure Wear OS circular crown-native vault cracking game ("保险箱解码").
 * Rotate the watch crown (or drag circularly around the brass dial) to feel subtle haptic detents
 * and lock-pin warmth as you zero in on 3 hidden tumbler numbers, then tap center to crack each pin!
 */
public final class SafeCrackerView extends BaseGameView {
    private static final int MODE = GameModes.SAFE_CRACKER;
    private static final int TICKS = 60;
    private static final int PINS = 3;

    private final Random rng = new Random();
    private final GameVfx vfx = new GameVfx();
    private final int[] targets = new int[PINS];
    private final boolean[] unlocked = new boolean[PINS];
    private final RectF ringArc = new RectF();

    private float dialPos; // 0..60 continuous
    private int lastDetent;
    private int activePin;
    private int level;
    private int attemptsLeft;
    private float lastDragAngle;
    private boolean draggingDial;
    private boolean over;
    private long lastTick;
    private float sweetHoldSec;

    public SafeCrackerView(Context context) {
        super(context);
    }

    public static boolean supportsMode(int mode) {
        return mode == MODE;
    }

    @Override
    protected int gameMode() {
        return MODE;
    }

    @Override
    public boolean keepsScreenOn() {
        return true;
    }

    @Override
    protected void onGameResume() {
        lastTick = now();
    }

    @Override
    protected void resetGame() {
        level = 1;
        over = false;
        vfx.clear();
        setupLevel();
        lastTick = now();
    }

    private void setupLevel() {
        dialPos = 0f;
        lastDetent = 0;
        activePin = 0;
        attemptsLeft = Math.max(4, 7 - (level / 3));
        sweetHoldSec = 0f;
        for (int i = 0; i < PINS; i++) {
            unlocked[i] = false;
            int candidate;
            do {
                candidate = rng.nextInt(TICKS);
            } while (i > 0 && tickDist(candidate, targets[i - 1]) < 10);
            targets[i] = candidate;
        }
    }

    private int currentTick() {
        int t = Math.round(dialPos) % TICKS;
        return t < 0 ? t + TICKS : t;
    }

    private static int tickDist(int a, int b) {
        int d = Math.abs((a % TICKS + TICKS) % TICKS - (b % TICKS + TICKS) % TICKS);
        return Math.min(d, TICKS - d);
    }

    private void rotateDial(float deltaTicks) {
        if (over) return;
        dialPos = (dialPos + deltaTicks) % TICKS;
        if (dialPos < 0f) dialPos += TICKS;
        int det = currentTick();
        if (det != lastDetent) {
            lastDetent = det;
            sweetHoldSec = 0f;
            int d = tickDist(det, targets[activePin]);
            if (d == 0) {
                // Distinct crisp "vault click" right on the hidden sweet spot!
                haptic(HapticFeedbackConstants.CONFIRM);
                sound(SoundManager.SCORE);
            } else if (d <= 2) {
                haptic(HapticFeedbackConstants.CLOCK_TICK);
            } else {
                HapticsManager.rotaryTick(this, prefs);
            }
        }
        invalidate();
    }

    private void attemptUnlock() {
        if (over) return;
        int cur = currentTick();
        int dist = tickDist(cur, targets[activePin]);
        int tolerance = level <= 2 ? 2 : 1;
        float cx = getWidth() / 2f;
        float cy = (gameTop() + gameBottom()) / 2f;

        if (dist <= tolerance) {
            unlocked[activePin] = true;
            activePin++;
            sweetHoldSec = 0f;
            haptic(HapticFeedbackConstants.CONFIRM);
            sound(SoundManager.SCORE);
            if (richEffectsEnabled()) {
                vfx.burst(cx, cy, GOOD, 10, dp(26f), dp(90f), dp(1.8f), dp(3.5f), 0f, 0.38f);
                vfx.ring(cx, cy, dp(16f), dp(48f), GOOD, 0.28f);
            }
            if (activePin >= PINS) {
                int cleared = level;
                level++;
                if (richEffectsEnabled()) {
                    vfx.burst(cx, cy, 0xFFFFD54F, 18, dp(38f), dp(130f), dp(2f), dp(4.2f), 0f, 0.55f);
                }
                showScorePopup("第 " + cleared + " 库已开启!");
                sound(SoundManager.CLEAR);
                // Record best vault level reached
                GameStats.recordResult(prefs, MODE, 1, cleared, false);
                setupLevel();
            } else {
                showScorePopup("销钉 " + activePin + "/3 ✓");
            }
        } else {
            attemptsLeft--;
            haptic(HapticFeedbackConstants.REJECT);
            sound(SoundManager.GAME_OVER);
            showScorePopup(dist <= 5 ? "很接近了!" : "偏差较大");
            if (attemptsLeft <= 0) {
                over = true;
                int reached = Math.max(1, level);
                finishRound(level >= 3 ? 1 : -1, "警报触发", "突破至第 " + reached + " 关", reached);
                return;
            }
        }
        invalidate();
    }

    @Override
    protected boolean onGameRotary(float delta) {
        if (over || Math.abs(delta) < 0.04f) return false;
        rotateDial(delta * 1.4f);
        return true;
    }

    @Override
    protected void onGameTouchDown(float x, float y) {
        if (over) return;
        float cx = getWidth() / 2f;
        float cy = (gameTop() + gameBottom()) / 2f;
        float dist = (float) Math.hypot(x - cx, y - cy);
        float maxR = Math.min(getWidth() * 0.42f, (gameBottom() - gameTop()) * 0.46f);
        if (dist > maxR * 0.44f) {
            draggingDial = true;
            lastDragAngle = (float) Math.atan2(y - cy, x - cx);
        } else {
            draggingDial = false;
        }
    }

    @Override
    protected void onGameTouchMove(float x, float y) {
        if (over || !draggingDial) return;
        float cx = getWidth() / 2f;
        float cy = (gameTop() + gameBottom()) / 2f;
        float ang = (float) Math.atan2(y - cy, x - cx);
        float diff = ang - lastDragAngle;
        while (diff > Math.PI) diff -= (float) (Math.PI * 2.0);
        while (diff < -Math.PI) diff += (float) (Math.PI * 2.0);
        lastDragAngle = ang;
        float ticks = (float) (diff / (Math.PI * 2.0) * TICKS);
        if (Math.abs(ticks) > 0.01f) rotateDial(ticks);
    }

    @Override
    protected void onGameTouchUp(float x, float y) {
        draggingDial = false;
    }

    @Override
    protected void onGameTap(float x, float y) {
        if (over) return;
        attemptUnlock();
    }

    private void update() {
        long t = now();
        float dt = Math.min(0.035f, Math.max(0f, (t - lastTick) / 1000f));
        lastTick = t;
        vfx.update(dt);
        if (over || isFocusPaused()) return;

        int dist = tickDist(currentTick(), targets[activePin]);
        if (dist == 0) {
            sweetHoldSec += dt;
        } else {
            sweetHoldSec = 0f;
        }
    }

    @Override
    protected void drawGame(Canvas c) {
        update();
        drawHeader(c, "保险箱解码", over ? "最高第 " + level + " 关" : "第 " + level + " 关 · 剩余 " + attemptsLeft + " 次尝试");

        float top = gameTop(), bottom = gameBottom();
        float cx = getWidth() / 2f;
        float cy = (top + bottom) / 2f;
        float outerR = Math.min(getWidth() * 0.41f, (bottom - top) * 0.45f);
        float innerR = outerR * 0.56f;

        int cur = currentTick();
        int dist = tickDist(cur, targets[activePin]);
        float heat = clamp(1f - dist / 10f, 0f, 1f); // 0=cold, 1=exact sweet spot

        // Outer metallic vault bezel
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF181D26);
        c.drawCircle(cx, cy, outerR, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(2f));
        p.setColor(heat > 0.85f ? GOOD : (heat > 0.45f ? 0xFFFFC145 : 0xFF475468));
        c.drawCircle(cx, cy, outerR, p);

        // Heat proximity halo arc at top
        if (heat > 0.1f) {
            ringArc.set(cx - outerR * 0.90f, cy - outerR * 0.90f, cx + outerR * 0.90f, cy + outerR * 0.90f);
            p.setStrokeWidth(dp(4.5f));
            p.setStrokeCap(Paint.Cap.ROUND);
            int glowCol = heat >= 0.9f ? GOOD : 0xFFFFC145;
            p.setColor(Color.argb((int) (210 * heat), Color.red(glowCol), Color.green(glowCol), Color.blue(glowCol)));
            float span = 24f + 64f * heat;
            c.drawArc(ringArc, -90f - span / 2f, span, false, p);
        }

        // Rotating engraved brass/steel dial ticks
        float rotDeg = -dialPos * (360f / TICKS);
        c.save();
        c.translate(cx, cy);
        c.rotate(rotDeg);
        for (int i = 0; i < TICKS; i++) {
            double ang = -Math.PI / 2.0 + (Math.PI * 2.0 * i) / TICKS;
            boolean major = (i % 5 == 0);
            float r1 = outerR * 0.86f;
            float r0 = major ? outerR * 0.72f : outerR * 0.78f;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(major ? dp(1.8f) : dp(1f));
            p.setColor(major ? 0xFFE6ECF5 : Color.argb(110, 180, 195, 215));
            c.drawLine((float) Math.cos(ang) * r0, (float) Math.sin(ang) * r0,
                    (float) Math.cos(ang) * r1, (float) Math.sin(ang) * r1, p);
        }
        c.restore();

        // Fixed top red brass index needle
        p.setStyle(Paint.Style.FILL);
        p.setColor(heat >= 0.9f ? GOOD : 0xFFFF5E6C);
        c.drawCircle(cx, cy - outerR * 0.96f, dp(3.4f), p);

        // Center vault handle hub
        p.setColor(0xFF232A38);
        c.drawCircle(cx, cy, innerR, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(1.6f));
        p.setColor(heat >= 0.9f ? GOOD : themePrimary());
        c.drawCircle(cx, cy, innerR, p);

        // 3 Lock Pin indicators inside upper hub
        p.setStyle(Paint.Style.FILL);
        float pinY = cy - innerR * 0.42f;
        for (int i = 0; i < PINS; i++) {
            float px = cx + (i - 1) * dp(11f);
            int pinCol = unlocked[i] ? GOOD : (i == activePin ? 0xFFFFD54F : 0xFF4B5566);
            p.setColor(pinCol);
            c.drawCircle(px, pinY, dp(3.4f), p);
        }

        // Current dial numeral + tap prompt
        text(c, String.format(java.util.Locale.US, "%02d", cur), cx, cy + innerR * 0.22f,
                innerR * 0.62f, heat >= 0.9f ? GOOD : themeText(), true, Paint.Align.CENTER);
        text(c, heat >= 0.9f ? "轻点开锁!" : "旋表冠寻点", cx, cy + innerR * 0.60f,
                innerR * 0.25f, heat >= 0.9f ? GOOD : themeMuted(), true, Paint.Align.CENTER);

        vfx.draw(c, p, dp(2f));
        if (vfx.isActive() || sweetHoldSec > 0f) animateNext();
    }
}
