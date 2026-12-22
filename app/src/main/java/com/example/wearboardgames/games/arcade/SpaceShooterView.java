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
 * Vertical arcade starfighter ("战机突围").
 * Drag horizontally or turn the crown to steer your auto-firing fighter
 * and blast descending enemy drones before they breach the defense line.
 */
public final class SpaceShooterView extends BaseGameView {
    private static final int MODE = GameModes.SPACE_SHOOTER;
    private static final int MAX_BULLETS = 16;
    private static final int MAX_ENEMIES = 10;

    private final Random rng = new Random();
    private final float[] bx = new float[MAX_BULLETS], by = new float[MAX_BULLETS];
    private final boolean[] bAlive = new boolean[MAX_BULLETS];
    private final float[] ex = new float[MAX_ENEMIES], ey = new float[MAX_ENEMIES], evy = new float[MAX_ENEMIES];
    private final int[] eHp = new int[MAX_ENEMIES];
    private final boolean[] eAlive = new boolean[MAX_ENEMIES];
    private final Path shipPath = new Path();
    private final RectF arenaRect = new RectF();

    private float shipX; // normalized 0.12..0.88
    private int score;
    private int hp;
    private boolean running;
    private boolean over;
    private long lastTick;
    private float fireTimer;
    private float spawnTimer;

    public SpaceShooterView(Context context) {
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
        shipX = 0.5f;
        score = 0;
        hp = 3;
        running = false;
        over = false;
        fireTimer = 0f;
        spawnTimer = 0.35f;
        for (int i = 0; i < MAX_BULLETS; i++) bAlive[i] = false;
        for (int i = 0; i < MAX_ENEMIES; i++) eAlive[i] = false;
        lastTick = now();
    }

    private void steerTo(float x) {
        if (over) return;
        if (!running) {
            running = true;
            lastTick = now();
        }
        RectF a = arena();
        if (a.width() > 0f) {
            shipX = clamp((x - a.left) / a.width(), 0.10f, 0.90f);
        }
        invalidate();
    }

    @Override
    protected void onGameTouchDown(float x, float y) { steerTo(x); }

    @Override
    protected void onGameTouchMove(float x, float y) { steerTo(x); }

    @Override
    protected void onGameTap(float x, float y) { steerTo(x); }

    @Override
    protected boolean onGameRotary(float delta) {
        if (over || Math.abs(delta) < 0.05f) return false;
        if (!running) { running = true; lastTick = now(); }
        shipX = clamp(shipX + delta * 0.08f, 0.10f, 0.90f);
        invalidate();
        return true;
    }

    private RectF arena() {
        RectF base = gamePanel(roundScreen ? 0.11f : 0.06f);
        arenaRect.set(base);
        return arenaRect;
    }

    private void spawnBullet() {
        for (int i = 0; i < MAX_BULLETS; i++) {
            if (!bAlive[i]) {
                bAlive[i] = true;
                bx[i] = shipX;
                by[i] = 0.84f;
                return;
            }
        }
    }

    private void spawnEnemy() {
        for (int i = 0; i < MAX_ENEMIES; i++) {
            if (!eAlive[i]) {
                eAlive[i] = true;
                ex[i] = 0.14f + rng.nextFloat() * 0.72f;
                ey[i] = 0.04f;
                boolean heavy = score >= 60 && rng.nextFloat() < 0.25f;
                eHp[i] = heavy ? 2 : 1;
                evy[i] = (heavy ? 0.18f : 0.24f) + Math.min(0.24f, score * 0.0014f);
                return;
            }
        }
    }

    private void update() {
        if (!running || over || isFocusPaused()) return;
        long t = now();
        float dt = Math.min(0.035f, Math.max(0f, (t - lastTick) / 1000f));
        lastTick = t;

        fireTimer -= dt;
        if (fireTimer <= 0f) {
            spawnBullet();
            fireTimer = 0.22f;
        }
        spawnTimer -= dt;
        if (spawnTimer <= 0f) {
            spawnEnemy();
            spawnTimer = Math.max(0.40f, 1.05f - score * 0.0032f);
        }

        for (int i = 0; i < MAX_BULLETS; i++) {
            if (!bAlive[i]) continue;
            by[i] -= 1.35f * dt;
            if (by[i] < 0f) bAlive[i] = false;
        }

        for (int i = 0; i < MAX_ENEMIES; i++) {
            if (!eAlive[i]) continue;
            ey[i] += evy[i] * dt;

            // Check bullet collisions
            for (int j = 0; j < MAX_BULLETS; j++) {
                if (!bAlive[j]) continue;
                if (Math.abs(bx[j] - ex[i]) < 0.09f && Math.abs(by[j] - ey[i]) < 0.08f) {
                    bAlive[j] = false;
                    eHp[i]--;
                    if (eHp[i] <= 0) {
                        eAlive[i] = false;
                        score += 10;
                        showScorePopup("+10");
                        haptic(HapticFeedbackConstants.CLOCK_TICK);
                        sound(SoundManager.SCORE);
                    }
                    break;
                }
            }
            if (!eAlive[i]) continue;

            // Check breach or ship collision
            if (ey[i] >= 0.92f || (Math.abs(ex[i] - shipX) < 0.10f && ey[i] >= 0.80f)) {
                eAlive[i] = false;
                hp--;
                haptic(HapticFeedbackConstants.REJECT);
                if (hp <= 0) {
                    over = true;
                    running = false;
                    finishRound(score >= 100 ? 1 : -1, "战机受损", "击毁得分 " + score, score);
                    return;
                }
            }
        }
    }

    @Override
    protected void drawGame(Canvas c) {
        update();
        drawHeader(c, "战机突围", over ? "最终得分 " + score : "得分 " + score + " · 护盾 ♥" + hp);
        RectF a = arena();
        panel(c, a);

        // Bullets
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFD54F);
        for (int i = 0; i < MAX_BULLETS; i++) {
            if (!bAlive[i]) continue;
            float x = a.left + bx[i] * a.width();
            float y = a.top + by[i] * a.height();
            c.drawCircle(x, y, dp(3f), p);
        }

        // Enemies
        for (int i = 0; i < MAX_ENEMIES; i++) {
            if (!eAlive[i]) continue;
            float x = a.left + ex[i] * a.width();
            float y = a.top + ey[i] * a.height();
            float r = eHp[i] > 1 ? dp(10f) : dp(7.5f);
            p.setColor(eHp[i] > 1 ? themeSecondary() : BAD);
            c.drawCircle(x, y, r, p);
            p.setColor(Color.argb(140, 255, 255, 255));
            c.drawCircle(x, y, r * 0.35f, p);
        }

        // Player starfighter
        float sx = a.left + shipX * a.width();
        float sy = a.top + 0.88f * a.height();
        float sw = dp(10f);
        shipPath.reset();
        shipPath.moveTo(sx, sy - sw * 1.2f);
        shipPath.lineTo(sx - sw, sy + sw * 0.8f);
        shipPath.lineTo(sx, sy + sw * 0.35f);
        shipPath.lineTo(sx + sw, sy + sw * 0.8f);
        shipPath.close();
        p.setColor(themePrimary());
        c.drawPath(shipPath, p);

        if (!running && !over) {
            text(c, "拖动或旋表冠起飞", a.centerX(), a.centerY(), s() * 0.028f, themeMuted(), true, Paint.Align.CENTER);
        }
        if (running && !over && !isFocusPaused()) {
            animateNext();
        }
    }
}
