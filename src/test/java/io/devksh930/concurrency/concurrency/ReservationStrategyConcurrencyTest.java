package io.devksh930.concurrency.concurrency;

import io.devksh930.concurrency.domain.ReservationCommand;
import io.devksh930.concurrency.domain.ReservationStrategy;
import io.devksh930.concurrency.repository.ReservationRepository;
import io.devksh930.concurrency.strategy.MySqlRowLockReservationStrategy;
import io.devksh930.concurrency.strategy.RedisLockReservationStrategy;
import io.devksh930.concurrency.strategy.SlotUniqueReservationStrategy;
import io.devksh930.concurrency.support.ConcurrentExecutor;
import io.devksh930.concurrency.support.IntegrationTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ReservationStrategyConcurrencyTest extends IntegrationTestSupport {

    private static final LocalDateTime BASE = LocalDateTime.of(2026, 4, 8, 10, 0);

    @Autowired
    private MySqlRowLockReservationStrategy rowLockStrategy;

    @Autowired
    private RedisLockReservationStrategy redisLockStrategy;

    @Autowired
    private SlotUniqueReservationStrategy slotUniqueStrategy;

    @Autowired
    private ReservationRepository reservationRepository;

    @BeforeEach
    void setUp() {
        seedRooms(100);
        clearReservations();
    }

    Stream<ReservationStrategy> strategies() {
        return Stream.of(rowLockStrategy, redisLockStrategy, slotUniqueStrategy);
    }

    @ParameterizedTest(name = "[{0}] 동일 룸·동일 시간대 100건 동시 요청 시 정확히 1건만 성공")
    @MethodSource("strategies")
    void sameRoomSameSlot_allowsExactlyOneReservation(ReservationStrategy strategy) {
        List<ReservationCommand> commands = IntStream.rangeClosed(1, 100)
            .mapToObj(userId -> new ReservationCommand(userId, 1L, BASE, BASE.plusMinutes(30)))
            .toList();

        ConcurrentExecutor.ExecutionSummary summary = ConcurrentExecutor.execute(strategy, commands, 64);

        assertThat(summary.errorCount()).as("errors: %s", summary.errorSamples()).isZero();
        assertThat(summary.successCount()).isEqualTo(1L);
        assertThat(summary.conflictCount()).isEqualTo(99L);
        assertThat(reservationRepository.countByRoomId(1L)).isEqualTo(1L);
    }

    @ParameterizedTest(name = "[{0}] 동일 룸·부분 겹침(10:00~11:00 vs 10:30~11:30) 60건 동시 요청 시 1건만 성공")
    @MethodSource("strategies")
    void sameRoomPartialOverlap_allowsExactlyOneReservation(ReservationStrategy strategy) {
        List<ReservationCommand> commands = new ArrayList<>();
        for (int i = 1; i <= 60; i++) {
            LocalDateTime start = (i % 2 == 0) ? BASE : BASE.plusMinutes(30);
            commands.add(new ReservationCommand(i, 1L, start, start.plusHours(1)));
        }

        ConcurrentExecutor.ExecutionSummary summary = ConcurrentExecutor.execute(strategy, commands, 60);

        assertThat(summary.errorCount()).as("errors: %s", summary.errorSamples()).isZero();
        assertThat(summary.successCount()).isEqualTo(1L);
        assertThat(summary.conflictCount()).isEqualTo(59L);
        assertThat(reservationRepository.countByRoomId(1L)).isEqualTo(1L);
    }

    @ParameterizedTest(name = "[{0}] 동일 룸·서로 다른 30분 슬롯 50건 동시 요청 시 전부 성공")
    @MethodSource("strategies")
    void sameRoomDifferentSlots_allowsAllReservations(ReservationStrategy strategy) {
        List<ReservationCommand> commands = IntStream.range(0, 50)
            .mapToObj(i -> {
                LocalDateTime start = BASE.plusMinutes(i * 30L);
                return new ReservationCommand(i + 1L, 1L, start, start.plusMinutes(30));
            })
            .toList();

        ConcurrentExecutor.ExecutionSummary summary = ConcurrentExecutor.execute(strategy, commands, 50);

        assertThat(summary.errorCount()).as("errors: %s", summary.errorSamples()).isZero();
        assertThat(summary.successCount()).isEqualTo(50L);
        assertThat(summary.conflictCount()).isZero();
        assertThat(reservationRepository.countByRoomId(1L)).isEqualTo(50L);
    }

    @ParameterizedTest(name = "[{0}] 서로 다른 50개 룸·동일 시간대 동시 요청 시 전부 성공")
    @MethodSource("strategies")
    void differentRoomsSameSlot_allowsAllReservations(ReservationStrategy strategy) {
        List<ReservationCommand> commands = IntStream.rangeClosed(1, 50)
            .mapToObj(roomId -> new ReservationCommand(roomId, roomId, BASE, BASE.plusMinutes(30)))
            .toList();

        ConcurrentExecutor.ExecutionSummary summary = ConcurrentExecutor.execute(strategy, commands, 50);

        assertThat(summary.errorCount()).as("errors: %s", summary.errorSamples()).isZero();
        assertThat(summary.successCount()).isEqualTo(50L);
        assertThat(summary.conflictCount()).isZero();
        assertThat(reservationRepository.countAll()).isEqualTo(50L);
    }
}
