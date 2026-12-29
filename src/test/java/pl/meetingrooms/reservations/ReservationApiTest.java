package pl.meetingrooms.reservations;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import pl.meetingrooms.reservations.dto.CreateReservationRequest;
import pl.meetingrooms.reservations.exception.ReservationConflictException;
import pl.meetingrooms.reservations.repository.ReservationRepository;
import pl.meetingrooms.reservations.service.ReservationService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReservationApiTest {

    private static final String API = "/api/reservations";
    private static final String ROOM = "Room A";
    private static final LocalDate DATE = LocalDate.of(2027, 1, 15);

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private ReservationRepository repository;
    @Autowired private ReservationService service;

    @BeforeEach
    void clearDatabase() {
        repository.deleteAll();
    }

    @Test
    void createsAndPersistsReservation() throws Exception {
        long id = create(ROOM, "10:00", "11:00");

        assertThat(repository.findById(id)).isPresent();

        mvc.perform(get(API + "/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.roomName").value(ROOM))
                .andExpect(jsonPath("$.reservedBy").value("Test User A"))
                .andExpect(jsonPath("$.startTime").value("2027-01-15T10:00:00"))
                .andExpect(jsonPath("$.endTime").value("2027-01-15T11:00:00"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @ParameterizedTest
    @CsvSource({"10:00,10:00", "11:00,10:00"})
    void rejectsInvalidTimeRange(String start, String end) throws Exception {
        createRequest(ROOM, start, end)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.endTime").exists());

        assertThat(repository.count()).isZero();
    }

    @ParameterizedTest
    @CsvSource({
            "09:30,10:30", // overlap at beginning
            "10:30,11:30", // overlap at end
            "10:15,10:45", // contained interval
            "09:00,12:00", // containing interval
            "10:00,11:00"  // identical interval
    })
    void rejectsAllOverlapsInSameRoom(String start, String end) throws Exception {
        create(ROOM, "10:00", "11:00");

        createRequest(ROOM, start, end)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESERVATION_CONFLICT"))
                .andExpect(jsonPath("$.status").value(409));

        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void allowsIdenticalTimeInDifferentRoom() throws Exception {
        create(ROOM, "10:00", "11:00");
        create("Room B", "10:00", "11:00");

        assertThat(repository.count()).isEqualTo(2);
    }

    @Test
    void allowsAdjacentReservations() throws Exception {
        create(ROOM, "10:00", "11:00");
        create(ROOM, "09:00", "10:00");
        create(ROOM, "11:00", "12:00");

        assertThat(repository.count()).isEqualTo(3);
    }

    @Test
    void ignoresCancelledReservationsWhenCheckingConflicts() throws Exception {
        long originalId = create(ROOM, "10:00", "11:00");

        mvc.perform(patch(API + "/{id}/cancel", originalId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        long newId = create(ROOM, "10:00", "11:00");
        assertThat(newId).isNotEqualTo(originalId);

        mvc.perform(get(API + "/{id}", originalId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertThat(repository.count()).isEqualTo(2);
    }

    @Test
    void treatsRoomNamesCaseInsensitivelyAndTrimsWhitespace() throws Exception {
        create(ROOM, "10:00", "11:00");

        createRequest("  room a  ", "10:00", "11:00")
                .andExpect(status().isConflict());
    }

    @Test
    void listsAndFiltersReservationsInChronologicalOrder() throws Exception {
        long later = create(ROOM, "12:00", "13:00");
        long early = create("Room B", "09:00", "10:00");
        long cancelled = create(ROOM, "10:00", "11:00");
        mvc.perform(patch(API + "/{id}/cancel", cancelled)).andExpect(status().isOk());

        mvc.perform(get(API))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].id").value(early))
                .andExpect(jsonPath("$[1].id").value(cancelled))
                .andExpect(jsonPath("$[2].id").value(later));

        mvc.perform(get(API).param("roomName", " room a "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].status").value("CANCELLED"))
                .andExpect(jsonPath("$[1].id").value(later));

        mvc.perform(get(API).param("roomName", "Room C"))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void returnsEmptyListWhenNoReservationsExist() throws Exception {
        mvc.perform(get(API))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void returnsNotFoundForUnknownId() throws Exception {
        mvc.perform(get(API + "/{id}", 999999L))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESERVATION_NOT_FOUND"));

        mvc.perform(patch(API + "/{id}/cancel", 999999L))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESERVATION_NOT_FOUND"));
    }

    @Test
    void cancellingTwiceIsIdempotent() throws Exception {
        long id = create(ROOM, "10:00", "11:00");

        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(patch(API + "/{id}/cancel", id))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CANCELLED"));
        }
    }

    @Test
    void rejectsMissingOrBlankFields() throws Exception {
        mvc.perform(post(API)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"roomName":"  ","reservedBy":""}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.roomName").exists())
                .andExpect(jsonPath("$.errors.reservedBy").exists())
                .andExpect(jsonPath("$.errors.startTime").exists())
                .andExpect(jsonPath("$.errors.endTime").exists());

        assertThat(repository.count()).isZero();
    }

    @Test
    void rejectsTooLongFields() throws Exception {
        CreateReservationRequest request = new CreateReservationRequest(
                "A".repeat(101), "B".repeat(151), time("10:00"), time("11:00")
        );
        mvc.perform(post(API).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.roomName").exists())
                .andExpect(jsonPath("$.errors.reservedBy").exists());
    }

    @Test
    void rejectsInvalidDateFormatAndId() throws Exception {
        mvc.perform(post(API).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"roomName":"Room A","reservedBy":"Test User A",
                                 "startTime":"not-a-date","endTime":"2027-01-15T11:00:00"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_JSON"));

        mvc.perform(get(API + "/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.id").exists());
    }

    @Test
    void rejectsBlankRoomFilter() throws Exception {
        mvc.perform(get(API).param("roomName", " "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.roomName").exists());
    }

    @Test
    void concurrentRequestsCannotDoubleBookOneRoom() throws Exception {
        var executor = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        var request = request(ROOM, "10:00", "11:00");

        Callable<Boolean> attempt = () -> {
            ready.countDown();
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Start signal timeout");
            }
            try {
                service.create(request);
                return true;
            } catch (ReservationConflictException expected) {
                return false;
            }
        };

        try {
            var first = executor.submit(attempt);
            var second = executor.submit(attempt);
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(first.get(15, TimeUnit.SECONDS))
                    .isNotEqualTo(second.get(15, TimeUnit.SECONDS));
            assertThat(repository.count()).isEqualTo(1);
        } finally {
            start.countDown();
            executor.shutdownNow();
            executor.awaitTermination(15, TimeUnit.SECONDS);
        }
    }

    private long create(String room, String start, String end) throws Exception {
        String body = createRequest(room, start, end)
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(body).get("id").asLong();
    }

    private ResultActions createRequest(String room, String start, String end) throws Exception {
        return mvc.perform(post(API).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(request(room, start, end))));
    }

    private CreateReservationRequest request(String room, String start, String end) {
        return new CreateReservationRequest(room, "Test User A", time(start), time(end));
    }

    private LocalDateTime time(String time) {
        return LocalDateTime.of(DATE, LocalTime.parse(time));
    }
}
