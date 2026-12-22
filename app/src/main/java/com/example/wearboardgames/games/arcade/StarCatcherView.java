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
 * Crown & touch-steered falling starlight collector ("星雨捕手").
 * Catch spinning 5-point golden stars (+10) and cut cyan gems (+25) with a glowing
 * energy collector shield while dodging flaming cratered meteors.
 */
public final class StarCatcherView extends BaseGameView {
    private static final int MODE = GameModes.STAR_CATCHER;
    private static final int MAX_ITEMS = 9;
    private static final int BG_STARS = 16;

    private final Random rng = new Random();
    private final GameVfx vfx = new GameVfx();
    private final Path itemPath = new Path();
    private final float[] ix = new float[MAX_ITEMS], iy = new float[MAX_ITEMS], ivy = new float[MAX_ITEMS];
    private final float[] iRot = new float[MAX_ITEMS];
    private final int[] iKind = new int[MAX_ITEMS]; // 0=star, 1=gem, 2=meteor
    private final boolean[] iAlive = new boolean[MAX_ITEMS];
    private final float[] bgX = new float[BG_STARS], bgY = new float[BG_STARS];
    private final RectF trayRect = new RectF();
    private final RectF arenaRect = new RectF();

    private float trayX;
    private int score;
    private int lives;
    private boolean running;
    private boolean over;
    private long lastTick;
    private float spawnTimer;

    public StarCatcherView(Context context) {
        super(context);
        for (int i = 0; i < BG_STARS; i++) {
            bgX[i] = rng.nextFloat();
            bgY[i] = rng.nextFloat();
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
        trayX = 0.5f;
        score = 0;
        lives = 3;
        running = false;
        over = false;
        spawnTimer = 0.25f;
        vfx.clear();
        for (int i = 0; i < MAX_ITEMS; i++) iAlive[i] = false;
        lastTick = now();
    }

    private RectF arena() {
        RectF base = gamePanel(roundScreen ? 0.11f : 0.06f);
        arenaRect.set(base);
        return arenaRect;
    }

    private void steerTo(float x) {
        if (over) return;
        if (!running) { running = true; lastTick = now(); }
        RectF a = arena();
        if (a.width() > 0f) trayX = clamp((x - a.left) / a.width(), 0.14f, 0.86f);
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
        trayX = clamp(trayX + delta * 0.09f, 0.14f, 0.86f);
        invalidate();
        return true;
    }

    private void spawnItem() {
        for (int i = 0; i < MAX_ITEMS; i++) {
            if (!iAlive[i]) {
                iAlive[i] = true;
                ix[i] = 0.14f + rng.nextFloat() * 0.72f;
                iy[i] = 0.04f;
                iRot[i] = rng.nextFloat() * 6.28f;
                float r = rng.nextFloat();
                iKind[i] = r < 0.28f ? 2 : (r < 0.45f ? 1 : 0);
                ivy[i] = 0.36f + Math.min(0.42f, score * 0.0012f) + rng.nextFloat() * 0.12f;
                return;
            }
        }
    }

    private void update() {
        long t = now();
        float dt = Math.min(0.035f, Math.max(0f, (t - lastTick) / 1000f));
        lastTick = t;
        vfx.update(dt);

        if (!running || over || isFocusPaused()) return;

        spawnTimer -= dt;
        if (spawnTimer <= 0f) {
            spawnItem();
            spawnTimer = Math.max(0.32f, 0.78f - score * 0.0015f);
        }

        RectF a = arena();
        for (int i = 0; i < MAX_ITEMS; i++) {
            if (!iAlive[i]) continue;
            iy[i] += ivy[i] * dt;
            iRot[i] += (iKind[i] == 2 ? 2.4f : 1.8f) * dt;
            if (iy[i] >= 0.82f && iy[i] <= 0.93f && Math.abs(ix[i] - trayX) < 0.155f) {
                iAlive[i] = false;
                float px = a.left + ix[i] * a.width();
                float py = a.top + iy[i] * a.height();
                if (iKind[i] == 2) {
                    if (richEffectsEnabled()) {
                        vfx.burst(px, py, BAD, 14, dp(30f), dp(110f), dp(2f), dp(4f), dp(120f), 0.45f);
                    }
                    lives--;
                    haptic(HapticFeedbackConstants.REJECT);
                    showScorePopup("陨石 -1♥");
                    if (lives <= 0) {
                        over = true;
                        running = false;
                        finishRound(score >= 120 ? 1 : -1, "陨石击中", "接星得分 " + score, score);
                        return;
                    }
                } else {
                    int gain = iKind[i] == 1 ? 25 : 10;
                    score += gain;
                    if (richEffectsEnabled()) {
                        int col = iKind[i] == 1 ? 0xFF66E8FF : 0xFFFFD54F;
                        vfx.burst(px, py, col, 10, dp(25f), dp(90f), dp(1.6f), dp(3.5f), dp(60f), 0.38f);
                        vfx.ring(px, py, dp(4f), dp(20f), col, 0.22f);
                    }
                    showScorePopup("+" + gain);
                    haptic(HapticFeedbackConstants.CONFIRM);
                    sound(iKind[i] == 1 ? SoundManager.CLEAR : SoundManager.SCORE);
                }
            } else if (iy[i] > 0.98f) {
                iAlive[i] = false;
            }
        }
    }

    @Override
    protected void drawGame(Canvas c) {
        update();
        drawHeader(c, "星雨捕手", over ? "最终得分 " + score : "得分 " + score + " · ♥" + lives);
        RectF a = arena();

        float rad = Math.min(dp(20f), a.height() * 0.10f);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF0B1120);
        c.drawRoundRect(a, rad, rad, p);

        c.save();
        c.clipRect(a);

        // Twinkling ambient night stars
        long t = now();
        for (int i = 0; i < BG_STARS; i++) {
            float sx = a.left + bgX[i] * a.width();
            float sy = a.top + bgY[i] * a.height();
            float tw = 0.45f + 0.55f * (float) Math.sin(t * 0.0035 + i * 1.7);
            p.setColor(Color.argb((int) (130 * tw), 195, 220, 255));
            c.drawCircle(sx, sy, dp(1.1f), p);
        }

        // Falling stars, cut gems, and flaming meteors
        for (int i = 0; i < MAX_ITEMS; i++) {
            if (!iAlive[i]) continue;
            float x = a.left + ix[i] * a.width();
            float y = a.top + iy[i] * a.height();
            if (iKind[i] == 2) {
                // Fiery comet tail
                p.setColor(Color.argb(115, 255, 120, 48));
                c.drawCircle(x, y - dp(6.5f), dp(5.5f), p);
                p.setColor(Color.argb(70, 255, 190, 60));
                c.drawCircle(x, y - dp(12f), dp(3.8f), p);
                // Jagged dark-crimson meteor rock
                GameVfx.fillPolygon(itemPath, x, y, dp(8.5f), 7, iRot[i]);
                p.setColor(0xFFD93B4E);
                c.drawPath(itemPath, p);
                p.setColor(0xFF6B1E28);
                c.drawCircle(x - dp(2.2f), y + dp(1.5f), dp(2.2f), p);
                c.drawCircle(x + dp(2.5f), y - dp(1.5f), dp(1.5f), p);
            } else if (iKind[i] == 1) {
                // Cut cyan crystal gem
                p.setColor(Color.argb(65, 102, 232, 255));
                c.drawCircle(x, y, dp(11.5f), p);
                GameVfx.fillCutGem(itemPath, x, y, dp(8f), dp(8f));
                p.setColor(0xFF47D8FF);
                c.drawPath(itemPath, p);
                GameVfx.fillCutGem(itemPath, x, y - dp(1f), dp(4.2f), dp(4.2f));
                p.setColor(0xFFD8FAFF);
                c.drawPath(itemPath, p);
            } else {
                // Spinning 5-point golden star
                p.setColor(Color.argb(65, 255, 213, 79));
                c.drawCircle(x, y, dp(10.5f), p);
                GameVfx.fillStar(itemPath, x, y, dp(8.5f), dp(3.8f), 5, iRot[i]);
                p.setColor(0xFFFFD54F);
                c.drawPath(itemPath, p);
                p.setColor(0xFFFFF8D6);
                c.drawCircle(x, y, dp(2.3f), p);
            }
        }

        // Glowing metallic collector shield tray
        float tw = a.width() * 0.28f;
        float th = dp(9f);
        float tx = a.left + trayX * a.width();
        float ty = a.top + 0.88f * a.height();
        // Outer glow
        trayRect.set(tx - tw / 2f - dp(2f), ty - th / 2f - dp(2f), tx + tw / 2f + dp(2f), ty + th / 2f + dp(2f));
        p.setColor(Color.argb(75, Color.red(themePrimary()), Color.green(themePrimary()), Color.blue(themePrimary())));
        c.drawRoundRect(trayRect, th, th, p);
        // Core shield body
        trayRect.set(tx - tw / 2f, ty - th / 2f, tx + tw / 2f, ty + th / 2f);
        p.setColor(themePrimary());
        c.drawRoundRect(trayRect, th / 2f, th / 2f, p);
        // Top specular rim
        trayRect.set(tx - tw * 0.38f, ty - th * 0.34f, tx + tw * 0.38f, ty - th * 0.08f);
        p.setColor(Color.argb(175, 255, 255, 255));
        c.drawRoundRect(trayRect, dp(2f), dp(2f), p);

        vfx.draw(c, p, dp(2f));
        c.restore();

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(1f));
        p.setColor(Color.argb(70, 140, 211, 255));
        c.drawRoundRect(a, rad, rad, p);
        p.setStyle(Paint.Style.FILL);

        if (!running && !over) {
            text(c, "旋表冠或拖动接星", a.centerX(), a.centerY(), s() * 0.028f, themeMuted(), true, Paint.Align.CENTER);
        }
        if ((running && !over && !isFocusPaused()) || vfx.isActive()) {
            animateNext();
        }
    }
}
