CREATE TABLE IF NOT EXISTS place (
    id BIGINT PRIMARY KEY
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS room (
    id BIGINT PRIMARY KEY,
    place_id BIGINT NOT NULL,
    CONSTRAINT fk_room_place
        FOREIGN KEY (place_id) REFERENCES place (id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS room_reservation (
    id BINARY(16) PRIMARY KEY,
    room_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    start_at DATETIME(6) NOT NULL,
    end_at DATETIME(6) NOT NULL,
    INDEX idx_room_reservation_overlap (room_id, start_at, end_at),
    CONSTRAINT fk_room_reservation_room
        FOREIGN KEY (room_id) REFERENCES room (id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS room_reservation_slot (
    place_id BIGINT NOT NULL,
    room_id BIGINT NOT NULL,
    slot_start_at DATETIME(6) NOT NULL,
    room_reservation_id BINARY(16) NOT NULL,
    PRIMARY KEY (room_id, slot_start_at),
    INDEX idx_room_reservation_slot_place_time (place_id, slot_start_at),
    INDEX idx_room_reservation_slot_reservation (room_reservation_id),
    CONSTRAINT fk_room_reservation_slot_reservation
        FOREIGN KEY (room_reservation_id) REFERENCES room_reservation (id) ON DELETE CASCADE,
    CONSTRAINT fk_room_reservation_slot_room
        FOREIGN KEY (room_id) REFERENCES room (id),
    CONSTRAINT fk_room_reservation_slot_place
        FOREIGN KEY (place_id) REFERENCES place (id)
) ENGINE=InnoDB;
