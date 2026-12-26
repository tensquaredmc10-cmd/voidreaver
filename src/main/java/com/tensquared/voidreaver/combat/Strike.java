package com.tensquared.voidreaver.combat;

/**
 * One blow inside a {@link Move}. No Minecraft classes here on purpose: tools/sim runs this exact code outside the game
 * to prove that every blow lands on a player who does nothing and misses one who uses the listed counter.
 *
 * @param windup ticks from the previous blow (or from the start of the move) until this one lands
 * @param shape  how the hit area looks
 * @param range  reach in blocks, measured from the boss
 * @param width  ARC: half angle in degrees. LINE: half width in blocks. RING/COLUMN/IMPACT: unused
 * @param hearts hearts lost by a player in full Protection IV netherite (see {@link Damage#raw})
 * @param lock   the boss stops turning this many ticks before the blow lands: this is the dodge
 * @param lunge  blocks travelled forward during the last ticks of the windup
 * @param flags  see the constants below
 */
public record Strike(int windup, Shape shape, double range, double width, double hearts, int lock, double lunge, int flags) {
    public enum Shape {
        /** A sweep in front of the boss. */ ARC,
        /** A straight cut, thrust or dash along where the boss faces. */ LINE,
        /** Everything around the boss, but only at ankle height: jump. */ RING,
        /** A rising blow: hits what is above the boss, not what stands on the ground. */ COLUMN,
        /** A circle at a marked spot. */ IMPACT,
        /** No direct hit: spawns something (blades, clones, zones, a shockwave). */ CAST
    }

    public static final int FEINT = 1, UNBLOCKABLE = 2, BREAKS_SHIELD = 4, LETHAL = 8, GRAB = 16, PULL = 32, HEAVY = 64;

    public static Strike arc(int windup, double range, double halfAngle, double hearts, int lock, double lunge) {
        return new Strike(windup, Shape.ARC, range, halfAngle, hearts, lock, lunge, 0);
    }

    public static Strike line(int windup, double range, double halfWidth, double hearts, int lock, double lunge) {
        return new Strike(windup, Shape.LINE, range, halfWidth, hearts, lock, lunge, 0);
    }

    public static Strike ring(int windup, double range, double hearts) {
        return new Strike(windup, Shape.RING, range, 180, hearts, 0, 0, 0);
    }

    public static Strike cast(int windup) {
        return new Strike(windup, Shape.CAST, 0, 0, 0, 0, 0, 0);
    }

    /** A throw: the aim is fixed {@code lock} ticks before the release. */
    public static Strike toss(int windup, int lock) {
        return new Strike(windup, Shape.CAST, 0, 0, 0, lock, 0, 0);
    }

    public static Strike feint(int windup) {
        return new Strike(windup, Shape.CAST, 0, 0, 0, 0, 0, FEINT);
    }

    public static Strike column(int windup, double range, double hearts) {
        return new Strike(windup, Shape.COLUMN, range, 0, hearts, 0, 0, HEAVY);
    }

    public static Strike impact(int windup, double radius, double hearts, int lock) {
        return new Strike(windup, Shape.IMPACT, radius, 0, hearts, lock, 0, 0);
    }

    public Strike with(int extra) {
        return new Strike(windup, shape, range, width, hearts, lock, lunge, flags | extra);
    }

    public boolean has(int flag) {
        return (flags & flag) != 0;
    }

    /**
     * Does this blow touch a player?
     *
     * @param yaw      boss facing in Minecraft degrees (0 = +Z)
     * @param dx,dy,dz player feet minus the blow's origin (the boss, or the marked spot for IMPACT)
     * @param airborne the player's feet are clear of the ground
     */
    public boolean hits(double yaw, double dx, double dy, double dz, double halfBody, double height, boolean airborne) {
        double flat = Math.sqrt(dx * dx + dz * dz);
        switch (shape) {
            case CAST:
                return false;
            case RING:
                return flat <= range + halfBody && !airborne && dy < 1.2 && dy + height > -1.0;
            case COLUMN:
                return flat <= range + halfBody && dy > 1.0 && dy < 10.0;
            case IMPACT:
                return flat <= range + halfBody && dy < 3.0 && dy + height > -1.5;
            case ARC: {
                if (flat > range + halfBody || dy > 3.2 || dy + height < -0.5) return false;
                if (flat < 0.7) return true;
                double grace = Math.toDegrees(Math.asin(Math.min(1, halfBody / flat)));
                return Math.abs(wrap(Math.toDegrees(Math.atan2(-dx, dz)) - yaw)) <= width + grace;
            }
            case LINE: {
                double r = Math.toRadians(yaw), fx = -Math.sin(r), fz = Math.cos(r);
                double along = dx * fx + dz * fz, across = Math.abs(dx * fz - dz * fx);
                return along >= -0.4 && along <= range + halfBody && across <= width + halfBody && dy < 3.6 && dy + height > -0.5;
            }
        }
        return false;
    }

    public static double wrap(double deg) {
        deg %= 360;
        if (deg >= 180) deg -= 360;
        if (deg < -180) deg += 360;
        return deg;
    }
}
