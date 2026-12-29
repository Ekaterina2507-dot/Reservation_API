package pl.meetingrooms.reservations.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public record CreateReservationRequest(
        @NotBlank @Size(max = 100) String roomName,
        @NotBlank @Size(max = 150) String reservedBy,
        @NotNull LocalDateTime startTime,
        @NotNull LocalDateTime endTime
) {}
