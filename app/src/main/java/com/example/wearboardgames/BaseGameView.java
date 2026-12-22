package com.example.wearboardgames;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Small shared shell for real-time games.
 *
 * The shell deliberately owns only common watch UI/input behavior: Material-3-inspired HUD,
 * deliberate restart/exit controls, multi-slot save/load UI, result recording, and VSYNC scheduling.
 * Game state and physics stay in each concrete View so one game cannot accidentally mutate another one.
 */
public abstract class BaseGameView extends View {
    protected final Typeface NORMAL = Typeface.create("sans", Typeface.NORMAL);
    protected final Typeface BOLD = Typeface.create("sans", Typeface.BOLD);

    protected static final int BG = 0xff080a0e;
    protected static final int SURFACE = 0xff1d2028;
    protected static final int SURFACE_HIGH = 0xff2b2f39;
    protected static final int PRIMARY = 0xff9acbff;
    protected static final int SECONDARY = 0xffcfb5ff;
    protected static final int GOOD = 0xff68db9f;
    protected static final int BAD = 0xffff767f;
    protected static final int TEXT = 0xfff5f7fa;
    protected static final int MUTED = 0xffaab4c1;

    protected final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    protected final SharedPreferences prefs;
    protected final float density;
    protected final boolean roundScreen;

    private HostListener hostListener;
    private int mode;
    private boolean singlePlayer = true;
    private boolean persistableGame;
    private boolean gameInitialized;
    private long lastAutoSaveAt;
    private boolean roundRecorded;
    private long statsCheckpoint;

    private boolean resultVisible;
    private int resultKind;
    private String resultTitle = "";
    private String resultSubtitle = "";
    private long resultShownAt;

    // Shared short-game motion language from the v8 roadmap: 3-2-1-GO and score popups.
    private long countdownStartedAt;
    private long scorePopupStartedAt;
    private String scorePopupText = "";

    private int pendingControl = -1; // 0 restart, 1 menu
    private long pendingControlUntil;
    private int pressedControl = -1;
    private float downX, downY;
    private float lastTouchX, lastTouchY;
    private boolean panConsumed;
    private boolean downInGame;
    private boolean pinching;
    private boolean pinchConsumed;
    private float pinchDistance;
    private final FrameScheduler frames = new FrameScheduler(this);

    // Reused geometry: avoid allocating RectF arrays/objects during every watch frame.
    private final RectF restartRect = new RectF();
    private final RectF menuRect = new RectF();
    private final RectF primaryRect = new RectF();
    private final RectF saveSlotsBtnRect = new RectF();
    private final RectF pillRect = new RectF();
    private final RectF gamePanelRect = new RectF();
    private final RectF resultRect = new RectF();
    private final RectF resumeRect = new RectF();
    private final RectF overlayCardRect = new RectF();
    private final RectF moreBtnRect = new RectF();
    private final RectF inlinePrimaryRect = new RectF();

    // "更多选项" sub-page geometry
    private final RectF moreCardRect = new RectF();
    private final RectF moreSlotsRect = new RectF();
    private final RectF moreHistoryRect = new RectF();
    private final RectF moreGuideRect = new RectF();
    private final RectF moreRestartRect = new RectF();
    private final RectF moreBackRect = new RectF();

    // Multi-slot save picker geometry (3 slots x [save, load] + back)
    private final RectF slotCardRect = new RectF();
    private final RectF[] slotSaveRects = { new RectF(), new RectF(), new RectF() };
    private final RectF[] slotLoadRects = { new RectF(), new RectF(), new RectF() };
    private final RectF slotBackRect = new RectF();

    // Paginated text sub-page geometry (shared by Event History & Mode Guide: 4 lines/page + prev / back / next)
    private final RectF historyCardRect = new RectF();
    private final RectF historyPrevRect = new RectF();
    private final RectF historyBackRect = new RectF();
    private final RectF historyNextRect = new RectF();
    private boolean menuOverlayVisible;
    private boolean moreOverlayVisible;
    private boolean saveSlotOverlayVisible;
    private boolean historyOverlayVisible;
    private boolean guideOverlayVisible;
    private int historyPage;
    private int guidePage;
    private int pressedSlotControl = -1; // 0..2 save slot, 10..12 load slot, 99 back
    private int pressedMoreControl = -1; // 10 slots, 11 history, 12 guide, 13 restart, 99 back
    private int pressedHistoryControl = -1; // 1 prev, 2 next, 99 back

    private boolean downInBottomHandle;
    private long lastHeaderTapAt;
    private long openedAt;
    private int rectWidth = -1, rectHeight = -1;
    private boolean rectLeftHanded;
    private boolean rectHasPrimary;
    private boolean rectHasSaveSlots;
    private boolean rectHasHistory;
    private boolean rectHasGuide;
    private int releaseControl = -1;
    private long releaseControlAt;

    private int themeBg = BG;
    private int themeSurface = SURFACE;
    private int themeSurfaceHigh = SURFACE_HIGH;
    private int themePrimary = PRIMARY;
    private int themeSecondary = SECONDARY;
    private int themeText = TEXT;
    private int themeMuted = MUTED;
    private int themeDanger = Color.rgb(187, 52, 61);
    private int themeOnDanger = TEXT;
    private boolean focusPaused;

    private final SimpleDateFormat slotTimeFormat = new SimpleDateFormat("HH:mm", Locale.getDefault());

    public interface HostListener { void onExitToHub(); }

    /** Bridges Wear Material 3 Expressive dynamic colors into the shared game shell. */
    public final void applyThemePalette(
            int background, int surface, int surfaceHigh,
            int primary, int secondary, int text, int muted,
            int dangerContainer, int onDangerContainer) {
        if (themeBg == background && themeSurface == surface && themeSurfaceHigh == surfaceHigh
                && themePrimary == primary && themeSecondary == secondary
                && themeText == text && themeMuted == muted
                && themeDanger == dangerContainer && themeOnDanger == onDangerContainer) {
            return;
        }
        themeBg = background;
        themeSurface = surface;
        themeSurfaceHigh = surfaceHigh;
        themePrimary = primary;
        themeSecondary = secondary;
        themeText = text;
        themeMuted = muted;
        themeDanger = dangerContainer;
        themeOnDanger = onDangerContainer;
        setBackgroundColor(themeBg);
        invalidate();
    }

    @SuppressWarnings("this-escape") // Android View construction configures inherited View properties; no subclass callback is invoked here.
    protected BaseGameView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        roundScreen = context.getResources().getConfiguration().isScreenRound();
        prefs = AppSettings.prefs(context);
        p.setTypeface(NORMAL);
        setBackgroundColor(BG);
        setFocusable(true);
        setFocusableInTouchMode(true);
        setHapticFeedbackEnabled(AppSettings.haptics(prefs));
    }

    public final void setGameAccessibilityTitle(String title) {
        if (title != null && !title.isEmpty()) setContentDescription(title);
    }

    /** Marks whether this game supports automatic & manual multi-slot saves. */
    public final void setPersistable(boolean persistable) {
        this.persistableGame = persistable;
        rectWidth = -1;
    }

    protected boolean supportsSaveSlots() { return persistableGame; }

    /** Real-time arcade games override to true; static board/puzzle games let the watch dim normally. */
    public boolean keepsScreenOn() { return false; }

    /** Real-time games that want the shared pause overlay on wrist-down / focus loss override to true. */
    protected boolean supportsFocusAutoPause() { return false; }
    protected final boolean isFocusPaused() { return focusPaused || menuOverlayVisible || moreOverlayVisible || saveSlotOverlayVisible || historyOverlayVisible || guideOverlayVisible; }
    protected void onGamePause() { }
    protected void onGameResume() { }

    /** Called by MainActivity.onPause() before persisting state. */
    public final void onHostPause() {
        if (gameInitialized && !resultVisible && supportsSaveSlots()) {
            saveGameAutoSafe();
        }
        if (!resultVisible && supportsFocusAutoPause() && !focusPaused) {
            focusPaused = true;
            frames.cancel();
            onGamePause();
            invalidate();
        } else if (!resultVisible) {
            onGamePause();
        }
    }

    public final void setHostListener(HostListener listener) { hostListener = listener; }

    public final void openGame(int gameMode, boolean singlePlayerMode) {
        if (!supportsGameMode(gameMode)) throw new IllegalArgumentException("Unsupported game mode: " + gameMode);
        mode = gameMode;
        singlePlayer = singlePlayerMode;
        setHapticFeedbackEnabled(AppSettings.haptics(prefs));
        clearTransientUi();
        clearSavedGameIfMine();
        GameStats.recordLaunch(prefs, gameMode());
        statsCheckpoint = now();
        resetGame();
        gameInitialized = true;
        lastAutoSaveAt = 0L;
        invalidate();
    }

    public void resumeSavedGameExternal() {
        clearTransientUi();
        statsCheckpoint = now();
        if (!restoreGame()) {
            clearSavedGameIfMine();
            resetGame();
        }
        gameInitialized = true;
        lastAutoSaveAt = now();
        invalidate();
    }

    /** Resume entry point for grouped Views whose game id is selected at runtime. */
    public final void resumeSavedGameExternal(int gameMode, boolean singlePlayerMode) {
        if (!supportsGameMode(gameMode)) throw new IllegalArgumentException("Unsupported game mode: " + gameMode);
        mode = gameMode;
        singlePlayer = singlePlayerMode;
        setHapticFeedbackEnabled(AppSettings.haptics(prefs));
        resumeSavedGameExternal();
    }

    public void persistCurrentState() {
        if (gameInitialized) {
            saveGameAutoSafe();
        }
        long t = now();
        if (statsCheckpoint > 0 && t > statsCheckpoint) GameStats.addPlayTime(prefs, gameMode(), t - statsCheckpoint);
        statsCheckpoint = t;
    }

    private void saveGameAutoSafe() {
        GameSaveManager.runWithSlot(GameSaveManager.SLOT_AUTO, this::saveGame);
        lastAutoSaveAt = now();
    }

    private void autoSaveThrottled() {
        if (!gameInitialized || resultVisible || !supportsSaveSlots()) return;
        long t = now();
        if (t - lastAutoSaveAt >= 1200L) {
            saveGameAutoSafe();
        }
    }

    private void saveToSlot(int slot) {
        if (!gameInitialized || resultVisible) {
            haptic(HapticFeedbackConstants.REJECT);
            return;
        }
        GameSaveManager.runWithSlot(slot, this::saveGame);
        boolean ok = GameSaveManager.hasSlot(prefs, gameMode(), slot);
        if (ok) {
            haptic(HapticFeedbackConstants.CONFIRM);
            sound(SoundManager.SCORE);
            showScorePopup("已存入 " + slotDisplayName(slot));
        } else {
            haptic(HapticFeedbackConstants.REJECT);
            showScorePopup("当前无法存档");
        }
        invalidate();
    }

    private void loadFromSlot(int slot) {
        GameSaveManager.SaveRecord rec = GameSaveManager.loadFromSlot(prefs, gameMode(), slot);
        if (rec == null) {
            haptic(HapticFeedbackConstants.REJECT);
            showScorePopup(slotDisplayName(slot) + " 为空");
            invalidate();
            return;
        }
        final boolean[] loaded = { false };
        singlePlayer = rec.ai;
        GameSaveManager.runWithSlot(slot, () -> loaded[0] = restoreGame());
        if (loaded[0]) {
            gameInitialized = true;
            resultVisible = false;
            focusPaused = false;
            moreOverlayVisible = false;
            saveSlotOverlayVisible = false;
            historyOverlayVisible = false;
            guideOverlayVisible = false;
            menuOverlayVisible = false;
            pendingControl = -1;
            pressedControl = -1;
            pressedSlotControl = -1;
            onGameResume();
            haptic(HapticFeedbackConstants.CONFIRM);
            sound(SoundManager.CLEAR);
            showScorePopup("已读取 " + slotDisplayName(slot));
        } else {
            haptic(HapticFeedbackConstants.REJECT);
            showScorePopup("读取失败");
        }
        invalidate();
    }

    private String slotDisplayName(int slot) {
        if (slot == GameSaveManager.SLOT_AUTO) return "自动存档";
        return "槽位 " + slot;
    }

    private String slotTimeLabel(int slot) {
        if (!GameSaveManager.hasSlot(prefs, gameMode(), slot)) return "空";
        long ts = GameSaveManager.slotTimestamp(prefs, gameMode(), slot);
        if (ts <= 0L) return "已存";
        return slotTimeFormat.format(new Date(ts));
    }

    protected abstract int gameMode();
    protected boolean supportsGameMode(int candidate) { return candidate == gameMode(); }
    protected final int activeGameMode() { return mode; }
    protected abstract void resetGame();
    protected abstract void drawGame(Canvas canvas);

    protected boolean restoreGame() { return false; }
    protected void saveGame() { }
    protected void onGameTap(float x, float y) { }
    protected void onGameSwipe(float dx, float dy) { }
    protected void onGameTouchDown(float x, float y) { }
    protected void onGameTouchMove(float x, float y) { }
    protected void onGameTouchUp(float x, float y) { }
    protected void onGamePinchZoom(float factor) { }
    protected boolean onGamePan(float dx, float dy) { return false; }
    /** Rotary crown / bezel input; positive delta corresponds to clockwise rotation. */
    protected boolean onGameRotary(float delta) { return false; }
    protected String primaryActionLabel() { return null; }
    protected void onPrimaryAction() { }
    /** Non-null title enables a dedicated paginated event-log sub-page in the floating menu. */
    protected String eventHistoryTitle() { return null; }
    /** Newest-first event log entries shown in the event-log sub-page. */
    protected java.util.List<String> eventHistoryEntries() { return null; }
    /** Non-null title enables a dedicated paginated mode-guide sub-page inside "更多选项". */
    protected String modeGuideTitle() { return null; }
    /** Concise rule/tip lines shown in the mode-guide sub-page (4 lines per page). */
    protected java.util.List<String> modeGuideLines() { return null; }
    private boolean hasMoreOptions() {
        return supportsSaveSlots() || eventHistoryTitle() != null || modeGuideTitle() != null;
    }
    protected boolean showInlinePrimaryAction() { return false; }
    protected boolean lowerMetricIsBetter() { return false; }

    protected final boolean isSinglePlayer() { return singlePlayer; }
    protected final boolean animationsEnabled() { return AppSettings.animations(prefs); }
    protected final boolean powerSaver() { return AppSettings.saver(prefs); }
    protected final boolean smoothMode() { return AppSettings.smooth(prefs); }
    protected final boolean moveConfirmationEnabled() { return AppSettings.moveConfirm(prefs); }
    protected final boolean richEffectsEnabled() { return AppSettings.richEffects(prefs); }
    protected final boolean haptic(int constant) { return HapticsManager.perform(this, prefs, constant); }
    protected final void sound(int event) { SoundManager.play(prefs, event); }

    protected final float dp(float value) { return value * density; }
    protected final float s() { return Math.min(getWidth(), getHeight()); }
    protected final float clamp(float value, float low, float high) { return Math.max(low, Math.min(high, value)); }
    protected final long now() { return SystemClock.elapsedRealtime(); }

    /** Lightly overshooting easing used for watch-size press/result feedback. */
    protected final float easeOutBack(float t) {
        t = clamp(t, 0f, 1f);
        float c1 = 1.55f, c3 = c1 + 1f, u = t - 1f;
        return 1f + c3 * u * u * u + c1 * u * u;
    }

    protected final float easeOutCubic(float t) {
        t = clamp(t, 0f, 1f);
        float u = 1f - t;
        return 1f - u * u * u;
    }

    protected final void animateNext() {
        frames.request(AppSettings.frameDelayMs(prefs));
    }

    protected final void invalidateSoon(long delayMs) {
        frames.request(delayMs);
    }

    /** Starts the common 3-2-1-GO overlay used by reaction/action games. */
    protected final void beginStartCountdown() {
        countdownStartedAt = animationsEnabled() ? now() : 0L;
        if (countdownStartedAt != 0L) animateNext();
    }

    /** While true, gameplay physics should remain frozen although the running state may already be armed. */
    protected final boolean startCountdownActive() {
        return countdownStartedAt != 0L && now() - countdownStartedAt < 2600L;
    }

    /** Common score/combo feedback: +1, +10, COMBO xN, etc. */
    protected final void showScorePopup(String label) {
        if (label == null || label.isEmpty()) return;
        scorePopupText = label;
        scorePopupStartedAt = now();
        animateNext();
    }

    protected final float gameTop() { return s() * (roundScreen ? .115f : .075f); }
    protected final float gameBottom() {
        if (showInlinePrimaryAction() && primaryActionLabel() != null) {
            return getHeight() - (roundScreen ? Math.max(dp(42), s() * .155f) : dp(36));
        }
        return getHeight() - (roundScreen ? Math.max(dp(14), s() * .052f) : dp(10));
    }

    protected final RectF gamePanel(float sideInsetFraction) {
        float inset = getWidth() * sideInsetFraction;
        float top = gameTop();
        float bottom = gameBottom();
        if (roundScreen && getWidth() > 0 && getHeight() > 0) {
            float safeR = s() * 0.495f;
            float cx = getWidth() * 0.5f;
            float cy = getHeight() * 0.5f;
            if (sideInsetFraction >= 0.20f) {
                // Tall narrow games (e.g. Tetris): keep full vertical span and clamp only if corners exceed circle
                float halfW = Math.max(0f, cx - inset);
                if (halfW < safeR) {
                    float maxHalfH = (float) Math.sqrt(safeR * safeR - halfW * halfW);
                    top = Math.max(top, cy - maxHalfH);
                    bottom = Math.min(bottom, cy + maxHalfH);
                }
            } else {
                // Square & board games: maximize inscribed circular area (~0.68s x 0.72s, >2x larger than naive chord clamp)
                float maxHalfH = safeR * 0.725f;
                top = Math.max(top, cy - maxHalfH);
                bottom = Math.min(bottom, cy + maxHalfH);
                float actualMaxDy = Math.max(Math.abs(cy - top), Math.abs(bottom - cy));
                if (actualMaxDy < safeR) {
                    float safeHalfW = (float) Math.sqrt(safeR * safeR - actualMaxDy * actualMaxDy);
                    float minInset = Math.max(0f, cx - safeHalfW);
                    inset = Math.max(inset, minInset);
                }
            }
        }
        gamePanelRect.set(inset, top, getWidth() - inset, bottom);
        return gamePanelRect;
    }

    @Override protected final void onDraw(Canvas canvas) {
        frames.cancel();
        super.onDraw(canvas);
        drawBackground(canvas);
        drawGame(canvas);
        drawStartCountdown(canvas);
        drawFocusPauseOverlay(canvas);
        drawBottomControls(canvas);
        drawScorePopup(canvas);
        drawResult(canvas);
    }

    /** Shared chrome can be overridden by games with a canonical visual identity (for example 2048). */
    private final Paint bgGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private RadialGradient cachedBgGlow;
    private int cachedBgW, cachedBgH, cachedBgPrimary;

    protected void drawBackground(Canvas canvas) {
        canvas.drawColor(themeBg);
        if (!richEffectsEnabled()) return;
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        if (cachedBgGlow == null || cachedBgW != w || cachedBgH != h || cachedBgPrimary != themePrimary) {
            cachedBgW = w;
            cachedBgH = h;
            cachedBgPrimary = themePrimary;
            int glow = Color.argb(30, Color.red(themePrimary), Color.green(themePrimary), Color.blue(themePrimary));
            cachedBgGlow = new RadialGradient(
                    w * 0.5f, h * 0.38f, Math.min(w, h) * 0.62f,
                    new int[]{glow, Color.TRANSPARENT},
                    new float[]{0f, 1f},
                    Shader.TileMode.CLAMP);
            bgGlowPaint.setShader(cachedBgGlow);
        }
        canvas.drawRect(0f, 0f, w, h, bgGlowPaint);
    }

    protected int chromeSurfaceColor() { return themeSurfaceHigh; }
    protected int chromeTextColor() { return themeText; }
    protected int chromeDangerColor() { return themeDanger; }
    protected int chromeOnDangerColor() { return themeOnDanger; }
    protected final int themeBg() { return themeBg; }
    protected final int themeSurface() { return themeSurface; }
    protected final int themeSurfaceHigh() { return themeSurfaceHigh; }
    protected final int themePrimary() { return themePrimary; }
    protected final int themeSecondary() { return themeSecondary; }
    protected final int themeText() { return themeText; }
    protected final int themeMuted() { return themeMuted; }
    protected final int themePrimaryColor() { return themePrimary; }
    protected final int themeSecondaryColor() { return themeSecondary; }

    protected final void drawHeader(Canvas c, String title, String subtitle) {
        float size = s();
        text(c, title, getWidth() / 2f, size * .060f, size * .035f, themeText, true, Paint.Align.CENTER);
        if (subtitle != null && !subtitle.isEmpty()) {
            textFit(c, subtitle, getWidth() / 2f, size * .096f, size * .0205f, themeMuted, false,
                    Paint.Align.CENTER, getWidth() * (roundScreen ? .56f : .86f));
        }
    }

    protected final void panel(Canvas c, RectF rect) {
        float radius = Math.min(dp(22), rect.height() * .10f);
        p.setStyle(Paint.Style.FILL);
        p.setColor(themeSurface);
        c.drawRoundRect(rect, radius, radius, p);
        if (richEffectsEnabled()) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, dp(.7f)));
            p.setColor(Color.argb(64, 255, 255, 255));
            c.drawRoundRect(rect, radius, radius, p);
            p.setStyle(Paint.Style.FILL);
        }
    }

    protected final void text(Canvas c, String value, float x, float y, float size, int color, boolean bold, Paint.Align align) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        p.setTextSize(size);
        p.setTextAlign(align);
        p.setTypeface(bold ? BOLD : NORMAL);
        c.drawText(value, x, y, p);
    }

    protected final void textFit(Canvas c, String value, float x, float y, float size, int color,
                                 boolean bold, Paint.Align align, float maxWidth) {
        p.setTypeface(bold ? BOLD : NORMAL);
        float fs = size;
        p.setTextSize(fs);
        float measured = p.measureText(value);
        if (measured > maxWidth && measured > 0) fs = Math.max(s()*.017f, size*maxWidth/measured);
        text(c, value, x, y, fs, color, bold, align);
    }

    protected final void finishRound(int kind, String title, String subtitle, int metric) {
        if (resultVisible) return;
        resultKind = kind;
        resultTitle = title;
        resultSubtitle = subtitle;
        resultVisible = true;
        resultShownAt = now();
        if (!roundRecorded) {
            roundRecorded = true;
            GameStats.recordResult(prefs, gameMode(), kind, metric, lowerMetricIsBetter());
            if (kind > 0 && DailyChallenge.recordWinIfApplicable(prefs, gameMode())) {
                showScorePopup("每日一题已打卡 ✓");
            }
        }
        if (kind != 0) haptic(kind > 0 ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.REJECT);
        sound(kind > 0 ? SoundManager.CLEAR : SoundManager.GAME_OVER);
        clearSavedGameIfMine();
        if (title != null && !title.isEmpty()) {
            String announcement = (subtitle == null || subtitle.isEmpty()) ? title : title + "，" + subtitle;
            announceForAccessibility(announcement);
        }
        invalidate();
    }

    protected final void clearSavedGameIfMine() {
        GameSaveManager.clearIfGame(prefs, gameMode());
    }

    protected final void prepareForFreshRound() {
        roundRecorded = false;
        resultVisible = false;
        focusPaused = false;
        countdownStartedAt = 0L;
        scorePopupStartedAt = 0L;
        scorePopupText = "";
        pendingControl = -1;
        menuOverlayVisible = false;
        moreOverlayVisible = false;
        saveSlotOverlayVisible = false;
        historyOverlayVisible = false;
        guideOverlayVisible = false;
        historyOverlayVisible = false;
        historyPage = 0;
        pressedHistoryControl = -1;
        lastHeaderTapAt = 0L;
        openedAt = now();
    }

    private void clearTransientUi() {
        roundRecorded = false;
        resultVisible = false;
        focusPaused = false;
        countdownStartedAt = 0L;
        scorePopupStartedAt = 0L;
        scorePopupText = "";
        pendingControl = -1;
        pressedControl = -1;
        pressedSlotControl = -1;
        menuOverlayVisible = false;
        moreOverlayVisible = false;
        saveSlotOverlayVisible = false;
        historyOverlayVisible = false;
        guideOverlayVisible = false;
        historyOverlayVisible = false;
        historyPage = 0;
        pressedHistoryControl = -1;
        lastHeaderTapAt = 0L;
        openedAt = now();
    }

    private void updateBottomRects() {
        boolean leftHanded = AppSettings.leftHanded(prefs);
        boolean primary = primaryActionLabel() != null;
        boolean hasSlots = supportsSaveSlots();
        boolean hasHistory = eventHistoryTitle() != null;
        boolean hasGuide = modeGuideTitle() != null;
        boolean hasMore = hasSlots || hasHistory || hasGuide;
        if (rectWidth == getWidth() && rectHeight == getHeight()
                && rectLeftHanded == leftHanded && rectHasPrimary == primary
                && rectHasSaveSlots == hasSlots && rectHasHistory == hasHistory && rectHasGuide == hasGuide) return;
        rectWidth = getWidth(); rectHeight = getHeight();
        rectLeftHanded = leftHanded; rectHasPrimary = primary;
        rectHasSaveSlots = hasSlots; rectHasHistory = hasHistory; rectHasGuide = hasGuide;
        float size = s();
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;

        // Compact inline primary button (used only when showInlinePrimaryAction() is true)
        float inW = Math.min(getWidth() * 0.44f, dp(110));
        float inH = Math.max(dp(28), size * 0.115f);
        float inBottom = getHeight() - (roundScreen ? size * 0.045f : dp(4));
        inlinePrimaryRect.set(cx - inW / 2f, inBottom - inH, cx + inW / 2f, inBottom);

        // Consolidated floating control menu overlay (max 3 spacious rows!)
        int rows = 2 + (primary ? 1 : 0);
        float cardW = Math.min(getWidth() * (roundScreen ? 0.72f : 0.84f), dp(220));
        float btnH = Math.max(dp(32), Math.min(dp(40), size * 0.138f));
        float gap = Math.max(dp(6), size * 0.022f);
        float pad = dp(9);
        float cardH = pad * 2f + rows * btnH + (rows - 1) * gap;
        overlayCardRect.set(cx - cardW / 2f, cy - cardH / 2f, cx + cardW / 2f, cy + cardH / 2f);

        float innerL = overlayCardRect.left + pad;
        float innerR = overlayCardRect.right - pad;
        float yCursor = overlayCardRect.top + pad;

        if (primary) {
            primaryRect.set(innerL, yCursor, innerR, yCursor + btnH);
            yCursor += btnH + gap;
        } else {
            primaryRect.setEmpty();
        }
        resumeRect.set(innerL, yCursor, innerR, yCursor + btnH);
        yCursor += btnH + gap;

        float halfW = (innerR - innerL - gap) / 2f;
        if (hasMore) {
            // Secondary items (存档槽 / 战报记录 / 玩法说明 / 重开) consolidated into "更多选项"
            restartRect.setEmpty();
            RectF physicalLeft = leftHanded ? menuRect : moreBtnRect;
            RectF physicalRight = leftHanded ? moreBtnRect : menuRect;
            physicalLeft.set(innerL, yCursor, innerL + halfW, yCursor + btnH);
            physicalRight.set(innerL + halfW + gap, yCursor, innerR, yCursor + btnH);
        } else {
            moreBtnRect.setEmpty();
            RectF physicalLeft = leftHanded ? menuRect : restartRect;
            RectF physicalRight = leftHanded ? restartRect : menuRect;
            physicalLeft.set(innerL, yCursor, innerL + halfW, yCursor + btnH);
            physicalRight.set(innerL + halfW + gap, yCursor, innerR, yCursor + btnH);
        }

        // "更多选项" sub-page geometry
        boolean hasInfoRow = hasHistory || hasGuide;
        int mRows = 1 + (hasSlots ? 1 : 0) + (hasInfoRow ? 1 : 0);
        float mCardW = Math.min(getWidth() * (roundScreen ? 0.76f : 0.86f), dp(232));
        float mPad = dp(8);
        float mHeaderH = Math.max(dp(18), size * 0.068f);
        float mRowH = mRows >= 3
                ? Math.max(dp(28), Math.min(dp(34), size * 0.120f))
                : Math.max(dp(31), Math.min(dp(38), size * 0.130f));
        float mGap = Math.max(dp(5), size * 0.018f);
        float mCardH = mPad * 2f + mHeaderH + mRows * mRowH + (mRows - 1) * mGap;
        moreCardRect.set(cx - mCardW / 2f, cy - mCardH / 2f, cx + mCardW / 2f, cy + mCardH / 2f);
        float mInL = moreCardRect.left + mPad;
        float mInR = moreCardRect.right - mPad;
        float my = moreCardRect.top + mPad + mHeaderH;

        if (hasSlots) {
            moreSlotsRect.set(mInL, my, mInR, my + mRowH);
            my += mRowH + mGap;
        } else {
            moreSlotsRect.setEmpty();
        }
        if (hasHistory && hasGuide) {
            float mHalfW = (mInR - mInL - mGap) / 2f;
            moreHistoryRect.set(mInL, my, mInL + mHalfW, my + mRowH);
            moreGuideRect.set(mInL + mHalfW + mGap, my, mInR, my + mRowH);
            my += mRowH + mGap;
        } else if (hasHistory) {
            moreHistoryRect.set(mInL, my, mInR, my + mRowH);
            moreGuideRect.setEmpty();
            my += mRowH + mGap;
        } else if (hasGuide) {
            moreHistoryRect.setEmpty();
            moreGuideRect.set(mInL, my, mInR, my + mRowH);
            my += mRowH + mGap;
        } else {
            moreHistoryRect.setEmpty();
            moreGuideRect.setEmpty();
        }
        float mHalfBot = (mInR - mInL - mGap) / 2f;
        moreRestartRect.set(mInL, my, mInL + mHalfBot, my + mRowH);
        moreBackRect.set(mInL + mHalfBot + mGap, my, mInR, my + mRowH);

        // Multi-slot save picker card geometry (compact, safe inside round bezel)
        float sCardW = Math.min(getWidth() * (roundScreen ? 0.78f : 0.88f), dp(236));
        float sPad = dp(8);
        float sHeaderH = Math.max(dp(18), size * 0.068f);
        float sRowH = Math.max(dp(28), Math.min(dp(34), size * 0.120f));
        float sGap = Math.max(dp(4.5f), size * 0.016f);
        float sBackH = Math.max(dp(26), Math.min(dp(32), size * 0.110f));
        float sCardH = sPad * 2f + sHeaderH + 3 * sRowH + 3 * sGap + sBackH;
        slotCardRect.set(cx - sCardW / 2f, cy - sCardH / 2f, cx + sCardW / 2f, cy + sCardH / 2f);

        float sInL = slotCardRect.left + sPad;
        float sInR = slotCardRect.right - sPad;
        float sInW = sInR - sInL;
        float btnW = Math.max(dp(34), sInW * 0.245f);
        float btnGap = dp(4);
        float sy = slotCardRect.top + sPad + sHeaderH;
        for (int i = 0; i < 3; i++) {
            float loadR = sInR;
            float loadL = loadR - btnW;
            float saveR = loadL - btnGap;
            float saveL = saveR - btnW;
            slotSaveRects[i].set(saveL, sy, saveR, sy + sRowH);
            slotLoadRects[i].set(loadL, sy, loadR, sy + sRowH);
            sy += sRowH + sGap;
        }
        slotBackRect.set(sInL + sInW * 0.18f, sy, sInR - sInW * 0.18f, sy + sBackH);

        // Event history / Mode guide sub-page geometry (safe inside round bezel, roomy for large text)
        float hCardW = Math.min(getWidth() * (roundScreen ? 0.82f : 0.92f), dp(276));
        float hCardH = Math.min(getHeight() * (roundScreen ? 0.75f : 0.84f), dp(240));
        historyCardRect.set(cx - hCardW / 2f, cy - hCardH / 2f, cx + hCardW / 2f, cy + hCardH / 2f);
        float hPad = dp(8);
        float hInL = historyCardRect.left + hPad;
        float hInR = historyCardRect.right - hPad;
        float hBtnH = Math.max(dp(24), Math.min(dp(30), size * 0.102f));
        float hBtnTop = historyCardRect.bottom - hPad - hBtnH;
        float hGap = dp(4);
        float hBtnW = (hInR - hInL - hGap * 2f) / 3f;
        historyPrevRect.set(hInL, hBtnTop, hInL + hBtnW, hBtnTop + hBtnH);
        historyBackRect.set(hInL + hBtnW + hGap, hBtnTop, hInL + hBtnW * 2f + hGap, hBtnTop + hBtnH);
        historyNextRect.set(hInL + (hBtnW + hGap) * 2f, hBtnTop, hInR, hBtnTop + hBtnH);
    }

    private int overlayControlAt(float x, float y) {
        updateBottomRects();
        if (!hasMoreOptions() && restartRect.contains(x, y)) return 0;
        if (menuRect.contains(x, y)) return 1;
        if (primaryActionLabel() != null && primaryRect.contains(x, y)) return 2;
        if (resumeRect.contains(x, y)) return 3;
        if (hasMoreOptions() && moreBtnRect.contains(x, y)) return 6;
        return -1;
    }

    private int moreControlAt(float x, float y) {
        updateBottomRects();
        if (supportsSaveSlots() && moreSlotsRect.contains(x, y)) return 10;
        if (eventHistoryTitle() != null && moreHistoryRect.contains(x, y)) return 11;
        if (modeGuideTitle() != null && moreGuideRect.contains(x, y)) return 12;
        if (moreRestartRect.contains(x, y)) return 13;
        if (moreBackRect.contains(x, y)) return 99;
        return -1;
    }

    private int historyControlAt(float x, float y) {
        updateBottomRects();
        if (historyPrevRect.contains(x, y)) return 1;
        if (historyBackRect.contains(x, y)) return 99;
        if (historyNextRect.contains(x, y)) return 2;
        return -1;
    }

    private int slotControlAt(float x, float y) {
        updateBottomRects();
        for (int i = 0; i < 3; i++) {
            if (slotSaveRects[i].contains(x, y)) return i;
            if (slotLoadRects[i].contains(x, y)) return 10 + i;
        }
        if (slotBackRect.contains(x, y)) return 99;
        return -1;
    }

    private void openMenuOverlay() {
        if (resultVisible || menuOverlayVisible || moreOverlayVisible || saveSlotOverlayVisible || historyOverlayVisible || guideOverlayVisible) return;
        if (gameInitialized && supportsSaveSlots()) {
            saveGameAutoSafe();
        }
        menuOverlayVisible = true;
        saveSlotOverlayVisible = false;
        pendingControl = -1;
        pressedControl = -1;
        if (supportsFocusAutoPause()) onGamePause();
        haptic(HapticFeedbackConstants.CLOCK_TICK);
        sound(SoundManager.CLICK);
        invalidate();
    }

    private void closeMenuOverlay() {
        if (!menuOverlayVisible && !moreOverlayVisible && !saveSlotOverlayVisible && !historyOverlayVisible && !guideOverlayVisible) return;
        menuOverlayVisible = false;
        moreOverlayVisible = false;
        saveSlotOverlayVisible = false;
        historyOverlayVisible = false;
        guideOverlayVisible = false;
        pendingControl = -1;
        pressedControl = -1;
        pressedSlotControl = -1;
        onGameResume();
        invalidate();
    }

    private void drawBottomControls(Canvas c) {
        updateBottomRects();
        if (guideOverlayVisible) {
            drawPagedTextOverlay(c, modeGuideTitle(), modeGuideLines(), guidePage, "暂无玩法说明", false);
            return;
        }
        if (historyOverlayVisible) {
            drawPagedTextOverlay(c, eventHistoryTitle(), eventHistoryEntries(), historyPage, "暂无战报记录", true);
            return;
        }
        if (saveSlotOverlayVisible) {
            drawSaveSlotOverlay(c);
            return;
        }
        if (moreOverlayVisible) {
            drawMoreOverlay(c);
            return;
        }
        if (!menuOverlayVisible) {
            if (showInlinePrimaryAction() && primaryActionLabel() != null) {
                drawPill(c, inlinePrimaryRect, 2, primaryActionLabel(), false, pressedControl == 2);
            } else {
                // Subtle bottom swipe-up handle pill + brief fade-out hint on game entry
                float handleW = Math.min(dp(34), s() * 0.14f);
                float handleH = dp(3.5f);
                float hy = getHeight() - (roundScreen ? Math.max(dp(11), s() * 0.038f) : dp(7));
                pillRect.set(getWidth() / 2f - handleW / 2f, hy - handleH / 2f,
                        getWidth() / 2f + handleW / 2f, hy + handleH / 2f);
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb(125, Color.red(themeMuted), Color.green(themeMuted), Color.blue(themeMuted)));
                c.drawRoundRect(pillRect, handleH / 2f, handleH / 2f, p);
                long age = openedAt > 0L ? (now() - openedAt) : 9999L;
                if (age < 2800L) {
                    float alpha = age < 2100L ? 1f : clamp(1f - (age - 2100L) / 700f, 0f, 1f);
                    int a = (int) (185 * alpha);
                    textFit(c, "底边上滑 / 双击顶部 菜单", getWidth() / 2f, hy - dp(7),
                            s() * 0.019f, Color.argb(a, Color.red(themeMuted), Color.green(themeMuted), Color.blue(themeMuted)),
                            false, Paint.Align.CENTER, getWidth() * 0.56f);
                    invalidateSoon(45L);
                }
            }
            return;
        }

        // Translucent fullscreen scrim + floating M3E control card
        long time = now();
        if (pendingControl >= 0 && time > pendingControlUntil) pendingControl = -1;
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb(190, 0, 0, 0));
        c.drawRect(0, 0, getWidth(), getHeight(), p);

        float cardRadius = Math.min(dp(24), overlayCardRect.height() * 0.16f);
        p.setColor(themeSurface);
        c.drawRoundRect(overlayCardRect, cardRadius, cardRadius, p);
        if (richEffectsEnabled()) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, dp(0.8f)));
            p.setColor(Color.argb(72, Color.red(themePrimary), Color.green(themePrimary), Color.blue(themePrimary)));
            c.drawRoundRect(overlayCardRect, cardRadius, cardRadius, p);
            p.setStyle(Paint.Style.FILL);
        }

        String primaryLabel = primaryActionLabel();
        if (primaryLabel != null) {
            drawAccentPill(c, primaryRect, 2, primaryLabel, pressedControl == 2);
        }
        drawPill(c, resumeRect, 3, "继续游戏", false, pressedControl == 3);
        if (hasMoreOptions()) {
            drawPill(c, moreBtnRect, 6, "更多选项", false, pressedControl == 6);
        } else {
            drawPill(c, restartRect, 0, pendingControl == 0 ? "确认重开" : "重开", pendingControl == 0, pressedControl == 0);
        }
        drawPill(c, menuRect, 1, pendingControl == 1 ? "确认退出" : "退出", pendingControl == 1, pressedControl == 1);
        if (pendingControl >= 0) invalidateSoon(Math.max(1, pendingControlUntil - time + 1));
    }

    private void drawSaveSlotOverlay(Canvas c) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb(200, 0, 0, 0));
        c.drawRect(0, 0, getWidth(), getHeight(), p);

        float cardRadius = Math.min(dp(22), slotCardRect.height() * 0.14f);
        p.setColor(themeSurface);
        c.drawRoundRect(slotCardRect, cardRadius, cardRadius, p);
        if (richEffectsEnabled()) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, dp(0.8f)));
            p.setColor(Color.argb(80, Color.red(themePrimary), Color.green(themePrimary), Color.blue(themePrimary)));
            c.drawRoundRect(slotCardRect, cardRadius, cardRadius, p);
            p.setStyle(Paint.Style.FILL);
        }

        textFit(c, "存档槽位", slotCardRect.centerX(), slotCardRect.top + dp(17),
                s() * 0.032f, themeText, true, Paint.Align.CENTER, slotCardRect.width() * 0.85f);

        String[] labels = { "自动", "槽位1", "槽位2" };
        float labelX = slotCardRect.left + dp(10);
        for (int i = 0; i < 3; i++) {
            boolean has = GameSaveManager.hasSlot(prefs, gameMode(), i);
            float rowTop = slotSaveRects[i].top;
            float rowBot = slotSaveRects[i].bottom;
            float labelMaxW = Math.max(dp(30), slotSaveRects[i].left - labelX - dp(4));

            textFit(c, labels[i], labelX, rowTop + (rowBot - rowTop) * 0.45f,
                    s() * 0.025f, themeText, true, Paint.Align.LEFT, labelMaxW);
            textFit(c, slotTimeLabel(i), labelX, rowTop + (rowBot - rowTop) * 0.86f,
                    s() * 0.019f, has ? GOOD : themeMuted, false, Paint.Align.LEFT, labelMaxW);

            drawSlotActionPill(c, slotSaveRects[i], "存", themePrimary, Color.rgb(12, 16, 22), pressedSlotControl == i, true);
            drawSlotActionPill(c, slotLoadRects[i], "读",
                    has ? themeSurfaceHigh : Color.argb(90, 60, 66, 78),
                    has ? themeText : themeMuted,
                    pressedSlotControl == 10 + i, has);
        }

        drawPill(c, slotBackRect, 99, "返回", false, pressedSlotControl == 99);
    }

    private void drawMoreOverlay(Canvas c) {
        long time = now();
        if (pendingControl >= 0 && time > pendingControlUntil) pendingControl = -1;

        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb(200, 0, 0, 0));
        c.drawRect(0, 0, getWidth(), getHeight(), p);

        float cardRadius = Math.min(dp(22), moreCardRect.height() * 0.14f);
        p.setColor(themeSurface);
        c.drawRoundRect(moreCardRect, cardRadius, cardRadius, p);
        if (richEffectsEnabled()) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, dp(0.8f)));
            p.setColor(Color.argb(80, Color.red(themePrimary), Color.green(themePrimary), Color.blue(themePrimary)));
            c.drawRoundRect(moreCardRect, cardRadius, cardRadius, p);
            p.setStyle(Paint.Style.FILL);
        }

        textFit(c, "更多选项", moreCardRect.centerX(), moreCardRect.top + dp(17),
                s() * 0.032f, themeText, true, Paint.Align.CENTER, moreCardRect.width() * 0.85f);

        if (supportsSaveSlots()) {
            drawPill(c, moreSlotsRect, 10, "存档槽 · 存/读", false, pressedMoreControl == 10);
        }
        if (eventHistoryTitle() != null) {
            java.util.List<String> entries = eventHistoryEntries();
            int cnt = entries == null ? 0 : entries.size();
            String hLabel = cnt > 0 ? "战报(" + cnt + ")" : "战报记录";
            drawPill(c, moreHistoryRect, 11, hLabel, false, pressedMoreControl == 11);
        }
        if (modeGuideTitle() != null) {
            drawPill(c, moreGuideRect, 12, "玩法说明", false, pressedMoreControl == 12);
        }
        drawPill(c, moreRestartRect, 13, pendingControl == 0 ? "确认重开" : "重开", pendingControl == 0, pressedMoreControl == 13);
        drawPill(c, moreBackRect, 99, "返回", false, pressedMoreControl == 99);
        if (pendingControl >= 0) invalidateSoon(Math.max(1, pendingControlUntil - time + 1));
    }

    private void drawPagedTextOverlay(Canvas c, String rawTitle, java.util.List<String> entries,
                                      int page, String emptyText, boolean highlightFirst) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb(205, 0, 0, 0));
        c.drawRect(0, 0, getWidth(), getHeight(), p);

        float cardRadius = Math.min(dp(22), historyCardRect.height() * 0.14f);
        p.setColor(themeSurface);
        c.drawRoundRect(historyCardRect, cardRadius, cardRadius, p);
        if (richEffectsEnabled()) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, dp(0.8f)));
            p.setColor(Color.argb(80, Color.red(themePrimary), Color.green(themePrimary), Color.blue(themePrimary)));
            c.drawRoundRect(historyCardRect, cardRadius, cardRadius, p);
            p.setStyle(Paint.Style.FILL);
        }

        int total = entries == null ? 0 : entries.size();
        int perPage = 3;
        int totalPages = Math.max(1, (total + perPage - 1) / perPage);
        int curPage = Math.max(0, Math.min(page, totalPages - 1));

        String title = rawTitle == null ? "详情" : rawTitle;
        String header = total > 0 ? title + " " + (curPage + 1) + "/" + totalPages : title;
        textFit(c, header, historyCardRect.centerX(), historyCardRect.top + dp(19),
                s() * 0.036f, themeText, true, Paint.Align.CENTER, historyCardRect.width() * 0.88f);

        float listTop = historyCardRect.top + dp(28);
        float listBot = historyBackRect.top - dp(5);
        float listH = Math.max(dp(48), listBot - listTop);
        float rowH = listH / perPage;
        float rowL = historyCardRect.left + dp(8);
        float rowR = historyCardRect.right - dp(8);
        float maxTextW = Math.max(dp(40), (rowR - rowL) - dp(12));
        float fontSize = Math.max(dp(11.5f), s() * 0.036f);

        if (total == 0) {
            textFit(c, emptyText, historyCardRect.centerX(), listTop + listH * 0.52f,
                    s() * 0.036f, themeMuted, false, Paint.Align.CENTER, maxTextW);
        } else {
            int start = curPage * perPage;
            for (int i = 0; i < perPage; i++) {
                int idx = start + i;
                if (idx >= total) break;
                float ryTop = listTop + i * rowH;
                float ryBot = ryTop + rowH - dp(3.5f);
                pillRect.set(rowL, ryTop, rowR, ryBot);
                boolean accentRow = highlightFirst && (idx == 0);
                p.setStyle(Paint.Style.FILL);
                p.setColor(accentRow ? Color.argb(58, Color.red(themePrimary), Color.green(themePrimary), Color.blue(themePrimary))
                        : themeSurfaceHigh);
                c.drawRoundRect(pillRect, dp(8), dp(8), p);

                String line = entries.get(idx);
                int fg = accentRow ? themePrimary : themeText;
                p.setTextSize(fontSize);
                p.setFakeBoldText(accentRow);
                int split = p.breakText(line, true, maxTextW, null);
                if (split >= line.length()) {
                    textFit(c, line, rowL + dp(6), pillRect.centerY() + fontSize * 0.34f,
                            fontSize, fg, accentRow, Paint.Align.LEFT, maxTextW);
                } else {
                    String line1 = line.substring(0, split);
                    String line2 = line.substring(split);
                    float midY = pillRect.centerY();
                    textFit(c, line1, rowL + dp(6), midY - fontSize * 0.16f,
                            fontSize, fg, accentRow, Paint.Align.LEFT, maxTextW);
                    textFit(c, line2, rowL + dp(6), midY + fontSize * 0.94f,
                            fontSize, fg, accentRow, Paint.Align.LEFT, maxTextW);
                }
            }
        }

        boolean canPrev = curPage > 0;
        boolean canNext = curPage + 1 < totalPages;
        drawSlotActionPill(c, historyPrevRect, "上页",
                canPrev ? themeSurfaceHigh : Color.argb(75, 60, 66, 78),
                canPrev ? themeText : themeMuted, pressedHistoryControl == 1, canPrev);
        drawSlotActionPill(c, historyBackRect, "返回",
                themePrimary, Color.rgb(12, 16, 22), pressedHistoryControl == 99, true);
        drawSlotActionPill(c, historyNextRect, "下页",
                canNext ? themeSurfaceHigh : Color.argb(75, 60, 66, 78),
                canNext ? themeText : themeMuted, pressedHistoryControl == 2, canNext);
    }

    private void drawSlotActionPill(Canvas c, RectF rect, String label, int bg, int fg, boolean pressed, boolean enabled) {
        pillRect.set(rect);
        if (pressed && enabled) pillRect.inset(rect.width() * 0.05f, rect.height() * 0.07f);
        float radius = pillRect.height() / 2f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(bg);
        p.setAlpha(pressed ? 210 : 255);
        c.drawRoundRect(pillRect, radius, radius, p);
        p.setAlpha(255);
        textFit(c, label, pillRect.centerX(), pillRect.centerY() + pillRect.height() * 0.13f,
                pillRect.height() * 0.38f, fg, true, Paint.Align.CENTER, pillRect.width() * 0.84f);
    }

    private void drawAccentPill(Canvas c, RectF rect, int which, String label, boolean pressed) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(themePrimary);
        pillRect.set(rect);
        if (pressed) pillRect.inset(rect.width() * 0.03f, rect.height() * 0.06f);
        float radius = pillRect.height() / 2f;
        p.setAlpha(pressed ? 215 : 255);
        c.drawRoundRect(pillRect, radius, radius, p);
        p.setAlpha(255);
        textFit(c, label, pillRect.centerX(), pillRect.centerY() + pillRect.height() * .11f,
                pillRect.height() * .30f, Color.rgb(12, 16, 22), true, Paint.Align.CENTER, pillRect.width() * .84f);
    }

    private void drawPill(Canvas c, RectF rect, int which, String label, boolean danger, boolean pressed) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(danger ? chromeDangerColor() : chromeSurfaceColor());
        float scale = 1f;
        if (animationsEnabled()) {
            if (pressed) scale = .925f;
            else if (releaseControl == which) {
                float t = clamp((now() - releaseControlAt) / 240f, 0f, 1f);
                scale = .925f + .075f * easeOutBack(t);
                if (t < 1f) animateNext(); else releaseControl = -1;
            }
        }
        pillRect.set(rect);
        float dx = rect.width() * (1f - scale) / 2f, dy = rect.height() * (1f - scale) / 2f;
        pillRect.inset(dx, dy);
        float radius = pillRect.height() / 2f;
        p.setAlpha(pressed ? 215 : 255);
        c.drawRoundRect(pillRect, radius, radius, p);
        if (richEffectsEnabled() && !danger) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, dp(.7f)));
            p.setColor(Color.argb(45, 255, 255, 255));
            c.drawRoundRect(pillRect, radius, radius, p);
            p.setStyle(Paint.Style.FILL);
        }
        p.setAlpha(255);
        int labelColor = danger ? chromeOnDangerColor() : chromeTextColor();
        textFit(c, label, pillRect.centerX(), pillRect.centerY() + pillRect.height() * .11f,
                pillRect.height() * .27f, labelColor, true, Paint.Align.CENTER, pillRect.width() * .82f);
    }

    private void handleBottomControl(int which) {
        if (which == 3) { closeMenuOverlay(); return; }
        if (which == 6) {
            moreOverlayVisible = true;
            pendingControl = -1;
            pressedMoreControl = -1;
            haptic(HapticFeedbackConstants.CLOCK_TICK);
            sound(SoundManager.CLICK);
            invalidate();
            return;
        }
        if (which == 2) { menuOverlayVisible = false; onPrimaryAction(); onGameResume(); invalidate(); return; }
        long time = now();
        if (pendingControl == which && time <= pendingControlUntil) {
            pendingControl = -1;
            if (which == 0) {
                clearSavedGameIfMine();
                prepareForFreshRound();
                resetGame();
                gameInitialized = true;
                invalidate();
            } else {
                persistCurrentState();
                if (hostListener != null) hostListener.onExitToHub();
            }
            return;
        }
        pendingControl = which;
        pendingControlUntil = time + 1400;
        haptic(HapticFeedbackConstants.CLOCK_TICK);
        sound(SoundManager.CLICK);
        invalidate();
    }


    private void drawStartCountdown(Canvas c) {
        if (countdownStartedAt == 0L) return;
        long elapsed = now() - countdownStartedAt;
        if (elapsed >= 2600L) { countdownStartedAt = 0L; return; }
        int phase = (int)(elapsed / 650L);
        String label = phase == 0 ? "3" : phase == 1 ? "2" : phase == 2 ? "1" : "GO";
        float local = (elapsed % 650L) / 650f;
        float alpha = 1f - clamp((local - .55f) / .45f, 0f, 1f);
        float scale = .84f + .16f * easeOutBack(clamp(local * 1.7f, 0f, 1f));
        p.setColor(Color.argb((int)(120 * alpha), 0, 0, 0));
        c.drawCircle(getWidth()/2f, getHeight()/2f, s()*.17f, p);
        p.setAlpha((int)(255 * alpha));
        text(c, label, getWidth()/2f, getHeight()/2f + s()*.035f, s()*.13f*scale, TEXT, true, Paint.Align.CENTER);
        p.setAlpha(255);
        animateNext();
    }

    private void drawScorePopup(Canvas c) {
        if (scorePopupStartedAt == 0L) return;
        boolean longMsg = scorePopupText.length() > 6;
        float duration = longMsg ? 2200f : 920f;
        float t = clamp((now() - scorePopupStartedAt) / duration, 0f, 1f);
        if (t >= 1f) { scorePopupStartedAt = 0L; scorePopupText = ""; return; }
        float alpha = longMsg ? (t < 0.72f ? 1f : (1f - (t - 0.72f) / 0.28f)) : (1f - t);
        float y = gameTop() + s() * (longMsg ? .135f : .16f) - s() * (longMsg ? .025f : .06f) * easeOutCubic(t);
        if (longMsg) {
            float maxW = getWidth() * (roundScreen ? 0.76f : 0.88f);
            float padH = dp(10);
            float pillH = Math.max(dp(22), s() * 0.072f);
            pillRect.set(getWidth() / 2f - maxW / 2f, y - pillH * 0.68f, getWidth() / 2f + maxW / 2f, y + pillH * 0.32f);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int)(210 * alpha), 15, 23, 42));
            c.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, p);
            p.setAlpha((int)(255 * alpha));
            textFit(c, scorePopupText, getWidth() / 2f, y, s() * 0.032f, GOOD, true, Paint.Align.CENTER, maxW - padH);
            p.setAlpha(255);
        } else {
            p.setAlpha((int)(255 * alpha));
            text(c, scorePopupText, getWidth() / 2f, y, s() * .038f, GOOD, true, Paint.Align.CENTER);
            p.setAlpha(255);
        }
        animateNext();
    }

    private void drawFocusPauseOverlay(Canvas c) {
        if (!focusPaused || resultVisible || menuOverlayVisible || moreOverlayVisible
                || saveSlotOverlayVisible || historyOverlayVisible || guideOverlayVisible) return;
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb(175, 0, 0, 0));
        c.drawRect(0, gameTop(), getWidth(), gameBottom(), p);
        float w = s() * .64f, h = s() * .20f;
        float cy = (gameTop() + gameBottom()) / 2f;
        resultRect.set((getWidth() - w) / 2f, cy - h / 2f, (getWidth() + w) / 2f, cy + h / 2f);
        float r = Math.min(dp(22), h * .45f);
        p.setColor(themeSurfaceHigh);
        c.drawRoundRect(resultRect, r, r, p);
        textFit(c, "已暂停", resultRect.centerX(), resultRect.top + h * .44f, s() * .044f,
                themePrimary, true, Paint.Align.CENTER, w * .84f);
        textFit(c, "轻点继续游戏", resultRect.centerX(), resultRect.top + h * .77f, s() * .026f,
                themeMuted, false, Paint.Align.CENTER, w * .84f);
    }

    private void drawResult(Canvas c) {
        if (!resultVisible) return;
        float elapsed = now() - resultShownAt;
        float dimIntro = animationsEnabled() ? clamp(elapsed / 180f, 0f, 1f) : 1f;
        float intro = animationsEnabled() ? clamp((elapsed - 90f) / 300f, 0f, 1f) : 1f;
        float eased = animationsEnabled() ? easeOutBack(intro) : 1f;
        float alphaEase = easeOutCubic(dimIntro);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int)(205 * alphaEase), 0, 0, 0));
        c.drawRect(0, 0, getWidth(), getHeight(), p);
        float width = s() * (roundScreen ? .75f : .84f);
        float height = s() * .38f;
        float scale = .86f + .14f * eased;
        float sw = width * scale, sh = height * scale;
        resultRect.set((getWidth() - sw) / 2f, (getHeight() - sh) / 2f,
                (getWidth() + sw) / 2f, (getHeight() + sh) / 2f);
        RectF card = resultRect;
        if (intro <= 0f) { animateNext(); return; }
        float cardRadius = Math.min(dp(26), sh * .20f);
        p.setColor(themeSurfaceHigh);
        c.drawRoundRect(card, cardRadius, cardRadius, p);
        int accent = resultKind > 0 ? GOOD : resultKind < 0 ? BAD : themePrimary;
        if (richEffectsEnabled()) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, dp(.9f)));
            p.setColor(Color.argb(95, Color.red(accent), Color.green(accent), Color.blue(accent)));
            c.drawRoundRect(card, cardRadius, cardRadius, p);
            p.setStyle(Paint.Style.FILL);
        }
        // Expressive M3 accent pill indicator at the top of the result card.
        float barW = sw * .24f, barH = Math.max(dp(3), sh * .035f);
        pillRect.set(card.centerX() - barW / 2f, card.top + sh * .09f,
                card.centerX() + barW / 2f, card.top + sh * .09f + barH);
        p.setColor(accent);
        c.drawRoundRect(pillRect, barH / 2f, barH / 2f, p);

        if (intro < 1f || dimIntro < 1f) animateNext();
        textFit(c, resultTitle, card.centerX(), card.top + sh * .39f, s() * .056f,
                accent, true, Paint.Align.CENTER, sw * .84f);
        textFit(c, resultSubtitle, card.centerX(), card.top + sh * .59f, s() * .031f,
                themeText, false, Paint.Align.CENTER, sw * .84f);

        // Soft tonal CTA pill for "轻点再来一局".
        float ctaW = sw * .66f, ctaH = sh * .21f;
        pillRect.set(card.centerX() - ctaW / 2f, card.bottom - sh * .09f - ctaH,
                card.centerX() + ctaW / 2f, card.bottom - sh * .09f);
        p.setColor(themeSurface);
        c.drawRoundRect(pillRect, ctaH / 2f, ctaH / 2f, p);
        textFit(c, "轻点再来一局", pillRect.centerX(), pillRect.centerY() + ctaH * .14f, s() * .026f,
                themePrimary, true, Paint.Align.CENTER, ctaW * .86f);
    }

    @Override public final boolean onTouchEvent(MotionEvent event) {
        float x = event.getX(), y = event.getY();
        int action = event.getActionMasked();
        if (resultVisible) {
            if (action == MotionEvent.ACTION_UP && now() - resultShownAt > 220) {
                prepareForFreshRound();
                resetGame();
                gameInitialized = true;
                invalidate();
            }
            return true;
        }

        // Mode guide or Event history sub-page intercepts all touches while open
        if (guideOverlayVisible || historyOverlayVisible) {
            int ctrl = historyControlAt(x, y);
            if (action == MotionEvent.ACTION_DOWN) {
                pressedHistoryControl = ctrl;
                invalidate();
                return true;
            }
            if (action == MotionEvent.ACTION_CANCEL) {
                pressedHistoryControl = -1;
                invalidate();
                return true;
            }
            if (action == MotionEvent.ACTION_UP) {
                if (ctrl >= 0 && ctrl == pressedHistoryControl) {
                    pressedHistoryControl = -1;
                    java.util.List<String> entries = guideOverlayVisible ? modeGuideLines() : eventHistoryEntries();
                    int total = entries == null ? 0 : entries.size();
                    int totalPages = Math.max(1, (total + 2) / 3);
                    if (ctrl == 99) {
                        guideOverlayVisible = false;
                        historyOverlayVisible = false;
                        haptic(HapticFeedbackConstants.CLOCK_TICK);
                    } else if (ctrl == 1) {
                        if (guideOverlayVisible && guidePage > 0) { guidePage--; haptic(HapticFeedbackConstants.CLOCK_TICK); }
                        else if (historyOverlayVisible && historyPage > 0) { historyPage--; haptic(HapticFeedbackConstants.CLOCK_TICK); }
                    } else if (ctrl == 2) {
                        if (guideOverlayVisible && guidePage + 1 < totalPages) { guidePage++; haptic(HapticFeedbackConstants.CLOCK_TICK); }
                        else if (historyOverlayVisible && historyPage + 1 < totalPages) { historyPage++; haptic(HapticFeedbackConstants.CLOCK_TICK); }
                    }
                    invalidate();
                } else {
                    pressedHistoryControl = -1;
                    if (!historyCardRect.contains(x, y)) {
                        guideOverlayVisible = false;
                        historyOverlayVisible = false;
                    }
                    invalidate();
                }
            }
            return true;
        }

        // Multi-slot save picker overlay intercepts all touches while open
        if (saveSlotOverlayVisible) {
            int ctrl = slotControlAt(x, y);
            if (action == MotionEvent.ACTION_DOWN) {
                pressedSlotControl = ctrl;
                invalidate();
                return true;
            }
            if (action == MotionEvent.ACTION_CANCEL) {
                pressedSlotControl = -1;
                invalidate();
                return true;
            }
            if (action == MotionEvent.ACTION_UP) {
                if (ctrl >= 0 && ctrl == pressedSlotControl) {
                    pressedSlotControl = -1;
                    if (ctrl == 99) {
                        saveSlotOverlayVisible = false;
                        haptic(HapticFeedbackConstants.CLOCK_TICK);
                        invalidate();
                    } else if (ctrl < 3) {
                        saveToSlot(ctrl);
                    } else if (ctrl >= 10 && ctrl < 13) {
                        loadFromSlot(ctrl - 10);
                    }
                } else {
                    pressedSlotControl = -1;
                    if (!slotCardRect.contains(x, y)) {
                        saveSlotOverlayVisible = false;
                    }
                    invalidate();
                }
            }
            return true;
        }

        // "更多选项" sub-page intercepts all touches while open
        if (moreOverlayVisible) {
            int ctrl = moreControlAt(x, y);
            if (action == MotionEvent.ACTION_DOWN) {
                pressedMoreControl = ctrl;
                invalidate();
                return true;
            }
            if (action == MotionEvent.ACTION_CANCEL) {
                pressedMoreControl = -1;
                invalidate();
                return true;
            }
            if (action == MotionEvent.ACTION_UP) {
                if (ctrl >= 0 && ctrl == pressedMoreControl) {
                    pressedMoreControl = -1;
                    if (ctrl == 99) {
                        moreOverlayVisible = false;
                        pendingControl = -1;
                        haptic(HapticFeedbackConstants.CLOCK_TICK);
                    } else if (ctrl == 10) {
                        saveSlotOverlayVisible = true;
                        pressedSlotControl = -1;
                        haptic(HapticFeedbackConstants.CLOCK_TICK);
                        sound(SoundManager.CLICK);
                    } else if (ctrl == 11) {
                        historyOverlayVisible = true;
                        historyPage = 0;
                        pressedHistoryControl = -1;
                        haptic(HapticFeedbackConstants.CLOCK_TICK);
                        sound(SoundManager.CLICK);
                    } else if (ctrl == 12) {
                        guideOverlayVisible = true;
                        guidePage = 0;
                        pressedHistoryControl = -1;
                        haptic(HapticFeedbackConstants.CLOCK_TICK);
                        sound(SoundManager.CLICK);
                    } else if (ctrl == 13) {
                        handleBottomControl(0); // 2-tap confirm restart
                        return true;
                    }
                    invalidate();
                } else {
                    pressedMoreControl = -1;
                    if (!moreCardRect.contains(x, y)) {
                        moreOverlayVisible = false;
                        pendingControl = -1;
                    }
                    invalidate();
                }
            }
            return true;
        }

        // Floating control overlay intercepts all touches while open
        if (menuOverlayVisible) {
            int ctrl = overlayControlAt(x, y);
            if (action == MotionEvent.ACTION_DOWN) {
                pressedControl = ctrl;
                invalidate();
                return true;
            }
            if (action == MotionEvent.ACTION_CANCEL) {
                pressedControl = -1;
                invalidate();
                return true;
            }
            if (action == MotionEvent.ACTION_UP) {
                if (ctrl >= 0 && ctrl == pressedControl) {
                    pressedControl = -1;
                    if (animationsEnabled()) { releaseControl = ctrl; releaseControlAt = now(); }
                    handleBottomControl(ctrl);
                } else {
                    pressedControl = -1;
                    if (!overlayCardRect.contains(x, y)) {
                        closeMenuOverlay();
                    } else {
                        invalidate();
                    }
                }
            }
            return true;
        }

        if (focusPaused) {
            if (action == MotionEvent.ACTION_UP) {
                focusPaused = false;
                onGameResume();
                haptic(HapticFeedbackConstants.CLOCK_TICK);
                invalidate();
            }
            return true;
        }

        boolean hasInlinePrimary = showInlinePrimaryAction() && primaryActionLabel() != null;
        if (action == MotionEvent.ACTION_DOWN) {
            pinching = pinchConsumed = false;
            panConsumed = false;
            lastTouchX = x; lastTouchY = y;
            downX = x;
            downY = y;
            updateBottomRects();
            if (hasInlinePrimary && inlinePrimaryRect.contains(x, y)) {
                pressedControl = 2;
                downInBottomHandle = false;
                downInGame = false;
                invalidate();
                return true;
            }
            pressedControl = -1;
            float bottomTriggerY = getHeight() - (roundScreen ? Math.max(dp(16), s() * 0.058f) : dp(14));
            downInBottomHandle = y >= bottomTriggerY;
            downInGame = !downInBottomHandle;
            if (downInGame) {
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                if (y >= gameTop()) onGameTouchDown(x, y);
            }
            invalidate();
            return true;
        }
        if (action == MotionEvent.ACTION_POINTER_DOWN) {
            if (downInGame && event.getPointerCount() >= 2) {
                pinching = true;
                pinchDistance = pointerDistance(event);
            }
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            if (pinchConsumed) return true;
            if (pinching && event.getPointerCount() >= 2) {
                float distance = pointerDistance(event);
                if (pinchDistance > 1f && distance > 1f) onGamePinchZoom(distance / pinchDistance);
                pinchDistance = distance;
                invalidate();
                return true;
            }
            if (downInGame && pressedControl < 0) {
                if (panConsumed || Math.hypot(x - downX, y - downY) > dp(8)) {
                    if (onGamePan(x - lastTouchX, y - lastTouchY)) panConsumed = true;
                }
                if (!panConsumed) onGameTouchMove(x, y);
                lastTouchX = x; lastTouchY = y;
            }
            return true;
        }
        if (action == MotionEvent.ACTION_POINTER_UP) {
            if (pinching) pinchConsumed = true;
            pinching = false;
            return true;
        }
        if (action == MotionEvent.ACTION_CANCEL) {
            pinching = pinchConsumed = false;
            pressedControl = -1;
            downInGame = false;
            downInBottomHandle = false;
            invalidate();
            return true;
        }
        if (action != MotionEvent.ACTION_UP) return true;
        if (pinching || pinchConsumed || panConsumed) {
            pinching = false;
            pinchConsumed = false;
            panConsumed = false;
            downInGame = false;
            downInBottomHandle = false;
            return true;
        }

        if (pressedControl == 2 && hasInlinePrimary && inlinePrimaryRect.contains(x, y)) {
            pressedControl = -1;
            onPrimaryAction();
            autoSaveThrottled();
            invalidate();
            return true;
        }
        pressedControl = -1;

        float dx = x - downX, dy = y - downY;
        float threshold = Math.max(dp(14), s() * .042f);

        // Only an intentional upward swipe from the very bottom bezel opens the menu;
        // other gestures near the bottom are forwarded to the game so edge rows remain playable.
        if (downInBottomHandle) {
            downInBottomHandle = false;
            if (dy < -Math.max(dp(22), s() * 0.065f) && Math.abs(dy) > Math.abs(dx) * 1.15f) {
                openMenuOverlay();
                return true;
            }
            if (Math.hypot(dx, dy) >= threshold) {
                onGameSwipe(dx, dy);
                autoSaveThrottled();
            } else if (y >= gameTop()) {
                onGameTap(x, y);
                autoSaveThrottled();
            }
            return true;
        }

        if (!downInGame) {
            return true;
        }
        onGameTouchUp(x, y);
        if (Math.hypot(dx, dy) >= threshold) {
            onGameSwipe(dx, dy);
            autoSaveThrottled();
        } else if (downY < gameTop() && y < gameTop()) {
            // Double-tap top title header within 380ms to open floating menu (prevents single-tap misclicks)
            long tNow = now();
            if (tNow - lastHeaderTapAt <= 380L) {
                lastHeaderTapAt = 0L;
                openMenuOverlay();
            } else {
                lastHeaderTapAt = tNow;
            }
        } else if (y >= gameTop()) {
            onGameTap(x, y);
            autoSaveThrottled();
        }
        downInGame = false;
        return true;
    }

    private float pointerDistance(MotionEvent event) {
        if (event.getPointerCount() < 2) return 0f;
        float dx = event.getX(0) - event.getX(1);
        float dy = event.getY(0) - event.getY(1);
        return (float) Math.hypot(dx, dy);
    }

    @Override public boolean onGenericMotionEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_SCROLL
                && event.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER)) {
            float rawDelta = -event.getAxisValue(MotionEvent.AXIS_SCROLL);
            if (guideOverlayVisible || historyOverlayVisible) {
                if (Math.abs(rawDelta) >= 0.15f) {
                    java.util.List<String> entries = guideOverlayVisible ? modeGuideLines() : eventHistoryEntries();
                    int total = entries == null ? 0 : entries.size();
                    int totalPages = Math.max(1, (total + 2) / 3);
                    if (rawDelta > 0f) {
                        if (guideOverlayVisible && guidePage + 1 < totalPages) { guidePage++; HapticsManager.rotaryTick(this, prefs); invalidate(); }
                        else if (historyOverlayVisible && historyPage + 1 < totalPages) { historyPage++; HapticsManager.rotaryTick(this, prefs); invalidate(); }
                    } else {
                        if (guideOverlayVisible && guidePage > 0) { guidePage--; HapticsManager.rotaryTick(this, prefs); invalidate(); }
                        else if (historyOverlayVisible && historyPage > 0) { historyPage--; HapticsManager.rotaryTick(this, prefs); invalidate(); }
                    }
                }
                return true;
            }
            if (resultVisible || focusPaused || menuOverlayVisible || moreOverlayVisible
                    || saveSlotOverlayVisible || startCountdownActive()) return true;
            float delta = rawDelta * AppSettings.rotaryScale(prefs);
            if (delta != 0f && onGameRotary(delta)) {
                HapticsManager.rotaryTick(this, prefs);
                invalidate();
                return true;
            }
        }
        return super.onGenericMotionEvent(event);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        requestFocus();
    }

    @Override public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (!hasWindowFocus) {
            onHostPause();
        } else {
            requestFocus();
            invalidate();
        }
    }

    @Override protected void onDetachedFromWindow() {
        if (gameInitialized && !resultVisible && supportsSaveSlots()) {
            persistCurrentState();
        }
        frames.cancel();
        super.onDetachedFromWindow();
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (frames != null && visibility != VISIBLE) {
            frames.cancel();
            onHostPause();
        } else if (visibility == VISIBLE) {
            invalidate();
        }
    }
}
