package com.smartcard.equipment.controller;

import com.smartcard.equipment.model.Equipment;
import com.smartcard.equipment.database.DatabaseHealthService;
import com.smartcard.equipment.model.Loan;
import com.smartcard.equipment.model.LoanItem;
import com.smartcard.equipment.model.Student;
import com.smartcard.equipment.model.UserAccount;
import com.smartcard.equipment.model.SecurityAuditEntry;
import com.smartcard.equipment.model.SmartCardRecord;
import com.smartcard.equipment.card.CardService;
import com.smartcard.equipment.service.EquipmentManagementService;
import com.smartcard.equipment.service.LoanService;
import com.smartcard.equipment.service.StudentManagementService;
import com.smartcard.equipment.service.UserManagementService;
import com.smartcard.equipment.repository.EquipmentRepository;
import com.smartcard.equipment.repository.LoanRepository;
import com.smartcard.equipment.repository.SecurityAuditRepository;
import com.smartcard.equipment.repository.StudentRepository;
import com.smartcard.equipment.repository.UserRepository;
import com.smartcard.equipment.security.AuthorizationService;
import com.smartcard.equipment.security.BorrowAuthorizationContext;
import com.smartcard.equipment.security.Permission;
import com.smartcard.equipment.security.Role;
import com.smartcard.equipment.security.SessionManager;
import com.smartcard.equipment.service.PasswordHasher;
import com.smartcard.equipment.service.SecurityAuditService;
import com.smartcard.equipment.service.CardLifecycleService;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.Button;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;

/** Database management tabs; all JDBC work runs off the JavaFX application thread. */
public final class ManagementController {

    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private StudentManagementService students;
    private final DatabaseHealthService databaseHealth = new DatabaseHealthService();
    private EquipmentManagementService equipment;
    private UserManagementService users;
    private LoanService loans;
    private SecurityAuditService securityAudit;
    private CardLifecycleService cards;
    private CardService cardService;
    private SessionManager sessions;
    private AuthorizationService authorization;
    private BorrowAuthorizationContext borrowAuthorization;
    private final ExecutorService databaseExecutor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "smartcard-database-worker");
        thread.setDaemon(true);
        return thread;
    });

    @FXML private Label managementStatusLabel;
    @FXML private TabPane managementTabs;
    @FXML private Tab studentsTab;
    @FXML private Tab equipmentTab;
    @FXML private Tab loansTab;
    @FXML private Tab usersTab;
    @FXML private Tab auditTab;
    @FXML private Tab cardsTab;
    @FXML private VBox cardAdminActions;
    @FXML private TableView<SmartCardRecord> cardTable;
    @FXML private TableColumn<SmartCardRecord, String> cardIdColumn;
    @FXML private TableColumn<SmartCardRecord, String> cardStudentColumn;
    @FXML private TableColumn<SmartCardRecord, String> cardStatusColumn;
    @FXML private TableColumn<SmartCardRecord, String> cardPinColumn;
    @FXML private TableColumn<SmartCardRecord, String> cardFingerprintColumn;
    @FXML private GridPane studentEditForm;
    @FXML private GridPane equipmentEditForm;
    @FXML private Button returnItemButton;

    @FXML private TableView<Student> studentTable;
    @FXML private TableColumn<Student, String> studentCodeColumn;
    @FXML private TableColumn<Student, String> studentNameColumn;
    @FXML private TableColumn<Student, LocalDate> studentBirthColumn;
    @FXML private TableColumn<Student, String> studentClassColumn;
    @FXML private TableColumn<Student, String> studentStatusColumn;
    @FXML private TextField studentCodeField;
    @FXML private TextField studentNameField;
    @FXML private DatePicker studentBirthPicker;
    @FXML private TextField studentClassField;
    @FXML private ComboBox<String> studentStatusBox;
    @FXML private TextField studentSearchField;

    @FXML private TableView<Equipment> equipmentTable;
    @FXML private TableColumn<Equipment, String> equipmentCodeColumn;
    @FXML private TableColumn<Equipment, String> equipmentNameColumn;
    @FXML private TableColumn<Equipment, String> equipmentCategoryColumn;
    @FXML private TableColumn<Equipment, String> equipmentStatusColumn;
    @FXML private TextField equipmentCodeField;
    @FXML private TextField equipmentNameField;
    @FXML private TextField equipmentCategoryField;
    @FXML private TextArea equipmentDescriptionArea;
    @FXML private ComboBox<String> equipmentStatusBox;
    @FXML private TextField equipmentSearchField;

    @FXML private TableView<UserAccount> userTable;
    @FXML private TableColumn<UserAccount, String> usernameColumn;
    @FXML private TableColumn<UserAccount, String> displayNameColumn;
    @FXML private TableColumn<UserAccount, String> userRoleColumn;
    @FXML private TableColumn<UserAccount, String> userStatusColumn;
    @FXML private TextField usernameField;
    @FXML private TextField displayNameField;
    @FXML private PasswordField userPasswordField;
    @FXML private ComboBox<String> userRoleBox;
    @FXML private ComboBox<String> userStatusBox;
    @FXML private TextField studentLinkCodeField;

    @FXML private TableView<Loan> loanTable;
    @FXML private TableColumn<Loan, String> loanCodeColumn;
    @FXML private TableColumn<Loan, String> loanStudentColumn;
    @FXML private TableColumn<Loan, String> loanHandlerColumn;
    @FXML private TableColumn<Loan, String> loanBorrowedColumn;
    @FXML private TableColumn<Loan, String> loanStatusColumn;
    @FXML private TableColumn<Loan, Number> loanOutstandingColumn;
    @FXML private TableView<LoanItem> loanItemTable;
    @FXML private TableColumn<LoanItem, String> loanItemCodeColumn;
    @FXML private TableColumn<LoanItem, String> loanItemNameColumn;
    @FXML private TableColumn<LoanItem, String> loanItemStatusColumn;
    @FXML private TextField loanStudentCodeField;
    @FXML private TextField loanHandlerField;
    @FXML private DatePicker loanDueDatePicker;
    @FXML private TextArea loanEquipmentCodesArea;
    @FXML private TextField loanNoteField;
    @FXML private TextField returnNoteField;
    @FXML private TableView<SecurityAuditEntry> auditTable;
    @FXML private TableColumn<SecurityAuditEntry, String> auditTimeColumn;
    @FXML private TableColumn<SecurityAuditEntry, String> auditActorColumn;
    @FXML private TableColumn<SecurityAuditEntry, String> auditEventColumn;
    @FXML private TableColumn<SecurityAuditEntry, String> auditOutcomeColumn;
    @FXML private TableColumn<SecurityAuditEntry, String> auditReasonColumn;
    @FXML private TableColumn<SecurityAuditEntry, String> auditTargetColumn;

    @FXML
    private void initialize() {
        configureTables();
        studentStatusBox.getItems().setAll("ACTIVE", "INACTIVE");
        studentStatusBox.setValue("ACTIVE");
        equipmentStatusBox.getItems().setAll("AVAILABLE", "MAINTENANCE", "RETIRED");
        equipmentStatusBox.setValue("AVAILABLE");
        userRoleBox.getItems().setAll("ADMIN", "STAFF", "STUDENT");
        userRoleBox.setValue("STAFF");
        userStatusBox.getItems().setAll("ACTIVE", "DISABLED");
        userStatusBox.setValue("ACTIVE");

        studentTable.getSelectionModel().selectedItemProperty()
                .addListener((observable, oldValue, value) -> showStudent(value));
        equipmentTable.getSelectionModel().selectedItemProperty()
                .addListener((observable, oldValue, value) -> showEquipment(value));
        userTable.getSelectionModel().selectedItemProperty()
                .addListener((observable, oldValue, value) -> showUser(value));
        loanTable.getSelectionModel().selectedItemProperty()
                .addListener((observable, oldValue, value) -> loadLoanItems(value));
    }

    public void configure(SessionManager sessions, AuthorizationService authorization,
            CardLifecycleService cards, CardService cardService) {
        this.sessions = sessions;
        this.authorization = authorization;
        this.students = new StudentManagementService(new StudentRepository(), authorization);
        this.equipment = new EquipmentManagementService(new EquipmentRepository(), authorization);
        this.users = new UserManagementService(new UserRepository(), authorization,
                new SecurityAuditRepository(), new PasswordHasher());
        this.loans = new LoanService(new LoanRepository(), authorization, sessions, Clock.systemUTC());
        this.securityAudit = new SecurityAuditService(new SecurityAuditRepository(), authorization);
        this.cards = cards;
        this.cardService = cardService;
        var user = sessions.requireUser();
        loanHandlerField.setText(user.username());
        if (user.role() == Role.STUDENT) {
            loanStudentCodeField.setText(user.studentCode());
            loanStudentCodeField.setEditable(false);
            studentEditForm.setDisable(true);
            equipmentEditForm.setDisable(true);
            returnItemButton.setVisible(false);
            returnItemButton.setManaged(false);
            managementTabs.getTabs().remove(usersTab);
            managementTabs.getTabs().remove(auditTab);
        } else if (user.role() == Role.STAFF) {
            studentEditForm.setDisable(true);
            managementTabs.getTabs().remove(usersTab);
            managementTabs.getTabs().remove(auditTab);
            managementTabs.getTabs().remove(cardsTab);
        }
        if (user.role() == Role.STUDENT) cardAdminActions.setVisible(false);
        if (user.role() == Role.STUDENT) cardAdminActions.setManaged(false);
        refreshAll();
    }

    public String requestedBorrowStudentCode() {
        if (sessions != null && sessions.requireUser().role() == Role.STUDENT) {
            return sessions.requireUser().studentCode();
        }
        return loanStudentCodeField.getText();
    }

    public void setBorrowAuthorization(BorrowAuthorizationContext context) {
        invalidateBorrowAuthorization();
        borrowAuthorization = context;
        loanStudentCodeField.setText(context.studentCode());
        setStatus("Smart Card đã xác thực; tạo phiếu trong tối đa 60 giây.", false);
    }

    public void invalidateBorrowAuthorization() {
        if (borrowAuthorization != null) {
            borrowAuthorization.invalidate();
            borrowAuthorization = null;
        }
    }

    private void configureTables() {
        studentCodeColumn.setCellValueFactory(value ->
                new SimpleStringProperty(value.getValue().studentCode()));
        studentNameColumn.setCellValueFactory(value ->
                new SimpleStringProperty(orEmpty(value.getValue().fullName())));
        studentBirthColumn.setCellValueFactory(value ->
                new SimpleObjectProperty<>(value.getValue().birthDate()));
        studentClassColumn.setCellValueFactory(value ->
                new SimpleStringProperty(orEmpty(value.getValue().className())));
        studentStatusColumn.setCellValueFactory(value ->
                new SimpleStringProperty(value.getValue().status()));

        equipmentCodeColumn.setCellValueFactory(value ->
                new SimpleStringProperty(value.getValue().equipmentCode()));
        equipmentNameColumn.setCellValueFactory(value ->
                new SimpleStringProperty(value.getValue().equipmentName()));
        equipmentCategoryColumn.setCellValueFactory(value ->
                new SimpleStringProperty(value.getValue().category()));
        equipmentStatusColumn.setCellValueFactory(value ->
                new SimpleStringProperty(value.getValue().status()));

        usernameColumn.setCellValueFactory(value ->
                new SimpleStringProperty(value.getValue().username()));
        displayNameColumn.setCellValueFactory(value ->
                new SimpleStringProperty(value.getValue().displayName()));
        userRoleColumn.setCellValueFactory(value ->
                new SimpleStringProperty(value.getValue().role()));
        userStatusColumn.setCellValueFactory(value ->
                new SimpleStringProperty(value.getValue().status()));

        loanCodeColumn.setCellValueFactory(value ->
                new SimpleStringProperty(value.getValue().loanCode()));
        loanStudentColumn.setCellValueFactory(value ->
                new SimpleStringProperty(value.getValue().studentCode()));
        loanHandlerColumn.setCellValueFactory(value ->
                new SimpleStringProperty(value.getValue().handledBy()));
        loanBorrowedColumn.setCellValueFactory(value ->
                new SimpleStringProperty(format(value.getValue().borrowedAt())));
        loanStatusColumn.setCellValueFactory(value ->
                new SimpleStringProperty(value.getValue().status()));
        loanOutstandingColumn.setCellValueFactory(value ->
                new SimpleObjectProperty<>(value.getValue().outstandingCount()));

        loanItemCodeColumn.setCellValueFactory(value ->
                new SimpleStringProperty(value.getValue().equipmentCode()));
        loanItemNameColumn.setCellValueFactory(value ->
                new SimpleStringProperty(value.getValue().equipmentName()));
        loanItemStatusColumn.setCellValueFactory(value ->
                new SimpleStringProperty(value.getValue().status()));
        auditTimeColumn.setCellValueFactory(value ->
                new SimpleStringProperty(format(value.getValue().occurredAt())));
        auditActorColumn.setCellValueFactory(value -> new SimpleStringProperty(
                orEmpty(value.getValue().actorUsername()).isEmpty()
                        ? orEmpty(value.getValue().attemptedUsername())
                        : value.getValue().actorUsername()));
        auditEventColumn.setCellValueFactory(value ->
                new SimpleStringProperty(value.getValue().eventType()));
        auditOutcomeColumn.setCellValueFactory(value ->
                new SimpleStringProperty(value.getValue().outcome()));
        auditReasonColumn.setCellValueFactory(value ->
                new SimpleStringProperty(orEmpty(value.getValue().reasonCode())));
        auditTargetColumn.setCellValueFactory(value -> new SimpleStringProperty(
                orEmpty(value.getValue().targetType()) + " " + orEmpty(value.getValue().targetId())));
        cardIdColumn.setCellValueFactory(value -> new SimpleStringProperty(value.getValue().cardIdHex()));
        cardStudentColumn.setCellValueFactory(value -> new SimpleStringProperty(
                orEmpty(value.getValue().studentCode()) + " " + orEmpty(value.getValue().studentName())));
        cardStatusColumn.setCellValueFactory(value -> new SimpleStringProperty(value.getValue().status()));
        cardPinColumn.setCellValueFactory(value -> new SimpleStringProperty(
                value.getValue().mustChangePin() ? "BẮT BUỘC ĐỔI" : "ĐÃ ĐỔI"));
        cardFingerprintColumn.setCellValueFactory(value -> new SimpleStringProperty(
                orEmpty(value.getValue().fingerprintHex())));
    }

    @FXML
    private void refreshAll() {
        if (sessions == null) return;
        execute(() -> {
            databaseHealth.requireTask09Schema();
            var role = sessions.requireUser().role();
            return new Snapshot(
                    students.findVisible(), equipment.findAll(),
                    role == Role.ADMIN ? users.findAll() : List.of(), loans.findAll(),
                    role == Role.STAFF ? List.of() : cards.findVisible(),
                    role == Role.ADMIN ? securityAudit.findRecent() : List.of());
        },
                snapshot -> {
                    studentTable.getItems().setAll(snapshot.students());
                    equipmentTable.getItems().setAll(snapshot.equipment());
                    userTable.getItems().setAll(snapshot.users());
                    loanTable.getItems().setAll(snapshot.loans());
                    cardTable.getItems().setAll(snapshot.cards());
                    auditTable.getItems().setAll(snapshot.audit());
                    setStatus("Đã tải dữ liệu quản lý từ MySQL.", false);
                });
    }

    @FXML private void issueCard() {
        Student student=requireSelected(studentTable,"Chọn sinh viên cần phát hành thẻ."); if(student==null)return;
        execute(() -> { cards.issue(student,null,cardService,cardService.getConnectedReader()); return null; },
                ignored -> { setStatus("Phát hành Smart Card thành công.",false); refreshAll(); });
    }

    @FXML private void replaceCard() {
        Student student=requireSelected(studentTable,"Chọn sinh viên cần thay thẻ.");
        SmartCardRecord old=requireSelected(cardTable,"Chọn thẻ ACTIVE/BLOCKED cần thay thế.");
        if(student==null||old==null)return;
        execute(() -> { cards.issue(student,old.id(),cardService,cardService.getConnectedReader()); return null; },
                ignored -> { setStatus("Thay thế Smart Card thành công; thẻ cũ đã thu hồi.",false); refreshAll(); });
    }

    @FXML private void blockCard() {
        SmartCardRecord card=requireSelected(cardTable,"Chọn thẻ cần khóa."); if(card==null)return;
        execute(() -> { cards.block(card); return null; },ignored -> refreshAll());
    }

    @FXML private void revokeCard() {
        SmartCardRecord card=requireSelected(cardTable,"Chọn thẻ cần thu hồi."); if(card==null)return;
        execute(() -> { cards.revoke(card); return null; },ignored -> refreshAll());
    }

    @FXML private void reconcileIssuance() {
        Student student=requireSelected(studentTable,"Chọn sinh viên của lần phát hành PENDING."); if(student==null)return;
        execute(() -> { cards.reconcilePending(student,cardService); return null; },ignored -> refreshAll());
    }

    @FXML
    private void createStudent() {
        Student value = studentFromForm(null);
        execute(() -> students.create(value), created -> {
            studentTable.getItems().add(created);
            studentTable.getItems().sort(java.util.Comparator.comparing(Student::studentCode));
            clearStudentForm();
            setStatus("Đã thêm sinh viên " + created.studentCode() + ".", false);
        });
    }

    @FXML
    private void updateStudent() {
        Student selected = requireSelected(studentTable, "Chọn sinh viên cần cập nhật.");
        if (selected == null) {
            return;
        }
        Student value = studentFromForm(selected.id());
        execute(() -> {
            students.update(value);
            return value;
        }, updated -> {
            replace(studentTable, selected, updated);
            setStatus("Đã cập nhật sinh viên.", false);
        });
    }

    @FXML
    private void deleteStudent() {
        Student selected = requireSelected(studentTable, "Chọn sinh viên cần xóa.");
        if (selected == null) {
            return;
        }
        execute(() -> {
            students.delete(selected.id());
            return null;
        }, ignored -> {
            studentTable.getItems().remove(selected);
            clearStudentForm();
            setStatus("Đã xóa sinh viên.", false);
        });
    }

    @FXML
    private void clearStudentForm() {
        studentTable.getSelectionModel().clearSelection();
        studentCodeField.clear();
        studentNameField.clear();
        studentBirthPicker.setValue(null);
        studentClassField.clear();
        studentStatusBox.setValue("ACTIVE");
    }

    @FXML
    private void searchStudents() {
        execute(() -> students.search(studentSearchField.getText()), values -> {
            studentTable.getItems().setAll(values);
            setStatus("Tìm thấy " + values.size() + " sinh viên.", false);
        });
    }

    @FXML
    private void createEquipment() {
        Equipment value = equipmentFromForm(null);
        execute(() -> equipment.create(value), created -> {
            equipmentTable.getItems().add(created);
            clearEquipmentForm();
            setStatus("Đã thêm thiết bị " + created.equipmentCode() + ".", false);
        });
    }

    @FXML
    private void updateEquipment() {
        Equipment selected = requireSelected(equipmentTable, "Chọn thiết bị cần cập nhật.");
        if (selected == null) {
            return;
        }
        Equipment value = equipmentFromForm(selected.id());
        execute(() -> {
            equipment.update(value);
            return value;
        }, updated -> {
            replace(equipmentTable, selected, updated);
            setStatus("Đã cập nhật thiết bị.", false);
        });
    }

    @FXML
    private void deleteEquipment() {
        Equipment selected = requireSelected(equipmentTable, "Chọn thiết bị cần xóa.");
        if (selected == null) {
            return;
        }
        execute(() -> {
            equipment.delete(selected.id());
            return null;
        }, ignored -> {
            equipmentTable.getItems().remove(selected);
            clearEquipmentForm();
            setStatus("Đã xóa thiết bị.", false);
        });
    }

    @FXML
    private void clearEquipmentForm() {
        equipmentTable.getSelectionModel().clearSelection();
        equipmentCodeField.clear();
        equipmentNameField.clear();
        equipmentCategoryField.clear();
        equipmentDescriptionArea.clear();
        equipmentStatusBox.setValue("AVAILABLE");
    }

    @FXML
    private void searchEquipment() {
        execute(() -> equipment.search(equipmentSearchField.getText()), values -> {
            equipmentTable.getItems().setAll(values);
            setStatus("Tìm thấy " + values.size() + " thiết bị.", false);
        });
    }

    @FXML
    private void createUser() {
        char[] password = capturePassword();
        UserAccount value = userFromForm(null);
        execute(() -> users.create(value, password, studentLinkCodeField.getText()), created -> {
            userTable.getItems().add(created);
            clearUserForm();
            setStatus("Đã thêm người dùng " + created.username() + ".", false);
        });
    }

    @FXML
    private void updateUser() {
        UserAccount selected = requireSelected(userTable, "Chọn người dùng cần cập nhật.");
        if (selected == null) {
            return;
        }
        char[] password = capturePassword();
        UserAccount value = userFromForm(selected.id());
        execute(() -> {
            users.update(value, password);
            return value;
        }, updated -> {
            replace(userTable, selected, updated);
            setStatus("Đã cập nhật người dùng.", false);
        });
    }

    @FXML
    private void deleteUser() {
        UserAccount selected = requireSelected(userTable, "Chọn người dùng cần xóa.");
        if (selected == null) {
            return;
        }
        execute(() -> {
            users.delete(selected.id());
            return null;
        }, ignored -> {
            userTable.getItems().remove(selected);
            clearUserForm();
            setStatus("Đã xóa người dùng.", false);
        });
    }

    @FXML
    private void linkSelectedStudent() {
        UserAccount selected = requireSelected(userTable, "Chọn tài khoản STUDENT cần liên kết.");
        if (selected == null) return;
        execute(() -> {
            users.linkStudent(selected.id(), studentLinkCodeField.getText());
            return null;
        }, ignored -> {
            setStatus("Đã liên kết tài khoản với sinh viên và ghi audit.", false);
            refreshAll();
        });
    }

    @FXML
    private void clearUserForm() {
        userTable.getSelectionModel().clearSelection();
        usernameField.clear();
        displayNameField.clear();
        userPasswordField.clear();
        userRoleBox.setValue("STAFF");
        userStatusBox.setValue("ACTIVE");
        studentLinkCodeField.clear();
    }

    @FXML
    private void createLoan() {
        BorrowAuthorizationContext evidence = borrowAuthorization;
        if (evidence == null) {
            setStatus("Phải cấp quyền mượn bằng RSA + PIN trước khi tạo phiếu.", true);
            return;
        }
        List<String> codes = Arrays.asList(loanEquipmentCodesArea.getText().split("[,;\\r\\n]+"));
        LocalDateTime dueAt = loanDueDatePicker.getValue() == null ? null
                : LocalDateTime.of(loanDueDatePicker.getValue(), LocalTime.of(23, 59, 59));
        borrowAuthorization = null;
        execute(() -> loans.borrow(evidence, dueAt, codes, loanNoteField.getText()), code -> {
                    loanEquipmentCodesArea.clear();
                    loanNoteField.clear();
                    setStatus("Đã tạo phiếu mượn " + code + ".", false);
                    refreshLoans();
                });
    }

    @FXML
    private void refreshLoans() {
        execute(loans::findAll, values -> {
            loanTable.getItems().setAll(values);
            loanItemTable.getItems().clear();
            setStatus("Đã làm mới danh sách phiếu mượn.", false);
        });
    }

    @FXML
    private void returnSelectedItem() {
        Loan loan = requireSelected(loanTable, "Chọn phiếu mượn.");
        LoanItem item = requireSelected(loanItemTable, "Chọn thiết bị cần trả.");
        if (loan == null || item == null) {
            return;
        }
        execute(() -> {
            loans.returnItem(loan.id(), item.id(), returnNoteField.getText());
            return null;
        }, ignored -> {
            returnNoteField.clear();
            setStatus("Đã trả thiết bị " + item.equipmentCode() + ".", false);
            refreshLoans();
        });
    }

    private void loadLoanItems(Loan loan) {
        if (loan == null) {
            loanItemTable.getItems().clear();
            return;
        }
        execute(() -> loans.findItems(loan.id()), values ->
                loanItemTable.getItems().setAll(values));
    }

    private Student studentFromForm(Long id) {
        return new Student(
                id, studentCodeField.getText(), studentNameField.getText(),
                studentBirthPicker.getValue(), studentClassField.getText(),
                studentStatusBox.getValue());
    }

    private Equipment equipmentFromForm(Long id) {
        return new Equipment(
                id, equipmentCodeField.getText(), equipmentNameField.getText(),
                equipmentCategoryField.getText(), equipmentDescriptionArea.getText(),
                equipmentStatusBox.getValue());
    }

    private UserAccount userFromForm(Long id) {
        UserAccount selected = userTable.getSelectionModel().getSelectedItem();
        return new UserAccount(
                id, selected == null ? null : selected.studentId(), usernameField.getText(),
                displayNameField.getText(), userRoleBox.getValue(), userStatusBox.getValue(),
                selected == null ? null : selected.studentCode());
    }

    private void showStudent(Student value) {
        if (value == null) {
            return;
        }
        studentCodeField.setText(value.studentCode());
        studentNameField.setText(value.fullName());
        studentBirthPicker.setValue(value.birthDate());
        studentClassField.setText(value.className());
        studentStatusBox.setValue(value.status());
    }

    private void showEquipment(Equipment value) {
        if (value == null) {
            return;
        }
        equipmentCodeField.setText(value.equipmentCode());
        equipmentNameField.setText(value.equipmentName());
        equipmentCategoryField.setText(value.category());
        equipmentDescriptionArea.setText(value.description());
        equipmentStatusBox.setValue(value.status());
    }

    private void showUser(UserAccount value) {
        if (value == null) {
            return;
        }
        usernameField.setText(value.username());
        displayNameField.setText(value.displayName());
        userPasswordField.clear();
        userRoleBox.setValue(value.role());
        userStatusBox.setValue(value.status());
        studentLinkCodeField.setText(orEmpty(value.studentCode()));
    }

    private char[] capturePassword() {
        char[] result = userPasswordField.getText().toCharArray();
        userPasswordField.clear();
        return result;
    }

    private <T> void execute(Callable<T> action, Consumer<T> onSuccess) {
        CompletableFuture.supplyAsync(() -> {
            try {
                return action.call();
            } catch (Exception exception) {
                throw new CompletionException(exception);
            }
        }, databaseExecutor).whenComplete((value, failure) -> Platform.runLater(() -> {
            if (failure != null) {
                Throwable cause = failure instanceof CompletionException && failure.getCause() != null
                        ? failure.getCause() : failure;
                setStatus(cause.getMessage() == null ? "Lỗi database không xác định."
                        : cause.getMessage(), true);
                return;
            }
            onSuccess.accept(value);
        }));
    }

    private <T> T requireSelected(TableView<T> table, String message) {
        T value = table.getSelectionModel().getSelectedItem();
        if (value == null) {
            setStatus(message, true);
        }
        return value;
    }

    private static <T> void replace(TableView<T> table, T oldValue, T newValue) {
        int index = table.getItems().indexOf(oldValue);
        if (index >= 0) {
            table.getItems().set(index, newValue);
            table.getSelectionModel().select(index);
        }
    }

    private void setStatus(String message, boolean error) {
        managementStatusLabel.setText(message);
        managementStatusLabel.getStyleClass().removeAll("status-info", "status-success", "status-error");
        managementStatusLabel.getStyleClass().add(error ? "status-error" : "status-success");
    }

    public void shutdown() {
        invalidateBorrowAuthorization();
        databaseExecutor.shutdownNow();
    }

    private static String orEmpty(String value) {
        return value == null ? "" : value;
    }

    private static String format(LocalDateTime value) {
        return value == null ? "—" : DATE_TIME.format(value);
    }

    private record Snapshot(
            List<Student> students,
            List<Equipment> equipment,
            List<UserAccount> users,
            List<Loan> loans,
            List<SmartCardRecord> cards,
            List<SecurityAuditEntry> audit) {
    }
}
