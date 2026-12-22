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
 * Classic Gold Miner crafted for Wear OS ("黄金矿工").
 * Features stratified subterranean mine layers, faceted diamonds, irregular gold nuggets,
 * articulated steel pincer claw, rotary crown nudge, and sparkle bursts.
 */
public final class GoldMinerView extends BaseGameView {
    private static final int MODE = GameModes.GOLD_MINER;
    private static final int MAX_ORES = 10;

    private static final int KIND_GOLD = 0;
    private static final int KIND_BIG_GOLD = 1;
    private static final int KIND_DIAMOND = 2;
    private static final int KIND_ROCK = 3;

    private final Random rng = new Random();
    private final GameVfx vfx = new GameVfx();
    private final Path orePath = new Path();
    private final float[] ox = new float[MAX_ORES], oy = new float[MAX_ORES], orad = new float[MAX_ORES];
    private final float[] oRot = new float[MAX_ORES];
    private final int[] oKind = new int[MAX_ORES];
    private final boolean[] oAlive = new boolean[MAX_ORES];
    private final RectF arenaRect = new RectF();

    private float hookDeg;
    private float hookDir;
    private float hookLen;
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
        vfx.clear();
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
            oRot[i] = rng.nextFloat() * 6.28f;
            // Spread ores cleanly without heavy overlap
            float cx = 0.15f + rng.nextFloat() * 0.70f;
            float cy = 0.34f + rng.nextFloat() * 0.56f;
            for (int tries = 0; tries < 8; tries++) {
                boolean overlap = false;
                for (int j = 0; j < i; j++) {
                    if (Math.hypot(cx - ox[j], cy - oy[j]) < 0.13f) { overlap = true; break; }
                }
                if (!overlap) break;
                cx = 0.15f + rng.nextFloat() * 0.70f;
                cy = 0.34f + rng.nextFloat() * 0.56f;
            }
            ox[i] = cx;
            oy[i] = cy;
            float r = rng.nextFloat();
            if (r < 0.18f) {
                oKind[i] = KIND_DIAMOND;
                orad[i] = 0.036f;
            } else if (r < 0.42f) {
                oKind[i] = KIND_ROCK;
                orad[i] = 0.058f;
            } else if (r < 0.65f) {
                oKind[i] = KIND_BIG_GOLD;
                orad[i] = 0.066f;
            } else {
                oKind[i] = KIND_GOLD;
                orad[i] = 0.046f;
            }
        }
    }

    private RectF arena() {
        RectF base = gamePanel(roundScreen ? 0.12f : 0.07f);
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

    @Override
    protected boolean onGameRotary(float delta) {
        if (over || state != 0 || Math.abs(delta) < 0.08f) return false;
        if (!running) { running = true; lastTick = now(); }
        hookDeg = clamp(hookDeg + delta * 14f, 22f, 158f);
        invalidate();
        return true;
    }

    private void update() {
        long t = now();
        long dtMs = Math.min(40L, Math.max(0L, t - lastTick));
        float dt = dtMs / 1000f;
        lastTick = t;
        vfx.update(dt);

        if (!running || over || isFocusPaused()) return;

        timeLeftMs -= dtMs;
        if (timeLeftMs <= 0L) {
            timeLeftMs = 0L;
            over = true;
            running = false;
            finishRound(score >= 350 ? 1 : -1, "采矿结束", "第 " + level + " 关 · 总分 " + score, score);
            return;
        }

        if (state == 0) {
            hookDeg += hookDir * 70f * dt;
            if (hookDeg >= 158f) { hookDeg = 158f; hookDir = -1f; }
            else if (hookDeg <= 22f) { hookDeg = 22f; hookDir = 1f; }
        } else if (state == 1) {
            hookLen += 0.92f * dt;
            double rad = Math.toRadians(hookDeg);
            float hx = 0.5f + (float) Math.cos(rad) * hookLen;
            float hy = 0.08f + (float) Math.sin(rad) * hookLen;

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
                    RectF a = arena();
                    if (richEffectsEnabled()) {
                        int burstCol = k == KIND_DIAMOND ? 0xFF66E8FF : (k == KIND_ROCK ? 0xFF9AA4B2 : 0xFFFFD54F);
                        vfx.burst(a.left + a.width() * 0.5f, a.top + a.height() * 0.10f,
                                burstCol, 12, dp(30f), dp(95f), dp(1.8f), dp(3.8f), dp(120f), 0.45f);
                    }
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
                        sound(SoundManager.CLEAR);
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

        // Stratified subterranean mine backdrop
        float radCorner = Math.min(dp(20f), a.height() * 0.10f);
        c.save();
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF1D1510);
        c.drawRoundRect(a, radCorner, radCorner, p);
        c.clipRect(a);

        float surfaceY = a.top + a.height() * 0.14f;
        // Top cavern twilight sky
        p.setColor(0xFF282026);
        c.drawRect(a.left, a.top, a.right, surfaceY, p);
        // Earth strata bands
        p.setColor(0xFF2B1F16);
        c.drawRect(a.left, surfaceY, a.right, a.top + a.height() * 0.42f, p);
        p.setColor(0xFF231811);
        c.drawRect(a.left, a.top + a.height() * 0.42f, a.right, a.top + a.height() * 0.72f, p);
        p.setColor(0xFF1A120D);
        c.drawRect(a.left, a.top + a.height() * 0.72f, a.right, a.bottom, p);
        // Wooden mine beam at surface
        p.setColor(0xFF6B4423);
        c.drawRect(a.left, surfaceY - dp(3f), a.right, surfaceY + dp(2f), p);

        float winchX = a.left + a.width() * 0.5f;
        float winchY = a.top + a.height() * 0.08f;
        double rad = Math.toRadians(hookDeg);
        float cos = (float) Math.cos(rad);
        float sin = (float) Math.sin(rad);
        float tipX = winchX + cos * hookLen * a.width();
        float tipY = winchY + sin * hookLen * a.height();

        // Draw crafted ores
        for (int i = 0; i < MAX_ORES; i++) {
            if (!oAlive[i]) continue;
            float cx = (i == grabbedIdx) ? tipX : (a.left + ox[i] * a.width());
            float cy = (i == grabbedIdx) ? tipY : (a.top + oy[i] * a.height());
            float r = orad[i] * a.width();
            drawOre(c, cx, cy, r, oKind[i], oRot[i]);
        }

        // Cable & articulated steel claw
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(2.1f));
        p.setColor(0xFFDCE3EE);
        c.drawLine(winchX, winchY, tipX, tipY, p);

        drawClaw(c, tipX, tipY, hookDeg, grabbedIdx >= 0);

        // Winch drum housing at top
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF4B5566);
        c.drawCircle(winchX, winchY, dp(7f), p);
        p.setColor(0xFFFFC145);
        c.drawCircle(winchX, winchY, dp(3.4f), p);

        vfx.draw(c, p, dp(2f));
        c.restore();

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(1.1f));
        p.setColor(0xFF5A402A);
        c.drawRoundRect(a, radCorner, radCorner, p);
        p.setStyle(Paint.Style.FILL);

        if (!running && !over) {
            text(c, "轻点放钩 · 表冠微调角度", a.centerX(), a.top + a.height() * 0.25f, s() * 0.026f, 0xFFF3DEC0, true, Paint.Align.CENTER);
        }
        if ((running && !over && !isFocusPaused()) || vfx.isActive()) {
            animateNext();
        }
    }

    private void drawOre(Canvas c, float cx, float cy, float r, int kind, float rot) {
        p.setStyle(Paint.Style.FILL);
        if (kind == KIND_DIAMOND) {
            // Luminous cyan cut gemstone
            p.setColor(Color.argb(60, 102, 232, 255));
            c.drawCircle(cx, cy, r * 1.45f, p);
            GameVfx.fillCutGem(orePath, cx, cy, r * 1.15f, r * 1.05f);
            p.setColor(0xFF47D8FF);
            c.drawPath(orePath, p);
            GameVfx.fillCutGem(orePath, cx, cy - r * 0.10f, r * 0.62f, r * 0.55f);
            p.setColor(0xFFBDF5FF);
            c.drawPath(orePath, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1f));
            p.setColor(Color.WHITE);
            c.drawPath(orePath, p);
            p.setStyle(Paint.Style.FILL);
        } else if (kind == KIND_ROCK) {
            // Jagged slate boulder
            GameVfx.fillPolygon(orePath, cx, cy, r, 7, rot);
            p.setColor(0xFF5D6675);
            c.drawPath(orePath, p);
            GameVfx.fillPolygon(orePath, cx - r * 0.14f, cy - r * 0.14f, r * 0.68f, 6, rot + 0.4f);
            p.setColor(0xFF7B8596);
            c.drawPath(orePath, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1f));
            p.setColor(0xFF3A414C);
            c.drawLine(cx - r * 0.35f, cy, cx + r * 0.25f, cy + r * 0.22f, p);
            p.setStyle(Paint.Style.FILL);
        } else {
            // Rich beveled gold nugget
            GameVfx.fillPolygon(orePath, cx + dp(1f), cy + dp(1.5f), r * 1.02f, 6, rot);
            p.setColor(0xFF9E6B12);
            c.drawPath(orePath, p);
            GameVfx.fillPolygon(orePath, cx, cy, r, 6, rot);
            p.setColor(0xFFFFC93C);
            c.drawPath(orePath, p);
            GameVfx.fillPolygon(orePath, cx - r * 0.16f, cy - r * 0.16f, r * 0.56f, 5, rot + 0.3f);
            p.setColor(0xFFFFEE9C);
            c.drawPath(orePath, p);
        }
    }

    private void drawClaw(Canvas c, float x, float y, float deg, boolean clamped) {
        c.save();
        c.translate(x, y);
        c.rotate(deg - 90f);
        float spread = clamped ? dp(4.5f) : dp(8.5f);
        float jawLen = dp(9.5f);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(dp(2.4f));
        p.setColor(0xFFE2E8F0);
        // Left prong
        c.drawLine(0f, 0f, -spread, jawLen * 0.6f, p);
        c.drawLine(-spread, jawLen * 0.6f, -spread * 0.45f, jawLen, p);
        // Right prong
        c.drawLine(0f, 0f, spread, jawLen * 0.6f, p);
        c.drawLine(spread, jawLen * 0.6f, spread * 0.45f, jawLen, p);
        // Pivot bolt
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFB74D);
        c.drawCircle(0f, 0f, dp(3f), p);
        c.restore();
    }
}
