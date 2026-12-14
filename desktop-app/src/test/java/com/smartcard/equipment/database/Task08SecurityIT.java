package com.smartcard.equipment.database;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.smartcard.equipment.model.Student;
import com.smartcard.equipment.model.UserAccount;
import com.smartcard.equipment.repository.SecurityAuditRepository;
import com.smartcard.equipment.repository.StudentRepository;
import com.smartcard.equipment.repository.UserRepository;
import com.smartcard.equipment.security.AuthenticationException;
import com.smartcard.equipment.security.AuthenticationService;
import com.smartcard.equipment.security.AuthorizationService;
import com.smartcard.equipment.security.SessionManager;
import com.smartcard.equipment.service.PasswordHasher;
import com.smartcard.equipment.service.StudentManagementService;
import com.smartcard.equipment.service.UserManagementService;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class Task08SecurityIT {
    private static ConnectionFactory connections;

    @BeforeAll
    static void prepare() {
        String url = System.getenv("SMARTCARD_TEST_DB_URL");
        String user = System.getenv("SMARTCARD_TEST_DB_USER");
        String password = System.getenv("SMARTCARD_TEST_DB_PASSWORD");
        assumeTrue(url != null && user != null && password != null,
                "Cần SMARTCARD_TEST_DB_* để chạy Task 08 integration test.");
        assumeTrue(url.matches(".*/smartcard_test(?:\\?.*)?$"),
                "Integration test chỉ được chạy trên schema smartcard_test.");
        Flyway flyway = Flyway.configure().dataSource(url, user, password)
                .locations("filesystem:../database/migrations").cleanDisabled(false).load();
        flyway.clean(); flyway.migrate();
        connections = () -> java.sql.DriverManager.getConnection(url, user, password);
    }

    @Test
    void loginLinkingAndAuditWorkEndToEnd() throws Exception {
        UserRepository userRepository = new UserRepository(connections);
        SecurityAuditRepository audit = new SecurityAuditRepository(connections);
        PasswordHasher hasher = new PasswordHasher();
        UserAccount admin = userRepository.create(
                new UserAccount(null, "admin.it", "Admin IT", "ADMIN", "ACTIVE"),
                hasher.hash("Admin Password 123".toCharArray()));
        Student student = new StudentManagementService(new StudentRepository(connections)).create(
                new Student(null, "SV12345", "Student IT", LocalDate.of(2000, 1, 1),
                        "IT01", "ACTIVE"));
        userRepository.create(new UserAccount(null, "student.it", "Student IT",
                "STUDENT", "ACTIVE"), hasher.hash("Student Password 123".toCharArray()));

        AuthenticationService authentication = new AuthenticationService(
                userRepository, audit, hasher, Clock.systemUTC());
        assertThrows(AuthenticationException.class,
                () -> authentication.login("admin.it", "wrong password".toCharArray()));
        var adminIdentity = authentication.login("admin.it", "Admin Password 123".toCharArray());
        AuthenticationException unlinked = assertThrows(AuthenticationException.class,
                () -> authentication.login("student.it", "Student Password 123".toCharArray()));
        assertEquals("STUDENT_LINK_REQUIRED", unlinked.getReasonCode());

        SessionManager sessions = new SessionManager(); sessions.start(adminIdentity);
        AuthorizationService authorization = new AuthorizationService(sessions, userRepository, audit);
        UserManagementService management = new UserManagementService(userRepository,
                authorization, audit, hasher);
        long studentUserId = userRepository.findCredential("student.it").orElseThrow().id();
        management.linkStudent(studentUserId, student.studentCode());
        var studentIdentity = authentication.login(
                "student.it", "Student Password 123".toCharArray());
        assertEquals(student.id(), studentIdentity.studentId());
        assertEquals(admin.id(), adminIdentity.id());
    }
}

