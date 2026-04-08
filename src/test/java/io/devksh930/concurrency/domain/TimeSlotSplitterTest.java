package io.devksh930.concurrency.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TimeSlotSplitterTest {

    private static final LocalDateTime BASE = LocalDateTime.of(2026, 4, 8, 10, 0);

    @Test
    void splitsHalfHourIntoSingleSlot() {
        List<LocalDateTime> slots = TimeSlotSplitter.split(BASE, BASE.plusMinutes(30));

        assertThat(slots).containsExactly(BASE);
    }

    @Test
    void splitsMultiSlotRangeInAscendingOrder() {
        List<LocalDateTime> slots = TimeSlotSplitter.split(BASE, BASE.plusMinutes(90));

        assertThat(slots).containsExactly(
            BASE,
            BASE.plusMinutes(30),
            BASE.plusMinutes(60)
        );
    }

    @Test
    void rejectsRangeNotAlignedToSlotMinutes() {
        assertThatThrownBy(() -> TimeSlotSplitter.split(BASE, BASE.plusMinutes(45)))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
