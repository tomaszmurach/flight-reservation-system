# Flight Reservation System

A REST API and web application for managing **flights**, **passengers** and **seat reservations**, built with Java 21,
Spring Boot 4.1 and React.

The system covers full CRUD for the three resources, a seat map for each flight (rows `1–20`, seats `A–F`),
protection against double-booking a seat (in the service layer and in the database), business rules for flights that
have already departed, and an e-mail confirmation for every new reservation. Every error is returned as an
RFC 7807 `ProblemDetail`.

A React single-page app lets you manage all three resources and pick seats on an interactive cabin map. It shows
how many of the 120 seats of each flight are taken, marks fully booked flights, and pages through the reservations
list.

The whole stack (web UI + API + PostgreSQL 16 + Mailpit) starts with Docker Compose. A Docker-free mode (in-memory H2) is
available for quick local runs, and the test suite needs no Docker at all.

## Tech stack

| Area | Technology |
| :--- | :--- |
| Language / runtime | Java 21 (Eclipse Temurin) |
| Framework | Spring Boot 4.1.3 (Web MVC, Data JPA, Validation, Mail, Actuator) |
| Persistence | Hibernate ORM 7, PostgreSQL 16, H2 (`MODE=PostgreSQL`) for tests and the `local` profile |
| Schema migrations | Flyway |
| API documentation | OpenAPI 3 via springdoc-openapi 3.1.1 (Swagger UI) |
| E-mail | Spring Mail (`JavaMailSender`) + [Mailpit](https://mailpit.axllent.org/) as a local SMTP server and inbox |
| Testing | JUnit 5, Mockito, AssertJ, Spring MockMvc |
| Frontend | React 19, TypeScript, Vite, Tailwind CSS 4, React Router; Vitest and ESLint |
| Build / packaging | Maven (wrapper included), multi-stage Docker images, Nginx for the web UI, Docker Compose |

## Quick start

### Option A: Docker Compose (recommended)

Prerequisites: Docker with Docker Compose v2. Ports `3000`, `8080`, `5432`, `1025` and `8025` must be free.

The stack reads its database credentials from a `.env` file, which is not committed. Create it from the template
first:

```bash
cp .env.example .env            # Linux / macOS
docker compose up --build
```

```powershell
Copy-Item .env.example .env     # Windows PowerShell
docker compose up --build
```

If `.env` is missing, `docker compose` stops at once with an error such as `required variable POSTGRES_PASSWORD is missing a value:
Copy .env.example to .env`. No container or volume is created. No password has a default value in
`docker-compose.yml` or in the application configuration.

Compose starts four services:

| Service | Image | Purpose |
| :--- | :--- | :--- |
| `postgres` | `postgres:16-alpine` | Database with a named volume `postgres-data`; health checked with `pg_isready` |
| `mailpit` | `axllent/mailpit:v1.34.1` | SMTP server on `1025` and web inbox on `8025` |
| `backend` | built from `Dockerfile` | The API on `8080`; starts once PostgreSQL is healthy; health checked via Actuator |
| `frontend` | built from `frontend/Dockerfile` | Nginx serving the web UI on `3000` and proxying `/api/` to the backend; starts once the backend is healthy |

On first start, Flyway creates the schema and loads the [demo data](#demo-data). Open the web UI at
http://localhost:3000.

Useful commands:

```bash
docker compose logs -f backend   # follow the application log
docker compose down              # stop, keep the database volume
docker compose down -v           # stop and delete all data (the next start re-seeds the database)
```

### Option B: Locally without Docker

Prerequisites: JDK 21. The application runs on an in-memory H2 database (`MODE=PostgreSQL`) with the same Flyway
migrations and demo data. E-mails are written to the application log instead of being sent.

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
```

The data lives in memory and is reset on every restart.

### Option C: Web UI development server

Prerequisites: Node.js 22 (22.12 or newer). The Vite dev server serves the web UI with hot reload and proxies `/api`
to `http://localhost:8080`, so start the backend first with option A or B.

```bash
cd frontend
npm ci
npm run dev        # http://localhost:5173
```

Other scripts: `npm run build` (type check and production bundle in `frontend/dist`), `npm run lint` and
`npm test`.

### URLs

| What | URL | Available in |
| :--- | :--- | :--- |
| Web UI | http://localhost:3000 | Docker |
| Web UI (dev server) | http://localhost:5173 | `npm run dev` |
| Swagger UI | http://localhost:8080/swagger-ui.html | Docker, local |
| OpenAPI specification (JSON) | http://localhost:8080/v3/api-docs | Docker, local |
| Health check | http://localhost:8080/actuator/health | Docker, local |
| Mailpit inbox | http://localhost:8025 | Docker |
| H2 console | http://localhost:8080/h2-console (JDBC URL `jdbc:h2:mem:flightreservation`, user `sa`, empty password; connects to the running in-memory database, which is initialised with the settings from `application-local.yml`) | local |

## Configuration

All settings are read from environment variables. With Docker Compose, put them in `.env`.

| Variable | Default | Description |
| :--- | :--- | :--- |
| `POSTGRES_DB` | *(required)* | Database name; also used to build the backend's JDBC URL |
| `POSTGRES_USER` | *(required)* | Database user |
| `POSTGRES_PASSWORD` | *(required)* | Database password |
| `POSTGRES_HOST_PORT` | `5432` | Host port for connecting a database client (bound to `127.0.0.1` only) |
| `FRONTEND_HOST_PORT` | `3000` | Host port of the web UI (bound to `127.0.0.1` only) |
| `MAIL_ENABLED` | `true` | `true` sends e-mails over SMTP; `false` only logs them |
| `MAIL_FROM` | `no-reply@pgl-flights.local` | Sender address of the confirmation e-mails |
| `MAIL_HOST` | `mailpit` | SMTP host |
| `MAIL_PORT` | `1025` | SMTP port |
| `MAIL_USERNAME` / `MAIL_PASSWORD` | *(empty)* | SMTP credentials |
| `MAIL_SMTP_AUTH` | `false` | Enables SMTP authentication |
| `MAIL_SMTP_STARTTLS` | `false` | Enables STARTTLS |

To use a real SMTP server instead of Mailpit, no code changes are needed. Add the following to `.env` and recreate the
`backend` container with `docker compose up -d backend`. A plain `docker compose restart` does not pick up changes
in `.env`.

```dotenv
MAIL_HOST=smtp.example.com
MAIL_PORT=587
MAIL_USERNAME=your-user
MAIL_PASSWORD=your-password
MAIL_SMTP_AUTH=true
MAIL_SMTP_STARTTLS=true
MAIL_FROM=reservations@your-domain.com
```

## Demo data

The `docker` and `local` profiles load demo data on startup. The automated tests start with an empty schema.

| Flight | Route | Departure | Type | Reserved seats | Shows |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `LH1347` | Gdansk (GDN) → Frankfurt (FRA) | 2025-03-14 11:40 | `ONE_WAY` | `7F` | Departed flight with a reservation: it cannot be edited or deleted (`409`), and its reservation cannot be changed or cancelled |
| `AF1147` | Warsaw (WAW) → Paris (CDG) | 2025-05-10 09:15 | `ONE_WAY` | none | Departed flight without reservations: it cannot be edited, but it can be deleted (`204`) |
| `LO381` | Warsaw (WAW) → London (LHR) | 2027-06-20 08:30 | `ONE_WAY` | `1A`, `12A`, `12B` | Upcoming flight with a few reservations |
| `LO27` | Warsaw (WAW) → New York (JFK) | 2027-07-10 16:05, return 2027-07-24 18:40 | `ROUND_TRIP` | `3C` | Round trip |
| `BA851` | Warsaw (WAW) → London (LHR) | 2027-08-15 12:30 | `ONE_WAY` | all 120 | Fully booked flight (`120 / 120`, no seat left) |
| `FR1902` | Krakow (KRK) → Barcelona (BCN) | 2027-09-05 06:15 | `ONE_WAY` | none | Empty upcoming flight |

| Passenger | E-mail | Reservations |
| :--- | :--- | :--- |
| Jan Kowalski | `jan.kowalski@example.com` | `PGL-8F3A2C1B` (`LO381`, `12A`) |
| Anna Nowak | `anna.nowak@example.com` | `PGL-5C8E1A73` (`LO381`, `1A`), `PGL-4D7E9B20` (`LO27`, `3C`) |
| John Smith | `john.smith@example.com` | `PGL-A1C5E3F7` (`LH1347`, `7F`, departed) |
| Łukasz Wiśniewski | `lukasz.wisniewski@example.com` | none, so he can be deleted (`204`); his name shows UTF-8 handling in Mailpit |
| Maria Zielińska | `maria.zielinska@example.com` | `PGL-9E2B7D46` (`LO381`, `12B`) and all 120 seats of `BA851` (`PGL-F000001A` … `PGL-F000020F`) |

In total there are 6 flights, 5 passengers and 125 reservations, which is enough to page through the reservations
list in the web UI.

## API overview

Base path: `/api/v1`. All request and response bodies are JSON. The Swagger UI documents the full contract.

| Resource | Endpoints |
| :--- | :--- |
| Flights | `GET /flights` (filters: `origin`, `destination`, `tripType`) · `GET /flights/{id}` · `GET /flights/{id}/seats` · `POST /flights` · `PUT /flights/{id}` · `DELETE /flights/{id}` |
| Passengers | `GET /passengers` (filter: `search` across first name, last name and e-mail) · `GET /passengers/{id}` · `POST /passengers` · `PUT /passengers/{id}` · `DELETE /passengers/{id}` |
| Reservations | `GET /reservations` (filters: `flightId`, `passengerId`, `reservationNumber`) · `GET /reservations/{id}` · `POST /reservations` · `PUT /reservations/{id}` · `DELETE /reservations/{id}` |

Text filters are case-insensitive "contains" matches. Blank values are ignored, and `%` and `_` are matched
literally.

Key business rules:

- A seat can be reserved only once per flight (`409 seat-already-reserved`).
- Reservations for a flight that has already departed cannot be created, changed or cancelled, and a departed flight
  cannot be edited (`409 flight-already-departed`).
- A flight or passenger with reservations cannot be deleted (`409 resource-in-use`).
- `flightNumber` and passenger `email` are unique (`409 duplicate-resource`).
- A new reservation triggers a confirmation e-mail after the database commit. Changing a reservation sends no
  e-mail.

### Examples

The examples use bash syntax. In PowerShell, call `curl.exe` and adjust the quoting, or use the Swagger UI.

```bash
# List flights from Warsaw
curl "http://localhost:8080/api/v1/flights?origin=warsaw"

# Seat map of a flight
curl http://localhost:8080/api/v1/flights/1/seats

# Create a passenger (input is trimmed and the e-mail lower-cased)
curl -X POST http://localhost:8080/api/v1/passengers \
  -H "Content-Type: application/json" \
  -d '{"firstName":"Ewa","lastName":"Zielinska","email":"Ewa.Zielinska@example.com","phoneNumber":"+48 512 345 678"}'

# Reserve seat 14C on flight LO381 (id 1) for Łukasz Wiśniewski (id 4); the confirmation appears in Mailpit
# (http://localhost:8025)
curl -X POST http://localhost:8080/api/v1/reservations \
  -H "Content-Type: application/json" \
  -d '{"flightId":1,"passengerId":4,"seatNumber":"14c"}'
```

Reserving a seat that is already taken returns `409 Conflict`:

```bash
curl -X POST http://localhost:8080/api/v1/reservations \
  -H "Content-Type: application/json" \
  -d '{"flightId":1,"passengerId":4,"seatNumber":"12A"}'
```

```json
{
  "type": "urn:pgl:error:seat-already-reserved",
  "title": "Seat Already Reserved",
  "status": 409,
  "detail": "Seat 12A is already reserved for flight LO381",
  "instance": "/api/v1/reservations",
  "timestamp": "2026-12-09T12:49:39.201Z"
}
```

Validation errors (`400`) also include a `fieldErrors` map, for example
`{"email": "must be a well-formed email address"}`.

The confirmation e-mail has the subject `Flight Reservation Confirmation - {reservationNumber} ({flightNumber})`.
The body contains the passenger name, reservation number, flight number, departure date and time, route and seat.

## Architectural decisions

1. **The seat belongs to the reservation, not to the flight.** A flight has many reservations, so `seat_number` lives
   in `reservations`. `FlightResponse` exposes the sorted list of reserved seats (`reservedSeats`), and
   `/flights/{id}/seats` returns the full cabin map.
2. **Flights have a departure date.** The original task needed a departure date in the confirmation e-mail and a
   "has departed" status, so `Flight` stores `departureDateTime`, plus `returnDepartureDateTime` for round trips.
3. **Normalised tables, flat DTOs.** `reservations` stores only foreign keys, so changes to a passenger's e-mail or
   phone number show up in their reservations at once. `ReservationResponse` is still a flat object with the flight
   and passenger details the client needs.
4. **`departed` is computed from an injected `Clock` in `Europe/Warsaw`.** The flag is never stored: it is
   `departureDateTime.isBefore(LocalDateTime.now(clock))`. The `Clock` bean is pinned to `Europe/Warsaw`, so a
   container running in UTC gives the same answers, and tests use `Clock.fixed(...)` to be deterministic. JPA
   auditing (`created_at` / `updated_at`) uses the same `Clock`. The demo seed script fills these audit columns
   with the database's `CURRENT_TIMESTAMP`; they are not exposed through the API.
5. **Delete and edit policy.** Deleting a flight or passenger that still has reservations returns `409`. The database
   enforces the same rule with `ON DELETE RESTRICT`. A flight can be created with a past date, for demos, but once it
   has departed neither the flight nor its reservations can be changed.
6. **Two-level protection against double booking.** `ReservationService` first checks whether the seat is free and
   returns a clear `409 seat-already-reserved`. The constraint `uq_reservations_flight_seat UNIQUE (flight_id,
   seat_number)` catches concurrent requests that pass that check at the same time. `saveAndFlush` surfaces the
   violation inside the request, and the global handler maps it to the same `409`. On PostgreSQL, 12 parallel
   requests for one seat give exactly one `201` and eleven `409`s.
7. **Uniform cabin layout.** Every flight has rows `1–20` and seats `A–F` (120 seats). Seat numbers are trimmed,
   upper-cased and validated against `^([1-9]|1[0-9]|20)[A-F]$`.
8. **`flightNumber` is unique, as a deliberate simplification.** Real airlines reuse a flight number every day, so
   the natural key would be `(flight_number, departure_date_time)`. Here a unique flight number keeps the API and UI
   simple. The surrogate `id` key means this can be relaxed later without breaking references.
9. **No lazy loading outside transactions, no N+1 queries.** `spring.jpa.open-in-view` is disabled. Reservation
   queries load the flight and passenger in one query with `@EntityGraph`. Reserved seats for a list of flights come
   from one `WHERE flight_id IN (...)` query (skipped for an empty list) and are sorted by row, then seat letter.
10. **E-mail is sent after commit and never breaks the API.** `ReservationService` publishes a
    `ReservationCreatedEvent` that carries an immutable record, not a JPA entity. A
    `@TransactionalEventListener(phase = AFTER_COMMIT)` sends the e-mail, so nothing is sent for a rolled-back
    transaction and no database connection is held during SMTP. SMTP connect, read and write timeouts are 5 s. A
    `MailException` is logged as `ERROR`, so the client still gets `201 Created`. With `MAIL_ENABLED=false`, a
    logging implementation replaces SMTP.
11. **Errors follow RFC 7807.** A single `@RestControllerAdvice` turns domain exceptions, bean-validation errors,
    malformed JSON, wrong parameter types and database constraint violations into `application/problem+json`. Each
    response has a stable `urn:pgl:error:*` type and a `timestamp`.
12. **Optional filters use Spring Data `Specification`.** A predicate is added only for a non-blank parameter. This
    avoids the PostgreSQL error `function lower(bytea) does not exist` that `null` parameters cause in JPQL, and
    gives the same behaviour on H2 and PostgreSQL.
13. **Container image.** A multi-stage build resolves Maven dependencies in their own cached layer. The Spring Boot
    jar is split into layers (`extract --layers`), so a code change only rebuilds a ~100 kB application layer. The
    image runs on `eclipse-temurin:21-jre-alpine` as a non-root user and uses `MaxRAMPercentage` so the JVM respects
    container memory limits.
14. **The web UI is served by Nginx behind the same origin as the API.** Nginx serves the static React build and
    proxies `/api/` to the backend, so the browser only talks to one origin and the backend needs no CORS
    configuration. The Vite dev server proxies `/api` the same way. Nginx resolves the `backend` host per request
    through Docker's DNS, so it starts even while the backend is down and follows the container after a restart.
    Unknown paths fall back to `index.html` for client-side routing. Hashed assets are cached for a year, and
    `index.html` is always revalidated. The UI mirrors the API's validation rules for quick feedback, but the API
    stays the source of truth: every `ProblemDetail` is shown to the user, with `fieldErrors` next to their inputs.

## Testing

```bash
./mvnw test          # Linux / macOS
.\mvnw.cmd test      # Windows
```

The suite needs no Docker and no running services. The `test` profile uses H2 in PostgreSQL mode with the same Flyway
schema migration, without demo data.

- **Unit tests** (`*Test`, JUnit 5 + Mockito + AssertJ) cover the service rules: departed flights checked against a
  fixed `Clock`, seat conflicts, uniqueness, round-trip validation and delete protection. They also cover DTO
  normalisation and validation, the cabin layout, error mapping and the content of the SMTP e-mail, including
  `MailException` handling.
- **Integration tests** (`*IntegrationTest`, `@SpringBootTest` + MockMvc) exercise every endpoint over HTTP. They
  check status codes, `ProblemDetail` bodies, filters, seat-map updates and the e-mail notification after commit
  (`@MockitoBean`). Each test starts from clean tables and uses dates relative to the injected `Clock`. The tests are
  not wrapped in `@Transactional`, so `AFTER_COMMIT` listeners really run.

The web UI has its own unit tests (Vitest) for `ProblemDetail` parsing, form validation, date handling and the seat
map rules:

```bash
cd frontend
npm ci
npm test
```

## Project structure

```text
src/main/java/com/pgl/flightreservation/
├── config/          # Clock (Europe/Warsaw), JPA auditing, OpenAPI, locale
├── common/          # Domain exceptions, GlobalExceptionHandler (ProblemDetail), auditable base entity
├── flight/          # Flight entity, cabin layout, CRUD, filters, seat map
├── passenger/       # Passenger entity, CRUD, search
├── reservation/     # Reservation entity, business rules, reservation number generator
└── notification/    # Confirmation e-mail: event, after-commit listener, SMTP and logging senders
src/main/resources/
├── db/migration/    # V1: schema (used by every profile)
├── db/seed/         # V2: demo data (docker and local profiles only)
└── application*.yml # Profiles: default, docker, local, test
frontend/
├── src/api/         # Typed API client, ProblemDetail parsing
├── src/components/  # Layout, seat map, modals, toasts, form building blocks
├── src/features/    # Flights, passengers and reservations pages with their forms
├── src/hooks/       # Data loading with request cancellation, debouncing, form error state
├── src/utils/       # Date-time formatting without time-zone shifts, seat map helpers
├── nginx.conf       # Static files, SPA fallback, /api/ reverse proxy
└── Dockerfile       # Node build stage, Nginx runtime stage
```
