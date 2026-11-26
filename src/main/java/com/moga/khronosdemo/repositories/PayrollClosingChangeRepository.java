package com.moga.khronosdemo.repositories;

import com.moga.khronosdemo.entities.PayrollClosingChange;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PayrollClosingChangeRepository extends JpaRepository<PayrollClosingChange, Long> {

    // Newest first; the id breaks ties between changes made in the same instant
    List<PayrollClosingChange> findByEstablishment_IdOrderByChangedAtDescIdDesc(Long establishmentId);
}
