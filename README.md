# SeatLock — Concurrency-Safe Event Seat Booking System

A Spring Boot backend that solves the classic **double-booking problem**: when many users try to book the same seat at the same time, only one should win. SeatLock handles this using a **two-phase hold-then-confirm flow** backed by both **pessimistic** and **optimistic** locking at the database level.

## The Problem

In a naive booking system, two concurrent requests can both read "seat is available," both proceed to book it, and both succeed — resulting in a seat sold twice. SeatLock prevents this with a locking strategy at each stage of the booking lifecycle.

## How It Works

Booking a seat happens in two steps:

### 1. Hold (`POST /api/seats/{seatId}/hold`)
- Uses a **pessimistic lock** (`SELECT ... FOR UPDATE`) to lock the seat row for the duration of the transaction.
- This guarantees that if two requests hit the same seat at the same instant, one blocks until the other finishes — no race condition on the initial claim.
- If the seat is `AVAILABLE`, it's marked `HELD`, tagged with the requesting user and a **2-minute expiry**, and the `version` column is incremented.
- If it's already held or booked, the request is rejected with `409 Conflict`.

### 2. Confirm (`POST /api/seats/{seatId}/confirm`)
- Deliberately does **not** take a row lock — the user may take a minute or two to complete payment/checkout after holding the seat.
- Instead, it relies on **optimistic locking** via the `version` column: the `UPDATE` includes `AND version = ?`, so it only succeeds if nothing has changed the row since the hold was read.
- If the version doesn't match (e.g., the hold expired and was released, or something else modified the row), zero rows update and an `OptimisticLockingFailureException` is thrown → `409 Conflict`.
- On success, a row is inserted into `bookings` and the seat is marked `BOOKED`.

### 3. Expiry cleanup (background job)
- `HoldExpiryJob` runs every 30 seconds via `@Scheduled(fixedRate = 30000)`.
- It finds all seats where `status = 'HELD'` and `held_until` has passed, and releases them back to `AVAILABLE` — so an abandoned hold doesn't lock a seat forever.

## Tech Stack

- **Java 17**
- **Spring Boot** (Web MVC, Scheduling)
- **JDBC** via `JdbcTemplate` — raw parameterized SQL, no JPA/Hibernate entity mapping for the core booking logic
- **H2** (in-memory database) for local development/testing, with `schema.sql` / `data.sql` run on startup
- **Maven** for build/dependency management

## Data Model

**`seats`**
| column | type | notes |
|---|---|---|
| id | BIGINT | PK |
| event_id | BIGINT | which event this seat belongs to |
| seat_number | VARCHAR | e.g. `A1` |
| status | VARCHAR | `AVAILABLE`, `HELD`, or `BOOKED` |
| held_by | VARCHAR | user currently holding the seat |
| held_until | TIMESTAMP | when the hold expires |
| version | BIGINT | optimistic-locking version counter |

**`bookings`**
| column | type | notes |
|---|---|---|
| id | BIGINT | PK |
| seat_id | BIGINT | FK → seats |
| user_id | VARCHAR | who booked it |
| status | VARCHAR | e.g. `CONFIRMED` |
| created_at | TIMESTAMP | auto-set on insert |

## Running Locally

```bash
./mvnw spring-boot:run
```

The app starts on the default Spring Boot port (`8080`) with an in-memory H2 database, pre-seeded with 3 available seats (`A1`, `A2`, `A3` for `event_id = 1`). The H2 console is enabled for inspecting data directly.

### Example flow

```bash
# Hold seat 1 as user "alice"
curl -X POST "http://localhost:8080/api/seats/1/hold?userId=alice"

# Confirm the booking
curl -X POST "http://localhost:8080/api/seats/1/confirm?userId=alice"

# A second user trying to hold the same seat before it's released gets a 409
curl -X POST "http://localhost:8080/api/seats/1/hold?userId=bob"
```

## What This Project Demonstrates

- Handling **race conditions** in a multi-user system at the database layer, not just in application code
- Choosing the right locking strategy per operation (pessimistic where contention is high and the window is short; optimistic where the window is longer)
- Writing raw SQL with `JdbcTemplate` and understanding exactly what queries run
- A scheduled background job for cleanup/expiry logic
