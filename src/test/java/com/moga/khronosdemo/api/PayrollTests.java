package com.moga.khronosdemo.api;

import com.moga.khronosdemo.entities.Establishment;
import com.moga.khronosdemo.entities.User;
import com.moga.khronosdemo.entities.Worker;
import com.moga.khronosdemo.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Closing an establishment's payroll freezes its workers' rates on the days it covers, so the staff cost of
 * a paid period stays as it was paid. "Now" is Friday 10 May 2030 at 12:00 UTC, 14:00 in Madrid.
 */
class PayrollTests extends IntegrationTest {

    private User owner;
    private Establishment venue;
    private Worker worker;
    private Long januaryRate;

    @BeforeEach
    void setUp() throws Exception {
        clock.setNow(Instant.parse("2030-05-10T12:00:00Z"));
        owner = createOwner("owner");
        venue = createEstablishment(owner);
        worker = createWorker(venue, "worker");
        januaryRate = rate("12.00", "2030-01-01");
    }

    @Test
    void closesThroughADayAndKeepsTheHistory() throws Exception {
        mockMvc.perform(getJson("/api/establishments/{id}/payroll", venue.getId()).with(as(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.establishmentId").value(venue.getId()))
                .andExpect(jsonPath("$.closedThrough").doesNotExist())
                .andExpect(jsonPath("$.history", hasSize(0)));

        close("2030-03-31").andExpect(status().isOk())
                .andExpect(jsonPath("$.closedThrough").value("2030-03-31"));
        close("2030-04-30").andExpect(status().isOk());

        mockMvc.perform(getJson("/api/establishments/{id}/payroll", venue.getId()).with(as(owner)))
                .andExpect(jsonPath("$.closedThrough").value("2030-04-30"))
                .andExpect(jsonPath("$.history[*].action", contains("CLOSED", "CLOSED")))
                .andExpect(jsonPath("$.history[*].closedThrough", contains("2030-04-30", "2030-03-31")))
                .andExpect(jsonPath("$.history[0].previousClosedThrough").value("2030-03-31"))
                .andExpect(jsonPath("$.history[1].previousClosedThrough").doesNotExist())
                .andExpect(jsonPath("$.history[0].changedByUserId").value(owner.getId()))
                .andExpect(jsonPath("$.history[0].changedAt").value("2030-05-10T12:00:00Z"))
                .andExpect(jsonPath("$.history[0].reason").doesNotExist());
    }

    @Test
    void closingOnlyMovesForwardAndNotIntoTheFuture() throws Exception {
        close("2030-04-30").andExpect(status().isOk());

        close("2030-04-30").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The payroll is already closed through 2030-04-30"))
                .andExpect(jsonPath("$.code").value("PAYROLL_CLOSED"))
                .andExpect(jsonPath("$.details.closedThrough").value("2030-04-30"));
        // Today can be closed, tomorrow not
        close("2030-05-11").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FUTURE_DATE"));
        close("2030-05-10").andExpect(status().isOk());

        mockMvc.perform(putJson("/api/establishments/{id}/payroll/close", "{}", venue.getId()).with(as(owner)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.closedThrough").value("must not be null"));
    }

    @Test
    void aClosedDayFreezesTheRatesThatCoverIt() throws Exception {
        Long mayRate = rate("13.00", "2030-05-01");
        close("2030-04-30").andExpect(status().isOk());

        String refused = "The payroll is closed through 2030-04-30; a rate can't start, change or be deleted on or"
                + " before that day. Add a new rate from a later day instead";
        // A new rate from a closed day
        mockMvc.perform(postJson("/api/workers/{id}/rates", """
                        { "hourlyRate": 15, "effectiveFrom": "2030-04-15" }
                        """, worker.getUserId()).with(as(owner)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(refused))
                .andExpect(jsonPath("$.code").value("PAYROLL_CLOSED"))
                .andExpect(jsonPath("$.details.closedThrough").value("2030-04-30"));
        // Editing the January rate, even only its amount, or moving the May rate onto a closed day
        mockMvc.perform(putJson("/api/workers/{id}/rates/{rateId}", """
                        { "hourlyRate": 12.50, "effectiveFrom": "2030-01-01" }
                        """, worker.getUserId(), januaryRate).with(as(owner)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYROLL_CLOSED"));
        mockMvc.perform(putJson("/api/workers/{id}/rates/{rateId}", """
                        { "hourlyRate": 13.00, "effectiveFrom": "2030-04-20" }
                        """, worker.getUserId(), mayRate).with(as(owner)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYROLL_CLOSED"));
        // Deleting the January rate
        mockMvc.perform(deleteJson("/api/workers/{id}/rates/{rateId}", worker.getUserId(), januaryRate).with(as(owner)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYROLL_CLOSED"));

        // The days after it are open: the May rate can change and go, and a rate can start after it
        mockMvc.perform(putJson("/api/workers/{id}/rates/{rateId}", """
                        { "hourlyRate": 13.50, "effectiveFrom": "2030-05-02" }
                        """, worker.getUserId(), mayRate).with(as(owner)))
                .andExpect(status().isOk());
        mockMvc.perform(deleteJson("/api/workers/{id}/rates/{rateId}", worker.getUserId(), mayRate).with(as(owner)))
                .andExpect(status().isNoContent());
        mockMvc.perform(postJson("/api/workers/{id}/rates", """
                        { "hourlyRate": 14, "effectiveFrom": "2030-05-01" }
                        """, worker.getUserId()).with(as(owner)))
                .andExpect(status().isCreated());

        mockMvc.perform(getJson("/api/workers/{id}/rates", worker.getUserId()).with(as(owner)))
                .andExpect(jsonPath("$[*].hourlyRate", contains(14.0, 12.0)));
    }

    @Test
    void reopeningMovesTheDayBackWithAReason() throws Exception {
        close("2030-04-30").andExpect(status().isOk());

        mockMvc.perform(putJson("/api/establishments/{id}/payroll/reopen", """
                        { "closedThrough": "2030-03-31", "reason": "  Wrong rate for April  " }
                        """, venue.getId()).with(as(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.closedThrough").value("2030-03-31"))
                .andExpect(jsonPath("$.history[0].action").value("REOPENED"))
                .andExpect(jsonPath("$.history[0].previousClosedThrough").value("2030-04-30"))
                .andExpect(jsonPath("$.history[0].closedThrough").value("2030-03-31"))
                .andExpect(jsonPath("$.history[0].reason").value("Wrong rate for April"));
        // April is open again, March is not
        mockMvc.perform(postJson("/api/workers/{id}/rates", """
                        { "hourlyRate": 15, "effectiveFrom": "2030-04-01" }
                        """, worker.getUserId()).with(as(owner)))
                .andExpect(status().isCreated());
        mockMvc.perform(postJson("/api/workers/{id}/rates", """
                        { "hourlyRate": 15, "effectiveFrom": "2030-03-01" }
                        """, worker.getUserId()).with(as(owner)))
                .andExpect(status().isConflict());

        // To a day that is not earlier, or with no reason, it is refused; with no day it reopens it all
        mockMvc.perform(putJson("/api/establishments/{id}/payroll/reopen", """
                        { "closedThrough": "2030-03-31", "reason": "Again" }
                        """, venue.getId()).with(as(owner)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The payroll is closed through 2030-03-31; reopen it to an earlier day"))
                .andExpect(jsonPath("$.code").value("PAYROLL_NOT_CLOSED"));
        mockMvc.perform(putJson("/api/establishments/{id}/payroll/reopen", """
                        { "closedThrough": null, "reason": " " }
                        """, venue.getId()).with(as(owner)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.reason").exists());
        mockMvc.perform(putJson("/api/establishments/{id}/payroll/reopen", """
                        { "closedThrough": null, "reason": "Payroll redone" }
                        """, venue.getId()).with(as(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.closedThrough").doesNotExist());
        mockMvc.perform(putJson("/api/establishments/{id}/payroll/reopen", """
                        { "closedThrough": null, "reason": "Payroll redone" }
                        """, venue.getId()).with(as(owner)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The payroll is not closed"));
    }

    @Test
    void onlyTheOwnerOrAnAdminReadsOrClosesIt() throws Exception {
        User stranger = createOwner("stranger");
        mockMvc.perform(getJson("/api/establishments/{id}/payroll", venue.getId()).with(as(stranger)))
                .andExpect(status().isForbidden());
        mockMvc.perform(putJson("/api/establishments/{id}/payroll/close", """
                        { "closedThrough": "2030-04-30" }
                        """, venue.getId()).with(as(stranger)))
                .andExpect(status().isForbidden());
        mockMvc.perform(getJson("/api/establishments/{id}/payroll", venue.getId()).with(as(worker)))
                .andExpect(status().isForbidden());

        mockMvc.perform(putJson("/api/establishments/{id}/payroll/close", """
                        { "closedThrough": "2030-04-30" }
                        """, venue.getId()).with(as(createAdmin("admin"))))
                .andExpect(status().isOk());
    }

    private ResultActions close(String day) throws Exception {
        return mockMvc.perform(putJson("/api/establishments/{id}/payroll/close", """
                { "closedThrough": "%s" }
                """.formatted(day), venue.getId()).with(as(owner)));
    }

    private Long rate(String amount, String from) throws Exception {
        return longAt(mockMvc.perform(postJson("/api/workers/{id}/rates", """
                        { "hourlyRate": %s, "effectiveFrom": "%s" }
                        """.formatted(amount, from), worker.getUserId()).with(as(owner)))
                .andExpect(status().isCreated())
                .andReturn(), "$.id");
    }
}
