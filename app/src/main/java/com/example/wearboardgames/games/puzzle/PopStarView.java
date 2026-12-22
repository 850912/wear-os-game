package com.example.wearboardgames;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import java.util.Random;

/**
 * 6x6 jewel-tone PopStar / SameGame cluster puzzle ("同色消除").
 * Tap any connected cluster of 2+ matching tiles to pop them (n*n*5 points).
 * Remaining tiles fall under gravity and empty columns collapse leftward.
 */
public final class PopStarView extends BaseGameView {
    private static final int MODE = GameModes.POP_STAR;
    private static final int N = 6;
    private static final int[] TILE_COLORS = {
            Color.TRANSPARENT,
            0xFF5EC2FF, // Sky Blue
            0xFF68DB9F, // Mint Emerald
            0xFFFFD54F, // Amber Gold
            0xFFFF7A8A, // Coral Rose
            0xFFC9A6FF, // Soft Violet
    };

    private final Random rng = new Random();
    private final int[][] grid = new int[N][N];
    private final boolean[][] visited = new boolean[N][N];
    private final int[] qx = new int[N * N];
    private final int[] qy = new int[N * N];
    private final RectF cellRect = new RectF();
    private final RectF boardRect = new RectF();

    private int score;
    private int stage;
    private boolean over;

    public PopStarView(Context context) {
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
        stage = 1;
        score = 0;
        over = false;
        fillBoard();
    }

    private void fillBoard() {
        int paletteCount = Math.min(5, 4 + (stage >= 3 ? 1 : 0));
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                grid[y][x] = 1 + rng.nextInt(paletteCount);
            }
        }
    }

    private int collectCluster(int sx, int sy) {
        int color = grid[sy][sx];
        if (color == 0) return 0;
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) visited[y][x] = false;
        }
        int head = 0, tail = 0;
        qx[tail] = sx;
        qy[tail++] = sy;
        visited[sy][sx] = true;
        while (head < tail) {
            int cx = qx[head];
            int cy = qy[head++];
            int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            for (int[] d : dirs) {
                int nx = cx + d[0];
                int ny = cy + d[1];
                if (nx >= 0 && nx < N && ny >= 0 && ny < N && !visited[ny][nx] && grid[ny][nx] == color) {
                    visited[ny][nx] = true;
                    qx[tail] = nx;
                    qy[tail++] = ny;
                }
            }
        }
        return tail;
    }

    private void collapseBoard() {
        // Gravity down each column
        for (int x = 0; x < N; x++) {
            int writeY = N - 1;
            for (int y = N - 1; y >= 0; y--) {
                if (grid[y][x] != 0) {
                    grid[writeY--][x] = grid[y][x];
                }
            }
            while (writeY >= 0) {
                grid[writeY--][x] = 0;
            }
        }
        // Shift non-empty columns left
        int writeX = 0;
        for (int x = 0; x < N; x++) {
            boolean nonEmpty = false;
            for (int y = 0; y < N; y++) {
                if (grid[y][x] != 0) { nonEmpty = true; break; }
            }
            if (nonEmpty) {
                if (writeX != x) {
                    for (int y = 0; y < N; y++) {
                        grid[y][writeX] = grid[y][x];
                        grid[y][x] = 0;
                    }
                }
                writeX++;
            }
        }
    }

    private boolean hasAnyMove() {
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                int c = grid[y][x];
                if (c == 0) continue;
                if (x + 1 < N && grid[y][x + 1] == c) return true;
                if (y + 1 < N && grid[y + 1][x] == c) return true;
            }
        }
        return false;
    }

    private int remainingTiles() {
        int count = 0;
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                if (grid[y][x] != 0) count++;
            }
        }
        return count;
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

        int count = collectCluster(gx, gy);
        if (count < 2) {
            haptic(HapticFeedbackConstants.CLOCK_TICK);
            return;
        }
        for (int i = 0; i < count; i++) {
            grid[qy[i]][qx[i]] = 0;
        }
        collapseBoard();
        int gain = count * count * 5;
        score += gain;
        showScorePopup("+" + gain);
        haptic(count >= 5 ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.CLOCK_TICK);
        sound(count >= 5 ? SoundManager.CLEAR : SoundManager.SCORE);

        if (!hasAnyMove()) {
            int rem = remainingTiles();
            int bonus = Math.max(0, (8 - rem) * 20);
            score += bonus;
            if (rem <= 4) {
                stage++;
                showScorePopup("清盘奖励 +" + bonus);
                sound(SoundManager.CLEAR);
                fillBoard();
            } else {
                over = true;
                finishRound(score >= 300 ? 1 : -1, "无可消除方块", "第 " + stage + " 关 · 得分 " + score, score);
            }
        }
        invalidate();
    }

    @Override
    protected void drawGame(Canvas c) {
        drawHeader(c, "同色消除", over ? "最终得分 " + score : "第 " + stage + " 关 · 得分 " + score);
        RectF b = boardBounds();
        panel(c, b);

        float pad = dp(4f);
        float inner = b.width() - pad * 2f;
        float cell = inner / N;
        float gap = Math.max(dp(2f), cell * 0.10f);
        float radius = Math.max(dp(4f), cell * 0.22f);

        p.setStyle(Paint.Style.FILL);
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                int v = grid[y][x];
                if (v == 0) continue;
                float l = b.left + pad + x * cell + gap * 0.5f;
                float t = b.top + pad + y * cell + gap * 0.5f;
                cellRect.set(l, t, l + cell - gap, t + cell - gap);
                p.setColor(TILE_COLORS[v]);
                c.drawRoundRect(cellRect, radius, radius, p);
                if (richEffectsEnabled()) {
                    p.setColor(Color.argb(60, 255, 255, 255));
                    c.drawCircle(cellRect.left + cellRect.width() * 0.30f,
                            cellRect.top + cellRect.height() * 0.30f, cell * 0.10f, p);
                }
            }
        }
    }
}
