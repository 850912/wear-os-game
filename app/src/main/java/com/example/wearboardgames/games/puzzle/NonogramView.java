package com.example.wearboardgames;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;

/**
 * 5x5 Nonogram pixel-art logic puzzle ("数织绘谜").
 * Expanded to 24 curated pixel-art puzzles, with live satisfied-clue highlighting,
 * Daily Challenge seed support, rotary cursor navigation, and multi-slot save/restore.
 */
public final class NonogramView extends BaseGameView {
    private static final int MODE = GameModes.NONOGRAM;
    private static final int N = 5;

    private static final String[] PUZZLE_NAMES = {
            "爱心", "皇冠", "菱钻", "笑脸", "火箭", "沙漏", "小猫", "星芒",
            "蘑菇", "宝剑", "音符", "盾牌", "锚点", "松树", "奖杯", "鬼魂",
            "蝴蝶", "雨伞", "酒杯", "钥匙", "帆船", "樱桃", "月亮", "房子"
    };
    private static final int[][][] PUZZLES = {
            // 1. 爱心
            {{0,1,0,1,0},{1,1,1,1,1},{1,1,1,1,1},{0,1,1,1,0},{0,0,1,0,0}},
            // 2. 皇冠
            {{1,0,1,0,1},{1,0,1,0,1},{1,1,1,1,1},{1,1,1,1,1},{0,1,1,1,0}},
            // 3. 菱钻
            {{0,0,1,0,0},{0,1,1,1,0},{1,1,1,1,1},{0,1,1,1,0},{0,0,1,0,0}},
            // 4. 笑脸
            {{0,1,0,1,0},{0,1,0,1,0},{0,0,0,0,0},{1,0,0,0,1},{0,1,1,1,0}},
            // 5. 火箭
            {{0,0,1,0,0},{0,1,1,1,0},{0,1,1,1,0},{1,1,1,1,1},{1,0,1,0,1}},
            // 6. 沙漏
            {{1,1,1,1,1},{0,1,1,1,0},{0,0,1,0,0},{0,1,1,1,0},{1,1,1,1,1}},
            // 7. 小猫
            {{1,0,0,0,1},{1,1,1,1,1},{1,0,1,0,1},{1,1,1,1,1},{0,1,1,1,0}},
            // 8. 星芒
            {{0,0,1,0,0},{1,0,1,0,1},{0,1,1,1,0},{1,0,1,0,1},{0,0,1,0,0}},
            // 9. 蘑菇
            {{0,1,1,1,0},{1,1,1,1,1},{1,1,1,1,1},{0,0,1,0,0},{0,1,1,1,0}},
            // 10. 宝剑
            {{0,0,1,0,0},{0,0,1,0,0},{0,0,1,0,0},{0,1,1,1,0},{0,0,1,0,0}},
            // 11. 音符
            {{0,0,1,1,1},{0,0,1,0,0},{0,0,1,0,0},{1,1,1,0,0},{1,1,0,0,0}},
            // 12. 盾牌
            {{1,1,1,1,1},{1,1,1,1,1},{1,1,1,1,1},{0,1,1,1,0},{0,0,1,0,0}},
            // 13. 锚点
            {{0,0,1,0,0},{0,1,1,1,0},{0,0,1,0,0},{1,0,1,0,1},{0,1,1,1,0}},
            // 14. 松树
            {{0,0,1,0,0},{0,1,1,1,0},{1,1,1,1,1},{0,1,1,1,0},{0,0,1,0,0}},
            // 15. 奖杯
            {{1,1,1,1,1},{1,1,1,1,1},{0,1,1,1,0},{0,0,1,0,0},{0,1,1,1,0}},
            // 16. 鬼魂
            {{0,1,1,1,0},{1,0,1,0,1},{1,1,1,1,1},{1,1,1,1,1},{1,0,1,0,1}},
            // 17. 蝴蝶
            {{1,0,0,0,1},{1,1,0,1,1},{0,1,1,1,0},{1,1,0,1,1},{1,0,0,0,1}},
            // 18. 雨伞
            {{0,1,1,1,0},{1,1,1,1,1},{0,0,1,0,0},{0,0,1,0,0},{0,1,1,0,0}},
            // 19. 酒杯
            {{1,1,1,1,1},{0,1,1,1,0},{0,0,1,0,0},{0,0,1,0,0},{0,1,1,1,0}},
            // 20. 钥匙
            {{0,1,1,0,0},{1,0,0,1,0},{0,1,1,0,0},{0,0,1,1,0},{0,0,1,0,0}},
            // 21. 帆船
            {{0,0,1,0,0},{0,1,1,0,0},{1,1,1,0,0},{1,1,1,1,1},{0,1,1,1,0}},
            // 22. 樱桃
            {{0,0,1,1,0},{0,1,0,1,0},{1,1,0,1,1},{1,1,0,1,1},{0,0,0,0,0}},
            // 23. 月亮
            {{0,1,1,1,0},{1,1,0,0,0},{1,1,0,0,0},{1,1,0,0,0},{0,1,1,1,0}},
            // 24. 房子
            {{0,0,1,0,0},{0,1,1,1,0},{1,1,1,1,1},{0,1,0,1,0},{0,1,1,1,0}},
    };

    private final boolean[][] filled = new boolean[N][N];
    private final String[] rowClues = new String[N];
    private final String[] colClues = new String[N];
    private final RectF boardRect = new RectF();
    private final RectF cellRect = new RectF();

    private int puzzleIdx = -1;
    private int cursor = -1;
    private int moves;
    private boolean over;

    public NonogramView(Context context) {
        super(context);
    }

    public static boolean supportsMode(int mode) {
        return mode == MODE;
    }

    public static int puzzleCount() {
        return PUZZLES.length;
    }

    @Override
    protected int gameMode() {
        return MODE;
    }

    @Override
    protected void resetGame() {
        int dailySeed = DailyChallenge.consumePendingSeed(prefs, MODE);
        if (dailySeed >= 0) {
            puzzleIdx = Math.floorMod(dailySeed, PUZZLES.length);
        } else {
            puzzleIdx = (puzzleIdx + 1 + PUZZLES.length) % PUZZLES.length;
        }
        cursor = -1;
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

    private boolean isRowSatisfied(int y) {
        int[] line = new int[N];
        for (int x = 0; x < N; x++) line[x] = filled[y][x] ? 1 : 0;
        return rowClues[y].equals(buildClue(line));
    }

    private boolean isColSatisfied(int x) {
        int[] line = new int[N];
        for (int y = 0; y < N; y++) line[y] = filled[y][x] ? 1 : 0;
        return colClues[x].equals(buildClue(line));
    }

    private boolean isSolved() {
        for (int i = 0; i < N; i++) {
            if (!isRowSatisfied(i) || !isColSatisfied(i)) return false;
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

    private void toggleCell(int gx, int gy) {
        filled[gy][gx] = !filled[gy][gx];
        moves++;
        haptic(HapticFeedbackConstants.CLOCK_TICK);
        sound(SoundManager.CLICK);
        if (isSolved()) {
            over = true;
            finishRound(1, "图案解开：" + PUZZLE_NAMES[puzzleIdx], "共点击 " + moves + " 次", puzzleIdx + 1);
        }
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
        if (gx < 0 || gx >= N || gy < 0 || gy >= N) {
            if (cursor >= 0) {
                toggleCell(cursor % N, cursor / N);
                invalidate();
            }
            return;
        }
        cursor = gy * N + gx;
        toggleCell(gx, gy);
        invalidate();
    }

    @Override
    protected boolean onGameRotary(float delta) {
        if (over || Math.abs(delta) < 0.2f) return false;
        int step = delta > 0 ? 1 : -1;
        cursor = cursor < 0 ? 0 : (cursor + step + N * N) % (N * N);
        invalidate();
        return true;
    }

    @Override
    protected void drawGame(Canvas c) {
        drawHeader(c, "数织绘谜", over ? "图案：" + PUZZLE_NAMES[puzzleIdx]
                : "第 " + (puzzleIdx + 1) + "/" + PUZZLES.length + " 关 · 点格填色");
        RectF b = gridArea();
        panel(c, b);

        float clueFrac = 0.24f;
        float gridL = b.left + b.width() * clueFrac;
        float gridT = b.top + b.height() * clueFrac;
        float cell = (b.width() * (1f - clueFrac)) / N;
        float gap = Math.max(dp(2f), cell * 0.10f);

        for (int i = 0; i < N; i++) {
            int colColor = isColSatisfied(i) ? GOOD : themePrimary();
            int rowColor = isRowSatisfied(i) ? GOOD : themePrimary();
            textFit(c, colClues[i], gridL + (i + 0.5f) * cell, gridT - dp(5f),
                    cell * 0.40f, colColor, true, Paint.Align.CENTER, cell * 0.94f);
            textFit(c, rowClues[i], gridL - dp(5f), gridT + (i + 0.62f) * cell,
                    cell * 0.40f, rowColor, true, Paint.Align.RIGHT, b.width() * clueFrac - dp(7f));
        }

        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                float l = gridL + x * cell + gap * 0.5f;
                float top = gridT + y * cell + gap * 0.5f;
                float sz = cell - gap;
                cellRect.set(l, top, l + sz, top + sz);
                p.setStyle(Paint.Style.FILL);
                p.setColor(filled[y][x] ? themeSecondary() : themeSurfaceHigh());
                c.drawRoundRect(cellRect, dp(4f), dp(4f), p);
                if (filled[y][x] && richEffectsEnabled()) {
                    p.setColor(Color.argb(65, 255, 255, 255));
                    c.drawRoundRect(cellRect.left + sz * 0.15f, cellRect.top + sz * 0.12f,
                            cellRect.right - sz * 0.15f, cellRect.top + sz * 0.30f, dp(2f), dp(2f), p);
                }
                if (cursor == y * N + x && !over) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(dp(1.5f));
                    p.setColor(Color.WHITE);
                    c.drawRoundRect(cellRect, dp(4f), dp(4f), p);
                }
            }
        }
        p.setStyle(Paint.Style.FILL);
    }

    @Override
    protected void saveGame() {
        if (over || puzzleIdx < 0) { clearSavedGameIfMine(); return; }
        StringBuilder sb = new StringBuilder(48);
        sb.append(puzzleIdx).append('|').append(moves).append('|');
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) sb.append(filled[y][x] ? '1' : '0');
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
            int idx = Integer.parseInt(parts[0]);
            int mv = Integer.parseInt(parts[1]);
            if (idx < 0 || idx >= PUZZLES.length) return false;
            puzzleIdx = idx;
            loadPuzzle();
            moves = Math.max(0, mv);
            for (int i = 0; i < N * N; i++) {
                filled[i / N][i % N] = parts[2].charAt(i) == '1';
            }
            cursor = -1;
            over = false;
            return true;
        } catch (RuntimeException ignored) {
            return false;
        }
    }
}
