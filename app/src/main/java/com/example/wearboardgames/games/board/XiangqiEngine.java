package com.example.wearboardgames;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Dependency-free Chinese chess rules engine supporting three modes:
 * <ul>
 *   <li>{@link #RULE_STANDARD}: Classic Xiangqi rules.</li>
 *   <li>{@link #RULE_EMPEROR}: "御驾亲征" — Generals leave the palace, move like Chariot/Cannon/Diagonal, no self-check lock.</li>
 *   <li>{@link #RULE_MODERN}: "现代合成作战" — Combine friendly pieces into 7 modern units:
 *       马+士→骑(Q), 车+炮→伞(B), 车+车→坦(T/U), 炮+炮→导(M), 马+象→机(V), 兵+兵→特(S), 象+士→雷(D).</li>
 * </ul>
 * Upper-case pieces are Red, lower-case pieces are Black.
 * Board coordinates: x=0..8 left to right, y=0..9 black side to red side.
 */
public final class XiangqiEngine {
    public static final int COLS = 9;
    public static final int ROWS = 10;

    public static final int RULE_STANDARD = 0;
    public static final int RULE_EMPEROR = 1;
    public static final int RULE_MODERN = 2;
    public static final int RULE_JIANG = 3;

    private static final int PARADROP_COOLDOWN = 4;

    private int ruleMode;
    private final char[][] board = new char[ROWS][COLS];
    private boolean redTurn = true;
    private int redParadropCd;
    private int blackParadropCd;
    private int jiangRedMoves;
    private int jiangBlackMoves;
    private int jiangRedFunds;
    private int jiangBlackFunds;
    private String lastEventLabel = "";
    private final Deque<Move> history = new ArrayDeque<>();

    public XiangqiEngine() {
        this(RULE_STANDARD);
    }

    public XiangqiEngine(boolean emperorMode) {
        this(emperorMode ? RULE_EMPEROR : RULE_STANDARD);
    }

    public XiangqiEngine(int ruleMode) {
        this.ruleMode = clampRuleMode(ruleMode);
        reset();
    }

    private static int clampRuleMode(int m) {
        return (m >= RULE_STANDARD && m <= RULE_JIANG) ? m : RULE_STANDARD;
    }

    public int getRuleMode() { return ruleMode; }
    public void setRuleMode(int mode) { this.ruleMode = clampRuleMode(mode); }
    public boolean isEmperorMode() { return ruleMode == RULE_EMPEROR; }
    public void setEmperorMode(boolean emperorMode) { this.ruleMode = emperorMode ? RULE_EMPEROR : RULE_STANDARD; }
    public boolean isModernMode() { return ruleMode == RULE_MODERN; }
    public boolean isJiangMode() { return ruleMode == RULE_JIANG; }
    /** True for both Modern Combined Arms and Jiang (老蒋) modes which share modern unit rules. */
    public boolean isModernRules() { return ruleMode == RULE_MODERN || ruleMode == RULE_JIANG; }
    public String getLastEventLabel() { return lastEventLabel; }
    public int getParadropCooldown(boolean red) { return red ? redParadropCd : blackParadropCd; }
    public int getJiangMoveCount(boolean red) { return red ? jiangRedMoves : jiangBlackMoves; }
    public int getJiangFunds(boolean red) { return red ? jiangRedFunds : jiangBlackFunds; }

    public void reset() {
        for (int y = 0; y < ROWS; y++) {
            for (int x = 0; x < COLS; x++) board[y][x] = 0;
        }
        if (ruleMode == RULE_JIANG) {
            // 老蒋模式：开局全现代化满编合成旅 + 双方主帅为「蒋」+ 侍从室双士护驾
            char[] blackBack = {'t','v','d','w','k','g','q','v','t'};
            char[] redBack   = {'T','V','D','W','K','G','Q','V','T'};
            System.arraycopy(blackBack, 0, board[0], 0, COLS);
            board[2][1] = 'b'; board[2][7] = 'm';
            board[3][0] = 'p'; board[3][2] = 's'; board[3][4] = 'p'; board[3][6] = 's'; board[3][8] = 'p';
            board[6][0] = 'P'; board[6][2] = 'S'; board[6][4] = 'P'; board[6][6] = 'S'; board[6][8] = 'P';
            board[7][1] = 'B'; board[7][7] = 'M';
            System.arraycopy(redBack, 0, board[9], 0, COLS);
        } else {
            char[] blackBack = {'r','h','e','a','k','a','e','h','r'};
            char[] redBack   = {'R','H','E','A','K','A','E','H','R'};
            System.arraycopy(blackBack, 0, board[0], 0, COLS);
            board[2][1] = 'c'; board[2][7] = 'c';
            for (int x = 0; x < COLS; x += 2) board[3][x] = 'p';
            for (int x = 0; x < COLS; x += 2) board[6][x] = 'P';
            board[7][1] = 'C'; board[7][7] = 'C';
            System.arraycopy(redBack, 0, board[9], 0, COLS);
        }
        redTurn = true;
        redParadropCd = 0;
        blackParadropCd = 0;
        jiangRedMoves = 0;
        jiangBlackMoves = 0;
        jiangRedFunds = (ruleMode == RULE_JIANG) ? 2 : 0;
        jiangBlackFunds = (ruleMode == RULE_JIANG) ? 2 : 0;
        lastEventLabel = "";
        history.clear();
    }

    /** Loads an arbitrary 10x9 board layout (used by Classic Endgame puzzles). */
    public void loadCustomBoard(String[] rows, boolean redToMove) {
        ruleMode = RULE_STANDARD;
        for (int y = 0; y < ROWS; y++) {
            String row = (rows != null && y < rows.length) ? rows[y] : "";
            for (int x = 0; x < COLS; x++) {
                char ch = (x < row.length()) ? row.charAt(x) : '.';
                board[y][x] = (ch == '.' || ch == ' ') ? 0 : ch;
            }
        }
        redTurn = redToMove;
        redParadropCd = 0;
        blackParadropCd = 0;
        jiangRedMoves = 0;
        jiangBlackMoves = 0;
        jiangRedFunds = 0;
        jiangBlackFunds = 0;
        lastEventLabel = "";
        history.clear();
    }

    public char pieceAt(int x, int y) {
        return inside(x, y) ? board[y][x] : 0;
    }

    public boolean isRedTurn() { return redTurn; }

    public String serialize() {
        StringBuilder sb = new StringBuilder(180);
        if (ruleMode == RULE_JIANG) {
            sb.append('J').append(redParadropCd).append(',').append(blackParadropCd)
              .append(',').append(jiangRedMoves).append(',').append(jiangBlackMoves)
              .append(',').append(jiangRedFunds).append(',').append(jiangBlackFunds).append('|');
        } else if (ruleMode == RULE_MODERN) {
            sb.append('M').append(redParadropCd).append(',').append(blackParadropCd).append('|');
        }
        sb.append(redTurn ? '1' : '0').append('|');
        for (int y = 0; y < ROWS; y++) for (int x = 0; x < COLS; x++) sb.append(board[y][x] == 0 ? '.' : board[y][x]);
        sb.append('|');
        boolean first = true;
        for (Move m : history) {
            if (!first) sb.append(';');
            first = false;
            sb.append(m.sx).append(',').append(m.sy).append(',').append(m.tx).append(',').append(m.ty)
                    .append(',').append((int)m.piece).append(',').append((int)m.captured).append(',').append(m.redTurnBefore ? 1 : 0);
        }
        return sb.toString();
    }

    public boolean restore(String state) {
        if (state == null || state.length() < 2 + ROWS * COLS) return false;
        int parsedRedCd = 0, parsedBlackCd = 0, parsedJiangRed = 0, parsedJiangBlack = 0;
        int parsedRedFunds = 1, parsedBlackFunds = 1;
        String body = state;
        if (state.charAt(0) == 'J') {
            int bar = state.indexOf('|');
            if (bar < 5) return false;
            String[] cds = state.substring(1, bar).split(",");
            if (cds.length != 4 && cds.length != 6) return false;
            try {
                parsedRedCd = Math.max(0, Integer.parseInt(cds[0]));
                parsedBlackCd = Math.max(0, Integer.parseInt(cds[1]));
                parsedJiangRed = Math.max(0, Integer.parseInt(cds[2]));
                parsedJiangBlack = Math.max(0, Integer.parseInt(cds[3]));
                if (cds.length == 6) {
                    parsedRedFunds = Math.max(0, Integer.parseInt(cds[4]));
                    parsedBlackFunds = Math.max(0, Integer.parseInt(cds[5]));
                }
            } catch (NumberFormatException e) { return false; }
            body = state.substring(bar + 1);
        } else if (state.charAt(0) == 'M') {
            int bar = state.indexOf('|');
            if (bar < 3) return false;
            String[] cds = state.substring(1, bar).split(",");
            if (cds.length != 2) return false;
            try {
                parsedRedCd = Math.max(0, Integer.parseInt(cds[0]));
                parsedBlackCd = Math.max(0, Integer.parseInt(cds[1]));
            } catch (NumberFormatException e) { return false; }
            body = state.substring(bar + 1);
        }

        if (body.length() < 2 + ROWS * COLS) return false;
        if ((body.charAt(0) != '0' && body.charAt(0) != '1') || body.charAt(1) != '|') return false;
        int historyBar = body.indexOf('|', 2);
        String boardText = historyBar >= 0 ? body.substring(2, historyBar) : body.substring(2);
        if (boardText.length() != ROWS * COLS) return false;

        char[][] parsedBoard = new char[ROWS][COLS];
        int redKings = 0, blackKings = 0;
        for (int i = 0; i < ROWS * COLS; i++) {
            char ch = boardText.charAt(i);
            if (ch == '.') ch = 0;
            else if (!isValidPiece(ch)) return false;
            if (ch == 'K') redKings++;
            if (ch == 'k') blackKings++;
            parsedBoard[i / COLS][i % COLS] = ch;
        }
        if (redKings != 1 || blackKings != 1) return false;

        Deque<Move> parsedHistory = new ArrayDeque<>();
        if (historyBar >= 0 && historyBar + 1 < body.length()) {
            String historyText = body.substring(historyBar + 1);
            for (String encoded : historyText.split(";")) {
                if (encoded.isEmpty()) continue;
                String[] q = encoded.split(",");
                if (q.length != 7) return false;
                try {
                    int sx = Integer.parseInt(q[0]), sy = Integer.parseInt(q[1]), tx = Integer.parseInt(q[2]), ty = Integer.parseInt(q[3]);
                    char piece = (char) Integer.parseInt(q[4]), captured = (char) Integer.parseInt(q[5]);
                    int turn = Integer.parseInt(q[6]);
                    if (!inside(sx, sy) || !inside(tx, ty) || !isValidPiece(piece) || (captured != 0 && !isValidPiece(captured)) || (turn != 0 && turn != 1)) return false;
                    parsedHistory.addLast(new Move(sx, sy, tx, ty, piece, captured, turn == 1));
                } catch (NumberFormatException e) { return false; }
            }
        }

        redTurn = body.charAt(0) == '1';
        redParadropCd = parsedRedCd;
        blackParadropCd = parsedBlackCd;
        jiangRedMoves = parsedJiangRed;
        jiangBlackMoves = parsedJiangBlack;
        jiangRedFunds = parsedRedFunds;
        jiangBlackFunds = parsedBlackFunds;
        lastEventLabel = "";
        for (int y = 0; y < ROWS; y++) System.arraycopy(parsedBoard[y], 0, board[y], 0, COLS);
        history.clear(); history.addAll(parsedHistory);
        return true;
    }

    private static boolean isValidPiece(char p) {
        return "RHEAKCPQBTUMVSDWGrheakcpqbtumvsdwg".indexOf(p) >= 0;
    }

    /** Short watch-HUD tactical hint for any piece in Modern Combined Arms mode. */
    public String modernPieceHint(char p) {
        if (p == 0) return "";
        boolean red = isRedPiece(p);
        switch (Character.toUpperCase(p)) {
            case 'P': return (red ? "兵" : "卒") + " · 四周行走 · +兵→特";
            case 'H': return "马 · +士→骑 · +象→机";
            case 'R': return "车 · +炮→伞 · +车→坦";
            case 'C': return "炮 · +车→伞 · +炮→导";
            case 'E': return (red ? "相" : "象") + " · +马→机 · +士→雷";
            case 'A': return "士 · +马→骑 · +象→雷";
            case 'K': return ruleMode == RULE_JIANG
                    ? (getJiangFunds(red) >= 3 ? "再点蒋：花$3手谕空降重器!" : "蒋 · 美援$" + getJiangFunds(red) + " · 满$3可发手谕")
                    : (red ? "帅" : "将") + " · 士可自动挡导弹";
            case 'Q': return "骑 · 直线1~2/斜线1~2格";
            case 'B': {
                int cd = getParadropCooldown(red);
                return cd == 0 ? "伞 · 直行1~3格+空降就绪" : "伞 · 直行1~3格 · 冷却" + cd;
            }
            case 'T': return "坦 · 反应装甲(抗1击)";
            case 'U': return "坦 · 装甲已破";
            case 'M': return hasAdvisor(!red)
                    ? "导 · 全图打击(敌卫/团护驾)"
                    : "导 · 全图精准打击(自毁)";
            case 'V': return "机 · 直飞1~3/斜飞1~2 · 避禁飞";
            case 'S': return "特 · 八向突击 · 破坦";
            case 'D': return "雷 · 5×5防空禁飞/禁打";
            case 'W': return "卫 · 侍卫官 · 护宫八向1格+挡导";
            case 'G': return "团 · 警卫团嫡系 · 半场直冲2格/斜1";
            default: return "";
        }
    }

    public static boolean isModernUnit(char p) {
        return "QBTUMVSDWGqbtumvsdwg".indexOf(p) >= 0;
    }

    public boolean isRedPiece(char p) { return p != 0 && Character.isUpperCase(p); }

    public boolean belongsToTurn(int x, int y) {
        char p = pieceAt(x, y);
        return p != 0 && isRedPiece(p) == redTurn;
    }

    /** Returns the resulting modern unit char if two friendly basic pieces can fuse, or 0 otherwise. */
    public static char fusedPiece(char a, char b) {
        if (a == 0 || b == 0) return 0;
        boolean redA = Character.isUpperCase(a);
        if (redA != Character.isUpperCase(b)) return 0;
        char ua = Character.toUpperCase(a);
        char ub = Character.toUpperCase(b);
        char res = 0;
        if ((ua == 'H' && ub == 'A') || (ua == 'A' && ub == 'H')) res = 'Q';      // 马 + 士 -> 骑 (突击骑兵)
        else if ((ua == 'R' && ub == 'C') || (ua == 'C' && ub == 'R')) res = 'B'; // 车 + 炮 -> 伞 (空降伞兵)
        else if (ua == 'R' && ub == 'R') res = 'T';                               // 车 + 车 -> 坦 (带盾主战坦克)
        else if (ua == 'C' && ub == 'C') res = 'M';                               // 炮 + 炮 -> 导 (战术导弹)
        else if ((ua == 'H' && ub == 'E') || (ua == 'E' && ub == 'H')) res = 'V'; // 马 + 象 -> 机 (武装直升机)
        else if (ua == 'P' && ub == 'P') res = 'S';                               // 兵 + 兵 -> 特 (特种兵)
        else if ((ua == 'E' && ub == 'A') || (ua == 'A' && ub == 'E')) res = 'D'; // 象 + 士 -> 雷 (防空雷达)
        if (res == 0) return 0;
        return redA ? res : Character.toLowerCase(res);
    }

    /** True if friendly piece at (sx, sy) can fuse onto friendly piece at (tx, ty) in Modern Mode. */
    public boolean canFuse(int sx, int sy, int tx, int ty) {
        if (!isModernRules()) return false;
        if (!inside(sx, sy) || !inside(tx, ty) || (sx == tx && sy == ty)) return false;
        char p = board[sy][sx];
        char target = board[ty][tx];
        if (p == 0 || target == 0) return false;
        if (isRedPiece(p) != redTurn || isRedPiece(target) != redTurn) return false;
        if (fusedPiece(p, target) == 0) return false;

        // Adjacent friendly pieces can always fuse cleanly, or if p can reach (tx, ty) along its movement pattern.
        int adx = Math.abs(tx - sx), ady = Math.abs(ty - sy);
        if (adx <= 1 && ady <= 1) return true;
        return pieceCanReachFriendlyForFusion(p, sx, sy, tx, ty);
    }

    private boolean pieceCanReachFriendlyForFusion(char p, int sx, int sy, int tx, int ty) {
        int dx = tx - sx, dy = ty - sy;
        int adx = Math.abs(dx), ady = Math.abs(dy);
        boolean red = isRedPiece(p);
        switch (Character.toUpperCase(p)) {
            case 'R':
            case 'C':
                return straightClear(sx, sy, tx, ty, 0);
            case 'H': {
                if (!((adx == 2 && ady == 1) || (adx == 1 && ady == 2))) return false;
                int legX = sx + (adx == 2 ? (dx > 0 ? 1 : -1) : 0);
                int legY = sy + (ady == 2 ? (dy > 0 ? 1 : -1) : 0);
                return board[legY][legX] == 0;
            }
            case 'E': {
                if (adx != 2 || ady != 2) return false;
                int eyeX = sx + dx / 2, eyeY = sy + dy / 2;
                return board[eyeY][eyeX] == 0 && (red ? ty >= 5 : ty <= 4);
            }
            case 'A':
                return adx == 1 && ady == 1 && inPalace(red, tx, ty);
            case 'P': {
                int forward = red ? -1 : 1;
                if (dx == 0 && dy == forward) return true;
                boolean crossed = red ? sy <= 4 : sy >= 5;
                return crossed && dy == 0 && adx == 1;
            }
            default:
                return false;
        }
    }

    /** True if (tx, ty) is covered by an enemy Anti-Air Radar ('D'/'d') within Chebyshev distance <= 2. */
    public boolean isProtectedByEnemyRadar(boolean movingRed, int tx, int ty) {
        char enemyRadar = movingRed ? 'd' : 'D';
        for (int y = 0; y < ROWS; y++) {
            for (int x = 0; x < COLS; x++) {
                if (board[y][x] == enemyRadar && Math.max(Math.abs(x - tx), Math.abs(y - ty)) <= 2) {
                    return true;
                }
            }
        }
        return false;
    }

    /** True if the given side still has an Advisor ('A'/'a'), Guard Regiment ('G'/'g'), or Bodyguard ('W'/'w'). */
    public boolean hasAdvisor(boolean red) {
        return findAdvisor(red) != null;
    }

    private int[] findAdvisor(boolean red) {
        char[] order = red ? new char[]{'G', 'A', 'W'} : new char[]{'g', 'a', 'w'};
        for (char adv : order) {
            for (int y = 0; y < ROWS; y++) {
                for (int x = 0; x < COLS; x++) {
                    if (board[y][x] == adv) return new int[]{x, y};
                }
            }
        }
        return null;
    }

    /** True if this legal move is a Paratrooper paradrop jump into enemy half. */
    public boolean isParadropMove(int sx, int sy, int tx, int ty) {
        if (!isModernRules()) return false;
        char p = pieceAt(sx, sy);
        if (Character.toUpperCase(p) != 'B') return false;
        if (pieceAt(tx, ty) != 0) return false;
        boolean red = isRedPiece(p);
        boolean inEnemyHalf = red ? ty <= 4 : ty >= 5;
        if (!inEnemyHalf) return false;
        // If it's a normal straight clear rook slide, treat as regular move (doesn't burn paradrop cooldown).
        if (straightClear(sx, sy, tx, ty, 0)) return false;
        int cd = red ? redParadropCd : blackParadropCd;
        return cd == 0 && !isProtectedByEnemyRadar(red, tx, ty);
    }

    public boolean isLegalMove(int sx, int sy, int tx, int ty) {
        if (!inside(sx, sy) || !inside(tx, ty) || (sx == tx && sy == ty)) return false;
        char p = board[sy][sx];
        if (p == 0 || isRedPiece(p) != redTurn) return false;
        char target = board[ty][tx];
        if (target != 0 && isRedPiece(target) == redTurn) {
            return canFuse(sx, sy, tx, ty);
        }
        if (!pieceCanMoveRaw(p, sx, sy, tx, ty)) return false;

        // 御驾亲征与现代合成作战均取消自将锁定，吃掉对方帅/将即获胜
        if (ruleMode == RULE_EMPEROR || isModernRules()) return true;

        board[sy][sx] = 0;
        board[ty][tx] = p;
        boolean selfCheck = isInCheck(redTurn);
        board[sy][sx] = p;
        board[ty][tx] = target;
        return !selfCheck;
    }

    public MoveResult move(int sx, int sy, int tx, int ty) {
        if (!isLegalMove(sx, sy, tx, ty)) return MoveResult.ILLEGAL;
        char p = board[sy][sx];
        char target = board[ty][tx];
        boolean movedRed = redTurn;
        lastEventLabel = "";

        // 1. Modern Fusion (同阵营合体)
        if (isModernRules() && target != 0 && isRedPiece(target) == movedRed) {
            char fused = fusedPiece(p, target);
            history.push(new Move(sx, sy, tx, ty, p, target, redTurn));
            board[sy][sx] = 0;
            board[ty][tx] = fused;
            if (Character.toUpperCase(fused) == 'B') {
                if (movedRed) redParadropCd = 0;
                else blackParadropCd = 0;
            } else {
                tickCooldown(movedRed);
            }
            lastEventLabel = "合成·" + modernUnitTitle(fused) + "！";
            maybeTriggerJiangMicro(movedRed, target != 0 && isRedPiece(target) != movedRed);
            redTurn = !redTurn;
            return MoveResult.OK;
        }

        // 2. Modern Tank Reactive Armor absorption (主战坦克首击碎甲不阵亡，导/特可无视护盾一击必杀)
        if (isModernRules() && Character.toUpperCase(target) == 'T') {
            char up = Character.toUpperCase(p);
            if (up != 'M' && up != 'S') {
                history.push(new Move(sx, sy, tx, ty, p, target, redTurn));
                board[ty][tx] = isRedPiece(target) ? 'U' : 'u'; // armor shattered
                tickCooldown(movedRed);
                lastEventLabel = "反应装甲碎裂！";
                maybeTriggerJiangMicro(movedRed, target != 0 && isRedPiece(target) != movedRed);
                redTurn = !redTurn;
                return MoveResult.OK;
            }
        }

        // 3. Modern Missile Strike (战术导弹全图打击，命中后自毁；打将时自动消耗对方士护驾)
        if (isModernRules() && Character.toUpperCase(p) == 'M' && target != 0) {
            history.push(new Move(sx, sy, tx, ty, p, target, redTurn));
            board[sy][sx] = 0; // missile consumed upon impact
            tickCooldown(movedRed);
            if (Character.toUpperCase(target) == 'K') {
                int[] adv = findAdvisor(!movedRed);
                if (adv != null) {
                    char sacrificed = Character.toUpperCase(board[adv[1]][adv[0]]);
                    board[adv[1]][adv[0]] = 0; // Guard sacrifices to shield the General!
                    if (ruleMode == RULE_JIANG) {
                        lastEventLabel = (sacrificed == 'G') ? "警卫团拼死护驾！导弹被拦"
                                : (sacrificed == 'W') ? "贴身警卫护驾！导弹被拦"
                                : "侍从室护驾！导弹被拦";
                    } else {
                        lastEventLabel = "士舍身护驾！导弹被拦";
                    }
                    maybeTriggerJiangMicro(movedRed, target != 0 && isRedPiece(target) != movedRed);
                    redTurn = !redTurn;
                    return isInCheck(redTurn) ? MoveResult.CHECK : MoveResult.OK;
                }
                board[ty][tx] = 0;
                lastEventLabel = "导弹精准斩首！";
                redTurn = !redTurn;
                return movedRed ? MoveResult.RED_WINS : MoveResult.BLACK_WINS;
            }
            board[ty][tx] = 0;
            lastEventLabel = "导弹精准摧毁！";
            maybeTriggerJiangMicro(movedRed, target != 0 && isRedPiece(target) != movedRed);
            redTurn = !redTurn;
            if (!hasKing(redTurn) || !hasAnyLegalMove(redTurn)) {
                return movedRed ? MoveResult.RED_WINS : MoveResult.BLACK_WINS;
            }
            return isInCheck(redTurn) ? MoveResult.CHECK : MoveResult.OK;
        }

        // 4. Modern Paratrooper Paradrop check
        boolean wasParadrop = isParadropMove(sx, sy, tx, ty);

        // 5. Standard move / capture
        history.push(new Move(sx, sy, tx, ty, p, target, redTurn));
        board[sy][sx] = 0;
        board[ty][tx] = p;

        if (isModernRules()) {
            if (wasParadrop) {
                if (movedRed) redParadropCd = PARADROP_COOLDOWN;
                else blackParadropCd = PARADROP_COOLDOWN;
                lastEventLabel = "伞兵空降敌后！";
            } else {
                tickCooldown(movedRed);
                if (Character.toUpperCase(p) == 'S' && Character.toUpperCase(target) == 'T') {
                    lastEventLabel = "特种兵破甲击毁！";
                }
            }
        }

        redTurn = !redTurn;

        // Capturing the general ends immediately.
        if (Character.toUpperCase(target) == 'K') {
            return movedRed ? MoveResult.RED_WINS : MoveResult.BLACK_WINS;
        }

        maybeTriggerJiangMicro(movedRed, target != 0 && isRedPiece(target) != movedRed);

        boolean opponentRed = redTurn;
        if (!hasKing(opponentRed) || !hasAnyLegalMove(opponentRed)) {
            return movedRed ? MoveResult.RED_WINS : MoveResult.BLACK_WINS;
        }
        if (isInCheck(opponentRed)) return MoveResult.CHECK;
        return MoveResult.OK;
    }

    private void tickCooldown(boolean red) {
        if (red && redParadropCd > 0) redParadropCd--;
        else if (!red && blackParadropCd > 0) blackParadropCd--;
    }

    private int countUnit(char target) {
        int c = 0;
        for (int y = 0; y < ROWS; y++) for (int x = 0; x < COLS; x++) {
            if (board[y][x] == target) c++;
        }
        return c;
    }

    /** Active skill in 老蒋模式: tap own 「蒋」 twice ($3 Missile/Tank/Heli, or $2 Heli/Paratrooper/Cavalry upgrade). */
    public boolean triggerManualJiangDecree() {
        if (ruleMode != RULE_JIANG) return false;
        boolean movedRed = redTurn;
        int funds = getJiangFunds(movedRed);
        if (funds < 2) return false;
        int yStart = movedRed ? 5 : 0;
        int yEnd = movedRed ? 9 : 4;
        char mCh = movedRed ? 'M' : 'm';
        char tCh = movedRed ? 'T' : 't';
        char vCh = movedRed ? 'V' : 'v';
        char bCh = movedRed ? 'B' : 'b';
        char pCh = movedRed ? 'P' : 'p';
        char qCh = movedRed ? 'Q' : 'q';
        int seed = (jiangRedMoves + jiangBlackMoves + 1) * 37 + funds * 13;
        String prefix = movedRed ? "红蒋" : "黑蒋";
        boolean hasM = countUnit(mCh) > 0;
        int tankCount = countUnit(tCh) + countUnit(movedRed ? 'U' : 'u');
        boolean hasV = countUnit(vCh) > 0;
        boolean hasB = countUnit(bCh) > 0;

        if (funds >= 3) {
            char unit = !hasM ? mCh : (tankCount < 2 ? tCh : vCh);
            if (!dropUnitInHalf(unit, yStart, yEnd, seed)) return false;
            if (movedRed) jiangRedFunds -= 3;
            else jiangBlackFunds -= 3;
            tickCooldown(movedRed);
            String what = (unit == mCh) ? "导弹" : (unit == tCh ? "坦克" : "武装直升机");
            lastEventLabel = prefix + "总裁手谕·花$3空降" + what + "！";
            redTurn = !redTurn;
            return true;
        }

        // funds == 2: buy Helicopter / Paratrooper or upgrade Pawn -> Cavalry
        if (!hasV && dropUnitInHalf(vCh, yStart, yEnd, seed)) {
            if (movedRed) jiangRedFunds -= 2; else jiangBlackFunds -= 2;
            tickCooldown(movedRed);
            lastEventLabel = prefix + "应急采购·花$2空降直升机！";
            redTurn = !redTurn;
            return true;
        }
        if (!hasB && dropUnitInHalf(bCh, yStart, yEnd, seed)) {
            if (movedRed) jiangRedFunds -= 2; else jiangBlackFunds -= 2;
            tickCooldown(movedRed);
            lastEventLabel = prefix + "应急采购·花$2空降伞兵！";
            redTurn = !redTurn;
            return true;
        }
        for (int y = 0; y < ROWS; y++) for (int x = 0; x < COLS; x++) {
            if (board[y][x] == pCh) {
                board[y][x] = qCh;
                if (movedRed) jiangRedFunds -= 2; else jiangBlackFunds -= 2;
                tickCooldown(movedRed);
                lastEventLabel = prefix + "花$2整编·步兵晋升骑兵！";
                redTurn = !redTurn;
                return true;
            }
        }
        if (dropUnitInHalf(vCh, yStart, yEnd, seed)) {
            if (movedRed) jiangRedFunds -= 2; else jiangBlackFunds -= 2;
            tickCooldown(movedRed);
            lastEventLabel = prefix + "应急采购·花$2增派直升机！";
            redTurn = !redTurn;
            return true;
        }
        return false;
    }

    /** Active skill in 老蒋模式: tap own 「兵/卒」 twice with $2 to upgrade it into Cavalry (骑) or Special Forces (特). */
    public boolean triggerManualPawnUpgrade(int x, int y) {
        if (ruleMode != RULE_JIANG || !inside(x, y)) return false;
        boolean movedRed = redTurn;
        char pc = board[y][x];
        if (pc == 0 || isRedPiece(pc) != movedRed || Character.toUpperCase(pc) != 'P') return false;
        if (getJiangFunds(movedRed) < 2) return false;
        char qCh = movedRed ? 'Q' : 'q';
        char sCh = movedRed ? 'S' : 's';
        boolean toQ = countUnit(qCh) <= countUnit(sCh);
        board[y][x] = toQ ? qCh : sCh;
        if (movedRed) jiangRedFunds -= 2;
        else jiangBlackFunds -= 2;
        tickCooldown(movedRed);
        String prefix = movedRed ? "红蒋" : "黑蒋";
        lastEventLabel = prefix + "花$2提拔·" + (toQ ? "兵变突击骑兵！" : "兵变特种兵！");
        redTurn = !redTurn;
        return true;
    }

    /** AI active purchase in 老蒋模式 so AI actually spends its funds on tanks, aircraft, missiles, and upgrades. */
    public boolean triggerAiJiangSpend() {
        if (ruleMode != RULE_JIANG) return false;
        boolean movedRed = redTurn;
        int funds = getJiangFunds(movedRed);
        if (funds < 2) return false;
        int yStart = movedRed ? 5 : 0;
        int yEnd = movedRed ? 9 : 4;
        char mCh = movedRed ? 'M' : 'm';
        char tCh = movedRed ? 'T' : 't';
        char vCh = movedRed ? 'V' : 'v';
        char bCh = movedRed ? 'B' : 'b';
        char pCh = movedRed ? 'P' : 'p';
        char qCh = movedRed ? 'Q' : 'q';
        char sCh = movedRed ? 'S' : 's';
        int seed = (jiangRedMoves + jiangBlackMoves + 1) * 53 + funds * 17;
        String prefix = movedRed ? "红蒋" : "黑蒋";

        if (funds >= 3) {
            boolean hasM = countUnit(mCh) > 0;
            int tankCount = countUnit(tCh) + countUnit(movedRed ? 'U' : 'u');
            char unit = !hasM ? mCh : (tankCount < 2 ? tCh : vCh);
            if (dropUnitInHalf(unit, yStart, yEnd, seed)) {
                if (movedRed) jiangRedFunds -= 3; else jiangBlackFunds -= 3;
                tickCooldown(movedRed);
                String what = (unit == mCh) ? "导弹" : (unit == tCh ? "坦克" : "武装直升机");
                lastEventLabel = prefix + "动用军费·花$3采购" + what + "！";
                redTurn = !redTurn;
                return true;
            }
        }
        // $2: buy Helicopter, or upgrade Pawn to Cavalry/Special Forces, or Paratrooper
        if (countUnit(vCh) == 0 && dropUnitInHalf(vCh, yStart, yEnd, seed)) {
            if (movedRed) jiangRedFunds -= 2; else jiangBlackFunds -= 2;
            tickCooldown(movedRed);
            lastEventLabel = prefix + "动用军费·花$2采购直升机！";
            redTurn = !redTurn;
            return true;
        }
        for (int y = 0; y < ROWS; y++) for (int x = 0; x < COLS; x++) {
            if (board[y][x] == pCh) {
                boolean toQ = countUnit(qCh) <= countUnit(sCh);
                board[y][x] = toQ ? qCh : sCh;
                if (movedRed) jiangRedFunds -= 2; else jiangBlackFunds -= 2;
                tickCooldown(movedRed);
                lastEventLabel = prefix + "动用军费·花$2升级" + (toQ ? "骑兵！" : "特种兵！");
                redTurn = !redTurn;
                return true;
            }
        }
        if (dropUnitInHalf(bCh, yStart, yEnd, seed)) {
            if (movedRed) jiangRedFunds -= 2; else jiangBlackFunds -= 2;
            tickCooldown(movedRed);
            lastEventLabel = prefix + "动用军费·花$2空降伞兵！";
            redTurn = !redTurn;
            return true;
        }
        return false;
    }

    private int sideMaterial(boolean red) {
        int sum = 0;
        for (int y = 0; y < ROWS; y++) for (int x = 0; x < COLS; x++) {
            char pc = board[y][x];
            if (pc != 0 && isRedPiece(pc) == red) {
                char up = Character.toUpperCase(pc);
                if (up != 'K') sum += pieceValue(up);
            }
        }
        return sum;
    }

    private boolean isSquareThreatened(boolean defenderRed, int tx, int ty) {
        for (int y = 0; y < ROWS; y++) for (int x = 0; x < COLS; x++) {
            char pc = board[y][x];
            if (pc == 0 || isRedPiece(pc) == defenderRed) continue;
            if (pieceCanMoveRaw(pc, x, y, tx, ty)) return true;
        }
        return false;
    }

    /**
     * Balanced & hilarious "老蒋梗" event system (every 2 moves):
     * - No infinite free Missiles/Tanks from RNG (super-weapons are earned via $3 总裁手谕).
     * - "飞临前线" & "战略转进" never walk 「蒋」 onto an enemy-threatened square!
     * - Anti-snowball fairness: ahead side gets more comedic micro/handicaps ("优势在我打成逆风"),
     *   while behind side gets comeback aid ("美援空投 / 敌兵倒戈 / 写日记补士").
     */
    private void maybeTriggerJiangMicro(boolean movedRed, boolean capturedEnemy) {
        if (ruleMode != RULE_JIANG) return;
        if (capturedEnemy) {
            if (movedRed) jiangRedFunds++;
            else jiangBlackFunds++;
        }
        int count;
        if (movedRed) {
            jiangRedMoves++;
            count = jiangRedMoves;
        } else {
            jiangBlackMoves++;
            count = jiangBlackMoves;
        }
        if (count % 2 != 0) return;

        int hash = count * 41 + (movedRed ? 19 : 71) + (capturedEnemy ? 13 : 3);
        for (int y = 0; y < ROWS; y++) for (int x = 0; x < COLS; x++) {
            if (board[y][x] != 0) hash = hash * 31 + board[y][x] + x * 7 + y * 13;
        }

        int diff = sideMaterial(movedRed) - sideMaterial(!movedRed);
        // Curated pools so neither side gets spammed with pure-negative or pure-OP RNG:
        // Ahead (> +350): mostly funny self-sabotage & mild chaos
        // Behind (< -350): mostly comeback buffs & aid
        // Even: balanced mix of funny micro + tactical buffs (NO free Missiles!)
        int[] aheadPool  = {0, 1, 2, 3, 4, 6, 11, 12, 14, 15, 16, 17, 18, 19, 23, 24};
        int[] behindPool = {1, 5, 7, 8, 9, 11, 13, 14, 16, 17, 18, 20, 21, 22, 24, 25, 1, 11};
        int[] evenPool   = {0, 1, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25};
        int[] pool = diff > 900 ? aheadPool : (diff < -900 ? behindPool : evenPool);
        int event = pool[Math.abs(hash) % pool.length];

        String prefix = movedRed ? "红蒋" : "黑蒋";
        String msg = "";
        int yStart = movedRed ? 5 : 0;
        int yEnd = movedRed ? 9 : 4;
        int enemyYStart = movedRed ? 0 : 5;
        int enemyYEnd = movedRed ? 4 : 9;

        switch (event) {
            case 0: { // 克扣军饷·吃空饷：仅在坦克>=2辆或领先时掉盾，否则象征性扣$1
                char fullT = movedRed ? 'T' : 't';
                char brokenT = movedRed ? 'U' : 'u';
                int tankCount = 0;
                int tx = -1, ty = -1;
                for (int y = 0; y < ROWS; y++) for (int x = 0; x < COLS; x++) {
                    if (board[y][x] == fullT) { tankCount++; tx = x; ty = y; }
                }
                if (tankCount >= 2 || (tankCount == 1 && diff >= 0)) {
                    board[ty][tx] = brokenT;
                    msg = prefix + "吃空饷·坦克偷工减料掉盾！";
                } else if (getJiangFunds(movedRed) > 0) {
                    if (movedRed) jiangRedFunds--; else jiangBlackFunds--;
                    msg = prefix + "军费被贪·后勤克扣$1！";
                } else {
                    msg = prefix + "吃空饷·幸好账上本就没钱！";
                }
                break;
            }
            case 1: { // 截胡美援：有$2则花$2刷新1辆满盾坦克，不足$2则先攒+$2美援
                if (getJiangFunds(movedRed) >= 2 && dropUnitInHalf(movedRed ? 'T' : 't', yStart, yEnd, hash)) {
                    if (movedRed) jiangRedFunds -= 2;
                    else jiangBlackFunds -= 2;
                    msg = prefix + "截胡美援·花$2刷新坦克！";
                } else {
                    if (movedRed) jiangRedFunds += 2;
                    else jiangBlackFunds += 2;
                    msg = prefix + "截胡美援·中饱私囊+$2！";
                }
                break;
            }
            case 2: { // 凯申物流·运输大队长：仅在未明显落后时才误投1兵给对面，否则反手缴获1兵
                if (diff >= -200 && dropUnitInHalf(movedRed ? 'p' : 'P', enemyYStart, enemyYEnd, hash)) {
                    msg = prefix + "凯申物流·空投送给对面1兵！";
                } else if (dropUnitInHalf(movedRed ? 'P' : 'p', yStart, yEnd, hash)) {
                    msg = prefix + "凯申物流·反手截获1援兵！";
                }
                break;
            }
            case 3: { // 批错公文·左右不分：仅挪动到安全空位（不送人头）
                int[] shifts = {-2, 2, -1, 1};
                int pick = Math.abs(hash / 5);
                int bx = -1, by = -1, nx = -1, ny = -1, seen = 0;
                for (int y = 0; y < ROWS; y++) for (int x = 0; x < COLS; x++) {
                    char pc = board[y][x];
                    if (pc == 0 || isRedPiece(pc) != movedRed) continue;
                    char up = Character.toUpperCase(pc);
                    if (up == 'K' || up == 'A' || up == 'W' || up == 'G' || up == 'D') continue;
                    for (int dx : shifts) {
                        int tx = x + dx;
                        if (inside(tx, y) && board[y][tx] == 0 && !isSquareThreatened(movedRed, tx, y)) {
                            if (seen == 0 || (pick % (seen + 1)) == 0) { bx = x; by = y; nx = tx; ny = y; }
                            seen++;
                            break;
                        }
                    }
                }
                if (bx >= 0) {
                    board[ny][nx] = board[by][bx];
                    board[by][bx] = 0;
                    msg = prefix + "批错公文·左右不分调偏了！";
                } else {
                    msg = prefix + "批错公文·参谋装傻没执行！";
                }
                break;
            }
            case 4: { // 机枪向左移五米！优先移到安全空位
                int pick = Math.abs(hash / 7);
                int bx = -1, by = -1, nx = -1, ny = -1, seen = 0;
                for (int y = 0; y < ROWS; y++) for (int x = 0; x < COLS; x++) {
                    char pc = board[y][x];
                    if (pc == 0 || isRedPiece(pc) != movedRed) continue;
                    char up = Character.toUpperCase(pc);
                    if (up == 'K' || up == 'A' || up == 'W' || up == 'G') continue;
                    int tx = inside(x - 1, y) && board[y][x - 1] == 0 && !isSquareThreatened(movedRed, x - 1, y) ? (x - 1)
                           : (inside(x + 1, y) && board[y][x + 1] == 0 && !isSquareThreatened(movedRed, x + 1, y) ? (x + 1) : -1);
                    if (tx >= 0) {
                        if (seen == 0 || (pick % (seen + 1)) == 0) { bx = x; by = y; nx = tx; ny = y; }
                        seen++;
                    }
                }
                if (bx >= 0) {
                    board[ny][nx] = board[by][bx];
                    board[by][bx] = 0;
                    msg = prefix + "微操：机枪向左移五米！";
                } else {
                    msg = prefix + "微操：机枪移不动，就地固守！";
                }
                break;
            }
            case 5: { // 正经人谁写日记！补派贴身警卫('W')或警卫团('G')护驾，或省出 $2
                char wCh = movedRed ? 'W' : 'w';
                char gCh = movedRed ? 'G' : 'g';
                boolean hasW = countUnit(wCh) > 0;
                boolean hasG = countUnit(gCh) > 0;
                char spawn = !hasW ? wCh : (!hasG ? gCh : 0);
                boolean addedAdv = false;
                if (spawn != 0) {
                    int[] py = movedRed ? new int[]{9, 8, 7} : new int[]{0, 1, 2};
                    for (int y : py) {
                        for (int x = 3; x <= 5 && !addedAdv; x++) {
                            if (board[y][x] == 0) {
                                board[y][x] = spawn;
                                addedAdv = true;
                            }
                        }
                        if (addedAdv) break;
                    }
                }
                if (addedAdv) {
                    msg = prefix + (spawn == wCh ? "写日记复盘·增补贴身警卫！" : "写日记复盘·整编警卫团！");
                } else {
                    if (movedRed) jiangRedFunds += 2; else jiangBlackFunds += 2;
                    msg = prefix + "正经人写日记·省出军费+$2！";
                }
                break;
            }
            case 6: { // 战略转进！仅在目标格安全时后退1格
                int[] k = findKing(movedRed);
                int back = movedRed ? 1 : -1;
                if (k != null && inPalace(movedRed, k[0], k[1] + back)
                        && board[k[1] + back][k[0]] == 0
                        && !isSquareThreatened(movedRed, k[0], k[1] + back)) {
                    board[k[1] + back][k[0]] = board[k[1]][k[0]];
                    board[k[1]][k[0]] = 0;
                    msg = prefix + "宣布：这不是撤退，是战略转进！";
                } else {
                    if (movedRed) jiangRedFunds += 1; else jiangBlackFunds += 1;
                    msg = prefix + "战略转进·稳守大后方+$1！";
                }
                break;
            }
            case 7: { // 优势在我！清零伞兵冷却 + $1
                if (movedRed) { redParadropCd = 0; jiangRedFunds += 1; }
                else { blackParadropCd = 0; jiangBlackFunds += 1; }
                msg = prefix + "：优势在我！空降就绪+$1";
                break;
            }
            case 8: { // 美械空投：碎甲坦克复盾，否则空投特种兵
                boolean repaired = false;
                char brokenT = movedRed ? 'U' : 'u';
                char fullT = movedRed ? 'T' : 't';
                for (int y = 0; y < ROWS && !repaired; y++) for (int x = 0; x < COLS; x++) {
                    if (board[y][x] == brokenT) {
                        board[y][x] = fullT;
                        repaired = true;
                        msg = prefix + "美械空投·坦克重装复盾！";
                        break;
                    }
                }
                if (!repaired) {
                    char vCh = movedRed ? 'V' : 'v';
                    char sCh = movedRed ? 'S' : 's';
                    if (countUnit(vCh) == 0 && dropUnitInHalf(vCh, yStart, yEnd, hash)) {
                        msg = prefix + "美械空投·空降武装直升机！";
                    } else if (dropUnitInHalf(sCh, yStart, yEnd, hash)) {
                        msg = prefix + "美械空投·空降王牌特种兵！";
                    }
                }
                break;
            }
            case 9: { // 金圆券贬值·阵前倒戈：对方兵/卒叛变（无兵则提拔己方1兵）
                char enemyPawn = movedRed ? 'p' : 'P';
                char ownPawn = movedRed ? 'P' : 'p';
                boolean defected = false;
                int yFrom = movedRed ? ROWS - 1 : 0;
                int yStep = movedRed ? -1 : 1;
                for (int y = yFrom; y >= 0 && y < ROWS && !defected; y += yStep) {
                    for (int x = 0; x < COLS; x++) {
                        if (board[y][x] == enemyPawn) {
                            board[y][x] = ownPawn;
                            defected = true;
                            msg = prefix + "敌兵嫌金圆券贬值·阵前倒戈！";
                            break;
                        }
                    }
                }
                if (!defected) {
                    char myP = movedRed ? 'P' : 'p';
                    char myS = movedRed ? 'S' : 's';
                    for (int y = 0; y < ROWS && !defected; y++) for (int x = 0; x < COLS; x++) {
                        if (board[y][x] == myP) {
                            board[y][x] = myS;
                            defected = true;
                            msg = prefix + "手令提拔·步兵晋升特种！";
                            break;
                        }
                    }
                }
                if (!defected) {
                    if (movedRed) jiangRedFunds += 1; else jiangBlackFunds += 1;
                    msg = prefix + "金圆券贬值·临时补贴+$1！";
                }
                break;
            }
            case 10: { // 飞临前线：仅在前方绝对安全时才前移督战，否则稳坐指挥部派援兵！
                int[] k = findKing(movedRed);
                int fwd = movedRed ? -1 : 1;
                if (k != null && inPalace(movedRed, k[0], k[1] + fwd)
                        && board[k[1] + fwd][k[0]] == 0
                        && !isSquareThreatened(movedRed, k[0], k[1] + fwd)) {
                    board[k[1] + fwd][k[0]] = board[k[1]][k[0]];
                    board[k[1]][k[0]] = 0;
                    msg = prefix + "飞临前线·安全区督战！";
                } else if (dropUnitInHalf(movedRed ? 'P' : 'p', yStart, yEnd, hash)) {
                    msg = prefix + "前线危险·坐镇后方派1兵！";
                }
                break;
            }
            case 11: { // 急电调拨：有$2优先花$2刷新导弹或武装直升机；否则缺雷达补雷达，或+$2美援
                char mCh = movedRed ? 'M' : 'm';
                char vCh = movedRed ? 'V' : 'v';
                char dCh = movedRed ? 'D' : 'd';
                boolean hasM = countUnit(mCh) > 0;
                boolean hasV = countUnit(vCh) > 0;
                boolean hasD = countUnit(dCh) > 0;
                if (!hasM && getJiangFunds(movedRed) >= 2 && dropUnitInHalf(mCh, yStart, yEnd, hash)) {
                    if (movedRed) jiangRedFunds -= 2;
                    else jiangBlackFunds -= 2;
                    msg = prefix + "急电调拨·花$2刷新导弹！";
                } else if (!hasV && getJiangFunds(movedRed) >= 2 && dropUnitInHalf(vCh, yStart, yEnd, hash)) {
                    if (movedRed) jiangRedFunds -= 2;
                    else jiangBlackFunds -= 2;
                    msg = prefix + "急电调拨·花$2刷新直升机！";
                } else if (!hasD && dropUnitInHalf(dCh, yStart, yEnd, hash)) {
                    msg = prefix + "急电调拨·防空雷达开机！";
                } else {
                    if (movedRed) jiangRedFunds += 2; else jiangBlackFunds += 2;
                    msg = prefix + "急电批款·追加美援+$2！";
                }
                break;
            }
            case 12: { // 假土豪梁作友捐8000万大洋！
                if (getJiangFunds(movedRed) > 0) {
                    if (movedRed) jiangRedFunds--; else jiangBlackFunds--;
                    dropUnitInHalf(movedRed ? 'P' : 'p', yStart, yEnd, hash);
                    msg = prefix + "被假土豪忽悠8000万·白宴-$1！";
                } else {
                    if (movedRed) jiangRedFunds++; else jiangBlackFunds++;
                    msg = prefix + "识破8000万假土豪·抄家+$1！";
                }
                break;
            }
            case 13: { // 只喝温白开水·两套炉子养生续命！
                boolean fixed = false;
                char brokenT = movedRed ? 'U' : 'u';
                char fullT = movedRed ? 'T' : 't';
                for (int y = 0; y < ROWS && !fixed; y++) for (int x = 0; x < COLS; x++) {
                    if (board[y][x] == brokenT) {
                        board[y][x] = fullT;
                        fixed = true;
                        msg = prefix + "喝温白开水养生·坦克满血复盾！";
                        break;
                    }
                }
                if (!fixed) {
                    if (movedRed) jiangRedFunds++; else jiangBlackFunds++;
                    msg = prefix + "喝两炉温白开·戒烟酒省出+$1！";
                }
                break;
            }
            case 14: { // 身兼数十职：步兵兼任升级为突击骑兵！
                char myP = movedRed ? 'P' : 'p';
                char myQ = movedRed ? 'Q' : 'q';
                boolean upgraded = false;
                for (int y = 0; y < ROWS && !upgraded; y++) for (int x = 0; x < COLS; x++) {
                    if (board[y][x] == myP) {
                        board[y][x] = myQ;
                        upgraded = true;
                        msg = prefix + "身兼数十职·步兵兼任变骑兵！";
                        break;
                    }
                }
                if (!upgraded && dropUnitInHalf(myQ, yStart, yEnd, hash)) {
                    msg = prefix + "身兼数十职·亲自拉起骑兵队！";
                }
                break;
            }
            case 15: { // 新生活运动查扣子：敌前锋罚退1格
                int pushDir = movedRed ? -1 : 1;
                boolean pushed = false;
                int yFrom = movedRed ? ROWS - 1 : 0;
                int yStep = movedRed ? -1 : 1;
                for (int y = yFrom; y >= 0 && y < ROWS && !pushed; y += yStep) {
                    for (int x = 0; x < COLS; x++) {
                        char pc = board[y][x];
                        if (pc == 0 || isRedPiece(pc) == movedRed) continue;
                        char up = Character.toUpperCase(pc);
                        if (up == 'K' || up == 'A' || up == 'W' || up == 'G') continue;
                        int ny = y + pushDir;
                        if (inside(x, ny) && board[ny][x] == 0) {
                            board[ny][x] = pc;
                            board[y][x] = 0;
                            pushed = true;
                            msg = prefix + "新生活查扣子·敌前锋罚退1格！";
                            break;
                        }
                    }
                }
                if (!pushed) {
                    if (movedRed) jiangRedFunds++; else jiangBlackFunds++;
                    msg = prefix + "新生活运动·全军扣好扣子+$1！";
                }
                break;
            }
            case 16: { // 军统密报·戴老板截电：顺走敌方$1美援，或拖慢敌方伞兵冷却+2
                if (getJiangFunds(!movedRed) > 0) {
                    if (movedRed) { jiangBlackFunds--; jiangRedFunds++; }
                    else { jiangRedFunds--; jiangBlackFunds++; }
                    msg = prefix + "军统戴老板截电·顺走敌美援$1！";
                } else {
                    if (movedRed) blackParadropCd += 2;
                    else redParadropCd += 2;
                    msg = prefix + "军统密报干扰·敌伞兵冷却+2！";
                }
                break;
            }
            case 18: { // 上海炒股·1921信交风潮：一半大赚+$2，一半爆仓-$1(没钱则借钱周转+$1)
                if ((Math.abs(hash) & 1) == 0) {
                    if (movedRed) jiangRedFunds += 2; else jiangBlackFunds += 2;
                    msg = prefix + "上海交易所炒股·牛市大赚+$2！";
                } else if (getJiangFunds(movedRed) > 0) {
                    if (movedRed) jiangRedFunds--; else jiangBlackFunds--;
                    msg = prefix + "信交风潮股市爆仓·亏掉-$1！";
                } else {
                    if (movedRed) jiangRedFunds++; else jiangBlackFunds++;
                    msg = prefix + "炒股亏光·找大佬借钱周转+$1！";
                }
                break;
            }
            case 19: { // 张宗昌《求雨》：玉皇爷爷也姓张！天降雷雨，己方伞兵清冷却，敌伞兵冷却+1
                if (movedRed) { redParadropCd = 0; blackParadropCd++; }
                else { blackParadropCd = 0; redParadropCd++; }
                msg = prefix + "张宗昌求雨·己伞就绪敌伞延误！";
                break;
            }
            case 20: { // 张宗昌三不知·糊涂发饷：不知有多少兵，莫名多点出1队援兵
                if (dropUnitInHalf(movedRed ? 'P' : 'p', yStart, yEnd, hash)) {
                    msg = prefix + "张宗昌三不知·糊涂多点出1兵！";
                } else {
                    if (movedRed) jiangRedFunds++; else jiangBlackFunds++;
                    msg = prefix + "张宗昌三不知·账本多出+$1！";
                }
                break;
            }
            case 21: { // 阎锡山山西兵工厂·土造汤姆逊冲锋枪团：步兵晋升特种兵
                char myP = movedRed ? 'P' : 'p';
                char myS = movedRed ? 'S' : 's';
                boolean upgraded = false;
                for (int y = 0; y < ROWS && !upgraded; y++) for (int x = 0; x < COLS; x++) {
                    if (board[y][x] == myP) {
                        board[y][x] = myS;
                        upgraded = true;
                        msg = prefix + "阎老西兵工厂·步兵换装特种兵！";
                        break;
                    }
                }
                if (!upgraded && dropUnitInHalf(myS, yStart, yEnd, hash)) {
                    msg = prefix + "阎老西兵工厂·空降冲锋枪特种！";
                } else if (!upgraded) {
                    if (movedRed) jiangRedFunds += 2; else jiangBlackFunds += 2;
                    msg = prefix + "阎老西兵工厂·卖军火赚+$2！";
                }
                break;
            }
            case 22: { // 阎锡山夜观天象·乌鸦预警：碎甲坦克紧急复盾，或稳守+$1并派1兵
                boolean fixed = false;
                char brokenT = movedRed ? 'U' : 'u';
                char fullT = movedRed ? 'T' : 't';
                for (int y = 0; y < ROWS && !fixed; y++) for (int x = 0; x < COLS; x++) {
                    if (board[y][x] == brokenT) {
                        board[y][x] = fullT;
                        fixed = true;
                        msg = prefix + "阎老西夜观天象·坦克紧急复盾！";
                        break;
                    }
                }
                if (!fixed) {
                    if (movedRed) jiangRedFunds++; else jiangBlackFunds++;
                    dropUnitInHalf(movedRed ? 'P' : 'p', yStart, yEnd, hash);
                    msg = prefix + "阎老西改克难城·固守+$1派1兵！";
                }
                break;
            }
            case 23: { // 刘湘扶乩算吉日·夜航触礁：敌前锋触礁被迫后退1格
                int pushDir = movedRed ? -1 : 1;
                boolean pushed = false;
                int yFrom = movedRed ? ROWS - 1 : 0;
                int yStep = movedRed ? -1 : 1;
                for (int y = yFrom; y >= 0 && y < ROWS && !pushed; y += yStep) {
                    for (int x = 0; x < COLS; x++) {
                        char pc = board[y][x];
                        if (pc == 0 || isRedPiece(pc) == movedRed) continue;
                        char up = Character.toUpperCase(pc);
                        if (up == 'K' || up == 'A' || up == 'W' || up == 'G') continue;
                        int ny = y + pushDir;
                        if (inside(x, ny) && board[ny][x] == 0) {
                            board[ny][x] = pc;
                            board[y][x] = 0;
                            pushed = true;
                            msg = prefix + "刘湘扶乩算吉日·敌前锋触礁退1格！";
                            break;
                        }
                    }
                }
                if (!pushed) {
                    if (movedRed) jiangRedFunds++; else jiangBlackFunds++;
                    msg = prefix + "识破刘神仙扶乩·省下军费+$1！";
                }
                break;
            }
            case 24: { // 吴铁城铸九金鼎献礼风波：气炸熔鼎充军费+$2
                if (movedRed) jiangRedFunds += 2; else jiangBlackFunds += 2;
                msg = prefix + "拒收九金鼎·熔金充军费+$2！";
                break;
            }
            case 25: { // 杜聿明掐电话线 / 薛岳跑远防微操：摆脱瞎指挥，步兵升骑兵或清伞兵冷却+$1
                char myP = movedRed ? 'P' : 'p';
                char myQ = movedRed ? 'Q' : 'q';
                boolean promoted = false;
                for (int y = 0; y < ROWS && !promoted; y++) for (int x = 0; x < COLS; x++) {
                    if (board[y][x] == myP) {
                        board[y][x] = myQ;
                        promoted = true;
                        msg = prefix + "前线掐断电话线·步兵反击变骑兵！";
                        break;
                    }
                }
                if (!promoted) {
                    if (movedRed) { redParadropCd = 0; jiangRedFunds++; }
                    else { blackParadropCd = 0; jiangBlackFunds++; }
                    msg = prefix + "薛岳跑远断电台·空降就绪+$1！";
                }
                break;
            }
            default: { // 黄埔念错字·听岔了：缺雷达补雷达，缺伞兵补伞兵，否则领赏+$1
                char dCh = movedRed ? 'D' : 'd';
                char bCh = movedRed ? 'B' : 'b';
                boolean hasD = false, hasB = false;
                for (int y = 0; y < ROWS; y++) for (int x = 0; x < COLS; x++) {
                    if (board[y][x] == dCh) hasD = true;
                    if (board[y][x] == bCh) hasB = true;
                }
                if (!hasD && dropUnitInHalf(dCh, yStart, yEnd, hash)) {
                    msg = prefix + "念错黄埔字·听岔架起防空雷达！";
                } else if (!hasB && dropUnitInHalf(bCh, yStart, yEnd, hash)) {
                    msg = prefix + "念错黄埔字·听岔空降伞兵连！";
                } else {
                    if (movedRed) jiangRedFunds++; else jiangBlackFunds++;
                    msg = prefix + "念错黄埔字·将错就错领赏+$1！";
                }
                break;
            }
        }
        if (!msg.isEmpty()) {
            lastEventLabel = lastEventLabel.isEmpty() ? msg : (lastEventLabel + " " + msg);
        }
    }

    private boolean dropUnitInHalf(char unit, int yStart, int yEnd, int seed) {
        int[] xs = new int[45];
        int[] ys = new int[45];
        int n = 0;
        for (int y = yStart; y <= yEnd; y++) {
            for (int x = 0; x < COLS; x++) {
                if (board[y][x] == 0) {
                    xs[n] = x; ys[n] = y; n++;
                }
            }
        }
        if (n == 0) return false;
        int idx = Math.abs(seed) % n;
        board[ys[idx]][xs[idx]] = unit;
        return true;
    }

    public static String modernUnitTitle(char p) {
        switch (Character.toUpperCase(p)) {
            case 'Q': return "突击骑兵";
            case 'B': return "空降伞兵";
            case 'T':
            case 'U': return "主战坦克";
            case 'M': return "战术导弹";
            case 'V': return "武装直升机";
            case 'S': return "特种兵";
            case 'D': return "防空雷达";
            case 'W': return "贴身警卫";
            case 'G': return "警卫团";
            default: return "";
        }
    }

    /** Cheap watch-friendly opponent: captures & smart modern fusions first, then centralizing moves. */
    public int[] chooseAiMove() {
        return chooseAiMove(AppSettings.AI_NORMAL);
    }

    /** Difficulty-scaled AI: Easy (relaxed), Normal (1-ply tactical), Master (2-ply counter-reply search). */
    public int[] chooseAiMove(int difficulty) {
        boolean old = redTurn;
        if (old) return null;
        int[] best = null;
        int bestScore = Integer.MIN_VALUE;
        long deadline = difficulty == AppSettings.AI_MASTER ? (System.nanoTime() + 320_000_000L) : Long.MAX_VALUE;
        java.util.Random noise = difficulty == AppSettings.AI_EASY ? new java.util.Random() : null;

        for (int sy = 0; sy < ROWS; sy++) for (int sx = 0; sx < COLS; sx++) {
            if (Thread.currentThread().isInterrupted()) return best;
            if (!belongsToTurn(sx, sy)) continue;
            for (int ty = 0; ty < ROWS; ty++) for (int tx = 0; tx < COLS; tx++) {
                if (!isLegalMove(sx, sy, tx, ty)) continue;
                char moving = board[sy][sx];
                char target = board[ty][tx];
                int score;
                if (isModernRules() && target != 0 && !isRedPiece(target)) {
                    char fused = fusedPiece(moving, target);
                    score = 180 + pieceValue(Character.toUpperCase(fused)) / 5;
                } else {
                    score = target == 0 ? 0 : 100 + pieceValue(Character.toUpperCase(target));
                    if (isModernRules() && Character.toUpperCase(moving) == 'M' && target != 0) {
                        if (Character.toUpperCase(target) == 'K' && hasAdvisor(true)) {
                            score = 100 + pieceValue('A') - pieceValue('M');
                        } else {
                            score -= pieceValue('M');
                        }
                    }
                }
                score -= Math.abs(tx - 4) + Math.abs(ty - 4);
                board[sy][sx] = 0;
                board[ty][tx] = (isModernRules() && target != 0 && !isRedPiece(target))
                        ? fusedPiece(moving, target) : moving;
                if (isInCheck(true)) score += 45;

                if (difficulty == AppSettings.AI_MASTER && System.nanoTime() < deadline) {
                    // 2-ply lookahead: evaluate Red's strongest immediate recapture / check counter
                    int worstRedReply = evaluateBestRedCounter();
                    score -= worstRedReply;
                } else {
                    boolean threatened = false;
                    for (int y = 0; y < ROWS && !threatened; y++) for (int x = 0; x < COLS; x++) {
                        char attacker = board[y][x];
                        if (attacker != 0 && isRedPiece(attacker) && pieceCanMoveRaw(attacker, x, y, tx, ty)) {
                            threatened = true;
                            break;
                        }
                    }
                    if (threatened) score -= pieceValue(Character.toUpperCase(board[ty][tx])) / 2;
                }

                board[sy][sx] = moving;
                board[ty][tx] = target;
                if (noise != null) score += noise.nextInt(140) - 70;
                if (score > bestScore) { bestScore = score; best = new int[]{sx, sy, tx, ty}; }
            }
        }
        if (ruleMode == RULE_JIANG && !isInCheck(false) && jiangBlackFunds >= 2 && bestScore < 9000) {
            boolean shouldSpend = jiangBlackFunds >= 3 || (jiangBlackMoves % 2 == 0);
            if (shouldSpend) return new int[]{-1, -1, -1, -1};
        }
        return best;
    }

    /** Estimates Red's strongest 1-ply counter-attack on the current board (used by Master AI). */
    private int evaluateBestRedCounter() {
        int maxGain = 0;
        boolean savedTurn = redTurn;
        redTurn = true;
        for (int y = 0; y < ROWS; y++) {
            for (int x = 0; x < COLS; x++) {
                char attacker = board[y][x];
                if (attacker == 0 || !isRedPiece(attacker)) continue;
                for (int ty = 0; ty < ROWS; ty++) {
                    for (int tx = 0; tx < COLS; tx++) {
                        char victim = board[ty][tx];
                        if (victim == 0 || isRedPiece(victim)) continue;
                        if (pieceCanMoveRaw(attacker, x, y, tx, ty)) {
                            int val = pieceValue(Character.toUpperCase(victim));
                            if (val > maxGain) maxGain = val;
                        }
                    }
                }
            }
        }
        redTurn = savedTurn;
        return (int) (maxGain * 0.85f);
    }

    private int pieceValue(char piece) {
        switch (piece) {
            case 'K': return 10000;
            case 'T': return 1350;
            case 'U': return 950;
            case 'R': return 900;
            case 'B': return 820;
            case 'M': return 620;
            case 'Q': return 640;
            case 'V': return 540;
            case 'G': return 480;
            case 'C': return 450;
            case 'D': return 440;
            case 'H': return 400;
            case 'W': return 380;
            case 'S': return 360;
            case 'E': return 200;
            case 'A': return 200;
            default: return 100;
        }
    }

    public boolean undo() {
        Move m = history.pollFirst();
        if (m == null) return false;
        board[m.sy][m.sx] = m.piece;
        board[m.ty][m.tx] = m.captured;
        redTurn = m.redTurnBefore;
        return true;
    }

    public boolean isInCheck(boolean red) {
        int[] king = findKing(red);
        if (king == null) return true;
        for (int y = 0; y < ROWS; y++) {
            for (int x = 0; x < COLS; x++) {
                char p = board[y][x];
                if (p == 0 || isRedPiece(p) == red) continue;
                if (pieceCanMoveRaw(p, x, y, king[0], king[1])) return true;
            }
        }
        return false;
    }

    private boolean isKingThreatenedByNonMissile(boolean targetRed) {
        int[] king = findKing(targetRed);
        if (king == null) return false;
        for (int y = 0; y < ROWS; y++) {
            for (int x = 0; x < COLS; x++) {
                char p = board[y][x];
                if (p == 0 || isRedPiece(p) == targetRed || Character.toUpperCase(p) == 'M') continue;
                if (pieceCanMoveRaw(p, x, y, king[0], king[1])) return true;
            }
        }
        return false;
    }

    public boolean hasAnyLegalMove(boolean red) {
        boolean oldTurn = redTurn;
        redTurn = red;
        try {
            for (int sy = 0; sy < ROWS; sy++) {
                for (int sx = 0; sx < COLS; sx++) {
                    char p = board[sy][sx];
                    if (p == 0 || isRedPiece(p) != red) continue;
                    for (int ty = 0; ty < ROWS; ty++) {
                        for (int tx = 0; tx < COLS; tx++) {
                            if (isLegalMove(sx, sy, tx, ty)) return true;
                        }
                    }
                }
            }
            return false;
        } finally {
            redTurn = oldTurn;
        }
    }

    private boolean pieceCanMoveRaw(char p, int sx, int sy, int tx, int ty) {
        if (!inside(tx, ty) || (sx == tx && sy == ty)) return false;
        char target = board[ty][tx];
        boolean red = isRedPiece(p);
        if (target != 0 && isRedPiece(target) == red) return false;

        int dx = tx - sx;
        int dy = ty - sy;
        int adx = Math.abs(dx);
        int ady = Math.abs(dy);
        switch (Character.toUpperCase(p)) {
            case 'R': // rook / chariot
            case 'T': // main battle tank (shielded)
            case 'U': // main battle tank (armor broken)
                return straightClear(sx, sy, tx, ty, 0);
            case 'C': { // cannon
                if (sx != tx && sy != ty) return false;
                int blockers = countBetween(sx, sy, tx, ty);
                return target == 0 ? blockers == 0 : blockers == 1;
            }
            case 'H': { // horse; block the horse leg
                if (!((adx == 2 && ady == 1) || (adx == 1 && ady == 2))) return false;
                int legX = sx, legY = sy;
                if (adx == 2) legX += dx > 0 ? 1 : -1;
                else legY += dy > 0 ? 1 : -1;
                return board[legY][legX] == 0;
            }
            case 'E': { // elephant; block the elephant eye and do not cross river
                if (adx != 2 || ady != 2) return false;
                int eyeX = sx + dx / 2, eyeY = sy + dy / 2;
                if (board[eyeY][eyeX] != 0) return false;
                return red ? ty >= 5 : ty <= 4;
            }
            case 'A': // advisor, palace diagonal
                return adx == 1 && ady == 1 && inPalace(red, tx, ty);
            case 'K': {
                if (ruleMode == RULE_EMPEROR) {
                    // 御驾亲征：不受九宫限制，可像车直行/吃子、像炮隔山打牛、还可斜着任意滑行/吃子
                    if (sx == tx || sy == ty) {
                        int blockers = countBetween(sx, sy, tx, ty);
                        return blockers == 0 || (target != 0 && blockers == 1);
                    }
                    if (adx == ady && adx > 0) {
                        return countDiagonalBetween(sx, sy, tx, ty) == 0;
                    }
                    return false;
                }
                // 仅经典模式允许“将帅对脸直飞”，现代作战与老蒋模式取消直飞吃将 bug
                if (ruleMode == RULE_STANDARD && sx == tx && Character.toUpperCase(target) == 'K' && countBetween(sx, sy, tx, ty) == 0) {
                    return true;
                }
                if (ruleMode == RULE_JIANG) {
                    // 老蒋模式：蒋在九宫内可八向微操走 1 格
                    return adx <= 1 && ady <= 1 && inPalace(red, tx, ty);
                }
                return adx + ady == 1 && inPalace(red, tx, ty);
            }
            case 'P': { // soldier
                if (isModernRules()) {
                    // 现代作战 & 老蒋模式：兵/卒可上下左右四周自由行走 1 格
                    return adx + ady == 1;
                }
                int forward = red ? -1 : 1;
                if (dx == 0 && dy == forward) return true;
                boolean crossed = red ? sy <= 4 : sy >= 5;
                return crossed && dy == 0 && adx == 1;
            }
            // ===== 现代合成作战 & 老蒋嫡系兵种 =====
            case 'Q': { // 骑 (马+士): 突击骑兵 — 直线1~2格 + 斜线1~2格(地面冲锋无阻挡，不受雷达拦截)
                if ((sx == tx && ady >= 1 && ady <= 2) || (sy == ty && adx >= 1 && adx <= 2)) {
                    return countBetween(sx, sy, tx, ty) == 0;
                }
                if (adx == ady && adx >= 1 && adx <= 2) {
                    return countDiagonalBetween(sx, sy, tx, ty) == 0;
                }
                return false;
            }
            case 'B': { // 伞 (车+炮): 直线滑行1~3格(无隔山打炮) + 敌后空降(4回合冷却且避开雷达)
                if ((sx == tx && ady >= 1 && ady <= 3) || (sy == ty && adx >= 1 && adx <= 3)) {
                    if (countBetween(sx, sy, tx, ty) == 0) return true;
                }
                if (target == 0) {
                    boolean inEnemyHalf = red ? ty <= 4 : ty >= 5;
                    int cd = red ? redParadropCd : blackParadropCd;
                    if (inEnemyHalf && cd == 0 && !isProtectedByEnemyRadar(red, tx, ty)) return true;
                }
                return false;
            }
            case 'M': { // 导 (炮+炮): 全图任意敌方目标精准打击(避开敌方雷达禁打区，打将自动消耗敌卫/团护驾)，也可直线微调 1~2 格
                if (target == 0) {
                    return (sx == tx || sy == ty) && (adx + ady <= 2) && countBetween(sx, sy, tx, ty) == 0;
                }
                return !isProtectedByEnemyRadar(red, tx, ty);
            }
            case 'V': { // 机 (马+象): 武装直升机，低空飞越阻挡，直线飞1~3格 / 斜线飞1~2格，受敌方雷达 5×5 禁飞区拦截
                boolean straight = (sx == tx && ady >= 1 && ady <= 3) || (sy == ty && adx >= 1 && adx <= 3);
                boolean diag = (adx == ady && adx >= 1 && adx <= 2);
                if (!straight && !diag) return false;
                return !isProtectedByEnemyRadar(red, tx, ty);
            }
            case 'S': // 特 (兵+兵): 全向八格突击（上下左右+四斜角 1 格），无视坦克护盾一击必杀
                return adx <= 1 && ady <= 1;
            case 'D': { // 雷 (象+士): 己方半场内八向微调 1 格或斜走 2 格，展开 5×5 防空禁飞/禁打区
                boolean ownHalf = red ? ty >= 5 : ty <= 4;
                if (!ownHalf) return false;
                return (adx <= 1 && ady <= 1) || (adx == 2 && ady == 2);
            }
            case 'W': { // 卫 (贴身警卫/侍卫长室): 九宫及外围1圈(x:2~6, 红y:6~9, 黑y:0~3)八向走1格，可替蒋挡导弹
                boolean inGuardZone = tx >= 2 && tx <= 6 && (red ? (ty >= 6 && ty <= 9) : (ty >= 0 && ty <= 3));
                return inGuardZone && adx <= 1 && ady <= 1;
            }
            case 'G': { // 团 (警卫团/嫡系部队): 己方半场自由机动，直线冲锋1~2格(无阻挡)或斜走1格，可替蒋挡导弹
                boolean ownHalf = red ? ty >= 5 : ty <= 4;
                if (!ownHalf) return false;
                if (adx == 1 && ady == 1) return true;
                return ((sx == tx && ady >= 1 && ady <= 2) || (sy == ty && adx >= 1 && adx <= 2))
                        && countBetween(sx, sy, tx, ty) == 0;
            }
            default:
                return false;
        }
    }

    private boolean straightClear(int sx, int sy, int tx, int ty, int requiredBetween) {
        if (sx != tx && sy != ty) return false;
        return countBetween(sx, sy, tx, ty) == requiredBetween;
    }

    private int countBetween(int sx, int sy, int tx, int ty) {
        if (sx != tx && sy != ty) return Integer.MAX_VALUE;
        int stepX = Integer.compare(tx, sx);
        int stepY = Integer.compare(ty, sy);
        int x = sx + stepX, y = sy + stepY, n = 0;
        while (x != tx || y != ty) {
            if (board[y][x] != 0) n++;
            x += stepX; y += stepY;
        }
        return n;
    }

    private int countDiagonalBetween(int sx, int sy, int tx, int ty) {
        if (Math.abs(tx - sx) != Math.abs(ty - sy)) return Integer.MAX_VALUE;
        int stepX = Integer.compare(tx, sx);
        int stepY = Integer.compare(ty, sy);
        int x = sx + stepX, y = sy + stepY, n = 0;
        while (x != tx || y != ty) {
            if (board[y][x] != 0) n++;
            x += stepX; y += stepY;
        }
        return n;
    }

    private boolean inPalace(boolean red, int x, int y) {
        if (x < 3 || x > 5) return false;
        return red ? y >= 7 && y <= 9 : y >= 0 && y <= 2;
    }

    private boolean hasKing(boolean red) { return findKing(red) != null; }

    private int[] findKing(boolean red) {
        char k = red ? 'K' : 'k';
        for (int y = 0; y < ROWS; y++) {
            for (int x = 0; x < COLS; x++) if (board[y][x] == k) return new int[]{x, y};
        }
        return null;
    }

    private static boolean inside(int x, int y) {
        return x >= 0 && x < COLS && y >= 0 && y < ROWS;
    }

    public enum MoveResult { ILLEGAL, OK, CHECK, RED_WINS, BLACK_WINS }

    private static final class Move {
        final int sx, sy, tx, ty;
        final char piece, captured;
        final boolean redTurnBefore;
        Move(int sx, int sy, int tx, int ty, char piece, char captured, boolean redTurnBefore) {
            this.sx=sx; this.sy=sy; this.tx=tx; this.ty=ty;
            this.piece=piece; this.captured=captured; this.redTurnBefore=redTurnBefore;
        }
    }
}
