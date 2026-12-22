package com.example.wearboardgames;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;

/**
 * 5x5 Nonogram pixel-art logic puzzle ("数织绘谜").
 * Use the row and column numeric clues to fill the hidden pixel-art pattern.
 */
public final class NonogramView extends BaseGameView {
    private static final int MODE = GameModes.NONOGRAM;
    private static final int N = 5;

    private static final String[] PUZZLE_NAMES = {"爱心", "皇冠", "菱钻", "笑脸", "火箭", "沙漏", "小猫", "星芒"};
    private static final int[][][] PUZZLES = {
            // 爱心
            {{0,1,0,1,0},{1,1,1,1,1},{1,1,1,1,1},{0,1,1,1,0},{0,0,1,0,0}},
            // 皇冠
            {{1,0,1,0,1},{1,0,1,0,1},{1,1,1,1,1},{1,1,1,1,1},{0,1,1,1,0}},
            // 菱钻
            {{0,0,1,0,0},{0,1,1,1,0},{1,1,1,1,1},{0,1,1,1,0},{0,0,1,0,0}},
            // 笑脸
            {{0,1,0,1,0},{0,1,0,1,0},{0,0,0,0,0},{1,0,0,0,1},{0,1,1,1,0}},
            // 火箭
            {{0,0,1,0,0},{0,1,1,1,0},{0,1,1,1,0},{1,1,1,1,1},{1,0,1,0,1}},
            // 沙漏
            {{1,1,1,1,1},{0,1,1,1,0},{0,0,1,0,0},{0,1,1,1,0},{1,1,1,1,1}},
            // 小猫
            {{1,0,0,0,1},{1,1,1,1,1},{1,0,1,0,1},{1,1,1,1,1},{0,1,1,1,0}},
            // 星芒
            {{0,0,1,0,0},{1,0,1,0,1},{0,1,1,1,0},{1,0,1,0,1},{0,0,1,0,0}},
    };

    private final boolean[][] filled = new boolean[N][N];
    private final String[] rowClues = new String[N];
    private final String[] colClues = new String[N];
    private final RectF boardRect = new RectF();
    private final RectF cellRect = new RectF();

    private int puzzleIdx;
    private int moves;
    private boolean over;

    public NonogramView(Context context) {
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
        puzzleIdx = (puzzleIdx + 1) % PUZZLES.length;
        loadPuzzle();
    }

    private void loadPuzzle() {
        moves = 0;
        over = false;
        int[][] sol = PUZZLES[puzzleIdx];
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) filled[y][x] = false;
            rowClues[y] = buildClue(sol[y]);
        }
        int[] col = new int[N];
        for (int x = 0; x < N; x++) {
            for (int y = 0; y < N; y++) col[y] = sol[y][x];
            colClues[x] = buildClue(col);
        }
    }

    private static String buildClue(int[] line) {
        StringBuilder sb = new StringBuilder();
        int run = 0;
        for (int v : line) {
            if (v == 1) run++;
            else if (run > 0) {
                if (sb.length() > 0) sb.append(' ');
                sb.append(run);
                run = 0;
            }
        }
        if (run > 0) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(run);
        }
        return sb.length() == 0 ? "0" : sb.toString();
    }

    private boolean isSolved() {
        int[][] sol = PUZZLES[puzzleIdx];
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                if ((sol[y][x] == 1) != filled[y][x]) return false;
            }
        }
        return true;
    }

    private RectF gridArea() {
        RectF area = gamePanel(roundScreen ? 0.13f : 0.08f);
        float side = Math.min(area.width(), area.height());
        float l = area.centerX() - side / 2f;
        float t = area.centerY() - side / 2f;
        boardRect.set(l, t, l + side, t + side);
        return boardRect;
    }

    @Override
    protected void onGameTap(float x, float y) {
        if (over) return;
        RectF b = gridArea();
        float clueFrac = 0.24f;
        float gridL = b.left + b.width() * clueFrac;
        float gridT = b.top + b.height() * clueFrac;
        float cell = (b.width() * (1f - clueFrac)) / N;
        int gx = (int) Math.floor((x - gridL) / cell);
        int gy = (int) Math.floor((y - gridT) / cell);
        if (gx < 0 || gx >= N || gy < 0 || gy >= N) return;

        filled[gy][gx] = !filled[gy][gx];
        moves++;
        haptic(HapticFeedbackConstants.CLOCK_TICK);
        sound(SoundManager.CLICK);
        if (isSolved()) {
            over = true;
            finishRound(1, "图案解开：" + PUZZLE_NAMES[puzzleIdx], "共点击 " + moves + " 次", puzzleIdx + 1);
        }
        invalidate();
    }

    @Override
    protected void drawGame(Canvas c) {
        drawHeader(c, "数织绘谜", over ? "图案：" + PUZZLE_NAMES[puzzleIdx] : "第 " + (puzzleIdx + 1) + "/" + PUZZLES.length + " 关 · 点格填色");
        RectF b = gridArea();
        panel(c, b);

        float clueFrac = 0.24f;
        float gridL = b.left + b.width() * clueFrac;
        float gridT = b.top + b.height() * clueFrac;
        float cell = (b.width() * (1f - clueFrac)) / N;
        float gap = Math.max(dp(2f), cell * 0.10f);

        // Column & Row clues
        for (int i = 0; i < N; i++) {
            textFit(c, colClues[i], gridL + (i + 0.5f) * cell, gridT - dp(5f),
                    cell * 0.40f, themePrimary(), true, Paint.Align.CENTER, cell * 0.94f);
            textFit(c, rowClues[i], gridL - dp(5f), gridT + (i + 0.62f) * cell,
                    cell * 0.40f, themePrimary(), true, Paint.Align.RIGHT, b.width() * clueFrac - dp(7f));
        }

        // 5x5 cells
        p.setStyle(Paint.Style.FILL);
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                float l = gridL + x * cell + gap * 0.5f;
                float t = gridT + y * cell + gap * 0.5f;
                cellRect.set(l, t, l + cell - gap, t + cell - gap);
                p.setColor(filled[y][x] ? themeSecondary() : themeSurfaceHigh());
                c.drawRoundRect(cellRect, dp(4f), dp(4f), p);
            }
        }
    }
}
