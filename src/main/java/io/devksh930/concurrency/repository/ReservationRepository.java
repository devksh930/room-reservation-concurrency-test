package io.devksh930.concurrency.repository;

import com.github.f4b6a3.uuid.UuidCreator;
import io.devksh930.concurrency.domain.ReservationCommand;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.nio.ByteBuffer;
import java.sql.Timestamp;
import java.util.UUID;

@Repository
public class ReservationRepository {

    private final JdbcTemplate jdbcTemplate;

    public ReservationRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public boolean existsOverlapping(ReservationCommand command) {
        Boolean exists = jdbcTemplate.queryForObject(
            """
            SELECT EXISTS(
                SELECT 1
                FROM room_reservation
                WHERE room_id = ?
                  AND start_at < ?
                  AND end_at > ?
            )
            """,
            Boolean.class,
            command.roomId(),
            Timestamp.valueOf(command.endAt()),
            Timestamp.valueOf(command.startAt())
        );
        return Boolean.TRUE.equals(exists);
    }

    public byte[] insert(ReservationCommand command) {
        byte[] id = toBytes(UuidCreator.getTimeOrderedEpoch());
        jdbcTemplate.update(
            """
            INSERT INTO room_reservation (id, room_id, user_id, start_at, end_at)
            VALUES (?, ?, ?, ?, ?)
            """,
            id,
            command.roomId(),
            command.userId(),
            Timestamp.valueOf(command.startAt()),
            Timestamp.valueOf(command.endAt())
        );
        return id;
    }

    public long countByRoomId(long roomId) {
        Long count = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM room_reservation WHERE room_id = ?",
            Long.class,
            roomId
        );
        return count == null ? 0L : count;
    }

    public long countAll() {
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM room_reservation", Long.class);
        return count == null ? 0L : count;
    }

    private static byte[] toBytes(UUID uuid) {
        return ByteBuffer.allocate(16)
            .putLong(uuid.getMostSignificantBits())
            .putLong(uuid.getLeastSignificantBits())
            .array();
    }
}
