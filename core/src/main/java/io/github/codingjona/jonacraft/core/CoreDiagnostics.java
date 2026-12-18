package io.github.codingjona.jonacraft.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Bounded, read-only snapshot for commands and future HUD adapters. */
public final class CoreDiagnostics {
    public static final int MAX_MODULE_ROWS = 16;
    private CoreDiagnostics() {}

    public static List<String> describe(TickScheduler scheduler) {
        var metrics = scheduler.metrics();
        var modules = scheduler.moduleMetrics();
        List<String> lines = new ArrayList<>();
        lines.add("JonaCraft Core: pending=" + metrics.pending() + " accepted=" + metrics.accepted()
                + " executed=" + metrics.executed() + " rejected=" + metrics.rejected()
                + " canceled=" + metrics.canceled() + " failed=" + metrics.failed()
                + " lastTickNs=" + metrics.lastTickNanos());
        modules.entrySet().stream()
                .sorted(Comparator.<java.util.Map.Entry<String, TickScheduler.ModuleMetrics>>
                        comparingLong(entry -> entry.getValue().totalNanos()).reversed()
                        .thenComparing(java.util.Map.Entry::getKey))
                .limit(MAX_MODULE_ROWS)
                .forEach(entry -> {
                    var m = entry.getValue();
                    lines.add(entry.getKey() + ": pending=" + m.pending() + " executed=" + m.executed()
                            + " rejected=" + m.rejected() + " canceled=" + m.canceled()
                            + " failed=" + m.failed() + " totalNs=" + m.totalNanos()
                            + " maxNs=" + m.maxNanos());
                });
        if (modules.size() > MAX_MODULE_ROWS)
            lines.add("Additional modules omitted: " + (modules.size() - MAX_MODULE_ROWS));
        return List.copyOf(lines);
    }
}
