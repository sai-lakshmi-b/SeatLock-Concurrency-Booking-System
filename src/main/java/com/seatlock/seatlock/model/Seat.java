package com.seatlock.seatlock.model;

import java.sql.Timestamp;

public record Seat(
        Long id,
        Long eventId,
        String seatNumber,
        String status,
        String heldBy,
        Timestamp heldUntil,
        Long version
) {}