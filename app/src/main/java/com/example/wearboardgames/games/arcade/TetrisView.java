package com.example.wearboardgames;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;

import java.util.Arrays;

/**
 * Standalone Tetris renderer/engine supporting both Classic mode and Troll Custom-Piece mode
 * (恶搞版：手动多选只刷哪些方块 I/O/T/S/Z/J/L).
 */
public final class TetrisView extends BaseGameView {
    private static final int MODE = GameModes.BLOCK_DROP;
    public static final String PREF_LAUNCH_TROLL = "tetris_launch_troll";
    private static final String PREF_PIECE_MASK = "tetris_troll_piece_mask";

    private static final int W = 10, H = 16;
    private static final int[][] MASKS = {
            {0x0F00,0x2222,0x00F0,0x4444}, // 0: I
            {0x0660,0x0660,0x0660,0x0660}, // 1: O
            {0x0E40,0x4C40,0x4E00,0x4640}, // 2: T
            {0x06C0,0x8C40,0x06C0,0x8C40}, // 3: S
            {0x0C60,0x4C80,0x0C60,0x4C80}, // 4: Z
            {0x08E0,0x6440,0x0E20,0x44C0}, // 5: J
            {0x02E0,0x4460,0x0E80,0xC440}  // 6: L
    };
    private static final String[] NAMES = { "I", "O", "T", "S", "Z", "J", "L" };
    private static final int[] COLORS = {
            Color.TRANSPARENT, 0xff58d2ef, 0xffffda5b,
            0xffc17eff, 0xff5bdc95, 0xffff7080,
            0xff6997ff, 0xffffa65b
    };

    private final int[][] board = new int[H][W];
    private boolean trollMode;
    private int pieceMask = 0x7F;
    private boolean selectorVisible;

    private int type, nextType = -1, holdType = -1, rotation, pieceX, pieceY, score, lines, combo = -1;
    private long nextTick, spawnAnimStart, lineFlashUntil, pieceMoveAnimStart;
    private float pieceMoveFromY;
    private boolean over, paused, holdUsed;
    private final RectF holdRect = new RectF();
    private final RectF nextRect = new RectF();
    private long groundedAt;
    private int lockResets;
    private final RectF cellRect = new RectF();
    private final RectF frameRect = new RectF();
    private boolean sideControlGesture;

    // Troll piece selector UI rects
    private final RectF[] pickerRects = new RectF[7];
    private final RectF presetIRect = new RectF();
    private final RectF presetAllRect = new RectF();
    private final RectF startPlayRect = new RectF();

    public TetrisView(Context context) {
        super(context);
        for (int i = 0; i < 7; i++) pickerRects[i] = new RectF();
    }

    public static boolean supportsMode(int mode) { return mode == MODE; }
    @Override protected int gameMode() { return MODE; }
    @Override public boolean keepsScreenOn() { return true; }
    @Override protected void onGamePause() { if (!over) paused = true; }
    @Override protected void onGameResume() {
        if (trollMode && !selectorVisible && !over) {
            paused = false;
            nextTick = now() + dropDelay();
        }
    }

    @Override protected boolean onGameRotary(float delta) {
        if (over || paused || selectorVisible) return false;
        return move(delta > 0f ? 1 : -1);
    }

    @Override protected String primaryActionLabel() {
        if (trollMode) return "选方块 (" + enabledCount() + "/7)";
        return paused ? "继续" : "暂停";
    }

    @Override protected void onPrimaryAction() {
        if (trollMode) {
            selectorVisible = true;
            paused = true;
            haptic(HapticFeedbackConstants.CLOCK_TICK);
            invalidate();
            return;
        }
        paused = !paused;
        nextTick = now() + dropDelay();
        groundedAt = 0;
        haptic(HapticFeedbackConstants.CLOCK_TICK);
    }

    private int sanitizeMask(int m) {
        int clean = m & 0x7F;
        return clean == 0 ? 0x01 : clean;
    }

    private int enabledCount() {
        return Integer.bitCount(pieceMask & 0x7F);
    }

    private String enabledLabel() {
        if ((pieceMask & 0x7F) == 0x7F) return "全7种";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            if (((pieceMask >> i) & 1) != 0) sb.append(NAMES[i]);
        }
        return sb.toString();
    }

    @Override protected void resetGame() {
        trollMode = prefs.getBoolean(PREF_LAUNCH_TROLL, false);
        pieceMask = trollMode ? sanitizeMask(prefs.getInt(PREF_PIECE_MASK, 0x7F)) : 0x7F;
        for (int[] row : board) Arrays.fill(row, 0);
        score = lines = 0;
        combo = -1;
        nextType = -1;
        holdType = -1;
        over = holdUsed = false;
        paused = trollMode;
        selectorVisible = trollMode;
        sideControlGesture = false;
        lineFlashUntil = 0;
        spawnPiece();
    }

    @Override protected void drawGame(Canvas c) {
        if (trollMode && selectorVisible) {
            drawSelectorOverlay(c);
            return;
        }
        update();
        int level = lines / 10 + 1;
        String title = trollMode ? "恶搞方块" : "俄罗斯方块";
        String state = over
                ? "结束 · " + score + " 分"
                : paused ? (trollMode ? "已暂停 · 池:" + enabledLabel() : "已暂停")
                : trollMode ? ("池:" + enabledLabel() + " · " + score + "分 · " + lines + "行")
                : ("得分 " + score + " · Lv." + level + " · " + lines + " 行");
        drawHeader(c, title, state);
        RectF area = gamePanel(roundScreen ? .255f : .285f);
        float cell = Math.min(area.width() / W, area.height() / H);
        float bw = cell * W, bh = cell * H;
        float left = getWidth() / 2f - bw / 2f;
        float top = area.top + Math.max(0, (area.height() - bh) * .30f);
        frameRect.set(left - cell * .30f, top - cell * .22f, left + bw + cell * .30f, top + bh + cell * .22f);
        RectF frame = frameRect;
        p.setColor(Color.rgb(20, 24, 31));
        c.drawRoundRect(frame, cell * .65f, cell * .65f, p);
        drawSidePanel(c, frame, cell);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, cell * .035f));
        p.setColor(Color.rgb(40, 46, 56));
        for (int i = 1; i < W; i++) c.drawLine(left + i * cell, top, left + i * cell, top + bh, p);
        for (int i = 1; i < H; i++) c.drawLine(left, top + i * cell, left + bw, top + i * cell, p);
        p.setStyle(Paint.Style.FILL);

        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            int value = board[y][x];
            if (value != 0) drawCell(c, left + x * cell, top + y * cell, cell, COLORS[value], 1f);
        }

        if (!over) {
            int ghostY = pieceY;
            while (fits(pieceX, ghostY + 1, rotation)) ghostY++;
            drawPiece(c, left, top, cell, pieceX, ghostY, rotation, Color.argb(74, 220, 230, 240), 1f);
            float anim = animationsEnabled() ? clamp((now() - spawnAnimStart) / 150f, 0f, 1f) : 1f;
            float scale = .78f + .22f * (1f - (1f - anim) * (1f - anim));
            float moveT = animationsEnabled() ? clamp((now() - pieceMoveAnimStart) / 125f, 0f, 1f) : 1f;
            float visualY = pieceMoveAnimStart == 0 ? pieceY : pieceMoveFromY + (pieceY - pieceMoveFromY) * (1f - (1f - moveT) * (1f - moveT));
            drawPiece(c, left, top, cell, pieceX, visualY, rotation, COLORS[type + 1], scale);
            if (moveT < 1f) animateNext();
        }

        long time = now();
        if (animationsEnabled() && time < lineFlashUntil) {
            float alpha = (lineFlashUntil - time) / 180f;
            p.setColor(Color.argb((int)(85 * clamp(alpha, 0, 1)), 255, 255, 255));
            c.drawRoundRect(frame, cell * .65f, cell * .65f, p);
            animateNext();
        }
        if (animationsEnabled() && !paused && time - spawnAnimStart < 150) animateNext();
        if (paused && !over) {
            p.setColor(Color.argb(165, 0, 0, 0));
            c.drawRoundRect(frame, cell * .65f, cell * .65f, p);
            text(c, trollMode ? "轻点继续" : "暂停", frame.centerX(), frame.centerY() + s() * .018f,
                    s() * (trollMode ? .042f : .055f), themeText(), true, Paint.Align.CENTER);
        }
    }

    private void layoutSelector() {
        RectF area = gamePanel(roundScreen ? .09f : .06f);
        float gap = dp(5);
        float row1Top = area.top + dp(6);
        float tileH = Math.min(dp(44), area.height() * 0.30f);
        float tileW4 = (area.width() - gap * 3f) / 4f;
        for (int i = 0; i < 4; i++) {
            float l = area.left + i * (tileW4 + gap);
            pickerRects[i].set(l, row1Top, l + tileW4, row1Top + tileH);
        }
        float row2Top = row1Top + tileH + gap;
        float row2W = tileW4 * 3f + gap * 2f;
        float row2Left = area.centerX() - row2W / 2f;
        for (int i = 0; i < 3; i++) {
            float l = row2Left + i * (tileW4 + gap);
            pickerRects[4 + i].set(l, row2Top, l + tileW4, row2Top + tileH);
        }
        float btnTop = row2Top + tileH + dp(9);
        float btnH = Math.max(dp(28), Math.min(dp(34), area.bottom - btnTop - dp(4)));
        float totalW = area.width();
        float smallW = (totalW - gap * 2f) * 0.28f;
        presetIRect.set(area.left, btnTop, area.left + smallW, btnTop + btnH);
        presetAllRect.set(presetIRect.right + gap, btnTop, presetIRect.right + gap + smallW, btnTop + btnH);
        startPlayRect.set(presetAllRect.right + gap, btnTop, area.right, btnTop + btnH);
    }

    private void drawSelectorOverlay(Canvas c) {
        drawHeader(c, "自选刷块池", "多选要刷出的方块 (" + enabledCount() + "/7)");
        layoutSelector();
        for (int i = 0; i < 7; i++) {
            RectF r = pickerRects[i];
            boolean on = ((pieceMask >> i) & 1) != 0;
            p.setStyle(Paint.Style.FILL);
            p.setColor(on ? themeSurfaceHigh() : Color.argb(140, 26, 30, 38));
            c.drawRoundRect(r, dp(10), dp(10), p);

            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(on ? dp(1.8f) : dp(0.8f));
            p.setColor(on ? COLORS[i + 1] : Color.argb(65, 255, 255, 255));
            c.drawRoundRect(r, dp(10), dp(10), p);
            p.setStyle(Paint.Style.FILL);

            float mini = Math.min(r.width() * 0.16f, r.height() * 0.17f);
            int color = on ? COLORS[i + 1] : Color.argb(95, Color.red(COLORS[i + 1]), Color.green(COLORS[i + 1]), Color.blue(COLORS[i + 1]));
            drawMiniColored(c, i, r.centerX(), r.centerY() - dp(3), mini, color);
            text(c, NAMES[i], r.centerX(), r.bottom - dp(4), s() * 0.020f,
                    on ? themeText() : themeMuted(), true, Paint.Align.CENTER);
        }

        drawActionChip(c, presetIRect, "仅I条", themeSurfaceHigh(), themeText());
        drawActionChip(c, presetAllRect, "全选", themeSurfaceHigh(), themeText());
        drawActionChip(c, startPlayRect, "开玩 ▶", themePrimary(), Color.rgb(12, 16, 22));
    }

    private void drawActionChip(Canvas c, RectF r, String label, int bg, int fg) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(bg);
        c.drawRoundRect(r, r.height() / 2f, r.height() / 2f, p);
        textFit(c, label, r.centerX(), r.centerY() + r.height() * 0.14f,
                r.height() * 0.36f, fg, true, Paint.Align.CENTER, r.width() * 0.86f);
    }

    private void drawSidePanel(Canvas c, RectF frame, float cell) {
        float marginX = roundScreen ? Math.max(dp(8), s() * .032f) : dp(3);
        float chipW = Math.max(dp(30), Math.min(s() * .16f, frame.left - marginX - dp(4)));
        float chipH = Math.max(dp(40), s() * .15f);
        float chipTop = frame.centerY() - chipH * 0.55f;
        holdRect.set(marginX, chipTop, marginX + chipW, chipTop + chipH);
        nextRect.set(getWidth() - marginX - chipW, chipTop, getWidth() - marginX, chipTop + chipH);
        p.setColor(themeSurfaceHigh());
        c.drawRoundRect(holdRect, dp(10), dp(10), p);
        c.drawRoundRect(nextRect, dp(10), dp(10), p);
        text(c, "HOLD", holdRect.centerX(), holdRect.top + dp(12), s() * .016f, themeMuted(), true, Paint.Align.CENTER);
        text(c, "NEXT", nextRect.centerX(), nextRect.top + dp(12), s() * .016f, themeMuted(), true, Paint.Align.CENTER);
        if (holdType >= 0) drawMiniColored(c, holdType, holdRect.centerX(), holdRect.centerY() + dp(6), Math.min(cell * .55f, dp(7)), COLORS[holdType + 1]);
        if (nextType >= 0) drawMiniColored(c, nextType, nextRect.centerX(), nextRect.centerY() + dp(6), Math.min(cell * .55f, dp(7)), COLORS[nextType + 1]);
        if (combo > 0) text(c, "COMBO ×" + (combo + 1), frame.centerX(), frame.top - dp(5), s() * .017f, themeSecondary(), true, Paint.Align.CENTER);
    }

    private void drawMiniColored(Canvas c, int pieceType, float cx, float cy, float mini, int color) {
        int mask = MASKS[pieceType][0];
        float left = cx - mini * 2f, top = cy - mini * 2f;
        p.setColor(color);
        for (int y = 0; y < 4; y++) for (int x = 0; x < 4; x++) if (maskCell(mask, x, y)) {
            cellRect.set(left + x * mini + 0.8f, top + y * mini + 0.8f, left + (x + 1) * mini - 0.8f, top + (y + 1) * mini - 0.8f);
            c.drawRoundRect(cellRect, mini * .18f, mini * .18f, p);
        }
    }

    private void drawPiece(Canvas c, float left, float top, float cell, int px0, float py0, int rot, int color, float scale) {
        int mask = MASKS[type][rot & 3];
        for (int py = 0; py < 4; py++) for (int px = 0; px < 4; px++) if (maskCell(mask, px, py)) {
            int x = px0 + px; float y = py0 + py;
            if (y >= 0 && x >= 0 && x < W && y < H) drawCell(c, left + x * cell, top + y * cell, cell, color, scale);
        }
    }

    private void drawCell(Canvas c, float l, float t, float cell, int color, float scale) {
        float inset = Math.max(1f, cell * (.075f + (1f - scale) * .30f));
        float cx = l + cell / 2f, cy = t + cell / 2f, half = (cell / 2f - inset) * scale;
        cellRect.set(cx - half, cy - half, cx + half, cy + half);
        p.setColor(color);
        c.drawRoundRect(cellRect, cell * .16f, cell * .16f, p);
        if (richEffectsEnabled() && Color.alpha(color) > 100) {
            p.setColor(Color.argb(58, 255, 255, 255));
            cellRect.set(cx - half + cell * .09f, cy - half + cell * .08f, cx + half - cell * .09f, cy - half + cell * .18f);
            c.drawRoundRect(cellRect, cell * .06f, cell * .06f, p);
        }
    }

    private boolean maskCell(int mask, int x, int y) {
        int bit = 15 - (y * 4 + x);
        return bit >= 0 && ((mask >> bit) & 1) == 1;
    }

    private boolean fits(int x, int y, int rot) {
        int mask = MASKS[type][rot & 3];
        for (int py = 0; py < 4; py++) for (int px = 0; px < 4; px++) if (maskCell(mask, px, py)) {
            int bx = x + px, by = y + py;
            if (bx < 0 || bx >= W || by >= H) return false;
            if (by >= 0 && board[by][bx] != 0) return false;
        }
        return true;
    }

    private int randomType() {
        if (!trollMode) return (int)(Math.random() * MASKS.length);
        int m = sanitizeMask(pieceMask);
        int count = Integer.bitCount(m);
        int pick = (int)(Math.random() * count);
        for (int i = 0; i < 7; i++) {
            if (((m >> i) & 1) != 0) {
                if (pick == 0) return i;
                pick--;
            }
        }
        return 0;
    }

    private void spawnPiece() {
        if (nextType < 0 || (trollMode && ((pieceMask >> nextType) & 1) == 0)) nextType = randomType();
        type = nextType;
        nextType = randomType();
        rotation = 0;
        pieceX = 3;
        pieceY = -1;
        holdUsed = false;
        groundedAt = 0;
        lockResets = 0;
        pieceMoveFromY = pieceY; pieceMoveAnimStart = 0;
        nextTick = now() + dropDelay();
        spawnAnimStart = now();
        if (!fits(pieceX, pieceY, rotation)) {
            over = true;
            GameStats.recordMaxMetric(prefs, gameMode(), "level", lines / 10 + 1);
            GameStats.recordMaxMetric(prefs, gameMode(), "lines", lines);
            finishRound(-1, "堆到顶部了", "得分 " + score + " · 消除 " + lines + " 行", score);
        }
    }

    private long dropDelay() { return TetrisTiming.dropDelay(lines); }

    private void update() {
        if (over || paused || selectorVisible) return;
        long time = now();
        if (!fits(pieceX, pieceY + 1, rotation)) {
            if (groundedAt == 0) groundedAt = time;
            if (time - groundedAt >= TetrisTiming.LOCK_DELAY) { lockPiece(); return; }
        } else groundedAt = 0;
        if (time >= nextTick) {
            step();
            nextTick = time + dropDelay();
        }
        invalidateSoon(groundedAt == 0 ? Math.max(16, nextTick - time) : Math.max(16, Math.min(nextTick - time, TetrisTiming.LOCK_DELAY - (time - groundedAt))));
    }

    private void step() {
        if (fits(pieceX, pieceY + 1, rotation)) { pieceMoveFromY = pieceY; pieceY++; pieceMoveAnimStart = now(); }
        else if (groundedAt == 0) groundedAt = now();
    }

    private void lockPiece() {
        int mask = MASKS[type][rotation & 3];
        for (int py = 0; py < 4; py++) for (int px = 0; px < 4; px++) if (maskCell(mask, px, py)) {
            int bx = pieceX + px, by = pieceY + py;
            if (by >= 0 && by < H && bx >= 0 && bx < W) board[by][bx] = type + 1;
        }
        int cleared = 0;
        for (int y = H - 1; y >= 0; y--) {
            boolean full = true;
            for (int x = 0; x < W; x++) if (board[y][x] == 0) { full = false; break; }
            if (full) {
                cleared++;
                for (int yy = y; yy > 0; yy--) System.arraycopy(board[yy - 1], 0, board[yy], 0, W);
                Arrays.fill(board[0], 0);
                y++;
            }
        }
        if (cleared > 0) {
            combo++;
            int level = lines / 10 + 1;
            lines += cleared;
            int gained = new int[]{0, 100, 300, 500, 800}[cleared] * level + Math.max(0, combo) * 50;
            score += gained;
            showScorePopup(combo > 0 ? "+" + gained + " · COMBO ×" + (combo + 1) : "+" + gained);
            GameStats.recordMaxMetric(prefs, gameMode(), "level", lines / 10 + 1);
            GameStats.recordMaxMetric(prefs, gameMode(), "lines", lines);
            lineFlashUntil = now() + 180;
            haptic(cleared == 4 ? HapticFeedbackConstants.LONG_PRESS : HapticFeedbackConstants.CONFIRM);
            sound(cleared >= 2 ? SoundManager.CLEAR : SoundManager.SCORE);
        } else combo = -1;
        spawnPiece();
    }

    private boolean move(int dx) {
        if (!over && fits(pieceX + dx, pieceY, rotation)) { pieceX += dx; resetLockDelay(); return true; }
        return false;
    }

    private boolean rotate() {
        int next = (rotation + 1) & 3;
        if (fits(pieceX, pieceY, next)) { rotation = next; resetLockDelay(); return true; }
        if (fits(pieceX - 1, pieceY, next)) { pieceX--; rotation = next; resetLockDelay(); return true; }
        if (fits(pieceX + 1, pieceY, next)) { pieceX++; rotation = next; resetLockDelay(); return true; }
        return false;
    }

    private void hardDrop() {
        if (over || paused || selectorVisible) return;
        int dropped = 0;
        while (fits(pieceX, pieceY + 1, rotation)) { pieceY++; dropped++; }
        score += dropped * 2;
        lockPiece();
    }

    private void softDrop() {
        if (over || paused || selectorVisible) return;
        if (fits(pieceX, pieceY + 1, rotation)) { pieceY++; score++; pieceMoveFromY = pieceY - 1; pieceMoveAnimStart = now(); }
        else if (groundedAt == 0) groundedAt = now();
    }

    private void holdPiece() {
        if (over || paused || selectorVisible || holdUsed) return;
        int current = type;
        if (holdType < 0) {
            holdType = current;
            spawnPiece();
        } else {
            type = holdType; holdType = current; rotation = 0; pieceX = 3; pieceY = -1;
            groundedAt = 0; lockResets = 0; pieceMoveAnimStart = 0; pieceMoveFromY = pieceY;
            spawnAnimStart = now(); nextTick = now() + dropDelay();
            if (!fits(pieceX, pieceY, rotation)) {
                over = true;
                GameStats.recordMaxMetric(prefs, gameMode(), "level", lines / 10 + 1);
                GameStats.recordMaxMetric(prefs, gameMode(), "lines", lines);
                finishRound(-1, "无法换入方块", "得分 " + score, score);
            }
        }
        holdUsed = true;
        haptic(HapticFeedbackConstants.CLOCK_TICK);
    }

    private boolean containsWithMinTouch(RectF r, float x, float y) {
        float min = dp(44), ex = Math.max(0f, (min - r.width()) / 2f), ey = Math.max(0f, (min - r.height()) / 2f);
        return x >= r.left - ex && x <= r.right + ex && y >= r.top - ey && y <= r.bottom + ey;
    }

    private boolean inHoldZone(float x, float y) { return containsWithMinTouch(holdRect, x, y); }
    private void resetLockDelay() { if (groundedAt != 0 && lockResets++ < 8) groundedAt = now(); }

    @Override protected void onGameTouchDown(float x, float y) {
        sideControlGesture = !selectorVisible && inHoldZone(x, y);
    }

    @Override protected void onGameTap(float x, float y) {
        if (trollMode && selectorVisible) {
            layoutSelector();
            for (int i = 0; i < 7; i++) {
                if (pickerRects[i].contains(x, y)) {
                    int bit = 1 << i;
                    if ((pieceMask & bit) != 0) {
                        if (enabledCount() <= 1) {
                            haptic(HapticFeedbackConstants.REJECT);
                            showScorePopup("至少保留 1 种方块");
                            invalidate();
                            return;
                        }
                        pieceMask &= ~bit;
                    } else {
                        pieceMask |= bit;
                    }
                    prefs.edit().putInt(PREF_PIECE_MASK, pieceMask).commit();
                    haptic(HapticFeedbackConstants.CLOCK_TICK);
                    sound(SoundManager.CLICK);
                    invalidate();
                    return;
                }
            }
            if (presetIRect.contains(x, y)) {
                pieceMask = 0x01;
                prefs.edit().putInt(PREF_PIECE_MASK, pieceMask).commit();
                haptic(HapticFeedbackConstants.CONFIRM);
                showScorePopup("已选：仅刷长条 I");
                invalidate();
                return;
            }
            if (presetAllRect.contains(x, y)) {
                pieceMask = 0x7F;
                prefs.edit().putInt(PREF_PIECE_MASK, pieceMask).commit();
                haptic(HapticFeedbackConstants.CONFIRM);
                showScorePopup("已全选 7 种方块");
                invalidate();
                return;
            }
            if (startPlayRect.contains(x, y)) {
                selectorVisible = false;
                paused = false;
                if (((pieceMask >> nextType) & 1) == 0) nextType = randomType();
                if (pieceY <= 0 && ((pieceMask >> type) & 1) == 0) {
                    type = randomType();
                    rotation = 0;
                }
                nextTick = now() + dropDelay();
                haptic(HapticFeedbackConstants.CONFIRM);
                sound(SoundManager.SCORE);
                invalidate();
                return;
            }
            return;
        }
        if (over) { sideControlGesture = false; return; }
        if (paused) {
            if (trollMode) {
                paused = false;
                nextTick = now() + dropDelay();
                haptic(HapticFeedbackConstants.CLOCK_TICK);
                invalidate();
            }
            sideControlGesture = false;
            return;
        }
        if (inHoldZone(x, y)) { holdPiece(); sideControlGesture = false; invalidate(); return; }
        boolean changed = rotate();
        if (changed) haptic(HapticFeedbackConstants.CLOCK_TICK);
        sideControlGesture = false;
        invalidate();
    }

    @Override protected void onGameSwipe(float dx, float dy) {
        if (selectorVisible) return;
        if (sideControlGesture) { sideControlGesture = false; return; }
        if (over || paused) return;
        boolean changed = false;
        if (Math.abs(dy) > Math.abs(dx)) {
            if (dy > s() * .35f) { hardDrop(); changed = true; }
            else if (dy > 0) { softDrop(); changed = true; }
        } else changed = move(dx > 0 ? 1 : -1);
        if (changed) haptic(HapticFeedbackConstants.CLOCK_TICK);
        invalidate();
    }

    @Override protected void saveGame() {
        if (over) { clearSavedGameIfMine(); return; }
        TetrisStateCodec.State state = new TetrisStateCodec.State();
        for (int yy = 0; yy < H; yy++) System.arraycopy(board[yy], 0, state.board[yy], 0, W);
        state.score = score; state.lines = lines; state.type = type; state.rotation = rotation;
        state.x = pieceX; state.y = pieceY; state.nextType = nextType; state.holdType = holdType;
        state.combo = combo; state.holdUsed = holdUsed; state.paused = paused;
        String encoded = TetrisStateCodec.encode(state);
        String payload = trollMode ? ("T" + pieceMask + "#" + encoded) : encoded;
        GameSaveManager.save(prefs, MODE, TetrisStateCodec.VERSION, false, payload);
    }

    @Override protected boolean restoreGame() {
        GameSaveManager.SaveRecord record = GameSaveManager.load(prefs, MODE);
        if (record == null || record.payload == null) return false;
        if (record.version >= TetrisStateCodec.VERSION) {
            String raw = record.payload;
            boolean restoredTroll = false;
            int restoredMask = 0x7F;
            String body = raw;
            if (raw.startsWith("T")) {
                int sep = raw.indexOf('#');
                if (sep > 1) {
                    try {
                        restoredMask = sanitizeMask(Integer.parseInt(raw.substring(1, sep)));
                        restoredTroll = true;
                        body = raw.substring(sep + 1);
                    } catch (NumberFormatException ignored) { }
                }
            }
            TetrisStateCodec.State state = TetrisStateCodec.decode(body);
            if (state == null) return false;
            for (int yy = 0; yy < H; yy++) System.arraycopy(state.board[yy], 0, board[yy], 0, W);
            trollMode = restoredTroll;
            pieceMask = restoredMask;
            selectorVisible = false;
            score = state.score; lines = state.lines; type = state.type; rotation = state.rotation;
            pieceX = state.x; pieceY = state.y; nextType = state.nextType; holdType = state.holdType;
            combo = state.combo; holdUsed = state.holdUsed; paused = !trollMode && state.paused; over = false;
            if (!fits(pieceX, pieceY, rotation)) return false;
            finishRestoreTiming();
            return true;
        }
        return restoreLegacyV3(record.payload);
    }

    private boolean restoreLegacyV3(String payload) {
        String[] values = (payload == null ? "" : payload).split(",");
        if (values.length != W * H) return false;
        int[][] restored = new int[H][W];
        try {
            int k = 0;
            for (int yy = 0; yy < H; yy++) for (int xx = 0; xx < W; xx++) {
                int v = Integer.parseInt(values[k++]);
                if (v < 0 || v > MASKS.length) return false;
                restored[yy][xx] = v;
            }
            int restoredType = prefs.getInt("block_type", 0), restoredRot = prefs.getInt("block_rot", 0);
            int restoredX = prefs.getInt("block_x", 3), restoredY = prefs.getInt("block_y", -1);
            if (restoredType < 0 || restoredType >= MASKS.length || restoredRot < 0 || restoredRot > 3 || restoredX < -3 || restoredX >= W || restoredY < -4 || restoredY >= H) return false;
            for (int yy = 0; yy < H; yy++) System.arraycopy(restored[yy], 0, board[yy], 0, W);
            trollMode = false; pieceMask = 0x7F; selectorVisible = false;
            type = restoredType; rotation = restoredRot; pieceX = restoredX; pieceY = restoredY;
            score = Math.max(0, prefs.getInt("save_aux", 0)); lines = Math.max(0, prefs.getInt("save_aux2", 0)); over = false;
            nextType = prefs.getInt("block_next", randomType()); if (nextType < 0 || nextType >= MASKS.length) nextType = randomType();
            holdType = prefs.getInt("block_hold", -1); if (holdType < -1 || holdType >= MASKS.length) holdType = -1;
            combo = Math.max(-1, prefs.getInt("block_combo", -1)); holdUsed = prefs.getBoolean("block_hold_used", false); paused = prefs.getBoolean("block_paused", false);
            if (!fits(pieceX, pieceY, rotation)) return false;
            finishRestoreTiming();
            return true;
        } catch (RuntimeException ex) { return false; }
    }

    private void finishRestoreTiming() {
        groundedAt = 0; lockResets = 0;
        nextTick = now() + dropDelay(); spawnAnimStart = now(); pieceMoveFromY = pieceY; pieceMoveAnimStart = 0;
    }
}
