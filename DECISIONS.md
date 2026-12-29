# Notatka projektowa

## Decyzje

- **Spring Boot, Java 17 i Maven:** standardowy stos technologiczny pozwalający
  uruchomić API i testy bez dodatkowej konfiguracji infrastruktury.
- **H2 w trybie plikowym:** dane zostają zachowane między uruchomieniami aplikacji.
  Testy wykorzystują osobną bazę w pamięci, więc nie zmieniają danych aplikacji.
- **Jedna encja Reservation:** w małym systemie nazwa sali wystarcza do
  identyfikacji sali. Anulowanie zmienia status, zamiast usuwać rekord.
- **Warstwy i DTO:** kontroler odpowiada za HTTP, serwis za reguły biznesowe,
  repozytorium za dostęp do bazy. DTO odseparowują strukturę JSON od encji JPA.
- **Walidacja i błędy:** Bean Validation sprawdza poprawność pól, serwis
  sprawdza chronologię i konflikty. Wspólny format błędu ułatwia obsługę API.

## Najtrudniejsze zagadnienie

Najważniejsze było poprawne rozpoznawanie nakładających się przedziałów:
początek istniejącego terminu musi być wcześniejszy niż koniec nowego,
a jego koniec późniejszy niż początek nowego. Przedziały półotwarte
pozwalają na bezpośrednio następujące po sobie spotkania. Anulowane
rezerwacje są pomijane. Samo zapytanie nie wystarcza przy jednoczesnych
żądaniach: w pojedynczej instancji aplikacji zapis jest synchronizowany,
a TransactionTemplate zamyka transakcję przed zwolnieniem blokady.

## Co można poprawić przy większej ilości czasu

Przy większym systemie warto wydzielić encję Room i zastąpić blokadę
w pojedynczej JVM mechanizmem bazodanowym (np. blokadą pesymistyczną
pojedynczej sali), wprowadzić migracje Flyway, obsługę stref czasowych,
paginację listy i dokumentację OpenAPI. Pozwoliłoby to skalować aplikację
i rozbudować ją bez zmiany podstawowych reguł biznesowych.
