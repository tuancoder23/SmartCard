package com.smartcard.equipment.database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.smartcard.equipment.model.Equipment;
import com.smartcard.equipment.model.Loan;
import com.smartcard.equipment.model.LoanItem;
import com.smartcard.equipment.model.Student;
import com.smartcard.equipment.model.UserAccount;
import com.smartcard.equipment.repository.EquipmentRepository;
import com.smartcard.equipment.repository.LoanRepository;
import com.smartcard.equipment.repository.StudentRepository;
import com.smartcard.equipment.repository.UserRepository;
import com.smartcard.equipment.service.EquipmentManagementService;
import com.smartcard.equipment.service.LoanService;
import com.smartcard.equipment.service.StudentManagementService;
import com.smartcard.equipment.service.UserManagementService;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Destructive integration test that is restricted to a dedicated smartcard_test schema. */
class Task07DatabaseIT {

    private static ConnectionFactory connections;
    private static StudentManagementService students;
    private static EquipmentManagementService equipment;
    private static UserManagementService users;
    private static LoanService loans;

    @BeforeAll
    static void migrateDedicatedTestDatabase() {
        String url = System.getenv("SMARTCARD_TEST_DB_URL");
        String user = System.getenv("SMARTCARD_TEST_DB_USER");
        String password = System.getenv("SMARTCARD_TEST_DB_PASSWORD");
        assumeTrue(url != null && user != null && password != null,
                "SMARTCARD_TEST_DB_* chưa được cấu hình; bỏ qua MySQL integration test.");
        if (!url.matches("jdbc:mysql://[^/]+/smartcard_test(?:\\?.*)?")) {
            throw new IllegalStateException(
                    "Integration test chỉ được phép xóa schema có tên smartcard_test.");
        }

        String migrationPath = Path.of("..", "database", "migrations")
                .toAbsolutePath().normalize().toString().replace('\\', '/');
        Flyway flyway = Flyway.configure()
                .dataSource(url, user, password)
                .locations("filesystem:" + migrationPath)
                .cleanDisabled(false)
                .load();
        flyway.clean();
        flyway.migrate();

        connections = () -> java.sql.DriverManager.getConnection(url, user, password);
        students = new StudentManagementService(new StudentRepository(connections));
        equipment = new EquipmentManagementService(new EquipmentRepository(connections));
        users = new UserManagementService(new UserRepository(connections));
        loans = new LoanService(new LoanRepository(connections));
    }

    @Test
    void crudMultiItemLoanPartialReturnForeignKeyAndRollback() throws Exception {
        Student student = students.create(new Student(
                null, "SV12345", "Nguyễn Văn Test", LocalDate.of(2002, 5, 10),
                "CNTT1", "ACTIVE"));
        Student disposableStudent = students.create(new Student(
                null, "SV99999", "Sinh viên CRUD", LocalDate.of(2001, 1, 1),
                "TEST", "ACTIVE"));
        students.update(new Student(
                disposableStudent.id(), "SV99999", "Sinh viên đã sửa",
                disposableStudent.birthDate(), "TEST2", "INACTIVE"));
        assertEquals("Sinh viên đã sửa", students.search("99999").get(0).fullName());
        students.delete(disposableStudent.id());
        attachActiveCard(student.id());
        users.create(new UserAccount(
                null, "test.admin", "Test Admin", "ADMIN", "ACTIVE"),
                "Test-pass-123".toCharArray());
        UserAccount disposableUser = users.create(new UserAccount(
                null, "delete.me", "Delete Me", "STAFF", "ACTIVE"),
                "Test-pass-456".toCharArray());
        users.update(new UserAccount(
                disposableUser.id(), "delete.me", "Updated User", "STAFF", "DISABLED"),
                new char[0]);
        assertTrue(users.findAll().stream()
                .anyMatch(value -> "Updated User".equals(value.displayName())));
        users.delete(disposableUser.id());
        Equipment laptop = equipment.create(new Equipment(
                null, "LAPTOP-01", "Laptop test", "Laptop", null, "AVAILABLE"));
        Equipment mouse = equipment.create(new Equipment(
                null, "MOUSE-01", "Mouse test", "Mouse", null, "AVAILABLE"));
        Equipment spare = equipment.create(new Equipment(
                null, "SPARE-01", "Spare test", "Other", null, "AVAILABLE"));
        Equipment disposableEquipment = equipment.create(new Equipment(
                null, "DELETE-01", "Delete test", "Other", null, "AVAILABLE"));
        equipment.update(new Equipment(
                disposableEquipment.id(), "DELETE-01", "Updated delete test",
                "Other", null, "MAINTENANCE"));
        assertEquals(1, equipment.search("Updated delete").size());
        equipment.delete(disposableEquipment.id());

        String loanCode = loans.borrow(
                "SV12345", "test.admin", LocalDateTime.now().plusDays(7),
                List.of("LAPTOP-01", "MOUSE-01"), "integration test");
        Loan loan = loans.findAll().stream()
                .filter(value -> value.loanCode().equals(loanCode))
                .findFirst().orElseThrow();
        assertEquals(2, loan.itemCount());
        assertEquals(2, loan.outstandingCount());

        List<LoanItem> items = loans.findItems(loan.id());
        loans.returnItem(loan.id(), items.get(0).id(), "partial return");
        Loan partial = loans.findAll().get(0);
        assertEquals("PARTIALLY_RETURNED", partial.status());
        assertEquals(1, partial.outstandingCount());

        loans.returnItem(loan.id(), items.get(1).id(), "complete return");
        Loan returned = loans.findAll().get(0);
        assertEquals("RETURNED", returned.status());
        assertEquals(0, returned.outstandingCount());

        assertThrows(DatabaseAccessException.class, () -> students.delete(student.id()));
        assertThrows(DatabaseAccessException.class, () -> loans.borrow(
                "SV12345", "test.admin", null,
                List.of("SPARE-01", "DOES-NOT-EXIST"), null));
        Equipment spareAfterRollback = equipment.findAll().stream()
                .filter(value -> value.id().equals(spare.id())).findFirst().orElseThrow();
        assertEquals("AVAILABLE", spareAfterRollback.status());

        assertTrue(laptop.id() > 0 && mouse.id() > 0);
    }

    private static void attachActiveCard(long studentId) throws Exception {
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO cards (card_uid, student_id, status) "
                                + "VALUES (?, ?, 'ACTIVE')")) {
            statement.setBytes(1, new byte[] {1, 2, 3, 4, 5, 6, 7, 8});
            statement.setLong(2, studentId);
            statement.executeUpdate();
        }
    }
}
