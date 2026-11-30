package output;

import models.Process;

import java.util.*;
import java.util.function.Function;

public class MatrixLogger {

    // "P2 (remaining: 7, Priority: 3)"
    private String fmt(Process p, Function<Process, Integer> priorityOf) {
        return p.getName() + " (remaining: " + p.getRemaining()
                + ", Priority: " + priorityOf.apply(p) + ")";
    }

    private String fmtList(List<Process> list, Function<Process, Integer> priorityOf) {
        if (list.isEmpty())
            return "[Empty]";
        StringJoiner sj = new StringJoiner(", ", "[", "]");
        for (Process p : list)
            sj.add(fmt(p, priorityOf));
        return sj.toString();
    }

    // One row per time step. running = null when the CPU is idle or switching
    // context.
    public void logStep(int time, Process running,
            List<Process> tier1, List<Process> tier2,
            Function<Process, Integer> tier2PriorityOf) {
        String who = (running == null) ? "-" : running.getName();
        System.out.println("T=" + time + " | " + who
                + " | Tier 1: " + fmtList(tier1, Process::getPriority)
                + " | Tier 2: " + fmtList(tier2, tier2PriorityOf));
    }

    // "Context switch saves P1 and loads P2"
    public void logContextSwitch(int time, Process from, Process to) {
        String msg = (from == null)
                ? "Context switch loads " + to.getName()
                : "Context switch saves " + from.getName() + " and loads " + to.getName();
        System.out.println("T=" + time + " | " + msg);
    }

    // The line itself is built by Tier3Aging.describe(...)
    public void logAging(String line) {
        System.out.println(line);
    }
}