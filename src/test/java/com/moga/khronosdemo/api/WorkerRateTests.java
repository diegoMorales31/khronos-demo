package com.moga.khronosdemo.api;

import com.moga.khronosdemo.entities.Establishment;
import com.moga.khronosdemo.entities.User;
import com.moga.khronosdemo.entities.Worker;
import com.moga.khronosdemo.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WorkerRateTests extends IntegrationTest {

    private User owner;
    private Worker worker;
    private Worker colleague;

    @BeforeEach
    void setUp() {
        owner = createOwner("owner");
        Establishment venue = createEstablishment(owner);
        worker = createWorker(venue, "worker");
        colleague = createWorker(venue, "colleague");
    }

    @Test
    void addsRatesAndListsTheMostRecentFirst() throws Exception {
        clock.setNow(Instant.parse("2030-05-01T09:30:00Z"));

        mockMvc.perform(postJson("/api/workers/{id}/rates", """
                        { "hourlyRate": 12.5, "effectiveFrom": "2030-01-01" }
                        """, worker.getUserId()).with(as(owner)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.workerId").value(worker.getUserId()))
                .andExpect(jsonPath("$.hourlyRate").value(12.5))
                .andExpect(jsonPath("$.effectiveFrom").value("2030-01-01"))
                .andExpect(jsonPath("$.createdAt").value("2030-05-01T09:30:00Z"));
        mockMvc.perform(postJson("/api/workers/{id}/rates", """
                        { "hourlyRate": 14.25, "effectiveFrom": "2030-06-01" }
                        """, worker.getUserId()).with(as(owner)))
                .andExpect(status().isCreated());
        mockMvc.perform(postJson("/api/workers/{id}/rates", """
                        { "hourlyRate": 11, "effectiveFrom": "2030-01-01" }
                        """, colleague.getUserId()).with(as(owner)))
                .andExpect(status().isCreated());

        mockMvc.perform(getJson("/api/workers/{id}/rates", worker.getUserId()).with(as(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[*].effectiveFrom", contains("2030-06-01", "2030-01-01")))
                .andExpect(jsonPath("$[*].hourlyRate", contains(14.25, 12.5)));
    }

    @Test
    void rejectsASecondRateForTheSameDay() throws Exception {
        mockMvc.perform(postJson("/api/workers/{id}/rates", """
                        { "hourlyRate": 12.00, "effectiveFrom": "2030-01-01" }
                        """, worker.getUserId()).with(as(owner)))
                .andExpect(status().isCreated());

        mockMvc.perform(postJson("/api/workers/{id}/rates", """
                        { "hourlyRate": 13.00, "effectiveFrom": "2030-01-01" }
                        """, worker.getUserId()).with(as(owner)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The worker already has a rate effective from 2030-01-01"));

        assertEquals(1, workerRateRepository.count());
    }

    @Test
    void validatesTheAmountAndTheDate() throws Exception {
        for (String amount : new String[]{"0", "-3", "12.345"}) {
            mockMvc.perform(postJson("/api/workers/{id}/rates", """
                            { "hourlyRate": %s, "effectiveFrom": "2030-01-01" }
                            """.formatted(amount), worker.getUserId()).with(as(owner)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors.hourlyRate").exists());
        }
        mockMvc.perform(postJson("/api/workers/{id}/rates", """
                        { "hourlyRate": 12 }
                        """, worker.getUserId()).with(as(owner)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.effectiveFrom").value("must not be null"));

        assertEquals(0, workerRateRepository.count());
    }

    @Test
    void deletesARateOnlyThroughItsOwnWorker() throws Exception {
        clock.setNow(Instant.parse("2029-12-01T09:30:00Z"));
        addRate("2029-06-01");
        Long rateId = longAt(mockMvc.perform(postJson("/api/workers/{id}/rates", """
                        { "hourlyRate": 12, "effectiveFrom": "2030-01-01" }
                        """, worker.getUserId()).with(as(owner)))
                .andExpect(status().isCreated())
                .andReturn(), "$.id");

        mockMvc.perform(deleteJson("/api/workers/{id}/rates/{rateId}", colleague.getUserId(), rateId).with(as(owner)))
                .andExpect(status().isNotFound());
        mockMvc.perform(deleteJson("/api/workers/{id}/rates/{rateId}", worker.getUserId(), rateId).with(as(owner)))
                .andExpect(status().isNoContent());

        assertEquals(1, workerRateRepository.count());
    }

    @Test
    void deletingTheRateInForceGivesItsDaysBackToTheOneBefore() throws Exception {
        // 23:30 UTC on 31 December is already 1 January in Madrid, the venue's time zone
        clock.setNow(Instant.parse("2029-12-31T23:30:00Z"));
        addRate("2029-06-01");
        Long today = addRate("2030-01-01");

        mockMvc.perform(deleteJson("/api/workers/{id}/rates/{rateId}", worker.getUserId(), today).with(as(owner)))
                .andExpect(status().isNoContent());

        mockMvc.perform(getJson("/api/workers/{id}/rates", worker.getUserId()).with(as(owner)))
                .andExpect(jsonPath("$[*].effectiveFrom", contains("2029-06-01")));
    }

    @Test
    void theOnlyRateIsEditedNotDeleted() throws Exception {
        Long only = addRate("2029-06-01");

        mockMvc.perform(deleteJson("/api/workers/{id}/rates/{rateId}", worker.getUserId(), only).with(as(owner)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Cannot delete the worker's only rate; edit it instead"));

        assertEquals(1, workerRateRepository.count());
    }

    @Test
    void editsTheAmountAndTheStartOfARate() throws Exception {
        Long rateId = addRate("2029-06-01");

        mockMvc.perform(putJson("/api/workers/{id}/rates/{rateId}", """
                        { "hourlyRate": 13.5, "effectiveFrom": "2029-05-01" }
                        """, worker.getUserId(), rateId).with(as(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(rateId))
                .andExpect(jsonPath("$.hourlyRate").value(13.50))
                .andExpect(jsonPath("$.effectiveFrom").value("2029-05-01"));

        mockMvc.perform(getJson("/api/workers/{id}/rates", worker.getUserId()).with(as(owner)))
                .andExpect(jsonPath("$[*].hourlyRate", contains(13.50)))
                .andExpect(jsonPath("$[*].effectiveFrom", contains("2029-05-01")));
    }

    @Test
    void anEditCannotMoveARateOntoAnotherOnesDayOrThroughAnotherWorker() throws Exception {
        addRate("2029-06-01");
        Long later = addRate("2029-09-01");

        mockMvc.perform(putJson("/api/workers/{id}/rates/{rateId}", """
                        { "hourlyRate": 12, "effectiveFrom": "2029-06-01" }
                        """, worker.getUserId(), later).with(as(owner)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The worker already has a rate effective from 2029-06-01"));
        mockMvc.perform(putJson("/api/workers/{id}/rates/{rateId}", """
                        { "hourlyRate": 12, "effectiveFrom": "2029-10-01" }
                        """, colleague.getUserId(), later).with(as(owner)))
                .andExpect(status().isNotFound());
        // Keeping its own day is not a clash
        mockMvc.perform(putJson("/api/workers/{id}/rates/{rateId}", """
                        { "hourlyRate": 14, "effectiveFrom": "2029-09-01" }
                        """, worker.getUserId(), later).with(as(owner)))
                .andExpect(status().isOk());
    }

    @Test
    void aWorkerCannotSeeOrChangeRatesNotEvenTheirOwn() throws Exception {
        mockMvc.perform(getJson("/api/workers/{id}/rates", worker.getUserId()).with(as(worker)))
                .andExpect(status().isForbidden());
        mockMvc.perform(postJson("/api/workers/{id}/rates", """
                        { "hourlyRate": 99, "effectiveFrom": "2030-01-01" }
                        """, worker.getUserId()).with(as(worker)))
                .andExpect(status().isForbidden());
        mockMvc.perform(putJson("/api/workers/{id}/rates/{rateId}", """
                        { "hourlyRate": 99, "effectiveFrom": "2030-01-01" }
                        """, worker.getUserId(), 1).with(as(worker)))
                .andExpect(status().isForbidden());

        assertEquals(0, workerRateRepository.count());
    }

    private Long addRate(String effectiveFrom) throws Exception {
        return longAt(mockMvc.perform(postJson("/api/workers/{id}/rates", """
                        { "hourlyRate": 12, "effectiveFrom": "%s" }
                        """.formatted(effectiveFrom), worker.getUserId()).with(as(owner)))
                .andExpect(status().isCreated())
                .andReturn(), "$.id");
    }
}
