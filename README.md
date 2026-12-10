# Flight Reservation System

REST API i aplikacja webowa do zarządzania **lotami**, **pasażerami** oraz **rezerwacjami miejsc**, zbudowane w oparciu o Java 21, Spring Boot 4.1 i React.

System obejmuje pełny CRUD dla wszystkich trzech zasobów, mapę miejsc dla każdego lotu (rzędy `1–20`, miejsca `A–F`), ochronę przed podwójną rezerwacją tego samego miejsca (w warstwie serwisowej i w bazie danych), reguły biznesowe dla lotów, które już się odbyły, oraz potwierdzenie e-mail dla każdej nowej rezerwacji. Każdy błąd jest zwracany w formacie RFC 7807 `ProblemDetail`.

Aplikacja SPA w React pozwala zarządzać wszystkimi trzema zasobami i wybierać miejsca na interaktywnej mapie kabiny. Pokazuje, ile ze 120 miejsc każdego lotu jest zajętych, oznacza loty w pełni zarezerwowane i stronicuje listę rezerwacji.

Cały stos (interfejs webowy + API + PostgreSQL 16 + Mailpit) uruchamia się przez Docker Compose. Do szybkiego uruchomienia lokalnego dostępny jest tryb bez Dockera (baza H2 w pamięci), a zestaw testów w ogóle nie wymaga Dockera.

## Stack technologiczny

| Obszar | Technologia |
| :--- | :--- |
| Język / środowisko | Java 21 (Eclipse Temurin) |
| Framework | Spring Boot 4.1.3 (Web MVC, Data JPA, Validation, Mail, Actuator) |
| Persystencja | Hibernate ORM 7, PostgreSQL 16, H2 (`MODE=PostgreSQL`) dla testów i profilu `local` |
| Migracje schematu | Flyway |
| Dokumentacja API | OpenAPI 3 przez springdoc-openapi 3.1.1 (Swagger UI) |
| Poczta e-mail | Spring Mail (`JavaMailSender`) + [Mailpit](https://mailpit.axllent.org/) jako lokalny serwer SMTP i skrzynka odbiorcza |
| Testy | JUnit 5, Mockito, AssertJ, Spring MockMvc |
| Frontend | React 19, TypeScript, Vite, Tailwind CSS 4, React Router; Vitest i ESLint |
| Budowanie / pakowanie | Maven (wrapper w repozytorium), wieloetapowe obrazy Docker, Nginx dla interfejsu webowego, Docker Compose |

## Szybki start

### Opcja A: Docker Compose (zalecana)

Wymagania: Docker z Docker Compose v2. Porty `3000`, `8080`, `5432`, `1025` i `8025` muszą być wolne.

Stos odczytuje dane dostępowe do bazy z pliku `.env`, który nie jest commitowany do repozytorium. Najpierw utwórz go na podstawie szablonu:

```bash
cp .env.example .env            # Linux / macOS
docker compose up --build
```

```powershell
Copy-Item .env.example .env     # Windows PowerShell
docker compose up --build
```

Jeśli brakuje pliku `.env`, `docker compose` natychmiast przerywa uruchomienie z komunikatem takim jak `required variable POSTGRES_PASSWORD is missing a value: Copy .env.example to .env`. Nie powstaje żaden kontener ani wolumen. Żadne hasło nie ma wartości domyślnej ani w `docker-compose.yml`, ani w konfiguracji aplikacji.

Compose uruchamia cztery usługi:

| Usługa | Obraz | Przeznaczenie |
| :--- | :--- | :--- |
| `postgres` | `postgres:16-alpine` | Baza danych z nazwanym wolumenem `postgres-data`; healthcheck przez `pg_isready` |
| `mailpit` | `axllent/mailpit:v1.34.1` | Serwer SMTP na porcie `1025` i skrzynka webowa na porcie `8025` |
| `backend` | budowany z `Dockerfile` | API na porcie `8080`; startuje po osiągnięciu stanu healthy przez PostgreSQL; healthcheck przez Actuator |
| `frontend` | budowany z `frontend/Dockerfile` | Nginx serwujący interfejs webowy na porcie `3000` i przekierowujący `/api/` do backendu; startuje po osiągnięciu stanu healthy przez backend |

Przy pierwszym uruchomieniu Flyway tworzy schemat i ładuje [dane demonstracyjne](#dane-demonstracyjne). Otwórz aplikację webową pod adresem http://localhost:3000.

Przydatne polecenia:

```bash
docker compose logs -f backend   # podgląd logów aplikacji na żywo
docker compose down              # zatrzymanie z zachowaniem wolumenu bazy danych
docker compose down -v           # zatrzymanie i usunięcie wszystkich danych (kolejny start załaduje seed od nowa)
```

### Opcja B: Lokalnie bez Dockera

Wymagania: JDK 21. Aplikacja działa na bazie H2 w pamięci (`MODE=PostgreSQL`) z tymi samymi migracjami Flyway i danymi demonstracyjnymi. Wiadomości e-mail są wypisywane w logach aplikacji zamiast wysyłane przez SMTP.

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
```

Dane są przechowywane w pamięci i resetują się przy każdym restarcie.

### Opcja C: Serwer deweloperski frontendu

Wymagania: Node.js 22 (22.12 lub nowszy). Serwer deweloperski Vite serwuje interfejs webowy z hot reloadem i przekierowuje `/api` do `http://localhost:8080`, dlatego najpierw uruchom backend w opcji A lub B.

```bash
cd frontend
npm ci
npm run dev        # http://localhost:5173
```

Pozostałe skrypty: `npm run build` (sprawdzenie typów i produkcyjny build w `frontend/dist`), `npm run lint` oraz `npm test`.

### Adresy URL

| Zasób | URL | Dostępny w |
| :--- | :--- | :--- |
| Interfejs webowy | http://localhost:3000 | Docker |
| Interfejs webowy (serwer dev) | http://localhost:5173 | `npm run dev` |
| Swagger UI | http://localhost:8080/swagger-ui.html | Docker, local |
| Specyfikacja OpenAPI (JSON) | http://localhost:8080/v3/api-docs | Docker, local |
| Healthcheck | http://localhost:8080/actuator/health | Docker, local |
| Skrzynka Mailpit | http://localhost:8025 | Docker |
| Konsola H2 | http://localhost:8080/h2-console (JDBC URL `jdbc:h2:mem:flightreservation`, użytkownik `sa`, puste hasło; łączy się z działającą bazą w pamięci zainicjalizowaną ustawieniami z `application-local.yml`) | local |

## Konfiguracja

Wszystkie ustawienia są odczytywane ze zmiennych środowiskowych. Przy korzystaniu z Docker Compose umieść je w pliku `.env`.

| Zmienna | Domyślna wartość | Opis |
| :--- | :--- | :--- |
| `POSTGRES_DB` | *(wymagana)* | Nazwa bazy danych; używana również do zbudowania adresu JDBC backendu |
| `POSTGRES_USER` | *(wymagana)* | Użytkownik bazy danych |
| `POSTGRES_PASSWORD` | *(wymagana)* | Hasło do bazy danych |
| `POSTGRES_HOST_PORT` | `5432` | Port hosta do podłączenia klienta bazy danych (zbindowany wyłącznie na `127.0.0.1`) |
| `FRONTEND_HOST_PORT` | `3000` | Port hosta dla interfejsu webowego (zbindowany wyłącznie na `127.0.0.1`) |
| `MAIL_ENABLED` | `true` | `true` wysyła e-maile przez SMTP; `false` wyłącznie je loguje |
| `MAIL_FROM` | `no-reply@pgl-flights.local` | Adres nadawcy e-maili z potwierdzeniem |
| `MAIL_HOST` | `mailpit` | Host serwera SMTP |
| `MAIL_PORT` | `1025` | Port serwera SMTP |
| `MAIL_USERNAME` / `MAIL_PASSWORD` | *(puste)* | Dane uwierzytelniania SMTP |
| `MAIL_SMTP_AUTH` | `false` | Włącza uwierzytelnianie SMTP |
| `MAIL_SMTP_STARTTLS` | `false` | Włącza STARTTLS |

Aby użyć prawdziwego serwera SMTP zamiast Mailpita, nie trzeba zmieniać kodu. Dodaj poniższe wpisy do `.env` i odtwórz kontener `backend` poleceniem `docker compose up -d backend`. Samo `docker compose restart` nie wczytuje zmian z `.env`.

```dotenv
MAIL_HOST=smtp.example.com
MAIL_PORT=587
MAIL_USERNAME=your-user
MAIL_PASSWORD=your-password
MAIL_SMTP_AUTH=true
MAIL_SMTP_STARTTLS=true
MAIL_FROM=reservations@your-domain.com
```

## Dane demonstracyjne

Profile `docker` i `local` ładują dane demonstracyjne przy starcie. Testy automatyczne startują na pustym schemacie.

| Lot | Trasa | Wylot | Typ | Zajęte miejsca | Co pokazuje |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `LH1347` | Gdansk (GDN) → Frankfurt (FRA) | 2025-03-14 11:40 | `ONE_WAY` | `7F` | Lot po wylocie z rezerwacją: nie można go edytować ani usunąć (`409`), a jego rezerwacji nie można zmienić ani anulować |
| `AF1147` | Warsaw (WAW) → Paris (CDG) | 2025-05-10 09:15 | `ONE_WAY` | brak | Lot po wylocie bez rezerwacji: nie można go edytować, ale można go usunąć (`204`) |
| `LO381` | Warsaw (WAW) → London (LHR) | 2027-06-20 08:30 | `ONE_WAY` | `1A`, `12A`, `12B` | Nadchodzący lot z kilkoma rezerwacjami |
| `LO27` | Warsaw (WAW) → New York (JFK) | 2027-07-10 16:05, powrót 2027-07-24 18:40 | `ROUND_TRIP` | `3C` | Lot w obie strony |
| `BA851` | Warsaw (WAW) → London (LHR) | 2027-08-15 12:30 | `ONE_WAY` | wszystkie 120 | Lot w pełni zarezerwowany (`120 / 120`, brak wolnych miejsc) |
| `FR1902` | Krakow (KRK) → Barcelona (BCN) | 2027-09-05 06:15 | `ONE_WAY` | brak | Pusty nadchodzący lot |

| Pasażer | E-mail | Rezerwacje |
| :--- | :--- | :--- |
| Jan Kowalski | `jan.kowalski@example.com` | `PGL-8F3A2C1B` (`LO381`, `12A`) |
| Anna Nowak | `anna.nowak@example.com` | `PGL-5C8E1A73` (`LO381`, `1A`), `PGL-4D7E9B20` (`LO27`, `3C`) |
| John Smith | `john.smith@example.com` | `PGL-A1C5E3F7` (`LH1347`, `7F`, lot po wylocie) |
| Łukasz Wiśniewski | `lukasz.wisniewski@example.com` | brak, więc można go usunąć (`204`); jego imię i nazwisko pozwala sprawdzić obsługę UTF-8 w Mailpicie |
| Maria Zielińska | `maria.zielinska@example.com` | `PGL-9E2B7D46` (`LO381`, `12B`) oraz wszystkie 120 miejsc lotu `BA851` (`PGL-F000001A` … `PGL-F000020F`) |

Łącznie w bazie jest 6 lotów, 5 pasażerów i 125 rezerwacji — wystarczająco dużo, aby przetestować paginację listy rezerwacji w interfejsie webowym.

## Przegląd API

Ścieżka bazowa: `/api/v1`. Wszystkie ciała żądań i odpowiedzi są w formacie JSON. Pełny kontrakt dokumentuje Swagger UI.

| Zasób | Endpointy |
| :--- | :--- |
| Flights | `GET /flights` (filtry: `origin`, `destination`, `tripType`) · `GET /flights/{id}` · `GET /flights/{id}/seats` · `POST /flights` · `PUT /flights/{id}` · `DELETE /flights/{id}` |
| Passengers | `GET /passengers` (filtr: `search` po imieniu, nazwisku i adresie e-mail) · `GET /passengers/{id}` · `POST /passengers` · `PUT /passengers/{id}` · `DELETE /passengers/{id}` |
| Reservations | `GET /reservations` (filtry: `flightId`, `passengerId`, `reservationNumber`) · `GET /reservations/{id}` · `POST /reservations` · `PUT /reservations/{id}` · `DELETE /reservations/{id}` |

Filtry tekstowe wyszukują fragment tekstu bez rozróżniania wielkości liter („contains”). Puste lub złożone z samych spacji wartości są ignorowane, a znaki `%` i `_` są dopasowywane dosłownie.

Najważniejsze reguły biznesowe:

- Miejsce można zarezerwować tylko raz w ramach danego lotu (`409 seat-already-reserved`).
- Nie można tworzyć, modyfikować ani anulować rezerwacji dla lotu, który już się odbył, a lotu po wylocie nie można edytować (`409 flight-already-departed`).
- Nie można usunąć lotu ani pasażera posiadającego rezerwacje (`409 resource-in-use`).
- `flightNumber` oraz `email` pasażera są unikalne (`409 duplicate-resource`).
- Utworzenie nowej rezerwacji wyzwala wysyłkę e-maila z potwierdzeniem po zatwierdzeniu transakcji w bazie. Edycja rezerwacji nie wysyła e-maila.

### Przykłady

Przykłady używają składni bash. W PowerShellu wywołuj `curl.exe` z odpowiednim cytowaniem albo skorzystaj ze Swagger UI.

```bash
# Lista lotów z Warszawy
curl "http://localhost:8080/api/v1/flights?origin=warsaw"

# Mapa miejsc lotu
curl http://localhost:8080/api/v1/flights/1/seats

# Utworzenie pasażera (dane są przycinane, a adres e-mail zamieniany na małe litery)
curl -X POST http://localhost:8080/api/v1/passengers \
  -H "Content-Type: application/json" \
  -d '{"firstName":"Ewa","lastName":"Zielinska","email":"Ewa.Zielinska@example.com","phoneNumber":"+48 512 345 678"}'

# Rezerwacja miejsca 14C na locie LO381 (id 1) dla Łukasza Wiśniewskiego (id 4); potwierdzenie pojawi się w Mailpicie
# (http://localhost:8025)
curl -X POST http://localhost:8080/api/v1/reservations \
  -H "Content-Type: application/json" \
  -d '{"flightId":1,"passengerId":4,"seatNumber":"14c"}'
```

Próba rezerwacji już zajętego miejsca zwraca `409 Conflict`:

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

Błędy walidacji (`400`) zawierają dodatkowo mapę `fieldErrors`, na przykład `{"email": "must be a well-formed email address"}`.

E-mail z potwierdzeniem ma temat `Flight Reservation Confirmation - {reservationNumber} ({flightNumber})`. Treść zawiera imię i nazwisko pasażera, numer rezerwacji, numer lotu, datę i godzinę wylotu, trasę oraz numer miejsca.

## Decyzje architektoniczne

1. **Miejsce należy do rezerwacji, a nie do lotu.** Jeden lot może mieć wiele rezerwacji, więc `seat_number` znajduje się w tabeli `reservations`. `FlightResponse` udostępnia posortowaną listę zajętych miejsc (`reservedSeats`), a `/flights/{id}/seats` zwraca pełną mapę kabiny.
2. **Loty posiadają datę wylotu.** Treść zadania wymaga daty wylotu w e-mailu z potwierdzeniem oraz informacji „czy wylot już się odbył”, dlatego `Flight` przechowuje `departureDateTime`, a dla lotów w obie strony także `returnDepartureDateTime`.
3. **Znormalizowane tabele, płaskie DTO.** Tabela `reservations` przechowuje wyłącznie klucze obce, dzięki czemu zmiana adresu e-mail lub numeru telefonu pasażera od razu odzwierciedla się w jego rezerwacjach. `ReservationResponse` pozostaje płaskim obiektem zawierającym wszystkie dane lotu i pasażera potrzebne klientowi.
4. **`departed` wyliczane na podstawie wstrzykiwanego `Clock` w strefie `Europe/Warsaw`.** Flaga nie jest zapisywana w bazie: obliczana jest jako `departureDateTime.isBefore(LocalDateTime.now(clock))`. Bean `Clock` jest przypięty do `Europe/Warsaw`, dzięki czemu kontener działający w UTC zwraca identyczne wyniki, a testy używają `Clock.fixed(...)` dla pełnej deterministyczności. Z tego samego `Clock` korzysta JPA Auditing (`created_at` / `updated_at`). Skrypt z danymi demo uzupełnia kolumny audytowe bazodanowym `CURRENT_TIMESTAMP`; nie są one zwracane przez API.
5. **Polityka usuwania i edycji.** Usunięcie lotu lub pasażera z istniejącymi rezerwacjami zwraca `409`. Tę samą regułę wymusza baza danych przez `ON DELETE RESTRICT`. Lot można utworzyć z datą przeszłą na potrzeby demo, ale gdy już odleciał, nie można modyfikować ani samego lotu, ani jego rezerwacji.
6. **Dwustopniowa ochrona przed podwójną rezerwacją.** `ReservationService` najpierw sprawdza, czy miejsce jest wolne, i zwraca czytelny błąd `409 seat-already-reserved`. Ograniczenie `uq_reservations_flight_seat UNIQUE (flight_id, seat_number)` wyłapuje współbieżne żądania, które przeszły to sprawdzenie w tej samej chwili. `saveAndFlush` ujawnia naruszenie wewnątrz obsługi żądania, a globalny handler mapuje je na ten sam kod `409`. Na PostgreSQL 12 równoległych żądań o to samo miejsce daje dokładnie jedno `201` i jedenaście odpowiedzi `409`.
7. **Jednolity układ kabiny.** Każdy lot ma rzędy `1–20` i miejsca `A–F` (120 miejsc). Numery miejsc są przycinane, zamieniane na wielkie litery i walidowane wyrażeniem `^([1-9]|1[0-9]|20)[A-F]$`.
8. **Unikalność `flightNumber` jako świadome uproszczenie.** Rzeczywiste linie lotnicze używają tego samego numeru lotu codziennie, więc naturalnym kluczem byłoby `(flight_number, departure_date_time)`. Tutaj unikalny numer lotu upraszcza API i interfejs użytkownika. Zastosowanie sztucznego klucza `id` pozwala w przyszłości poluzować tę regułę bez łamania referencji.
9. **Brak leniwego ładowania poza transakcjami i brak zapytań N+1.** Opcja `spring.jpa.open-in-view` jest wyłączona. Zapytania o rezerwacje ładują lot i pasażera jednym zapytaniem przez `@EntityGraph`. Zajęte miejsca dla listy lotów pobierane są jednym zapytaniem `WHERE flight_id IN (...)` (pomijanym dla pustej listy) i sortowane najpierw po numerze rzędu, a potem po literze miejsca.
10. **E-mail wysyłany po commicie i nigdy nie psuje odpowiedzi API.** `ReservationService` publikuje zdarzenie `ReservationCreatedEvent` niosące niemutowalny record, a nie encję JPA. `@TransactionalEventListener(phase = AFTER_COMMIT)` wysyła e-mail dopiero po trwałym zapisie w bazie, więc nic nie wychodzi przy rollbacku transakcji i połączenie bazodanowe nie jest blokowane na czas komunikacji SMTP. Timeouty połączenia, odczytu i zapisu SMTP wynoszą 5 s. Wyjątek `MailException` jest logowany na poziomie `ERROR`, a klient nadal otrzymuje `201 Created`. Przy `MAIL_ENABLED=false` implementacja logująca zastępuje SMTP.
11. **Błędy zgodne z RFC 7807.** Pojedynczy `@RestControllerAdvice` zamienia wyjątki domenowe, błędy Bean Validation, niepoprawny JSON, błędne typy parametrów i naruszenia ograniczeń bazy na `application/problem+json`. Każda odpowiedź ma stabilny typ `urn:pgl:error:*` oraz `timestamp`.
12. **Opcjonalne filtry oparte o Spring Data `Specification`.** Predykat jest dodawany tylko dla niepustego parametru. Unika to błędu PostgreSQL `function lower(bytea) does not exist`, jaki wywołują parametry `null` w JPQL, i gwarantuje identyczne działanie na H2 oraz PostgreSQL.
13. **Obraz kontenerowy.** Wieloetapowy build rozwiązuje zależności Mavena w osobnej, cache'owanej warstwie. JAR Spring Boota jest rozpakowywany na warstwy (`extract --layers`), więc zmiana kodu przebudowuje wyłącznie ~100 kB warstwę aplikacji. Obraz działa na `eclipse-temurin:21-jre-alpine` jako użytkownik bez uprawnień roota i ustawia `MaxRAMPercentage`, aby JVM respektowała limity pamięci kontenera.
14. **Interfejs webowy serwowany przez Nginx pod tym samym originem co API.** Nginx serwuje statyczny build Reacta i przekierowuje `/api/` do backendu, dzięki czemu przeglądarka rozmawia z jednym originem, a backend nie potrzebuje konfiguracji CORS. Serwer deweloperski Vite przekierowuje `/api` w ten sam sposób. Nginx rozwiązuje host `backend` dla każdego żądania przez DNS Dockera, więc uruchamia się nawet przy wyłączonym backendzie i odnajduje kontener po jego restarcie. Nieznane ścieżki wracają do `index.html` na potrzeby routingu po stronie klienta. Zasoby z hashami są cache'owane przez rok, a `index.html` zawsze rewalidowany. UI powiela reguły walidacji API dla szybkiego feedbacku, ale źródłem prawdy pozostaje API: każdy `ProblemDetail` jest pokazywany użytkownikowi, z `fieldErrors` obok odpowiednich pól.

## Testy

```bash
./mvnw test          # Linux / macOS
.\mvnw.cmd test      # Windows
```

Zestaw testów nie wymaga Dockera ani żadnych uruchomionych usług. Profil `test` używa H2 w trybie PostgreSQL z tą samą migracją schematu Flyway, bez danych demonstracyjnych.

- **Testy jednostkowe** (`*Test`, JUnit 5 + Mockito + AssertJ) pokrywają reguły serwisowe: loty po wylocie sprawdzane względem stałego `Clock`, konflikty miejsc, unikalność, walidację lotów w obie strony oraz ochronę przed usuwaniem. Obejmują także normalizację i walidację DTO, układ kabiny, mapowanie błędów oraz treść e-maila SMTP, w tym obsługę `MailException`.
- **Testy integracyjne** (`*IntegrationTest`, `@SpringBootTest` + MockMvc) testują każdy endpoint po HTTP. Sprawdzają kody statusu, treść `ProblemDetail`, filtry, aktualizację mapy miejsc oraz wysyłkę powiadomienia e-mail po commicie (`@MockitoBean`). Każdy test startuje na czystych tabelach i używa dat relatywnych względem wstrzykiwanego `Clock`. Testy nie są owinięte w `@Transactional`, dzięki czemu listenery `AFTER_COMMIT` wykonują się naprawdę.

Interfejs webowy posiada własne testy jednostkowe (Vitest) dla parsowania `ProblemDetail`, walidacji formularzy, obsługi dat, paginacji oraz reguł mapy kabiny:

```bash
cd frontend
npm ci
npm test
```

## Struktura projektu

```text
src/main/java/com/pgl/flightreservation/
├── config/          # Clock (Europe/Warsaw), JPA auditing, OpenAPI, locale
├── common/          # Wyjątki domenowe, GlobalExceptionHandler (ProblemDetail), bazowa encja audytowa
├── flight/          # Encja Flight, układ kabiny, CRUD, filtry, mapa miejsc
├── passenger/       # Encja Passenger, CRUD, wyszukiwanie
├── reservation/     # Encja Reservation, reguły biznesowe, generator numerów rezerwacji
└── notification/    # E-mail z potwierdzeniem: zdarzenie, listener after-commit, implementacja SMTP i logująca
src/main/resources/
├── db/migration/    # V1: schemat (używany przez każdy profil)
├── db/seed/         # V2: dane demonstracyjne (tylko profile docker i local)
└── application*.yml # Profile: domyślny, docker, local, test
frontend/
├── src/api/         # Typowany klient API, parsowanie ProblemDetail
├── src/components/  # Layout, mapa kabiny, modale, toasty, paginacja, komponenty formularzy
├── src/features/    # Widoki Flights, Passengers i Reservations wraz z formularzami
├── src/hooks/       # Pobieranie danych z anulowaniem żądań, debounce, stan błędów formularza
├── src/utils/       # Formatowanie dat bez przesunięć stref czasowych, helpery mapy miejsc i paginacji
├── nginx.conf       # Pliki statyczne, SPA fallback, reverse proxy /api/
└── Dockerfile       # Etap budowania Node, etap uruchomieniowy Nginx
```