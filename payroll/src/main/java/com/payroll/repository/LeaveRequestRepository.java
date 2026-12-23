package com.payroll.repository;

import com.payroll.entity.LeaveRequest;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, Long> {
    /** Waits for other changes to the same record, then reads its latest state. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<LeaveRequest> findWithLockById(Long id);
    List<LeaveRequest> findByEmployeeIdOrderByStartDateDesc(Long employeeId);
    List<LeaveRequest> findByStatusOrderByStartDateDesc(String status);
    /** Requests that share at least one day with the given range (note the order: end, then start). */
    boolean existsByEmployeeIdAndStatusInAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
            Long employeeId, Collection<String> statuses, LocalDate end, LocalDate start);
}
