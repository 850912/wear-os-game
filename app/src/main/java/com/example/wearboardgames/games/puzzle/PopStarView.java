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
 * 6x6 jewel-tone PopStar / SameGame cluster puzzle ("同色消除").
 * Features glossy beveled star blocks, pop particle bursts, and multi-slot save/restore.
 */
public final class PopStarView extends BaseGameView {
    private static final int MODE = GameModes.POP_STAR;
    private static final int N = 6;
    private static final int[] TILE_COLORS = {
            Color.TRANSPARENT,
            0xFF4FBFFF, // Sky Blue
            0xFF56DC94, // Mint Emerald
            0xFFFFCE45, // Amber Gold
            0xFFFF687E, // Coral Rose
            0xFFC49AFF, // Soft Violet
    };

    private final Random rng = new Random();
    private final GameVfx vfx = new GameVfx();
    private final Path starPath = new Path();
    private final int[][] grid = new int[N][N];
    private final boolean[][] visited = new boolean[N][N];
    private final int[] qx = new int[N * N];
    private final int[] qy = new int[N * N];
    private final RectF cellRect = new RectF();
    private final RectF innerRect = new RectF();
    private final RectF boardRect = new RectF();

    private int score;
    private int stage;
    private boolean over;
    private long lastTick;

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
        vfx.clear();
        lastTick = now();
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
        for (int x = 0; x < N; x++) {
            int writeY = N - 1;
            for (int y = N - 1; y >= 0; y--) {
                if (grid[y][x] != 0) grid[writeY--][x] = grid[y][x];
            }
            while (writeY >= 0) grid[writeY--][x] = 0;
        }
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
        float pad = dp(4f);
        float cell = (b.width() - pad * 2f) / N;
        int gx = (int) ((x - (b.left + pad)) / cell);
        int gy = (int) ((y - (b.top + pad)) / cell);
        if (gx < 0 || gx >= N || gy < 0 || gy >= N) return;

        int count = collectCluster(gx, gy);
        if (count < 2) {
            haptic(HapticFeedbackConstants.CLOCK_TICK);
            return;
        }
        lastTick = now();
        int popColor = TILE_COLORS[grid[gy][gx]];
        for (int i = 0; i < count; i++) {
            if (richEffectsEnabled()) {
                float cx = b.left + pad + (qx[i] + 0.5f) * cell;
                float cy = b.top + pad + (qy[i] + 0.5f) * cell;
                vfx.burst(cx, cy, popColor, 4, dp(16f), dp(62f), dp(1.5f), dp(3.0f), dp(95f), 0.34f);
            }
            grid[qy[i]][qx[i]] = 0;
        }
        collapseBoard();
        int gain = count * count * 5;
        score += gain;
        showScorePopup(count >= 5 ? count + "连消! +" + gain : "+" + gain);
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
        long t = now();
        float dt = Math.min(0.035f, Math.max(0f, (t - lastTick) / 1000f));
        lastTick = t;
        vfx.update(dt);

        drawHeader(c, "同色消除", over ? "最终得分 " + score : "第 " + stage + " 关 · 得分 " + score);
        RectF b = boardBounds();
        panel(c, b);

        float pad = dp(4f);
        float inner = b.width() - pad * 2f;
        float cell = inner / N;
        float gap = Math.max(dp(2f), cell * 0.10f);
        float radius = Math.max(dp(4.5f), cell * 0.22f);

        p.setStyle(Paint.Style.FILL);
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                int v = grid[y][x];
                if (v == 0) continue;
                float l = b.left + pad + x * cell + gap * 0.5f;
                float top = b.top + pad + y * cell + gap * 0.5f;
                float sz = cell - gap;
                cellRect.set(l, top, l + sz, top + sz);
                int col = TILE_COLORS[v];

                // Bottom beveled shadow
                p.setColor(GameVfx.shade(col, 0.62f));
                c.drawRoundRect(cellRect, radius, radius, p);

                // Main glossy face
                innerRect.set(cellRect.left, cellRect.top, cellRect.right, cellRect.bottom - dp(2f));
                p.setColor(col);
                c.drawRoundRect(innerRect, radius, radius, p);

                // Top specular glass strip
                if (richEffectsEnabled()) {
                    p.setColor(Color.argb(72, 255, 255, 255));
                    c.drawRoundRect(innerRect.left + sz * 0.16f, innerRect.top + sz * 0.08f,
                            innerRect.right - sz * 0.16f, innerRect.top + sz * 0.24f, dp(2f), dp(2f), p);
                }

                // Embossed 5-pointed star icon in center
                GameVfx.fillStar(starPath, innerRect.centerX(), innerRect.centerY() + dp(0.5f),
                        sz * 0.30f, sz * 0.14f, 5, 0f);
                p.setColor(Color.argb(145, 255, 255, 255));
                c.drawPath(starPath, p);
            }
        }

        vfx.draw(c, p, dp(1.8f));
        if (vfx.isActive()) animateNext();
    }

    @Override
    protected void saveGame() {
        if (over) { clearSavedGameIfMine(); return; }
        StringBuilder sb = new StringBuilder(64);
        sb.append(stage).append('|').append(score).append('|');
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) sb.append((char) ('0' + grid[y][x]));
        }
        GameSaveManager.save(prefs, MODE, 1, false, sb.toString());
    }

    @Override
    protected boolean restoreGame() {
        GameSaveManager.SaveRecord rec = GameSaveManager.load(prefs, MODE);
        if (rec == null || rec.payload == null) return false;
        try {
            String[] parts = rec.payload.split("\\|", -1);
            if (parts.length != 3 || parts[2].length() != N * N) return false;
            int st = Integer.parseInt(parts[0]);
            int sc = Integer.parseInt(parts[1]);
            for (int i = 0; i < N * N; i++) {
                int v = parts[2].charAt(i) - '0';
                if (v < 0 || v > 5) return false;
                grid[i / N][i % N] = v;
            }
            stage = Math.max(1, st);
            score = Math.max(0, sc);
            over = false;
            vfx.clear();
            lastTick = now();
            return true;
        } catch (RuntimeException ignored) {
            return false;
        }
    }
}
