package com.tensquared.voidreaver.combat;

/** How fast the boss may turn toward its target while winding up. Shared by the game and the simulator. */
public final class Facing {
    private Facing() {}

    /** Ticks at the end of a windup during which the lunge happens. */
    public static final int LUNGE_TICKS = 4;

    public static double turnRate(Strike s, int strikeIndex, int ticksLeft) {
        if (ticksLeft <= s.lock()) return 0;               // committed: this is when you move
        if (s.has(Strike.LETHAL)) return 30;
        return strikeIndex == 0 ? 12 : 9;
    }

    public static double turn(double yaw, double want, double rate) {
        double d = Strike.wrap(want - yaw);
        return yaw + Math.max(-rate, Math.min(rate, d));
    }

    public static double yawTo(double dx, double dz) {
        return Math.toDegrees(Math.atan2(-dx, dz));
    }
}
