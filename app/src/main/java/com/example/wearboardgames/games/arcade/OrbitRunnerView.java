package com.example.wearboardgames;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import java.util.Random;

/**
 * Circular-display native dual-orbit arcade runner.
 * Tap anywhere (or turn the crown) to hop between inner and outer glowing orbits,
 * dodging crimson barriers while collecting golden starlight orbs.
 */
public final class OrbitRunnerView extends BaseGameView {
    private static final int MODE = GameModes.ORBIT_RUNNER;
    private static final int MAX_OBSTACLES = 5;
    private static final int TRAIL_LEN = 7;

    private final Random rng = new Random();
    private final float[] obsAngle = new float[MAX_OBSTACLES];
    private final int[] obsRing = new int[MAX_OBSTACLES];
    private final boolean[] obsActive = new boolean[MAX_OBSTACLES];
    private final float[] trailAngle = new float[TRAIL_LEN];
    private final float[] trailRadiusFrac = new float[TRAIL_LEN];
    private final RectF ringBounds = new RectF();

    private float playerAngle;
    private int targetRing; // 0 = inner, 1 = outer
    private float currentRingPos; // smoothly interpolated 0f..1f
    private float starAngle;
    private int starRing;
    private int score;
    private int combo;
    private float speedRad;
    private boolean running;
    private boolean over;
    private long lastTick;
    private float trailTimer;
    private int trailHead;

    public OrbitRunnerView(Context context) {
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
        playerAngle = -((float) Math.PI / 2f);
        targetRing = 1;
        currentRingPos = 1f;
        score = 0;
        combo = 0;
        speedRad = 1.65f;
        running = false;
        over = false;
        trailTimer = 0f;
        trailHead = 0;
        for (int i = 0; i < TRAIL_LEN; i++) {
            trailAngle[i] = playerAngle;
            trailRadiusFrac[i] = 1f;
        }
        for (int i = 0; i < MAX_OBSTACLES; i++) {
            obsActive[i] = false;
        }
        spawnInitialField();
        lastTick = now();
    }

    private void spawnInitialField() {
        for (int i = 0; i < 3; i++) {
            obsActive[i] = true;
            obsAngle[i] = normalizeAngle(playerAngle + 1.55f + i * 1.95f);
            obsRing[i] = i % 2;
        }
        respawnStar();
    }

    private void respawnStar() {
        starRing = rng.nextInt(2);
        for (int attempt = 0; attempt < 12; attempt++) {
            float candidate = normalizeAngle(playerAngle + 1.2f + rng.nextFloat() * 4.2f);
            boolean clear = true;
            for (int i = 0; i < MAX_OBSTACLES; i++) {
                if (obsActive[i] && obsRing[i] == starRing && angleDistance(candidate, obsAngle[i]) < 0.48f) {
                    clear = false;
                    break;
                }
            }
            if (clear) {
                starAngle = candidate;
                return;
            }
        }
        starAngle = normalizeAngle(playerAngle + (float) Math.PI);
    }

    private void toggleRing() {
        if (over) return;
        if (!running) {
            running = true;
            lastTick = now();
        }
        targetRing = 1 - targetRing;
        haptic(HapticFeedbackConstants.CLOCK_TICK);
        sound(SoundManager.CLICK);
        invalidate();
    }

    @Override
    protected void onGameTap(float x, float y) {
        toggleRing();
    }

    @Override
    protected boolean onGameRotary(float delta) {
        if (Math.abs(delta) < 0.1f || over) return false;
        if (!running) {
            running = true;
            lastTick = now();
        }
        int next = delta > 0 ? 1 : 0;
        if (next != targetRing) {
            targetRing = next;
            haptic(HapticFeedbackConstants.CLOCK_TICK);
            invalidate();
        }
        return true;
    }

    private void update() {
        if (!running || over || isFocusPaused()) return;
        long t = now();
        float dt = Math.min(0.04f, Math.max(0f, (t - lastTick) / 1000f));
        lastTick = t;

        playerAngle = normalizeAngle(playerAngle + speedRad * dt);
        float diff = targetRing - currentRingPos;
        currentRingPos += diff * Math.min(1f, dt * 16f);

        trailTimer += dt;
        if (trailTimer >= 0.025f) {
            trailTimer = 0f;
            trailHead = (trailHead + 1) % TRAIL_LEN;
            trailAngle[trailHead] = playerAngle;
            trailRadiusFrac[trailHead] = currentRingPos;
        }

        // Check star collection
        if (Math.abs(currentRingPos - starRing) < 0.45f && angleDistance(playerAngle, starAngle) < 0.24f) {
            combo++;
            int gain = 10 + Math.min(20, (combo - 1) * 5);
            score += gain;
            speedRad = Math.min(3.35f, 1.65f + score * 0.0045f);
            showScorePopup("+" + gain);
            haptic(HapticFeedbackConstants.CONFIRM);
            sound(SoundManager.SCORE);
            respawnStar();
            // Unlock 4th and 5th obstacle as score rises
            if (score >= 40 && !obsActive[3]) {
                obsActive[3] = true;
                obsAngle[3] = normalizeAngle(playerAngle + (float) Math.PI);
                obsRing[3] = 1 - targetRing;
            } else if (score >= 110 && !obsActive[4]) {
                obsActive[4] = true;
                obsAngle[4] = normalizeAngle(playerAngle + 2.6f);
                obsRing[4] = targetRing;
            }
        }

        // Gently drift obstacles counter-clockwise and check collision
        float obsSpeed = 0.28f + Math.min(0.55f, score * 0.002f);
        for (int i = 0; i < MAX_OBSTACLES; i++) {
            if (!obsActive[i]) continue;
            obsAngle[i] = normalizeAngle(obsAngle[i] - obsSpeed * dt);
            if (Math.abs(currentRingPos - obsRing[i]) < 0.36f && angleDistance(playerAngle, obsAngle[i]) < 0.16f) {
                over = true;
                running = false;
                finishRound(score >= 50 ? 1 : -1, "轨道碰撞", "得分 " + score + " · 连击 " + combo, score);
                return;
            }
        }
    }

    @Override
    protected void drawGame(Canvas c) {
        update();
        drawHeader(c, "星环跃迁", over ? "本局得分 " + score : "得分 " + score + (combo > 1 ? " · 连击 x" + combo : ""));

        float top = gameTop();
        float bottom = gameBottom();
        float cx = getWidth() / 2f;
        float cy = (top + bottom) / 2f;
        float maxR = Math.min(getWidth() * 0.39f, (bottom - top) * 0.45f);
        float outerR = maxR;
        float innerR = maxR * 0.62f;

        // Ambient core disk
        p.setStyle(Paint.Style.FILL);
        p.setColor(themeSurface());
        c.drawCircle(cx, cy, innerR * 0.62f, p);

        // Inner & outer orbital tracks
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(2.5f));
        p.setColor(Color.argb(targetRing == 1 ? 150 : 65, Color.red(themePrimary()), Color.green(themePrimary()), Color.blue(themePrimary())));
        c.drawCircle(cx, cy, outerR, p);
        p.setColor(Color.argb(targetRing == 0 ? 150 : 65, Color.red(themeSecondary()), Color.green(themeSecondary()), Color.blue(themeSecondary())));
        c.drawCircle(cx, cy, innerR, p);

        // Draw golden starlight orb
        float sr = starRing == 1 ? outerR : innerR;
        float sx = cx + (float) Math.cos(starAngle) * sr;
        float sy = cy + (float) Math.sin(starAngle) * sr;
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb(72, 255, 213, 79));
        c.drawCircle(sx, sy, dp(10.5f), p);
        p.setColor(0xFFFFD54F);
        c.drawCircle(sx, sy, dp(5.8f), p);

        // Draw crimson arc obstacles
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(dp(7f));
        p.setColor(BAD);
        for (int i = 0; i < MAX_OBSTACLES; i++) {
            if (!obsActive[i]) continue;
            float r = obsRing[i] == 1 ? outerR : innerR;
            ringBounds.set(cx - r, cy - r, cx + r, cy + r);
            float deg = (float) Math.toDegrees(obsAngle[i]);
            c.drawArc(ringBounds, deg - 9f, 18f, false, p);
        }

        // Draw comet trail
        p.setStyle(Paint.Style.FILL);
        int pr = Color.red(themePrimary());
        int pg = Color.green(themePrimary());
        int pb = Color.blue(themePrimary());
        for (int i = 0; i < TRAIL_LEN; i++) {
            int idx = (trailHead - i + TRAIL_LEN) % TRAIL_LEN;
            float frac = 1f - (i / (float) TRAIL_LEN);
            float r = innerR + (outerR - innerR) * trailRadiusFrac[idx];
            float tx = cx + (float) Math.cos(trailAngle[idx]) * r;
            float ty = cy + (float) Math.sin(trailAngle[idx]) * r;
            p.setColor(Color.argb((int) (130 * frac * frac), pr, pg, pb));
            c.drawCircle(tx, ty, dp(2.2f + 4.2f * frac), p);
        }

        // Draw player comet
        float playerR = innerR + (outerR - innerR) * currentRingPos;
        float px = cx + (float) Math.cos(playerAngle) * playerR;
        float py = cy + (float) Math.sin(playerAngle) * playerR;
        p.setColor(Color.argb(90, pr, pg, pb));
        c.drawCircle(px, py, dp(11f), p);
        p.setColor(themePrimary());
        c.drawCircle(px, py, dp(6.8f), p);
        p.setColor(Color.WHITE);
        c.drawCircle(px, py, dp(2.8f), p);

        // Center HUD score / hint
        if (!running && !over) {
            text(c, "轻点切轨", cx, cy + dp(4), s() * 0.032f, themeText(), true, Paint.Align.CENTER);
        } else {
            text(c, String.valueOf(score), cx, cy + s() * 0.022f, s() * 0.068f, themeText(), true, Paint.Align.CENTER);
        }

        if (running && !over && !isFocusPaused()) {
            animateNext();
        }
    }

    private static float normalizeAngle(float a) {
        float twoPi = (float) (Math.PI * 2.0);
        float res = a % twoPi;
        return res < 0f ? res + twoPi : res;
    }

    private static float angleDistance(float a, float b) {
        float d = Math.abs(normalizeAngle(a) - normalizeAngle(b));
        float twoPi = (float) (Math.PI * 2.0);
        return Math.min(d, twoPi - d);
    }
}
