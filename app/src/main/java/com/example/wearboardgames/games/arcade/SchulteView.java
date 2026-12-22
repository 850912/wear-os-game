package com.example.wearboardgames;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import java.util.Locale;
import java.util.Random;

/**
 * 4x4 Schulte visual attention & speed grid ("舒尔特方格").
 * Tap numbers 1 through 16 in ascending order as fast as possible.
 */
public final class SchulteView extends BaseGameView {
    private static final int MODE = GameModes.SCHULTE_GRID;
    private static final int N = 4;
    private static final int TOTAL = N * N;

    private final Random rng = new Random();
    private final int[] numbers = new int[TOTAL];
    private final RectF cellRect = new RectF();
    private final RectF boardRect = new RectF();

    private int nextTarget;
    private long startedAt;
    private long finishedMs;
    private int wrongIndex;
    private long wrongAt;
    private boolean over;

    public SchulteView(Context context) {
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
    protected boolean lowerMetricIsBetter() {
        return true;
    }

    @Override
    protected void resetGame() {
        for (int i = 0; i < TOTAL; i++) numbers[i] = i + 1;
        for (int i = TOTAL - 1; i > 0; i--) {
            int j = rng.nextInt(i + 1);
            int tmp = numbers[i];
            numbers[i] = numbers[j];
            numbers[j] = tmp;
        }
        nextTarget = 1;
        startedAt = 0L;
        finishedMs = 0L;
        wrongIndex = -1;
        wrongAt = 0L;
        over = false;
    }

    private RectF boardBounds() {
        RectF area = gamePanel(roundScreen ? 0.13f : 0.09f);
        float side = Math.min(area.width(), area.height());
        float l = area.centerX() - side / 2f;
        float t = area.centerY() - side / 2f;
        boardRect.set(l, t, l + side, t + side);
        return boardRect;
    }

    @Override
    protected void onGameTap(float x, float y) {
        if (over) return;
        RectF b = boardBounds();
        if (!b.contains(x, y)) return;
        float cell = b.width() / N;
        int gx = (int) ((x - b.left) / cell);
        int gy = (int) ((y - b.top) / cell);
        if (gx < 0 || gx >= N || gy < 0 || gy >= N) return;
        int idx = gy * N + gx;
        int value = numbers[idx];

        if (value == nextTarget) {
            if (startedAt == 0L) startedAt = now();
            nextTarget++;
            haptic(HapticFeedbackConstants.CLOCK_TICK);
            sound(SoundManager.CLICK);
            if (nextTarget > TOTAL) {
                finishedMs = Math.max(100L, now() - startedAt);
                over = true;
                String sec = String.format(Locale.US, "%.2f 秒", finishedMs / 1000f);
                finishRound(1, "挑战完成！", "用时 " + sec, (int) finishedMs);
            }
            invalidate();
        } else if (value > nextTarget) {
            wrongIndex = idx;
            wrongAt = now();
            haptic(HapticFeedbackConstants.REJECT);
            invalidate();
        }
    }

    @Override
    protected void drawGame(Canvas c) {
        long elapsedMs = over ? finishedMs : (startedAt == 0L ? 0L : now() - startedAt);
        String subtitle = over
                ? String.format(Locale.US, "用时 %.2f 秒", elapsedMs / 1000f)
                : String.format(Locale.US, "寻找 %d · %.1f 秒", nextTarget, elapsedMs / 1000f);
        drawHeader(c, "舒尔特方格", subtitle);

        RectF b = boardBounds();
        panel(c, b);

        float pad = dp(5f);
        float cell = (b.width() - pad * 2f) / N;
        float gap = Math.max(dp(2.5f), cell * 0.10f);
        float radius = Math.max(dp(6f), cell * 0.22f);
        long t = now();

        for (int i = 0; i < TOTAL; i++) {
            int gx = i % N;
            int gy = i / N;
            int val = numbers[i];
            float l = b.left + pad + gx * cell + gap * 0.5f;
            float top = b.top + pad + gy * cell + gap * 0.5f;
            cellRect.set(l, top, l + cell - gap, top + cell - gap);

            boolean cleared = val < nextTarget;
            boolean wrongFlash = (i == wrongIndex && t - wrongAt < 260L);
            p.setStyle(Paint.Style.FILL);
            if (wrongFlash) {
                p.setColor(BAD);
            } else if (cleared) {
                p.setColor(Color.argb(65, Color.red(GOOD), Color.green(GOOD), Color.blue(GOOD)));
            } else {
                p.setColor(themeSurfaceHigh());
            }
            c.drawRoundRect(cellRect, radius, radius, p);

            int textColor = cleared ? Color.argb(120, Color.red(GOOD), Color.green(GOOD), Color.blue(GOOD))
                    : (wrongFlash ? Color.WHITE : themeText());
            text(c, String.valueOf(val), cellRect.centerX(), cellRect.centerY() + cell * 0.15f,
                    cell * 0.42f, textColor, true, Paint.Align.CENTER);
        }

        if ((startedAt > 0L && !over) || (wrongAt > 0L && t - wrongAt < 280L)) {
            animateNext();
        }
    }
}
