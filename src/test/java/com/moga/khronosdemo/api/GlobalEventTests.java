package com.moga.khronosdemo.api;

import com.moga.khronosdemo.entities.Establishment;
import com.moga.khronosdemo.entities.Event;
import com.moga.khronosdemo.entities.User;
import com.moga.khronosdemo.entities.Worker;
import com.moga.khronosdemo.entities.Zone;
import com.moga.khronosdemo.support.IntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GlobalEventTests extends IntegrationTest {

    private static final LocalDate DAY = LocalDate.of(2030, 5, 10);

    private User owner;
    private Establishment venue;
    private Zone hall;
    private Zone terrace;
    private Worker worker;

    @BeforeEach
    void setUp() {
        owner = createOwner("owner");
        venue = createEstablishment(owner);
        hall = createZone(venue, "Hall");
        terrace = createZone(venue, "Terrace");
        worker = createWorker(venue, "worker");
    }

    @Test
    void createsGlobalEventsThatEveryZoneLists() throws Exception {
        createEvent(hall, DAY.atTime(20, 0));

        mockMvc.perform(postJson("/api/events/establishment/{id}", """
                        [ { "title": "Inventory day", "dateTime": "2030-05-10T09:00:00", "peopleNumber": 10 } ]
                        """, venue.getId()).with(as(owner)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].global").value(true))
                .andExpect(jsonPath("$[0].zoneId").doesNotExist())
                .andExpect(jsonPath("$[0].establishmentId").value(venue.getId()));

        mockMvc.perform(getJson("/api/events/zone/{id}", terrace.getId()).with(as(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].title").value("Inventory day"));

        mockMvc.perform(getJson("/api/events/zone/{id}", hall.getId()).with(as(owner)))
                .andExpect(jsonPath("$", hasSize(2)));

        mockMvc.perform(getJson("/api/events/establishment/{id}", venue.getId()).with(as(owner)))
                .andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void anotherEstablishmentsZoneDoesNotListTheGlobalEvent() throws Exception {
        Zone elsewhere = createZone(createEstablishment(owner), "Bar");

        mockMvc.perform(postJson("/api/events/establishment/{id}", """
                        [ { "title": "Inventory day", "dateTime": "2030-05-10T09:00:00", "peopleNumber": 10 } ]
                        """, venue.getId()).with(as(owner)))
                .andExpect(status().isCreated());

        mockMvc.perform(getJson("/api/events/zone/{id}", elsewhere.getId()).with(as(owner)))
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void onlyTheOwnerCreatesGlobalEvents() throws Exception {
        User stranger = createOwner("stranger");
        String body = """
                [ { "title": "Inventory day", "dateTime": "2030-05-10T09:00:00", "peopleNumber": 10 } ]
                """;

        mockMvc.perform(postJson("/api/events/establishment/{id}", body, venue.getId()).with(as(stranger)))
                .andExpect(status().isForbidden());
        mockMvc.perform(postJson("/api/events/establishment/{id}", body, venue.getId()).with(as(worker)))
                .andExpect(status().isForbidden());

        assertEquals(0, eventRepository.count());
    }

    @Test
    void aShiftInAnyZoneCoversAGlobalEvent() throws Exception {
        createShift(worker, terrace, DAY, "18:00", "23:00");
        Long eventId = createGlobalEvent("2030-05-10T19:00:00");

        mockMvc.perform(postJson("/api/worker-events", """
                        [ { "workerId": %d, "eventId": %d } ]
                        """.formatted(worker.getUserId(), eventId)).with(as(owner)))
                .andExpect(status().isCreated());
    }

    @Test
    void aGlobalEventStillNeedsAShiftRunningAtItsTime() throws Exception {
        createShift(worker, terrace, DAY, "18:00", "23:00");
        Long eventId = createGlobalEvent("2030-05-10T09:00:00");

        mockMvc.perform(postJson("/api/worker-events", """
                        [ { "workerId": %d, "eventId": %d } ]
                        """.formatted(worker.getUserId(), eventId)).with(as(owner)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(startsWith("Assignment [0]: The worker has no shift on 2030-05-10")));
    }

    @Test
    void makingAZoneEventGlobalKeepsWorkersCoveredElsewhere() throws Exception {
        createShift(worker, terrace, DAY, "18:00", "23:00");
        Event dinner = createEvent(terrace, DAY.atTime(19, 0));
        Long assignmentId = assign(worker, dinner).getId();

        mockMvc.perform(putJson("/api/events/{id}/global", """
                        { "title": "Dinner", "dateTime": "2030-05-10T19:00:00", "peopleNumber": 40 }
                        """, dinner.getId()).with(as(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.global").value(true))
                .andExpect(jsonPath("$.zoneId").doesNotExist());

        assertEquals(true, workerEventRepository.existsById(assignmentId));
    }

    @Test
    void movingAGlobalEventIntoAZoneUnassignsWorkersWithoutAShiftThere() throws Exception {
        createShift(worker, terrace, DAY, "18:00", "23:00");
        Long eventId = createGlobalEvent("2030-05-10T19:00:00");
        Long assignmentId = assign(worker, eventRepository.findById(eventId).orElseThrow()).getId();

        mockMvc.perform(putJson("/api/events/{id}", """
                        { "title": "Dinner", "dateTime": "2030-05-10T19:00:00", "zoneId": %d, "peopleNumber": 40 }
                        """.formatted(hall.getId()), eventId).with(as(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.global").value(false));

        assertEquals(false, workerEventRepository.existsById(assignmentId));
    }

    @Test
    void deletingTheZoneOfTheOnlyCoveringShiftUnassignsTheWorker() throws Exception {
        createShift(worker, terrace, DAY, "18:00", "23:00");
        Long eventId = createGlobalEvent("2030-05-10T19:00:00");
        Long assignmentId = assign(worker, eventRepository.findById(eventId).orElseThrow()).getId();

        mockMvc.perform(deleteJson("/api/zones/{id}", terrace.getId()).with(as(owner)))
                .andExpect(status().isNoContent());

        assertEquals(true, eventRepository.existsById(eventId));
        assertEquals(false, workerEventRepository.existsById(assignmentId));
    }

    @Test
    void deletingTheEstablishmentDeletesItsGlobalEvents() throws Exception {
        Long eventId = createGlobalEvent("2030-05-10T19:00:00");

        mockMvc.perform(deleteJson("/api/establishments/{id}", venue.getId()).with(as(owner)))
                .andExpect(status().isNoContent());

        assertEquals(false, eventRepository.existsById(eventId));
    }

    @Test
    void creatingGlobalEventsTellsEveryActiveWorkerOnceWithAllOfThem() throws Exception {
        Worker colleague = createWorker(venue, "colleague");
        Worker away = createWorker(venue, "away");
        away.setActive(false);
        workerRepository.save(away);
        Worker elsewhere = createWorker(createEstablishment(owner), "elsewhere");

        mockMvc.perform(postJson("/api/events/establishment/{id}", """
                        [ { "title": "Staff meeting", "dateTime": "2030-05-11T10:00:00", "peopleNumber": 10 },
                          { "title": "Inventory day", "dateTime": "2030-05-10T09:00:00", "peopleNumber": 10 } ]
                        """, venue.getId()).with(as(owner)))
                .andExpect(status().isCreated());

        mockMvc.perform(getJson("/api/notifications").with(as(worker)))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].type").value("EVENT_ANNOUNCED"))
                .andExpect(jsonPath("$.items[0].data.events", hasSize(2)))
                .andExpect(jsonPath("$.items[0].data.events[0].title").value("Inventory day"))
                .andExpect(jsonPath("$.items[0].data.events[0].zone").value(nullValue()));
        assertEquals(1, noticesOf(colleague));
        assertEquals(0, noticesOf(away));
        assertEquals(0, noticesOf(elsewhere));
    }

    @Test
    void zoneEventsAreNotAnnounced() throws Exception {
        mockMvc.perform(postJson("/api/events", """
                        [ { "title": "Dinner", "dateTime": "2030-05-10T19:00:00", "zoneId": %d, "peopleNumber": 40 } ]
                        """.formatted(hall.getId())).with(as(owner)))
                .andExpect(status().isCreated());

        assertEquals(0, noticesOf(worker));
    }

    @Test
    void makingAnEventGlobalTellsEveryoneOnceAndThePeopleOnItOnlyOfTheChange() throws Exception {
        Worker colleague = createWorker(venue, "colleague");
        createShift(worker, terrace, DAY, "18:00", "23:00");
        Event dinner = createEvent(terrace, DAY.atTime(19, 0));
        assign(worker, dinner);

        mockMvc.perform(putJson("/api/events/{id}/global", """
                        { "title": "Dinner", "dateTime": "2030-05-10T19:00:00", "peopleNumber": 40 }
                        """, dinner.getId()).with(as(owner)))
                .andExpect(status().isOk());

        mockMvc.perform(getJson("/api/notifications").with(as(worker)))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].type").value("EVENT_CHANGED"));
        mockMvc.perform(getJson("/api/notifications").with(as(colleague)))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].type").value("EVENT_ANNOUNCED"));

        // Editing an event that is already global tells only the people on it
        mockMvc.perform(putJson("/api/events/{id}/global", """
                        { "title": "Dinner", "dateTime": "2030-05-10T19:30:00", "peopleNumber": 40 }
                        """, dinner.getId()).with(as(owner)))
                .andExpect(status().isOk());

        assertEquals(2, noticesOf(worker));
        assertEquals(1, noticesOf(colleague));
    }

    private long noticesOf(Worker who) {
        return jdbcTemplate.queryForObject("select count(*) from notifications where user_id = ?", Long.class, who.getUserId());
    }

    private Long createGlobalEvent(String dateTime) throws Exception {
        String response = mockMvc.perform(postJson("/api/events/establishment/{id}", """
                        [ { "title": "All hands", "dateTime": "%s", "peopleNumber": 10 } ]
                        """.formatted(dateTime), venue.getId()).with(as(owner)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$[0].id")).longValue();
    }
}
