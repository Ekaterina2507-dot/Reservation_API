package pl.meetingrooms.reservations.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import pl.meetingrooms.reservations.dto.CreateReservationRequest;
import pl.meetingrooms.reservations.dto.ReservationResponse;
import pl.meetingrooms.reservations.exception.InvalidReservationException;
import pl.meetingrooms.reservations.exception.ReservationConflictException;
import pl.meetingrooms.reservations.exception.ReservationNotFoundException;
import pl.meetingrooms.reservations.model.Reservation;
import pl.meetingrooms.reservations.model.ReservationStatus;
import pl.meetingrooms.reservations.repository.ReservationRepository;

import java.util.List;

@Service
public class ReservationService {

    private final ReservationRepository repository;
    private final TransactionTemplate transaction;

    public ReservationService(ReservationRepository repository,
                              PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    // The singleton service serializes writes in one application instance.
    // The transaction must commit before the synchronized method releases its lock.
    public synchronized ReservationResponse create(CreateReservationRequest request) {
        if (!request.endTime().isAfter(request.startTime())) {
            throw new InvalidReservationException("endTime", "End time must be after start time.");
        }

        String roomName = request.roomName().strip();
        String reservedBy = request.reservedBy().strip();

        return transaction.execute(status -> {
            if (repository.existsOverlapping(roomName, ReservationStatus.ACTIVE,
                    request.startTime(), request.endTime())) {
                throw new ReservationConflictException();
            }

            Reservation reservation = new Reservation(
                    roomName, reservedBy, request.startTime(), request.endTime()
            );
            return ReservationResponse.from(repository.save(reservation));
        });
    }

    @Transactional(readOnly = true)
    public ReservationResponse getById(Long id) {
        return ReservationResponse.from(findReservation(id));
    }

    @Transactional(readOnly = true)
    public List<ReservationResponse> getAll(String roomName) {
        List<Reservation> reservations;
        if (roomName == null) {
            reservations = repository.findAllByOrderByStartTimeAscIdAsc();
        } else {
            if (roomName.isBlank() || roomName.length() > 100) {
                throw new InvalidReservationException("roomName",
                        "Room name filter must contain between 1 and 100 characters.");
            }
            reservations = repository.findByRoomNameIgnoreCaseOrderByStartTimeAscIdAsc(roomName.strip());
        }
        return reservations.stream().map(ReservationResponse::from).toList();
    }

    public synchronized ReservationResponse cancel(Long id) {
        return transaction.execute(status -> {
            Reservation reservation = findReservation(id);
            reservation.cancel();
            // The managed entity is updated automatically at transaction commit.
            return ReservationResponse.from(reservation);
        });
    }

    private Reservation findReservation(Long id) {
        return repository.findById(id).orElseThrow(() -> new ReservationNotFoundException(id));
    }
}
