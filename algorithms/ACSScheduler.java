package algorithms;

import models.Process;
import output.MatrixLogger;

import java.util.*;

public class ACSScheduler {

    // One bar of the Gantt chart: a process name, "CS" or "IDLE"
    public static class Segment {
        public final String label;
        public final int start;
        public int end;

        public Segment(String label, int start, int end) {
            this.label = label;
            this.start = start;
            this.end = end;
        }
    }

    private final Tier1Queue tier1;
    private final Tier2Queue tier2;
    private final Tier3Aging aging;
    private final MatrixLogger log = new MatrixLogger();
    private final List<Process> pending;
    private final List<Segment> timeline = new ArrayList<>();
    private final int cs;

    private int time = 0;
    private int nextArrival = 0;
    private boolean rowLogged = false;

    public ACSScheduler(List<Process> processes, int quantum, int cs) {
        this(processes, quantum, cs, Tier3Aging.DEFAULT_INTERVAL);
    }

    public ACSScheduler(List<Process> processes, int quantum, int cs, int agingInterval) {
        this.tier1 = new Tier1Queue(quantum);
        this.aging = new Tier3Aging(agingInterval);
        this.tier2 = new Tier2Queue(aging);
        this.cs = cs;
        this.pending = new ArrayList<>(processes);
        // stable sort: input order breaks arrival ties
        pending.sort(Comparator.comparingInt(Process::getArrival));
    }

    public List<Segment> getTimeline() {
        return timeline;
    }

    // ---------------------------------------------------------------- helpers

    private void admit() {
        while (nextArrival < pending.size() && pending.get(nextArrival).getArrival() <= time)
            tier1.add(pending.get(nextArrival++));
    }

    private Map<Process, Integer> effMap(List<Process> t2) {
        Map<Process, Integer> eff = new HashMap<>();
        for (Process q : t2)
            eff.put(q, tier2.effectivePriority(q, time));
        return eff;
    }

    private void addSegment(String label, int start, int end) {
        if (end <= start)
            return;
        Segment prev = timeline.isEmpty() ? null : timeline.get(timeline.size() - 1);
        if (prev != null && label.equals("IDLE") && prev.label.equals("IDLE") && prev.end == start)
            prev.end = end; // merge consecutive idle units
        else
            timeline.add(new Segment(label, start, end));
    }

    // Advances the clock, printing one matrix row per time unit.
    // The dispatch row is already printed by run(), so the first unit skips its
    // row.
    private void advance(int units, Process running) {
        for (int i = 0; i < units; i++) {
            if (rowLogged) {
                rowLogged = false;
            } else {
                List<Process> t2 = tier2.snapshot();
                log.logStep(time, running, tier1.snapshot(), t2, effMap(t2)::get);
            }
            time++;
            admit();
        }
    }

    // ------------------------------------------------------------------- run

    public void run() {
        int done = 0, n = pending.size();
        Process last = null;
        boolean lastFinished = false;
        admit();

        while (done < n) {
            // snapshot BEFORE picking, so the dispatch row matches the PDF
            List<Process> t1 = tier1.snapshot();
            List<Process> t2 = tier2.snapshot();
            Map<Process, Integer> eff = effMap(t2);

            Process p;
            if (!tier1.isEmpty()) {
                // Tier 1 always has precedence when the CPU is free
                p = tier1.poll();
            } else if (!tier2.isEmpty()) {
                // Tier 3: print the aging line of every waiting process, then pick
                if (t2.size() > 1)
                    for (Process q : t2)
                        log.logAging(aging.describe(q, tier2.enteredAt(q), time));
                p = tier2.pickNext(time);
            } else {
                // CPU idle
                log.logStep(time, null, t1, t2, eff::get);
                addSegment("IDLE", time, time + 1);
                time++;
                admit();
                last = null;
                continue;
            }

            boolean fromTier1 = t1.contains(p);
            boolean switching = last != null && last != p;
            int csUnits = switching ? cs : 0;

            if (switching && cs > 0)
                log.logContextSwitch(time, lastFinished ? null : last, p);
            log.logStep(time, csUnits > 0 ? null : p, t1, t2, eff::get);
            rowLogged = true;

            // context switch
            int csStart = time;
            advance(csUnits, null);
            addSegment("CS", csStart, time);

            // response time starts counting when the process first gets the CPU (after CS)
            if (p.getStartTime() < 0)
                p.setStartTime(time);

            // Tier 1: one quantum at most. Tier 2: non-preemptive, runs to completion.
            int slice = fromTier1 ? tier1.sliceFor(p) : p.getRemaining();
            int runStart = time;
            advance(slice, p);
            addSegment(p.getName(), runStart, time);
            p.setRemaining(p.getRemaining() - slice);

            if (p.getRemaining() == 0) {
                p.setFinishTime(time);
                done++;
                lastFinished = true;
            } else if (tier1.shouldDemote(p)) {
                tier2.add(p, time); // demotion: aging starts now
                lastFinished = false;
            }
            last = p;
        }

        // final row, like the PDF: both tiers empty
        log.logStep(time, null, tier1.snapshot(), tier2.snapshot(), Process::getPriority);
    }
}