package com.tensquared.voidreaver.combat;

/** Turns "hearts lost in full Protection IV netherite" into the raw damage number that does exactly that. */
public final class Damage {
    private Damage() {}

    private static final double PROTECTION = 0.36; // four pieces of Protection IV: 64% less

    /** What a hit of {@code raw} damage takes from a player in full Protection IV netherite (armor 20, toughness 12). */
    public static double afterNetherite(double raw) {
        double armor = Math.max(4.0, Math.min(20.0, 20.0 - raw / 5.0));
        return raw * (1.0 - armor / 25.0) * PROTECTION;
    }

    /** The inverse of {@link #afterNetherite}, in hearts. */
    public static float raw(double hearts) {
        double lo = 0, hi = 400, want = hearts * 2;
        for (int i = 0; i < 40; i++) {
            double mid = (lo + hi) / 2;
            if (afterNetherite(mid) < want) lo = mid; else hi = mid;
        }
        return (float) hi;
    }
}
