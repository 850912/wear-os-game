package com.example.wearboardgames;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;

import java.util.Random;

/**
 * Zero-allocation visual effects helper for Canvas games on Wear OS.
 * Provides pre-allocated particle bursts, expanding shockwave rings, and vector shape builders.
 */
public final class GameVfx {
    private static final int MAX_PARTICLES = 48;
    private static final int MAX_RINGS = 8;

    private final Random rng = new Random();
    private final float[] px = new float[MAX_PARTICLES];
    private final float[] py = new float[MAX_PARTICLES];
    private final float[] pvx = new float[MAX_PARTICLES];
    private final float[] pvy = new float[MAX_PARTICLES];
    private final float[] pSize = new float[MAX_PARTICLES];
    private final float[] pLife = new float[MAX_PARTICLES];
    private final float[] pMaxLife = new float[MAX_PARTICLES];
    private final float[] pGrav = new float[MAX_PARTICLES];
    private final int[] pColor = new int[MAX_PARTICLES];
    private int pCursor;

    private final float[] rx = new float[MAX_RINGS];
    private final float[] ry = new float[MAX_RINGS];
    private final float[] rStart = new float[MAX_RINGS];
    private final float[] rEnd = new float[MAX_RINGS];
    private final float[] rLife = new float[MAX_RINGS];
    private final float[] rMaxLife = new float[MAX_RINGS];
    private final int[] rColor = new int[MAX_RINGS];
    private int rCursor;

    public void clear() {
        for (int i = 0; i < MAX_PARTICLES; i++) pLife[i] = 0f;
        for (int i = 0; i < MAX_RINGS; i++) rLife[i] = 0f;
    }

    public boolean isActive() {
        for (int i = 0; i < MAX_PARTICLES; i++) if (pLife[i] > 0f) return true;
        for (int i = 0; i < MAX_RINGS; i++) if (rLife[i] > 0f) return true;
        return false;
    }

    public void burst(float x, float y, int color, int count, float minSpeed, float maxSpeed,
                      float minSize, float maxSize, float gravity, float durationSec) {
        for (int n = 0; n < count; n++) {
            int i = pCursor++ % MAX_PARTICLES;
            float angle = rng.nextFloat() * (float) (Math.PI * 2.0);
            float spd = minSpeed + rng.nextFloat() * (maxSpeed - minSpeed);
            px[i] = x;
            py[i] = y;
            pvx[i] = (float) Math.cos(angle) * spd;
            pvy[i] = (float) Math.sin(angle) * spd;
            pSize[i] = minSize + rng.nextFloat() * (maxSize - minSize);
            pMaxLife[i] = durationSec * (0.72f + rng.nextFloat() * 0.45f);
            pLife[i] = pMaxLife[i];
            pGrav[i] = gravity;
            pColor[i] = color;
        }
    }

    public void ring(float x, float y, float startR, float endR, int color, float durationSec) {
        int i = rCursor++ % MAX_RINGS;
        rx[i] = x;
        ry[i] = y;
        rStart[i] = startR;
        rEnd[i] = endR;
        rMaxLife[i] = durationSec;
        rLife[i] = durationSec;
        rColor[i] = color;
    }

    public void update(float dt) {
        if (dt <= 0f) return;
        for (int i = 0; i < MAX_PARTICLES; i++) {
            if (pLife[i] <= 0f) continue;
            pLife[i] -= dt;
            if (pLife[i] <= 0f) { pLife[i] = 0f; continue; }
            px[i] += pvx[i] * dt;
            py[i] += pvy[i] * dt;
            pvy[i] += pGrav[i] * dt;
            pvx[i] *= (1f - Math.min(0.4f, dt * 1.4f));
        }
        for (int i = 0; i < MAX_RINGS; i++) {
            if (rLife[i] <= 0f) continue;
            rLife[i] -= dt;
            if (rLife[i] <= 0f) rLife[i] = 0f;
        }
    }

    public void draw(Canvas c, Paint p, float strokeDp) {
        p.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < MAX_RINGS; i++) {
            if (rLife[i] <= 0f) continue;
            float t = 1f - (rLife[i] / rMaxLife[i]);
            float ease = 1f - (1f - t) * (1f - t);
            float rad = rStart[i] + (rEnd[i] - rStart[i]) * ease;
            int col = rColor[i];
            p.setStrokeWidth(Math.max(1f, strokeDp * (1f - t * 0.7f)));
            p.setColor(Color.argb((int) (210 * (1f - t)), Color.red(col), Color.green(col), Color.blue(col)));
            c.drawCircle(rx[i], ry[i], rad, p);
        }
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < MAX_PARTICLES; i++) {
            if (pLife[i] <= 0f) continue;
            float frac = pLife[i] / pMaxLife[i];
            int col = pColor[i];
            p.setColor(Color.argb((int) (235 * frac), Color.red(col), Color.green(col), Color.blue(col)));
            c.drawCircle(px[i], py[i], Math.max(1f, pSize[i] * (0.4f + 0.6f * frac)), p);
        }
    }

    /** Builds a reusable n-pointed star path centered at (cx, cy). */
    public static void fillStar(Path path, float cx, float cy, float outerR, float innerR, int points, float rotRad) {
        path.reset();
        int total = points * 2;
        for (int i = 0; i < total; i++) {
            float r = (i % 2 == 0) ? outerR : innerR;
            double a = rotRad - Math.PI / 2.0 + (Math.PI * i) / points;
            float x = cx + (float) Math.cos(a) * r;
            float y = cy + (float) Math.sin(a) * r;
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        path.close();
    }

    /** Builds a reusable regular polygon path centered at (cx, cy). */
    public static void fillPolygon(Path path, float cx, float cy, float radius, int sides, float rotRad) {
        path.reset();
        for (int i = 0; i < sides; i++) {
            double a = rotRad - Math.PI / 2.0 + (Math.PI * 2.0 * i) / sides;
            float x = cx + (float) Math.cos(a) * radius;
            float y = cy + (float) Math.sin(a) * radius;
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        path.close();
    }

    /** Builds a cut-gem diamond silhouette centered at (cx, cy). */
    public static void fillCutGem(Path path, float cx, float cy, float rx, float ry) {
        path.reset();
        path.moveTo(cx - rx * 0.56f, cy - ry * 0.78f);
        path.lineTo(cx + rx * 0.56f, cy - ry * 0.78f);
        path.lineTo(cx + rx, cy - ry * 0.12f);
        path.lineTo(cx, cy + ry);
        path.lineTo(cx - rx, cy - ry * 0.12f);
        path.close();
    }

    /** Darkens or lightens an RGB color by factor (<1 darker, >1 lighter). */
    public static int shade(int color, float factor) {
        int r = Math.max(0, Math.min(255, (int) (Color.red(color) * factor)));
        int g = Math.max(0, Math.min(255, (int) (Color.green(color) * factor)));
        int b = Math.max(0, Math.min(255, (int) (Color.blue(color) * factor)));
        return Color.argb(Color.alpha(color), r, g, b);
    }
}
