package com.seatlock.seatlock.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.seatlock.seatlock.model.Seat;

@Repository
public class SeatRepository {

    private final JdbcTemplate jdbc;

    public SeatRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // PESSIMISTIC LOCK: locks the row until the enclosing transaction commits/rolls back
    public Seat findByIdForUpdate(Long seatId) {
        String sql = "SELECT * FROM seats WHERE id = ? FOR UPDATE";
        return jdbc.queryForObject(sql, this::mapRow, seatId);
    }

    public Seat findById(Long id) {
        String sql = "SELECT * FROM seats WHERE id = ?";
        return jdbc.queryForObject(sql, this::mapRow, id);
    }

    public int holdSeat(Long seatId, String userId, Timestamp heldUntil) {
        String sql = """
            UPDATE seats SET status = 'HELD', held_by = ?, held_until = ?, version = version + 1
            WHERE id = ? AND status = 'AVAILABLE'
            """;
        return jdbc.update(sql, userId, heldUntil, seatId);
    }

    // OPTIMISTIC LOCK: version must match, otherwise 0 rows update -> conflict
    public int confirmSeat(Long seatId, String userId, Long expectedVersion) {
        String sql = """
            UPDATE seats SET status = 'BOOKED', version = version + 1
            WHERE id = ? AND held_by = ? AND status = 'HELD' AND version = ?
            """;
        return jdbc.update(sql, seatId, userId, expectedVersion);
    }

    public List<Seat> findExpiredHolds(Timestamp now) {
        String sql = "SELECT * FROM seats WHERE status = 'HELD' AND held_until < ?";
        return jdbc.query(sql, this::mapRow, now);
    }

    public int releaseSeat(Long seatId) {
        String sql = """
            UPDATE seats SET status = 'AVAILABLE', held_by = NULL, held_until = NULL, version = version + 1
            WHERE id = ?
            """;
        return jdbc.update(sql, seatId);
    }

    public List<Seat> findAll() {
        String sql = "SELECT * FROM seats";
        return jdbc.query(sql, this::mapRow);
    }

    private Seat mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new Seat(
                rs.getLong("id"),
                rs.getLong("event_id"),
                rs.getString("seat_number"),
                rs.getString("status"),
                rs.getString("held_by"),
                rs.getTimestamp("held_until"),
                rs.getLong("version")
        );
    }
}