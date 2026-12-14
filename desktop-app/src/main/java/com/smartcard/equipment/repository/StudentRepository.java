package com.smartcard.equipment.repository;

import com.smartcard.equipment.database.ConnectionFactory;
import com.smartcard.equipment.database.DatabaseAccessException;
import com.smartcard.equipment.model.Student;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/** CRUD repository for centrally managed students. */
public final class StudentRepository {

    private static final String SELECT_ALL =
            "SELECT id, student_code, full_name, birth_date, class_name, status "
                    + "FROM students ORDER BY student_code";
    private final ConnectionFactory connections;

    public StudentRepository() {
        this(ConnectionFactory.runtime());
    }

    public StudentRepository(ConnectionFactory connections) {
        this.connections = connections;
    }

    public List<Student> findAll() throws DatabaseAccessException {
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(SELECT_ALL);
                ResultSet result = statement.executeQuery()) {
            List<Student> students = new ArrayList<>();
            while (result.next()) {
                students.add(read(result));
            }
            return students;
        } catch (SQLException exception) {
            throw failure("Không thể đọc danh sách sinh viên.", exception);
        }
    }

    public List<Student> search(String keyword) throws DatabaseAccessException {
        if (keyword == null || keyword.trim().isEmpty()) {
            return findAll();
        }
        String sql = "SELECT id, student_code, full_name, birth_date, class_name, status "
                + "FROM students WHERE student_code LIKE ? OR full_name LIKE ? "
                + "OR class_name LIKE ? ORDER BY student_code";
        String pattern = "%" + keyword.trim() + "%";
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, pattern);
            statement.setString(2, pattern);
            statement.setString(3, pattern);
            try (ResultSet result = statement.executeQuery()) {
                List<Student> students = new ArrayList<>();
                while (result.next()) {
                    students.add(read(result));
                }
                return students;
            }
        } catch (SQLException exception) {
            throw failure("Không thể tìm kiếm sinh viên.", exception);
        }
    }

    public Student findById(long id) throws DatabaseAccessException {
        String sql = "SELECT id, student_code, full_name, birth_date, class_name, status "
                + "FROM students WHERE id = ?";
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, id);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) throw new DatabaseAccessException("Không tìm thấy hồ sơ sinh viên.");
                return read(result);
            }
        } catch (SQLException exception) {
            throw failure("Không thể đọc hồ sơ sinh viên.", exception);
        }
    }

    public Student create(Student student) throws DatabaseAccessException {
        String sql = "INSERT INTO students "
                + "(student_code, full_name, birth_date, class_name, status) "
                + "VALUES (?, ?, ?, ?, ?)";
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(
                        sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(statement, student);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("MySQL không trả khóa sinh viên.");
                }
                return new Student(
                        keys.getLong(1), student.studentCode(), student.fullName(),
                        student.birthDate(), student.className(), student.status());
            }
        } catch (SQLException exception) {
            throw failure("Không thể thêm sinh viên; hãy kiểm tra mã sinh viên không bị trùng.",
                    exception);
        }
    }

    public void update(Student student) throws DatabaseAccessException {
        String sql = "UPDATE students SET student_code = ?, full_name = ?, "
                + "birth_date = ?, class_name = ?, status = ? WHERE id = ?";
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, student);
            statement.setLong(6, requireId(student));
            if (statement.executeUpdate() != 1) {
                throw new DatabaseAccessException("Sinh viên không còn tồn tại.");
            }
        } catch (SQLException exception) {
            throw failure("Không thể cập nhật sinh viên.", exception);
        }
    }

    public void delete(long id) throws DatabaseAccessException {
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(
                        "DELETE FROM students WHERE id = ?")) {
            statement.setLong(1, id);
            if (statement.executeUpdate() != 1) {
                throw new DatabaseAccessException("Sinh viên không còn tồn tại.");
            }
        } catch (SQLException exception) {
            throw failure(
                    "Không thể xóa sinh viên đang gắn với thẻ hoặc lịch sử mượn; "
                            + "hãy chuyển trạng thái sang INACTIVE.", exception);
        }
    }

    private static void bind(PreparedStatement statement, Student student)
            throws SQLException {
        statement.setString(1, student.studentCode());
        statement.setString(2, student.fullName());
        statement.setObject(3, student.birthDate());
        statement.setString(4, student.className());
        statement.setString(5, student.status());
    }

    private static long requireId(Student student) throws DatabaseAccessException {
        if (student.id() == null) {
            throw new DatabaseAccessException("Thiếu ID sinh viên để cập nhật.");
        }
        return student.id();
    }

    private static Student read(ResultSet result) throws SQLException {
        return new Student(
                result.getLong("id"),
                result.getString("student_code"),
                result.getString("full_name"),
                result.getObject("birth_date", java.time.LocalDate.class),
                result.getString("class_name"),
                result.getString("status"));
    }

    private static DatabaseAccessException failure(String message, SQLException cause) {
        return new DatabaseAccessException(message, cause);
    }
}
