package io.devksh930.concurrency.domain;

public interface ReservationStrategy {

    String name();

    ReservationResult reserve(ReservationCommand command);
}
