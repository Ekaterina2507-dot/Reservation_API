package pl.meetingrooms.reservations.dto;

import pl.meetingrooms.reservations.model.Reservation;
import pl.meetingrooms.reservations.model.ReservationStatus;

import java.time.LocalDateTime;

public record ReservationResponse(
        Long id,
        String roomName,
        String reservedBy,
        LocalDateTime startTime,
        LocalDateTime endTime,
        ReservationStatus status
) {
    public static ReservationResponse from(Reservation reservation) {
        return new ReservationResponse(
                reservation.getId(), reservation.getRoomName(), reservation.getReservedBy(),
                reservation.getStartTime(), reservation.getEndTime(), reservation.getStatus()
        );
    }
}
