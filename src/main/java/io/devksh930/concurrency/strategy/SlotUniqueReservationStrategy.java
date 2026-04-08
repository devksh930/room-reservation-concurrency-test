package io.devksh930.concurrency.strategy;

import io.devksh930.concurrency.domain.ReservationCommand;
import io.devksh930.concurrency.domain.ReservationResult;
import io.devksh930.concurrency.domain.ReservationStrategy;
import io.devksh930.concurrency.domain.TimeSlotSplitter;
import io.devksh930.concurrency.repository.ReservationRepository;
import io.devksh930.concurrency.repository.ReservationSlotRepository;
import io.devksh930.concurrency.repository.RoomRepository;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.locks.LockSupport;

/**
 * 예약 구간을 30분 슬롯으로 전개해 PRIMARY KEY (room_id, slot_start_at) 제약으로
 * 저장 단계에서 중복을 차단하는 전략이다.
 * 다중 슬롯 동시 경합 시 InnoDB 중복 키 검사 과정에서 데드락이 발생하면,
 * 이미 겹치는 예약이 커밋되었는지 확인한 뒤 없을 때만 짧은 지터 후 재시도한다.
 */
@Service
public class SlotUniqueReservationStrategy implements ReservationStrategy {

    private static final int MAX_DEADLOCK_RETRIES = 8;

    private final RoomRepository roomRepository;
    private final ReservationRepository reservationRepository;
    private final ReservationSlotRepository reservationSlotRepository;
    private final TransactionTemplate transactionTemplate;

    public SlotUniqueReservationStrategy(RoomRepository roomRepository,
                                         ReservationRepository reservationRepository,
                                         ReservationSlotRepository reservationSlotRepository,
                                         TransactionTemplate transactionTemplate) {
        this.roomRepository = roomRepository;
        this.reservationRepository = reservationRepository;
        this.reservationSlotRepository = reservationSlotRepository;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public String name() {
        return "slot-unique";
    }

    @Override
    public ReservationResult reserve(ReservationCommand command) {
        List<LocalDateTime> slots = TimeSlotSplitter.split(command.startAt(), command.endAt());
        for (int attempt = 1; attempt <= MAX_DEADLOCK_RETRIES; attempt++) {
            try {
                ReservationResult result = transactionTemplate.execute(status -> {
                    long placeId = roomRepository.findPlaceId(command.roomId());
                    byte[] reservationId = reservationRepository.insert(command);
                    reservationSlotRepository.batchInsert(placeId, command.roomId(), reservationId, slots);
                    return ReservationResult.SUCCESS;
                });
                return result == null ? ReservationResult.CONFLICT : result;
            } catch (DuplicateKeyException e) {
                return ReservationResult.CONFLICT;
            } catch (CannotAcquireLockException e) {
                if (reservationRepository.existsOverlapping(command)) {
                    return ReservationResult.CONFLICT;
                }
                if (attempt == MAX_DEADLOCK_RETRIES) {
                    throw e;
                }
                long backoffMs = ThreadLocalRandom.current().nextLong(2L, 6L * attempt);
                LockSupport.parkNanos(backoffMs * 1_000_000L);
            }
        }
        return ReservationResult.CONFLICT;
    }
}
