package algorithms;

import models.Process;

import java.util.*;

/**
 * Tier 2: non-preemptive priority queue.
 * The next process is the one with the lowest effective priority (after Tier 3
 * aging).
 * Ties go to the process that entered Tier 2 first.
 */
public class Tier2Queue {

    private final List<Process> queue = new ArrayList<>();
    private final Map<Process, Integer> enteredAt = new HashMap<>();
    private final Tier3Aging aging;

    public Tier2Queue() {
        this(new Tier3Aging());
    }

    public Tier2Queue(Tier3Aging aging) {
        this.aging = aging;
    }

    // time = the moment of demotion, which is when aging starts
    public void add(Process p, int time) {
        queue.add(p);
        enteredAt.put(p, time);
    }

    public boolean isEmpty() {
        return queue.isEmpty();
    }

    public int size() {
        return queue.size();
    }

    // copy, so callers (the logger) cannot modify the real queue
    public List<Process> snapshot() {
        return new ArrayList<>(queue);
    }

    public int enteredAt(Process p) {
        return enteredAt.get(p);
    }

    public int waited(Process p, int now) {
        return now - enteredAt.get(p);
    }

    public int effectivePriority(Process p, int now) {
        return aging.effectivePriority(p.getPriority(), waited(p, now));
    }

    public Process pickNext(int now) {
        if (queue.isEmpty())
            return null;
        Process best = null;
        for (Process p : queue) {
            if (best == null || effectivePriority(p, now) < effectivePriority(best, now))
                best = p; // strict '<' keeps the earliest entry on ties
        }
        queue.remove(best);
        enteredAt.remove(best);
        return best;
    }
}