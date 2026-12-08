# Flight Reservation System — Specyfikacja techniczna (SPEC)

## 1. Cel i priorytety projektu

System do zarządzania lotami, pasażerami oraz rezerwacjami miejsc, realizowany w języku Java (Spring Boot) jako aplikacja webowa REST API z bazą relacyjną, wysyłką potwierdzeń e-mail, automatycznymi testami i konteneryzacją.

### Priorytety wdrożeniowe
* **P0 (Must-have — rdzeń projektu):** Backend REST API w Spring Boot (CRUD dla `Flight`, `Passenger`, `Reservation`), walidacja i obsługa błędów (`ProblemDetail`), blokada podwójnej rezerwacji miejsca (serwis + DB constraint), wysyłka maili przez Mailpit, testy jednostkowe i integracyjne (przechodzące bez Dockera), Swagger/OpenAPI, `docker-compose.yml` (App + PostgreSQL + Mailpit), profil lokalny `local` (H2 + logowanie maili) oraz kompletne `README.md`.
* **P1 (Should-have — po zamrożeniu backendu):** Lekki frontend w katalogu `frontend/` (React + TypeScript + Vite + Tailwind CSS) serwowany przez Nginx z reverse proxy `/api` → backend, w tym interaktywna mapa miejsc w samolocie.
* **P2 (Nice-to-have — tylko jeśli zostanie czas):** Wdrożenie tego samego stosu `docker-compose` na pojedynczej VM w GCP (Compute Engine `e2-small`) za Caddy (automatyczny HTTPS) wraz z publicznym dostępem do panelu Mailpit do weryfikacji wysłanych wiadomości.

---

## 2. Stack technologiczny

### Backend (root projektu Maven)
* **Język i framework:** Java 21, Spring Boot 4.1.x, Maven (z Maven Wrapperem `./mvnw`).
* **Moduły Spring:** `spring-boot-starter-web`, `spring-boot-starter-data-jpa`, `spring-boot-starter-validation`, `spring-boot-starter-mail`, `spring-boot-starter-actuator` (healthcheck).
* **Baza danych i migracje:** PostgreSQL 16 (środowisko `docker`), Flyway (`flyway-core`, `flyway-database-postgresql`), H2 w trybie `MODE=PostgreSQL` (testy automatyczne oraz profil `local` bez Dockera).
* **Dokumentacja API:** `springdoc-openapi-starter-webmvc-ui` w wersji `3.1.x` (linia 3.x jest przeznaczona dla Spring Boot 4.x, a 3.1.x jest budowana na Spring Boot 4.1; linia 2.x obsługuje tylko Spring Boot 3.x; Swagger UI pod `/swagger-ui.html`, specyfikacja pod `/v3/api-docs`).
* **Testy:** JUnit 5, Mockito, AssertJ, Spring MockMvc.
* **Lokalny serwer SMTP:** Mailpit w Dockerze (SMTP: `1025`, Web UI: `8025`).

### Frontend (`frontend/` — etap P1)
* React + TypeScript + Vite + Tailwind CSS.
* Serwowanie w Dockerze przez Nginx (reverse proxy `/api/` → `http://backend:8080/api/`, brak problemów z CORS).

---

## 3. Świadome decyzje architektoniczne (ADR)

Poniższe decyzje rozstrzygają niejednoznaczności oryginalnej specyfikacji zadania i powinny zostać opisane w sekcji *Architectural Decisions* w `README.md`.

1. **ADR-01 — Miejsce przypisane do rezerwacji, a nie bezpośrednio do lotu:**
   Jeden lot obsługuje wiele rezerwacji i wiele miejsc, więc pojedyncze pole `seatNumber` w tabeli `flights` łamałoby model relacyjny. Miejsce (`seat_number`) jest atrybutem encji `Reservation`, a obiekt odpowiedzi lotu (`FlightResponse`) udostępnia posortowaną listę aktualnie zarezerwowanych miejsc (`reservedSeats`).
2. **ADR-02 — Dodanie daty wylotu (`departureDateTime`) w encji `Flight`:**
   Specyfikacja nie wymienia daty wylotu przy opisie klasy lotu, ale wymaga zawarcia jej w wiadomości e-mail po utworzeniu rezerwacji oraz prezentowania informacji, czy wylot już się odbył. Encja `Flight` przechowuje pole `departureDateTime` (`LocalDateTime`, konwencja strefy `Europe/Warsaw`) oraz `returnDepartureDateTime` dla lotów `ROUND_TRIP`.
3. **ADR-03 — Normalizacja w bazie + płaskie DTO dla rezerwacji:**
   Tabela `reservations` przechowuje wyłącznie klucze obce (`flight_id`, `passenger_id`), co eliminuje redundancję danych (aktualizacja e-maila lub telefonu pasażera od razu odzwierciedla się w jego rezerwacjach). Jednocześnie `ReservationResponse` zwraca pełny, płaski zestaw pól wymagany przez specyfikację (`reservationNumber`, `flightNumber`, `seatNumber`, `passengerFullName`, `passengerEmail`, `passengerPhoneNumber`, `departed`) oraz ID powiązanych zasobów dla wygody UI.
4. **ADR-04 — Dynamiczne wyliczanie `departed` z użyciem `java.time.Clock` w strefie `Europe/Warsaw`:**
   Flaga `departed` (czy wylot już się odbył) nie jest przechowywana jako statyczna kolumna w bazie, lecz wyliczana dynamicznie: `flight.departureDateTime.isBefore(LocalDateTime.now(clock))`. Bean `Clock` jest skonfigurowany jawnie jako `Clock.system(ZoneId.of("Europe/Warsaw"))` (co zapobiega przesunięciu strefy w kontenerach Docker działających domyślnie w UTC) i gwarantuje pełną deterministyczność testów.
5. **ADR-05 — Polityka usuwania i edycji:**
   * Próba usunięcia `Flight` lub `Passenger`, który posiada jakiekolwiek rezerwacje, jest blokowana z kodem `409 Conflict` i czytelnym komunikatem (w bazie dodatkowo `ON DELETE RESTRICT`). Chroni to spójność danych przed przypadkową utratą rezerwacji.
   * Rezerwacji nie można utworzyć, zmodyfikować ani anulować dla lotu, który już się odbył (`departed == true`) → `409 Conflict`.
   * Sam lot (`Flight`) można utworzyć z datą przeszłą (ułatwia to testowanie scenariusza `departed: true` w demo), natomiast lotu, który już się odbył, nie można później modyfikować (`409 Conflict`).
6. **ADR-06 — Dwustopniowa ochrona przed podwójną rezerwacją miejsca:**
   Dostępność miejsca jest sprawdzana najpierw w `ReservationService` (czytelny wyjątek domenowy → `409 Conflict`), a dodatkowo zabezpieczona na poziomie bazy przez `UNIQUE (flight_id, seat_number)`. Ewentualny wyścig współbieżnych zapytań (*race condition*) powoduje `DataIntegrityViolationException`, które globalny handler mapuje również na `409 Conflict`.
7. **ADR-07 — Model kabiny i walidacja numerów miejsc:**
   Przyjęto jednolity układ kabiny: rzędy `1–20`, kolumny `A–F` (120 miejsc na lot). Numer miejsca jest normalizowany (trim + uppercase) w compact constructorze DTO i walidowany wyrażeniem regularnym `^([1-9]|1[0-9]|20)[A-F]$`.
8. **ADR-08 — Unikalność `flight_number` jako świadome uproszczenie domeny:**
   W systemach produkcyjnych linii lotniczych ten sam numer rejsu (np. `LO381`) operuje cyklicznie w różnych dniach, więc kluczem naturalnym jest para `(flight_number, departure_date_time)`. W ramach zakresu zadania przyjęto unikalność samego `flight_number` dla uproszczenia identyfikacji lotu w API i UI, przy zachowaniu technicznego klucza głównego `id` umożliwiającego łatwe rozluźnienie tego ograniczenia w przyszłości.

---

## 4. Model danych (schemat bazy danych / Flyway)

Migracje przechowywane w `src/main/resources/db/migration/`:
* `V1__init_schema.sql` — tabele, klucze obce, ograniczenia unikalności i indeksy.
* `src/main/resources/db/seed/V2__seed_demo_data.sql` (ładowany wyłącznie w profilach `docker` i `local`, **wyłączony w profilu `test`**) — dane startowe: 4 realistyczne loty (3 z datami w przyszłości z dużym zapasem, np. rok 2027, oraz 1 historyczny z roku 2025, aby od razu było widać `departed: true`), 3 pasażerów i 3 rezerwacje — **w tym 1 rezerwacja przypisana do lotu historycznego**, aby status `departed: true` oraz blokada edycji/anulowania były od razu widoczne w API i UI.
* **Ważne dla PostgreSQL:** skrypt seedujący **nie może** wpisywać jawnych wartości `id` (aby nie rozsynchronizować sekwencji `GENERATED BY DEFAULT AS IDENTITY`). W tabeli `reservations` należy pobierać `flight_id` i `passenger_id` podzapytaniami po `flight_number` i `email`.

### Tabela `flights`
| Kolumna | Typ SQL | Ograniczenia |
| :--- | :--- | :--- |
| `id` | `BIGINT GENERATED BY DEFAULT AS IDENTITY` | `PRIMARY KEY` |
| `flight_number` | `VARCHAR(16)` | `NOT NULL`, `UNIQUE` (np. `LO381`) |
| `origin` | `VARCHAR(100)` | `NOT NULL` (np. `Warsaw (WAW)`) |
| `destination` | `VARCHAR(100)` | `NOT NULL` (np. `London (LHR)`) |
| `departure_date_time` | `TIMESTAMP` | `NOT NULL` |
| `return_departure_date_time` | `TIMESTAMP` | `NULL` (wymagane dla `ROUND_TRIP`) |
| `duration_minutes` | `INTEGER` | `NOT NULL`, `CHECK (duration_minutes > 0)` |
| `trip_type` | `VARCHAR(20)` | `NOT NULL` (`ONE_WAY` lub `ROUND_TRIP`) |
| `created_at` | `TIMESTAMP` | `NOT NULL` |
| `updated_at` | `TIMESTAMP` | `NOT NULL` |

### Tabela `passengers`
| Kolumna | Typ SQL | Ograniczenia |
| :--- | :--- | :--- |
| `id` | `BIGINT GENERATED BY DEFAULT AS IDENTITY` | `PRIMARY KEY` |
| `first_name` | `VARCHAR(100)` | `NOT NULL` |
| `last_name` | `VARCHAR(100)` | `NOT NULL` |
| `email` | `VARCHAR(255)` | `NOT NULL`, `UNIQUE` (normalizowany do lowercase) |
| `phone_number` | `VARCHAR(30)` | `NOT NULL` |
| `created_at` | `TIMESTAMP` | `NOT NULL` |
| `updated_at` | `TIMESTAMP` | `NOT NULL` |

### Tabela `reservations`
| Kolumna | Typ SQL | Ograniczenia |
| :--- | :--- | :--- |
| `id` | `BIGINT GENERATED BY DEFAULT AS IDENTITY` | `PRIMARY KEY` |
| `reservation_number` | `VARCHAR(32)` | `NOT NULL`, `UNIQUE` (np. `PGL-8F3A2C1B`) |
| `flight_id` | `BIGINT` | `NOT NULL`, `FK -> flights(id) ON DELETE RESTRICT` |
| `passenger_id` | `BIGINT` | `NOT NULL`, `FK -> passengers(id) ON DELETE RESTRICT` |
| `seat_number` | `VARCHAR(4)` | `NOT NULL` |
| `created_at` | `TIMESTAMP` | `NOT NULL` |
| `updated_at` | `TIMESTAMP` | `NOT NULL` |

**Dodatkowe indeksy i constrainty w `reservations`:**
* `CONSTRAINT uq_reservations_flight_seat UNIQUE (flight_id, seat_number)`
* `INDEX idx_reservations_flight_id ON reservations (flight_id)`
* `INDEX idx_reservations_passenger_id ON reservations (passenger_id)`

---

## 5. Kontrakt REST API (`/api/v1`)

**Zasada normalizacji wejścia:** normalizacja pól tekstowych (`trim` dla wszystkich pól tekstowych, w tym `phoneNumber`, `origin`, `destination`, `firstName`, `lastName`; dodatkowo `uppercase` dla `flightNumber` i `seatNumber` oraz `lowercase` dla `email`) odbywa się w **compact constructorach** rekordów DTO (z zabezpieczeniem przed `null`), dzięki czemu wykonuje się w trakcie deserializacji JSON — zanim Spring uruchomi walidację `@Valid`.

**Zasada filtrowania opcjonalnych parametrów query:** puste lub białe stringi (np. `?origin=` lub `?search=%20`) są ignorowane. Filtrowanie wielokryterialne implementuj poprzez **Spring Data `Specification` (`JpaSpecificationExecutor`)** z dynamicznym dokładaniem predykatów `LOWER(...) LIKE ...` wyłącznie dla niepustych parametrów — gwarantuje to pełną zgodność między H2 a PostgreSQL 16 (brak błędu `function lower(bytea) does not exist` przy parametrach `null` w JPQL).

### 5.1. Flights (`/api/v1/flights`)
| Metoda | Ścieżka | Opis | Kody odpowiedzi |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/flights` | Lista wszystkich lotów (opcjonalne filtry query: `origin`, `destination`, `tripType`) | `200 OK` |
| `GET` | `/api/v1/flights/{id}` | Szczegóły lotu wraz z posortowaną listą zajętych miejsc | `200 OK`, `404 Not Found` |
| `GET` | `/api/v1/flights/{id}/seats` | Mapa kabiny: `rows`, `columns`, `reservedSeats`, `availableSeatsCount` | `200 OK`, `404 Not Found` |
| `POST` | `/api/v1/flights` | Utworzenie nowego lotu | `201 Created`, `400 Bad Request`, `409 Conflict` |
| `PUT` | `/api/v1/flights/{id}` | Modyfikacja lotu | `200 OK`, `400 Bad Request`, `404 Not Found`, `409 Conflict` |
| `DELETE` | `/api/v1/flights/{id}` | Usunięcie lotu (blokowane, jeśli ma rezerwacje) | `204 No Content`, `404 Not Found`, `409 Conflict` |

**Wydajność (`GET /api/v1/flights`):** zajęte miejsca (`reservedSeats`) dla listy lotów należy pobierać **jednym zapytaniem zbiorczym** (`WHERE flight_id IN (...)` zgrupowanym do `Map<Long, List<String>>`, z pominięciem zapytania gdy lista lotów jest pusta), aby uniknąć problemu zapytań N+1, oraz sortować deterministycznie (numerycznie po rzędzie, następnie alfabetycznie po kolumnie).

**`FlightRequest` (POST/PUT):**
```json
{
  "flightNumber": "LO381",
  "origin": "Warsaw (WAW)",
  "destination": "London (LHR)",
  "departureDateTime": "2027-06-20T08:30:00",
  "returnDepartureDateTime": null,
  "durationMinutes": 165,
  "tripType": "ONE_WAY"
}
```
*Walidacja:*
* `flightNumber`: `@NotBlank`, regex `^[A-Z0-9]{2,10}$` (po normalizacji uppercase + trim w DTO).
* `origin`, `destination`: `@NotBlank`, max 100 znaków; `origin` nie może być równe `destination` (case-insensitive).
* `departureDateTime`: `@NotNull`.
* `durationMinutes`: `@NotNull`, `@Min(15)`, `@Max(1440)`.
* `tripType`: `@NotNull` (`ONE_WAY` | `ROUND_TRIP`).
* `returnDepartureDateTime`: musi być `null` dla `ONE_WAY`; dla `ROUND_TRIP` jest **wymagane** (`!= null`) i musi być późniejsze niż `departureDateTime.plusMinutes(durationMinutes)`.

**`FlightResponse`:**
```json
{
  "id": 1,
  "flightNumber": "LO381",
  "origin": "Warsaw (WAW)",
  "destination": "London (LHR)",
  "departureDateTime": "2027-06-20T08:30:00",
  "returnDepartureDateTime": null,
  "durationMinutes": 165,
  "tripType": "ONE_WAY",
  "departed": false,
  "reservedSeats": ["2A", "12B"]
}
```

**`FlightSeatsResponse` (`GET /api/v1/flights/{id}/seats`):**
```json
{
  "rows": [1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20],
  "columns": ["A", "B", "C", "D", "E", "F"],
  "reservedSeats": ["2A", "12B"],
  "availableSeatsCount": 118
}
```

---

### 5.2. Passengers (`/api/v1/passengers`)
| Metoda | Ścieżka | Opis | Kody odpowiedzi |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/passengers` | Lista pasażerów (opcjonalny filtr `search` po imieniu/nazwisku/emailu) | `200 OK` |
| `GET` | `/api/v1/passengers/{id}` | Szczegóły pasażera | `200 OK`, `404 Not Found` |
| `POST` | `/api/v1/passengers` | Utworzenie pasażera | `201 Created`, `400 Bad Request`, `409 Conflict` |
| `PUT` | `/api/v1/passengers/{id}` | Modyfikacja danych pasażera | `200 OK`, `400 Bad Request`, `404 Not Found`, `409 Conflict` |
| `DELETE` | `/api/v1/passengers/{id}` | Usunięcie pasażera (blokowane, jeśli ma rezerwacje) | `204 No Content`, `404 Not Found`, `409 Conflict` |

**`PassengerRequest` (POST/PUT):**
```json
{
  "firstName": "Jan",
  "lastName": "Kowalski",
  "email": "jan.kowalski@example.com",
  "phoneNumber": "+48 600 123 456"
}
```
*Walidacja:*
* `firstName`, `lastName`: `@NotBlank`, 2–100 znaków (trim w DTO).
* `email`: `@NotBlank`, `@Email`, max 255 znaków, unikalny (normalizowany do lowercase + trim w DTO).
* `phoneNumber`: `@NotBlank`, trim w DTO, regex `^(?=(?:\D*\d){7,15}\D*$)\+?[0-9\s\-()]{7,20}$` (wymaga dokładnie od 7 do 15 cyfr).

**`PassengerResponse`:**
```json
{
  "id": 1,
  "firstName": "Jan",
  "lastName": "Kowalski",
  "email": "jan.kowalski@example.com",
  "phoneNumber": "+48 600 123 456"
}
```

---

### 5.3. Reservations (`/api/v1/reservations`)
| Metoda | Ścieżka | Opis | Kody odpowiedzi |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/reservations` | Lista rezerwacji (opcjonalne filtry: `flightId`, `passengerId`, `reservationNumber`) | `200 OK` |
| `GET` | `/api/v1/reservations/{id}` | Szczegóły rezerwacji | `200 OK`, `404 Not Found` |
| `POST` | `/api/v1/reservations` | Utworzenie rezerwacji + wysyłka e-maila z potwierdzeniem | `201 Created`, `400 Bad Request`, `404 Not Found`, `409 Conflict` |
| `PUT` | `/api/v1/reservations/{id}` | Modyfikacja rezerwacji (zmiana lotu, pasażera lub miejsca) | `200 OK`, `400 Bad Request`, `404 Not Found`, `409 Conflict` |
| `DELETE` | `/api/v1/reservations/{id}` | Anulowanie (usunięcie) rezerwacji | `204 No Content`, `404 Not Found`, `409 Conflict` |

**`ReservationRequest` (POST/PUT):**
```json
{
  "flightId": 1,
  "passengerId": 1,
  "seatNumber": "12A"
}
```
*Walidacja:*
* `flightId`, `passengerId`: `@NotNull`.
* `seatNumber`: `@NotBlank`, po normalizacji (trim + uppercase w DTO) musi spełniać `^([1-9]|1[0-9]|20)[A-F]$`.

**`ReservationResponse`:**
```json
{
  "id": 1,
  "reservationNumber": "PGL-8F3A2C1B",
  "flightId": 1,
  "flightNumber": "LO381",
  "origin": "Warsaw (WAW)",
  "destination": "London (LHR)",
  "departureDateTime": "2027-06-20T08:30:00",
  "seatNumber": "12A",
  "passengerId": 1,
  "passengerFullName": "Jan Kowalski",
  "passengerEmail": "jan.kowalski@example.com",
  "passengerPhoneNumber": "+48 600 123 456",
  "departed": false
}
```

---

### 5.4. Obsługa błędów (RFC 7807 `ProblemDetail`)

Wszystkie błędy przechodzą przez `GlobalExceptionHandler` (`@RestControllerAdvice`) i zwracają spójny JSON (`application/problem+json`):

```json
{
  "type": "urn:pgl:error:seat-already-reserved",
  "title": "Seat Already Reserved",
  "status": 409,
  "detail": "Seat 12A is already reserved for flight LO381",
  "timestamp": "2027-06-08T10:15:30Z"
}
```

Dla `400 Bad Request` (błędy walidacji DTO) dodatkowo dołączana jest mapa `fieldErrors` (`{ "email": "must be a well-formed email address" }`).

**Mapa wyjątków:**
* `ResourceNotFoundException` → `404 Not Found`
* `DuplicateResourceException` (duplikat `flightNumber` lub `email` pasażera) → `409 Conflict`
* `SeatAlreadyReservedException` → `409 Conflict`
* `FlightAlreadyDepartedException` → `409 Conflict`
* `ResourceInUseException` (próba usunięcia lotu lub pasażera z rezerwacjami) → `409 Conflict`
* `BusinessValidationException` (np. `origin == destination`, brak lub niepoprawna `returnDepartureDateTime`) → `400 Bad Request`
* `MethodArgumentNotValidException` → `400 Bad Request` (z mapą `fieldErrors`)
* `HttpMessageNotReadableException` (niepoprawny JSON, zły format daty, nieznany `TripType`) → `400 Bad Request`
* `MethodArgumentTypeMismatchException` (np. `GET /api/v1/flights/abc`) → `400 Bad Request`
* `DataIntegrityViolationException` (fallback przy współbieżnym wyścigu w DB) → `409 Conflict`

---

## 6. Reguły biznesowe i przypadki brzegowe

1. **Tworzenie rezerwacji (`POST /api/v1/reservations`):**
   * Sprawdzenie istnienia lotu i pasażera (`404` jeśli brak).
   * Sprawdzenie, czy lot jeszcze nie odleciał (`!flight.departureDateTime.isBefore(LocalDateTime.now(clock))` — w przeciwnym razie `409`).
   * Sprawdzenie, czy miejsce `seatNumber` na tym locie jest wolne (`existsByFlightIdAndSeatNumber` — jeśli zajęte, `409`).
   * Wygenerowanie unikalnego numeru rezerwacji `PGL-XXXXXXXX` (8 znaków uppercase hex/alphanumeric).
   * Zapis w bazie (`saveAndFlush`, aby natychmiast złapać ewentualny konflikt unikalności).
   * Publikacja zdarzenia domenowego `ReservationCreatedEvent` (przenoszącego gotowy, niemutowalny `ReservationConfirmationMail` — nie encję JPA), które po commicie transakcji uruchamia wysyłkę e-maila do pasażera (patrz sekcja 7).
2. **Modyfikacja rezerwacji (`PUT /api/v1/reservations/{id}`):**
   * Nie można modyfikować rezerwacji, której dotychczasowy lot już się odbył (`409`).
   * Nie można przenieść rezerwacji na docelowy lot, który już się odbył (`409`).
   * Sprawdzenie zajętości docelowego miejsca wykonuje się **z wykluczeniem własnego ID rezerwacji** (`existsByFlightIdAndSeatNumberAndIdNot`), dzięki czemu edycja bez zmiany miejsca nie rzuca fałszywego konfliktu.
   * Modyfikacja nie wysyła ponownie e-maila z potwierdzeniem.
3. **Anulowanie rezerwacji (`DELETE /api/v1/reservations/{id}`):**
   * Nie można anulować rezerwacji dla lotu, który już się odbył (`409`).
   * Po usunięciu rezerwacji miejsce natychmiast wraca do puli wolnych miejsc.
4. **Modyfikacja i usuwanie lotu / pasażera:**
   * Nie można zmodyfikować lotu, który już się odbył (`409`).
   * Nie można zmienić `flightNumber` na już używany przez inny lot (`409`), ani `email` pasażera na używany przez innego pasażera (`409`).
   * Nie można usunąć lotu lub pasażera, który ma co najmniej jedną rezerwację (`409` z podaną liczbą powiązanych rezerwacji).

---

## 7. Wysyłka powiadomień e-mail

* **Kiedy wysyłamy:** wyłącznie po poprawnym utworzeniu rezerwacji (`POST /api/v1/reservations`), **po zatwierdzeniu transakcji bazodanowej**.
* **Oddzielenie od transakcji DB:** `ReservationService` publikuje zdarzenie `ReservationCreatedEvent(ReservationConfirmationMail mail)` przez `ApplicationEventPublisher` (przekazując niemutowalny payload złożony jeszcze w transakcji, aby uniknąć `LazyInitializationException` po jej zamknięciu). Listener `ReservationNotificationListener` z adnotacją `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` wywołuje `NotificationService.sendReservationConfirmation(...)`. Dzięki temu nie blokujemy połączenia z bazą na czas komunikacji SMTP i nie wysyłamy maila, jeśli commit transakcji się nie powiedzie.
* **Wymagana treść wiadomości (minimum z zadania + kontekst):**
  * Temat: `Flight Reservation Confirmation - {reservationNumber} ({flightNumber})`
  * Treść (czytelny plain-text lub HTML + plain-text): imię i nazwisko pasażera, **numer rezerwacji**, **numer lotu**, **data i godzina wylotu**, trasa (`origin → destination`) oraz wybrane miejsce (`seatNumber`).
* **Implementacje kontrolowane przez konfigurację (`app.mail.enabled`):**
  * `SmtpNotificationService` (aktywna domyślnie w profilu `docker` i przy skonfigurowanym SMTP) — wysyła przez `JavaMailSender` (domyślnie do kontenera **Mailpit** na `mailpit:1025`). Wyjątek `MailException` musi być przechwycony i zalogowany na poziomie `ERROR`, aby niedostępność serwera SMTP nie zmieniała odpowiedzi `201 Created` na `500 Internal Server Error` dla już zapisanej rezerwacji.
  * `LoggingNotificationService` (aktywna w profilu `local` oraz `test`, gdy `app.mail.enabled=false`) — wypisuje pełną treść wygenerowanego maila w logach aplikacji, dzięki czemu aplikacja działa bezbłędnie bez Dockera.

---

## 8. Strategia testowania

Wszystkie testy muszą przechodzić pojedynczą komendą `./mvnw test` **bez wymogu działającego Dockera** (profil `test` korzysta z H2 `MODE=PostgreSQL` + Flyway wyłącznie ze schematem `V1`, bez seeda). Aby domyślny `maven-surefire-plugin` uruchamiał wszystkie testy, klasy integracyjne stosują sufiks `*IntegrationTest`.

1. **Testy jednostkowe (JUnit 5 + Mockito + AssertJ):**
   * `FlightServiceTest`: CRUD, walidacja `origin == destination`, walidacja `ROUND_TRIP` / `returnDepartureDateTime`, blokada duplikatu `flightNumber`, blokada edycji przeszłego lotu, blokada usunięcia lotu z rezerwacjami.
   * `PassengerServiceTest`: CRUD, normalizacja i unikalność emaila, blokada usunięcia pasażera z rezerwacjami.
   * `ReservationServiceTest` (ze stałym `Clock.fixed(...)`): poprawne utworzenie + publikacja `ReservationCreatedEvent` z dokładnymi danymi (`reservationNumber`, `flightNumber`, `departureDateTime`), blokada podwójnego miejsca (`SeatAlreadyReservedException`), blokada rezerwacji/edycji/usunięcia po wylocie, edycja bez zmiany miejsca (brak fałszywego konfliktu), edycja na zajęte miejsce (`409`), dynamiczna flaga `departed`.
   * `SmtpNotificationServiceTest`: weryfikacja zawartości generowanego maila (obecność numeru rezerwacji, numeru lotu i daty wylotu) oraz sprawdzenie, że `MailException` rzucony przez `JavaMailSender` jest przechwytywany i nie propaguje wyjątku w górę.
2. **Testy integracyjne API (`@SpringBootTest` + `MockMvc`, sufiks `*IntegrationTest`):**
   * **Izolacja, daty i transakcje:** klasy `*IntegrationTest` nie używają `@Transactional` na metodach testowych (aby poprawnie wyzwalać `@TransactionalEventListener(AFTER_COMMIT)`), czyszczą tabele w `@BeforeEach` w kolejności respektującej klucze obce (`reservations` → `flights`, `passengers`) oraz używają dat relatywnych (`LocalDateTime.now(clock).plusDays(7)` / `.minusDays(7)`), aby testy nigdy nie przeterminowały się w czasie.
   * Pełny cykl CRUD dla lotów, pasażerów i rezerwacji (w tym filtrowanie i ignorowanie pustych parametrów query, np. `?origin=`).
   * Walidacja danych wejściowych (`400` + `fieldErrors` w `ProblemDetail`, w tym niepoprawny JSON i błędny typ parametru ścieżki).
   * Scenariusze konfliktów (`409`: podwójne miejsce, usunięcie lotu/pasażera z rezerwacjami, rezerwacja przeszłego lotu).
   * Weryfikacja mocka `NotificationService` (`@MockitoBean`) podczas `POST /api/v1/reservations`.

---

## 9. Uruchamianie i konteneryzacja

### Ścieżka główna (Docker Compose)
Komenda: `docker compose up --build`
* `postgres`: PostgreSQL 16 + healthcheck (`pg_isready`).
* `mailpit`: `axllent/mailpit`, SMTP `1025`, panel WWW pod `http://localhost:8025`.
* `backend`: Spring Boot na `http://localhost:8080`, Swagger UI pod `http://localhost:8080/swagger-ui.html`.
* `frontend` *(etap P1)*: Nginx na `http://localhost:3000` (lub `80`), proxy `/api` → `http://backend:8080`.

### Ścieżka awaryjna (lokalnie bez Dockera)
Komenda: `./mvnw spring-boot:run -Dspring-boot.run.profiles=local`
* Baza H2 in-memory (`MODE=PostgreSQL`), Flyway + dane demo, maile logowane w konsoli, Swagger UI pod `http://localhost:8080/swagger-ui.html`.

---

## 10. Zakres Frontendu (Etap P1)

Minimalistyczny, estetyczny interfejs w `frontend/` (React + TypeScript + Vite + Tailwind CSS):
* 3 przejrzyste zakładki w nawigacji: **Flights**, **Passengers**, **Reservations** + link w topbarze do **Mailpit** (`http://localhost:8025`) oraz **Swagger UI**.
* Tabele z wyszukiwaniem/filtrowaniem oraz modale/formularze do tworzenia i edycji (CRUD) + czytelna obsługa błędów `ProblemDetail` z backendu (toasty/alerty z dokładnym powodem błędu, np. przy `409 Conflict`).
* **Interaktywna mapa miejsc w samolocie** w formularzu tworzenia/edycji rezerwacji (pobierana z `GET /api/v1/flights/{id}/seats`): rzędy `1–20`, układ `A B C | przejście | D E F`, wyraźne kolory dla miejsc wolnych, zajętych i aktualnie wybranego.
* Oznaczenie badge'em statusu lotu/rezerwacji: `Upcoming` vs `Departed` (z wyłączonymi przyciskami edycji/anulowania dla `Departed`, przy zachowaniu twardej walidacji po stronie backendu).