package pl.meetingrooms.reservations.exception;

public class ReservationConflictException extends RuntimeException {
    public ReservationConflictException() {
        super("The room already has an active reservation in the requested time range.");
    }
}
