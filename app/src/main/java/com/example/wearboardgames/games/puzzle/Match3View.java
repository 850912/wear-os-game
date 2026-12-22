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
 * 6x6 Faceted Jewel Match-3 puzzle ("宝石三消").
 * Each jewel has a distinct cut-gem silhouette (diamond, emerald square, hexagon, ruby pentagon,
 * amethyst crystal) with specular facets, match particle bursts, and multi-slot save support.
 */
public final class Match3View extends BaseGameView {
    private static final int MODE = GameModes.MATCH_3;
    private static final int N = 6;
    private static final int[] GEM_COLORS = {
            Color.TRANSPARENT,
            0xFF4FC3FF, // 1: Sapphire Diamond
            0xFF56DC94, // 2: Emerald Bevel Square
            0xFFFFCE45, // 3: Topaz Hexagon
            0xFFFF647C, // 4: Ruby Pentagon
            0xFFC49AFF, // 5: Amethyst Crystal
    };

    private final Random rng = new Random();
    private final GameVfx vfx = new GameVfx();
    private final Path gemPath = new Path();
    private final int[][] grid = new int[N][N];
    private final boolean[][] matched = new boolean[N][N];
    private final RectF boardRect = new RectF();
    private final RectF cellRect = new RectF();

    private int selX = -1, selY = -1;
    private int dragStartX = -1, dragStartY = -1;
    private int score;
    private int movesLeft;
    private boolean over;
    private long lastTick;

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
        vfx.clear();
        lastTick = now();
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
        RectF area = gamePanel(roundScreen ? 0.14f : 0.09f);
        float side = Math.min(area.width(), area.height());
        boardRect.set(area.centerX() - side / 2f, area.centerY() - side / 2f,
                area.centerX() + side / 2f, area.centerY() + side / 2f);
        return boardRect;
    }

    private int findMatches() {
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) matched[y][x] = false;
        }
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
        RectF b = boardBounds();
        float pad = dp(4f);
        float cell = (b.width() - pad * 2f) / N;
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                if (matched[y][x]) {
                    if (richEffectsEnabled() && grid[y][x] > 0) {
                        float cx = b.left + pad + (x + 0.5f) * cell;
                        float cy = b.top + pad + (y + 0.5f) * cell;
                        vfx.burst(cx, cy, GEM_COLORS[grid[y][x]], 5, dp(18f), dp(68f), dp(1.5f), dp(3.0f), dp(80f), 0.34f);
                    }
                    grid[y][x] = 0;
                }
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
            grid[y2][x2] = grid[y1][x1];
            grid[y1][x1] = tmp;
            haptic(HapticFeedbackConstants.REJECT);
            selX = selY = -1;
            invalidate();
            return;
        }

        lastTick = now();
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
        float pad = dp(4f);
        float cell = (b.width() - pad * 2f) / N;
        dragStartX = clampIdx((int) ((x - (b.left + pad)) / cell));
        dragStartY = clampIdx((int) ((y - (b.top + pad)) / cell));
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
        float pad = dp(4f);
        float cell = (b.width() - pad * 2f) / N;
        int gx = clampIdx((int) ((x - (b.left + pad)) / cell));
        int gy = clampIdx((int) ((y - (b.top + pad)) / cell));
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
        long t = now();
        float dt = Math.min(0.035f, Math.max(0f, (t - lastTick) / 1000f));
        lastTick = t;
        vfx.update(dt);

        drawHeader(c, "宝石三消", over ? "最终得分 " + score : "得分 " + score + " · 剩余 " + movesLeft + " 步");
        RectF b = boardBounds();
        panel(c, b);

        float pad = dp(4f);
        float cell = (b.width() - pad * 2f) / N;
        float gap = Math.max(dp(1.8f), cell * 0.08f);

        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                float l = b.left + pad + x * cell + gap * 0.5f;
                float top = b.top + pad + y * cell + gap * 0.5f;
                float s = cell - gap;
                cellRect.set(l, top, l + s, top + s);

                // Subtle recessed checkerboard slot
                p.setStyle(Paint.Style.FILL);
                p.setColor(((x + y) & 1) == 0 ? Color.argb(38, 255, 255, 255) : Color.argb(18, 255, 255, 255));
                c.drawRoundRect(cellRect, dp(4f), dp(4f), p);

                if (x == selX && y == selY) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(dp(1.8f));
                    p.setColor(0xFFFFE066);
                    c.drawRoundRect(cellRect, dp(5f), dp(5f), p);
                }

                int v = grid[y][x];
                if (v == 0) continue;
                drawJewel(c, cellRect.centerX(), cellRect.centerY(), s * 0.42f, v);
            }
        }

        vfx.draw(c, p, dp(1.8f));
        if (vfx.isActive()) animateNext();
    }

    private void drawJewel(Canvas c, float cx, float cy, float r, int kind) {
        int base = GEM_COLORS[kind];
        int dark = GameVfx.shade(base, 0.62f);
        int light = Color.argb(145, 255, 255, 255);

        p.setStyle(Paint.Style.FILL);
        switch (kind) {
            case 1: { // Sapphire Diamond
                GameVfx.fillPolygon(gemPath, cx, cy, r * 1.04f, 4, 0f);
                p.setColor(dark);
                c.drawPath(gemPath, p);
                GameVfx.fillPolygon(gemPath, cx, cy - r * 0.06f, r * 0.88f, 4, 0f);
                p.setColor(base);
                c.drawPath(gemPath, p);
                GameVfx.fillPolygon(gemPath, cx - r * 0.06f, cy - r * 0.14f, r * 0.44f, 4, 0f);
                p.setColor(light);
                c.drawPath(gemPath, p);
                break;
            }
            case 2: { // Emerald Beveled Octagon
                GameVfx.fillPolygon(gemPath, cx, cy, r * 0.98f, 8, (float) (Math.PI / 8.0));
                p.setColor(dark);
                c.drawPath(gemPath, p);
                GameVfx.fillPolygon(gemPath, cx, cy - r * 0.04f, r * 0.82f, 8, (float) (Math.PI / 8.0));
                p.setColor(base);
                c.drawPath(gemPath, p);
                GameVfx.fillPolygon(gemPath, cx - r * 0.08f, cy - r * 0.12f, r * 0.44f, 4, (float) (Math.PI / 4.0));
                p.setColor(light);
                c.drawPath(gemPath, p);
                break;
            }
            case 3: { // Topaz Hexagon
                GameVfx.fillPolygon(gemPath, cx, cy, r * 1.0f, 6, 0f);
                p.setColor(dark);
                c.drawPath(gemPath, p);
                GameVfx.fillPolygon(gemPath, cx, cy - r * 0.04f, r * 0.84f, 6, 0f);
                p.setColor(base);
                c.drawPath(gemPath, p);
                GameVfx.fillPolygon(gemPath, cx - r * 0.06f, cy - r * 0.14f, r * 0.44f, 6, 0f);
                p.setColor(light);
                c.drawPath(gemPath, p);
                break;
            }
            case 4: { // Ruby Cut Gem
                GameVfx.fillCutGem(gemPath, cx, cy, r * 0.98f, r * 0.95f);
                p.setColor(dark);
                c.drawPath(gemPath, p);
                GameVfx.fillCutGem(gemPath, cx, cy - r * 0.04f, r * 0.82f, r * 0.80f);
                p.setColor(base);
                c.drawPath(gemPath, p);
                GameVfx.fillCutGem(gemPath, cx - r * 0.06f, cy - r * 0.16f, r * 0.42f, r * 0.40f);
                p.setColor(light);
                c.drawPath(gemPath, p);
                break;
            }
            default: { // Amethyst Crystal Pentagon
                GameVfx.fillPolygon(gemPath, cx, cy, r * 1.0f, 5, 0f);
                p.setColor(dark);
                c.drawPath(gemPath, p);
                GameVfx.fillPolygon(gemPath, cx, cy - r * 0.04f, r * 0.83f, 5, 0f);
                p.setColor(base);
                c.drawPath(gemPath, p);
                GameVfx.fillPolygon(gemPath, cx - r * 0.06f, cy - r * 0.14f, r * 0.42f, 5, 0f);
                p.setColor(light);
                c.drawPath(gemPath, p);
                break;
            }
        }
    }

    @Override
    protected void saveGame() {
        if (over) { clearSavedGameIfMine(); return; }
        StringBuilder sb = new StringBuilder(64);
        sb.append(score).append('|').append(movesLeft).append('|');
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
            int sVal = Integer.parseInt(parts[0]);
            int mVal = Integer.parseInt(parts[1]);
            if (mVal <= 0) return false;
            for (int i = 0; i < N * N; i++) {
                int v = parts[2].charAt(i) - '0';
                if (v < 1 || v > 5) return false;
                grid[i / N][i % N] = v;
            }
            score = sVal;
            movesLeft = mVal;
            selX = selY = -1;
            over = false;
            vfx.clear();
            lastTick = now();
            return true;
        } catch (RuntimeException ignored) {
            return false;
        }
    }
}
