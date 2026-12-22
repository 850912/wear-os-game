package com.example.wearboardgames;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import java.util.Random;

/**
 * Circular timing rhythm game: tap on the beat as the sweeping radar needle
 * enters the glowing target arc. Hitting the center yields PERFECT bonus points.
 */
public final class PulseRingView extends BaseGameView {
    private static final int MODE = GameModes.PULSE_RING;

    private final Random rng = new Random();
    private final RectF arcBounds = new RectF();

    private float pointerDeg;
    private float targetCenterDeg;
    private float targetSpanDeg;
    private float spinDir;
    private float angularSpeedDeg;
    private int score;
    private int streak;
    private boolean running;
    private boolean over;
    private long lastTick;
    private long pulseAt;
    private int pulseColor;

    public PulseRingView(Context context) {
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
    protected boolean supportsFocusAutoPause() {
        return running && !over;
    }

    @Override
    protected void onGameResume() {
        lastTick = now();
    }

    @Override
    protected void resetGame() {
        pointerDeg = 270f;
        targetCenterDeg = 90f;
        targetSpanDeg = 54f;
        spinDir = 1f;
        angularSpeedDeg = 135f;
        score = 0;
        streak = 0;
        running = false;
        over = false;
        pulseAt = 0L;
        pulseColor = GOOD;
        lastTick = now();
    }

    private void pickNextTarget() {
        float offset = 95f + rng.nextFloat() * 170f;
        targetCenterDeg = normDeg(pointerDeg + spinDir * offset);
        targetSpanDeg = Math.max(22f, 54f - streak * 1.8f);
        angularSpeedDeg = Math.min(310f, 135f + streak * 11f);
    }

    @Override
    protected void onGameTap(float x, float y) {
        if (over) return;
        if (!running) {
            running = true;
            lastTick = now();
            haptic(HapticFeedbackConstants.CLOCK_TICK);
            invalidate();
            return;
        }
        float diff = degDistance(pointerDeg, targetCenterDeg);
        float halfSpan = targetSpanDeg * 0.5f + 4f; // slight grace margin for touch latency
        if (diff <= halfSpan) {
            boolean perfect = diff <= targetSpanDeg * 0.22f;
            streak++;
            int gain = perfect ? 2 : 1;
            score += gain;
            spinDir = -spinDir;
            pulseAt = now();
            pulseColor = perfect ? 0xFFFFD54F : GOOD;
            showScorePopup(perfect ? "PERFECT +2" : "GOOD +1");
            haptic(HapticFeedbackConstants.CONFIRM);
            sound(perfect ? SoundManager.CLEAR : SoundManager.SCORE);
            pickNextTarget();
            invalidate();
        } else {
            over = true;
            running = false;
            finishRound(score >= 12 ? 1 : -1, "节奏偏移", "得分 " + score + " · 连击 " + streak, score);
        }
    }

    private void update() {
        if (!running || over || isFocusPaused()) return;
        long t = now();
        float dt = Math.min(0.04f, Math.max(0f, (t - lastTick) / 1000f));
        lastTick = t;
        pointerDeg = normDeg(pointerDeg + spinDir * angularSpeedDeg * dt);
    }

    @Override
    protected void drawGame(Canvas c) {
        update();
        drawHeader(c, "节奏光环", over ? "最终得分 " + score : (running ? "连击 " + streak : "指针进光区时轻点"));

        float top = gameTop();
        float bottom = gameBottom();
        float cx = getWidth() / 2f;
        float cy = (top + bottom) / 2f;
        float radius = Math.min(getWidth() * 0.37f, (bottom - top) * 0.43f);

        // Pulse ripple on hit
        if (pulseAt > 0L) {
            float elapsed = (now() - pulseAt) / 360f;
            if (elapsed >= 0f && elapsed < 1f) {
                float ease = easeOutCubic(elapsed);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(3.5f * (1f - ease)));
                p.setColor(Color.argb((int) (165 * (1f - ease)),
                        Color.red(pulseColor), Color.green(pulseColor), Color.blue(pulseColor)));
                c.drawCircle(cx, cy, radius * (0.72f + 0.38f * ease), p);
            }
        }

        // Base ring track
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(11f));
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(themeSurfaceHigh());
        c.drawCircle(cx, cy, radius, p);

        // Target arc + golden perfect core
        arcBounds.set(cx - radius, cy - radius, cx + radius, cy + radius);
        p.setStrokeWidth(dp(11f));
        p.setColor(themePrimary());
        c.drawArc(arcBounds, targetCenterDeg - targetSpanDeg / 2f, targetSpanDeg, false, p);

        float perfectSpan = Math.max(6f, targetSpanDeg * 0.36f);
        p.setColor(0xFFFFD54F);
        c.drawArc(arcBounds, targetCenterDeg - perfectSpan / 2f, perfectSpan, false, p);

        // Sweeping needle & glowing tip
        double rad = Math.toRadians(pointerDeg);
        float cos = (float) Math.cos(rad);
        float sin = (float) Math.sin(rad);
        float tipX = cx + cos * radius;
        float tipY = cy + sin * radius;
        p.setStrokeWidth(dp(3.2f));
        p.setColor(Color.argb(180, 255, 255, 255));
        c.drawLine(cx + cos * (radius * 0.42f), cy + sin * (radius * 0.42f), tipX, tipY, p);

        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb(95, 255, 255, 255));
        c.drawCircle(tipX, tipY, dp(10.5f), p);
        p.setColor(Color.WHITE);
        c.drawCircle(tipX, tipY, dp(5.6f), p);

        // Inner dial face with numeral score
        p.setColor(themeSurface());
        c.drawCircle(cx, cy, radius * 0.50f, p);
        if (!running && !over) {
            text(c, "开始", cx, cy + s() * 0.018f, s() * 0.044f, themePrimary(), true, Paint.Align.CENTER);
        } else {
            text(c, String.valueOf(score), cx, cy + s() * 0.024f, s() * 0.082f, themeText(), true, Paint.Align.CENTER);
        }

        if ((running && !over && !isFocusPaused()) || (pulseAt > 0L && now() - pulseAt < 380L)) {
            animateNext();
        }
    }

    private static float normDeg(float deg) {
        float r = deg % 360f;
        return r < 0f ? r + 360f : r;
    }

    private static float degDistance(float a, float b) {
        float d = Math.abs(normDeg(a) - normDeg(b));
        return Math.min(d, 360f - d);
    }
}
