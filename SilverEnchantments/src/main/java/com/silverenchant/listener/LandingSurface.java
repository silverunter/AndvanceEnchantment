package com.silverenchant.listener;

import org.bukkit.World;
import org.bukkit.util.BoundingBox;

/** Terrain-only observation. Does not trust a player's reported ground flag or load chunks. */
public final class LandingSurface {
    private static final double GAP = 0.045;
    private static final double SINK = 0.004;
    private static final double EDGE = 1.0e-6;
    public enum Contact { SUPPORTED, AIRBORNE, UNKNOWN }
    private LandingSurface() {}

    public static Contact feet(World world, BoundingBox body) {
        if (world == null || body == null || body.getWidthX() <= 0 || body.getWidthX() > 1.0
                || body.getWidthZ() <= 0 || body.getWidthZ() > 1.0) return Contact.UNKNOWN;
        double bottom = body.getMinY();
        if (!Double.isFinite(bottom) || !Double.isFinite(body.getMinX()) || !Double.isFinite(body.getMaxX())
                || !Double.isFinite(body.getMinZ()) || !Double.isFinite(body.getMaxZ())
                || Math.abs(body.getCenterX()) > 30_000_000 || Math.abs(body.getCenterZ()) > 30_000_000
                || bottom < world.getMinHeight() || bottom >= world.getMaxHeight()) return Contact.UNKNOWN;
        int minX = (int) Math.floor(body.getMinX() + EDGE), maxX = (int) Math.floor(body.getMaxX() - EDGE);
        int minZ = (int) Math.floor(body.getMinZ() + EDGE), maxZ = (int) Math.floor(body.getMaxZ() - EDGE);
        // Preflight all touched chunks: a partial footprint is insufficient evidence.
        for (int x=minX; x<=maxX; x++) for (int z=minZ; z<=maxZ; z++)
            if (!world.isChunkLoaded(x >> 4, z >> 4)) return Contact.UNKNOWN;
        // Two layers let fence/wall heads and partial blocks contribute their actual top.
        int top = (int) Math.floor(bottom + SINK);
        for (int x=minX; x<=maxX; x++) for (int z=minZ; z<=maxZ; z++) for (int y=top; y>=top-2; y--) {
            if (y < world.getMinHeight() || y >= world.getMaxHeight()) continue;
            for (var shape : world.getBlockAt(x,y,z).getCollisionShape().getBoundingBoxes()) {
                double face = y + shape.getMaxY();
                if (face < bottom-GAP || face > bottom+SINK) continue;
                if (Math.min(body.getMaxX(), x+shape.getMaxX()) - Math.max(body.getMinX(), x+shape.getMinX()) > EDGE
                        && Math.min(body.getMaxZ(), z+shape.getMaxZ()) - Math.max(body.getMinZ(), z+shape.getMinZ()) > EDGE)
                    return Contact.SUPPORTED;
            }
        }
        return Contact.AIRBORNE;
    }
}
