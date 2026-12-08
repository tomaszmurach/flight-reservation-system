INSERT INTO flights (flight_number, origin, destination, departure_date_time, return_departure_date_time,
                     duration_minutes, trip_type, created_at, updated_at)
VALUES ('LO381', 'Warsaw (WAW)', 'London (LHR)', TIMESTAMP '2027-06-20 08:30:00', NULL,
        165, 'ONE_WAY', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
       ('LO27', 'Warsaw (WAW)', 'New York (JFK)', TIMESTAMP '2027-07-10 16:05:00', TIMESTAMP '2027-07-24 18:40:00',
        570, 'ROUND_TRIP', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
       ('FR1902', 'Krakow (KRK)', 'Barcelona (BCN)', TIMESTAMP '2027-09-05 06:15:00', NULL,
        185, 'ONE_WAY', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
       ('LH1347', 'Gdansk (GDN)', 'Frankfurt (FRA)', TIMESTAMP '2025-03-14 11:40:00', NULL,
        115, 'ONE_WAY', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO passengers (first_name, last_name, email, phone_number, created_at, updated_at)
VALUES ('Jan', 'Kowalski', 'jan.kowalski@example.com', '+48 600 123 456', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
       ('Anna', 'Nowak', 'anna.nowak@example.com', '+48 501 987 654', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
       ('John', 'Smith', 'john.smith@example.com', '+44 20 7946 0958', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO reservations (reservation_number, flight_id, passenger_id, seat_number, created_at, updated_at)
VALUES ('PGL-8F3A2C1B',
        (SELECT id FROM flights WHERE flight_number = 'LO381'),
        (SELECT id FROM passengers WHERE email = 'jan.kowalski@example.com'),
        '12A', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
       ('PGL-4D7E9B20',
        (SELECT id FROM flights WHERE flight_number = 'LO27'),
        (SELECT id FROM passengers WHERE email = 'anna.nowak@example.com'),
        '3C', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
       ('PGL-A1C5E3F7',
        (SELECT id FROM flights WHERE flight_number = 'LH1347'),
        (SELECT id FROM passengers WHERE email = 'john.smith@example.com'),
        '7F', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);
