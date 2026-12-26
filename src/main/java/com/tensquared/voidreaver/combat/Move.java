package com.tensquared.voidreaver.combat;

import static com.tensquared.voidreaver.combat.Strike.*;

import java.util.List;

/**
 * Every attack of The Last Executioner. All timings are in ticks (20 = 1 second). tools/art reads this file too, so the
 * animations always land their blows on the same tick as the damage.
 */
public enum Move {
    //            animation        phase group             weight range     cooldown  recover (punish window), blows...
    // ---- Phase 1: Duel
    THREE_CUT("three_cut", 1, Group.NORMAL, 10, 0, 6.0, 40, 20,
            arc(12, 4.4, 26, 3, 5, 1.0), arc(10, 4.4, 23, 3, 6, 0.8), arc(14, 4.0, 100, 3, 3, 0.0).with(HEAVY)),
    HEADSMAN_CHAIN("headsman_chain", 1, Group.NORMAL, 8, 0, 6.0, 110, 26,
            arc(12, 4.4, 26, 3, 5, 1.0), arc(10, 4.4, 23, 3, 6, 0.8), arc(10, 4.4, 23, 3, 6, 0.8),
            line(16, 5.0, 0.8, 3, 6, 0.8), arc(14, 4.0, 100, 3, 3, 0.0).with(HEAVY)),
    FALSE_SWING("false_swing", 1, Group.NORMAL, 7, 0, 5.5, 90, 18,
            feint(10), arc(12, 4.0, 80, 3, 3, 0.0).with(HEAVY)),
    DASH_SLASH("dash_slash", 1, Group.NORMAL, 8, 5.0, 9.5, 70, 18,
            line(14, 10.0, 1.0, 4, 5, 9.0).with(HEAVY)),
    GRAB("grab", 1, Group.NORMAL, 6, 0, 5.0, 160, 28,
            arc(16, 3.0, 24, 5, 7, 2.0).with(Strike.GRAB | UNBLOCKABLE)),
    PARRY_STANCE("parry_stance", 1, Group.NORMAL, 6, 0, 7.0, 200, 22,
            cast(10), cast(30)),
    // ---- Phase 2: Hunt
    VANISH_STRIKE("vanish_strike", 2, Group.NORMAL, 9, 0, 40.0, 160, 24,
            arc(14, 4.0, 60, 5, 3, 0.0).with(HEAVY)),
    RETURNING_BLADES("returning_blades", 2, Group.NORMAL, 8, 5.0, 20.0, 130, 18,
            toss(12, 3)),
    SHADOW_CLONES("shadow_clones", 2, Group.NORMAL, 6, 0, 30.0, 340, 20,
            cast(16)),
    LOW_REAP("low_reap", 2, Group.NORMAL, 8, 0, 4.5, 80, 20,
            ring(13, 4.6, 4).with(HEAVY)),
    // ---- Phase 3: Execution
    FAST_CHAIN("fast_chain", 3, Group.NORMAL, 11, 0, 6.0, 60, 16,
            arc(10, 4.2, 18, 3, 6, 0.7), arc(10, 4.2, 23, 3, 6, 0.6), arc(10, 4.2, 23, 3, 6, 0.4), arc(12, 3.5, 100, 3, 3, 0.0).with(HEAVY)),
    ARENA_SHOCKWAVE("arena_shockwave", 3, Group.NORMAL, 8, 0, 40.0, 180, 22,
            cast(16).with(HEAVY)),
    SHADOW_ZONES("shadow_zones", 3, Group.NORMAL, 7, 0, 40.0, 420, 10,
            cast(14)),
    MARKED_EXECUTION("marked_execution", 3, Group.LETHAL, 7, 0, 40.0, 520, 25,
            line(40, 18.0, 1.1, 0, 7, 16.0).with(LETHAL | UNBLOCKABLE | HEAVY)),
    // ---- Phase 4: Last Breath
    FINAL_VERDICT("final_verdict", 4, Group.LETHAL, 8, 0, 24.0, 400, 20,
            impact(28, 2.7, 0, 13).with(LETHAL | UNBLOCKABLE | HEAVY)),
    // ---- Punishers: only used when the player asks for it
    SNAP_THROW("snap_throw", 1, Group.PUNISHER, 0, 0, 40.0, 70, 10,
            toss(12, 5)),
    CHAIN_PULL("chain_pull", 1, Group.PUNISHER, 0, 6.0, 17.0, 120, 18,
            line(14, 18.0, 0.55, 2, 6, 0.0).with(PULL), arc(12, 4.4, 28, 3, 5, 0.6)),
    GUARD_BREAKER("guard_breaker", 1, Group.PUNISHER, 0, 0, 5.0, 100, 22,
            line(15, 4.4, 0.8, 3, 6, 1.0).with(BREAKS_SHIELD | UNBLOCKABLE | HEAVY)),
    PILLAR_CLEAVE("pillar_cleave", 1, Group.PUNISHER, 0, 0, 14.0, 80, 20,
            impact(16, 2.2, 4, 10).with(HEAVY)),
    RISING_UPPERCUT("rising_uppercut", 1, Group.PUNISHER, 0, 0, 6.0, 40, 24,
            column(12, 2.6, 5));

    public enum Group { NORMAL, LETHAL, PUNISHER }

    public static final Move[] ALL = values();

    public final String animation;
    public final int phase, weight, cooldown, recover;
    public final double minRange, maxRange;
    public final Group group;
    public final List<Strike> strikes;

    Move(String animation, int phase, Group group, int weight, double minRange, double maxRange, int cooldown, int recover, Strike... strikes) {
        this.animation = animation;
        this.phase = phase;
        this.group = group;
        this.weight = weight;
        this.minRange = minRange;
        this.maxRange = maxRange;
        this.cooldown = cooldown;
        this.recover = recover;
        this.strikes = List.of(strikes);
    }

    /** Ticks until the last blow lands. */
    public int activeTicks() {
        int n = 0;
        for (Strike s : strikes) n += s.windup();
        return n;
    }

    public boolean lethal() {
        return group == Group.LETHAL;
    }

    public static Move byId(int id) {
        return id < 0 || id >= ALL.length ? null : ALL[id];
    }
}
