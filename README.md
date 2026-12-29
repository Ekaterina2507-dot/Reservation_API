# Meeting Room Reservations

Backend REST API do rezerwowania sal spotkań. Projekt realizuje wymagania zadania
rekrutacyjnego Java Developer (Junior) firmy Codepred.

## Technologie

- Java 17+ (kod kompilowany do wersji 17)
- Spring Boot 3.5.8, Spring Web, Spring Data JPA, Hibernate
- Jakarta Bean Validation
- H2 w trybie plikowym (relacyjna baza danych)
- Maven, JUnit 5, Spring Boot Test, MockMvc

## Uruchomienie

Wymagania: JDK w wersji 17 lub nowszej oraz Maven 3.6.3+.

W katalogu zawierającym `pom.xml` uruchom:

```bash
mvn spring-boot:run
```

API będzie dostępne pod adresem `http://localhost:8080/api/reservations`.

Alternatywnie można zbudować i uruchomić samodzielny plik JAR:

```bash
mvn clean package
java -jar target/codepred-reservations-1.0.0.jar
```

Baza danych i tabela są tworzone automatycznie przy pierwszym uruchomieniu.
Dane aplikacji przechowywane są w katalogu `data/` względem katalogu roboczego
i pozostają po zatrzymaniu aplikacji. Testy korzystają z odrębnej bazy w pamięci.

## Struktura projektu

```text
src/main/java/pl/meetingrooms/reservations/
├── ReservationApplication.java
├── controller/   # endpointy REST oraz obsługa wyjątków
├── dto/          # dane wejściowe, odpowiedzi i błędy API
├── exception/    # wyjątki biznesowe
├── model/        # encja Reservation oraz jej status
├── repository/   # operacje bazodanowe i zapytanie o konflikt
└── service/      # logika biznesowa i transakcje
src/main/resources/application.yml
src/test/         # testy integracyjne oraz konfiguracja testowej bazy
requests.http     # przykładowe żądania (m.in. IntelliJ HTTP Client)
DECISIONS.md      # krótka notatka projektowa
```

## Endpointy

| Metoda | Ścieżka | Wynik |
|---|---|---|
| POST | `/api/reservations` | 201 Created, rezerwacja i nagłówek Location |
| GET | `/api/reservations/{id}` | 200 OK, jedna rezerwacja |
| GET | `/api/reservations` | 200 OK, wszystkie rezerwacje |
| GET | `/api/reservations?roomName=Room%20A` | 200 OK, rezerwacje wybranej sali |
| PATCH | `/api/reservations/{id}/cancel` | 200 OK, rezerwacja w statusie CANCELLED |

### Model rezerwacji

| Pole | Typ | Opis |
|---|---|---|
| id | liczba całkowita | identyfikator generowany przez bazę |
| roomName | tekst | nazwa sali (1–100 znaków) |
| reservedBy | tekst | imię i nazwisko osoby rezerwującej (1–150 znaków) |
| startTime | data i czas | początek rezerwacji w ISO 8601 |
| endTime | data i czas | koniec rezerwacji w ISO 8601 |
| status | enum | ACTIVE lub CANCELLED |

Identyfikator i status są nadawane przez aplikację, a nie klienta.
Lista zawiera zarówno aktywne, jak i anulowane rezerwacje, uporządkowane
rosnąco według początku i identyfikatora. Brak wyników zwraca pustą tablicę.

### Reguły biznesowe

- Koniec rezerwacji musi być późniejszy od początku.
- Aktywne rezerwacje tej samej sali nie mogą się nakładać.
- Rezerwacje anulowane nie blokują terminu.
- Przedziały traktowane są jako półotwarte: `[startTime, endTime)`.
  Rezerwacja 10:00–11:00 nie koliduje z rezerwacją 11:00–12:00.
- Nazwy sal są porównywane bez rozróżniania wielkości liter, po usunięciu
  zewnętrznych białych znaków. Nie ma osobnego katalogu sal.
- Czas jest lokalny (`LocalDateTime`), bez strefy i przesunięcia UTC.
  Przyjęto jedną wspólną strefę czasową dla użytkowników.
- Brak zakazu rezerwacji w przeszłości, ponieważ zadanie go nie wymaga.
- Anulowanie nie usuwa rekordu. Powtórne anulowanie jest idempotentne.

Warunek konfliktu, sprawdzany w bazie:

```text
existing.startTime < requested.endTime
AND existing.endTime > requested.startTime
```

Sprawdzane są tylko rekordy ACTIVE o tej samej nazwie sali.

## Przykładowe żądania i odpowiedzi

### 1. Utworzenie rezerwacji

```http
POST /api/reservations HTTP/1.1
Content-Type: application/json

{
  "roomName": "Room A",
  "reservedBy": "Test User A",
  "startTime": "2027-01-15T10:00:00",
  "endTime": "2027-01-15T11:00:00"
}
```

Odpowiedź: **201 Created** (przykładowy identyfikator: 1).

```http
Location: http://localhost:8080/api/reservations/1
Content-Type: application/json
```

```json
{
  "id": 1,
  "roomName": "Room A",
  "reservedBy": "Test User A",
  "startTime": "2027-01-15T10:00:00",
  "endTime": "2027-01-15T11:00:00",
  "status": "ACTIVE"
}
```

### 2. Pobranie jednej rezerwacji

```http
GET /api/reservations/1
```

Odpowiedź: **200 OK**, obiekt w takim samym formacie jak przy utworzeniu.

### 3. Pobranie listy

```http
GET /api/reservations?roomName=Room%20A
```

Odpowiedź: **200 OK**.

```json
[
  {
    "id": 1,
    "roomName": "Room A",
    "reservedBy": "Test User A",
    "startTime": "2027-01-15T10:00:00",
    "endTime": "2027-01-15T11:00:00",
    "status": "ACTIVE"
  }
]
```

### 4. Anulowanie

```http
PATCH /api/reservations/1/cancel
```

Odpowiedź: **200 OK**, obiekt rezerwacji ze statusem `CANCELLED`.
Przedział jest ponownie dostępny do rezerwacji.

### Obsługa błędów

| Status HTTP | Kod | Przypadek |
|---|---|---|
| 400 Bad Request | VALIDATION_ERROR | brak pola, puste lub za długie pole, zła kolejność dat, nieprawidłowy parametr |
| 400 Bad Request | INVALID_JSON | niepoprawne JSON lub format danych |
| 404 Not Found | RESERVATION_NOT_FOUND | rezerwacja o podanym ID nie istnieje |
| 409 Conflict | RESERVATION_CONFLICT | konflikt aktywnych terminów |

Wspólny format błędów:

```json
{
  "status": 409,
  "code": "RESERVATION_CONFLICT",
  "message": "The room already has an active reservation in the requested time range.",
  "errors": {}
}
```

Przykład błędu walidacji:

```json
{
  "status": 400,
  "code": "VALIDATION_ERROR",
  "message": "End time must be after start time.",
  "errors": {
    "endTime": "End time must be after start time."
  }
}
```

Więcej gotowych żądań znajduje się w `requests.http`. W IntelliJ HTTP Client
wykonuj je kolejno; odpowiedź pierwszego POST zapisuje identyfikator w zmiennej
`reservationId`. Jeśli używasz innego klienta REST, podstaw ID ręcznie.
Przykłady zakładają wolny termin w bazie. Zostały użyte wyłącznie fikcyjne dane testowe.

## Testy

```bash
mvn clean test
```

Testy integracyjne uruchamiają kontekst Spring Boot, wywołują REST API przez
MockMvc i działają na izolowanej relacyjnej bazie H2 w pamięci. Sprawdzają
m.in. utworzenie i odczyt, obie nieprawidłowe kolejności dat (równość i odwrotną
kolejność), pięć rodzajów konfliktu, różne sale, stykające się terminy, możliwość
rezerwacji po anulowaniu, filtrowanie, błędy 400/404, ponowne anulowanie oraz
dwa równoczesne żądania rezerwacji.

Weryfikacja: `mvn clean package` zakończone wynikiem BUILD SUCCESS
(21 testów, 0 błędów, 0 niepowodzeń, 0 pominiętych; JDK 21, target Java 17).
Dodatkowo uruchomiono gotowy JAR i sprawdzono żądania HTTP oraz zachowanie
rezerwacji w plikowej H2 po ponownym uruchomieniu aplikacji.

## Zakres i ograniczenia

Zgodnie z zadaniem projekt nie zawiera frontendu, logowania ani wdrożenia.
Zapisy są synchronizowane w obrębie jednej instancji aplikacji. Przy wielu
instancjach potrzebne byłoby bazodanowe zabezpieczenie przed konfliktem,
np. blokada rekordu sali na czas transakcji.

## Wykorzystanie generatywnej AI

W projekcie korzystałem z AI jako narzędzia wspierającego: pomogło mi ono uporządkować strukturę projektu oraz zweryfikować dokumentację.
