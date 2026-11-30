package algorithms;

import models.Process;

/**
 * Tier 3: aging. Raises the priority of processes waiting in Tier 2 so they
 * cannot starve.
 * A lower number means a higher priority.
 * Effective Priority = Initial Priority - floor(waiting time in Tier 2 /
 * interval)
 */
public class Tier3Aging {

    public static final int DEFAULT_INTERVAL = 4;

    private final int interval;

    public Tier3Aging() {
        this(DEFAULT_INTERVAL);
    }

    public Tier3Aging(int interval) {
        if (interval < 1)
            throw new IllegalArgumentException("aging interval must be >= 1");
        this.interval = interval;
    }

    public int getInterval() {
        return interval;
    }

    // how many priority levels the process has gained after waiting `waited` units
    public int boost(int waited) {
        return Math.max(0, waited) / interval;
    }

    public int effectivePriority(int basePriority, int waited) {
        return basePriority - boost(waited);
    }

    // The aging line printed for each waiting process, in the PDF's format
    public String describe(Process p, int enteredAt, int now) {
        int waited = now - enteredAt;
        int boost = boost(waited);
        int eff = effectivePriority(p.getPriority(), waited);

        String line = p.getName() + ": Waited from T=" + enteredAt + " to T=" + now
                + " (" + waited + " units).";
        if (waited > 0) {
            line += " Aging: ⌊" + waited + "/" + interval + "⌋ = " + boost
                    + ". Effective Priority = " + p.getPriority() + " − " + boost + " = " + eff;
        } else {
            line += " Effective Priority = " + eff;
        }
        return line;
    }
}