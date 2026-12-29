package pl.meetingrooms.reservations.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pl.meetingrooms.reservations.model.Reservation;
import pl.meetingrooms.reservations.model.ReservationStatus;

import java.time.LocalDateTime;
import java.util.List;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    List<Reservation> findAllByOrderByStartTimeAscIdAsc();

    List<Reservation> findByRoomNameIgnoreCaseOrderByStartTimeAscIdAsc(String roomName);

    @Query("""
            select count(r) > 0 from Reservation r
            where lower(r.roomName) = lower(:roomName)
              and r.status = :status
              and r.startTime < :endTime
              and r.endTime > :startTime
            """)
    boolean existsOverlapping(
            @Param("roomName") String roomName,
            @Param("status") ReservationStatus status,
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime
    );
}
