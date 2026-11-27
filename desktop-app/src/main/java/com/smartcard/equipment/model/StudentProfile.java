package com.smartcard.equipment.model;

import java.time.LocalDate;
import java.util.Objects;

/** Immutable Profile v1 data shown by the desktop application. */
public final class StudentProfile {

    private final String studentId;
    private final String fullName;
    private final LocalDate birthDate;
    private final String className;

    public StudentProfile(
            String studentId,
            String fullName,
            LocalDate birthDate,
            String className) {
        this.studentId = Objects.requireNonNull(studentId, "studentId");
        this.fullName = Objects.requireNonNull(fullName, "fullName");
        this.birthDate = Objects.requireNonNull(birthDate, "birthDate");
        this.className = Objects.requireNonNull(className, "className");
    }

    public String getStudentId() {
        return studentId;
    }

    public String getFullName() {
        return fullName;
    }

    public LocalDate getBirthDate() {
        return birthDate;
    }

    public String getClassName() {
        return className;
    }
}
