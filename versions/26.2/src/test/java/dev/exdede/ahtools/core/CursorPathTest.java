package dev.exdede.ahtools.core;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CursorPathTest {
    private static final float SPOT = CursorPath.LANDING_SPREAD + 0.01f;

    private static CursorPath aimed(float x, float y, long availableMs) {
        CursorPath path = new CursorPath(0f, 0f);
        path.aim(x, y, 1000L, availableMs, new Random(3));
        return path;
    }

    @Test
    void startsWhereItWasAndLandsInsideTheTarget() {
        CursorPath path = aimed(100f, 40f, 400L);
        assertEquals(0f, path.x(1000L), 0.001f);
        assertEquals(0f, path.y(1000L), 0.001f);
        assertEquals(100f, path.x(1400L), SPOT);
        assertEquals(40f, path.y(1400L), SPOT);
    }

    @Test
    void arrivesBeforeTheClickEvenWhenTheWaitIsShort() {
        CursorPath path = aimed(160f, 80f, 200L);
        long arrived = 1000L + 200L - CursorPath.REST_MS;
        assertEquals(path.x(5000L), path.x(arrived), 0.001f);
        assertEquals(path.y(5000L), path.y(arrived), 0.001f);
    }

    @Test
    void aNearTargetTakesLessTimeThanAFarOne() {
        CursorPath near = aimed(18f, 0f, 600L);
        CursorPath far = aimed(160f, 0f, 600L);
        assertEquals(near.x(5000L), near.x(1180L), 0.001f);
        assertTrue(far.x(1180L) < far.x(5000L) - 1f);
    }

    @Test
    void bendsAwayFromTheStraightLine() {
        CursorPath path = aimed(160f, 0f, 600L);
        float furthest = 0f;
        for (long t = 1000L; t < 1600L; t += 10L) furthest = Math.max(furthest, Math.abs(path.y(t)));
        assertTrue(furthest > 3f, "flew dead straight: " + furthest);
    }

    @Test
    void withNoTimeLeftItIsAlreadyThere() {
        CursorPath path = aimed(100f, 40f, 0L);
        assertEquals(100f, path.x(1000L), SPOT);
    }

    @Test
    void aNewTargetStartsFromWhereverTheCursorIs() {
        CursorPath path = aimed(160f, 0f, 600L);
        float midX = path.x(1150L);
        float midY = path.y(1150L);
        path.aim(0f, 90f, 1150L, 400L, new Random(4));
        assertEquals(midX, path.x(1150L), 0.001f);
        assertEquals(midY, path.y(1150L), 0.001f);
    }
}
