package com.example.wearboardgames;

import static org.junit.Assert.*;

import java.util.Random;
import org.junit.Test;

public class Game2048EngineTest {
    private static final class FixedRandom extends Random {
        private static final long serialVersionUID = 1L;
        @Override public int nextInt(int bound) { return 0; }
        @Override public float nextFloat() { return 0f; }
    }

    @Test public void invalidRestoreIsAtomic() {
        Game2048Engine engine = new Game2048Engine(new FixedRandom());
        String before = engine.serialize();
        assertFalse(engine.restore("0,3,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0"));
        assertEquals(before, engine.serialize());
    }

    @Test public void mergeUpdatesScoreAndBoard() {
        Game2048Engine engine = new Game2048Engine(new FixedRandom());
        assertTrue(engine.restore("0,2,2,0,0,0,0,0,0,0,0,0,0,0,0,0,0"));
        Game2048Engine.MoveFrame frame = engine.move(3);
        assertTrue(frame.changed);
        assertEquals(4, frame.scoreGain);
        assertEquals(4, engine.getScore());
        assertEquals(4, engine.valueAt(0, 0));
    }

    @Test public void restoreRejectsNegativeScoreAndNonPowerOfTwoTile() {
        Game2048Engine engine = new Game2048Engine(new FixedRandom());
        assertFalse(engine.restore("-1,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0"));
        assertFalse(engine.restore("0,6,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0"));
    }

    @Test public void supports5x5And6x6BoardsAndRoundTripRestore() {
        for (int sz : new int[]{3, 5, 6}) {
            Game2048Engine engine = new Game2048Engine(sz, new FixedRandom());
            assertEquals(sz, engine.getSize());
            StringBuilder sb = new StringBuilder("S").append(sz).append(",12");
            for (int i = 0; i < sz * sz; i++) {
                sb.append(',').append(i == 0 || i == 1 ? 4 : 0);
            }
            assertTrue(engine.restore(sb.toString()));
            Game2048Engine.MoveFrame frame = engine.move(3);
            assertTrue(frame.changed);
            assertEquals(8, frame.scoreGain);
            assertEquals(20, engine.getScore());
            assertEquals(8, engine.valueAt(0, 0));

            String saved = engine.serialize();
            assertTrue(saved.startsWith("S" + sz + ",20,"));
            Game2048Engine restored = new Game2048Engine(new FixedRandom());
            assertTrue(restored.restore(saved));
            assertEquals(sz, restored.getSize());
            assertEquals(20, restored.getScore());
            assertEquals(8, restored.valueAt(0, 0));
        }
    }
}
