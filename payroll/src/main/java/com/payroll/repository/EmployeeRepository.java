package com.payroll.repository;

import com.payroll.entity.Employee;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface EmployeeRepository extends JpaRepository<Employee, Long> {
    /** Waits for other changes to the same record, then reads its latest state. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Employee> findWithLockById(Long id);
    Optional<Employee> findByEmpNo(String empNo);
    Boolean existsByEmpNo(String empNo);
    Boolean existsByNic(String nic);
    List<Employee> findByDepartmentId(Long departmentId);
}
