package com.example.wearboardgames;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import java.util.Random;

/**
 * 4x4 dots (3x3 boxes) Dots and Boxes strategy board game ("点格棋").
 * Supports both smart AI opponent and local 2-player pass-and-play.
 */
public final class DotsBoxesView extends BaseGameView {
    private static final int MODE = GameModes.DOTS_BOXES;
    private static final int DOTS = 4;
    private static final int BOXES = DOTS - 1; // 3x3 = 9 boxes

    private final Random rng = new Random();
    private final boolean[][] hEdges = new boolean[DOTS][BOXES]; // horizontal [row 0..3][col 0..2]
    private final boolean[][] vEdges = new boolean[BOXES][DOTS]; // vertical [row 0..2][col 0..3]
    private final int[][] owners = new int[BOXES][BOXES]; // 0=none, 1=P1, 2=P2/AI
    private final RectF boardRect = new RectF();
    private final RectF boxRect = new RectF();

    private int turn; // 1 or 2
    private int score1, score2;
    private boolean over;
    private long aiMoveAt;

    public DotsBoxesView(Context context) {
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
        for (int r = 0; r < DOTS; r++) {
            for (int c = 0; c < BOXES; c++) hEdges[r][c] = false;
        }
        for (int r = 0; r < BOXES; r++) {
            for (int c = 0; c < DOTS; c++) vEdges[r][c] = false;
        }
        for (int r = 0; r < BOXES; r++) {
            for (int c = 0; c < BOXES; c++) owners[r][c] = 0;
        }
        turn = 1;
        score1 = 0;
        score2 = 0;
        over = false;
        aiMoveAt = 0L;
    }

    private int boxSides(int br, int bc) {
        int s = 0;
        if (hEdges[br][bc]) s++;
        if (hEdges[br + 1][bc]) s++;
        if (vEdges[br][bc]) s++;
        if (vEdges[br][bc + 1]) s++;
        return s;
    }

    private boolean claimEdge(boolean horizontal, int r, int c) {
        if (horizontal) {
            if (hEdges[r][c]) return false;
            hEdges[r][c] = true;
        } else {
            if (vEdges[r][c]) return false;
            vEdges[r][c] = true;
        }
        int claimed = 0;
        for (int br = 0; br < BOXES; br++) {
            for (int bc = 0; bc < BOXES; bc++) {
                if (owners[br][bc] == 0 && boxSides(br, bc) == 4) {
                    owners[br][bc] = turn;
                    claimed++;
                }
            }
        }
        if (claimed > 0) {
            if (turn == 1) score1 += claimed; else score2 += claimed;
            haptic(HapticFeedbackConstants.CONFIRM);
            sound(SoundManager.SCORE);
        } else {
            turn = (turn == 1) ? 2 : 1;
            haptic(HapticFeedbackConstants.CLOCK_TICK);
            sound(SoundManager.CLICK);
        }

        if (score1 + score2 >= BOXES * BOXES) {
            over = true;
            aiMoveAt = 0L;
            if (isSinglePlayer()) {
                int kind = score1 > score2 ? 1 : (score1 < score2 ? -1 : 0);
                String title = kind > 0 ? "你赢了！" : (kind < 0 ? "AI 获胜" : "平局");
                finishRound(kind, title, "你 " + score1 + " : " + score2 + " AI", score1);
            } else {
                int kind = score1 == score2 ? 0 : 1;
                String title = score1 > score2 ? "蓝方获胜" : (score2 > score1 ? "紫方获胜" : "平局");
                finishRound(kind, title, "蓝 " + score1 + " : " + score2 + " 紫", Math.max(score1, score2));
            }
            return true;
        }

        if (isSinglePlayer() && turn == 2) {
            aiMoveAt = now() + 340L;
            animateNext();
        }
        return true;
    }

    private void runAiTurn() {
        if (over || !isSinglePlayer() || turn != 2) return;
        // 1. Take any edge that completes a 3-sided box
        for (int r = 0; r < DOTS; r++) {
            for (int c = 0; c < BOXES; c++) {
                if (!hEdges[r][c] && completesBox(true, r, c)) {
                    claimEdge(true, r, c);
                    return;
                }
            }
        }
        for (int r = 0; r < BOXES; r++) {
            for (int c = 0; c < DOTS; c++) {
                if (!vEdges[r][c] && completesBox(false, r, c)) {
                    claimEdge(false, r, c);
                    return;
                }
            }
        }
        // 2. Pick a random safe edge that does not create a 3-sided box for the opponent
        int safeCount = 0;
        int anyCount = 0;
        boolean bestH = true;
        int bestR = 0, bestC = 0;
        boolean fallbackH = true;
        int fallbackR = 0, fallbackC = 0;

        for (int r = 0; r < DOTS; r++) {
            for (int c = 0; c < BOXES; c++) {
                if (hEdges[r][c]) continue;
                anyCount++;
                if (rng.nextInt(anyCount) == 0) { fallbackH = true; fallbackR = r; fallbackC = c; }
                if (!createsThirdSide(true, r, c)) {
                    safeCount++;
                    if (rng.nextInt(safeCount) == 0) { bestH = true; bestR = r; bestC = c; }
                }
            }
        }
        for (int r = 0; r < BOXES; r++) {
            for (int c = 0; c < DOTS; c++) {
                if (vEdges[r][c]) continue;
                anyCount++;
                if (rng.nextInt(anyCount) == 0) { fallbackH = false; fallbackR = r; fallbackC = c; }
                if (!createsThirdSide(false, r, c)) {
                    safeCount++;
                    if (rng.nextInt(safeCount) == 0) { bestH = false; bestR = r; bestC = c; }
                }
            }
        }
        if (safeCount > 0) claimEdge(bestH, bestR, bestC);
        else if (anyCount > 0) claimEdge(fallbackH, fallbackR, fallbackC);
    }

    private boolean completesBox(boolean h, int r, int c) {
        if (h) {
            return (r > 0 && boxSides(r - 1, c) == 3) || (r < BOXES && boxSides(r, c) == 3);
        } else {
            return (c > 0 && boxSides(r, c - 1) == 3) || (c < BOXES && boxSides(r, c) == 3);
        }
    }

    private boolean createsThirdSide(boolean h, int r, int c) {
        if (h) {
            return (r > 0 && boxSides(r - 1, c) == 2) || (r < BOXES && boxSides(r, c) == 2);
        } else {
            return (c > 0 && boxSides(r, c - 1) == 2) || (c < BOXES && boxSides(r, c) == 2);
        }
    }

    private RectF boardBounds() {
        RectF area = gamePanel(roundScreen ? 0.14f : 0.10f);
        float side = Math.min(area.width(), area.height());
        float l = area.centerX() - side / 2f;
        float t = area.centerY() - side / 2f;
        boardRect.set(l, t, l + side, t + side);
        return boardRect;
    }

    @Override
    protected void onGameTap(float x, float y) {
        if (over || (isSinglePlayer() && turn == 2)) return;
        RectF b = boardBounds();
        float pad = dp(14f);
        float step = (b.width() - pad * 2f) / BOXES;
        float bestDist = step * 0.42f;
        boolean found = false;
        boolean pickH = true;
        int pickR = 0, pickC = 0;

        for (int r = 0; r < DOTS; r++) {
            for (int c = 0; c < BOXES; c++) {
                if (hEdges[r][c]) continue;
                float mx = b.left + pad + (c + 0.5f) * step;
                float my = b.top + pad + r * step;
                float d = (float) Math.hypot(x - mx, y - my);
                if (d < bestDist) {
                    bestDist = d; found = true; pickH = true; pickR = r; pickC = c;
                }
            }
        }
        for (int r = 0; r < BOXES; r++) {
            for (int c = 0; c < DOTS; c++) {
                if (vEdges[r][c]) continue;
                float mx = b.left + pad + c * step;
                float my = b.top + pad + (r + 0.5f) * step;
                float d = (float) Math.hypot(x - mx, y - my);
                if (d < bestDist) {
                    bestDist = d; found = true; pickH = false; pickR = r; pickC = c;
                }
            }
        }
        if (found) {
            claimEdge(pickH, pickR, pickC);
            invalidate();
        }
    }

    @Override
    protected void drawGame(Canvas c) {
        if (!over && isSinglePlayer() && turn == 2 && aiMoveAt > 0L) {
            if (now() >= aiMoveAt) {
                aiMoveAt = 0L;
                runAiTurn();
            } else {
                animateNext();
            }
        }

        String p2Name = isSinglePlayer() ? "AI" : "紫方";
        String p1Name = isSinglePlayer() ? "你" : "蓝方";
        String sub = over
                ? p1Name + " " + score1 + " : " + score2 + " " + p2Name
                : (turn == 1 ? p1Name + "回合" : p2Name + "思考中") + " · " + score1 + ":" + score2;
        drawHeader(c, "点格棋", sub);

        RectF b = boardBounds();
        panel(c, b);

        float pad = dp(14f);
        float step = (b.width() - pad * 2f) / BOXES;

        // Draw claimed boxes
        p.setStyle(Paint.Style.FILL);
        for (int r = 0; r < BOXES; r++) {
            for (int col = 0; col < BOXES; col++) {
                if (owners[r][col] == 0) continue;
                int colColor = owners[r][col] == 1 ? themePrimary() : themeSecondary();
                p.setColor(Color.argb(95, Color.red(colColor), Color.green(colColor), Color.blue(colColor)));
                float l = b.left + pad + col * step + dp(4f);
                float t = b.top + pad + r * step + dp(4f);
                boxRect.set(l, t, l + step - dp(8f), t + step - dp(8f));
                c.drawRoundRect(boxRect, dp(6f), dp(6f), p);
            }
        }

        // Draw horizontal & vertical edges
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int r = 0; r < DOTS; r++) {
            for (int col = 0; col < BOXES; col++) {
                float x1 = b.left + pad + col * step;
                float y1 = b.top + pad + r * step;
                p.setStrokeWidth(hEdges[r][col] ? dp(4f) : dp(1.5f));
                p.setColor(hEdges[r][col] ? themePrimary() : Color.argb(50, 255, 255, 255));
                c.drawLine(x1, y1, x1 + step, y1, p);
            }
        }
        for (int r = 0; r < BOXES; r++) {
            for (int col = 0; col < DOTS; col++) {
                float x1 = b.left + pad + col * step;
                float y1 = b.top + pad + r * step;
                p.setStrokeWidth(vEdges[r][col] ? dp(4f) : dp(1.5f));
                p.setColor(vEdges[r][col] ? themePrimary() : Color.argb(50, 255, 255, 255));
                c.drawLine(x1, y1, x1, y1 + step, p);
            }
        }

        // Draw corner dots with subtle glow
        p.setStyle(Paint.Style.FILL);
        for (int r = 0; r < DOTS; r++) {
            for (int col = 0; col < DOTS; col++) {
                float dx = b.left + pad + col * step;
                float dy = b.top + pad + r * step;
                p.setColor(Color.argb(65, Color.red(themePrimary()), Color.green(themePrimary()), Color.blue(themePrimary())));
                c.drawCircle(dx, dy, dp(5.4f), p);
                p.setColor(themeText());
                c.drawCircle(dx, dy, dp(3.6f), p);
            }
        }
    }

    @Override
    protected void saveGame() {
        if (over) { clearSavedGameIfMine(); return; }
        StringBuilder sb = new StringBuilder(64);
        sb.append(turn).append('|').append(score1).append('|').append(score2).append('|');
        for (int r = 0; r < DOTS; r++) {
            for (int c = 0; c < BOXES; c++) sb.append(hEdges[r][c] ? '1' : '0');
        }
        sb.append('|');
        for (int r = 0; r < BOXES; r++) {
            for (int c = 0; c < DOTS; c++) sb.append(vEdges[r][c] ? '1' : '0');
        }
        sb.append('|');
        for (int r = 0; r < BOXES; r++) {
            for (int c = 0; c < BOXES; c++) sb.append((char) ('0' + owners[r][c]));
        }
        GameSaveManager.save(prefs, MODE, 1, isSinglePlayer(), sb.toString());
    }

    @Override
    protected boolean restoreGame() {
        GameSaveManager.SaveRecord rec = GameSaveManager.load(prefs, MODE);
        if (rec == null || rec.payload == null) return false;
        try {
            String[] parts = rec.payload.split("\\|", -1);
            if (parts.length != 6) return false;
            if (parts[3].length() != DOTS * BOXES || parts[4].length() != BOXES * DOTS || parts[5].length() != BOXES * BOXES) {
                return false;
            }
            int t = Integer.parseInt(parts[0]);
            int s1 = Integer.parseInt(parts[1]);
            int s2 = Integer.parseInt(parts[2]);
            if (t != 1 && t != 2) return false;
            int idx = 0;
            for (int r = 0; r < DOTS; r++) {
                for (int c = 0; c < BOXES; c++) hEdges[r][c] = parts[3].charAt(idx++) == '1';
            }
            idx = 0;
            for (int r = 0; r < BOXES; r++) {
                for (int c = 0; c < DOTS; c++) vEdges[r][c] = parts[4].charAt(idx++) == '1';
            }
            idx = 0;
            for (int r = 0; r < BOXES; r++) {
                for (int c = 0; c < BOXES; c++) owners[r][c] = parts[5].charAt(idx++) - '0';
            }
            turn = t;
            score1 = s1;
            score2 = s2;
            over = false;
            aiMoveAt = (isSinglePlayer() && turn == 2) ? now() + 340L : 0L;
            return true;
        } catch (RuntimeException ignored) {
            return false;
        }
    }
}
