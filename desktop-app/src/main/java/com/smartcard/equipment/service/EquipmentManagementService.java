package com.smartcard.equipment.service;

import com.smartcard.equipment.database.DatabaseAccessException;
import com.smartcard.equipment.model.Equipment;
import com.smartcard.equipment.repository.EquipmentRepository;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import com.smartcard.equipment.security.AuthorizationService;
import com.smartcard.equipment.security.Permission;
import com.smartcard.equipment.security.Role;

/** Validation and CRUD use cases for equipment inventory. */
public final class EquipmentManagementService {

    private static final Set<String> EDITABLE_STATUSES =
            Set.of("AVAILABLE", "MAINTENANCE", "RETIRED");
    private final EquipmentRepository repository;
    private final AuthorizationService authorization;

    public EquipmentManagementService() {
        this(new EquipmentRepository(), null);
    }

    public EquipmentManagementService(EquipmentRepository repository) {
        this(repository, null);
    }

    public EquipmentManagementService(EquipmentRepository repository,
            AuthorizationService authorization) {
        this.repository = repository;
        this.authorization = authorization;
    }

    public List<Equipment> findAll() throws DatabaseAccessException {
        var user = require(Permission.VIEW_EQUIPMENT);
        List<Equipment> values = repository.findAll();
        return user != null && user.role() == Role.STUDENT
                ? values.stream().filter(value -> "AVAILABLE".equals(value.status())).toList()
                : values;
    }

    public List<Equipment> search(String keyword) throws DatabaseAccessException {
        var user = require(Permission.VIEW_EQUIPMENT);
        List<Equipment> values = repository.search(keyword);
        return user != null && user.role() == Role.STUDENT
                ? values.stream().filter(value -> "AVAILABLE".equals(value.status())).toList()
                : values;
    }

    public Equipment create(Equipment equipment) throws DatabaseAccessException {
        require(Permission.MANAGE_EQUIPMENT);
        Equipment normalized = normalize(equipment);
        validate(normalized);
        return repository.create(normalized);
    }

    public void update(Equipment equipment) throws DatabaseAccessException {
        require(Permission.MANAGE_EQUIPMENT);
        Equipment normalized = normalize(equipment);
        validate(normalized);
        repository.update(normalized);
    }

    public void delete(long id) throws DatabaseAccessException {
        require(Permission.MANAGE_EQUIPMENT);
        repository.delete(id);
    }

    private static void validate(Equipment equipment) throws DatabaseAccessException {
        if (equipment.equipmentCode() == null
                || !equipment.equipmentCode().matches("[A-Z0-9][A-Z0-9_-]{1,31}")) {
            throw new DatabaseAccessException(
                    "Mã thiết bị gồm 2–32 ký tự A–Z, 0–9, gạch dưới hoặc gạch ngang.");
        }
        if (blank(equipment.equipmentName()) || equipment.equipmentName().length() > 120) {
            throw new DatabaseAccessException("Tên thiết bị phải có từ 1 đến 120 ký tự.");
        }
        if (blank(equipment.category()) || equipment.category().length() > 80) {
            throw new DatabaseAccessException("Loại thiết bị phải có từ 1 đến 80 ký tự.");
        }
        if (equipment.description() != null && equipment.description().length() > 500) {
            throw new DatabaseAccessException("Mô tả thiết bị không được vượt quá 500 ký tự.");
        }
        if (!EDITABLE_STATUSES.contains(equipment.status())) {
            throw new DatabaseAccessException(
                    "Không thể đặt BORROWED thủ công; trạng thái này do phiếu mượn quản lý.");
        }
    }

    private static Equipment normalize(Equipment equipment) {
        return new Equipment(
                equipment.id(),
                equipment.equipmentCode() == null ? null
                        : equipment.equipmentCode().trim().toUpperCase(Locale.ROOT),
                trim(equipment.equipmentName()), trim(equipment.category()),
                nullableTrim(equipment.description()), equipment.status());
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }

    private static String nullableTrim(String value) {
        String trimmed = trim(value);
        return blank(trimmed) ? null : trimmed;
    }

    private static boolean blank(String value) {
        return value == null || value.isEmpty();
    }

    private com.smartcard.equipment.security.AuthenticatedUser require(Permission permission)
            throws DatabaseAccessException {
        return authorization == null ? null : authorization.require(permission);
    }
}
