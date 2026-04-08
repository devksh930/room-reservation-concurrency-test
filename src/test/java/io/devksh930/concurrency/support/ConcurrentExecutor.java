package io.devksh930.concurrency.support;

import io.devksh930.concurrency.domain.ReservationCommand;
import io.devksh930.concurrency.domain.ReservationResult;
import io.devksh930.concurrency.domain.ReservationStrategy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class ConcurrentExecutor {

    private ConcurrentExecutor() {
    }

    public static ExecutionSummary execute(ReservationStrategy strategy,
                                           List<ReservationCommand> commands,
                                           int threadPoolSize) {
        int workerCount = Math.min(commands.size(), threadPoolSize);
        CountDownLatch ready = new CountDownLatch(workerCount);
        CountDownLatch start = new CountDownLatch(1);

        try (ExecutorService executor = Executors.newFixedThreadPool(workerCount)) {
            List<Future<TaskOutcome>> futures = new ArrayList<>(commands.size());
            for (int i = 0; i < commands.size(); i++) {
                ReservationCommand command = commands.get(i);
                boolean participateInBarrier = i < workerCount;
                futures.add(executor.submit(() -> {
                    if (participateInBarrier) {
                        ready.countDown();
                        start.await();
                    } else {
                        start.await();
                    }

                    long startedAt = System.nanoTime();
                    try {
                        ReservationResult result = strategy.reserve(command);
                        return new TaskOutcome(result, System.nanoTime() - startedAt, null);
                    } catch (Exception e) {
                        return new TaskOutcome(null, System.nanoTime() - startedAt, rootCauseSummary(e));
                    }
                }));
            }

            ready.await();
            long wallStart = System.nanoTime();
            start.countDown();

            long success = 0;
            long conflict = 0;
            long error = 0;
            long[] latencies = new long[commands.size()];
            List<String> errorSamples = new ArrayList<>();

            for (int i = 0; i < futures.size(); i++) {
                TaskOutcome outcome = futures.get(i).get();
                latencies[i] = outcome.latencyNanos();
                if (outcome.error() != null) {
                    error++;
                    if (errorSamples.size() < 5) {
                        errorSamples.add(outcome.error());
                    }
                } else if (outcome.result() == ReservationResult.SUCCESS) {
                    success++;
                } else {
                    conflict++;
                }
            }
            long wallNanos = System.nanoTime() - wallStart;
            Arrays.sort(latencies);
            return new ExecutionSummary(commands.size(), success, conflict, error, wallNanos, latencies, errorSamples);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Concurrent execution interrupted", e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("Concurrent execution failed", e);
        }
    }

    private static String rootCauseSummary(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return current.getClass().getSimpleName() + ": " + current.getMessage();
    }

    private record TaskOutcome(ReservationResult result, long latencyNanos, String error) {
    }

    public record ExecutionSummary(
        int totalCount,
        long successCount,
        long conflictCount,
        long errorCount,
        long wallNanos,
        long[] sortedLatenciesNanos,
        List<String> errorSamples
    ) {
        public double wallMillis() {
            return wallNanos / 1_000_000.0;
        }

        public double tps() {
            return totalCount / (wallNanos / 1_000_000_000.0);
        }

        public double percentileMillis(double percentile) {
            if (sortedLatenciesNanos.length == 0) {
                return 0.0;
            }
            int index = (int) Math.ceil((percentile / 100.0) * sortedLatenciesNanos.length) - 1;
            int clamped = Math.max(0, Math.min(index, sortedLatenciesNanos.length - 1));
            return sortedLatenciesNanos[clamped] / 1_000_000.0;
        }
    }
}
