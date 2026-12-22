package com.example.wearboardgames;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import java.util.Random;

/**
 * Stroop color-word speed challenge ("颜色反应").
 * Tap the button matching the INK COLOR (not the word meaning) before the timer runs out.
 */
public final class StroopView extends BaseGameView {
    private static final int MODE = GameModes.STROOP_COLOR;
    private static final String[] NAMES = {"红", "蓝", "绿", "黄"};
    private static final int[] COLORS = {
            0xFFFF6B7A, // Red
            0xFF5EC2FF, // Blue
            0xFF68DB9F, // Green
            0xFFFFD54F, // Yellow
    };

    private final Random rng = new Random();
    private final RectF[] btnRects = {new RectF(), new RectF(), new RectF(), new RectF()};
    private final RectF timerArc = new RectF();

    private int wordIdx;
    private int inkIdx;
    private int score;
    private long roundStartAt;
    private long roundLimitMs;
    private boolean running;
    private boolean over;

    public StroopView(Context context) {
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
        roundStartAt = now();
    }

    @Override
    protected void resetGame() {
        score = 0;
        running = false;
        over = false;
        nextPrompt();
    }

    private void nextPrompt() {
        wordIdx = rng.nextInt(4);
        inkIdx = rng.nextInt(4);
        if (rng.nextFloat() < 0.78f && inkIdx == wordIdx) {
            inkIdx = (inkIdx + 1 + rng.nextInt(3)) % 4;
        }
        roundLimitMs = Math.max(1350L, 3200L - score * 85L);
        roundStartAt = now();
    }

    @Override
    protected void onGameTap(float x, float y) {
        if (over) return;
        for (int i = 0; i < 4; i++) {
            if (btnRects[i].contains(x, y)) {
                if (!running) running = true;
                if (i == inkIdx) {
                    score++;
                    showScorePopup("✓ +1");
                    haptic(HapticFeedbackConstants.CONFIRM);
                    sound(SoundManager.SCORE);
                    nextPrompt();
                } else {
                    over = true;
                    running = false;
                    finishRound(score >= 12 ? 1 : -1, "选错颜色", "连续答对 " + score + " 题", score);
                }
                invalidate();
                return;
            }
        }
    }

    @Override
    protected void drawGame(Canvas c) {
        if (running && !over && !isFocusPaused()) {
            if (now() - roundStartAt >= roundLimitMs) {
                over = true;
                running = false;
                finishRound(score >= 12 ? 1 : -1, "时间到", "连续答对 " + score + " 题", score);
            }
        }

        drawHeader(c, "颜色反应", over ? "最终连对 " + score : "点选文字的真实颜色 · 连对 " + score);
        RectF b = gamePanel(roundScreen ? 0.12f : 0.08f);
        panel(c, b);

        float cx = b.centerX();
        float promptCy = b.top + b.height() * 0.30f;
        float ringR = Math.min(b.width() * 0.21f, b.height() * 0.22f);

        // Countdown ring around prompt word
        timerArc.set(cx - ringR, promptCy - ringR, cx + ringR, promptCy + ringR);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(4f));
        p.setColor(themeSurfaceHigh());
        c.drawCircle(cx, promptCy, ringR, p);

        float frac = running && !over ? clamp(1f - (now() - roundStartAt) / (float) roundLimitMs, 0f, 1f) : 1f;
        p.setColor(frac > 0.3f ? themePrimary() : BAD);
        p.setStrokeCap(Paint.Cap.ROUND);
        c.drawArc(timerArc, -90f, 360f * frac, false, p);

        // Prompt character rendered in ink color
        p.setStyle(Paint.Style.FILL);
        text(c, NAMES[wordIdx], cx, promptCy + ringR * 0.34f, ringR * 0.96f, COLORS[inkIdx], true, Paint.Align.CENTER);

        // 2x2 color option buttons at bottom half
        float pad = dp(8f);
        float gridTop = b.top + b.height() * 0.54f;
        float gridH = b.bottom - gridTop - pad;
        float gridW = b.width() - pad * 2f;
        float gap = dp(6f);
        float bw = (gridW - gap) / 2f;
        float bh = (gridH - gap) / 2f;

        for (int i = 0; i < 4; i++) {
            int col = i % 2;
            int row = i / 2;
            float l = b.left + pad + col * (bw + gap);
            float t = gridTop + row * (bh + gap);
            btnRects[i].set(l, t, l + bw, t + bh);
            p.setColor(COLORS[i]);
            c.drawRoundRect(btnRects[i], dp(12f), dp(12f), p);
            text(c, NAMES[i], btnRects[i].centerX(), btnRects[i].centerY() + bh * 0.16f,
                    bh * 0.44f, Color.rgb(18, 22, 28), true, Paint.Align.CENTER);
        }

        if (running && !over && !isFocusPaused()) {
            animateNext();
        }
    }
}
