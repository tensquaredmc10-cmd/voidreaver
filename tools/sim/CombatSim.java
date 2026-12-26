import com.tensquared.voidreaver.combat.*;
import java.util.*;

/**
 * Plays every direct attack against three kinds of player, outside the game, using the mod's real timing and hit code:
 *   idle    - stands still (every blow must land, or the attack is a dud)
 *   counter - reacts 5 ticks (0.25 s) after each cue with the listed counter (no blow may land, or it is unfair)
 *   circle  - holds sprint-strafe the whole time without watching (should NOT beat everything)
 * Run: tools/sim/run.sh
 */
public class CombatSim {
    static final double SPRINT = 0.2806, WALK = 0.2158;
    enum Policy { IDLE, COUNTER, CIRCLE }

    static class P { double x, y, z, vy; boolean air() { return y > 0.35; } }

    public static void main(String[] a) {
        int bad = 0;
        System.out.printf("%-18s %-6s %-9s %-9s %s%n", "move", "blows", "idle", "counter", "blind circling");
        for (Move m : Move.ALL) {
            boolean direct = m.strikes.stream().anyMatch(s -> s.shape() != Strike.Shape.CAST);
            if (!direct || m == Move.RISING_UPPERCUT) continue;
            int blows = (int) m.strikes.stream().filter(s -> s.shape() != Strike.Shape.CAST).count();
            int idleMin = 99, counterMax = 0, circleMax = 0;
            for (double d = Math.max(2.0, m.minRange); d <= Math.min(m.maxRange, m == Move.MARKED_EXECUTION ? 14 : m.maxRange) - (m.maxRange < 8 ? 2.0 : 0) && !(m == Move.VANISH_STRIKE && d > 2.5); d += 0.25)
                for (int side = -1; side <= 1; side += 2) {
                    idleMin = Math.min(idleMin, run(m, Policy.IDLE, d, side));
                    counterMax = Math.max(counterMax, run(m, Policy.COUNTER, d, side));
                    circleMax = Math.max(circleMax, run(m, Policy.CIRCLE, d, side));
                }
            boolean ok = idleMin >= 1 && counterMax == 0;
            if (!ok) bad++;
            System.out.printf("%-18s %-6d %-9s %-9s %s %s%n", m.animation, blows, idleMin + " hit", counterMax + " hit", circleMax + " hit", ok ? "" : "  <-- FIX");
        }
        // shockwave: a ring at 0.75 blocks per tick, jump when it is close
        for (double r0 = 3; r0 <= 28; r0 += 5) {
            P p = new P(); p.x = r0; int hit = 0; double r = 1; boolean jumped = false;
            for (int t = 0; t < 60; t++) { double pr = r; r += 0.75; if (!jumped && r0 - r < 1.6 ) { p.vy = 0.42; jumped = true; } step(p); if (pr <= r0 + 0.3 && r >= r0 - 0.3 && !p.air()) hit++; }
            if (hit > 0) { bad++; System.out.println("shockwave cannot be jumped at " + r0); }
        }
        for (double h : new double[]{2, 2.5, 3, 4, 5}) if (Math.abs(Damage.afterNetherite(Damage.raw(h)) - h * 2) > 0.01) bad++;
        System.out.println(bad == 0 ? "RESULT=OK" : "RESULT=" + bad + " PROBLEMS");
        if (bad > 0) System.exit(1);
    }

    static void step(P p) { p.y = Math.max(0, p.y + p.vy); p.vy = (p.vy - 0.08) * 0.98; if (p.y == 0 && p.vy < 0) p.vy = 0; }

    static int run(Move m, Policy pol, double dist, int side) {
        double bx = 0, bz = 0, yaw = 0; // boss faces +z, the player starts in front of it
        P p = new P(); p.z = dist; int hits = 0; double mx = 0, mz = 0;
        for (int i = 0; i < m.strikes.size(); i++) {
            Strike s = m.strikes.get(i);
            for (int t = 1; t <= s.windup(); t++) {
                int left = s.windup() - t;
                double dx = p.x - bx, dz = p.z - bz, flat = Math.max(1e-6, Math.hypot(dx, dz));
                yaw = Facing.turn(yaw, Facing.yawTo(dx, dz), Facing.turnRate(s, i, left));
                if (s.shape() == Strike.Shape.IMPACT && left >= s.lock()) { mx = p.x; mz = p.z; }
                double r = Math.toRadians(yaw), fx = -Math.sin(r), fz = Math.cos(r);
                if (s.lunge() > 0 && left < Facing.LUNGE_TICKS && s.shape() == Strike.Shape.ARC) { bx += fx * s.lunge() / Facing.LUNGE_TICKS; bz += fz * s.lunge() / Facing.LUNGE_TICKS; }
                // ---- the player
                double sx = -dz / flat * side, sz = dx / flat * side; // sideways
                if (pol == Policy.CIRCLE) { p.x += sx * SPRINT; p.z += sz * SPRINT; }
                if (pol == Policy.COUNTER) {
                    boolean reacting = i > 0 || t > 5;
                    if (reacting) switch (s.shape()) {
                        case RING -> { if (left == 4) p.vy = 0.42; }
                        case IMPACT -> { if (left < s.lock()) { p.x += sx * SPRINT; p.z += sz * SPRINT; } }
                        default -> {
                            boolean wide = s.shape() == Strike.Shape.ARC && s.width() >= 60;
                            if (wide) { double v = m == Move.VANISH_STRIKE ? SPRINT : WALK; p.x += dx / flat * v; p.z += dz / flat * v; } // back off (or raise a shield)
                            else if (left <= Math.max(7, s.lock())) { p.x += sx * SPRINT; p.z += sz * SPRINT; }
                        }
                    }
                }
                step(p);
            }
            boolean im = s.shape() == Strike.Shape.IMPACT;
            if (s.hits(yaw, p.x - (im ? mx : bx), p.y, p.z - (im ? mz : bz), 0.3, 1.8, p.air())) {
                hits++;
                if (s.has(Strike.PULL)) { double q = Math.toRadians(yaw); p.x = bx - Math.sin(q) * 2.6; p.z = bz + Math.cos(q) * 2.6; }
            }
        }
        return hits;
    }
}
