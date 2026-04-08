package io.devksh930.concurrency.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class RoomRepository {

    private final JdbcTemplate jdbcTemplate;

    public RoomRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public long findPlaceId(long roomId) {
        Long placeId = jdbcTemplate.queryForObject(
            "SELECT place_id FROM room WHERE id = ?",
            Long.class,
            roomId
        );
        if (placeId == null) {
            throw new IllegalArgumentException("Room not found: " + roomId);
        }
        return placeId;
    }

    public void lockById(long roomId) {
        Long lockedId = jdbcTemplate.queryForObject(
            "SELECT id FROM room WHERE id = ? FOR UPDATE",
            Long.class,
            roomId
        );
        if (lockedId == null) {
            throw new IllegalArgumentException("Room not found: " + roomId);
        }
    }
}
