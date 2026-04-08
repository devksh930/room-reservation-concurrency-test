package io.devksh930.concurrency.repository;

import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

@Repository
public class ReservationSlotRepository {

    private final JdbcTemplate jdbcTemplate;

    public ReservationSlotRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void batchInsert(long placeId, long roomId, byte[] reservationId, List<LocalDateTime> slotStartTimes) {
        jdbcTemplate.batchUpdate(
            """
            INSERT INTO room_reservation_slot (place_id, room_id, slot_start_at, room_reservation_id)
            VALUES (?, ?, ?, ?)
            """,
            new BatchPreparedStatementSetter() {
                @Override
                public void setValues(PreparedStatement ps, int index) throws SQLException {
                    ps.setLong(1, placeId);
                    ps.setLong(2, roomId);
                    ps.setTimestamp(3, Timestamp.valueOf(slotStartTimes.get(index)));
                    ps.setBytes(4, reservationId);
                }

                @Override
                public int getBatchSize() {
                    return slotStartTimes.size();
                }
            }
        );
    }

    public long countAll() {
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM room_reservation_slot", Long.class);
        return count == null ? 0L : count;
    }
}
