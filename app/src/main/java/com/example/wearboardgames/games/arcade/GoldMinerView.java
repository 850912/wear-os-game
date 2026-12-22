package com.example.wearboardgames;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import java.util.Random;

/**
 * Classic Gold Miner adapted for Wear OS ("黄金矿工").
 * A swinging claw oscillates below the top winch. Tap anywhere to shoot the claw
 * and reel in gold nuggets, diamonds, and mystery bags before the 60s timer ends.
 */
public final class GoldMinerView extends BaseGameView {
    private static final int MODE = GameModes.GOLD_MINER;
    private static final int MAX_ORES = 10;

    private static final int KIND_GOLD = 0;
    private static final int KIND_BIG_GOLD = 1;
    private static final int KIND_DIAMOND = 2;
    private static final int KIND_ROCK = 3;

    private final Random rng = new Random();
    private final float[] ox = new float[MAX_ORES], oy = new float[MAX_ORES], orad = new float[MAX_ORES];
    private final int[] oKind = new int[MAX_ORES];
    private final boolean[] oAlive = new boolean[MAX_ORES];
    private final RectF arenaRect = new RectF();

    private float hookDeg;
    private float hookDir;
    private float hookLen; // normalized 0.14..0.95
    private int state; // 0=swing, 1=extending, 2=retracting
    private int grabbedIdx;
    private int score;
    private int level;
    private long timeLeftMs;
    private boolean running;
    private boolean over;
    private long lastTick;

    public GoldMinerView(Context context) {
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
        level = 1;
        running = false;
        over = false;
        setupLevel();
        lastTick = now();
    }

    private void setupLevel() {
        hookDeg = 90f;
        hookDir = 1f;
        hookLen = 0.14f;
        state = 0;
        grabbedIdx = -1;
        timeLeftMs = 55_000L;
        for (int i = 0; i < MAX_ORES; i++) {
            oAlive[i] = true;
            ox[i] = 0.15f + rng.nextFloat() * 0.70f;
            oy[i] = 0.34f + rng.nextFloat() * 0.56f;
            float r = rng.nextFloat();
            if (r < 0.18f) {
                oKind[i] = KIND_DIAMOND;
                orad[i] = 0.032f;
            } else if (r < 0.42f) {
                oKind[i] = KIND_ROCK;
                orad[i] = 0.058f;
            } else if (r < 0.65f) {
                oKind[i] = KIND_BIG_GOLD;
                orad[i] = 0.064f;
            } else {
                oKind[i] = KIND_GOLD;
                orad[i] = 0.044f;
            }
        }
    }

    private RectF arena() {
        RectF base = gamePanel(roundScreen ? 0.13f : 0.07f);
        arenaRect.set(base);
        return arenaRect;
    }

    @Override
    protected void onGameTap(float x, float y) {
        if (over) return;
        if (!running) {
            running = true;
            lastTick = now();
        }
        if (state == 0) {
            state = 1;
            haptic(HapticFeedbackConstants.CLOCK_TICK);
            sound(SoundManager.CLICK);
            invalidate();
        }
    }

    private void update() {
        if (!running || over || isFocusPaused()) return;
        long t = now();
        long dtMs = Math.min(40L, Math.max(0L, t - lastTick));
        float dt = dtMs / 1000f;
        lastTick = t;

        timeLeftMs -= dtMs;
        if (timeLeftMs <= 0L) {
            timeLeftMs = 0L;
            over = true;
            running = false;
            finishRound(score >= 350 ? 1 : -1, "采矿结束", "第 " + level + " 关 · 总分 " + score, score);
            return;
        }

        if (state == 0) {
            hookDeg += hookDir * 72f * dt;
            if (hookDeg >= 158f) { hookDeg = 158f; hookDir = -1f; }
            else if (hookDeg <= 22f) { hookDeg = 22f; hookDir = 1f; }
        } else if (state == 1) {
            hookLen += 0.92f * dt;
            double rad = Math.toRadians(hookDeg);
            float hx = 0.5f + (float) Math.cos(rad) * hookLen;
            float hy = 0.06f + (float) Math.sin(rad) * hookLen;

            // Check ore collision
            for (int i = 0; i < MAX_ORES; i++) {
                if (!oAlive[i]) continue;
                if (Math.hypot(hx - ox[i], hy - oy[i]) <= orad[i] + 0.032f) {
                    grabbedIdx = i;
                    state = 2;
                    haptic(HapticFeedbackConstants.CLOCK_TICK);
                    return;
                }
            }
            if (hx < 0.04f || hx > 0.96f || hy > 0.96f || hookLen > 0.98f) {
                state = 2;
            }
        } else if (state == 2) {
            float pullSpeed = 1.05f;
            if (grabbedIdx >= 0) {
                int k = oKind[grabbedIdx];
                pullSpeed = (k == KIND_ROCK) ? 0.34f : (k == KIND_BIG_GOLD ? 0.48f : (k == KIND_GOLD ? 0.72f : 0.95f));
            }
            hookLen -= pullSpeed * dt;
            if (hookLen <= 0.14f) {
                hookLen = 0.14f;
                state = 0;
                if (grabbedIdx >= 0) {
                    int k = oKind[grabbedIdx];
                    oAlive[grabbedIdx] = false;
                    grabbedIdx = -1;
                    int val = (k == KIND_DIAMOND) ? 150 : (k == KIND_BIG_GOLD ? 100 : (k == KIND_GOLD ? 50 : 15));
                    score += val;
                    showScorePopup("+" + val);
                    haptic(HapticFeedbackConstants.CONFIRM);
                    sound(val >= 100 ? SoundManager.CLEAR : SoundManager.SCORE);

                    boolean anyValuable = false;
                    for (int i = 0; i < MAX_ORES; i++) {
                        if (oAlive[i] && oKind[i] != KIND_ROCK) { anyValuable = true; break; }
                    }
                    if (!anyValuable) {
                        level++;
                        score += 100;
                        showScorePopup("NEXT +" + 100);
                        setupLevel();
                    }
                }
            }
        }
    }

    @Override
    protected void drawGame(Canvas c) {
        update();
        drawHeader(c, "黄金矿工", over ? "总分 " + score : "第 " + level + " 关 · " + score + " 分 · " + (timeLeftMs / 1000) + "s");
        RectF a = arena();
        panel(c, a);

        float winchX = a.left + a.width() * 0.5f;
        float winchY = a.top + a.height() * 0.06f;
        double rad = Math.toRadians(hookDeg);
        float tipX = winchX + (float) Math.cos(rad) * hookLen * a.width();
        float tipY = winchY + (float) Math.sin(rad) * hookLen * a.height();

        // Draw ores
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < MAX_ORES; i++) {
            if (!oAlive[i]) continue;
            float cx = (i == grabbedIdx) ? tipX : (a.left + ox[i] * a.width());
            float cy = (i == grabbedIdx) ? tipY : (a.top + oy[i] * a.height());
            float r = orad[i] * a.width();
            int k = oKind[i];
            if (k == KIND_DIAMOND) p.setColor(themePrimary());
            else if (k == KIND_ROCK) p.setColor(0xFF7B8596);
            else p.setColor(0xFFFFD54F);
            c.drawCircle(cx, cy, r, p);
            if (k != KIND_ROCK) {
                p.setColor(Color.argb(115, 255, 255, 255));
                c.drawCircle(cx - r * 0.25f, cy - r * 0.25f, r * 0.28f, p);
            }
        }

        // Winch line & claw
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(2.2f));
        p.setColor(themeText());
        c.drawLine(winchX, winchY, tipX, tipY, p);

        p.setStyle(Paint.Style.FILL);
        p.setColor(themeSecondary());
        c.drawCircle(winchX, winchY, dp(5f), p);
        p.setColor(themePrimary());
        c.drawCircle(tipX, tipY, dp(4.5f), p);

        if (!running && !over) {
            text(c, "轻点屏幕放钩抓金", a.centerX(), a.top + a.height() * 0.24f, s() * 0.028f, themeMuted(), true, Paint.Align.CENTER);
        }
        if (running && !over && !isFocusPaused()) {
            animateNext();
        }
    }
}
