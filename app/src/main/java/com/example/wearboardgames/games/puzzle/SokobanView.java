package com.example.wearboardgames;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;

/**
 * Clean Sokoban puzzle view with wooden braced crates, stone bricks, and multi-slot saves.
 */
public final class SokobanView extends BaseGameView {
    private static final int MODE = GameModes.SOKOBAN;
    private final SokobanEngine e = new SokobanEngine();
    private final RectF cellRect = new RectF();
    private final RectF boxRect = new RectF();

    public SokobanView(Context context) {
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

    private RectF board() {
        return gamePanel(roundScreen ? 0.13f : 0.10f);
    }

    @Override
    protected void resetGame() {
        e.load(0);
    }

    @Override
    protected void drawGame(Canvas c) {
        RectF b = board();
        drawHeader(c, "推箱子", "第 " + (e.level() + 1) + " 关 · " + e.moves() + " 步");
        panel(c, b);

        float cell = Math.min(b.width() / SokobanEngine.W, b.height() / SokobanEngine.H);
        float w = cell * SokobanEngine.W;
        float h = cell * SokobanEngine.H;
        float left = b.centerX() - w / 2f;
        float top = b.centerY() - h / 2f;

        for (int i = 0; i < SokobanEngine.W * SokobanEngine.H; i++) {
            int x = i % SokobanEngine.W;
            int y = i / SokobanEngine.W;
            cellRect.set(left + x * cell, top + y * cell, left + (x + 1) * cell, top + (y + 1) * cell);
            p.setStyle(Paint.Style.FILL);
            if (e.wall(i)) {
                p.setColor(Color.rgb(66, 75, 90));
                c.drawRoundRect(cellRect, dp(3f), dp(3f), p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(0.8f));
                p.setColor(Color.rgb(98, 110, 128));
                c.drawRoundRect(cellRect, dp(3f), dp(3f), p);
            } else if (e.goal(i)) {
                p.setColor(Color.argb(65, Color.red(GOOD), Color.green(GOOD), Color.blue(GOOD)));
                c.drawCircle(cellRect.centerX(), cellRect.centerY(), cell * 0.24f, p);
                p.setColor(GOOD);
                c.drawCircle(cellRect.centerX(), cellRect.centerY(), cell * 0.12f, p);
            }
            if (e.box(i)) {
                int boxCol = e.goal(i) ? GOOD : Color.rgb(218, 153, 73);
                boxRect.set(cellRect.left + cell * 0.12f, cellRect.top + cell * 0.12f,
                        cellRect.right - cell * 0.12f, cellRect.bottom - cell * 0.12f);
                p.setStyle(Paint.Style.FILL);
                p.setColor(boxCol);
                c.drawRoundRect(boxRect, dp(4f), dp(4f), p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(1.1f));
                p.setColor(GameVfx.shade(boxCol, 0.58f));
                c.drawLine(boxRect.left + dp(2f), boxRect.top + dp(2f), boxRect.right - dp(2f), boxRect.bottom - dp(2f), p);
                c.drawLine(boxRect.right - dp(2f), boxRect.top + dp(2f), boxRect.left + dp(2f), boxRect.bottom - dp(2f), p);
                c.drawRoundRect(boxRect, dp(4f), dp(4f), p);
            }
        }

        int pl = e.player();
        float px = left + (pl % SokobanEngine.W + 0.5f) * cell;
        float py = top + (pl / SokobanEngine.W + 0.5f) * cell;
        p.setStyle(Paint.Style.FILL);
        p.setColor(themePrimary());
        c.drawCircle(px, py, cell * 0.30f, p);
        p.setColor(Color.WHITE);
        c.drawCircle(px - cell * 0.08f, py - cell * 0.08f, cell * 0.08f, p);
    }

    @Override
    protected void onGameSwipe(float dx, float dy) {
        int dir = Math.abs(dx) > Math.abs(dy) ? (dx > 0 ? 1 : 3) : (dy > 0 ? 2 : 0);
        if (e.move(dir)) {
            haptic(HapticFeedbackConstants.CLOCK_TICK);
            if (e.won()) {
                int moves = e.moves();
                if (e.level() < SokobanEngine.levelCount() - 1) {
                    e.nextLevel();
                    sound(SoundManager.CLEAR);
                } else {
                    finishRound(1, "全部通关！", "最后一关 " + moves + " 步", moves);
                }
            }
            invalidate();
        }
    }

    @Override
    protected void saveGame() {
        GameSaveManager.save(prefs, MODE, 1, false, e.serialize());
    }

    @Override
    protected boolean restoreGame() {
        GameSaveManager.SaveRecord r = GameSaveManager.load(prefs, MODE);
        if (r == null) return false;
        if (e.restore(r.payload)) return true;
        String migrated = LegacySaveMigrator.enginePayload(prefs, MODE, r.payload);
        if (migrated != null && e.restore(migrated)) {
            GameSaveManager.save(prefs, MODE, 2, r.ai, migrated);
            return true;
        }
        return false;
    }
}
