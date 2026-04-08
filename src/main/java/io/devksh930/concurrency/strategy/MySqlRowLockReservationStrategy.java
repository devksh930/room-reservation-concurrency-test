package io.devksh930.concurrency.strategy;

import io.devksh930.concurrency.domain.ReservationCommand;
import io.devksh930.concurrency.domain.ReservationResult;
import io.devksh930.concurrency.domain.ReservationStrategy;
import io.devksh930.concurrency.repository.ReservationRepository;
import io.devksh930.concurrency.repository.RoomRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 대상 룸 행에 SELECT ... FOR UPDATE 배타 잠금을 걸어
 * 같은 룸의 예약 트랜잭션을 직렬화하는 전략이다.
 */
@Service
public class MySqlRowLockReservationStrategy implements ReservationStrategy {

    private final RoomRepository roomRepository;
    private final ReservationRepository reservationRepository;
    private final TransactionTemplate transactionTemplate;

    public MySqlRowLockReservationStrategy(RoomRepository roomRepository,
                                           ReservationRepository reservationRepository,
                                           TransactionTemplate transactionTemplate) {
        this.roomRepository = roomRepository;
        this.reservationRepository = reservationRepository;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public String name() {
        return "mysql-row-lock";
    }

    @Override
    public ReservationResult reserve(ReservationCommand command) {
        ReservationResult result = transactionTemplate.execute(status -> {
            roomRepository.lockById(command.roomId());
            if (reservationRepository.existsOverlapping(command)) {
                return ReservationResult.CONFLICT;
            }
            reservationRepository.insert(command);
            return ReservationResult.SUCCESS;
        });
        return result == null ? ReservationResult.CONFLICT : result;
    }
}
