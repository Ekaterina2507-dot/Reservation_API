package pl.meetingrooms.reservations.exception;

public class InvalidReservationException extends RuntimeException {
    private final String field;

    public InvalidReservationException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
