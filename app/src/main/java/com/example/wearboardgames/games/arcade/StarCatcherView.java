package com.example.wearboardgames;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import java.util.Random;

/**
 * Crown & touch-steered falling starlight collector ("星雨捕手").
 * Catch golden stars (+10) and cyan gems (+25) while dodging crimson meteors.
 */
public final class StarCatcherView extends BaseGameView {
    private static final int MODE = GameModes.STAR_CATCHER;
    private static final int MAX_ITEMS = 9;

    private final Random rng = new Random();
    private final float[] ix = new float[MAX_ITEMS], iy = new float[MAX_ITEMS], ivy = new float[MAX_ITEMS];
    private final int[] iKind = new int[MAX_ITEMS]; // 0=star, 1=gem, 2=meteor
    private final boolean[] iAlive = new boolean[MAX_ITEMS];
    private final RectF trayRect = new RectF();
    private final RectF arenaRect = new RectF();

    private float trayX; // 0.14..0.86
    private int score;
    private int lives;
    private boolean running;
    private boolean over;
    private long lastTick;
    private float spawnTimer;

    public StarCatcherView(Context context) {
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
        trayX = 0.5f;
        score = 0;
        lives = 3;
        running = false;
        over = false;
        spawnTimer = 0.25f;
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
                float r = rng.nextFloat();
                iKind[i] = r < 0.28f ? 2 : (r < 0.45f ? 1 : 0);
                ivy[i] = 0.36f + Math.min(0.42f, score * 0.0012f) + rng.nextFloat() * 0.12f;
                return;
            }
        }
    }

    private void update() {
        if (!running || over || isFocusPaused()) return;
        long t = now();
        float dt = Math.min(0.035f, Math.max(0f, (t - lastTick) / 1000f));
        lastTick = t;

        spawnTimer -= dt;
        if (spawnTimer <= 0f) {
            spawnItem();
            spawnTimer = Math.max(0.32f, 0.78f - score * 0.0015f);
        }

        for (int i = 0; i < MAX_ITEMS; i++) {
            if (!iAlive[i]) continue;
            iy[i] += ivy[i] * dt;
            if (iy[i] >= 0.83f && iy[i] <= 0.93f && Math.abs(ix[i] - trayX) < 0.15f) {
                iAlive[i] = false;
                if (iKind[i] == 2) {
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
        panel(c, a);

        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < MAX_ITEMS; i++) {
            if (!iAlive[i]) continue;
            float x = a.left + ix[i] * a.width();
            float y = a.top + iy[i] * a.height();
            if (iKind[i] == 2) {
                p.setColor(BAD);
                c.drawCircle(x, y, dp(7.5f), p);
            } else if (iKind[i] == 1) {
                p.setColor(themePrimary());
                c.drawCircle(x, y, dp(7f), p);
                p.setColor(Color.WHITE);
                c.drawCircle(x, y, dp(2.8f), p);
            } else {
                p.setColor(0xFFFFD54F);
                c.drawCircle(x, y, dp(6.2f), p);
            }
        }

        // Energy collector tray
        float tw = a.width() * 0.26f;
        float th = dp(8f);
        float tx = a.left + trayX * a.width();
        float ty = a.top + 0.88f * a.height();
        trayRect.set(tx - tw / 2f, ty - th / 2f, tx + tw / 2f, ty + th / 2f);
        p.setColor(themePrimary());
        c.drawRoundRect(trayRect, th / 2f, th / 2f, p);

        if (!running && !over) {
            text(c, "旋表冠或拖动接星", a.centerX(), a.centerY(), s() * 0.028f, themeMuted(), true, Paint.Align.CENTER);
        }
        if (running && !over && !isFocusPaused()) {
            animateNext();
        }
    }
}
