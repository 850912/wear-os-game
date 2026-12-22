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
 * Features a scrolling parallax starfield, winged starfighter with pulsing thrusters,
 * twin glowing laser bolts, alien interceptor & armored cruiser drones, and explosion VFX.
 */
public final class SpaceShooterView extends BaseGameView {
    private static final int MODE = GameModes.SPACE_SHOOTER;
    private static final int MAX_BULLETS = 20;
    private static final int MAX_ENEMIES = 10;
    private static final int STAR_COUNT = 22;

    private final Random rng = new Random();
    private final GameVfx vfx = new GameVfx();
    private final float[] bx = new float[MAX_BULLETS], by = new float[MAX_BULLETS];
    private final boolean[] bAlive = new boolean[MAX_BULLETS];
    private final float[] ex = new float[MAX_ENEMIES], ey = new float[MAX_ENEMIES], evy = new float[MAX_ENEMIES];
    private final int[] eHp = new int[MAX_ENEMIES], eMaxHp = new int[MAX_ENEMIES];
    private final boolean[] eAlive = new boolean[MAX_ENEMIES];
    private final float[] starX = new float[STAR_COUNT], starY = new float[STAR_COUNT], starSpd = new float[STAR_COUNT];
    private final Path shipPath = new Path();
    private final Path enemyPath = new Path();
    private final RectF arenaRect = new RectF();

    private float shipX;
    private int score;
    private int hp;
    private boolean running;
    private boolean over;
    private long lastTick;
    private float fireTimer;
    private float spawnTimer;
    private float hitFlash;

    public SpaceShooterView(Context context) {
        super(context);
        for (int i = 0; i < STAR_COUNT; i++) {
            starX[i] = rng.nextFloat();
            starY[i] = rng.nextFloat();
            starSpd[i] = (i % 3 == 0) ? 0.34f : 0.16f;
        }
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
        hitFlash = 0f;
        vfx.clear();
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

    private void spawnBullet(float offsetX) {
        for (int i = 0; i < MAX_BULLETS; i++) {
            if (!bAlive[i]) {
                bAlive[i] = true;
                bx[i] = clamp(shipX + offsetX, 0.06f, 0.94f);
                by[i] = 0.83f;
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
                boolean heavy = score >= 60 && rng.nextFloat() < 0.28f;
                eHp[i] = heavy ? 2 : 1;
                eMaxHp[i] = eHp[i];
                evy[i] = (heavy ? 0.18f : 0.24f) + Math.min(0.24f, score * 0.0014f);
                return;
            }
        }
    }

    private void update() {
        long t = now();
        float dt = Math.min(0.035f, Math.max(0f, (t - lastTick) / 1000f));
        lastTick = t;
        vfx.update(dt);
        if (hitFlash > 0f) hitFlash = Math.max(0f, hitFlash - dt * 2.5f);

        if (!running || over || isFocusPaused()) return;

        for (int i = 0; i < STAR_COUNT; i++) {
            starY[i] += starSpd[i] * dt;
            if (starY[i] > 1f) {
                starY[i] -= 1f;
                starX[i] = rng.nextFloat();
            }
        }

        fireTimer -= dt;
        if (fireTimer <= 0f) {
            if (score >= 120) {
                spawnBullet(-0.036f);
                spawnBullet(0.036f);
            } else {
                spawnBullet(0f);
            }
            fireTimer = 0.22f;
        }
        spawnTimer -= dt;
        if (spawnTimer <= 0f) {
            spawnEnemy();
            spawnTimer = Math.max(0.40f, 1.05f - score * 0.0032f);
        }

        for (int i = 0; i < MAX_BULLETS; i++) {
            if (!bAlive[i]) continue;
            by[i] -= 1.38f * dt;
            if (by[i] < 0f) bAlive[i] = false;
        }

        RectF a = arena();
        for (int i = 0; i < MAX_ENEMIES; i++) {
            if (!eAlive[i]) continue;
            ey[i] += evy[i] * dt;

            for (int j = 0; j < MAX_BULLETS; j++) {
                if (!bAlive[j]) continue;
                if (Math.abs(bx[j] - ex[i]) < 0.09f && Math.abs(by[j] - ey[i]) < 0.08f) {
                    bAlive[j] = false;
                    eHp[i]--;
                    float exPx = a.left + ex[i] * a.width();
                    float eyPx = a.top + ey[i] * a.height();
                    if (eHp[i] <= 0) {
                        eAlive[i] = false;
                        int gain = eMaxHp[i] > 1 ? 20 : 10;
                        score += gain;
                        if (richEffectsEnabled()) {
                            int expCol = eMaxHp[i] > 1 ? themeSecondary() : 0xFFFF8A50;
                            vfx.burst(exPx, eyPx, expCol, 12, dp(28f), dp(105f), dp(1.6f), dp(3.8f), 0f, 0.42f);
                            vfx.ring(exPx, eyPx, dp(4f), dp(22f), expCol, 0.24f);
                        }
                        showScorePopup("+" + gain);
                        haptic(HapticFeedbackConstants.CLOCK_TICK);
                        sound(SoundManager.SCORE);
                    } else if (richEffectsEnabled()) {
                        vfx.burst(exPx, eyPx, 0xFFFFD54F, 5, dp(20f), dp(65f), dp(1.4f), dp(2.6f), 0f, 0.22f);
                    }
                    break;
                }
            }
            if (!eAlive[i]) continue;

            if (ey[i] >= 0.92f || (Math.abs(ex[i] - shipX) < 0.10f && ey[i] >= 0.80f)) {
                eAlive[i] = false;
                hp--;
                hitFlash = 0.48f;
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

        float rad = Math.min(dp(20f), a.height() * 0.10f);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF0A0F1A);
        c.drawRoundRect(a, rad, rad, p);

        c.save();
        c.clipRect(a);

        // 1. Scrolling deep-space starfield
        for (int i = 0; i < STAR_COUNT; i++) {
            float sx = a.left + starX[i] * a.width();
            float sy = a.top + starY[i] * a.height();
            boolean bright = (i % 3 == 0);
            p.setColor(bright ? Color.argb(175, 200, 225, 255) : Color.argb(85, 160, 190, 230));
            c.drawCircle(sx, sy, bright ? dp(1.4f) : dp(0.9f), p);
        }

        // 2. Glowing laser bolts
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < MAX_BULLETS; i++) {
            if (!bAlive[i]) continue;
            float x = a.left + bx[i] * a.width();
            float y = a.top + by[i] * a.height();
            p.setStrokeWidth(dp(5f));
            p.setColor(Color.argb(95, 255, 213, 79));
            c.drawLine(x, y - dp(6f), x, y + dp(4f), p);
            p.setStrokeWidth(dp(2.2f));
            p.setColor(0xFFFFF5C0);
            c.drawLine(x, y - dp(6f), x, y + dp(3f), p);
        }

        // 3. Alien drones
        for (int i = 0; i < MAX_ENEMIES; i++) {
            if (!eAlive[i]) continue;
            float x = a.left + ex[i] * a.width();
            float y = a.top + ey[i] * a.height();
            if (eMaxHp[i] > 1) {
                // Armored purple hexagonal cruiser
                float r = dp(10.5f);
                GameVfx.fillPolygon(enemyPath, x, y, r, 6, 0f);
                p.setStyle(Paint.Style.FILL);
                p.setColor(eHp[i] == 2 ? 0xFFB07DFF : 0xFFFF8A65);
                c.drawPath(enemyPath, p);
                GameVfx.fillPolygon(enemyPath, x, y, r * 0.52f, 6, 0f);
                p.setColor(0xFF28193E);
                c.drawPath(enemyPath, p);
                p.setColor(0xFFFFE082);
                c.drawCircle(x, y, dp(2.4f), p);
            } else {
                // Sleek red interceptor chevron pointing down
                float r = dp(8.5f);
                enemyPath.reset();
                enemyPath.moveTo(x, y + r);
                enemyPath.lineTo(x - r, y - r * 0.7f);
                enemyPath.lineTo(x, y - r * 0.2f);
                enemyPath.lineTo(x + r, y - r * 0.7f);
                enemyPath.close();
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFFFF5968);
                c.drawPath(enemyPath, p);
                p.setColor(0xFFFFC1C6);
                c.drawCircle(x, y, dp(2.2f), p);
            }
        }

        // 4. Winged player starfighter with thruster flame
        float sx = a.left + shipX * a.width();
        float sy = a.top + 0.87f * a.height();
        float sw = dp(11f);
        // Flickering engine thruster flame
        float flicker = 0.75f + 0.35f * (float) Math.sin(now() * 0.032);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb(190, 255, 160, 48));
        c.drawCircle(sx, sy + sw * 0.65f, dp(3.4f * flicker), p);
        p.setColor(0xFF7CF4FF);
        c.drawCircle(sx, sy + sw * 0.55f, dp(1.8f * flicker), p);

        // Swept wing chassis
        shipPath.reset();
        shipPath.moveTo(sx, sy - sw * 1.25f);
        shipPath.lineTo(sx - sw * 0.42f, sy - sw * 0.1f);
        shipPath.lineTo(sx - sw * 1.15f, sy + sw * 0.75f);
        shipPath.lineTo(sx - sw * 0.32f, sy + sw * 0.42f);
        shipPath.lineTo(sx, sy + sw * 0.65f);
        shipPath.lineTo(sx + sw * 0.32f, sy + sw * 0.42f);
        shipPath.lineTo(sx + sw * 1.15f, sy + sw * 0.75f);
        shipPath.lineTo(sx + sw * 0.42f, sy - sw * 0.1f);
        shipPath.close();
        p.setColor(themePrimary());
        c.drawPath(shipPath, p);
        // Glowing glass cockpit
        p.setColor(0xFFE8FAFF);
        c.drawOval(sx - sw * 0.18f, sy - sw * 0.55f, sx + sw * 0.18f, sy + sw * 0.12f, p);

        vfx.draw(c, p, dp(2f));

        if (hitFlash > 0.01f) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (170 * hitFlash), 255, 75, 85));
            c.drawRect(a, p);
        }

        c.restore();

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(1f));
        p.setColor(Color.argb(70, 140, 211, 255));
        c.drawRoundRect(a, rad, rad, p);
        p.setStyle(Paint.Style.FILL);

        if (!running && !over) {
            text(c, "拖动或旋表冠起飞", a.centerX(), a.centerY(), s() * 0.028f, themeMuted(), true, Paint.Align.CENTER);
        }
        if ((running && !over && !isFocusPaused()) || vfx.isActive() || hitFlash > 0f) {
            animateNext();
        }
    }
}
