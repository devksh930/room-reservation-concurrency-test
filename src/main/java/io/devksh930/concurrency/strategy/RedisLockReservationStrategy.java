package io.devksh930.concurrency.strategy;

import io.devksh930.concurrency.config.RedisLockProperties;
import io.devksh930.concurrency.domain.ReservationCommand;
import io.devksh930.concurrency.domain.ReservationResult;
import io.devksh930.concurrency.domain.ReservationStrategy;
import io.devksh930.concurrency.repository.ReservationRepository;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.concurrent.TimeUnit;

/**
 * Redisson 분산 락으로 룸 단위 진입을 직렬화한 뒤 트랜잭션을 수행하는 전략이다.
 * 트랜잭션 커밋이 완료된 이후에 락을 해제하도록 락 경계를 트랜잭션 바깥에 둔다.
 */
@Service
public class RedisLockReservationStrategy implements ReservationStrategy {

    private static final String LOCK_KEY_PREFIX = "lock:room:";

    private final RedissonClient redissonClient;
    private final RedisLockProperties properties;
    private final ReservationRepository reservationRepository;
    private final TransactionTemplate transactionTemplate;

    public RedisLockReservationStrategy(RedissonClient redissonClient,
                                        RedisLockProperties properties,
                                        ReservationRepository reservationRepository,
                                        TransactionTemplate transactionTemplate) {
        this.redissonClient = redissonClient;
        this.properties = properties;
        this.reservationRepository = reservationRepository;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public String name() {
        return "redis-lock";
    }

    @Override
    public ReservationResult reserve(ReservationCommand command) {
        RLock lock = redissonClient.getLock(LOCK_KEY_PREFIX + command.roomId());
        boolean acquired;
        try {
            acquired = lock.tryLock(properties.waitTimeMs(), properties.leaseTimeMs(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while acquiring Redis lock for room " + command.roomId(), e);
        }

        if (!acquired) {
            throw new IllegalStateException("Failed to acquire Redis lock for room " + command.roomId());
        }

        try {
            ReservationResult result = transactionTemplate.execute(status -> {
                if (reservationRepository.existsOverlapping(command)) {
                    return ReservationResult.CONFLICT;
                }
                reservationRepository.insert(command);
                return ReservationResult.SUCCESS;
            });
            return result == null ? ReservationResult.CONFLICT : result;
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }
}
