package com.silverenchant.listener;

import java.util.UUID;

/** A single wearer, freshly sampled. Unknown ground must never count as airborne. */
public final class LandingSequence {
    private static final int MAX_SAMPLE_GAP = 6;
    private static final double MIN_DESCENT = 0.10;
    private UUID world;
    private int lastTick;
    private double apex, previousY;
    private boolean airborne;

    public void clear() { world = null; airborne = false; }

    public boolean observe(UUID dimension, int tick, double y, LandingSurface.Contact contact) {
        if (dimension == null || !Double.isFinite(y) || contact == null || contact == LandingSurface.Contact.UNKNOWN) {
            clear();
            return false;
        }
        boolean contiguous = dimension.equals(world) && tick >= lastTick && tick-lastTick <= MAX_SAMPLE_GAP
                && Math.abs(y-previousY) <= 5.0;
        if (!contiguous) { airborne = false; apex = y; }
        boolean landed = contiguous && airborne && contact == LandingSurface.Contact.SUPPORTED
                && apex-y >= MIN_DESCENT && y < previousY;
        if (contact == LandingSurface.Contact.AIRBORNE) {
            if (!airborne) apex = y;
            else apex = Math.max(apex, y);
            airborne = true;
        } else {
            airborne = false;
        }
        world = dimension;
        lastTick = tick;
        previousY = y;
        return landed;
    }
}
