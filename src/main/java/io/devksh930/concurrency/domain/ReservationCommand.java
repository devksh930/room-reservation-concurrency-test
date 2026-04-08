package io.devksh930.concurrency.domain;

import java.time.LocalDateTime;
import java.util.Objects;

public record ReservationCommand(
    long userId,
    long roomId,
    LocalDateTime startAt,
    LocalDateTime endAt
) {

    public ReservationCommand {
        if (userId <= 0) {
            throw new IllegalArgumentException("userId must be positive: " + userId);
        }
        if (roomId <= 0) {
            throw new IllegalArgumentException("roomId must be positive: " + roomId);
        }
        Objects.requireNonNull(startAt, "startAt must not be null");
        Objects.requireNonNull(endAt, "endAt must not be null");
        if (!endAt.isAfter(startAt)) {
            throw new IllegalArgumentException("endAt must be after startAt");
        }
        validateSlotBoundary(startAt, "startAt");
        validateSlotBoundary(endAt, "endAt");
    }

    private static void validateSlotBoundary(LocalDateTime dateTime, String fieldName) {
        if (dateTime.getMinute() % TimeSlotSplitter.SLOT_MINUTES != 0
            || dateTime.getSecond() != 0
            || dateTime.getNano() != 0) {
            throw new IllegalArgumentException(
                fieldName + " must align to " + TimeSlotSplitter.SLOT_MINUTES + "-minute boundaries: " + dateTime
            );
        }
    }
}
