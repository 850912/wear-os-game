package com.example.wearboardgames;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;

/**
 * Clean 9x9 Maze Escape view with glowing exit beacon and multi-slot save support.
 */
public final class MazeView extends BaseGameView {
    private static final int MODE = GameModes.MAZE;
    private final MazeEngine e = new MazeEngine();

    public MazeView(Context context) {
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
        return gamePanel(roundScreen ? 0.12f : 0.09f);
    }

    @Override
    protected void resetGame() {
        e.reset();
    }

    @Override
    protected void drawGame(Canvas c) {
        RectF b = board();
        drawHeader(c, "迷宫逃脱", "滑动移动 · " + e.moves() + " 步");
        panel(c, b);

        float cell = Math.min(b.width(), b.height()) / 9f;
        float size = cell * 9f;
        float left = b.centerX() - size / 2f;
        float top = b.centerY() - size / 2f;

        p.setStyle(Paint.Style.STROKE);
        p.setColor(Color.rgb(112, 126, 145));
        p.setStrokeWidth(dp(1.5f));
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 81; i++) {
            int x = i % 9;
            int y = i / 9;
            int w = e.walls(i);
            float l = left + x * cell;
            float t = top + y * cell;
            if ((w & 1) != 0) c.drawLine(l, t, l + cell, t, p);
            if ((w & 2) != 0) c.drawLine(l + cell, t, l + cell, t + cell, p);
            if ((w & 4) != 0) c.drawLine(l, t + cell, l + cell, t + cell, p);
            if ((w & 8) != 0) c.drawLine(l, t, l, t + cell, p);
        }

        // Glowing exit portal
        p.setStyle(Paint.Style.FILL);
        float ex = left + 8.5f * cell;
        float ey = top + 8.5f * cell;
        p.setColor(Color.argb(65, Color.red(GOOD), Color.green(GOOD), Color.blue(GOOD)));
        c.drawCircle(ex, ey, cell * 0.38f, p);
        p.setColor(GOOD);
        c.drawCircle(ex, ey, cell * 0.24f, p);

        // Player orb
        int pos = e.player();
        float px = left + (pos % 9 + 0.5f) * cell;
        float py = top + (pos / 9 + 0.5f) * cell;
        p.setColor(Color.argb(70, Color.red(themePrimary()), Color.green(themePrimary()), Color.blue(themePrimary())));
        c.drawCircle(px, py, cell * 0.40f, p);
        p.setColor(themePrimary());
        c.drawCircle(px, py, cell * 0.28f, p);
    }

    @Override
    protected void onGameSwipe(float dx, float dy) {
        int dir = Math.abs(dx) > Math.abs(dy) ? (dx > 0 ? 1 : 3) : (dy > 0 ? 2 : 0);
        if (e.move(dir)) {
            haptic(HapticFeedbackConstants.CLOCK_TICK);
            if (e.won()) {
                finishRound(1, "找到出口！", "用了 " + e.moves() + " 步", e.moves());
            }
            invalidate();
        }
    }

    @Override
    protected void saveGame() {
        if (e.won()) {
            clearSavedGameIfMine();
            return;
        }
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
