package com.example.wearboardgames;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.HapticFeedbackConstants;

/**
 * Circular target dart-throwing game ("极速飞刀").
 * Tap to throw a glowing dart into the spinning central wheel without colliding
 * with already-embedded darts. Clear each stage to speed up and reverse spin.
 */
public final class KnifeHitView extends BaseGameView {
    private static final int MODE = GameModes.KNIFE_HIT;
    private static final int MAX_STUCK = 14;

    private final float[] stuckDeg = new float[MAX_STUCK];
    private int stuckCount;
    private int dartsRemaining;
    private int stage;
    private int score;
    private float wheelDeg;
    private float wheelSpeedDeg;
    private boolean throwing;
    private float flyingProgress; // 0 (bottom) -> 1 (rim)
    private boolean over;
    private long lastTick;

    public KnifeHitView(Context context) {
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
        return !over;
    }

    @Override
    protected void onGameResume() {
        lastTick = now();
    }

    @Override
    protected void resetGame() {
        stage = 1;
        score = 0;
        over = false;
        setupStage();
        lastTick = now();
    }

    private void setupStage() {
        stuckCount = 0;
        dartsRemaining = Math.min(10, 5 + stage);
        throwing = false;
        flyingProgress = 0f;
        wheelDeg = 0f;
        float dir = (stage % 2 == 1) ? 1f : -1f;
        wheelSpeedDeg = dir * Math.min(200f, 92f + (stage - 1) * 20f);
        // Pre-seed 1 or 2 obstacles on higher stages
        if (stage >= 2) {
            stuckDeg[stuckCount++] = 0f;
        }
        if (stage >= 4) {
            stuckDeg[stuckCount++] = 180f;
        }
    }

    @Override
    protected void onGameTap(float x, float y) {
        if (over || throwing) return;
        throwing = true;
        flyingProgress = 0f;
        lastTick = now();
        haptic(HapticFeedbackConstants.CLOCK_TICK);
        sound(SoundManager.CLICK);
        invalidate();
    }

    private void update() {
        if (over || isFocusPaused()) return;
        long t = now();
        float dt = Math.min(0.035f, Math.max(0f, (t - lastTick) / 1000f));
        lastTick = t;

        // Subtle speed modulation on stage 3+
        float mod = stage >= 3 ? (1f + 0.25f * (float) Math.sin(t * 0.0022)) : 1f;
        wheelDeg = normDeg(wheelDeg + wheelSpeedDeg * mod * dt);

        if (throwing) {
            flyingProgress += dt * 7.5f;
            if (flyingProgress >= 1f) {
                throwing = false;
                flyingProgress = 0f;
                // Hit point is at bottom of wheel (90 deg in screen space)
                float localHitDeg = normDeg(90f - wheelDeg);
                for (int i = 0; i < stuckCount; i++) {
                    if (degDist(localHitDeg, stuckDeg[i]) < 16f) {
                        over = true;
                        finishRound(score >= 15 ? 1 : -1, "飞刀碰撞", "第 " + stage + " 关 · 命中 " + score + " 刀", score);
                        return;
                    }
                }
                if (stuckCount < MAX_STUCK) {
                    stuckDeg[stuckCount++] = localHitDeg;
                }
                dartsRemaining--;
                score++;
                haptic(HapticFeedbackConstants.CONFIRM);
                sound(SoundManager.SCORE);
                if (dartsRemaining <= 0) {
                    stage++;
                    score += 5;
                    showScorePopup("STAGE " + stage + " +5");
                    sound(SoundManager.CLEAR);
                    setupStage();
                }
            }
        }
    }

    @Override
    protected void drawGame(Canvas c) {
        update();
        drawHeader(c, "极速飞刀", over ? "总命中 " + score : "第 " + stage + " 关 · 剩余 " + dartsRemaining + " 刀");

        float top = gameTop();
        float bottom = gameBottom();
        float cx = getWidth() / 2f;
        float cy = top + (bottom - top) * 0.42f;
        float wheelR = Math.min(getWidth() * 0.22f, (bottom - top) * 0.25f);
        float dartLen = wheelR * 0.56f;

        // Draw embedded darts rotating with wheel
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(dp(3.4f));
        p.setColor(themeSecondary());
        for (int i = 0; i < stuckCount; i++) {
            double rad = Math.toRadians(stuckDeg[i] + wheelDeg);
            float cos = (float) Math.cos(rad);
            float sin = (float) Math.sin(rad);
            c.drawLine(cx + cos * wheelR, cy + sin * wheelR,
                    cx + cos * (wheelR + dartLen), cy + sin * (wheelR + dartLen), p);
        }

        // Draw flying / ready dart at bottom
        if (!over) {
            float readyY = bottom - dp(10f);
            float rimY = cy + wheelR;
            float tipY = throwing ? (readyY - dartLen + (rimY - (readyY - dartLen)) * flyingProgress) : (readyY - dartLen);
            p.setStrokeWidth(dp(4f));
            p.setColor(themePrimary());
            c.drawLine(cx, tipY, cx, tipY + dartLen, p);
        }

        // Draw central spinning target wheel
        p.setStyle(Paint.Style.FILL);
        p.setColor(themeSurfaceHigh());
        c.drawCircle(cx, cy, wheelR, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(3.5f));
        p.setColor(themePrimary());
        c.drawCircle(cx, cy, wheelR, p);

        // Inner stage numeral
        p.setStyle(Paint.Style.FILL);
        text(c, String.valueOf(dartsRemaining), cx, cy + s() * 0.022f, s() * 0.064f, themeText(), true, Paint.Align.CENTER);

        if (!over && !isFocusPaused()) {
            animateNext();
        }
    }

    private static float normDeg(float d) {
        float r = d % 360f;
        return r < 0f ? r + 360f : r;
    }

    private static float degDist(float a, float b) {
        float d = Math.abs(normDeg(a) - normDeg(b));
        return Math.min(d, 360f - d);
    }
}
