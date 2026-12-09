package com.yudish.flight.fx;

/**
 * Deterministic procedural terrain elevation and runway layout shared
 * between the JavaFX 3D TriangleMesh world and landing/collision physics.
 */
public final class TerrainHeightMap {

    public static final double RUNWAY_HALF_WIDTH = 16.0;
    public static final double RUNWAY_Z_START = -40.0;
    public static final double RUNWAY_Z_END = 340.0;

    private TerrainHeightMap() {}

    /**
     * Returns terrain height (>= 0 meters) at world (x, z).
     * Leaves a flat valley corridor around the airport runway.
     */
    public static double heightAt(double x, double z) {
        double hills =
                Math.sin(x * 0.005) * Math.cos(z * 0.005) * 30.0
                + Math.sin(x * 0.012 + 1.1) * Math.sin(z * 0.010 - 0.6) * 14.0
                + Math.cos((x + z) * 0.019) * 4.5;

        double ridgeRaw = 1.0 - Math.abs(Math.sin(x * 0.0024 + Math.cos(z * 0.0026)));
        double mountains = Math.pow(ridgeRaw, 3.0) * 135.0;

        double rawHeight = Math.max(0.0, hills + mountains + 6.0);

        // Smoothly flatten the airport runway corridor
        double dx = Math.max(0.0, Math.abs(x) - 38.0);
        double dz = Math.max(0.0, Math.abs(z - 150.0) - 240.0);
        double dist = Math.hypot(dx, dz);
        double t = Math.min(1.0, Math.max(0.0, dist / 150.0));
        double smooth = t * t * (3.0 - 2.0 * t);

        return rawHeight * smooth;
    }

    /**
     * Returns true when the aircraft is aligned over the flat airport runway strip.
     */
    public static boolean isOnRunway(double x, double z) {
        return Math.abs(x) <= RUNWAY_HALF_WIDTH + 4.0
                && z >= RUNWAY_Z_START - 10.0
                && z <= RUNWAY_Z_END + 10.0;
    }
}
