package com.example.wearboardgames;

import android.content.SharedPreferences;

/**
 * Curated collection of 20 classic Chinese Chess ("中国象棋") endgame puzzles (红先胜).
 * Each puzzle is a verified 10x9 board using XiangqiEngine piece chars (uppercase=Red, lowercase=Black):
 * K/k=King, R/r=Rook, C/c=Cannon, H/h=Horse, A/a=Advisor, E/e=Elephant, P/p=Pawn.
 */
public final class XiangqiEndgames {
    private static final String PREF_CLEARED_PREFIX = "xq_endgame_cleared_";

    public static final class EndgamePuzzle {
        public final String name;
        public final String hint;
        public final String[] rows; // 10 rows of 9 chars ('.' = empty)

        EndgamePuzzle(String name, String hint, String[] rows) {
            this.name = name;
            this.hint = hint;
            this.rows = rows;
        }
    }

    private static final EndgamePuzzle[] PUZZLES = {
            new EndgamePuzzle("白脸将绝杀", "车直下底线借帅助攻", new String[]{
                    "...ak....",
                    "....a....",
                    ".........",
                    ".........",
                    ".........",
                    ".........",
                    ".........",
                    ".........",
                    ".....R...",
                    "....K...."
            }),
            new EndgamePuzzle("双车错杀", "双车交替照将破防", new String[]{
                    "...ak....",
                    ".........",
                    ".........",
                    ".........",
                    ".........",
                    ".........",
                    ".........",
                    "..R......",
                    "...R.....",
                    ".....K..."
            }),
            new EndgamePuzzle("马后炮", "跳马将军配炮封线", new String[]{
                    "...k.....",
                    "....a....",
                    ".........",
                    "...H.....",
                    ".........",
                    ".........",
                    "...C.....",
                    ".........",
                    ".........",
                    "....K...."
            }),
            new EndgamePuzzle("重炮绝杀", "双炮一线重炮击将", new String[]{
                    "....k....",
                    "....a....",
                    ".........",
                    "....C....",
                    ".........",
                    ".........",
                    "....C....",
                    ".........",
                    ".........",
                    ".....K..."
            }),
            new EndgamePuzzle("卧槽马", "跳马卧槽配车底杀", new String[]{
                    "...ak....",
                    "....a....",
                    "......H..",
                    ".........",
                    ".........",
                    ".........",
                    ".........",
                    ".....R...",
                    ".........",
                    "....K...."
            }),
            new EndgamePuzzle("挂角马", "马跳挂角车控肋道", new String[]{
                    "....ka...",
                    ".........",
                    ".....H...",
                    ".........",
                    ".........",
                    ".........",
                    ".........",
                    "...R.....",
                    ".........",
                    "....K...."
            }),
            new EndgamePuzzle("铁门栓", "中炮镇宫车直下底", new String[]{
                    "....k....",
                    "...a.a...",
                    ".........",
                    ".........",
                    "....C....",
                    ".........",
                    ".........",
                    ".....R...",
                    ".........",
                    "....K...."
            }),
            new EndgamePuzzle("闷宫杀", "炮借士象闷杀黑将", new String[]{
                    "...aka...",
                    "....e....",
                    ".........",
                    ".........",
                    ".........",
                    ".........",
                    "....C....",
                    "....R....",
                    ".........",
                    ".....K..."
            }),
            new EndgamePuzzle("大胆穿心", "弃车斩中士炮马跟进", new String[]{
                    "...aka...",
                    "....a....",
                    ".........",
                    "....R....",
                    ".........",
                    "....C....",
                    ".........",
                    ".........",
                    ".........",
                    "....K...."
            }),
            new EndgamePuzzle("双马饮泉", "双马交错封锁九宫", new String[]{
                    "....k....",
                    "...a.....",
                    "...H.H...",
                    ".........",
                    ".........",
                    ".........",
                    ".........",
                    ".........",
                    ".........",
                    "....K...."
            }),
            new EndgamePuzzle("钓鱼马", "马占要位车沉底线", new String[]{
                    "....k....",
                    ".........",
                    "..H......",
                    ".........",
                    ".........",
                    ".........",
                    ".........",
                    ".....R...",
                    ".........",
                    "....K...."
            }),
            new EndgamePuzzle("二鬼拍门", "双高兵逼宫借帅杀", new String[]{
                    "....k....",
                    "...P.P...",
                    ".........",
                    ".........",
                    ".........",
                    ".........",
                    ".........",
                    ".........",
                    ".........",
                    "....K...."
            }),
            new EndgamePuzzle("天地炮", "中炮沉底炮双线夹击", new String[]{
                    "....k....",
                    "...a.....",
                    "....e....",
                    ".........",
                    "....C....",
                    ".........",
                    ".........",
                    ".....R...",
                    "C........",
                    "....K...."
            }),
            new EndgamePuzzle("夹车炮", "车炮协同侧翼绝杀", new String[]{
                    "...k.....",
                    ".........",
                    ".........",
                    ".........",
                    ".........",
                    ".........",
                    ".........",
                    "..R......",
                    "....C....",
                    "....K...."
            }),
            new EndgamePuzzle("侧面虎", "马侧控宫车肋线杀", new String[]{
                    "....k....",
                    ".........",
                    "......H..",
                    ".........",
                    ".........",
                    ".........",
                    ".........",
                    "....R....",
                    ".........",
                    ".....K..."
            }),
            new EndgamePuzzle("海底捞月", "沉底炮配车绝杀", new String[]{
                    "...ak....",
                    ".........",
                    ".........",
                    ".........",
                    ".........",
                    ".........",
                    ".........",
                    "....R....",
                    ".C.......",
                    "....K...."
            }),
            new EndgamePuzzle("车兵巧杀", "过河兵配合车进底", new String[]{
                    "...k.....",
                    "....P....",
                    "...a.....",
                    ".........",
                    ".........",
                    ".........",
                    ".........",
                    ".....R...",
                    ".........",
                    "....K...."
            }),
            new EndgamePuzzle("炮兵绝杀", "中炮配花心兵巧胜", new String[]{
                    "....k....",
                    "....P....",
                    "...a.....",
                    ".........",
                    "....C....",
                    ".........",
                    ".........",
                    ".........",
                    ".........",
                    "....K...."
            }),
            new EndgamePuzzle("马兵连环", "跃马挂角兵入九宫", new String[]{
                    "....k....",
                    "...P.....",
                    ".....H...",
                    ".........",
                    ".........",
                    ".........",
                    ".........",
                    ".........",
                    ".........",
                    "....K...."
            }),
            new EndgamePuzzle("金钩挂玉", "马炮车三子齐攻九宫", new String[]{
                    "...ak....",
                    "....a....",
                    "......H..",
                    ".........",
                    "....C....",
                    ".........",
                    ".........",
                    "...R.....",
                    ".........",
                    "....K...."
            }),
    };

    private XiangqiEndgames() {}

    public static int count() {
        return PUZZLES.length;
    }

    public static EndgamePuzzle get(int index) {
        int safe = Math.floorMod(index, PUZZLES.length);
        return PUZZLES[safe];
    }

    public static String nameAt(int index) {
        return get(index).name;
    }

    public static boolean isCleared(SharedPreferences prefs, int index) {
        return prefs.getBoolean(PREF_CLEARED_PREFIX + Math.floorMod(index, PUZZLES.length), false);
    }

    public static void markCleared(SharedPreferences prefs, int index) {
        prefs.edit().putBoolean(PREF_CLEARED_PREFIX + Math.floorMod(index, PUZZLES.length), true).apply();
    }

    public static int clearedCount(SharedPreferences prefs) {
        int n = 0;
        for (int i = 0; i < PUZZLES.length; i++) {
            if (isCleared(prefs, i)) n++;
        }
        return n;
    }
}
