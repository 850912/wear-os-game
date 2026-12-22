package com.example.wearboardgames;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * View shell for XiangqiEngine supporting three modes inside 中国象棋:
 * - Standard (标准)
 * - Emperor ("御驾亲征")
 * - Modern Combined Arms ("现代合成作战": 马+士→骑, 车+炮→伞, 车+车→坦, 炮+炮→导, 马+象→机, 兵+兵→特, 象+士→雷)
 */
public final class XiangqiView extends ZoomBoardView {
    private static final int MODE = GameModes.XIANGQI;
    public static final String PREF_LAUNCH_EMPEROR = "xiangqi_launch_emperor";
    public static final String PREF_LAUNCH_MODE = "xiangqi_launch_mode";
    public static final String PREF_LAUNCH_ENDGAME_IDX = "xiangqi_launch_endgame_idx";

    private final XiangqiEngine engine = new XiangqiEngine();
    private int sx = -1, sy = -1, pendingTx = -1, pendingTy = -1;
    private boolean over;
    private int endgameIdx = -1;
    private final RectF wood = new RectF();
    private final ArrayDeque<String> undoStack = new ArrayDeque<>();
    private final ArrayList<String> eventHistory = new ArrayList<>();
    private int eventSeq;

    public XiangqiView(Context context) { super(context); }
    public static boolean supportsMode(int mode) { return mode == MODE; }
    @Override protected int gameMode() { return MODE; }
    @Override protected RectF board() { return gamePanel(roundScreen ? .12f : .09f); }

    @Override protected void resetGame() {
        cancelAi();
        viewport.reset();
        int dailySeed = DailyChallenge.consumePendingSeed(prefs, MODE);
        int requestedEndgame = dailySeed >= 0 ? dailySeed : prefs.getInt(PREF_LAUNCH_ENDGAME_IDX, -1);
        if (requestedEndgame >= 0) {
            // If replaying after winning an endgame, advance to the next classic puzzle
            if (endgameIdx >= 0 && over && dailySeed < 0) {
                endgameIdx = (endgameIdx + 1) % XiangqiEndgames.count();
                prefs.edit().putInt(PREF_LAUNCH_ENDGAME_IDX, endgameIdx).apply();
            } else {
                endgameIdx = Math.floorMod(requestedEndgame, XiangqiEndgames.count());
            }
            XiangqiEndgames.EndgamePuzzle puzzle = XiangqiEndgames.get(endgameIdx);
            engine.loadCustomBoard(puzzle.rows, true);
        } else {
            endgameIdx = -1;
            int launchMode = prefs.getInt(PREF_LAUNCH_MODE,
                    prefs.getBoolean(PREF_LAUNCH_EMPEROR, false) ? XiangqiEngine.RULE_EMPEROR : XiangqiEngine.RULE_STANDARD);
            engine.setRuleMode(launchMode);
            engine.reset();
        }
        undoStack.clear();
        eventHistory.clear();
        eventSeq = 0;
        clearSelection();
        over = false;
    }

    @Override protected String primaryActionLabel() {
        return (!over && !undoStack.isEmpty()) ? "悔棋 (" + undoStack.size() + ")" : null;
    }

    @Override protected String eventHistoryTitle() {
        return engine.isModernRules() ? "战报记录" : null;
    }

    @Override protected List<String> eventHistoryEntries() {
        return eventHistory;
    }

    @Override protected String modeGuideTitle() {
        if (endgameIdx >= 0) return "残局提示";
        if (engine.isJiangMode()) return "老蒋模式说明";
        if (engine.isModernMode()) return "现代作战说明";
        return null;
    }

    @Override protected List<String> modeGuideLines() {
        if (endgameIdx >= 0) {
            XiangqiEndgames.EndgamePuzzle puz = XiangqiEndgames.get(endgameIdx);
            return Arrays.asList(
                    "当前残局：第 " + (endgameIdx + 1) + "/" + XiangqiEndgames.count() + " 关 · " + puz.name,
                    "破局思路：" + puz.hint,
                    "红方先手，将死黑方即可通关并解锁下一局"
            );
        }
        if (engine.isJiangMode()) {
            return Arrays.asList(
                    "开局满编现代旅·自带$2军费·双帅皆「蒋」",
                    "连点「蒋」花$2~$3买导/坦/机 · 连点「兵」花$2升骑/特",
                    "每走2步触发26种民国奇趣事件",
                    "吃空饷掉盾/截胡与急电花$2刷坦导",
                    "凯申物流送对面/批错公文调偏",
                    "机枪左移五米/写日记补卫或团",
                    "假土豪忽悠8000万/喝温白开复盾",
                    "身兼数十职变骑兵/查扣子敌罚退",
                    "军统戴老板偷美援/上海炒股信交风潮",
                    "张宗昌求雨三不知/阎老西兵工厂",
                    "刘湘扶乩触礁/拒九金鼎/掐电话线",
                    "战略转进/金圆券倒戈/优势在我",
                    "卫(贴身警卫)：护宫八向1格+挡导",
                    "团(警卫团嫡系)：半场直冲2格/斜1+挡导",
                    "骑(直线2格/斜线2格)·坦抗1击",
                    "导全图打击(卫/团优先挡驾)",
                    "机直飞1~3格/斜飞1~2格(避红框)",
                    "伞直行1~3格+空降(4回合冷)·雷防空"
            );
        }
        if (engine.isModernMode()) {
            return Arrays.asList(
                    "吃掉对方帅/将即胜(无自将锁)",
                    "点子亮蓝圈=可2合1升级兵种",
                    "兵/卒可上下左右四周行走",
                    "红框=雷达5×5禁飞/禁打区",
                    "马+士→骑(直线1~2格/斜线1~2格)",
                    "车+炮→伞(直行1~3格+4回合空降)",
                    "车+车→坦(反应装甲抗1击)",
                    "炮+炮→导(全图打击·士可挡)",
                    "马+象→机(直飞1~3格/斜飞1~2格)",
                    "兵+兵→特(八向突击·一击破坦)",
                    "象+士→雷(5×5防空拦截伞/导/机)",
                    "导弹打将时自动消耗敌方士护驾"
            );
        }
        return null;
    }

    private void recordBattleEvent(boolean byRed, String ev) {
        if (ev == null || ev.isEmpty()) return;
        eventSeq++;
        String side = engine.isJiangMode() ? (byRed ? "红蒋" : "黑蒋") : (byRed ? "红" : "黑");
        String entry = ev.startsWith(side) ? ("#" + eventSeq + " " + ev) : ("#" + eventSeq + " " + side + "·" + ev);
        eventHistory.add(0, entry);
        while (eventHistory.size() > 50) eventHistory.remove(eventHistory.size() - 1);
    }

    @Override protected void onPrimaryAction() {
        if (over || undoStack.isEmpty()) return;
        cancelAi();
        String prev = undoStack.pop();
        if (engine.restore(prev)) {
            clearSelection();
            over = false;
            haptic(HapticFeedbackConstants.CONFIRM);
            sound(SoundManager.CLICK);
            showScorePopup("已悔棋");
        }
    }

    @Override protected void drawGame(Canvas c) {
        startAi();
        RectF b = board();
        boolean emperor = engine.isEmperorMode();
        boolean jiang = engine.isJiangMode();
        boolean modern = engine.isModernRules();
        String title = endgameIdx >= 0
                ? ("残局 · " + XiangqiEndgames.nameAt(endgameIdx))
                : jiang ? "老蒋模式" : modern ? "现代作战" : emperor ? "御驾亲征" : "中国象棋";
        String state;
        if (aiThinking) {
            state = jiang ? "黑蒋微操中" : "黑方思考中";
        } else if (over) {
            state = "本局结束";
        } else if (pendingTx >= 0) {
            if (modern && engine.canFuse(sx, sy, pendingTx, pendingTy)) {
                char fused = XiangqiEngine.fusedPiece(engine.pieceAt(sx, sy), engine.pieceAt(pendingTx, pendingTy));
                state = "再点确认：合成·" + XiangqiEngine.modernUnitTitle(fused);
            } else {
                state = "再次点击目标确认";
            }
        } else if (modern) {
            char sel = sx >= 0 ? engine.pieceAt(sx, sy) : 0;
            if (sel != 0) {
                char selUp = Character.toUpperCase(sel);
                int f = engine.getJiangFunds(engine.isRedTurn());
                if (jiang && selUp == 'K' && f >= 2) {
                    state = f >= 3 ? "连点「蒋」·$3空降导/坦/机" : "连点「蒋」·$2买机/伞/升骑";
                } else if (jiang && selUp == 'P' && f >= 2) {
                    state = "连点「兵」·$2升级骑兵/特种兵";
                } else {
                    state = engine.modernPieceHint(sel);
                }
            } else if (jiang) {
                boolean redNow = engine.isRedTurn();
                int rem = 2 - (engine.getJiangMoveCount(redNow) % 2);
                int funds = engine.getJiangFunds(redNow);
                state = (redNow ? "红蒋" : "黑蒋") + "·美援$" + funds + "·" + rem + "步微操";
            } else {
                state = engine.isRedTurn() ? "红方走 · 点子看配方" : "黑方走 · 点子看配方";
            }
        } else if (emperor) {
            state = engine.isRedTurn() ? "红方走 · 帅可车炮斜" : "黑方走 · 将可车炮斜";
        } else {
            state = engine.isRedTurn() ? "红方走" : "黑方走";
        }
        drawHeader(c, title, state);
        panel(c, b);
        float cell = Math.min(b.width() / 9f, b.height() / 10f), w = cell * 8, h = cell * 9;
        float left = b.centerX() - w / 2f, top = b.centerY() - h / 2f;
        beginBoard(c, b);

        wood.set(left - cell * .34f, top - cell * .28f, left + w + cell * .34f, top + h + cell * .28f);
        p.setColor(jiang ? Color.rgb(206, 194, 158) : modern ? Color.rgb(198, 190, 162) : emperor ? Color.rgb(220, 178, 114) : Color.rgb(214, 177, 119));
        c.drawRoundRect(wood, cell * .28f, cell * .28f, p);
        p.setColor(modern ? Color.rgb(78, 76, 62) : Color.rgb(113, 76, 43));
        p.setStrokeWidth(Math.max(1f, dp(.8f)));
        for (int x = 0; x < 9; x++) c.drawLine(left + x * cell, top, left + x * cell, top + h, p);
        for (int y = 0; y < 10; y++) c.drawLine(left, top + y * cell, left + w, top + y * cell, p);
        String riverL = jiang ? "优势在我" : modern ? "战 线" : emperor ? "御 驾" : "楚 河";
        String riverR = jiang ? "微操前线" : modern ? "前 沿" : emperor ? "亲 征" : "汉 界";
        int riverColor = jiang ? Color.rgb(122, 62, 34) : modern ? Color.rgb(66, 82, 74) : emperor ? Color.rgb(138, 66, 30) : Color.rgb(119, 74, 40);
        text(c, riverL, left + cell * 2f, top + cell * 4.72f, cell * .28f, riverColor, true, Paint.Align.CENTER);
        text(c, riverR, left + cell * 6f, top + cell * 4.72f, cell * .28f, riverColor, true, Paint.Align.CENTER);

        // Visualize 5x5 transparent red No-Fly / No-Strike zone when selecting Missile, Helicopter, Paratrooper, or Radar
        if (modern && sx >= 0 && !over) {
            char sel = engine.pieceAt(sx, sy);
            char selUp = Character.toUpperCase(sel);
            if (selUp == 'D' || selUp == 'B' || selUp == 'M' || selUp == 'V') {
                boolean showOwnRadar = (selUp == 'D');
                boolean selRed = engine.isRedPiece(sel);
                String zoneLabel = showOwnRadar ? "防空" : (selUp == 'M' ? "禁打" : "禁飞");
                for (int ry = 0; ry < 10; ry++) for (int rx = 0; rx < 9; rx++) {
                    char rp = engine.pieceAt(rx, ry);
                    if (Character.toUpperCase(rp) != 'D') continue;
                    boolean radarRed = engine.isRedPiece(rp);
                    if (showOwnRadar ? (radarRed != selRed) : (radarRed == selRed)) continue;
                    int minX = Math.max(0, rx - 2), maxX = Math.min(8, rx + 2);
                    int minY = Math.max(0, ry - 2), maxY = Math.min(9, ry + 2);
                    float rl = left + minX * cell - cell * .44f;
                    float rt = top + minY * cell - cell * .44f;
                    float rr = left + maxX * cell + cell * .44f;
                    float rb = top + maxY * cell + cell * .44f;
                    // Translucent red danger overlay (or teal for own radar)
                    p.setColor(showOwnRadar ? Color.argb(46, 20, 184, 166) : Color.argb(66, 239, 68, 68));
                    c.drawRoundRect(rl, rt, rr, rb, cell * .22f, cell * .22f, p);
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(dp(1.5f));
                    p.setColor(showOwnRadar ? Color.argb(180, 20, 184, 166) : Color.argb(200, 220, 38, 38));
                    c.drawRoundRect(rl, rt, rr, rb, cell * .22f, cell * .22f, p);
                    p.setStyle(Paint.Style.FILL);
                    text(c, zoneLabel, (rl + rr) * .5f, rt + cell * .34f, cell * .24f,
                            showOwnRadar ? Color.argb(215, 13, 148, 136) : Color.argb(225, 185, 28, 28),
                            true, Paint.Align.CENTER);
                }
            }
        }

        // Legal move / capture / fusion / paradrop hints in Emperor & Modern modes
        if ((emperor || modern) && sx >= 0 && !over) {
            for (int ty = 0; ty < 10; ty++) for (int tx = 0; tx < 9; tx++) {
                if (!engine.isLegalMove(sx, sy, tx, ty)) continue;
                float cx = left + tx * cell, cy = top + ty * cell;
                char target = engine.pieceAt(tx, ty);
                if (modern && engine.canFuse(sx, sy, tx, ty)) {
                    // Blue-gold fusion ring on combinable friendly piece
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(dp(2.0f));
                    p.setColor(0xff38bdf8);
                    c.drawCircle(cx, cy, cell * .47f, p);
                    p.setStyle(Paint.Style.FILL);
                } else if (target != 0) {
                    boolean missileBlockedByAdvisor = modern
                            && Character.toUpperCase(engine.pieceAt(sx, sy)) == 'M'
                            && Character.toUpperCase(target) == 'K'
                            && engine.hasAdvisor(engine.isRedPiece(target));
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(dp(1.7f));
                    p.setColor(missileBlockedByAdvisor ? 0xfff59e0b : Color.argb(210, 255, 76, 76));
                    c.drawCircle(cx, cy, cell * .46f, p);
                    p.setStyle(Paint.Style.FILL);
                } else if (modern && engine.isParadropMove(sx, sy, tx, ty)) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(dp(1.2f));
                    p.setColor(Color.argb(170, 56, 189, 248));
                    c.drawCircle(cx, cy, cell * .16f, p);
                    p.setStyle(Paint.Style.FILL);
                } else {
                    p.setColor(Color.argb(155, 42, 160, 112));
                    c.drawCircle(cx, cy, cell * .13f, p);
                }
            }
        }

        for (int y = 0; y < 10; y++) for (int x = 0; x < 9; x++) {
            char pc = engine.pieceAt(x, y);
            if (pc == 0) continue;
            float cx = left + x * cell, cy = top + y * cell, r = cell * .39f;
            boolean isEmperorKing = (emperor || jiang) && Character.toUpperCase(pc) == 'K';
            boolean isModern = XiangqiEngine.isModernUnit(pc);
            int accentRing = modernAccentColor(pc);

            if (isEmperorKing) {
                p.setColor(Color.argb(155, 255, 198, 42));
                c.drawCircle(cx, cy, r * 1.18f, p);
            } else if (isModern) {
                // Tactical outer halo for modern combined-arms units
                p.setColor(Color.argb(120, Color.red(accentRing), Color.green(accentRing), Color.blue(accentRing)));
                c.drawCircle(cx, cy, r * 1.16f, p);
                // Extra double gold ring for shielded Tank ('T'/'t') or paradrop-ready Paratrooper ('B'/'b')
                char up = Character.toUpperCase(pc);
                if (up == 'T' || (up == 'B' && engine.getParadropCooldown(engine.isRedPiece(pc)) == 0)) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(dp(1.2f));
                    p.setColor(accentRing);
                    c.drawCircle(cx, cy, r * 1.24f, p);
                    p.setStyle(Paint.Style.FILL);
                }
            }

            p.setColor(Color.argb(65, 69, 45, 27));
            c.drawCircle(cx + dp(1), cy + dp(1.5f), r, p);
            p.setColor(isEmperorKing ? Color.rgb(255, 236, 168)
                    : isModern ? Color.rgb(240, 245, 252)
                    : Color.rgb(247, 224, 180));
            c.drawCircle(cx, cy, r, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth((isEmperorKing || isModern) ? dp(1.8f) : dp(1.2f));
            int pieceColor = Character.isUpperCase(pc) ? Color.rgb(190, 57, 51) : Color.rgb(43, 43, 42);
            p.setColor(isEmperorKing ? Color.rgb(208, 128, 18) : isModern ? accentRing : pieceColor);
            c.drawCircle(cx, cy, r, p);
            p.setStyle(Paint.Style.FILL);
            text(c, name(pc), cx, cy + cell * .12f, cell * .38f, pieceColor, true, Paint.Align.CENTER);
        }

        if (sx >= 0) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(2));
            p.setColor(themePrimary());
            c.drawCircle(left + sx * cell, top + sy * cell, cell * .47f, p);
            p.setStyle(Paint.Style.FILL);
        }
        if (pendingTx >= 0) {
            float cx = left + pendingTx * cell, cy = top + pendingTy * cell;
            int pr = (modern && engine.canFuse(sx, sy, pendingTx, pendingTy)) ? 0xff38bdf8 : themePrimary();
            p.setColor(Color.argb(85, Color.red(pr), Color.green(pr), Color.blue(pr)));
            c.drawCircle(cx, cy, cell * .43f, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(2));
            p.setColor(pr);
            c.drawCircle(cx, cy, cell * .50f, p);
            p.setStyle(Paint.Style.FILL);
        }
        endBoard(c);
    }

    private int modernAccentColor(char pc) {
        switch (Character.toUpperCase(pc)) {
            case 'Q': return 0xff0ea5e9; // 骑：突击青蓝
            case 'B': return 0xff3b82f6; // 伞：空降天蓝
            case 'T': return 0xfff59e0b; // 坦(有盾)：重甲金黄
            case 'U': return 0xffb45309; // 坦(碎甲)：暗铜
            case 'M': return 0xffe11d48; // 导：绯红导弹
            case 'V': return 0xff10b981; // 机：翡翠武装
            case 'S': return 0xff8b5cf6; // 特：紫罗兰特种
            case 'D': return 0xff14b8a6; // 雷：青绿雷达
            case 'W': return 0xffd97706; // 卫：贴身警卫金
            case 'G': return 0xff991b1b; // 团：嫡系警卫团深绯
            default: return 0xff64748b;
        }
    }

    private String name(char p) {
        switch (Character.toUpperCase(p)) {
            case 'R': return "车";
            case 'H': return "马";
            case 'E': return "相";
            case 'A': return "士";
            case 'K': return engine.isJiangMode() ? "蒋" : (Character.isUpperCase(p) ? "帅" : "将");
            case 'C': return "炮";
            case 'Q': return "骑";
            case 'B': return "伞";
            case 'T':
            case 'U': return "坦";
            case 'M': return "导";
            case 'V': return "机";
            case 'S': return "特";
            case 'D': return "雷";
            case 'W': return "卫";
            case 'G': return "团";
            default: return Character.isUpperCase(p) ? "兵" : "卒";
        }
    }

    @Override protected void onGameTap(float x, float y) {
        if (over || (isSinglePlayer() && !engine.isRedTurn())) return;
        RectF b = board();
        float cell = Math.min(b.width() / 9f, b.height() / 10f);
        float left = b.centerX() - cell * 4, top = b.centerY() - cell * 4.5f;
        x = viewport.boardX(x, b.centerX());
        y = viewport.boardY(y, b.centerY());
        int tx = Math.round((x - left) / cell), ty = Math.round((y - top) / cell);
        if (tx < 0 || tx > 8 || ty < 0 || ty > 9) return;

        if (sx < 0) {
            if (engine.belongsToTurn(tx, ty)) {
                sx = tx; sy = ty; pendingTx = pendingTy = -1;
                haptic(HapticFeedbackConstants.CLOCK_TICK);
            }
            invalidate();
            return;
        }

        // In 老蒋模式, tapping own selected 「蒋」 ($2+) or 「兵/卒」 ($2+) a second time spends funds!
        if (engine.isJiangMode() && tx == sx && ty == sy
                && engine.getJiangFunds(engine.isRedTurn()) >= 2) {
            char selUp = Character.toUpperCase(engine.pieceAt(sx, sy));
            if (selUp == 'K' || selUp == 'P') {
                String beforeMove = engine.serialize();
                boolean moverRed = engine.isRedTurn();
                boolean ok = (selUp == 'K')
                        ? engine.triggerManualJiangDecree()
                        : engine.triggerManualPawnUpgrade(sx, sy);
                if (ok) {
                    clearSelection();
                    undoStack.push(beforeMove);
                    while (undoStack.size() > 40) undoStack.removeLast();
                    haptic(HapticFeedbackConstants.CONFIRM);
                    String ev = engine.getLastEventLabel();
                    if (ev != null && !ev.isEmpty()) {
                        recordBattleEvent(moverRed, ev);
                        showScorePopup(ev);
                        sound(SoundManager.SCORE);
                    }
                    startAi();
                    invalidate();
                    return;
                }
            }
        }

        // In Modern Mode, tapping a combinable friendly piece triggers fusion instead of switching selection!
        if (engine.belongsToTurn(tx, ty) && !engine.canFuse(sx, sy, tx, ty)) {
            sx = tx; sy = ty; pendingTx = pendingTy = -1;
            haptic(HapticFeedbackConstants.CLOCK_TICK);
            invalidate();
            return;
        }
        if (!engine.isLegalMove(sx, sy, tx, ty)) {
            pendingTx = pendingTy = -1;
            haptic(HapticFeedbackConstants.REJECT);
            invalidate();
            return;
        }
        if (moveConfirmationEnabled() && (pendingTx != tx || pendingTy != ty)) {
            pendingTx = tx; pendingTy = ty;
            haptic(HapticFeedbackConstants.CLOCK_TICK);
            invalidate();
            return;
        }

        String beforeMove = engine.serialize();
        boolean moverRed = engine.isRedTurn();
        XiangqiEngine.MoveResult result = engine.move(sx, sy, tx, ty);
        clearSelection();
        if (result == XiangqiEngine.MoveResult.ILLEGAL) return;
        undoStack.push(beforeMove);
        while (undoStack.size() > 40) undoStack.removeLast();
        haptic(HapticFeedbackConstants.CONFIRM);
        String ev = engine.getLastEventLabel();
        if (ev != null && !ev.isEmpty()) {
            recordBattleEvent(moverRed, ev);
            showScorePopup(ev);
            sound(SoundManager.SCORE);
        }
        if (result == XiangqiEngine.MoveResult.RED_WINS || result == XiangqiEngine.MoveResult.BLACK_WINS) {
            over = true;
            if (endgameIdx >= 0 && result == XiangqiEngine.MoveResult.RED_WINS) {
                XiangqiEndgames.markCleared(prefs, endgameIdx);
                finishRound(1, "破局成功！", "已通关 · " + XiangqiEndgames.nameAt(endgameIdx) + "（轻点下一关）", 1);
            } else {
                String sub = engine.isJiangMode() ? "老蒋微操对局" : engine.isModernMode() ? "现代合成作战" : engine.isEmperorMode() ? "御驾亲征对局" : "完整规则对局";
                finishRound(1, result == XiangqiEngine.MoveResult.RED_WINS ? "红方获胜" : "黑方获胜", sub, 1);
            }
        }
        startAi();
        invalidate();
    }

    private void startAi() {
        if (over || !isSinglePlayer() || engine.isRedTurn() || aiThinking) return;
        final String snapshot = engine.serialize();
        final int rule = engine.getRuleMode();
        final int diff = endgameIdx >= 0 ? AppSettings.AI_MASTER : AppSettings.aiDifficulty(prefs);
        requestAi(() -> {
            XiangqiEngine copy = new XiangqiEngine(rule);
            if (!copy.restore(snapshot)) throw new IllegalStateException("Invalid Xiangqi snapshot");
            return copy.chooseAiMove(diff);
        }, move -> {
            if (move == null) {
                over = true;
                if (endgameIdx >= 0) {
                    XiangqiEndgames.markCleared(prefs, endgameIdx);
                    finishRound(1, "破局成功！", "黑方无合法走法 · 轻点下一关", 1);
                } else {
                    finishRound(1, "红方获胜", "黑方无合法走法", 1);
                }
                return;
            }
            if (move[0] == -1) {
                if (engine.triggerAiJiangSpend()) {
                    String ev = engine.getLastEventLabel();
                    if (ev != null && !ev.isEmpty()) {
                        recordBattleEvent(false, ev);
                        showScorePopup(ev);
                        sound(SoundManager.SCORE);
                    }
                    invalidate();
                    return;
                }
                move = engine.chooseAiMove(diff);
                if (move == null || move[0] == -1) { over = true; finishRound(1, "红方获胜", "黑方无合法走法", 1); return; }
            }
            XiangqiEngine.MoveResult result = engine.move(move[0], move[1], move[2], move[3]);
            String ev = engine.getLastEventLabel();
            if (ev != null && !ev.isEmpty()) {
                recordBattleEvent(false, ev);
                showScorePopup(ev);
            }
            if (result == XiangqiEngine.MoveResult.BLACK_WINS) {
                over = true;
                String sub = endgameIdx >= 0 ? ("残局挑战 · " + XiangqiEndgames.nameAt(endgameIdx))
                        : engine.isJiangMode() ? "老蒋微操对局" : engine.isModernMode() ? "现代合成作战" : engine.isEmperorMode() ? "御驾亲征对局" : "本局结束";
                finishRound(-1, "黑方获胜", sub, 1);
            }
        });
    }

    private void clearSelection() { sx = sy = pendingTx = pendingTy = -1; }

    @Override protected void saveGame() {
        if (over) { clearSavedGameIfMine(); return; }
        String prefix = engine.isJiangMode() ? "J" : engine.isModernMode() ? "W" : engine.isEmperorMode() ? "E" : "S";
        String payload = prefix + engine.serialize();
        GameSaveManager.save(prefs, MODE, 3, isSinglePlayer(), payload);
    }

    @Override protected boolean restoreGame() {
        cancelAi();
        viewport.reset();
        undoStack.clear();
        eventHistory.clear();
        eventSeq = 0;
        GameSaveManager.SaveRecord r = GameSaveManager.load(prefs, MODE);
        if (r == null || r.payload == null) return false;
        over = false;
        clearSelection();
        String raw = r.payload;
        if (raw.startsWith("J")) {
            engine.setRuleMode(XiangqiEngine.RULE_JIANG);
            return engine.restore(raw.substring(1));
        } else if (raw.startsWith("W")) {
            engine.setRuleMode(XiangqiEngine.RULE_MODERN);
            return engine.restore(raw.substring(1));
        } else if (raw.startsWith("E")) {
            engine.setRuleMode(XiangqiEngine.RULE_EMPEROR);
            return engine.restore(raw.substring(1));
        } else if (raw.startsWith("S")) {
            engine.setRuleMode(XiangqiEngine.RULE_STANDARD);
            return engine.restore(raw.substring(1));
        } else {
            engine.setRuleMode(XiangqiEngine.RULE_STANDARD);
            return engine.restore(raw);
        }
    }
}
