package com.payroll.repository;

import com.payroll.entity.PayrollPeriod;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface PayrollPeriodRepository extends JpaRepository<PayrollPeriod, Long> {
    Optional<PayrollPeriod> findByPeriodCode(String periodCode);
    /** Waits for other changes to the same record, then reads its latest state. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PayrollPeriod> findWithLockByPeriodCode(String periodCode);
    /** Waits for other changes to the same record, then reads its latest state. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PayrollPeriod> findWithLockById(Long id);
    Boolean existsByPeriodCode(String periodCode);
}
