package com.example.wearboardgames;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.HapticFeedbackConstants;

/**
 * Circular wooden-log knife throwing game ("极速飞刀").
 * Features a tree-ring timber target with recoil bounce, metallic throwing knives
 * (blade + guard + wrapped handle), wood splinter particles, and crown flick throwing.
 */
public final class KnifeHitView extends BaseGameView {
    private static final int MODE = GameModes.KNIFE_HIT;
    private static final int MAX_STUCK = 14;

    private final GameVfx vfx = new GameVfx();
    private final Path knifePath = new Path();
    private final float[] stuckDeg = new float[MAX_STUCK];
    private int stuckCount;
    private int dartsRemaining;
    private int stage;
    private int score;
    private float wheelDeg;
    private float wheelSpeedDeg;
    private float recoilOffset;
    private boolean throwing;
    private float flyingProgress;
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
        recoilOffset = 0f;
        vfx.clear();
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
        if (stage >= 2) stuckDeg[stuckCount++] = 0f;
        if (stage >= 4) stuckDeg[stuckCount++] = 180f;
    }

    private void launchKnife() {
        if (over || throwing) return;
        throwing = true;
        flyingProgress = 0f;
        lastTick = now();
        haptic(HapticFeedbackConstants.CLOCK_TICK);
        sound(SoundManager.CLICK);
        invalidate();
    }

    @Override
    protected void onGameTap(float x, float y) {
        launchKnife();
    }

    @Override
    protected boolean onGameRotary(float delta) {
        if (over || throwing || Math.abs(delta) < 0.25f) return false;
        launchKnife();
        return true;
    }

    private void update() {
        long t = now();
        float dt = Math.min(0.035f, Math.max(0f, (t - lastTick) / 1000f));
        lastTick = t;
        vfx.update(dt);
        if (recoilOffset > 0f) recoilOffset = Math.max(0f, recoilOffset - dt * 28f);

        if (over || isFocusPaused()) return;

        float mod = stage >= 3 ? (1f + 0.25f * (float) Math.sin(t * 0.0022)) : 1f;
        wheelDeg = normDeg(wheelDeg + wheelSpeedDeg * mod * dt);

        if (throwing) {
            flyingProgress += dt * 8.0f;
            if (flyingProgress >= 1f) {
                throwing = false;
                flyingProgress = 0f;
                float top = gameTop(), bottom = gameBottom();
                float cx = getWidth() / 2f;
                float cy = top + (bottom - top) * 0.41f;
                float wheelR = Math.min(getWidth() * 0.23f, (bottom - top) * 0.255f);

                float localHitDeg = normDeg(90f - wheelDeg);
                for (int i = 0; i < stuckCount; i++) {
                    if (degDist(localHitDeg, stuckDeg[i]) < 15.5f) {
                        vfx.burst(cx, cy + wheelR, 0xFFFFD54F, 14, dp(35f), dp(120f), dp(1.8f), dp(3.5f), dp(160f), 0.45f);
                        over = true;
                        finishRound(score >= 15 ? 1 : -1, "飞刀碰撞", "第 " + stage + " 关 · 命中 " + score + " 刀", score);
                        return;
                    }
                }
                if (stuckCount < MAX_STUCK) {
                    stuckDeg[stuckCount++] = localHitDeg;
                }
                recoilOffset = dp(4.5f);
                if (richEffectsEnabled()) {
                    vfx.burst(cx, cy + wheelR, 0xFFD9A76C, 10, dp(25f), dp(95f), dp(1.6f), dp(3.4f), dp(180f), 0.36f);
                }
                dartsRemaining--;
                score++;
                haptic(HapticFeedbackConstants.CONFIRM);
                sound(SoundManager.SCORE);
                if (dartsRemaining <= 0) {
                    stage++;
                    score += 5;
                    if (richEffectsEnabled()) {
                        vfx.burst(cx, cy, 0xFFE6B87A, 20, dp(45f), dp(140f), dp(2.2f), dp(4.6f), dp(140f), 0.55f);
                        vfx.ring(cx, cy, wheelR * 0.8f, wheelR * 1.9f, 0xFFFFD54F, 0.38f);
                    }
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
        float cy = top + (bottom - top) * 0.41f - recoilOffset;
        float wheelR = Math.min(getWidth() * 0.23f, (bottom - top) * 0.255f);
        float knifeLen = wheelR * 0.72f;

        // 1. Embedded knives rotating with log
        for (int i = 0; i < stuckCount; i++) {
            float deg = stuckDeg[i] + wheelDeg;
            drawKnifeOnWheel(c, cx, cy, wheelR, knifeLen, deg);
        }

        // 2. Flying / ready knife at bottom
        if (!over) {
            float readyBottom = bottom - dp(8f);
            float rimY = cy + wheelR;
            float tipY = throwing
                    ? (readyBottom - knifeLen + (rimY - (readyBottom - knifeLen)) * flyingProgress)
                    : (readyBottom - knifeLen);
            drawVerticalKnife(c, cx, tipY, knifeLen);
        }

        // 3. Tree-ring timber target log
        drawWoodTarget(c, cx, cy, wheelR);

        // 4. Remaining knife pips on left edge
        float pipX = cx - wheelR * 1.68f;
        if (pipX > dp(10f)) {
            p.setStyle(Paint.Style.FILL);
            for (int i = 0; i < dartsRemaining; i++) {
                float py = cy + wheelR * 0.7f - i * dp(6.2f);
                p.setColor(themePrimary());
                c.drawCircle(pipX, py, dp(2.2f), p);
            }
        }

        vfx.draw(c, p, dp(2.2f));

        if ((!over && !isFocusPaused()) || vfx.isActive() || recoilOffset > 0f) {
            animateNext();
        }
    }

    private void drawWoodTarget(Canvas c, float cx, float cy, float r) {
        // Drop shadow
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb(85, 0, 0, 0));
        c.drawCircle(cx + dp(1.5f), cy + dp(2.5f), r * 1.04f, p);

        // Dark bark outer rim
        p.setColor(0xFF5D3A1F);
        c.drawCircle(cx, cy, r, p);
        // Warm tan cut timber
        p.setColor(0xFFD8A86C);
        c.drawCircle(cx, cy, r * 0.87f, p);

        // Concentric growth rings rotating with wheel
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(1.2f));
        p.setColor(0xFFB37D43);
        c.drawCircle(cx, cy, r * 0.68f, p);
        c.drawCircle(cx, cy, r * 0.46f, p);
        c.drawCircle(cx, cy, r * 0.25f, p);

        // Subtle rotating grain crack lines
        c.save();
        c.translate(cx, cy);
        c.rotate(wheelDeg);
        p.setColor(0xFF8C5B2A);
        p.setStrokeWidth(dp(1.3f));
        c.drawLine(r * 0.35f, 0f, r * 0.82f, 0f, p);
        c.drawLine(-r * 0.28f, r * 0.42f, -r * 0.65f, r * 0.56f, p);
        c.restore();

        // Center numeral badge
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb(170, 32, 20, 12));
        c.drawCircle(cx, cy, r * 0.36f, p);
        text(c, String.valueOf(dartsRemaining), cx, cy + s() * 0.020f, s() * 0.056f, 0xFFFFF4DC, true, Paint.Align.CENTER);
    }

    private void drawKnifeOnWheel(Canvas c, float cx, float cy, float wheelR, float len, float deg) {
        c.save();
        c.translate(cx, cy);
        c.rotate(deg - 90f);
        drawVerticalKnife(c, 0f, wheelR - len * 0.15f, len);
        c.restore();
    }

    private void drawVerticalKnife(Canvas c, float cx, float tipY, float len) {
        float bladeLen = len * 0.58f;
        float halfW = Math.max(dp(2.6f), len * 0.13f);
        // Tapered steel blade
        knifePath.reset();
        knifePath.moveTo(cx, tipY);
        knifePath.lineTo(cx - halfW, tipY + bladeLen);
        knifePath.lineTo(cx + halfW, tipY + bladeLen);
        knifePath.close();
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFE4ECF7);
        c.drawPath(knifePath, p);
        // Bright blade center ridge
        p.setColor(0xFFFFFFFF);
        c.drawLine(cx, tipY + dp(2f), cx, tipY + bladeLen, p);

        // Brass crossguard
        p.setColor(0xFFFFC145);
        c.drawRoundRect(cx - halfW * 1.55f, tipY + bladeLen - dp(1.5f),
                cx + halfW * 1.55f, tipY + bladeLen + dp(2.2f), dp(1.5f), dp(1.5f), p);

        // Dark leather-wrapped handle
        p.setColor(0xFF343B48);
        c.drawRoundRect(cx - halfW * 0.72f, tipY + bladeLen + dp(2f),
                cx + halfW * 0.72f, tipY + len, dp(2f), dp(2f), p);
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
