package com.smartcard.equipment.service;

import com.smartcard.equipment.database.DatabaseAccessException;
import com.smartcard.equipment.model.Student;
import com.smartcard.equipment.repository.StudentRepository;
import java.time.LocalDate;
import java.time.Period;
import java.util.List;
import com.smartcard.equipment.security.AuthorizationService;
import com.smartcard.equipment.security.Permission;
import com.smartcard.equipment.security.Role;

/** Validation and CRUD use cases for students. */
public final class StudentManagementService {

    private final StudentRepository repository;
    private final AuthorizationService authorization;

    public StudentManagementService() {
        this(new StudentRepository(), null);
    }

    public StudentManagementService(StudentRepository repository) {
        this(repository, null);
    }

    public StudentManagementService(StudentRepository repository, AuthorizationService authorization) {
        this.repository = repository;
        this.authorization = authorization;
    }

    public List<Student> findAll() throws DatabaseAccessException {
        require(Permission.VIEW_STUDENTS);
        return repository.findAll();
    }

    public List<Student> search(String keyword) throws DatabaseAccessException {
        require(Permission.VIEW_STUDENTS);
        return repository.search(keyword);
    }

    public List<Student> findVisible() throws DatabaseAccessException {
        if (authorization == null) return repository.findAll();
        var user = authorization.require(authorization.has(Permission.VIEW_STUDENTS)
                ? Permission.VIEW_STUDENTS : Permission.VIEW_OWN_PROFILE);
        return user.role() == Role.STUDENT
                ? List.of(repository.findById(user.studentId())) : repository.findAll();
    }

    public Student create(Student student) throws DatabaseAccessException {
        require(Permission.MANAGE_STUDENTS);
        validate(student);
        return repository.create(normalize(student));
    }

    public void update(Student student) throws DatabaseAccessException {
        require(Permission.MANAGE_STUDENTS);
        validate(student);
        repository.update(normalize(student));
    }

    public void delete(long id) throws DatabaseAccessException {
        require(Permission.MANAGE_STUDENTS);
        repository.delete(id);
    }

    private static void validate(Student student) throws DatabaseAccessException {
        if (student == null || student.studentCode() == null
                || !student.studentCode().trim().matches("SV[0-9]{5,12}")) {
            throw new DatabaseAccessException("Mã sinh viên phải có dạng SV + 5–12 chữ số.");
        }
        if (blank(student.fullName()) || student.fullName().trim().length() > 100) {
            throw new DatabaseAccessException("Họ tên phải có từ 1 đến 100 ký tự.");
        }
        if (student.birthDate() == null) {
            throw new DatabaseAccessException("Ngày sinh không được để trống.");
        }
        int age = Period.between(student.birthDate(), LocalDate.now()).getYears();
        if (age < 16 || age > 100) {
            throw new DatabaseAccessException("Tuổi sinh viên phải từ 16 đến 100.");
        }
        if (blank(student.className()) || student.className().trim().length() > 50) {
            throw new DatabaseAccessException("Tên lớp phải có từ 1 đến 50 ký tự.");
        }
        if (!"ACTIVE".equals(student.status()) && !"INACTIVE".equals(student.status())) {
            throw new DatabaseAccessException("Trạng thái sinh viên không hợp lệ.");
        }
    }

    private static Student normalize(Student student) {
        return new Student(
                student.id(), student.studentCode().trim(), student.fullName().trim(),
                student.birthDate(), student.className().trim(), student.status());
    }

    private static boolean blank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private void require(Permission permission) throws DatabaseAccessException {
        if (authorization != null) authorization.require(permission);
    }
}
