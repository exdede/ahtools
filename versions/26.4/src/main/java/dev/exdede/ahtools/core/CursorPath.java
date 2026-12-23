package dev.exdede.ahtools.core;

import java.util.Random;

/**
 * Where the drawn restock cursor is at a given moment. Purely what the player
 * sees: it has no say in when or what the restock clicks. The path bows a
 * little, speeds up and slows down, and lands somewhere near the middle of
 * the slot rather than dead on it.
 */
public final class CursorPath {
    /** How far from the middle of a slot the cursor may land, on each axis. */
    public static final float LANDING_SPREAD = 3f;
    /** How long the cursor rests on a slot before the click, in milliseconds. */
    public static final long REST_MS = 40L;

    private static final long BASE_TRAVEL_MS = 90L;
    private static final float MS_PER_PIXEL = 2f;
    /** The sideways bow, as a share of the distance travelled. */
    private static final float MIN_BEND = 0.08f;
    private static final float MAX_BEND = 0.18f;

    private float fromX;
    private float fromY;
    private float controlX;
    private float controlY;
    private float toX;
    private float toY;
    private long startMillis;
    private long travelMillis;

    public CursorPath(float x, float y) {
        fromX = controlX = toX = x;
        fromY = controlY = toY = y;
    }

    /**
     * Heads for a new target from wherever the cursor is now.
     *
     * @param availableMillis the time until the click; the cursor always
     *                        arrives at least {@link #REST_MS} before it
     */
    public void aim(float targetX, float targetY, long nowMillis, long availableMillis, Random rng) {
        float x = x(nowMillis);
        float y = y(nowMillis);
        fromX = x;
        fromY = y;
        toX = targetX + spread(rng);
        toY = targetY + spread(rng);

        float dx = toX - fromX;
        float dy = toY - fromY;
        float distance = (float) Math.sqrt(dx * dx + dy * dy);
        float bend = MIN_BEND + rng.nextFloat() * (MAX_BEND - MIN_BEND);
        if (rng.nextBoolean()) bend = -bend;
        controlX = (fromX + toX) / 2f - dy * bend;
        controlY = (fromY + toY) / 2f + dx * bend;

        startMillis = nowMillis;
        long wanted = BASE_TRAVEL_MS + (long) (distance * MS_PER_PIXEL);
        travelMillis = Math.max(0L, Math.min(wanted, availableMillis - REST_MS));
    }

    public float x(long nowMillis) { return along(fromX, controlX, toX, nowMillis); }

    public float y(long nowMillis) { return along(fromY, controlY, toY, nowMillis); }

    private float along(float from, float control, float to, long nowMillis) {
        float t = travelMillis <= 0L ? 1f
            : Math.max(0f, Math.min(1f, (nowMillis - startMillis) / (float) travelMillis));
        float eased = t * t * (3f - 2f * t);
        float left = 1f - eased;
        return left * left * from + 2f * left * eased * control + eased * eased * to;
    }

    private static float spread(Random rng) {
        return (rng.nextFloat() * 2f - 1f) * LANDING_SPREAD;
    }
}
