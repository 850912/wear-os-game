package com.example.wearboardgames;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.HapticFeedbackConstants;
import java.util.Random;

/**
 * Circular watch core-defense game ("表盘防卫").
 * Hostile drones approach the central energy core from 360° around the bezel.
 * Tap in the direction of an incoming drone (or spin the crown to aim and tap) to fire a laser pulse.
 */
public final class ClockDefenseView extends BaseGameView {
    private static final int MODE = GameModes.CLOCK_DEFENSE;
    private static final int MAX_ENEMIES = 10;

    private final Random rng = new Random();
    private final float[] enemyAngle = new float[MAX_ENEMIES];
    private final float[] enemyDist = new float[MAX_ENEMIES]; // 1.0 (bezel) -> 0.22 (core)
    private final float[] enemySpeed = new float[MAX_ENEMIES];
    private final boolean[] enemyAlive = new boolean[MAX_ENEMIES];

    private int score;
    private int coreHp;
    private boolean running;
    private boolean over;
    private long lastTick;
    private float spawnTimer;
    private float laserAngle;
    private float laserEndDist;
    private long laserAt;

    public ClockDefenseView(Context context) {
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
        score = 0;
        coreHp = 3;
        running = false;
        over = false;
        spawnTimer = 0.25f;
        laserAt = 0L;
        for (int i = 0; i < MAX_ENEMIES; i++) {
            enemyAlive[i] = false;
        }
        lastTick = now();
    }

    private void spawnEnemy() {
        for (int i = 0; i < MAX_ENEMIES; i++) {
            if (!enemyAlive[i]) {
                enemyAlive[i] = true;
                enemyAngle[i] = rng.nextFloat() * (float) (Math.PI * 2.0);
                enemyDist[i] = 1.02f;
                enemySpeed[i] = 0.22f + Math.min(0.28f, score * 0.0022f) + rng.nextFloat() * 0.06f;
                return;
            }
        }
    }

    private void fireAtAngle(float angle) {
        if (over) return;
        if (!running) {
            running = true;
            lastTick = now();
            spawnEnemy();
        }
        laserAngle = angle;
        laserEndDist = 1.0f;
        laserAt = now();

        int bestIdx = -1;
        float bestDist = 99f;
        for (int i = 0; i < MAX_ENEMIES; i++) {
            if (!enemyAlive[i]) continue;
            if (angleDiff(angle, enemyAngle[i]) <= 0.42f && enemyDist[i] < bestDist) {
                bestDist = enemyDist[i];
                bestIdx = i;
            }
        }
        if (bestIdx >= 0) {
            enemyAlive[bestIdx] = false;
            laserEndDist = enemyDist[bestIdx];
            score += 10;
            showScorePopup("+10");
            haptic(HapticFeedbackConstants.CONFIRM);
            sound(SoundManager.SCORE);
        } else {
            haptic(HapticFeedbackConstants.CLOCK_TICK);
            sound(SoundManager.CLICK);
        }
        invalidate();
    }

    @Override
    protected void onGameTap(float x, float y) {
        float cx = getWidth() / 2f;
        float cy = (gameTop() + gameBottom()) / 2f;
        float angle = (float) Math.atan2(y - cy, x - cx);
        fireAtAngle(angle);
    }

    @Override
    protected void onGameSwipe(float dx, float dy) {
        fireAtAngle((float) Math.atan2(dy, dx));
    }

    private void update() {
        if (!running || over || isFocusPaused()) return;
        long t = now();
        float dt = Math.min(0.04f, Math.max(0f, (t - lastTick) / 1000f));
        lastTick = t;

        spawnTimer -= dt;
        if (spawnTimer <= 0f) {
            spawnEnemy();
            spawnTimer = Math.max(0.42f, 1.22f - score * 0.0038f);
        }

        for (int i = 0; i < MAX_ENEMIES; i++) {
            if (!enemyAlive[i]) continue;
            enemyDist[i] -= enemySpeed[i] * dt;
            if (enemyDist[i] <= 0.24f) {
                enemyAlive[i] = false;
                coreHp--;
                haptic(HapticFeedbackConstants.REJECT);
                if (coreHp <= 0) {
                    over = true;
                    running = false;
                    finishRound(score >= 100 ? 1 : -1, "核心失守", "拦截得分 " + score, score);
                    return;
                }
            }
        }
    }

    @Override
    protected void drawGame(Canvas c) {
        update();
        drawHeader(c, "表盘防卫", over ? "最终得分 " + score : "得分 " + score + " · 核心 ♥" + coreHp);

        float top = gameTop();
        float bottom = gameBottom();
        float cx = getWidth() / 2f;
        float cy = (top + bottom) / 2f;
        float maxR = Math.min(getWidth() * 0.41f, (bottom - top) * 0.46f);

        // Radar range rings
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(1.2f));
        p.setColor(Color.argb(60, 255, 255, 255));
        c.drawCircle(cx, cy, maxR * 0.96f, p);
        c.drawCircle(cx, cy, maxR * 0.62f, p);

        // Laser flash beam
        if (laserAt > 0L) {
            float elapsed = (now() - laserAt) / 180f;
            if (elapsed >= 0f && elapsed < 1f) {
                int alpha = (int) (230 * (1f - elapsed));
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeWidth(dp(4.5f * (1f - elapsed * 0.5f)));
                p.setColor(Color.argb(alpha, Color.red(themePrimary()), Color.green(themePrimary()), Color.blue(themePrimary())));
                float ex = cx + (float) Math.cos(laserAngle) * maxR * laserEndDist;
                float ey = cy + (float) Math.sin(laserAngle) * maxR * laserEndDist;
                c.drawLine(cx, cy, ex, ey, p);
            }
        }

        // Incoming hostile drones
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < MAX_ENEMIES; i++) {
            if (!enemyAlive[i]) continue;
            float r = maxR * enemyDist[i];
            float ex = cx + (float) Math.cos(enemyAngle[i]) * r;
            float ey = cy + (float) Math.sin(enemyAngle[i]) * r;
            p.setColor(Color.argb(85, 255, 118, 127));
            c.drawCircle(ex, ey, dp(9.5f), p);
            p.setColor(BAD);
            c.drawCircle(ex, ey, dp(5.2f), p);
        }

        // Central shield core
        float coreR = maxR * 0.24f;
        p.setColor(themeSurfaceHigh());
        c.drawCircle(cx, cy, coreR, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(2.5f));
        p.setColor(coreHp > 1 ? themePrimary() : BAD);
        c.drawCircle(cx, cy, coreR, p);

        p.setStyle(Paint.Style.FILL);
        if (!running && !over) {
            text(c, "点射", cx, cy + dp(4), s() * 0.032f, themeText(), true, Paint.Align.CENTER);
        } else {
            text(c, String.valueOf(score), cx, cy + dp(5), s() * 0.042f, themeText(), true, Paint.Align.CENTER);
        }

        if ((running && !over && !isFocusPaused()) || (laserAt > 0L && now() - laserAt < 200L)) {
            animateNext();
        }
    }

    private static float angleDiff(float a, float b) {
        float twoPi = (float) (Math.PI * 2.0);
        float d = Math.abs(((a - b) % twoPi + twoPi) % twoPi);
        return Math.min(d, twoPi - d);
    }
}
