package com.payroll.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Ownership check for employee self-service, used from @PreAuthorize expressions.
 */
@Component("employeeAccess")
public class EmployeeAccess {

    /** True when the logged-in account is linked to the given employee. */
    public boolean isSelf(Long empId) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return empId != null
                && authentication != null
                && authentication.getPrincipal() instanceof UserPrincipal principal
                && empId.equals(principal.getEmployeeId());
    }
}
