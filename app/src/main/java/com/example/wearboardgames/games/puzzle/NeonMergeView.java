package com.example.wearboardgames;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;

import java.util.Locale;
import java.util.Random;

/**
 * Suika-style neon physics orb merge puzzle ("霓虹合成").
 * Features luminous concentric glass orbs with tier numerals (1..8), merge shockwaves,
 * next-orb preview indicator, crown aiming, and multi-slot save/restore.
 */
public final class NeonMergeView extends BaseGameView {
    private static final int MODE = GameModes.NEON_MERGE;
    private static final int MAX_ORBS = 32;
    private static final float[] TIER_RADII = {0.048f, 0.062f, 0.078f, 0.095f, 0.114f, 0.136f, 0.160f, 0.188f};
    private static final int[] TIER_COLORS = {
            0xFF4FC3FF, 0xFF56DC94, 0xFFFFD54F, 0xFFFF964F,
            0xFFFF647C, 0xFFC49AFF, 0xFF47E6D8, 0xFFF4F7FF
    };

    private final Random rng = new Random();
    private final GameVfx vfx = new GameVfx();
    private final float[] ox = new float[MAX_ORBS], oy = new float[MAX_ORBS];
    private final float[] ovx = new float[MAX_ORBS], ovy = new float[MAX_ORBS];
    private final int[] oTier = new int[MAX_ORBS];
    private final boolean[] oAlive = new boolean[MAX_ORBS];
    private final RectF arenaRect = new RectF();

    private float aimX;
    private int currentTier;
    private int nextTier;
    private int score;
    private long lastDropAt;
    private boolean over;
    private long lastTick;

    public NeonMergeView(Context context) {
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
    public boolean keepsScreenOn() {
        return true;
    }

    @Override
    protected void onGameResume() {
        lastTick = now();
    }

    @Override
    protected void resetGame() {
        aimX = 0.5f;
        score = 0;
        over = false;
        lastDropAt = 0L;
        currentTier = rng.nextInt(3);
        nextTier = rng.nextInt(3);
        vfx.clear();
        for (int i = 0; i < MAX_ORBS; i++) oAlive[i] = false;
        lastTick = now();
    }

    private RectF arena() {
        RectF base = gamePanel(roundScreen ? 0.14f : 0.08f);
        arenaRect.set(base);
        return arenaRect;
    }

    private void dropOrb(float xNorm) {
        if (over || now() - lastDropAt < 340L) return;
        float r = TIER_RADII[currentTier];
        float clampedX = clamp(xNorm, r + 0.02f, 1f - r - 0.02f);
        for (int i = 0; i < MAX_ORBS; i++) {
            if (!oAlive[i]) {
                oAlive[i] = true;
                ox[i] = clampedX;
                oy[i] = 0.13f;
                ovx[i] = (rng.nextFloat() - 0.5f) * 0.02f;
                ovy[i] = 0.05f;
                oTier[i] = currentTier;
                currentTier = nextTier;
                nextTier = rng.nextInt(3);
                lastDropAt = now();
                haptic(HapticFeedbackConstants.CLOCK_TICK);
                sound(SoundManager.CLICK);
                invalidate();
                return;
            }
        }
    }

    @Override
    protected void onGameTouchDown(float x, float y) {
        if (over) return;
        RectF a = arena();
        if (a.width() > 0f) aimX = clamp((x - a.left) / a.width(), 0.10f, 0.90f);
        invalidate();
    }

    @Override
    protected void onGameTouchMove(float x, float y) {
        if (over) return;
        RectF a = arena();
        if (a.width() > 0f) aimX = clamp((x - a.left) / a.width(), 0.10f, 0.90f);
        invalidate();
    }

    @Override
    protected void onGameTap(float x, float y) {
        if (over) return;
        RectF a = arena();
        if (a.width() > 0f) aimX = clamp((x - a.left) / a.width(), 0.10f, 0.90f);
        dropOrb(aimX);
    }

    @Override
    protected boolean onGameRotary(float delta) {
        if (over || Math.abs(delta) < 0.05f) return false;
        aimX = clamp(aimX + delta * 0.06f, 0.10f, 0.90f);
        invalidate();
        return true;
    }

    private void stepPhysics() {
        long t = now();
        float dt = Math.min(0.032f, Math.max(0f, (t - lastTick) / 1000f));
        lastTick = t;
        vfx.update(dt);
        if (over || isFocusPaused()) return;

        for (int i = 0; i < MAX_ORBS; i++) {
            if (!oAlive[i]) continue;
            ovy[i] += 1.35f * dt;
            ox[i] += ovx[i] * dt;
            oy[i] += ovy[i] * dt;
            ovx[i] *= 0.985f;
            float r = TIER_RADII[oTier[i]];
            if (ox[i] < r) { ox[i] = r; ovx[i] = Math.abs(ovx[i]) * 0.35f; }
            if (ox[i] > 1f - r) { ox[i] = 1f - r; ovx[i] = -Math.abs(ovx[i]) * 0.35f; }
            if (oy[i] > 1f - r) { oy[i] = 1f - r; ovy[i] = -Math.abs(ovy[i]) * 0.25f; ovx[i] *= 0.92f; }
        }

        RectF a = arena();
        float side = Math.min(a.width(), a.height());
        float left = a.centerX() - side / 2f;
        float top = a.centerY() - side / 2f;

        for (int iter = 0; iter < 2; iter++) {
            for (int i = 0; i < MAX_ORBS; i++) {
                if (!oAlive[i]) continue;
                for (int j = i + 1; j < MAX_ORBS; j++) {
                    if (!oAlive[j]) continue;
                    float dx = ox[j] - ox[i];
                    float dy = oy[j] - oy[i];
                    float rSum = TIER_RADII[oTier[i]] + TIER_RADII[oTier[j]];
                    float dist2 = dx * dx + dy * dy;
                    if (dist2 < rSum * rSum) {
                        if (oTier[i] == oTier[j] && oTier[i] < TIER_RADII.length - 1) {
                            int nextT = oTier[i] + 1;
                            ox[i] = (ox[i] + ox[j]) * 0.5f;
                            oy[i] = (oy[i] + oy[j]) * 0.5f;
                            ovx[i] = (ovx[i] + ovx[j]) * 0.5f;
                            ovy[i] = Math.min(ovy[i], ovy[j]) - 0.10f;
                            oTier[i] = nextT;
                            oAlive[j] = false;
                            int gain = (nextT + 1) * 10;
                            score += gain;
                            if (richEffectsEnabled()) {
                                float mx = left + ox[i] * side;
                                float my = top + oy[i] * side;
                                int col = TIER_COLORS[nextT];
                                vfx.burst(mx, my, col, 10, dp(22f), dp(80f), dp(1.6f), dp(3.5f), dp(60f), 0.38f);
                                vfx.ring(mx, my, TIER_RADII[nextT] * side * 0.7f, TIER_RADII[nextT] * side * 1.65f, col, 0.28f);
                            }
                            showScorePopup("+" + gain);
                            haptic(HapticFeedbackConstants.CONFIRM);
                            sound(nextT >= 4 ? SoundManager.CLEAR : SoundManager.SCORE);
                            continue;
                        }
                        float dist = (float) Math.sqrt(Math.max(0.00001f, dist2));
                        float overlap = (rSum - dist) * 0.5f;
                        float nx = dx / dist;
                        float ny = dy / dist;
                        ox[i] -= nx * overlap;
                        oy[i] -= ny * overlap;
                        ox[j] += nx * overlap;
                        oy[j] += ny * overlap;
                        float rvx = ovx[j] - ovx[i];
                        float rvy = ovy[j] - ovy[i];
                        float sepVel = rvx * nx + rvy * ny;
                        if (sepVel < 0f) {
                            float imp = -0.62f * sepVel;
                            ovx[i] -= nx * imp;
                            ovy[i] -= ny * imp;
                            ovx[j] += nx * imp;
                            ovy[j] += ny * imp;
                        }
                    }
                }
            }
        }

        for (int i = 0; i < MAX_ORBS; i++) {
            if (!oAlive[i]) continue;
            if (oy[i] - TIER_RADII[oTier[i]] < 0.16f && Math.abs(ovy[i]) < 0.08f && now() - lastDropAt > 800L) {
                over = true;
                finishRound(score >= 250 ? 1 : -1, "能量溢出", "合成得分 " + score, score);
                return;
            }
        }
    }

    @Override
    protected void drawGame(Canvas c) {
        stepPhysics();
        drawHeader(c, "霓虹合成", over ? "最终得分 " + score : "得分 " + score + " · 下个 Lv." + (nextTier + 1));
        RectF a = arena();
        panel(c, a);

        float side = Math.min(a.width(), a.height());
        float left = a.centerX() - side / 2f;
        float top = a.centerY() - side / 2f;

        // Dashed danger threshold line
        float lineY = top + side * 0.18f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(1.2f));
        p.setColor(Color.argb(120, 255, 118, 127));
        float dash = dp(5f);
        for (float x = left + dp(6f); x < left + side - dp(8f); x += dash * 2f) {
            c.drawLine(x, lineY, Math.min(x + dash, left + side - dp(6f)), lineY, p);
        }

        // Aiming guide & preview orb
        if (!over) {
            float ax = left + clamp(aimX, 0.08f, 0.92f) * side;
            float ay = top + side * 0.09f;
            float pr = TIER_RADII[currentTier] * side;
            p.setColor(Color.argb(55, 255, 255, 255));
            c.drawLine(ax, ay + pr, ax, top + side - dp(6f), p);
            drawNeonOrb(c, ax, ay, pr, currentTier);
        }

        // Active physics orbs
        boolean anyMoving = false;
        for (int i = 0; i < MAX_ORBS; i++) {
            if (!oAlive[i]) continue;
            float r = TIER_RADII[oTier[i]] * side;
            float cx = left + ox[i] * side;
            float cy = top + oy[i] * side;
            drawNeonOrb(c, cx, cy, r, oTier[i]);
            if (Math.abs(ovx[i]) > 0.01f || Math.abs(ovy[i]) > 0.01f) anyMoving = true;
        }

        vfx.draw(c, p, dp(2f));

        if (!over && (anyMoving || now() - lastDropAt < 1000L || vfx.isActive()) && !isFocusPaused()) {
            animateNext();
        }
    }

    private void drawNeonOrb(Canvas c, float cx, float cy, float r, int tier) {
        int col = TIER_COLORS[tier];
        p.setStyle(Paint.Style.FILL);
        // Subtle outer glow
        if (richEffectsEnabled()) {
            p.setColor(Color.argb(55, Color.red(col), Color.green(col), Color.blue(col)));
            c.drawCircle(cx, cy, r * 1.14f, p);
        }
        // Rich shaded sphere body
        p.setColor(GameVfx.shade(col, 0.72f));
        c.drawCircle(cx, cy, r, p);
        p.setColor(col);
        c.drawCircle(cx - r * 0.06f, cy - r * 0.06f, r * 0.86f, p);
        // Inner luminous ring
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, r * 0.10f));
        p.setColor(Color.argb(120, 255, 255, 255));
        c.drawCircle(cx, cy, r * 0.78f, p);
        // Specular crescent
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb(135, 255, 255, 255));
        c.drawCircle(cx - r * 0.28f, cy - r * 0.30f, r * 0.20f, p);
        // Tier numeral badge
        text(c, String.valueOf(tier + 1), cx, cy + r * 0.28f, Math.max(dp(7f), r * 0.82f),
                0xFF0E1420, true, Paint.Align.CENTER);
    }

    @Override
    protected void saveGame() {
        if (over) { clearSavedGameIfMine(); return; }
        StringBuilder sb = new StringBuilder(160);
        sb.append(score).append('|').append(currentTier).append('|').append(nextTier).append('|');
        boolean first = true;
        for (int i = 0; i < MAX_ORBS; i++) {
            if (!oAlive[i]) continue;
            if (!first) sb.append(';');
            first = false;
            sb.append(oTier[i]).append(',')
                    .append(String.format(Locale.US, "%.3f", ox[i])).append(',')
                    .append(String.format(Locale.US, "%.3f", oy[i]));
        }
        GameSaveManager.save(prefs, MODE, 1, false, sb.toString());
    }

    @Override
    protected boolean restoreGame() {
        GameSaveManager.SaveRecord rec = GameSaveManager.load(prefs, MODE);
        if (rec == null || rec.payload == null) return false;
        try {
            String[] parts = rec.payload.split("\\|", -1);
            if (parts.length != 4) return false;
            int sc = Integer.parseInt(parts[0]);
            int cur = Integer.parseInt(parts[1]);
            int nxt = Integer.parseInt(parts[2]);
            if (cur < 0 || cur >= TIER_RADII.length || nxt < 0 || nxt >= TIER_RADII.length) return false;
            for (int i = 0; i < MAX_ORBS; i++) oAlive[i] = false;
            int idx = 0;
            if (!parts[3].isEmpty()) {
                for (String token : parts[3].split(";")) {
                    if (idx >= MAX_ORBS) break;
                    String[] f = token.split(",");
                    if (f.length != 3) return false;
                    int t = Integer.parseInt(f[0]);
                    float x = Float.parseFloat(f[1]);
                    float y = Float.parseFloat(f[2]);
                    if (t < 0 || t >= TIER_RADII.length) return false;
                    oAlive[idx] = true;
                    oTier[idx] = t;
                    ox[idx] = clamp(x, 0.05f, 0.95f);
                    oy[idx] = clamp(y, 0.10f, 0.96f);
                    ovx[idx] = 0f;
                    ovy[idx] = 0f;
                    idx++;
                }
            }
            score = Math.max(0, sc);
            currentTier = cur;
            nextTier = nxt;
            aimX = 0.5f;
            over = false;
            lastDropAt = 0L;
            vfx.clear();
            lastTick = now();
            return true;
        } catch (RuntimeException ignored) {
            return false;
        }
    }
}
