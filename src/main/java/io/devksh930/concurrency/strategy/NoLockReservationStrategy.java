package io.devksh930.concurrency.strategy;

import io.devksh930.concurrency.domain.ReservationCommand;
import io.devksh930.concurrency.domain.ReservationResult;
import io.devksh930.concurrency.domain.ReservationStrategy;
import io.devksh930.concurrency.repository.ReservationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 동시성 제어 없이 겹침 조회 후 저장하는 기준선 전략이다.
 * 동시 요청 시 두 트랜잭션 모두 빈 시간으로 조회해 중복 예약이 발생한다.
 */
@Service
public class NoLockReservationStrategy implements ReservationStrategy {

    private final ReservationRepository reservationRepository;
    private final TransactionTemplate transactionTemplate;

    public NoLockReservationStrategy(ReservationRepository reservationRepository,
                                     TransactionTemplate transactionTemplate) {
        this.reservationRepository = reservationRepository;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public String name() {
        return "no-lock";
    }

    @Override
    public ReservationResult reserve(ReservationCommand command) {
        ReservationResult result = transactionTemplate.execute(status -> {
            if (reservationRepository.existsOverlapping(command)) {
                return ReservationResult.CONFLICT;
            }
            reservationRepository.insert(command);
            return ReservationResult.SUCCESS;
        });
        return result == null ? ReservationResult.CONFLICT : result;
    }
}
