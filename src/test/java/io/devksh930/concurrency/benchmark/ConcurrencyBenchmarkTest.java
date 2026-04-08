package io.devksh930.concurrency.benchmark;

import io.devksh930.concurrency.domain.ReservationStrategy;
import io.devksh930.concurrency.strategy.MySqlRowLockReservationStrategy;
import io.devksh930.concurrency.strategy.RedisLockReservationStrategy;
import io.devksh930.concurrency.strategy.SlotUniqueReservationStrategy;
import io.devksh930.concurrency.support.ConcurrentExecutor;
import io.devksh930.concurrency.support.IntegrationTestSupport;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("benchmark")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ConcurrencyBenchmarkTest extends IntegrationTestSupport {

    private static final int CONCURRENCY = 64;
    private static final int WARMUP_ROUNDS = 1;
    private static final int MEASURED_ROUNDS = 5;

    @Autowired
    private MySqlRowLockReservationStrategy rowLockStrategy;

    @Autowired
    private RedisLockReservationStrategy redisLockStrategy;

    @Autowired
    private SlotUniqueReservationStrategy slotUniqueStrategy;

    @BeforeAll
    void initRooms() {
        seedRooms(200);
    }

    @Test
    void runAllScenariosAndPrintReport() {
        List<ReservationStrategy> strategies = List.of(rowLockStrategy, redisLockStrategy, slotUniqueStrategy);
        List<BenchmarkMetrics> results = new ArrayList<>();

        for (BenchmarkScenario scenario : BenchmarkScenario.defaults()) {
            for (ReservationStrategy strategy : strategies) {
                for (int w = 0; w < WARMUP_ROUNDS; w++) {
                    clearReservations();
                    ConcurrentExecutor.ExecutionSummary warmup = ConcurrentExecutor.execute(
                        strategy, scenario.commands(), CONCURRENCY
                    );
                    assertCounts(scenario, strategy, warmup);
                }

                List<ConcurrentExecutor.ExecutionSummary> measured = new ArrayList<>(MEASURED_ROUNDS);
                for (int r = 0; r < MEASURED_ROUNDS; r++) {
                    clearReservations();
                    ConcurrentExecutor.ExecutionSummary run = ConcurrentExecutor.execute(
                        strategy, scenario.commands(), CONCURRENCY
                    );
                    assertCounts(scenario, strategy, run);
                    measured.add(run);
                }

                results.add(BenchmarkMetrics.aggregate(scenario.name(), strategy.name(), measured));
            }
        }

        System.out.println();
        System.out.println("=== Concurrency Benchmark Results (concurrency=" + CONCURRENCY + ", rounds=" + MEASURED_ROUNDS + ") ===");
        System.out.println("| Scenario | Strategy | Total (avg) | TPS | p50 | p95 | p99 |");
        System.out.println("|---|---|---:|---:|---:|---:|---:|");
        for (BenchmarkMetrics metric : results) {
            System.out.println(metric.toMarkdownRow());
        }
        System.out.println();
    }

    private static void assertCounts(BenchmarkScenario scenario,
                                     ReservationStrategy strategy,
                                     ConcurrentExecutor.ExecutionSummary summary) {
        assertThat(summary.errorCount())
            .as("strategy=%s scenario=%s errors=%s", strategy.name(), scenario.name(), summary.errorSamples())
            .isZero();
        assertThat(summary.successCount())
            .as("strategy=%s scenario=%s success", strategy.name(), scenario.name())
            .isEqualTo(scenario.expectedSuccess());
        assertThat(summary.conflictCount())
            .as("strategy=%s scenario=%s conflict", strategy.name(), scenario.name())
            .isEqualTo(scenario.expectedConflict());
    }
}
