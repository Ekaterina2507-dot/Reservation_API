package pl.meetingrooms.reservations.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "reservations", indexes = {
        @Index(name = "idx_reservation_room_status_time",
                columnList = "room_name, status, start_time, end_time")
})
public class Reservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "room_name", nullable = false, length = 100)
    private String roomName;

    @Column(name = "reserved_by", nullable = false, length = 150)
    private String reservedBy;

    @Column(name = "start_time", nullable = false, columnDefinition = "timestamp(9)")
    private LocalDateTime startTime;

    @Column(name = "end_time", nullable = false, columnDefinition = "timestamp(9)")
    private LocalDateTime endTime;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ReservationStatus status;

    protected Reservation() {
        // Required by JPA.
    }

    public Reservation(String roomName, String reservedBy,
                       LocalDateTime startTime, LocalDateTime endTime) {
        this.roomName = roomName;
        this.reservedBy = reservedBy;
        this.startTime = startTime;
        this.endTime = endTime;
        this.status = ReservationStatus.ACTIVE;
    }

    public void cancel() {
        this.status = ReservationStatus.CANCELLED;
    }

    public Long getId() { return id; }
    public String getRoomName() { return roomName; }
    public String getReservedBy() { return reservedBy; }
    public LocalDateTime getStartTime() { return startTime; }
    public LocalDateTime getEndTime() { return endTime; }
    public ReservationStatus getStatus() { return status; }
}
