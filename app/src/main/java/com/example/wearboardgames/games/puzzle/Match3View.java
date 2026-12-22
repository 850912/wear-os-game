package com.example.wearboardgames;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import java.util.Random;

/**
 * 6x6 Jewel Match-3 puzzle ("宝石三消").
 * Tap a gem and swipe in any of 4 directions (or tap an adjacent gem) to swap.
 * Matching 3+ gems triggers cascading gravity refills and combo score multipliers.
 */
public final class Match3View extends BaseGameView {
    private static final int MODE = GameModes.MATCH_3;
    private static final int N = 6;
    private static final int[] GEM_COLORS = {
            Color.TRANSPARENT,
            0xFF5EC2FF, // Sapphire
            0xFF68DB9F, // Emerald
            0xFFFFD54F, // Topaz
            0xFFFF7A8A, // Ruby
            0xFFC9A6FF, // Amethyst
    };

    private final Random rng = new Random();
    private final int[][] grid = new int[N][N];
    private final boolean[][] matched = new boolean[N][N];
    private final RectF boardRect = new RectF();
    private final RectF cellRect = new RectF();

    private int selX = -1, selY = -1;
    private int dragStartX = -1, dragStartY = -1;
    private int score;
    private int movesLeft;
    private boolean over;

    public Match3View(Context context) {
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
    protected void resetGame() {
        score = 0;
        movesLeft = 25;
        selX = selY = -1;
        dragStartX = dragStartY = -1;
        over = false;
        fillInitialBoard();
    }

    private void fillInitialBoard() {
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                int c;
                do {
                    c = 1 + rng.nextInt(5);
                } while ((x >= 2 && grid[y][x - 1] == c && grid[y][x - 2] == c)
                        || (y >= 2 && grid[y - 1][x] == c && grid[y - 2][x] == c));
                grid[y][x] = c;
            }
        }
    }

    private RectF boardBounds() {
        RectF area = gamePanel(roundScreen ? 0.15f : 0.09f);
        float side = Math.min(area.width(), area.height());
        boardRect.set(area.centerX() - side / 2f, area.centerY() - side / 2f,
                area.centerX() + side / 2f, area.centerY() + side / 2f);
        return boardRect;
    }

    private int findMatches() {
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) matched[y][x] = false;
        }
        // Horizontal runs
        for (int y = 0; y < N; y++) {
            int run = 1;
            for (int x = 1; x <= N; x++) {
                if (x < N && grid[y][x] != 0 && grid[y][x] == grid[y][x - 1]) {
                    run++;
                } else {
                    if (run >= 3) {
                        for (int k = 0; k < run; k++) matched[y][x - 1 - k] = true;
                    }
                    run = 1;
                }
            }
        }
        // Vertical runs
        for (int x = 0; x < N; x++) {
            int run = 1;
            for (int y = 1; y <= N; y++) {
                if (y < N && grid[y][x] != 0 && grid[y][x] == grid[y - 1][x]) {
                    run++;
                } else {
                    if (run >= 3) {
                        for (int k = 0; k < run; k++) matched[y - 1 - k][x] = true;
                    }
                    run = 1;
                }
            }
        }
        int count = 0;
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                if (matched[y][x]) count++;
            }
        }
        return count;
    }

    private void clearAndRefill() {
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                if (matched[y][x]) grid[y][x] = 0;
            }
        }
        for (int x = 0; x < N; x++) {
            int writeY = N - 1;
            for (int y = N - 1; y >= 0; y--) {
                if (grid[y][x] != 0) grid[writeY--][x] = grid[y][x];
            }
            while (writeY >= 0) {
                grid[writeY--][x] = 1 + rng.nextInt(5);
            }
        }
    }

    private void trySwap(int x1, int y1, int x2, int y2) {
        if (over || x1 < 0 || x1 >= N || y1 < 0 || y1 >= N || x2 < 0 || x2 >= N || y2 < 0 || y2 >= N) return;
        if (Math.abs(x1 - x2) + Math.abs(y1 - y2) != 1) return;

        int tmp = grid[y1][x1];
        grid[y1][x1] = grid[y2][x2];
        grid[y2][x2] = tmp;

        int totalCleared = 0;
        int combo = 0;
        int m = findMatches();
        if (m == 0) {
            // Revert swap
            grid[y2][x2] = grid[y1][x1];
            grid[y1][x1] = tmp;
            haptic(HapticFeedbackConstants.REJECT);
            selX = selY = -1;
            invalidate();
            return;
        }

        while (m > 0) {
            combo++;
            totalCleared += m;
            score += m * 10 * combo;
            clearAndRefill();
            m = findMatches();
        }
        movesLeft--;
        selX = selY = -1;
        showScorePopup(combo > 1 ? "COMBO ×" + combo + " +" + (totalCleared * 10) : "+" + (totalCleared * 10));
        haptic(combo > 1 ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.CLOCK_TICK);
        sound(combo > 1 ? SoundManager.CLEAR : SoundManager.SCORE);

        if (movesLeft <= 0) {
            over = true;
            finishRound(score >= 500 ? 1 : -1, "步数用尽", "总得分 " + score, score);
        }
        invalidate();
    }

    @Override
    protected void onGameTouchDown(float x, float y) {
        if (over) return;
        RectF b = boardBounds();
        if (!b.contains(x, y)) { dragStartX = dragStartY = -1; return; }
        float cell = b.width() / N;
        dragStartX = clampIdx((int) ((x - b.left) / cell));
        dragStartY = clampIdx((int) ((y - b.top) / cell));
    }

    @Override
    protected void onGameSwipe(float dx, float dy) {
        if (over || dragStartX < 0) return;
        int sx = dragStartX, sy = dragStartY;
        dragStartX = dragStartY = -1;
        if (Math.abs(dx) > Math.abs(dy)) {
            trySwap(sx, sy, sx + (dx > 0 ? 1 : -1), sy);
        } else {
            trySwap(sx, sy, sx, sy + (dy > 0 ? 1 : -1));
        }
    }

    @Override
    protected void onGameTap(float x, float y) {
        if (over) return;
        RectF b = boardBounds();
        if (!b.contains(x, y)) return;
        float cell = b.width() / N;
        int gx = clampIdx((int) ((x - b.left) / cell));
        int gy = clampIdx((int) ((y - b.top) / cell));
        if (selX < 0) {
            selX = gx;
            selY = gy;
            haptic(HapticFeedbackConstants.CLOCK_TICK);
        } else if (selX == gx && selY == gy) {
            selX = selY = -1;
        } else if (Math.abs(selX - gx) + Math.abs(selY - gy) == 1) {
            trySwap(selX, selY, gx, gy);
        } else {
            selX = gx;
            selY = gy;
            haptic(HapticFeedbackConstants.CLOCK_TICK);
        }
        invalidate();
    }

    private static int clampIdx(int v) {
        return Math.max(0, Math.min(N - 1, v));
    }

    @Override
    protected void drawGame(Canvas c) {
        drawHeader(c, "宝石三消", over ? "最终得分 " + score : "得分 " + score + " · 剩余 " + movesLeft + " 步");
        RectF b = boardBounds();
        panel(c, b);

        float pad = dp(4f);
        float cell = (b.width() - pad * 2f) / N;
        float gap = Math.max(dp(2f), cell * 0.12f);

        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                float l = b.left + pad + x * cell + gap * 0.5f;
                float t = b.top + pad + y * cell + gap * 0.5f;
                float s = cell - gap;
                cellRect.set(l, t, l + s, t + s);

                if (x == selX && y == selY) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(dp(2f));
                    p.setColor(Color.WHITE);
                    c.drawRoundRect(cellRect, dp(6f), dp(6f), p);
                }

                int v = grid[y][x];
                if (v == 0) continue;
                p.setStyle(Paint.Style.FILL);
                p.setColor(GEM_COLORS[v]);
                c.drawCircle(cellRect.centerX(), cellRect.centerY(), s * 0.41f, p);
                p.setColor(Color.argb(95, 255, 255, 255));
                c.drawCircle(cellRect.centerX() - s * 0.12f, cellRect.centerY() - s * 0.12f, s * 0.13f, p);
            }
        }
    }
}
