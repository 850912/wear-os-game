package com.example.wearboardgames;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;

import java.util.Random;

/**
 * 360-degree circular watch-face radar defense ("表盘防卫").
 * Features a rotating radar sweep, 12-hour tactical dial ticks, directional hostile drones,
 * segmented reactor core shield, rotary turret aiming, and glowing plasma beams.
 */
public final class ClockDefenseView extends BaseGameView {
    private static final int MODE = GameModes.CLOCK_DEFENSE;
    private static final int MAX_ENEMIES = 8;

    private final Random rng = new Random();
    private final GameVfx vfx = new GameVfx();
    private final Path dronePath = new Path();
    private final RectF coreArc = new RectF();
    private final float[] enemyAngle = new float[MAX_ENEMIES];
    private final float[] enemyDist = new float[MAX_ENEMIES];
    private final float[] enemySpeed = new float[MAX_ENEMIES];
    private final boolean[] enemyAlive = new boolean[MAX_ENEMIES];

    private int score;
    private int coreHp;
    private boolean running;
    private boolean over;
    private long lastTick;
    private float spawnTimer;
    private float radarSweepRad;
    private float turretAngleRad;
    private boolean turretVisible;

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
        radarSweepRad = 0f;
        turretAngleRad = -(float) (Math.PI / 2.0);
        turretVisible = false;
        vfx.clear();
        for (int i = 0; i < MAX_ENEMIES; i++) enemyAlive[i] = false;
        lastTick = now();
    }

    private void spawnEnemy() {
        for (int i = 0; i < MAX_ENEMIES; i++) {
            if (!enemyAlive[i]) {
                enemyAlive[i] = true;
                enemyAngle[i] = rng.nextFloat() * (float) (Math.PI * 2.0);
                enemyDist[i] = 1.0f;
                enemySpeed[i] = 0.16f + Math.min(0.22f, score * 0.0014f) + rng.nextFloat() * 0.05f;
                return;
            }
        }
    }

    private void fireAtAngle(float angle) {
        laserAngle = angle;
        turretAngleRad = angle;
        laserEndDist = 0.96f;
        laserAt = now();

        int bestIdx = -1;
        float bestDist = Float.MAX_VALUE;
        for (int i = 0; i < MAX_ENEMIES; i++) {
            if (!enemyAlive[i]) continue;
            float dAng = angleDiff(angle, enemyAngle[i]);
            if (dAng <= 0.44f && enemyDist[i] < bestDist) {
                bestDist = enemyDist[i];
                bestIdx = i;
            }
        }

        if (bestIdx >= 0) {
            laserAngle = enemyAngle[bestIdx];
            laserEndDist = enemyDist[bestIdx];
            enemyAlive[bestIdx] = false;
            score += 10;
            float top = gameTop(), bottom = gameBottom();
            float cx = getWidth() / 2f, cy = (top + bottom) / 2f;
            float maxR = Math.min(getWidth() * 0.42f, (bottom - top) * 0.46f);
            float hx = cx + (float) Math.cos(laserAngle) * maxR * laserEndDist;
            float hy = cy + (float) Math.sin(laserAngle) * maxR * laserEndDist;
            if (richEffectsEnabled()) {
                vfx.burst(hx, hy, 0xFFFF8A65, 11, dp(24f), dp(95f), dp(1.6f), dp(3.5f), 0f, 0.36f);
                vfx.ring(hx, hy, dp(4f), dp(20f), themePrimary(), 0.22f);
            }
            showScorePopup("+10");
            haptic(HapticFeedbackConstants.CONFIRM);
            sound(SoundManager.SCORE);
        } else {
            haptic(HapticFeedbackConstants.CLOCK_TICK);
            sound(SoundManager.CLICK);
        }
    }

    @Override
    protected void onGameTap(float x, float y) {
        if (over) return;
        if (!running) {
            running = true;
            lastTick = now();
            spawnEnemy();
        }
        float cx = getWidth() / 2f;
        float cy = (gameTop() + gameBottom()) / 2f;
        float dx = x - cx, dy = y - cy;
        float tapAngle = (Math.hypot(dx, dy) < dp(16f) && turretVisible)
                ? turretAngleRad
                : (float) Math.atan2(dy, dx);
        fireAtAngle(tapAngle);
        invalidate();
    }

    @Override
    protected boolean onGameRotary(float delta) {
        if (over || Math.abs(delta) < 0.05f) return false;
        if (!running) { running = true; lastTick = now(); spawnEnemy(); }
        turretVisible = true;
        turretAngleRad += delta * 0.38f;
        // Auto-lock fire when spinning directly across a hostile
        for (int i = 0; i < MAX_ENEMIES; i++) {
            if (enemyAlive[i] && angleDiff(turretAngleRad, enemyAngle[i]) <= 0.24f) {
                fireAtAngle(turretAngleRad);
                break;
            }
        }
        invalidate();
        return true;
    }

    private void update() {
        long t = now();
        float dt = Math.min(0.035f, Math.max(0f, (t - lastTick) / 1000f));
        lastTick = t;
        vfx.update(dt);

        if (!running || over || isFocusPaused()) return;

        radarSweepRad += dt * 1.9f;
        spawnTimer -= dt;
        if (spawnTimer <= 0f) {
            spawnEnemy();
            spawnTimer = Math.max(0.42f, 1.22f - score * 0.0038f);
        }

        for (int i = 0; i < MAX_ENEMIES; i++) {
            if (!enemyAlive[i]) continue;
            enemyDist[i] -= enemySpeed[i] * dt;
            if (enemyDist[i] <= 0.25f) {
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
        float maxR = Math.min(getWidth() * 0.42f, (bottom - top) * 0.46f);

        // Tactical radar background disk
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF0A141D);
        c.drawCircle(cx, cy, maxR, p);

        // Concentric radar range rings & 12 clock ticks
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(1f));
        p.setColor(Color.argb(55, 104, 219, 159));
        c.drawCircle(cx, cy, maxR * 0.98f, p);
        c.drawCircle(cx, cy, maxR * 0.66f, p);
        c.drawCircle(cx, cy, maxR * 0.42f, p);
        for (int i = 0; i < 12; i++) {
            double ang = i * Math.PI / 6.0;
            float r0 = (i % 3 == 0) ? maxR * 0.87f : maxR * 0.92f;
            c.drawLine(cx + (float) Math.cos(ang) * r0, cy + (float) Math.sin(ang) * r0,
                    cx + (float) Math.cos(ang) * maxR * 0.98f, cy + (float) Math.sin(ang) * maxR * 0.98f, p);
        }

        // Rotating radar sweep line
        if (running && !over) {
            p.setStrokeWidth(dp(2f));
            p.setColor(Color.argb(90, 104, 219, 159));
            c.drawLine(cx, cy, cx + (float) Math.cos(radarSweepRad) * maxR * 0.96f,
                    cy + (float) Math.sin(radarSweepRad) * maxR * 0.96f, p);
        }

        // Optional rotary aim reticle line
        if (turretVisible && !over) {
            p.setStrokeWidth(dp(1.4f));
            p.setColor(Color.argb(120, Color.red(themePrimary()), Color.green(themePrimary()), Color.blue(themePrimary())));
            float tx = cx + (float) Math.cos(turretAngleRad) * maxR * 0.92f;
            float ty = cy + (float) Math.sin(turretAngleRad) * maxR * 0.92f;
            c.drawLine(cx, cy, tx, ty, p);
            c.drawCircle(tx, ty, dp(4.5f), p);
        }

        // Multi-layer plasma laser beam
        if (laserAt > 0L) {
            float elapsed = (now() - laserAt) / 180f;
            if (elapsed >= 0f && elapsed < 1f) {
                int alpha = (int) (240 * (1f - elapsed));
                float ex = cx + (float) Math.cos(laserAngle) * maxR * laserEndDist;
                float ey = cy + (float) Math.sin(laserAngle) * maxR * laserEndDist;
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeWidth(dp(7.5f * (1f - elapsed * 0.45f)));
                p.setColor(Color.argb(alpha / 2, Color.red(themePrimary()), Color.green(themePrimary()), Color.blue(themePrimary())));
                c.drawLine(cx, cy, ex, ey, p);
                p.setStrokeWidth(dp(2.6f * (1f - elapsed * 0.4f)));
                p.setColor(Color.argb(alpha, 255, 255, 255));
                c.drawLine(cx, cy, ex, ey, p);
            }
        }

        // Directional hostile drones pointing inward toward core
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < MAX_ENEMIES; i++) {
            if (!enemyAlive[i]) continue;
            float r = maxR * enemyDist[i];
            float ang = enemyAngle[i];
            float ex = cx + (float) Math.cos(ang) * r;
            float ey = cy + (float) Math.sin(ang) * r;
            p.setColor(Color.argb(70, 255, 118, 127));
            c.drawCircle(ex, ey, dp(10.5f), p);

            c.save();
            c.translate(ex, ey);
            c.rotate((float) Math.toDegrees(ang) + 180f);
            float sz = dp(7.5f);
            dronePath.reset();
            dronePath.moveTo(sz, 0f);
            dronePath.lineTo(-sz * 0.7f, -sz * 0.72f);
            dronePath.lineTo(-sz * 0.35f, 0f);
            dronePath.lineTo(-sz * 0.7f, sz * 0.72f);
            dronePath.close();
            p.setColor(BAD);
            c.drawPath(dronePath, p);
            p.setColor(0xFFFFD6D9);
            c.drawCircle(0f, 0f, dp(1.8f), p);
            c.restore();
        }

        vfx.draw(c, p, dp(2f));

        // Central reactor core + 3-segment HP shield arc
        float coreR = maxR * 0.24f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF152232);
        c.drawCircle(cx, cy, coreR, p);

        coreArc.set(cx - coreR, cy - coreR, cx + coreR, cy + coreR);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(3f));
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int seg = 0; seg < 3; seg++) {
            p.setColor(seg < coreHp ? (coreHp > 1 ? themePrimary() : BAD) : Color.argb(45, 255, 255, 255));
            c.drawArc(coreArc, -90f + seg * 120f + 10f, 100f, false, p);
        }

        p.setStyle(Paint.Style.FILL);
        if (!running && !over) {
            text(c, "点射", cx, cy + dp(4), s() * 0.032f, themeText(), true, Paint.Align.CENTER);
        } else {
            text(c, String.valueOf(score), cx, cy + dp(5), s() * 0.040f, themeText(), true, Paint.Align.CENTER);
        }

        if ((running && !over && !isFocusPaused()) || (laserAt > 0L && now() - laserAt < 200L) || vfx.isActive()) {
            animateNext();
        }
    }

    private static float angleDiff(float a, float b) {
        float twoPi = (float) (Math.PI * 2.0);
        float d = Math.abs(((a - b) % twoPi + twoPi) % twoPi);
        return Math.min(d, twoPi - d);
    }
}
