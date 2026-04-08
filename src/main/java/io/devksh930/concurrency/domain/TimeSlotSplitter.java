package io.devksh930.concurrency.domain;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 예약 시간 구간 [startAt, endAt)을 오름차순 30분 슬롯 목록으로 전개한다.
 * 오름차순 정렬을 유지해 다중 슬롯 INSERT 시 인덱스 락 획득 순서를 일관되게 보장한다.
 */
public final class TimeSlotSplitter {

    public static final int SLOT_MINUTES = 30;

    private TimeSlotSplitter() {
    }

    public static List<LocalDateTime> split(LocalDateTime startAt, LocalDateTime endAt) {
        if (startAt == null || endAt == null || !endAt.isAfter(startAt)) {
            throw new IllegalArgumentException("Invalid time range: " + startAt + " ~ " + endAt);
        }
        List<LocalDateTime> slots = new ArrayList<>();
        LocalDateTime cursor = startAt;
        while (cursor.isBefore(endAt)) {
            slots.add(cursor);
            cursor = cursor.plusMinutes(SLOT_MINUTES);
        }
        if (!cursor.equals(endAt)) {
            throw new IllegalArgumentException(
                "Time range must be a multiple of " + SLOT_MINUTES + " minutes: " + startAt + " ~ " + endAt
            );
        }
        return Collections.unmodifiableList(slots);
    }
}
