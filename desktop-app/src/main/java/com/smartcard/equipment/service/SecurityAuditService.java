package com.smartcard.equipment.service;

import com.smartcard.equipment.database.DatabaseAccessException;
import com.smartcard.equipment.model.SecurityAuditEntry;
import com.smartcard.equipment.repository.SecurityAuditRepository;
import com.smartcard.equipment.security.AuthorizationService;
import com.smartcard.equipment.security.Permission;
import java.util.List;

public final class SecurityAuditService {
    private final SecurityAuditRepository repository;
    private final AuthorizationService authorization;
    public SecurityAuditService(SecurityAuditRepository repository,
            AuthorizationService authorization) {
        this.repository = repository; this.authorization = authorization;
    }
    public List<SecurityAuditEntry> findRecent() throws DatabaseAccessException {
        authorization.require(Permission.VIEW_AUDIT);
        return repository.findRecent(500);
    }
}
