package com.example.wearboardgames;

import org.junit.Test;
import static org.junit.Assert.*;

public class XiangqiTrollTest {
    private static String emptyBoardWithKings(int rx, int ry, int bx, int by, int extraX, int extraY, char extraPiece) {
        char[][] g = new char[XiangqiEngine.ROWS][XiangqiEngine.COLS];
        g[ry][rx] = 'K';
        g[by][bx] = 'k';
        if (extraPiece != 0) g[extraY][extraX] = extraPiece;
        StringBuilder sb = new StringBuilder("1|");
        for (int y = 0; y < XiangqiEngine.ROWS; y++) {
            for (int x = 0; x < XiangqiEngine.COLS; x++) {
                sb.append(g[y][x] == 0 ? '.' : g[y][x]);
            }
        }
        sb.append('|');
        return sb.toString();
    }

    @Test public void emperorGeneralCanLeavePalaceMoveLikeRookCannonDiagonalAndIgnoresSelfCheck() {
        XiangqiEngine troll = new XiangqiEngine(true);
        // Place Red King at (4,9), Black King at (0,0), Black Pawn at (4,5) as screen, Black Rook at (4,2) as cannon target
        String state = emptyBoardWithKings(4, 9, 0, 0, 4, 5, 'p');
        char[] chars = state.toCharArray();
        chars[2 + 2 * 9 + 4] = 'r';
        assertTrue(troll.restore(new String(chars)));

        // 1. Chariot (车) move: even directly into enemy attack (no safety mechanism!)
        assertTrue("emperor charges into pawn attack without safety block", troll.isLegalMove(4, 9, 4, 6));
        assertTrue("emperor captures into rook fire without safety block", troll.isLegalMove(4, 9, 4, 5));
        assertTrue("emperor slides horizontally outside palace", troll.isLegalMove(4, 9, 8, 9));

        // 2. Cannon (炮) capture over exactly 1 screen piece at (4,5) to capture 'r' at (4,2)
        assertTrue("emperor captures over screen like cannon", troll.isLegalMove(4, 9, 4, 2));
        // Cannot land on empty square behind screen like cannon
        assertFalse("emperor cannot jump screen to empty square", troll.isLegalMove(4, 9, 4, 1));

        // 3. Diagonal sliding (斜着走) outside palace
        assertTrue("emperor slides diagonally across board", troll.isLegalMove(4, 9, 8, 5));
        assertTrue("emperor slides diagonally left-up", troll.isLegalMove(4, 9, 1, 6));
    }

    @Test public void standardXiangqiGeneralStillStaysInsidePalace() {
        XiangqiEngine standard = new XiangqiEngine(false);
        assertTrue(standard.restore(emptyBoardWithKings(4, 9, 0, 0, 0, 0, (char) 0)));
        assertFalse("standard king cannot leave palace", standard.isLegalMove(4, 9, 4, 6));
        assertFalse("standard king cannot move diagonally", standard.isLegalMove(4, 9, 5, 8));
        assertTrue("standard king can step 1 square inside palace", standard.isLegalMove(4, 9, 4, 8));
    }
}
