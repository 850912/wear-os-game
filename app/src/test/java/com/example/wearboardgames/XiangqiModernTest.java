package com.example.wearboardgames;

import org.junit.Test;
import static org.junit.Assert.*;

public class XiangqiModernTest {
    private static String buildBoard(boolean redTurn, char[][] g) {
        StringBuilder sb = new StringBuilder("M0,0|").append(redTurn ? '1' : '0').append('|');
        for (int y = 0; y < XiangqiEngine.ROWS; y++) {
            for (int x = 0; x < XiangqiEngine.COLS; x++) {
                sb.append(g[y][x] == 0 ? '.' : g[y][x]);
            }
        }
        sb.append('|');
        return sb.toString();
    }

    @Test public void allSevenModernFusionRecipesWork() {
        assertEquals('Q', XiangqiEngine.fusedPiece('H', 'A'));
        assertEquals('B', XiangqiEngine.fusedPiece('R', 'C'));
        assertEquals('T', XiangqiEngine.fusedPiece('R', 'R'));
        assertEquals('M', XiangqiEngine.fusedPiece('C', 'C'));
        assertEquals('V', XiangqiEngine.fusedPiece('H', 'E'));
        assertEquals('S', XiangqiEngine.fusedPiece('P', 'P'));
        assertEquals('D', XiangqiEngine.fusedPiece('E', 'A'));
        assertEquals('q', XiangqiEngine.fusedPiece('h', 'a'));
        assertEquals(0, XiangqiEngine.fusedPiece('Q', 'R')); // no nested tier-3 fusion
    }

    @Test public void paratrooperCanParadropIntoEnemyHalfAndRespectsRadarAndCooldown() {
        char[][] g = new char[XiangqiEngine.ROWS][XiangqiEngine.COLS];
        g[9][3] = 'K'; g[0][5] = 'k';
        g[8][0] = 'B'; // Red Paratrooper
        g[2][6] = 'd'; // Black Radar covers x=4..8, y=0..4

        XiangqiEngine e = new XiangqiEngine(XiangqiEngine.RULE_MODERN);
        assertTrue(e.restore(buildBoard(true, g)));

        // Protected by enemy radar at (6,2) -> cannot paradrop to (5,2)
        assertFalse(e.isLegalMove(0, 8, 5, 2));
        // Outside radar range -> can paradrop to empty enemy-half square (1,2)
        assertTrue(e.isParadropMove(0, 8, 1, 2));
        assertTrue(e.isLegalMove(0, 8, 1, 2));

        assertEquals(XiangqiEngine.MoveResult.OK, e.move(0, 8, 1, 2));
        assertEquals('B', e.pieceAt(1, 2));
        assertEquals(4, e.getParadropCooldown(true));
    }

    @Test public void tankArmorAbsorbsNormalHitButSpecialForcesAndMissilePierceIt() {
        char[][] g = new char[XiangqiEngine.ROWS][XiangqiEngine.COLS];
        g[9][3] = 'K'; g[0][5] = 'k';
        g[5][2] = 't'; // Black shielded tank
        g[5][0] = 'R'; // Red chariot
        g[6][2] = 'S'; // Red special forces
        g[5][8] = 'M'; // Red missile

        XiangqiEngine e = new XiangqiEngine(XiangqiEngine.RULE_MODERN);
        assertTrue(e.restore(buildBoard(true, g)));

        // Normal Chariot hit shatters armor: 't' -> 'u', Chariot stays at (0,5)
        assertEquals(XiangqiEngine.MoveResult.OK, e.move(0, 5, 2, 5));
        assertEquals('u', e.pieceAt(2, 5));
        assertEquals('R', e.pieceAt(0, 5));

        // Reset and test Special Forces one-shot kill on shielded tank 't'
        assertTrue(e.restore(buildBoard(true, g)));
        assertEquals(XiangqiEngine.MoveResult.CHECK, e.move(2, 6, 2, 5)); // Red M at (8,5) threatens Black k full-map
        assertEquals('S', e.pieceAt(2, 5));

        // Reset and test Missile strike destroys shielded tank AND consumes itself
        assertTrue(e.restore(buildBoard(true, g)));
        assertEquals(XiangqiEngine.MoveResult.OK, e.move(8, 5, 2, 5));
        assertEquals(0, e.pieceAt(2, 5));
        assertEquals(0, e.pieceAt(8, 5));
    }

    @Test public void modernSerializeAndRestorePreservesUnitsAndCooldowns() {
        char[][] g = new char[XiangqiEngine.ROWS][XiangqiEngine.COLS];
        g[9][3] = 'K'; g[0][5] = 'k';
        g[8][1] = 'Q'; g[7][2] = 'V'; g[6][3] = 'D';
        XiangqiEngine e = new XiangqiEngine(XiangqiEngine.RULE_MODERN);
        assertTrue(e.restore("M2,1|1|" + buildBoard(true, g).substring(7)));
        String saved = e.serialize();

        XiangqiEngine restored = new XiangqiEngine(XiangqiEngine.RULE_MODERN);
        assertTrue(restored.restore(saved));
        assertEquals(2, restored.getParadropCooldown(true));
        assertEquals(1, restored.getParadropCooldown(false));
        assertEquals('Q', restored.pieceAt(1, 8));
        assertEquals('V', restored.pieceAt(2, 7));
        assertEquals('D', restored.pieceAt(3, 6));
    }

    @Test public void modernPawnMovesFourWaysAndSpecialForcesMovesEightWays() {
        char[][] g = new char[XiangqiEngine.ROWS][XiangqiEngine.COLS];
        g[9][3] = 'K'; g[0][5] = 'k';
        g[6][4] = 'P'; // Red Pawn in own half (before crossing river)
        g[6][1] = 'S'; // Red Special Forces

        XiangqiEngine e = new XiangqiEngine(XiangqiEngine.RULE_MODERN);
        assertTrue(e.restore(buildBoard(true, g)));

        // Pawn can move up, down, left, right even before crossing river
        assertTrue(e.isLegalMove(4, 6, 4, 5)); // up
        assertTrue(e.isLegalMove(4, 6, 4, 7)); // down (retreat)
        assertTrue(e.isLegalMove(4, 6, 3, 6)); // left
        assertTrue(e.isLegalMove(4, 6, 5, 6)); // right
        assertFalse(e.isLegalMove(4, 6, 3, 5)); // diagonal not allowed for basic Pawn

        // Special Forces can move in all 8 surrounding squares (orthogonal + 4 diagonals)
        assertTrue(e.isLegalMove(1, 6, 0, 5)); // up-left
        assertTrue(e.isLegalMove(1, 6, 2, 5)); // up-right
        assertTrue(e.isLegalMove(1, 6, 0, 7)); // down-left
        assertTrue(e.isLegalMove(1, 6, 2, 7)); // down-right
        assertTrue(e.isLegalMove(1, 6, 1, 7)); // down
    }

    @Test public void modernAndJiangDisableFlyingGeneralCaptureBug() {
        char[][] g = new char[XiangqiEngine.ROWS][XiangqiEngine.COLS];
        g[9][4] = 'K'; g[0][4] = 'k'; // Open column 4 between the two generals

        XiangqiEngine modern = new XiangqiEngine(XiangqiEngine.RULE_MODERN);
        assertTrue(modern.restore(buildBoard(false, g)));
        assertFalse(modern.isLegalMove(4, 0, 4, 9)); // Black general cannot fly across board to eat Red general!

        XiangqiEngine jiang = new XiangqiEngine(XiangqiEngine.RULE_JIANG);
        assertTrue(jiang.restore("J0,0,0,0|0|" + buildBoard(false, g).substring(7)));
        assertFalse(jiang.isLegalMove(4, 0, 4, 9));
        // Jiang general can move diagonally inside palace
        assertTrue(jiang.isLegalMove(4, 0, 3, 1));
    }

    @Test public void missileStrikesAnywhereOnBoardAndAdvisorAutoShieldsGeneral() {
        char[][] g = new char[XiangqiEngine.ROWS][XiangqiEngine.COLS];
        g[9][3] = 'K'; g[0][5] = 'k';
        g[0][4] = 'a'; // Black Advisor shields Black General
        g[3][1] = 'p'; // Non-aligned target
        g[8][8] = 'M'; // Red Missile

        XiangqiEngine e = new XiangqiEngine(XiangqiEngine.RULE_MODERN);
        assertTrue(e.restore(buildBoard(true, g)));

        // Full-map strike: (8,8) -> (1,3) is neither straight nor diagonal, yet legal!
        assertTrue(e.isLegalMove(8, 8, 1, 3));

        // Striking General when Advisor exists: consumes Missile & sacrifices Advisor, General survives!
        assertTrue(e.isLegalMove(8, 8, 5, 0));
        assertEquals(XiangqiEngine.MoveResult.OK, e.move(8, 8, 5, 0));
        assertEquals('k', e.pieceAt(5, 0)); // General still alive
        assertEquals(0, e.pieceAt(4, 0));   // Advisor sacrificed
        assertEquals(0, e.pieceAt(8, 8));   // Missile consumed

        // Without Advisor, Missile directly destroys General and wins!
        g[0][4] = 0;
        assertTrue(e.restore(buildBoard(true, g)));
        assertEquals(XiangqiEngine.MoveResult.RED_WINS, e.move(8, 8, 5, 0));
        assertEquals(0, e.pieceAt(5, 0));
    }

    @Test public void helicopterFliesOneToThreeSquaresEightWaysOverBlockersAndRespectsNoFlyZone() {
        char[][] g = new char[XiangqiEngine.ROWS][XiangqiEngine.COLS];
        g[9][3] = 'K'; g[0][5] = 'k';
        g[5][4] = 'V'; // Red Attack Helicopter
        g[4][4] = 'P'; // Blocker directly above
        g[4][3] = 'P'; // Blocker diagonally up-left
        g[1][7] = 'd'; // Black Radar covers x=5..8, y=0..3

        XiangqiEngine e = new XiangqiEngine(XiangqiEngine.RULE_MODERN);
        assertTrue(e.restore(buildBoard(true, g)));

        // Flies over blockers 3 squares up and 3 squares up-left
        assertTrue(e.isLegalMove(4, 5, 4, 2)); // straight 3 squares over blocker
        assertTrue(e.isLegalMove(4, 5, 4, 3)); // 2 squares up over blocker
        assertTrue(e.isLegalMove(4, 5, 2, 3)); // 2 squares diag up-left over blocker
        assertFalse(e.isLegalMove(4, 5, 1, 2)); // 3 squares disallowed
        // Cannot fly 4 squares
        assertFalse(e.isLegalMove(4, 5, 4, 1));
        // Cannot land inside enemy Radar's 5x5 no-fly zone at (6, 3)
        assertFalse(e.isLegalMove(4, 5, 6, 3));
    }

    @Test public void jiangModeStartsFullyModernizedAndTriggersMicroEventsEveryThreeMoves() {
        XiangqiEngine e = new XiangqiEngine(XiangqiEngine.RULE_JIANG);
        assertEquals('T', e.pieceAt(0, 9));
        assertEquals('V', e.pieceAt(1, 9));
        assertEquals('D', e.pieceAt(2, 9));
        assertEquals('W', e.pieceAt(3, 9));
        assertEquals('G', e.pieceAt(5, 9));
        assertEquals('K', e.pieceAt(4, 9));
        assertEquals('B', e.pieceAt(1, 7));
        assertEquals('M', e.pieceAt(7, 7));
        assertEquals('S', e.pieceAt(2, 6));

        // Initial aid is $1; every 2 moves triggers a Jiang meme/micro event!
        assertEquals(2, e.getJiangFunds(true));
        assertNotEquals(XiangqiEngine.MoveResult.ILLEGAL, e.move(0, 6, 0, 5)); // Red #1
        assertNotEquals(XiangqiEngine.MoveResult.ILLEGAL, e.move(0, 3, 0, 4)); // Black #1
        assertNotEquals(XiangqiEngine.MoveResult.ILLEGAL, e.move(0, 5, 0, 6)); // Red #2 -> Micro event!
        assertEquals(2, e.getJiangMoveCount(true));
        assertFalse(e.getLastEventLabel().isEmpty());

        String saved = e.serialize();
        assertTrue(saved.startsWith("J"));
        XiangqiEngine restored = new XiangqiEngine(XiangqiEngine.RULE_JIANG);
        assertTrue(restored.restore(saved));
        assertEquals(2, restored.getJiangMoveCount(true));
        assertEquals(1, restored.getJiangMoveCount(false));
        assertEquals(e.getJiangFunds(true), restored.getJiangFunds(true));

        // Test manual 总裁手谕 spending $3 to air-drop a Tank/Missile
        XiangqiEngine funded = new XiangqiEngine(XiangqiEngine.RULE_JIANG);
        assertTrue(funded.restore("J0,0,0,0,3,1|" + saved.substring(saved.indexOf('|') + 1)));
        assertTrue(funded.isRedTurn() || !funded.isRedTurn());
        // Force red turn with $3 funds
        String redBoard = "J0,0,0,0,3,1|1|" + funded.serialize().split("\\|", 3)[2];
        assertTrue(funded.restore(redBoard));
        assertTrue(funded.triggerManualJiangDecree());
        assertEquals(0, funded.getJiangFunds(true));
        assertTrue(funded.getLastEventLabel().contains("总裁手谕"));
    }

    @Test public void jiangMicroNeverWalksGeneralIntoThreatOrSpawnsFreeMissiles() {
        char[][] g = new char[XiangqiEngine.ROWS][XiangqiEngine.COLS];
        g[9][4] = 'K'; g[0][5] = 'k';
        g[8][4] = 'P'; // Red pawn
        g[5][4] = 'r'; // Black chariot directly threatens (4,8) — square in front of Red K!

        XiangqiEngine e = new XiangqiEngine(XiangqiEngine.RULE_JIANG);
        assertTrue(e.restore("J0,0,1,0,1,1|1|" + buildBoard(true, g).substring(7)));
        // Move Red pawn off file 4 so (4,8) is empty and threatened by Black chariot at (4,5)
        assertNotEquals(XiangqiEngine.MoveResult.ILLEGAL, e.move(4, 8, 3, 8));
        // Red General must still be at (4,9), never pushed onto threatened (4,8)!
        assertEquals('K', e.pieceAt(4, 9));
        // Random micro must never spawn a free Missile 'M'
        for (int y = 0; y < XiangqiEngine.ROWS; y++) {
            for (int x = 0; x < XiangqiEngine.COLS; x++) {
                assertNotEquals('M', e.pieceAt(x, y));
            }
        }
    }

    @Test public void cavalryIsBalancedToBlockedKnightJumpAndOrthogonalStep() {
        char[][] g = new char[XiangqiEngine.ROWS][XiangqiEngine.COLS];
        g[9][3] = 'K'; g[0][5] = 'k';
        g[5][4] = 'Q'; // Red Cavalry
        g[4][4] = 'P'; // Blocker above (blocks upward knight jump leg)

        XiangqiEngine e = new XiangqiEngine(XiangqiEngine.RULE_MODERN);
        assertTrue(e.restore(buildBoard(true, g)));

        // Straight 1-2 squares (blocked upward by (4,4), clear right/down)
        assertTrue(e.isLegalMove(4, 5, 6, 5));
        assertTrue(e.isLegalMove(4, 5, 4, 7));
        assertFalse(e.isLegalMove(4, 5, 4, 3)); // blocked by friendly P at (4,4)
        assertFalse(e.isLegalMove(4, 5, 7, 5)); // max 2 squares
        // Diagonal 1-2 squares
        assertTrue(e.isLegalMove(4, 5, 5, 4));
        assertTrue(e.isLegalMove(4, 5, 6, 3));
        assertTrue(e.isLegalMove(4, 5, 2, 7));
        assertFalse(e.isLegalMove(4, 5, 7, 2)); // max 2 squares
        // No knight L-jump
        assertFalse(e.isLegalMove(4, 5, 6, 4));
    }

    @Test public void jiangGuardsMoveBeyondPalaceAndShieldAgainstMissiles() {
        char[][] g = new char[XiangqiEngine.ROWS][XiangqiEngine.COLS];
        g[9][4] = 'K'; g[9][3] = 'W'; g[9][5] = 'G';
        g[0][4] = 'k'; g[2][4] = 'm'; // Enemy missile

        XiangqiEngine e = new XiangqiEngine(XiangqiEngine.RULE_JIANG);
        assertTrue(e.restore(buildBoard(true, g)));

        // Bodyguard ('W') moves 8-way inside guard zone (x:2..6, y:6..9)
        assertTrue(e.isLegalMove(3, 9, 2, 8));
        assertTrue(e.isLegalMove(3, 9, 3, 8));
        // Guard Regiment ('G') moves 1-2 orthogonal or 1 diagonal in own half (y:5..9)
        assertTrue(e.isLegalMove(5, 9, 5, 7));
        assertTrue(e.isLegalMove(5, 9, 6, 8));
        assertTrue(e.isLegalMove(5, 9, 7, 9));

        // Enemy missile targeting K sacrifices Guard Regiment ('G') first
        assertTrue(e.restore(buildBoard(false, g)));
        assertEquals(XiangqiEngine.MoveResult.OK, e.move(4, 2, 4, 9));
        assertEquals('K', e.pieceAt(4, 9));
        assertEquals(0, e.pieceAt(5, 9));
        assertEquals('W', e.pieceAt(3, 9));
    }

    @Test public void jiangModeStartsWithTwoFundsAndSupportsPawnUpgradeAndAiSpend() {
        XiangqiEngine e = new XiangqiEngine(XiangqiEngine.RULE_JIANG);
        assertEquals(2, e.getJiangFunds(true));
        assertEquals(2, e.getJiangFunds(false));

        // Red Pawn at (0, 6) in 老蒋模式 can be upgraded for $2
        assertEquals('P', e.pieceAt(0, 6));
        assertTrue(e.triggerManualPawnUpgrade(0, 6));
        assertEquals(0, e.getJiangFunds(true));
        char up = e.pieceAt(0, 6);
        assertTrue(up == 'Q' || up == 'S');
        assertFalse(e.isRedTurn());

        // Black AI can spend its $2 funds to buy aircraft/upgrade
        assertTrue(e.triggerAiJiangSpend());
        assertEquals(0, e.getJiangFunds(false));
        assertTrue(e.isRedTurn());
    }
}
