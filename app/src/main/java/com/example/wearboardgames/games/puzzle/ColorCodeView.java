package com.example.wearboardgames;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import java.util.Random;

/**
 * 4-slot jewel-tone Mastermind logic puzzle ("色彩破译") tailored for Wear OS.
 * Tap any of the 4 active slots (or turn the crown) to cycle through 6 distinct colors,
 * then press "提交" to receive exact (●) and color-only (○) deduction clues.
 */
public final class ColorCodeView extends BaseGameView {
    private static final int MODE = GameModes.COLOR_CODE;
    private static final int CODE_LEN = 4;
    private static final int MAX_TRIES = 6;
    private static final int[] PALETTE = {
            0xFF5EC2FF, // Sky Blue
            0xFF68DB9F, // Mint Emerald
            0xFFFFD54F, // Amber Gold
            0xFFFF7A8A, // Coral Rose
            0xFFC9A6FF, // Soft Violet
            0xFFFF9E64, // Warm Tangerine
    };

    private final Random rng = new Random();
    private final int[] secret = new int[CODE_LEN];
    private final int[][] guesses = new int[MAX_TRIES][CODE_LEN];
    private final int[] exactCounts = new int[MAX_TRIES];
    private final int[] colorCounts = new int[MAX_TRIES];
    private final int[] current = new int[CODE_LEN];
    private final RectF[] slotRects = { new RectF(), new RectF(), new RectF(), new RectF() };
    private final RectF rowBg = new RectF();

    private int tryCount;
    private int selectedSlot;
    private boolean over;
    private boolean won;

    public ColorCodeView(Context context) {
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

    @Override
    protected String primaryActionLabel() {
        return over ? null : "提交";
    }

    @Override
    protected boolean showInlinePrimaryAction() {
        return true;
    }

    @Override
    protected void onPrimaryAction() {
        submitGuess();
    }

    @Override
    protected void resetGame() {
        int dailySeed = DailyChallenge.consumePendingSeed(prefs, MODE);
        Random r = dailySeed >= 0 ? new Random(dailySeed * 1315423911L + 7919L) : rng;
        for (int i = 0; i < CODE_LEN; i++) {
            secret[i] = r.nextInt(PALETTE.length);
            current[i] = i % PALETTE.length;
        }
        tryCount = 0;
        selectedSlot = 0;
        over = false;
        won = false;
    }

    private void submitGuess() {
        if (over || tryCount >= MAX_TRIES) return;
        System.arraycopy(current, 0, guesses[tryCount], 0, CODE_LEN);

        boolean[] secUsed = new boolean[CODE_LEN];
        boolean[] curUsed = new boolean[CODE_LEN];
        int exact = 0;
        for (int i = 0; i < CODE_LEN; i++) {
            if (current[i] == secret[i]) {
                exact++;
                secUsed[i] = true;
                curUsed[i] = true;
            }
        }
        int colorOnly = 0;
        for (int i = 0; i < CODE_LEN; i++) {
            if (curUsed[i]) continue;
            for (int j = 0; j < CODE_LEN; j++) {
                if (!secUsed[j] && current[i] == secret[j]) {
                    colorOnly++;
                    secUsed[j] = true;
                    break;
                }
            }
        }
        exactCounts[tryCount] = exact;
        colorCounts[tryCount] = colorOnly;
        tryCount++;

        if (exact == CODE_LEN) {
            won = true;
            over = true;
            finishRound(1, "破译成功！", "共尝试 " + tryCount + " 次", tryCount);
        } else if (tryCount >= MAX_TRIES) {
            won = false;
            over = true;
            finishRound(-1, "次数用尽", "未能解开密码", MAX_TRIES);
        } else {
            haptic(HapticFeedbackConstants.CLOCK_TICK);
            sound(SoundManager.CLICK);
            showScorePopup("●" + exact + "  ○" + colorOnly);
            invalidate();
        }
    }

    @Override
    protected void onGameTap(float x, float y) {
        if (over) return;
        for (int i = 0; i < CODE_LEN; i++) {
            if (slotRects[i].contains(x, y)) {
                selectedSlot = i;
                current[i] = (current[i] + 1) % PALETTE.length;
                haptic(HapticFeedbackConstants.CLOCK_TICK);
                sound(SoundManager.CLICK);
                invalidate();
                return;
            }
        }
    }

    @Override
    protected boolean onGameRotary(float delta) {
        if (over || Math.abs(delta) < 0.2f) return false;
        int step = delta > 0 ? 1 : -1;
        current[selectedSlot] = (current[selectedSlot] + step + PALETTE.length) % PALETTE.length;
        haptic(HapticFeedbackConstants.CLOCK_TICK);
        invalidate();
        return true;
    }

    @Override
    protected void drawGame(Canvas c) {
        drawHeader(c, "色彩破译", over ? (won ? tryCount + " 次破译" : "已揭示答案") : "第 " + (tryCount + 1) + " / " + MAX_TRIES + " 次 · 点圆点换色");

        RectF b = gamePanel(roundScreen ? 0.11f : 0.075f);
        panel(c, b);

        float pad = dp(8f);
        float innerLeft = b.left + pad;
        float innerRight = b.right - pad;
        float innerWidth = innerRight - innerLeft;

        // Reserve bottom 26% for interactive guess input row
        float inputH = Math.max(dp(34f), b.height() * 0.25f);
        float historyTop = b.top + dp(6f);
        float historyBottom = b.bottom - inputH - dp(6f);
        float rowH = Math.max(dp(12f), (historyBottom - historyTop) / MAX_TRIES);

        // Draw history rows (up to 6)
        float pegAreaW = innerWidth * 0.68f;
        float pegStep = pegAreaW / CODE_LEN;
        float pegR = Math.min(rowH * 0.34f, pegStep * 0.34f);

        for (int r = 0; r < MAX_TRIES; r++) {
            float cy = historyTop + (r + 0.5f) * rowH;
            if (r < tryCount) {
                for (int i = 0; i < CODE_LEN; i++) {
                    float cx = innerLeft + (i + 0.5f) * pegStep;
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(PALETTE[guesses[r][i]]);
                    c.drawCircle(cx, cy, pegR, p);
                }
                // Draw 4 clue dots (2x2) on the right
                float clueX0 = innerLeft + pegAreaW + dp(8f);
                float clueStep = dp(7.5f);
                int exact = exactCounts[r];
                int colorOnly = colorCounts[r];
                for (int k = 0; k < CODE_LEN; k++) {
                    float dx = clueX0 + (k % 2) * clueStep;
                    float dy = cy + (k < 2 ? -clueStep * 0.45f : clueStep * 0.45f);
                    if (k < exact) {
                        p.setStyle(Paint.Style.FILL);
                        p.setColor(GOOD);
                        c.drawCircle(dx, dy, dp(2.7f), p);
                    } else if (k < exact + colorOnly) {
                        p.setStyle(Paint.Style.STROKE);
                        p.setStrokeWidth(dp(1.4f));
                        p.setColor(0xFFFFD54F);
                        c.drawCircle(dx, dy, dp(2.4f), p);
                    } else {
                        p.setStyle(Paint.Style.FILL);
                        p.setColor(Color.argb(55, 255, 255, 255));
                        c.drawCircle(dx, dy, dp(1.8f), p);
                    }
                }
            } else {
                // Empty placeholder slots
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb(32, 255, 255, 255));
                for (int i = 0; i < CODE_LEN; i++) {
                    float cx = innerLeft + (i + 0.5f) * pegStep;
                    c.drawCircle(cx, cy, pegR * 0.6f, p);
                }
            }
        }

        // Active input row (or revealed secret when game over)
        float inputTop = b.bottom - inputH - dp(4f);
        rowBg.set(innerLeft, inputTop, innerRight, b.bottom - dp(4f));
        p.setStyle(Paint.Style.FILL);
        p.setColor(themeSurfaceHigh());
        c.drawRoundRect(rowBg, dp(12f), dp(12f), p);

        float slotW = innerWidth / CODE_LEN;
        float activeR = Math.min(inputH * 0.34f, slotW * 0.32f);
        int[] displayColors = over ? secret : current;
        for (int i = 0; i < CODE_LEN; i++) {
            float sx = innerLeft + i * slotW;
            slotRects[i].set(sx, inputTop, sx + slotW, rowBg.bottom);
            float cx = slotRects[i].centerX();
            float cy = slotRects[i].centerY();
            if (!over && i == selectedSlot) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(1.8f));
                p.setColor(Color.WHITE);
                c.drawCircle(cx, cy, activeR + dp(3.2f), p);
            }
            p.setStyle(Paint.Style.FILL);
            drawGlossyPeg(c, cx, cy, activeR, PALETTE[displayColors[i]]);
        }
    }

    private void drawGlossyPeg(Canvas c, float cx, float cy, float r, int color) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(GameVfx.shade(color, 0.68f));
        c.drawCircle(cx, cy, r, p);
        p.setColor(color);
        c.drawCircle(cx - r * 0.06f, cy - r * 0.06f, r * 0.86f, p);
        if (richEffectsEnabled()) {
            p.setColor(Color.argb(120, 255, 255, 255));
            c.drawCircle(cx - r * 0.28f, cy - r * 0.28f, r * 0.24f, p);
        }
    }

    @Override
    protected void saveGame() {
        if (over) { clearSavedGameIfMine(); return; }
        StringBuilder sb = new StringBuilder(96);
        for (int i = 0; i < CODE_LEN; i++) sb.append(secret[i]);
        sb.append('|');
        for (int i = 0; i < CODE_LEN; i++) sb.append(current[i]);
        sb.append('|').append(tryCount).append('|');
        for (int r = 0; r < tryCount; r++) {
            if (r > 0) sb.append(';');
            for (int i = 0; i < CODE_LEN; i++) sb.append(guesses[r][i]);
            sb.append(',').append(exactCounts[r]).append(',').append(colorCounts[r]);
        }
        GameSaveManager.save(prefs, MODE, 1, false, sb.toString());
    }

    @Override
    protected boolean restoreGame() {
        GameSaveManager.SaveRecord rec = GameSaveManager.load(prefs, MODE);
        if (rec == null || rec.payload == null) return false;
        try {
            String[] parts = rec.payload.split("\\|", -1);
            if (parts.length != 4 || parts[0].length() != CODE_LEN || parts[1].length() != CODE_LEN) return false;
            int tc = Integer.parseInt(parts[2]);
            if (tc < 0 || tc > MAX_TRIES) return false;
            for (int i = 0; i < CODE_LEN; i++) {
                int sv = parts[0].charAt(i) - '0';
                int cv = parts[1].charAt(i) - '0';
                if (sv < 0 || sv >= PALETTE.length || cv < 0 || cv >= PALETTE.length) return false;
                secret[i] = sv;
                current[i] = cv;
            }
            if (tc > 0) {
                String[] rows = parts[3].split(";");
                if (rows.length != tc) return false;
                for (int r = 0; r < tc; r++) {
                    String[] f = rows[r].split(",");
                    if (f.length != 3 || f[0].length() != CODE_LEN) return false;
                    for (int i = 0; i < CODE_LEN; i++) {
                        int gv = f[0].charAt(i) - '0';
                        if (gv < 0 || gv >= PALETTE.length) return false;
                        guesses[r][i] = gv;
                    }
                    exactCounts[r] = Integer.parseInt(f[1]);
                    colorCounts[r] = Integer.parseInt(f[2]);
                }
            }
            tryCount = tc;
            selectedSlot = 0;
            over = false;
            won = false;
            return true;
        } catch (RuntimeException ignored) {
            return false;
        }
    }
}
