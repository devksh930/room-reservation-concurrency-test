package io.devksh930.concurrency.concurrency;

import io.devksh930.concurrency.domain.ReservationCommand;
import io.devksh930.concurrency.repository.ReservationRepository;
import io.devksh930.concurrency.strategy.NoLockReservationStrategy;
import io.devksh930.concurrency.support.ConcurrentExecutor;
import io.devksh930.concurrency.support.IntegrationTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class NoLockConcurrencyTest extends IntegrationTestSupport {

    private static final LocalDateTime BASE = LocalDateTime.of(2026, 4, 8, 10, 0);

    @Autowired
    private NoLockReservationStrategy noLockReservationStrategy;

    @Autowired
    private ReservationRepository reservationRepository;

    @BeforeEach
    void setUp() {
        seedRooms(10);
        clearReservations();
    }

    @Test
    void concurrentRequestsWithoutLockProduceDuplicateReservations() {
        List<ReservationCommand> commands = IntStream.rangeClosed(1, 50)
            .mapToObj(userId -> new ReservationCommand(userId, 1L, BASE, BASE.plusMinutes(30)))
            .toList();

        ConcurrentExecutor.ExecutionSummary summary = ConcurrentExecutor.execute(noLockReservationStrategy, commands, 50);

        assertThat(summary.errorCount()).isZero();
        assertThat(summary.successCount()).isGreaterThan(1L);
        assertThat(reservationRepository.countByRoomId(1L)).isEqualTo(summary.successCount());
    }
}
