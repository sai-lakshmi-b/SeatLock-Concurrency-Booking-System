package com.seatlock.seatlock.controller;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.seatlock.seatlock.service.BookingService;

@RestController
@RequestMapping("/api/seats")
public class SeatController {

    private final BookingService bookingService;

    public SeatController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @PostMapping("/{seatId}/hold")
    public ResponseEntity<String> hold(@PathVariable Long seatId, @RequestParam String userId) {
        try {
            String result = bookingService.holdSeat(seatId, userId);
            return ResponseEntity.ok(result);
        } catch (IllegalStateException e) {
            return ResponseEntity.status(409).body(e.getMessage());
        }
    }

    @PostMapping("/{seatId}/confirm")
    public ResponseEntity<String> confirm(@PathVariable Long seatId, @RequestParam String userId) {
        try {
            String result = bookingService.confirmBooking(seatId, userId);
            return ResponseEntity.ok(result);
        } catch (IllegalStateException | OptimisticLockingFailureException e) {
            return ResponseEntity.status(409).body(e.getMessage());
        }
    }
}