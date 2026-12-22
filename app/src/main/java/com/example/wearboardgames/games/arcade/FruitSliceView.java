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
 * Tactile dojo fruit slicing arcade game ("极速切果").
 * Features layered vector fruits (watermelon, orange, kiwi, lemon, strawberry),
 * split-half slicing physics, fading juice splatters, sparkling bombs, and a glowing katana ribbon.
 */
public final class FruitSliceView extends BaseGameView {
    private static final int MODE = GameModes.FRUIT_SLICE;
    private static final int MAX_ITEMS = 9;
    private static final int MAX_HALVES = 18;
    private static final int MAX_SPLATS = 12;
    private static final int TRAIL_LEN = 12;

    private static final int KIND_WATERMELON = 0;
    private static final int KIND_ORANGE = 1;
    private static final int KIND_KIWI = 2;
    private static final int KIND_LEMON = 3;
    private static final int KIND_STRAWBERRY = 4;

    private static final int[] JUICE_COLORS = {
            0xFFFF4D62, // Watermelon crimson
            0xFFFF9F2E, // Orange juice
            0xFF66DB6D, // Kiwi emerald
            0xFFFFEA59, // Lemon zest
            0xFFFF3D5E, // Strawberry berry
    };

    private final Random rng = new Random();
    private final GameVfx vfx = new GameVfx();
    private final Path scratchPath = new Path();
    private final RectF arenaRect = new RectF();
    private final RectF ovalRect = new RectF();

    // Whole fruits & bombs
    private final float[] fx = new float[MAX_ITEMS], fy = new float[MAX_ITEMS];
    private final float[] fvx = new float[MAX_ITEMS], fvy = new float[MAX_ITEMS];
    private final float[] fRot = new float[MAX_ITEMS], fRotV = new float[MAX_ITEMS];
    private final int[] fKind = new int[MAX_ITEMS];
    private final boolean[] fBomb = new boolean[MAX_ITEMS];
    private final boolean[] fAlive = new boolean[MAX_ITEMS];

    // Sliced flying halves
    private final float[] hx = new float[MAX_HALVES], hy = new float[MAX_HALVES];
    private final float[] hvx = new float[MAX_HALVES], hvy = new float[MAX_HALVES];
    private final float[] hRot = new float[MAX_HALVES], hRotV = new float[MAX_HALVES];
    private final float[] hLife = new float[MAX_HALVES];
    private final int[] hKind = new int[MAX_HALVES];
    private final int[] hSide = new int[MAX_HALVES]; // -1 left half, +1 right half
    private int halfCursor;

    // Juice splatters lingering on the dojo wood board
    private final float[] sx = new float[MAX_SPLATS], sy = new float[MAX_SPLATS];
    private final float[] sRad = new float[MAX_SPLATS], sLife = new float[MAX_SPLATS];
    private final int[] sColor = new int[MAX_SPLATS];
    private final int[] sSeed = new int[MAX_SPLATS];
    private int splatCursor;

    // Blade slash trail
    private final float[] trailX = new float[TRAIL_LEN], trailY = new float[TRAIL_LEN];
    private final long[] trailAt = new long[TRAIL_LEN];
    private int trailCount;
    private float prevTouchX, prevTouchY;
    private boolean touching;

    private int score;
    private int lives;
    private int maxCombo;
    private boolean running;
    private boolean over;
    private long lastTick;
    private float spawnTimer;
    private float flashAlpha;
    private int flashColor;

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
        maxCombo = 0;
        running = false;
        over = false;
        spawnTimer = 0.25f;
        trailCount = 0;
        touching = false;
        flashAlpha = 0f;
        vfx.clear();
        for (int i = 0; i < MAX_ITEMS; i++) fAlive[i] = false;
        for (int i = 0; i < MAX_HALVES; i++) hLife[i] = 0f;
        for (int i = 0; i < MAX_SPLATS; i++) sLife[i] = 0f;
        lastTick = now();
    }

    private RectF arena() {
        RectF base = gamePanel(roundScreen ? 0.11f : 0.06f);
        arenaRect.set(base);
        return arenaRect;
    }

    private void spawnWave() {
        int count = 1 + rng.nextInt(score > 45 ? 3 : 2);
        for (int k = 0; k < count; k++) {
            for (int i = 0; i < MAX_ITEMS; i++) {
                if (!fAlive[i]) {
                    fAlive[i] = true;
                    fx[i] = 0.18f + rng.nextFloat() * 0.64f;
                    fy[i] = 1.02f;
                    fvx[i] = (0.5f - fx[i]) * (0.36f + rng.nextFloat() * 0.36f);
                    fvy[i] = -(1.32f + rng.nextFloat() * 0.26f);
                    fRot[i] = rng.nextFloat() * 360f;
                    fRotV[i] = (rng.nextBoolean() ? 1f : -1f) * (75f + rng.nextFloat() * 125f);
                    fBomb[i] = running && score >= 20 && rng.nextFloat() < 0.18f;
                    fKind[i] = rng.nextInt(JUICE_COLORS.length);
                    break;
                }
            }
        }
    }

    private void spawnHalves(float normX, float normY, float vx, float vy, int kind, float sliceAngleDeg) {
        for (int side = -1; side <= 1; side += 2) {
            int idx = halfCursor++ % MAX_HALVES;
            hx[idx] = normX;
            hy[idx] = normY;
            double perp = Math.toRadians(sliceAngleDeg + 90f * side);
            hvx[idx] = vx * 0.6f + (float) Math.cos(perp) * 0.28f;
            hvy[idx] = Math.min(vy * 0.5f, -0.25f) + (float) Math.sin(perp) * 0.16f;
            hRot[idx] = sliceAngleDeg;
            hRotV[idx] = side * (160f + rng.nextFloat() * 130f);
            hLife[idx] = 0.85f;
            hKind[idx] = kind;
            hSide[idx] = side;
        }
    }

    private void spawnSplat(float normX, float normY, int color) {
        int idx = splatCursor++ % MAX_SPLATS;
        sx[idx] = normX;
        sy[idx] = normY;
        sRad[idx] = 0.055f + rng.nextFloat() * 0.032f;
        sLife[idx] = 1.7f;
        sColor[idx] = color;
        sSeed[idx] = rng.nextInt(999);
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
        checkSliceSegment(x, y, x, y);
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
    }

    private void pushTrail(float x, float y) {
        for (int i = TRAIL_LEN - 1; i > 0; i--) {
            trailX[i] = trailX[i - 1];
            trailY[i] = trailY[i - 1];
            trailAt[i] = trailAt[i - 1];
        }
        trailX[0] = x;
        trailY[0] = y;
        trailAt[0] = now();
        if (trailCount < TRAIL_LEN) trailCount++;
    }

    private void checkSliceSegment(float x1, float y1, float x2, float y2) {
        RectF a = arena();
        float hitR = Math.max(dp(19f), a.width() * 0.125f);
        float sliceAngleDeg = (float) Math.toDegrees(Math.atan2(y2 - y1, x2 - x1));
        int slicedNow = 0;
        for (int i = 0; i < MAX_ITEMS; i++) {
            if (!fAlive[i]) continue;
            float cx = a.left + fx[i] * a.width();
            float cy = a.top + fy[i] * a.height();
            if (pointToSegmentDist(cx, cy, x1, y1, x2, y2) <= hitR) {
                fAlive[i] = false;
                if (fBomb[i]) {
                    vfx.burst(cx, cy, 0xFFFF5722, 18, dp(40f), dp(145f), dp(2.2f), dp(5f), dp(140f), 0.55f);
                    vfx.ring(cx, cy, dp(8f), dp(46f), BAD, 0.35f);
                    flashColor = BAD;
                    flashAlpha = 0.65f;
                    over = true;
                    running = false;
                    haptic(HapticFeedbackConstants.REJECT);
                    finishRound(score >= 80 ? 1 : -1, "切到炸弹！", "切果得分 " + score, score);
                    return;
                }
                int col = JUICE_COLORS[fKind[i]];
                spawnHalves(fx[i], fy[i], fvx[i], fvy[i], fKind[i], sliceAngleDeg);
                spawnSplat(fx[i], fy[i], col);
                if (richEffectsEnabled()) {
                    vfx.burst(cx, cy, col, 12, dp(36f), dp(125f), dp(1.8f), dp(4.2f), dp(190f), 0.48f);
                    vfx.ring(cx, cy, dp(6f), dp(26f), col, 0.24f);
                }
                slicedNow++;
            }
        }
        if (slicedNow > 0) {
            if (slicedNow > maxCombo) maxCombo = slicedNow;
            int gain = slicedNow == 1 ? 10 : slicedNow * 15;
            score += gain;
            if (slicedNow >= 2) {
                flashColor = 0xFFFFE066;
                flashAlpha = 0.22f;
            }
            showScorePopup(slicedNow > 1 ? slicedNow + "连斩! +" + gain : "+" + gain);
            haptic(slicedNow > 1 ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.CLOCK_TICK);
            sound(slicedNow > 1 ? SoundManager.CLEAR : SoundManager.SCORE);
        }
    }

    private void update() {
        long t = now();
        float dt = Math.min(0.035f, Math.max(0f, (t - lastTick) / 1000f));
        lastTick = t;

        vfx.update(dt);
        if (flashAlpha > 0f) flashAlpha = Math.max(0f, flashAlpha - dt * 2.2f);

        // Fade old trail points even after finger lift
        while (trailCount > 0 && t - trailAt[trailCount - 1] > 165L) {
            trailCount--;
        }

        // Update flying halves & juice splatters
        for (int i = 0; i < MAX_HALVES; i++) {
            if (hLife[i] <= 0f) continue;
            hLife[i] -= dt;
            hx[i] += hvx[i] * dt;
            hy[i] += hvy[i] * dt;
            hvy[i] += 1.65f * dt;
            hRot[i] += hRotV[i] * dt;
        }
        for (int i = 0; i < MAX_SPLATS; i++) {
            if (sLife[i] > 0f) sLife[i] = Math.max(0f, sLife[i] - dt);
        }

        if (!running || over || isFocusPaused()) return;

        spawnTimer -= dt;
        if (spawnTimer <= 0f) {
            spawnWave();
            spawnTimer = Math.max(0.72f, 1.42f - score * 0.002f);
        }

        for (int i = 0; i < MAX_ITEMS; i++) {
            if (!fAlive[i]) continue;
            fx[i] += fvx[i] * dt;
            fy[i] += fvy[i] * dt;
            fvy[i] += 1.48f * dt;
            fRot[i] += fRotV[i] * dt;
            if (fy[i] > 1.08f && fvy[i] > 0f) {
                fAlive[i] = false;
                if (!fBomb[i]) {
                    lives--;
                    flashColor = BAD;
                    flashAlpha = 0.28f;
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
        drawDojoBackdrop(c, a);

        c.save();
        c.clipRect(a);

        // 1. Juice splatters on the wooden board
        drawSplats(c, a);

        // 2. Sliced fruit halves tumbling apart
        float fruitR = Math.max(dp(12.5f), a.width() * 0.088f);
        for (int i = 0; i < MAX_HALVES; i++) {
            if (hLife[i] <= 0f) continue;
            float cx = a.left + hx[i] * a.width();
            float cy = a.top + hy[i] * a.height();
            int alpha = (int) (255 * Math.min(1f, hLife[i] / 0.35f));
            drawFruitHalf(c, cx, cy, fruitR, hKind[i], hRot[i], hSide[i], alpha);
        }

        // 3. Whole fruits & animated bombs
        for (int i = 0; i < MAX_ITEMS; i++) {
            if (!fAlive[i]) continue;
            float cx = a.left + fx[i] * a.width();
            float cy = a.top + fy[i] * a.height();
            if (fBomb[i]) {
                drawBomb(c, cx, cy, fruitR * 0.96f, fRot[i]);
            } else {
                drawFruitWhole(c, cx, cy, fruitR, fKind[i], fRot[i]);
            }
        }

        // 4. Particles & shockwaves
        vfx.draw(c, p, dp(2.4f));

        // 5. Screen flash feedback
        if (flashAlpha > 0.01f) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (255 * flashAlpha),
                    Color.red(flashColor), Color.green(flashColor), Color.blue(flashColor)));
            c.drawRect(a, p);
        }

        c.restore();

        // 6. Glowing katana blade ribbon
        if (trailCount >= 2) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            for (int i = 0; i < trailCount - 1; i++) {
                float frac = 1f - (i / (float) trailCount);
                // Outer cyan-gold aura
                p.setStrokeWidth(dp(8.5f * frac));
                p.setColor(Color.argb((int) (110 * frac), 118, 224, 255));
                c.drawLine(trailX[i], trailY[i], trailX[i + 1], trailY[i + 1], p);
                // Razor white core
                p.setStrokeWidth(dp(3.4f * frac));
                p.setColor(Color.argb((int) (245 * frac), 255, 255, 255));
                c.drawLine(trailX[i], trailY[i], trailX[i + 1], trailY[i + 1], p);
            }
            p.setStyle(Paint.Style.FILL);
        }

        if (!running && !over) {
            text(c, "划屏斩断水果 · 避开炸弹", a.centerX(), a.centerY(), s() * 0.029f, 0xFFF3DEC0, true, Paint.Align.CENTER);
        }
        if ((running && !over && !isFocusPaused()) || vfx.isActive() || trailCount > 0 || flashAlpha > 0f) {
            animateNext();
        }
    }

    private void drawDojoBackdrop(Canvas c, RectF a) {
        float rad = Math.min(dp(22f), a.height() * 0.11f);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF23160F);
        c.drawRoundRect(a, rad, rad, p);

        // Subtle wooden plank grain bands
        int planks = 5;
        float plankH = a.height() / planks;
        for (int i = 0; i < planks; i++) {
            float top = a.top + i * plankH;
            if (i % 2 == 0) {
                p.setColor(Color.argb(26, 255, 200, 140));
                c.drawRect(a.left + dp(3f), top, a.right - dp(3f), top + plankH, p);
            }
            if (i > 0) {
                p.setColor(Color.argb(95, 12, 7, 4));
                c.drawRect(a.left + dp(2f), top - dp(0.7f), a.right - dp(2f), top + dp(0.7f), p);
            }
        }
        // Warm dojo frame stroke
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(1.2f));
        p.setColor(0xFF5A3B26);
        c.drawRoundRect(a, rad, rad, p);
        p.setStyle(Paint.Style.FILL);
    }

    private void drawSplats(Canvas c, RectF a) {
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < MAX_SPLATS; i++) {
            if (sLife[i] <= 0f) continue;
            float frac = Math.min(1f, sLife[i] / 1.1f);
            int col = sColor[i];
            float cx = a.left + sx[i] * a.width();
            float cy = a.top + sy[i] * a.height();
            float r = sRad[i] * a.width();
            p.setColor(Color.argb((int) (82 * frac), Color.red(col), Color.green(col), Color.blue(col)));
            c.drawCircle(cx, cy, r, p);
            // Satellite droplets deterministically placed from sSeed
            int seed = sSeed[i];
            for (int d = 0; d < 5; d++) {
                double ang = ((seed * 37 + d * 73) % 360) * Math.PI / 180.0;
                float dist = r * (1.15f + ((seed + d * 19) % 10) * 0.08f);
                float dr = r * (0.24f + (d % 3) * 0.07f);
                c.drawCircle(cx + (float) Math.cos(ang) * dist, cy + (float) Math.sin(ang) * dist, dr, p);
            }
        }
    }

    private void drawFruitWhole(Canvas c, float cx, float cy, float r, int kind, float rotDeg) {
        c.save();
        c.translate(cx, cy);
        c.rotate(rotDeg);
        p.setStyle(Paint.Style.FILL);

        // Soft drop shadow for depth
        p.setColor(Color.argb(80, 0, 0, 0));
        c.drawCircle(dp(2f), dp(2.5f), r * 0.98f, p);

        switch (kind) {
            case KIND_WATERMELON: {
                // Dark green rind + stripes + bright red inner preview
                p.setColor(0xFF1F7A3E);
                c.drawCircle(0f, 0f, r, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(r * 0.22f);
                p.setColor(0xFF124D27);
                ovalRect.set(-r * 0.72f, -r * 0.72f, r * 0.72f, r * 0.72f);
                c.drawArc(ovalRect, -40f, 80f, false, p);
                c.drawArc(ovalRect, 140f, 80f, false, p);
                p.setStyle(Paint.Style.FILL);
                // Pale green pith ring + juicy crimson heart
                p.setColor(0xFFE7F7D8);
                c.drawCircle(0f, 0f, r * 0.74f, p);
                p.setColor(0xFFFF465E);
                c.drawCircle(0f, 0f, r * 0.64f, p);
                // Black seeds
                p.setColor(0xFF1E1718);
                for (int s = 0; s < 6; s++) {
                    double a = s * Math.PI / 3.0;
                    c.drawCircle((float) Math.cos(a) * r * 0.36f, (float) Math.sin(a) * r * 0.36f, r * 0.075f, p);
                }
                break;
            }
            case KIND_ORANGE: {
                p.setColor(0xFFFF8C1A);
                c.drawCircle(0f, 0f, r, p);
                p.setColor(0xFFFFE5B4);
                c.drawCircle(0f, 0f, r * 0.80f, p);
                p.setColor(0xFFFFB03A);
                c.drawCircle(0f, 0f, r * 0.72f, p);
                // Citrus segments
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(1f, r * 0.08f));
                p.setColor(0xFFFFF2D6);
                for (int s = 0; s < 4; s++) {
                    double a = s * Math.PI / 4.0;
                    float dx = (float) Math.cos(a) * r * 0.72f;
                    float dy = (float) Math.sin(a) * r * 0.72f;
                    c.drawLine(-dx, -dy, dx, dy, p);
                }
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFFFFF2D6);
                c.drawCircle(0f, 0f, r * 0.14f, p);
                break;
            }
            case KIND_KIWI: {
                p.setColor(0xFF8C5E35);
                c.drawCircle(0f, 0f, r, p);
                p.setColor(0xFF5CCB5F);
                c.drawCircle(0f, 0f, r * 0.82f, p);
                p.setColor(0xFFDFF7B8);
                c.drawCircle(0f, 0f, r * 0.30f, p);
                p.setColor(0xFF1F2418);
                for (int s = 0; s < 8; s++) {
                    double a = s * Math.PI / 4.0;
                    c.drawCircle((float) Math.cos(a) * r * 0.46f, (float) Math.sin(a) * r * 0.46f, r * 0.065f, p);
                }
                break;
            }
            case KIND_LEMON: {
                ovalRect.set(-r * 1.12f, -r * 0.84f, r * 1.12f, r * 0.84f);
                p.setColor(0xFFF6D32D);
                c.drawOval(ovalRect, p);
                ovalRect.set(-r * 0.88f, -r * 0.64f, r * 0.88f, r * 0.64f);
                p.setColor(0xFFFFF49C);
                c.drawOval(ovalRect, p);
                // Little green leaf on top
                p.setColor(0xFF4CAF50);
                ovalRect.set(-r * 0.12f, -r * 1.15f, r * 0.45f, -r * 0.68f);
                c.drawOval(ovalRect, p);
                break;
            }
            default: { // KIND_STRAWBERRY
                scratchPath.reset();
                scratchPath.moveTo(0f, r * 1.05f);
                scratchPath.quadTo(-r * 1.05f, r * 0.1f, -r * 0.72f, -r * 0.62f);
                scratchPath.quadTo(0f, -r * 0.95f, r * 0.72f, -r * 0.62f);
                scratchPath.quadTo(r * 1.05f, r * 0.1f, 0f, r * 1.05f);
                scratchPath.close();
                p.setColor(0xFFE82C4C);
                c.drawPath(scratchPath, p);
                // Golden seeds
                p.setColor(0xFFFFE082);
                c.drawCircle(-r * 0.32f, -r * 0.15f, r * 0.07f, p);
                c.drawCircle(r * 0.32f, -r * 0.15f, r * 0.07f, p);
                c.drawCircle(0f, r * 0.15f, r * 0.07f, p);
                c.drawCircle(-r * 0.22f, r * 0.42f, r * 0.07f, p);
                c.drawCircle(r * 0.22f, r * 0.42f, r * 0.07f, p);
                // Green calyx leaves
                p.setColor(0xFF4EC95E);
                c.drawCircle(-r * 0.30f, -r * 0.72f, r * 0.24f, p);
                c.drawCircle(0f, -r * 0.78f, r * 0.26f, p);
                c.drawCircle(r * 0.30f, -r * 0.72f, r * 0.24f, p);
                break;
            }
        }

        // Crisp glossy specular highlight
        p.setColor(Color.argb(125, 255, 255, 255));
        c.drawCircle(-r * 0.32f, -r * 0.32f, r * 0.22f, p);
        c.restore();
    }

    private void drawFruitHalf(Canvas c, float cx, float cy, float r, int kind, float rotDeg, int side, int alpha) {
        c.save();
        c.translate(cx, cy);
        c.rotate(rotDeg);
        float sweepStart = side < 0 ? 180f : 0f;
        int juice = JUICE_COLORS[kind];
        int rind = kind == KIND_WATERMELON ? 0xFF1F7A3E
                : kind == KIND_KIWI ? 0xFF8C5E35
                : GameVfx.shade(juice, 0.72f);

        ovalRect.set(-r, -r, r, r);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb(alpha, Color.red(rind), Color.green(rind), Color.blue(rind)));
        c.drawArc(ovalRect, sweepStart, 180f, true, p);

        float ir = r * 0.76f;
        ovalRect.set(-ir, -ir, ir, ir);
        p.setColor(Color.argb(alpha, Color.red(juice), Color.green(juice), Color.blue(juice)));
        c.drawArc(ovalRect, sweepStart, 180f, true, p);

        // Fresh bright cut edge line
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(1.4f));
        p.setColor(Color.argb(alpha, 255, 250, 235));
        c.drawLine(-r, 0f, r, 0f, p);
        p.setStyle(Paint.Style.FILL);
        c.restore();
    }

    private void drawBomb(Canvas c, float cx, float cy, float r, float rotDeg) {
        c.save();
        c.translate(cx, cy);
        c.rotate(rotDeg * 0.35f);

        // Pulsing red danger halo
        float pulse = 0.5f + 0.5f * (float) Math.sin(now() * 0.014);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int) (55 + 60 * pulse), 255, 65, 75));
        c.drawCircle(0f, 0f, r * (1.22f + 0.10f * pulse), p);

        // Cast-iron bomb sphere
        p.setColor(0xFF1F232B);
        c.drawCircle(0f, 0f, r, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(1.6f));
        p.setColor(0xFFFF525C);
        c.drawCircle(0f, 0f, r, p);

        // Metallic sheen
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb(85, 255, 255, 255));
        c.drawCircle(-r * 0.32f, -r * 0.32f, r * 0.24f, p);

        // Red X warning emblem
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(2.4f));
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(0xFFFF525C);
        float xr = r * 0.34f;
        c.drawLine(-xr, -xr, xr, xr, p);
        c.drawLine(xr, -xr, -xr, xr, p);

        // Fuse collar + burning fuse spark at top
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF7B8596);
        ovalRect.set(-r * 0.25f, -r * 1.18f, r * 0.25f, -r * 0.85f);
        c.drawRoundRect(ovalRect, dp(2f), dp(2f), p);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(2f));
        p.setColor(0xFFD7B58C);
        c.drawLine(0f, -r * 1.15f, r * 0.35f, -r * 1.50f, p);

        // Live flickering orange-yellow spark
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFF9100);
        c.drawCircle(r * 0.35f, -r * 1.50f, r * (0.24f + 0.10f * pulse), p);
        p.setColor(0xFFFFFFB2);
        c.drawCircle(r * 0.35f, -r * 1.50f, r * 0.13f, p);

        c.restore();
    }

    private static float pointToSegmentDist(float px, float py, float x1, float y1, float x2, float y2) {
        float dx = x2 - x1, dy = y2 - y1;
        float len2 = dx * dx + dy * dy;
        if (len2 < 0.001f) return (float) Math.hypot(px - x1, py - y1);
        float t = Math.max(0f, Math.min(1f, ((px - x1) * dx + (py - y1) * dy) / len2));
        return (float) Math.hypot(px - (x1 + t * dx), py - (y1 + t * dy));
    }
}
