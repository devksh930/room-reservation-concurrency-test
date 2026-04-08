package io.devksh930.concurrency.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReservationCommandTest {

    private static final LocalDateTime BASE = LocalDateTime.of(2026, 4, 8, 10, 0);

    @Test
    void createsValidHalfHourAndOneHourCommands() {
        ReservationCommand halfHour = new ReservationCommand(1L, 1L, BASE, BASE.plusMinutes(30));
        ReservationCommand oneHour = new ReservationCommand(2L, 1L, BASE, BASE.plusHours(1));

        assertThat(halfHour.startAt()).isEqualTo(BASE);
        assertThat(oneHour.endAt()).isEqualTo(BASE.plusHours(1));
    }

    @Test
    void rejectsNonPositiveIds() {
        assertThatThrownBy(() -> new ReservationCommand(0L, 1L, BASE, BASE.plusMinutes(30)))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ReservationCommand(1L, -1L, BASE, BASE.plusMinutes(30)))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsInvalidTimeRange() {
        assertThatThrownBy(() -> new ReservationCommand(1L, 1L, BASE, BASE))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ReservationCommand(1L, 1L, BASE.plusMinutes(30), BASE))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsNonHalfHourBoundaries() {
        assertThatThrownBy(() -> new ReservationCommand(1L, 1L, BASE.plusMinutes(15), BASE.plusMinutes(45)))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ReservationCommand(1L, 1L, BASE.plusSeconds(1), BASE.plusMinutes(30)))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
