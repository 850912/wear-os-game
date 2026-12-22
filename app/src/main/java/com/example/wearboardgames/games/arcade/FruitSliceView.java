package com.example.wearboardgames;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import java.util.Random;

/**
 * Arcade fruit slicing game ("极速切果").
 * Neon fruits arc up from the bottom; swipe across them to slice and chain combos,
 * while avoiding dark crimson bombs.
 */
public final class FruitSliceView extends BaseGameView {
    private static final int MODE = GameModes.FRUIT_SLICE;
    private static final int MAX_ITEMS = 8;
    private static final int TRAIL_LEN = 8;
    private static final int[] FRUIT_COLORS = {
            0xFFFF6B7A, // Watermelon
            0xFFFFB74D, // Orange
            0xFF68DB9F, // Kiwi
            0xFFFFD54F, // Lemon
            0xFFC9A6FF, // Grape
    };

    private final Random rng = new Random();
    private final float[] fx = new float[MAX_ITEMS], fy = new float[MAX_ITEMS];
    private final float[] fvx = new float[MAX_ITEMS], fvy = new float[MAX_ITEMS];
    private final int[] fColor = new int[MAX_ITEMS];
    private final boolean[] fBomb = new boolean[MAX_ITEMS];
    private final boolean[] fAlive = new boolean[MAX_ITEMS];

    private final float[] trailX = new float[TRAIL_LEN], trailY = new float[TRAIL_LEN];
    private final RectF arenaRect = new RectF();
    private int trailCount;
    private float prevTouchX, prevTouchY;
    private boolean touching;

    private int score;
    private int lives;
    private boolean running;
    private boolean over;
    private long lastTick;
    private float spawnTimer;

    public FruitSliceView(Context context) {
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
        lives = 3;
        running = false;
        over = false;
        spawnTimer = 0.25f;
        trailCount = 0;
        touching = false;
        for (int i = 0; i < MAX_ITEMS; i++) fAlive[i] = false;
        lastTick = now();
    }

    private RectF arena() {
        RectF base = gamePanel(roundScreen ? 0.12f : 0.06f);
        arenaRect.set(base);
        return arenaRect;
    }

    private void spawnWave() {
        int count = 1 + rng.nextInt(score > 40 ? 3 : 2);
        for (int k = 0; k < count; k++) {
            for (int i = 0; i < MAX_ITEMS; i++) {
                if (!fAlive[i]) {
                    fAlive[i] = true;
                    fx[i] = 0.20f + rng.nextFloat() * 0.60f;
                    fy[i] = 0.98f;
                    fvx[i] = (0.5f - fx[i]) * (0.35f + rng.nextFloat() * 0.35f);
                    fvy[i] = -(1.28f + rng.nextFloat() * 0.28f);
                    fBomb[i] = running && score >= 20 && rng.nextFloat() < 0.20f;
                    fColor[i] = FRUIT_COLORS[rng.nextInt(FRUIT_COLORS.length)];
                    break;
                }
            }
        }
    }

    @Override
    protected void onGameTouchDown(float x, float y) {
        if (over) return;
        if (!running) {
            running = true;
            lastTick = now();
            spawnWave();
        }
        touching = true;
        prevTouchX = x;
        prevTouchY = y;
        pushTrail(x, y);
        checkSlice(x, y);
    }

    @Override
    protected void onGameTouchMove(float x, float y) {
        if (over || !touching) return;
        pushTrail(x, y);
        checkSliceSegment(prevTouchX, prevTouchY, x, y);
        prevTouchX = x;
        prevTouchY = y;
    }

    @Override
    protected void onGameTouchUp(float x, float y) {
        touching = false;
        trailCount = 0;
    }

    private void pushTrail(float x, float y) {
        for (int i = TRAIL_LEN - 1; i > 0; i--) {
            trailX[i] = trailX[i - 1];
            trailY[i] = trailY[i - 1];
        }
        trailX[0] = x;
        trailY[0] = y;
        if (trailCount < TRAIL_LEN) trailCount++;
    }

    private void checkSlice(float x, float y) {
        checkSliceSegment(x, y, x, y);
    }

    private void checkSliceSegment(float x1, float y1, float x2, float y2) {
        RectF a = arena();
        float hitR = Math.max(dp(18f), a.width() * 0.11f);
        int slicedNow = 0;
        for (int i = 0; i < MAX_ITEMS; i++) {
            if (!fAlive[i]) continue;
            float cx = a.left + fx[i] * a.width();
            float cy = a.top + fy[i] * a.height();
            if (pointToSegmentDist(cx, cy, x1, y1, x2, y2) <= hitR) {
                fAlive[i] = false;
                if (fBomb[i]) {
                    over = true;
                    running = false;
                    haptic(HapticFeedbackConstants.REJECT);
                    finishRound(score >= 80 ? 1 : -1, "切到炸弹！", "切果得分 " + score, score);
                    return;
                }
                slicedNow++;
            }
        }
        if (slicedNow > 0) {
            int gain = slicedNow == 1 ? 10 : slicedNow * 15;
            score += gain;
            showScorePopup(slicedNow > 1 ? slicedNow + "连斩 +" + gain : "+" + gain);
            haptic(slicedNow > 1 ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.CLOCK_TICK);
            sound(slicedNow > 1 ? SoundManager.CLEAR : SoundManager.SCORE);
        }
    }

    private void update() {
        if (!running || over || isFocusPaused()) return;
        long t = now();
        float dt = Math.min(0.035f, Math.max(0f, (t - lastTick) / 1000f));
        lastTick = t;

        spawnTimer -= dt;
        if (spawnTimer <= 0f) {
            spawnWave();
            spawnTimer = Math.max(0.75f, 1.45f - score * 0.002f);
        }

        for (int i = 0; i < MAX_ITEMS; i++) {
            if (!fAlive[i]) continue;
            fx[i] += fvx[i] * dt;
            fy[i] += fvy[i] * dt;
            fvy[i] += 1.48f * dt; // gravity
            if (fy[i] > 1.06f && fvy[i] > 0f) {
                fAlive[i] = false;
                if (!fBomb[i]) {
                    lives--;
                    haptic(HapticFeedbackConstants.REJECT);
                    if (lives <= 0) {
                        over = true;
                        running = false;
                        finishRound(score >= 80 ? 1 : -1, "漏掉太多水果", "切果得分 " + score, score);
                        return;
                    }
                }
            }
        }
    }

    @Override
    protected void drawGame(Canvas c) {
        update();
        drawHeader(c, "极速切果", over ? "最终得分 " + score : "得分 " + score + " · ♥" + lives);
        RectF a = arena();
        panel(c, a);

        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < MAX_ITEMS; i++) {
            if (!fAlive[i]) continue;
            float cx = a.left + fx[i] * a.width();
            float cy = a.top + fy[i] * a.height();
            if (fBomb[i]) {
                p.setColor(0xFF282C34);
                c.drawCircle(cx, cy, dp(11f), p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(2f));
                p.setColor(BAD);
                c.drawCircle(cx, cy, dp(11f), p);
                p.setStyle(Paint.Style.FILL);
                p.setColor(BAD);
                c.drawCircle(cx, cy, dp(3.5f), p);
            } else {
                p.setColor(fColor[i]);
                c.drawCircle(cx, cy, dp(11.5f), p);
                p.setColor(Color.argb(110, 255, 255, 255));
                c.drawCircle(cx - dp(3.5f), cy - dp(3.5f), dp(3.5f), p);
            }
        }

        // Blade slash trail
        if (touching && trailCount >= 2) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            for (int i = 0; i < trailCount - 1; i++) {
                float frac = 1f - (i / (float) trailCount);
                p.setStrokeWidth(dp(4.5f * frac));
                p.setColor(Color.argb((int) (210 * frac), 255, 255, 255));
                c.drawLine(trailX[i], trailY[i], trailX[i + 1], trailY[i + 1], p);
            }
        }

        if (!running && !over) {
            text(c, "划屏切开水果", a.centerX(), a.centerY(), s() * 0.032f, themeMuted(), true, Paint.Align.CENTER);
        }
        if (running && !over && !isFocusPaused()) {
            animateNext();
        }
    }

    private static float pointToSegmentDist(float px, float py, float x1, float y1, float x2, float y2) {
        float dx = x2 - x1, dy = y2 - y1;
        float len2 = dx * dx + dy * dy;
        if (len2 < 0.001f) return (float) Math.hypot(px - x1, py - y1);
        float t = Math.max(0f, Math.min(1f, ((px - x1) * dx + (py - y1) * dy) / len2));
        return (float) Math.hypot(px - (x1 + t * dx), py - (y1 + t * dy));
    }
}
