package com.payroll.service;

import com.payroll.dto.AuditLogDto;

import java.util.List;

public interface AuditLogService {
    List<AuditLogDto> getRecentLogs();
    List<AuditLogDto> getLogsByEntity(String entityName);
    /** Records an action of the signed-in user, in the same transaction as the action itself. */
    void logAction(String action, String entityName, Long entityId);
}
