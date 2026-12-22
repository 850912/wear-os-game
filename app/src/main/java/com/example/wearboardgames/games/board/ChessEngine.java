package com.example.wearboardgames;

import com.github.bhlangonijr.chesslib.Board;
import com.github.bhlangonijr.chesslib.Piece;
import com.github.bhlangonijr.chesslib.Side;
import com.github.bhlangonijr.chesslib.Square;
import com.github.bhlangonijr.chesslib.move.Move;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * chesslib owns legality, check, castling, en passant, promotion and draw rules.
 * AI supports 3 difficulty levels using Alpha-Beta pruning + Piece-Square Tables within watch CPU budgets.
 */
public final class ChessEngine {
    // Classic piece-square tables (from White's perspective, index 0 = a8 .. 63 = h1)
    private static final int[] PAWN_PST = {
            0,  0,  0,  0,  0,  0,  0,  0,
            50, 50, 50, 50, 50, 50, 50, 50,
            10, 10, 20, 30, 30, 20, 10, 10,
            5,  5, 10, 25, 25, 10,  5,  5,
            0,  0,  0, 20, 20,  0,  0,  0,
            5, -5,-10,  0,  0,-10, -5,  5,
            5, 10, 10,-20,-20, 10, 10,  5,
            0,  0,  0,  0,  0,  0,  0,  0
    };
    private static final int[] KNIGHT_PST = {
            -50,-40,-30,-30,-30,-30,-40,-50,
            -40,-20,  0,  0,  0,  0,-20,-40,
            -30,  0, 10, 15, 15, 10,  0,-30,
            -30,  5, 15, 20, 20, 15,  5,-30,
            -30,  0, 15, 20, 20, 15,  0,-30,
            -30,  5, 10, 15, 15, 10,  5,-30,
            -40,-20,  0,  5,  5,  0,-20,-40,
            -50,-40,-30,-30,-30,-30,-40,-50
    };
    private static final int[] BISHOP_PST = {
            -20,-10,-10,-10,-10,-10,-10,-20,
            -10,  0,  0,  0,  0,  0,  0,-10,
            -10,  0,  5, 10, 10,  5,  0,-10,
            -10,  5,  5, 10, 10,  5,  5,-10,
            -10,  0, 10, 10, 10, 10,  0,-10,
            -10, 10, 10, 10, 10, 10, 10,-10,
            -10,  5,  0,  0,  0,  0,  5,-10,
            -20,-10,-10,-10,-10,-10,-10,-20
    };
    private static final int[] ROOK_PST = {
            0,  0,  0,  0,  0,  0,  0,  0,
            5, 10, 10, 10, 10, 10, 10,  5,
            -5,  0,  0,  0,  0,  0,  0, -5,
            -5,  0,  0,  0,  0,  0,  0, -5,
            -5,  0,  0,  0,  0,  0,  0, -5,
            -5,  0,  0,  0,  0,  0,  0, -5,
            -5,  0,  0,  0,  0,  0,  0, -5,
            0,  0,  0,  5,  5,  0,  0,  0
    };
    private static final int[] QUEEN_PST = {
            -20,-10,-10, -5, -5,-10,-10,-20,
            -10,  0,  0,  0,  0,  0,  0,-10,
            -10,  0,  5,  5,  5,  5,  0,-10,
            -5,  0,  5,  5,  5,  5,  0, -5,
            0,  0,  5,  5,  5,  5,  0, -5,
            -10,  5,  5,  5,  5,  5,  0,-10,
            -10,  0,  5,  0,  0,  0,  0,-10,
            -20,-10,-10, -5, -5,-10,-10,-20
    };
    private static final int[] KING_PST = {
            -30,-40,-40,-50,-50,-40,-40,-30,
            -30,-40,-40,-50,-50,-40,-40,-30,
            -30,-40,-40,-50,-50,-40,-40,-30,
            -30,-40,-40,-50,-50,-40,-40,-30,
            -20,-30,-30,-40,-40,-30,-30,-20,
            -10,-20,-20,-20,-20,-20,-20,-10,
            20, 20,  0,  0,  0,  0, 20, 20,
            20, 30, 10,  0,  0, 10, 30, 20
    };

    private Board board = new Board();
    private String initialFen = board.getFen();
    private final List<String> history = new ArrayList<>();
    private List<Move> legal = board.legalMoves();
    private final Random rng = new Random();

    public void reset() {
        board = new Board();
        initialFen = board.getFen();
        history.clear();
        refresh();
    }

    public Piece piece(int x, int y) { return board.getPiece(square(x, y)); }
    public boolean whiteTurn() { return board.getSideToMove() == Side.WHITE; }
    public List<Move> legalMoves() { return new ArrayList<>(legal); }
    public boolean mate() { return board.isMated(); }
    public boolean draw() { return board.isDraw(); }
    public boolean check() { return board.isKingAttacked(); }
    public boolean belongsToTurn(int x, int y) { return piece(x, y).getPieceSide() == board.getSideToMove(); }
    public static Square square(int x, int y) { return Square.squareAt((7 - y) * 8 + x); }
    public static int x(Square square) { return square.ordinal() % 8; }
    public static int y(Square square) { return 7 - square.ordinal() / 8; }

    public List<Move> candidates(int sx, int sy, int tx, int ty) {
        List<Move> result = new ArrayList<>();
        for (Move m : legal) if (m.getFrom() == square(sx, sy) && m.getTo() == square(tx, ty)) result.add(m);
        return result;
    }

    public boolean move(Move move) {
        if (mate() || draw() || !legal.contains(move) || !board.doMove(move, true)) return false;
        history.add(move.toString());
        refresh();
        return true;
    }

    private void refresh() { legal = board.legalMoves(); }
    public String serialize() { return initialFen + "|" + String.join(",", history); }

    public boolean restore(String payload) {
        if (payload == null) return false;
        try {
            String[] parts = payload.split("\\|", -1);
            if (parts.length != 2) return false;
            Board parsed = new Board();
            parsed.loadFromFen(parts[0]);
            if (parsed.getPieceLocation(Piece.WHITE_KING).size() != 1
                    || parsed.getPieceLocation(Piece.BLACK_KING).size() != 1) return false;
            List<String> moves = new ArrayList<>();
            if (!parts[1].isEmpty()) {
                for (String token : parts[1].split(",")) {
                    Move m = new Move(token, parsed.getSideToMove());
                    if (!parsed.legalMoves().contains(m) || !parsed.doMove(m, true)) return false;
                    moves.add(token);
                }
            }
            List<Move> parsedLegal = parsed.legalMoves();
            board = parsed;
            initialFen = parts[0];
            history.clear();
            history.addAll(moves);
            legal = parsedLegal;
            return true;
        } catch (RuntimeException error) {
            return false;
        }
    }

    public Move chooseAiMove() {
        return chooseAiMove(AppSettings.AI_NORMAL);
    }

    /**
     * Alpha-Beta search with Piece-Square Tables and difficulty-scaled depth/budget.
     * Easy: 1-ply with gentle noise; Normal: 2-ply Alpha-Beta (260ms); Master: 3-ply Alpha-Beta (480ms).
     */
    public Move chooseAiMove(int difficulty) {
        List<Move> moves = legalMoves();
        if (moves.isEmpty()) return null;
        orderMoves(moves);

        boolean rootWhite = whiteTurn();
        int maxDepth = difficulty == AppSettings.AI_EASY ? 1 : (difficulty == AppSettings.AI_MASTER ? 3 : 2);
        long budgetNs = difficulty == AppSettings.AI_MASTER ? 480_000_000L : 260_000_000L;
        long deadline = System.nanoTime() + budgetNs;

        Move best = moves.get(0);
        int bestScore = Integer.MIN_VALUE;
        int alpha = -200_000;
        int beta = 200_000;

        for (Move m : moves) {
            if (Thread.currentThread().isInterrupted()) break;
            board.doMove(m);
            int score;
            if (board.isMated()) {
                score = 100_000;
            } else if (board.isDraw()) {
                score = 0;
            } else {
                score = alphaBeta(maxDepth - 1, alpha, beta, false, rootWhite, deadline);
            }
            board.undoMove();
            if (difficulty == AppSettings.AI_EASY) {
                score += rng.nextInt(45) - 22;
            }
            if (score > bestScore) {
                bestScore = score;
                best = m;
            }
            if (score > alpha) alpha = score;
            if (System.nanoTime() >= deadline) break;
        }
        return best;
    }

    private int alphaBeta(int depth, int alpha, int beta, boolean maximizing, boolean rootWhite, long deadline) {
        if (depth <= 0 || System.nanoTime() >= deadline || Thread.currentThread().isInterrupted()) {
            return evaluate(rootWhite);
        }
        List<Move> replies = board.legalMoves();
        if (replies.isEmpty()) {
            if (board.isMated()) return maximizing ? (-90_000 - depth) : (90_000 + depth);
            return 0;
        }
        if (depth >= 2) orderMoves(replies);

        if (maximizing) {
            int val = -200_000;
            for (Move m : replies) {
                board.doMove(m);
                int child = alphaBeta(depth - 1, alpha, beta, false, rootWhite, deadline);
                board.undoMove();
                if (child > val) val = child;
                if (val > alpha) alpha = val;
                if (beta <= alpha || System.nanoTime() >= deadline) break;
            }
            return val;
        } else {
            int val = 200_000;
            for (Move m : replies) {
                board.doMove(m);
                int child = alphaBeta(depth - 1, alpha, beta, true, rootWhite, deadline);
                board.undoMove();
                if (child < val) val = child;
                if (val < beta) beta = val;
                if (beta <= alpha || System.nanoTime() >= deadline) break;
            }
            return val;
        }
    }

    private void orderMoves(List<Move> moves) {
        moves.sort(Comparator.comparingInt((Move m) -> {
            Piece victim = board.getPiece(m.getTo());
            int cap = value(victim) * 10;
            if (m.getPromotion() != Piece.NONE) cap += 800;
            return cap;
        }).reversed());
    }

    private int evaluate(boolean rootWhite) {
        int score = 0;
        for (int i = 0; i < 64; i++) {
            Piece p = board.getPiece(Square.squareAt(i));
            if (p == Piece.NONE) continue;
            boolean isWhite = p.getPieceSide() == Side.WHITE;
            int file = i % 8;
            int rankFromBottom = i / 8; // 0 = rank 1, 7 = rank 8
            int pstRow = isWhite ? (7 - rankFromBottom) : rankFromBottom;
            int pstIdx = pstRow * 8 + file;
            int val = value(p) + pstBonus(p, pstIdx);
            score += (isWhite == rootWhite) ? val : -val;
        }
        return score;
    }

    private static int pstBonus(Piece piece, int idx) {
        switch (piece.getPieceType()) {
            case PAWN: return PAWN_PST[idx];
            case KNIGHT: return KNIGHT_PST[idx];
            case BISHOP: return BISHOP_PST[idx];
            case ROOK: return ROOK_PST[idx];
            case QUEEN: return QUEEN_PST[idx];
            case KING: return KING_PST[idx];
            default: return 0;
        }
    }

    private static int value(Piece piece) {
        if (piece == Piece.NONE) return 0;
        switch (piece.getPieceType()) {
            case PAWN: return 100;
            case KNIGHT: return 320;
            case BISHOP: return 330;
            case ROOK: return 500;
            case QUEEN: return 900;
            case KING: return 20000;
            default: return 0;
        }
    }
}
