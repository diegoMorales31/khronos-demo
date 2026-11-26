package com.moga.khronosdemo.entities;

import com.moga.khronosdemo.entities.enums.PayrollClosingAction;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.Instant;
import java.time.LocalDate;

/**
 * One row of an establishment's payroll closing history: closed or reopened, by whom, when and why, and the
 * closed-through day before and after. Rows are only ever added; a database trigger rejects updates (see
 * V25__payroll_closings.sql).
 */
@Entity
@Immutable
@Table(name = "payroll_closing_changes")
public class PayrollClosingChange {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "establishment_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Establishment establishment;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private PayrollClosingAction action;

    private LocalDate previousClosedThrough;

    private LocalDate closedThrough;

    @Column(nullable = false)
    private Instant changedAt;

    // Deleting the author's account clears this link; their name below stays
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "changed_by")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private User changedBy;

    @Column(nullable = false, length = 511)
    private String changedByName;

    @Column(length = 255)
    private String reason;

    public PayrollClosingChange() {
    }

    public PayrollClosingChange(Establishment establishment, PayrollClosingAction action, LocalDate previousClosedThrough,
                                Instant changedAt, User changedBy, String reason) {
        this.establishment = establishment;
        this.action = action;
        this.previousClosedThrough = previousClosedThrough;
        this.closedThrough = establishment.getPayrollClosedThrough();
        this.changedAt = changedAt;
        this.changedBy = changedBy;
        this.changedByName = changedBy.displayName();
        this.reason = reason;
    }

    public Long getId() {
        return id;
    }

    public Establishment getEstablishment() {
        return establishment;
    }

    public PayrollClosingAction getAction() {
        return action;
    }

    public LocalDate getPreviousClosedThrough() {
        return previousClosedThrough;
    }

    public LocalDate getClosedThrough() {
        return closedThrough;
    }

    public Instant getChangedAt() {
        return changedAt;
    }

    public User getChangedBy() {
        return changedBy;
    }

    public String getChangedByName() {
        return changedByName;
    }

    public String getReason() {
        return reason;
    }
}
