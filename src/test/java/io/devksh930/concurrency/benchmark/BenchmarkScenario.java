package io.devksh930.concurrency.benchmark;

import io.devksh930.concurrency.domain.ReservationCommand;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

public record BenchmarkScenario(
    String name,
    String description,
    List<ReservationCommand> commands,
    long expectedSuccess,
    long expectedConflict
) {

    private static final LocalDateTime BASE = LocalDateTime.of(2026, 4, 8, 10, 0);

    public static List<BenchmarkScenario> defaults() {
        return List.of(
            new BenchmarkScenario(
                "same-room-same-slot",
                "단일 룸 · 동일 30분 슬롯 극한 경합 (200건)",
                IntStream.rangeClosed(1, 200)
                    .mapToObj(i -> new ReservationCommand(i, 1L, BASE, BASE.plusMinutes(30)))
                    .toList(),
                1,
                199
            ),
            new BenchmarkScenario(
                "same-room-partial-overlap",
                "단일 룸 · 부분 겹침 60분 경합 (10:00~11:00 vs 10:30~11:30, 200건)",
                IntStream.rangeClosed(1, 200)
                    .mapToObj(i -> {
                        LocalDateTime start = (i % 2 == 0) ? BASE : BASE.plusMinutes(30);
                        return new ReservationCommand(i, 1L, start, start.plusHours(1));
                    })
                    .toList(),
                1,
                199
            ),
            new BenchmarkScenario(
                "same-room-different-slots",
                "단일 룸 · 서로 다른 30분 슬롯 동시 요청 (200건)",
                IntStream.range(0, 200)
                    .mapToObj(i -> {
                        LocalDateTime start = BASE.plusMinutes(i * 30L);
                        return new ReservationCommand(i + 1L, 1L, start, start.plusMinutes(30));
                    })
                    .toList(),
                200,
                0
            ),
            hotspotRoomsMixed()
        );
    }

    /**
     * 인기 룸 5개 × 10개 시간대에 각 6건씩 총 300건이 동시에 몰리는 혼합 경합 시나리오.
     */
    private static BenchmarkScenario hotspotRoomsMixed() {
        int roomCount = 5;
        int slotsPerRoom = 10;
        int contendersPerSlot = 6;
        List<ReservationCommand> commands = new ArrayList<>(roomCount * slotsPerRoom * contendersPerSlot);

        long userId = 1;
        for (int round = 0; round < contendersPerSlot; round++) {
            for (int slot = 0; slot < slotsPerRoom; slot++) {
                LocalDateTime start = BASE.plusMinutes(slot * 30L);
                for (long roomId = 1; roomId <= roomCount; roomId++) {
                    commands.add(new ReservationCommand(userId++, roomId, start, start.plusMinutes(30)));
                }
            }
        }

        int totalSlots = roomCount * slotsPerRoom;
        return new BenchmarkScenario(
            "hotspot-rooms-mixed",
            "인기 룸 5개 · 10개 시간대 혼합 경합 (300건)",
            commands,
            totalSlots,
            commands.size() - totalSlots
        );
    }
}
