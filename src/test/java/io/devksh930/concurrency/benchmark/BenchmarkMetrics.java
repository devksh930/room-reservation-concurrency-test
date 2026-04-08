package io.devksh930.concurrency.benchmark;

import io.devksh930.concurrency.support.ConcurrentExecutor;

import java.util.List;

public record BenchmarkMetrics(
    String scenarioName,
    String strategyName,
    double avgWallMs,
    double avgTps,
    double avgP50Ms,
    double avgP95Ms,
    double avgP99Ms
) {

    public static BenchmarkMetrics aggregate(String scenarioName,
                                             String strategyName,
                                             List<ConcurrentExecutor.ExecutionSummary> runs) {
        double avgWall = runs.stream().mapToDouble(ConcurrentExecutor.ExecutionSummary::wallMillis).average().orElse(0);
        double avgTps = runs.stream().mapToDouble(ConcurrentExecutor.ExecutionSummary::tps).average().orElse(0);
        double avgP50 = runs.stream().mapToDouble(r -> r.percentileMillis(50)).average().orElse(0);
        double avgP95 = runs.stream().mapToDouble(r -> r.percentileMillis(95)).average().orElse(0);
        double avgP99 = runs.stream().mapToDouble(r -> r.percentileMillis(99)).average().orElse(0);
        return new BenchmarkMetrics(scenarioName, strategyName, avgWall, avgTps, avgP50, avgP95, avgP99);
    }

    public String toMarkdownRow() {
        return "| %s | `%s` | %.1f ms | %.1f | %.1f ms | %.1f ms | %.1f ms |".formatted(
            scenarioName, strategyName, avgWallMs, avgTps, avgP50Ms, avgP95Ms, avgP99Ms
        );
    }
}
