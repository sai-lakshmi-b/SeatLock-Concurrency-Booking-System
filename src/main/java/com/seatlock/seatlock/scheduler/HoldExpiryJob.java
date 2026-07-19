package com.seatlock.seatlock.scheduler;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.seatlock.seatlock.model.Seat;
import com.seatlock.seatlock.repository.SeatRepository;

@Component
public class HoldExpiryJob {

    private final SeatRepository seatRepo;

    public HoldExpiryJob(SeatRepository seatRepo) {
        this.seatRepo = seatRepo;
    }

    // Runs every 30,000 ms = 30 seconds
    @Scheduled(fixedRate = 30000)
    public void releaseExpiredHolds() {
        List<Seat> expiredSeats = seatRepo.findExpiredHolds(Timestamp.from(Instant.now()));

        for (Seat seat : expiredSeats) {
            seatRepo.releaseSeat(seat.id());
            System.out.println("Released expired hold on seat " + seat.seatNumber()
                    + " (was held by " + seat.heldBy() + ")");
        }

        if (expiredSeats.isEmpty()) {
            System.out.println("HoldExpiryJob ran — no expired holds found");
        }
    }
}