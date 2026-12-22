package com.example.wearboardgames;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;

/**
 * 360-degree circular watch-native breakout ("表盘破砖").
 * Rotate the digital crown or drag around the bezel to steer the curved arc paddle,
 * keeping the glowing plasma ball inside the dial while shattering concentric core blocks.
 */
public final class DialDefendView extends BaseGameView {
    private static final int MODE = GameModes.DIAL_DEFEND;
    private static final int BLOCK_COUNT = 8;

    private final boolean[] blockAlive = new boolean[BLOCK_COUNT];
    private final RectF arenaArc = new RectF();
    private final RectF blockArc = new RectF();

    private float paddleDeg;
    private float paddleSpanDeg;
    private float ballX, ballY; // normalized to arena radius (-1..1)
    private float vx, vy;
    private int score;
    private int wave;
    private int lives;
    private boolean launched;
    private boolean over;
    private long lastTick;

    public DialDefendView(Context context) {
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
        return launched && !over;
    }

    @Override
    protected void onGameResume() {
        lastTick = now();
    }

    @Override
    protected void resetGame() {
        paddleDeg = 90f;
        paddleSpanDeg = 64f;
        score = 0;
        wave = 1;
        lives = 3;
        over = false;
        spawnWave();
        resetBall();
        lastTick = now();
    }

    private void spawnWave() {
        for (int i = 0; i < BLOCK_COUNT; i++) {
            blockAlive[i] = true;
        }
        paddleSpanDeg = Math.max(46f, 66f - (wave - 1) * 4f);
    }

    private void resetBall() {
        launched = false;
        double rad = Math.toRadians(paddleDeg);
        ballX = (float) Math.cos(rad) * 0.72f;
        ballY = (float) Math.sin(rad) * 0.72f;
        vx = 0f;
        vy = 0f;
    }

    private void launchBall() {
        if (over || launched) return;
        launched = true;
        float speed = Math.min(1.45f, 0.92f + (wave - 1) * 0.12f);
        double rad = Math.toRadians(paddleDeg + 165f);
        vx = (float) Math.cos(rad) * speed;
        vy = (float) Math.sin(rad) * speed;
        lastTick = now();
        haptic(HapticFeedbackConstants.CLOCK_TICK);
        sound(SoundManager.CLICK);
    }

    private void aimAtTouch(float x, float y) {
        if (over) return;
        float cx = getWidth() / 2f;
        float cy = (gameTop() + gameBottom()) / 2f;
        float deg = (float) Math.toDegrees(Math.atan2(y - cy, x - cx));
        paddleDeg = normDeg(deg);
        if (!launched) {
            double rad = Math.toRadians(paddleDeg);
            ballX = (float) Math.cos(rad) * 0.72f;
            ballY = (float) Math.sin(rad) * 0.72f;
        }
        invalidate();
    }

    @Override
    protected void onGameTouchDown(float x, float y) {
        aimAtTouch(x, y);
    }

    @Override
    protected void onGameTouchMove(float x, float y) {
        aimAtTouch(x, y);
    }

    @Override
    protected void onGameTap(float x, float y) {
        if (!launched && !over) {
            launchBall();
            invalidate();
        } else {
            aimAtTouch(x, y);
        }
    }

    @Override
    protected boolean onGameRotary(float delta) {
        if (Math.abs(delta) < 0.05f || over) return false;
        paddleDeg = normDeg(paddleDeg + delta * 18f);
        if (!launched) {
            double rad = Math.toRadians(paddleDeg);
            ballX = (float) Math.cos(rad) * 0.72f;
            ballY = (float) Math.sin(rad) * 0.72f;
        }
        invalidate();
        return true;
    }

    private void update() {
        if (!launched || over || isFocusPaused()) return;
        long t = now();
        float dt = Math.min(0.035f, Math.max(0f, (t - lastTick) / 1000f));
        lastTick = t;

        ballX += vx * dt;
        ballY += vy * dt;

        float dist = (float) Math.hypot(ballX, ballY);
        float ballDeg = normDeg((float) Math.toDegrees(Math.atan2(ballY, ballX)));

        // Core block ring collision (radius 0.24..0.42)
        if (dist >= 0.20f && dist <= 0.44f) {
            int idx = ((int) (ballDeg / (360f / BLOCK_COUNT))) % BLOCK_COUNT;
            if (blockAlive[idx]) {
                blockAlive[idx] = false;
                score += 10 * wave;
                showScorePopup("+" + (10 * wave));
                haptic(HapticFeedbackConstants.CONFIRM);
                sound(SoundManager.SCORE);
                // Reflect radially outward from center
                float nx = dist > 0.001f ? ballX / dist : 1f;
                float ny = dist > 0.001f ? ballY / dist : 0f;
                float dot = vx * nx + vy * ny;
                if (dot < 0f) {
                    vx -= 2f * dot * nx;
                    vy -= 2f * dot * ny;
                } else {
                    vx = -vx;
                    vy = -vy;
                }
                // Check if wave cleared
                boolean anyAlive = false;
                for (boolean b : blockAlive) {
                    if (b) { anyAlive = true; break; }
                }
                if (!anyAlive) {
                    wave++;
                    score += 50;
                    showScorePopup("WAVE " + wave + " +50");
                    sound(SoundManager.CLEAR);
                    spawnWave();
                }
            }
        }

        // Outer ring paddle bounce (radius ~0.86)
        if (dist >= 0.85f) {
            float diff = degDistance(ballDeg, paddleDeg);
            if (diff <= paddleSpanDeg * 0.54f) {
                // Bounce inward with angle steering based on where it hit the paddle
                float speed = Math.min(1.65f, (float) Math.hypot(vx, vy) * 1.015f);
                float signedOffset = signedDegDiff(ballDeg, paddleDeg) / (paddleSpanDeg * 0.5f);
                float inwardRad = (float) Math.toRadians(ballDeg + 180f - signedOffset * 38f);
                vx = (float) Math.cos(inwardRad) * speed;
                vy = (float) Math.sin(inwardRad) * speed;
                float pull = 0.83f / dist;
                ballX *= pull;
                ballY *= pull;
                haptic(HapticFeedbackConstants.CLOCK_TICK);
                sound(SoundManager.CLICK);
            } else if (dist >= 1.04f) {
                lives--;
                haptic(HapticFeedbackConstants.REJECT);
                if (lives <= 0) {
                    over = true;
                    launched = false;
                    finishRound(score >= 80 ? 1 : -1, "护盾耗尽", "得分 " + score + " · 第 " + wave + " 波", score);
                } else {
                    resetBall();
                }
            }
        }
    }

    @Override
    protected void drawGame(Canvas c) {
        update();
        drawHeader(c, "表盘破砖", over ? "最终得分 " + score : "第 " + wave + " 波 · 得分 " + score + " · ♥" + lives);

        float top = gameTop();
        float bottom = gameBottom();
        float cx = getWidth() / 2f;
        float cy = (top + bottom) / 2f;
        float arenaR = Math.min(getWidth() * 0.40f, (bottom - top) * 0.46f);

        // Outer circular arena track
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(2f));
        p.setColor(themeSurfaceHigh());
        c.drawCircle(cx, cy, arenaR * 0.90f, p);

        // Concentric core blocks
        float blockR = arenaR * 0.33f;
        blockArc.set(cx - blockR, cy - blockR, cx + blockR, cy + blockR);
        p.setStrokeWidth(dp(11f));
        p.setStrokeCap(Paint.Cap.BUTT);
        float segSpan = 360f / BLOCK_COUNT;
        for (int i = 0; i < BLOCK_COUNT; i++) {
            if (!blockAlive[i]) continue;
            p.setColor(i % 2 == 0 ? themeSecondary() : GOOD);
            c.drawArc(blockArc, i * segSpan + 4f, segSpan - 8f, false, p);
        }

        // Curved arc paddle
        float paddleR = arenaR * 0.90f;
        arenaArc.set(cx - paddleR, cy - paddleR, cx + paddleR, cy + paddleR);
        p.setStrokeWidth(dp(8.5f));
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(themePrimary());
        c.drawArc(arenaArc, paddleDeg - paddleSpanDeg / 2f, paddleSpanDeg, false, p);

        // Plasma ball
        float bx = cx + ballX * arenaR;
        float by = cy + ballY * arenaR;
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb(90, 255, 255, 255));
        c.drawCircle(bx, by, dp(8.5f), p);
        p.setColor(Color.WHITE);
        c.drawCircle(bx, by, dp(4.8f), p);

        if (!launched && !over) {
            text(c, "轻点发射", cx, cy + dp(4), s() * 0.028f, themeMuted(), true, Paint.Align.CENTER);
        }

        if (launched && !over && !isFocusPaused()) {
            animateNext();
        }
    }

    private static float normDeg(float deg) {
        float r = deg % 360f;
        return r < 0f ? r + 360f : r;
    }

    private static float degDistance(float a, float b) {
        float d = Math.abs(normDeg(a) - normDeg(b));
        return Math.min(d, 360f - d);
    }

    private static float signedDegDiff(float a, float b) {
        float d = normDeg(a) - normDeg(b);
        if (d > 180f) d -= 360f;
        if (d < -180f) d += 360f;
        return d;
    }
}
