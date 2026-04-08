package io.devksh930.concurrency.support;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;

import java.sql.PreparedStatement;
import java.sql.SQLException;

@SpringBootTest
public abstract class IntegrationTestSupport {

    private static final int ROOMS_PER_PLACE = 10;

    protected static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4.3")
        .withDatabaseName("concurrency_bench")
        .withUsername("bench")
        .withPassword("bench")
        .withCommand("--innodb_flush_log_at_trx_commit=1", "--sync_binlog=1");

    @SuppressWarnings("resource")
    protected static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.4-alpine")
        .withExposedPorts(6379);

    static {
        MYSQL.start();
        REDIS.start();
    }

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () ->
            MYSQL.getJdbcUrl() + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&rewriteBatchedStatements=true"
        );
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("reservation.redis.host", REDIS::getHost);
        registry.add("reservation.redis.port", () -> REDIS.getMappedPort(6379));
    }

    protected void seedRooms(int roomCount) {
        int placeCount = Math.ceilDiv(roomCount, ROOMS_PER_PLACE);
        jdbcTemplate.batchUpdate(
            "INSERT IGNORE INTO place (id) VALUES (?)",
            new BatchPreparedStatementSetter() {
                @Override
                public void setValues(PreparedStatement ps, int i) throws SQLException {
                    ps.setLong(1, i + 1L);
                }

                @Override
                public int getBatchSize() {
                    return placeCount;
                }
            }
        );

        jdbcTemplate.batchUpdate(
            "INSERT IGNORE INTO room (id, place_id) VALUES (?, ?)",
            new BatchPreparedStatementSetter() {
                @Override
                public void setValues(PreparedStatement ps, int i) throws SQLException {
                    long roomId = i + 1L;
                    long placeId = ((roomId - 1L) / ROOMS_PER_PLACE) + 1L;
                    ps.setLong(1, roomId);
                    ps.setLong(2, placeId);
                }

                @Override
                public int getBatchSize() {
                    return roomCount;
                }
            }
        );
    }

    protected void clearReservations() {
        jdbcTemplate.execute("DELETE FROM room_reservation_slot");
        jdbcTemplate.execute("DELETE FROM room_reservation");
    }
}
