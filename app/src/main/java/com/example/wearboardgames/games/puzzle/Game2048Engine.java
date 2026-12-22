package com.example.wearboardgames;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Native 2048 rules supporting 3x3, 4x4, 5x5, and 6x6 boards. Direction: 0 up, 1 right, 2 down, 3 left. */
public final class Game2048Engine {
    public static final int SIZE = 4;
    public static final int MIN_SIZE = 3;
    public static final int MAX_SIZE = 6;

    private int gridSize;
    private int[][] board;
    private final Random random;
    private int score;

    public Game2048Engine() {
        this(SIZE, new Random());
    }

    public Game2048Engine(int gridSize) {
        this(gridSize, new Random());
    }

    Game2048Engine(Random random) {
        this(SIZE, random);
    }

    Game2048Engine(int gridSize, Random random) {
        this.gridSize = clampSize(gridSize);
        this.board = new int[this.gridSize][this.gridSize];
        this.random = random;
        reset();
    }

    private static int clampSize(int s) {
        return Math.max(MIN_SIZE, Math.min(MAX_SIZE, s));
    }

    public int getSize() {
        return gridSize;
    }

    public void setSize(int newSize) {
        int clamped = clampSize(newSize);
        if (clamped != gridSize) {
            gridSize = clamped;
            board = new int[gridSize][gridSize];
        }
        reset();
    }

    public void reset() {
        for (int y = 0; y < gridSize; y++) {
            for (int x = 0; x < gridSize; x++) board[y][x] = 0;
        }
        score = 0;
        addRandomTile();
        addRandomTile();
    }

    public int valueAt(int x, int y) {
        return board[y][x];
    }

    public int getScore() {
        return score;
    }

    public String serialize() {
        StringBuilder sb = new StringBuilder();
        if (gridSize != SIZE) {
            sb.append('S').append(gridSize).append(',');
        }
        sb.append(score);
        for (int y = 0; y < gridSize; y++) {
            for (int x = 0; x < gridSize; x++) sb.append(',').append(board[y][x]);
        }
        return sb.toString();
    }

    public boolean restore(String state) {
        if (state == null || state.isEmpty()) return false;
        String[] parts = state.split(",");
        int targetSize = SIZE;
        int offset = 0;
        if (parts[0].startsWith("S")) {
            try {
                targetSize = Integer.parseInt(parts[0].substring(1));
            } catch (NumberFormatException e) {
                return false;
            }
            if (targetSize < MIN_SIZE || targetSize > MAX_SIZE) return false;
            offset = 1;
        }
        int cells = targetSize * targetSize;
        if (parts.length != offset + 1 + cells) return false;
        try {
            int parsedScore = Integer.parseInt(parts[offset]);
            if (parsedScore < 0) return false;
            int[][] parsed = new int[targetSize][targetSize];
            for (int i = 0; i < cells; i++) {
                int value = Integer.parseInt(parts[offset + 1 + i]);
                if (!isValidTile(value)) return false;
                parsed[i / targetSize][i % targetSize] = value;
            }
            gridSize = targetSize;
            board = parsed;
            score = parsedScore;
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static boolean isValidTile(int value) {
        return value == 0 || (value >= 2 && (value & (value - 1)) == 0);
    }

    public MoveFrame move(int direction) {
        if (direction < 0 || direction > 3) return MoveFrame.unchanged(gridSize);

        int[][] before = copyBoard();
        int[][] next = new int[gridSize][gridSize];
        List<TileMotion> motions = new ArrayList<>();
        boolean[][] merged = new boolean[gridSize][gridSize];
        int scoreGain = 0;

        for (int line = 0; line < gridSize; line++) {
            List<Entry> entries = new ArrayList<>(gridSize);
            for (int pos = 0; pos < gridSize; pos++) {
                int[] xy = map(line, pos, direction);
                int value = before[xy[1]][xy[0]];
                if (value != 0) entries.add(new Entry(xy[0], xy[1], value));
            }

            int outPos = 0;
            for (int i = 0; i < entries.size(); i++) {
                Entry a = entries.get(i);
                int[] target = map(line, outPos, direction);
                if (i + 1 < entries.size() && a.value == entries.get(i + 1).value) {
                    Entry b = entries.get(++i);
                    int result = a.value * 2;
                    next[target[1]][target[0]] = result;
                    merged[target[1]][target[0]] = true;
                    motions.add(new TileMotion(a.value, a.x, a.y, target[0], target[1]));
                    motions.add(new TileMotion(b.value, b.x, b.y, target[0], target[1]));
                    scoreGain += result;
                } else {
                    next[target[1]][target[0]] = a.value;
                    motions.add(new TileMotion(a.value, a.x, a.y, target[0], target[1]));
                }
                outPos++;
            }
        }

        boolean changed = !same(before, next);
        if (!changed) return MoveFrame.unchanged(gridSize);

        for (int y = 0; y < gridSize; y++) {
            System.arraycopy(next[y], 0, board[y], 0, gridSize);
        }
        score += scoreGain;
        Spawn spawn = addRandomTile();
        return new MoveFrame(true, scoreGain, motions, merged, spawn, !canMove());
    }

    public boolean canMove() {
        for (int y = 0; y < gridSize; y++) {
            for (int x = 0; x < gridSize; x++) {
                int v = board[y][x];
                if (v == 0) return true;
                if (x + 1 < gridSize && board[y][x + 1] == v) return true;
                if (y + 1 < gridSize && board[y + 1][x] == v) return true;
            }
        }
        return false;
    }

    public boolean hasReached2048() {
        for (int y = 0; y < gridSize; y++) {
            for (int x = 0; x < gridSize; x++) if (board[y][x] >= 2048) return true;
        }
        return false;
    }

    int[][] copyBoard() {
        int[][] out = new int[gridSize][gridSize];
        for (int y = 0; y < gridSize; y++) System.arraycopy(board[y], 0, out[y], 0, gridSize);
        return out;
    }

    private Spawn addRandomTile() {
        List<int[]> empty = new ArrayList<>();
        for (int y = 0; y < gridSize; y++) {
            for (int x = 0; x < gridSize; x++) if (board[y][x] == 0) empty.add(new int[]{x, y});
        }
        if (empty.isEmpty()) return null;
        int[] spot = empty.get(random.nextInt(empty.size()));
        int value = random.nextFloat() < 0.9f ? 2 : 4;
        board[spot[1]][spot[0]] = value;
        return new Spawn(spot[0], spot[1], value);
    }

    private int[] map(int line, int pos, int direction) {
        switch (direction) {
            case 0: return new int[]{line, pos};               // up
            case 1: return new int[]{gridSize - 1 - pos, line}; // right
            case 2: return new int[]{line, gridSize - 1 - pos}; // down
            default: return new int[]{pos, line};              // left
        }
    }

    private boolean same(int[][] a, int[][] b) {
        for (int y = 0; y < gridSize; y++) {
            for (int x = 0; x < gridSize; x++) if (a[y][x] != b[y][x]) return false;
        }
        return true;
    }

    private static final class Entry {
        final int x, y, value;
        Entry(int x, int y, int value) { this.x = x; this.y = y; this.value = value; }
    }

    public static final class TileMotion {
        public final int value;
        public final int fromX, fromY, toX, toY;
        TileMotion(int value, int fromX, int fromY, int toX, int toY) {
            this.value = value;
            this.fromX = fromX;
            this.fromY = fromY;
            this.toX = toX;
            this.toY = toY;
        }
    }

    public static final class Spawn {
        public final int x, y, value;
        Spawn(int x, int y, int value) { this.x = x; this.y = y; this.value = value; }
    }

    public static final class MoveFrame {
        public final boolean changed;
        public final int scoreGain;
        public final List<TileMotion> motions;
        public final boolean[][] merged;
        public final Spawn spawn;
        public final boolean gameOver;

        MoveFrame(boolean changed, int scoreGain, List<TileMotion> motions,
                  boolean[][] merged, Spawn spawn, boolean gameOver) {
            this.changed = changed;
            this.scoreGain = scoreGain;
            this.motions = Collections.unmodifiableList(motions);
            this.merged = merged;
            this.spawn = spawn;
            this.gameOver = gameOver;
        }

        static MoveFrame unchanged(int size) {
            return new MoveFrame(false, 0, Collections.emptyList(), new boolean[size][size], null, false);
        }
    }
}
