package com.seatlock.seatlock.service;

import java.sql.Timestamp;
import java.time.Instant;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.seatlock.seatlock.model.Seat;
import com.seatlock.seatlock.repository.SeatRepository;

@Service
public class BookingService {

    private static final int HOLD_DURATION_SECONDS = 120; // 2 minute hold

    private final SeatRepository seatRepo;
    private final JdbcTemplate jdbc;

    public BookingService(SeatRepository seatRepo, JdbcTemplate jdbc) {
        this.seatRepo = seatRepo;
        this.jdbc = jdbc;
    }

    @Transactional
    public String holdSeat(Long seatId, String userId) {
        // PESSIMISTIC LOCK: row-locks this seat until the transaction ends,
        // so no other concurrent request can read/modify it at the same time
        Seat seat = seatRepo.findByIdForUpdate(seatId);

        if (!"AVAILABLE".equals(seat.status())) {
            throw new IllegalStateException("Seat " + seat.seatNumber() + " is not available");
        }

        Timestamp heldUntil = Timestamp.from(Instant.now().plusSeconds(HOLD_DURATION_SECONDS));
        int updated = seatRepo.holdSeat(seatId, userId, heldUntil);

        if (updated == 0) {
            // extremely unlikely given the lock above, but safe to guard anyway
            throw new IllegalStateException("Seat was just taken by someone else");
        }

        return "Seat " + seat.seatNumber() + " held for " + userId + " until " + heldUntil;
    }

    @Transactional
    public String confirmBooking(Long seatId, String userId) {
        // No row lock here on purpose — user may take time between hold and confirm.
        // We rely on the version column (optimistic locking) instead.
        Seat seat = seatRepo.findById(seatId);

        if (!"HELD".equals(seat.status()) || !userId.equals(seat.heldBy())) {
            throw new IllegalStateException("No active hold found for this user on seat " + seatId);
        }

        if (seat.heldUntil().before(Timestamp.from(Instant.now()))) {
            throw new IllegalStateException("Hold has expired, please try again");
        }

        int updated = seatRepo.confirmSeat(seatId, userId, seat.version());

        if (updated == 0) {
            // version didn't match -> someone/something changed this row concurrently
            throw new OptimisticLockingFailureException(
                    "Seat state changed before confirmation, please retry");
        }

        jdbc.update(
                "INSERT INTO bookings (seat_id, user_id, status) VALUES (?, ?, 'CONFIRMED')",
                seatId, userId
        );

        return "Booking confirmed for seat " + seat.seatNumber() + " by " + userId;
    }
}