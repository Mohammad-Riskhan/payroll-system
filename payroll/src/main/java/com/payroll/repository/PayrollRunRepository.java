package com.payroll.repository;

import com.payroll.entity.PayrollRun;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PayrollRunRepository extends JpaRepository<PayrollRun, Long> {
    List<PayrollRun> findByPayrollPeriodId(Long payrollPeriodId);
    /** Waits for other changes to the same record, then reads its latest state. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PayrollRun> findWithLockById(Long id);
    /** Waits for other changes to the same record, then reads its latest state. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PayrollRun> findWithLockByPayrollPeriodId(Long payrollPeriodId);
    @Query("SELECT r.payrollPeriod.id FROM PayrollRun r WHERE r.id = :id")
    Optional<Long> findPeriodIdById(@Param("id") Long id);
    Optional<PayrollRun> findFirstByPayrollPeriodPeriodCodeOrderByCreatedAtDesc(String periodCode);
}
