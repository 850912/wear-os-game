package com.example.wearboardgames;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;

/**
 * Clean 5x5 Mini Minesweeper view with color-coded neighbor numbers, mine spikes, and multi-slot saves.
 */
public final class MinesView extends BaseGameView {
    private static final int MODE = GameModes.MINI_MINES;
    private static final int[] NUM_COLORS = {
            Color.TRANSPARENT, 0xFF66C7FF, 0xFF68DB9F, 0xFFFFD54F, 0xFFFF767F, 0xFFC9A6FF
    };

    private final MinesEngine e = new MinesEngine();
    private final RectF cellRect = new RectF();

    public MinesView(Context context) {
        super(context);
    }

    public static boolean supportsMode(int mode) {
        return mode == MODE;
    }

    @Override
    protected int gameMode() {
        return MODE;
    }

    private RectF board() {
        return gamePanel(roundScreen ? 0.15f : 0.11f);
    }

    @Override
    protected void resetGame() {
        e.reset();
    }

    @Override
    protected void drawGame(Canvas c) {
        RectF b = board();
        drawHeader(c, "迷你扫雷", e.over() ? (e.won() ? "排雷成功" : "踩到地雷") : "已打开 " + e.opened() + " / 20");
        panel(c, b);

        float gap = dp(3f);
        float cell = (Math.min(b.width(), b.height()) - gap * 4f) / 5f;
        float size = cell * 5f + gap * 4f;
        float left = b.centerX() - size / 2f;
        float top = b.centerY() - size / 2f;

        for (int y = 0; y < 5; y++) {
            for (int x = 0; x < 5; x++) {
                float cx0 = left + x * (cell + gap);
                float cy0 = top + y * (cell + gap);
                cellRect.set(cx0, cy0, cx0 + cell, cy0 + cell);
                boolean open = e.isOpen(x, y);
                p.setStyle(Paint.Style.FILL);
                p.setColor(open ? Color.rgb(42, 49, 60) : themeSurfaceHigh());
                c.drawRoundRect(cellRect, dp(6f), dp(6f), p);
                if (!open && richEffectsEnabled()) {
                    p.setColor(Color.argb(40, 255, 255, 255));
                    c.drawRoundRect(cellRect.left + dp(3f), cellRect.top + dp(2f),
                            cellRect.right - dp(3f), cellRect.top + dp(5f), dp(2f), dp(2f), p);
                }
                if (open) {
                    if (e.isMine(x, y)) {
                        float mx = cellRect.centerX(), my = cellRect.centerY(), mr = cell * 0.24f;
                        p.setColor(BAD);
                        c.drawCircle(mx, my, mr, p);
                        p.setStyle(Paint.Style.STROKE);
                        p.setStrokeWidth(dp(1.6f));
                        c.drawLine(mx - mr * 1.4f, my, mx + mr * 1.4f, my, p);
                        c.drawLine(mx, my - mr * 1.4f, mx, my + mr * 1.4f, p);
                        p.setStyle(Paint.Style.FILL);
                    } else {
                        int n = e.neighbors(x, y);
                        if (n > 0) {
                            int col = n < NUM_COLORS.length ? NUM_COLORS[n] : themePrimary();
                            text(c, String.valueOf(n), cellRect.centerX(), cellRect.centerY() + cell * 0.14f,
                                    cell * 0.42f, col, true, Paint.Align.CENTER);
                        }
                    }
                }
            }
        }
    }

    @Override
    protected void onGameTap(float x, float y) {
        if (e.over()) return;
        RectF b = board();
        float gap = dp(3f);
        float cell = (Math.min(b.width(), b.height()) - gap * 4f) / 5f;
        float size = cell * 5f + gap * 4f;
        float left = b.centerX() - size / 2f;
        float top = b.centerY() - size / 2f;
        int gx = (int) ((x - left) / (cell + gap));
        int gy = (int) ((y - top) / (cell + gap));
        if (gx < 0 || gx >= 5 || gy < 0 || gy >= 5) return;
        if (e.open(gx, gy)) {
            haptic(HapticFeedbackConstants.CLOCK_TICK);
            if (e.over()) {
                finishRound(e.won() ? 1 : -1, e.won() ? "排雷成功！" : "踩到地雷",
                        e.won() ? "全部安全格已打开" : "重新开始再试一次", e.opened());
            }
            invalidate();
        }
    }

    @Override
    protected void saveGame() {
        if (e.over()) {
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
