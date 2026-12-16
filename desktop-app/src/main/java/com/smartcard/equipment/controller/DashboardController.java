package com.smartcard.equipment.controller;

import com.smartcard.equipment.card.ApduCommands;
import com.smartcard.equipment.card.ApduResponse;
import com.smartcard.equipment.card.CardOperationException;
import com.smartcard.equipment.card.CardService;
import com.smartcard.equipment.database.StudentRegistry;
import com.smartcard.equipment.database.CardKeyRepository;
import com.smartcard.equipment.model.StudentPhoto;
import com.smartcard.equipment.model.StudentProfile;
import com.smartcard.equipment.service.StudentPhotoService;
import com.smartcard.equipment.service.StudentProfileService;
import com.smartcard.equipment.service.FirstPinChangeService;
import com.smartcard.equipment.service.CardLifecycleService;
import com.smartcard.equipment.repository.CardLifecycleRepository;
import com.smartcard.equipment.repository.SecurityAuditRepository;
import com.smartcard.equipment.security.CardAuthenticationResult;
import com.smartcard.equipment.security.RsaCardAuthenticationService;
import com.smartcard.equipment.security.AuthorizationService;
import com.smartcard.equipment.security.BorrowAuthorizationContext;
import com.smartcard.equipment.security.CardBorrowAuthorizationService;
import com.smartcard.equipment.security.SessionManager;
import com.smartcard.equipment.security.SessionService;
import com.smartcard.equipment.security.Role;
import java.io.ByteArrayInputStream;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Pane;
import javafx.stage.FileChooser;

/** Handles UI events while all PC/SC I/O runs on one background thread. */
public final class DashboardController {

    private static final DateTimeFormatter LOG_TIME =
            DateTimeFormatter.ofPattern("HH:mm:ss");

    private final CardService cardService = new CardService();
    private final StudentProfileService profileService = new StudentProfileService();
    private final StudentPhotoService photoService = new StudentPhotoService();
    private final StudentRegistry studentRegistry = new StudentRegistry();
    private final CardKeyRepository cardKeyRepository = new CardKeyRepository();
    private final RsaCardAuthenticationService cardAuthenticationService =
            new RsaCardAuthenticationService(cardKeyRepository);
    private final ExecutorService cardExecutor = Executors.newSingleThreadExecutor(
            new DaemonThreadFactory());

    @FXML private ComboBox<String> readerComboBox;
    @FXML private Button refreshReadersButton;
    @FXML private Button connectButton;
    @FXML private Button disconnectButton;
    @FXML private ProgressIndicator progressIndicator;
    @FXML private Label connectionStatusLabel;
    @FXML private Label connectedReaderLabel;
    @FXML private Label cardIdLabel;
    @FXML private Label profileStatusLabel;
    @FXML private Label authenticationStatusLabel;
    @FXML private Label keyFingerprintLabel;
    @FXML private Label pinRetriesLabel;
    @FXML private Label operationStatusLabel;
    @FXML private Pane cardActionsPane;
    @FXML private Pane pinActionsPane;
    @FXML private Pane profileActionsPane;
    @FXML private PasswordField verifyPinField;
    @FXML private PasswordField oldPinField;
    @FXML private PasswordField newPinField;
    @FXML private PasswordField confirmPinField;
    @FXML private Label pinPolicyLabel;
    @FXML private TabPane mainTabs;
    @FXML private Tab pinTab;
    @FXML private TextField studentIdField;
    @FXML private TextField fullNameField;
    @FXML private DatePicker birthDatePicker;
    @FXML private TextField classNameField;
    @FXML private ImageView studentPhotoImageView;
    @FXML private Label photoPlaceholderLabel;
    @FXML private Label photoSizeLabel;
    @FXML private Button removePhotoButton;
    @FXML private Button writeProfileButton;
    @FXML private TextArea operationLogArea;
    @FXML private ManagementController managementController;
    @FXML private Label signedInUserLabel;
    @FXML private Label signedInRoleLabel;

    private boolean busy;
    private StudentPhoto studentPhoto;
    private boolean photoModified;
    private SessionManager sessions;
    private AuthorizationService authorization;
    private SessionService sessionService;
    private CardBorrowAuthorizationService borrowAuthorizationService;
    private FirstPinChangeService firstPinChangeService;
    private Runnable logoutCallback;
    private BorrowAuthorizationContext borrowAuthorization;

    public void configure(SessionManager sessions, Runnable logoutCallback) {
        this.sessions = sessions;
        this.logoutCallback = logoutCallback;
        AuthorizationService authorization = new AuthorizationService(sessions);
        this.authorization = authorization;
        this.sessionService = new SessionService(sessions);
        this.borrowAuthorizationService = new CardBorrowAuthorizationService(
                authorization, sessions, cardAuthenticationService);
        this.firstPinChangeService = new FirstPinChangeService(
                new CardLifecycleRepository(), new SecurityAuditRepository(), authorization);
        var user = sessions.requireUser();
        signedInUserLabel.setText(user.displayName() + " (" + user.username() + ")");
        signedInRoleLabel.setText(user.role().name());
        boolean canManageCards = authorization.has(
                com.smartcard.equipment.security.Permission.MANAGE_CARDS);
        writeProfileButton.setVisible(canManageCards);
        writeProfileButton.setManaged(canManageCards);
        CardLifecycleService lifecycle = new CardLifecycleService(
                new CardLifecycleRepository(), new SecurityAuditRepository(),
                authorization, cardAuthenticationService);
        managementController.configure(sessions, authorization, lifecycle, cardService);
    }

    @FXML
    private void initialize() {
        readerComboBox.getSelectionModel().selectedItemProperty()
                .addListener((observable, previous, current) -> refreshControlState());
        operationLogArea.setText("");
        showStudentPhoto(null);
        setConnectedState(false);
        setStatus("Sẵn sàng. Hãy bật JAVACOS và chọn PC/SC reader.", "status-info");
        refreshReaders();
    }

    @FXML
    private void refreshReaders() {
        execute(
                "Làm mới reader",
                cardService::listReaders,
                readers -> {
                    String previous = readerComboBox.getValue();
                    readerComboBox.getItems().setAll(readers);
                    if (previous != null && readers.contains(previous)) {
                        readerComboBox.setValue(previous);
                    } else if (!readers.isEmpty()) {
                        readerComboBox.getSelectionModel().selectFirst();
                    }
                    if (readers.isEmpty()) {
                        setStatus("Không tìm thấy PC/SC reader.", "status-error");
                        appendLog("Không có reader khả dụng.");
                    } else {
                        setStatus("Đã tìm thấy " + readers.size() + " reader.", "status-info");
                        appendLog("Đã làm mới danh sách reader.");
                    }
                });
    }

    @FXML
    private void connectCard() {
        String reader = readerComboBox.getValue();
        execute(
                "Kết nối",
                () -> cardService.connect(reader),
                atr -> {
                    resetAuthenticationPresentation();
                    setConnectedState(true);
                    connectedReaderLabel.setText(cardService.getConnectedReader());
                    setStatus("Đã kết nối và SELECT applet thành công.", "status-success");
                    appendLog("Kết nối thành công; ATR=" + atr + ".");
                    checkFirstPinRequirement();
                });
    }

    @FXML
    private void disconnectCard() {
        execute(
                "Ngắt kết nối",
                () -> {
                    cardService.disconnect();
                    return null;
                },
                ignored -> {
                    invalidateBorrowAuthorization();
                    resetCardPresentation();
                    setConnectedState(false);
                    setStatus("Đã ngắt kết nối Smart Card.", "status-info");
                    appendLog("Đã ngắt kết nối.");
                });
    }

    @FXML
    private void authorizeBorrowing() {
        if (borrowAuthorizationService == null) {
            setStatus("Phiên đăng nhập chưa sẵn sàng.", "status-error");
            return;
        }
        char[] pin = capturePin(verifyPinField);
        String studentCode = managementController.requestedBorrowStudentCode();
        invalidateBorrowAuthorization();
        execute("Xác thực mượn bằng RSA + PIN",
                () -> borrowAuthorizationService.authorize(cardService,
                        cardService.getConnectedReader(), studentCode, pin),
                context -> {
                    borrowAuthorization = context;
                    managementController.setBorrowAuthorization(context);
                    setStatus("Đã cấp bằng chứng mượn dùng một lần, hiệu lực tối đa 60 giây.",
                            "status-success");
                    appendLog("RSA + PIN + liên kết thẻ thành công cho " + context.studentCode() + ".");
                });
    }

    @FXML
    private void logout() {
        invalidateBorrowAuthorization();
        execute("Đăng xuất", () -> {
            cardService.disconnect();
            sessionService.logout();
            return null;
        }, ignored -> logoutCallback.run());
    }

    @FXML
    private void readCardId() {
        execute(
                "Đọc mã thẻ",
                () -> cardService.transmit("GET_CARD_ID", ApduCommands.getCardId())
                        .requireSuccess("Đọc mã thẻ"),
                response -> {
                    byte[] data = requireDataLength(response, 8, "Mã thẻ");
                    cardIdLabel.setText(CardService.toHex(data));
                    setStatus("Đọc mã thẻ thành công.", "status-success");
                    appendLog("GET_CARD_ID thành công.");
                });
    }

    @FXML
    private void authenticateCard() {
        resetAuthenticationPresentation();
        execute(
                "Xác minh RSA",
                () -> cardAuthenticationService.authenticate(
                        cardService,
                        cardService.getConnectedReader()),
                result -> {
                    showAuthenticationSuccess(result);
                    setStatus("Đã xác minh RSA và trust record của thẻ.",
                            "status-success");
                    appendLog("RSA challenge-response thành công; fingerprint đã ACTIVE.");
                });
    }

    @FXML
    private void readProfileStatus() {
        execute(
                "Kiểm tra hồ sơ",
                () -> cardService.transmit(
                        "GET_PROFILE_STATUS", ApduCommands.getProfileStatus())
                        .requireSuccess("Kiểm tra trạng thái hồ sơ"),
                response -> {
                    byte[] data = requireDataLength(response, 1, "Trạng thái hồ sơ");
                    if (data[0] == 0x00) {
                        profileStatusLabel.setText("Chưa có hồ sơ hợp lệ");
                    } else if (data[0] == 0x01) {
                        profileStatusLabel.setText("Có hồ sơ đã ghi hoàn tất");
                    } else {
                        throw new IllegalArgumentException(
                                "Thẻ trả giá trị trạng thái hồ sơ không hợp lệ.");
                    }
                    setStatus("Đã cập nhật trạng thái hồ sơ.", "status-success");
                    appendLog("GET_PROFILE_STATUS thành công.");
                });
    }

    @FXML
    private void verifyPin() {
        char[] pin = capturePin(verifyPinField);
        execute(
                "Xác thực PIN",
                () -> {
                    try {
                        if (sessions.requireUser().role() == Role.STUDENT) {
                            firstPinChangeService.requireReady(cardService);
                        }
                        return cardService.transmit(
                                "VERIFY_PIN", ApduCommands.verifyPin(pin))
                                .requireSuccess("Xác thực PIN");
                    } finally {
                        Arrays.fill(pin, '\0');
                    }
                },
                response -> {
                    setStatus("Xác thực PIN thành công.", "status-success");
                    appendLog("VERIFY_PIN thành công.");
                });
    }

    @FXML
    private void readPinRetries() {
        execute(
                "Đọc số lần thử PIN",
                () -> cardService.transmit(
                        "GET_PIN_RETRIES", ApduCommands.getPinRetries())
                        .requireSuccess("Đọc số lần thử PIN"),
                response -> {
                    byte[] data = requireDataLength(response, 1, "Số lần thử PIN");
                    int retries = data[0] & 0xFF;
                    pinRetriesLabel.setText(Integer.toString(retries));
                    setStatus("Còn " + retries + " lần thử PIN.", "status-success");
                    appendLog("GET_PIN_RETRIES thành công.");
                });
    }

    @FXML
    private void changePin() {
        char[] oldPin = capturePin(oldPinField);
        char[] newPin = capturePin(newPinField);
        char[] confirmation = capturePin(confirmPinField);
        execute(
                "Đổi PIN",
                () -> {
                    try {
                        if (sessions.requireUser().role() == Role.STUDENT
                                && firstPinChangeService.isRequired(cardService)) {
                            firstPinChangeService.change(cardService, oldPin, newPin, confirmation);
                            return new byte[0];
                        }
                        if (!Arrays.equals(newPin, confirmation)) {
                            throw new IllegalArgumentException("Xác nhận PIN mới không khớp.");
                        }
                        return cardService.transmit(
                                "CHANGE_PIN", ApduCommands.changePin(oldPin, newPin))
                                .requireSuccess("Đổi PIN");
                    } finally {
                        Arrays.fill(oldPin, '\0');
                        Arrays.fill(newPin, '\0');
                        Arrays.fill(confirmation, '\0');
                    }
                },
                response -> {
                    setStatus("Đổi PIN thành công.", "status-success");
                    appendLog("CHANGE_PIN thành công.");
                    pinPolicyLabel.setText("PIN đã được đổi; các chức năng yêu cầu PIN đã mở.");
                });
    }

    @FXML
    private void reconcilePinChange() {
        char[] currentPin = capturePin(newPinField);
        execute("Đối soát PIN", () -> {
            firstPinChangeService.reconcile(cardService, currentPin);
            return null;
        }, ignored -> {
            pinPolicyLabel.setText("Đã đối soát PIN với MySQL.");
            setStatus("Đối soát PIN thành công.", "status-success");
        });
    }

    private void checkFirstPinRequirement() {
        if (sessions == null || sessions.requireUser().role() != Role.STUDENT) {
            pinPolicyLabel.setText("Tài khoản quản trị không thuộc chính sách đổi PIN lần đầu.");
            return;
        }
        execute("Kiểm tra chính sách PIN", () -> firstPinChangeService.isRequired(cardService),
                required -> {
                    if (required) {
                        pinPolicyLabel.setText(
                                "Bắt buộc đổi PIN lần đầu. Các chức năng yêu cầu PIN đang bị khóa.");
                        mainTabs.getSelectionModel().select(pinTab);
                    } else {
                        pinPolicyLabel.setText("PIN đã được cá nhân hóa.");
                    }
                });
    }

    @FXML
    private void readProfile() {
        execute(
                "Đọc hồ sơ",
                () -> {
                    if (sessions.requireUser().role() == Role.STUDENT) {
                        firstPinChangeService.requireReady(cardService);
                    }
                    StudentPhoto photo = readPhotoFromCard();
                    ApduResponse response = cardService.transmit(
                            "READ_PROFILE", ApduCommands.readProfile())
                            .requireSuccess("Đọc hồ sơ");
                    StudentProfile profile = profileService.decode(response.getData());
                    return new ProfileReadResult(profile, photo);
                },
                result -> {
                    StudentProfile profile = result.profile;
                    studentIdField.setText(profile.getStudentId());
                    fullNameField.setText(profile.getFullName());
                    birthDatePicker.setValue(profile.getBirthDate());
                    classNameField.setText(profile.getClassName());
                    studentPhoto = result.photo;
                    photoModified = false;
                    showStudentPhoto(studentPhoto);
                    setStatus(
                            studentPhoto == null
                                    ? "Đọc hồ sơ thành công; thẻ chưa có ảnh."
                                    : "Đọc hồ sơ và ảnh sinh viên thành công.",
                            "status-success");
                    appendLog(
                            "Đọc Photo v1 và READ_PROFILE thành công; "
                                    + "trạng thái PIN đã được tiêu thụ.");
                });
    }

    @FXML
    private void writeProfile() {
        StudentProfile profile;
        byte[] payload;
        try {
            if (birthDatePicker.getValue() == null) {
                throw new IllegalArgumentException("Ngày sinh không được để trống.");
            }
            profile = new StudentProfile(
                    studentIdField.getText().trim(),
                    fullNameField.getText().trim(),
                    birthDatePicker.getValue(),
                    classNameField.getText().trim());
            payload = profileService.encode(profile);
        } catch (RuntimeException exception) {
            handleFailure("Kiểm tra hồ sơ", exception);
            return;
        }

        final StudentPhoto photoSnapshot = studentPhoto;
        final boolean updatePhoto = photoModified;

        execute(
                "Ghi hồ sơ demo",
                () -> {
                    authorization.require(
                            com.smartcard.equipment.security.Permission.MANAGE_CARDS);
                    byte[] cardId = null;
                    try {
                        cardId = requireDataLength(
                                cardService.transmit(
                                        "GET_CARD_ID", ApduCommands.getCardId())
                                        .requireSuccess("Đọc mã thẻ để kiểm tra trùng"),
                                8,
                                "Mã thẻ");
                        try (StudentRegistry.Registration registration =
                                studentRegistry.reserve(profile, cardId)) {
                            cardService.transmit(
                                    "WRITE_PROFILE", ApduCommands.writeProfile(payload))
                                    .requireSuccess("Ghi hồ sơ demo");
                            if (updatePhoto) {
                                if (photoSnapshot == null) {
                                    cardService.transmit(
                                            "DELETE_PHOTO", ApduCommands.deletePhoto())
                                            .requireSuccess("Xóa ảnh sinh viên");
                                } else {
                                    writePhotoToCard(photoSnapshot);
                                }
                            }
                            registration.commit();
                        }
                        return null;
                    } finally {
                        if (cardId != null) {
                            Arrays.fill(cardId, (byte) 0x00);
                        }
                        Arrays.fill(payload, (byte) 0x00);
                    }
                },
                ignored -> {
                    photoModified = false;
                    profileStatusLabel.setText("Có hồ sơ đã ghi hoàn tất");
                    setStatus(
                            updatePhoto
                                    ? "Ghi hồ sơ và cập nhật ảnh thành công."
                                    : "Ghi hồ sơ demo thành công; ảnh được giữ nguyên.",
                            "status-success");
                    appendLog(
                            updatePhoto
                                    ? "WRITE_PROFILE và Photo v1 thành công trong chế độ demo."
                                    : "WRITE_PROFILE thành công; Photo v1 không thay đổi.");
                });
    }

    @FXML
    private void chooseStudentPhoto() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Chọn ảnh sinh viên");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter(
                        "Ảnh JPEG hoặc PNG", "*.jpg", "*.jpeg", "*.png"),
                new FileChooser.ExtensionFilter("Tất cả tệp", "*.*"));
        java.io.File selected = chooser.showOpenDialog(
                studentPhotoImageView.getScene().getWindow());
        if (selected == null) {
            return;
        }
        try {
            studentPhoto = photoService.prepare(selected.toPath());
            photoModified = true;
            showStudentPhoto(studentPhoto);
            setStatus(
                    "Đã chuẩn hóa ảnh về 128 × 192; ảnh sẽ được ghi cùng hồ sơ.",
                    "status-success");
            appendLog("Đã chọn và nén ảnh sinh viên; chưa gửi dữ liệu ảnh tới thẻ.");
        } catch (RuntimeException exception) {
            handleFailure("Xử lý ảnh sinh viên", exception);
        }
    }

    @FXML
    private void removeStudentPhoto() {
        studentPhoto = null;
        photoModified = true;
        showStudentPhoto(null);
        setStatus(
                "Ảnh đã được xóa khỏi form; bấm ghi hồ sơ để cập nhật thẻ.",
                "status-info");
        appendLog("Đã đánh dấu xóa Photo v1; chưa gửi lệnh DELETE_PHOTO.");
    }

    private StudentPhoto readPhotoFromCard() throws CardOperationException {
        ApduResponse infoResponse = cardService.transmit(
                "GET_PHOTO_INFO", ApduCommands.getPhotoInfo());
        if (infoResponse.getStatusWord() == 0x6A88) {
            return null;
        }
        infoResponse.requireSuccess("Đọc metadata ảnh");
        StudentPhotoService.PhotoInfo info = photoService.decodeInfo(
                infoResponse.getData());
        byte[] jpegData = new byte[info.getLength()];
        try {
            int offset = 0;
            while (offset < jpegData.length) {
                int length = Math.min(
                        ApduCommands.PHOTO_CHUNK_BYTES,
                        jpegData.length - offset);
                ApduResponse chunkResponse = cardService.transmit(
                        "READ_PHOTO_CHUNK",
                        ApduCommands.readPhotoChunk(offset, length))
                        .requireSuccess("Đọc dữ liệu ảnh");
                byte[] chunk = requireDataLength(
                        chunkResponse,
                        length,
                        "Chunk ảnh");
                System.arraycopy(chunk, 0, jpegData, offset, length);
                Arrays.fill(chunk, (byte) 0x00);
                offset += length;
            }
            return photoService.fromCard(info, jpegData);
        } finally {
            Arrays.fill(jpegData, (byte) 0x00);
        }
    }

    private void writePhotoToCard(StudentPhoto photo)
            throws CardOperationException {
        cardService.transmit(
                "BEGIN_PHOTO_WRITE", ApduCommands.beginPhotoWrite(photo))
                .requireSuccess("Bắt đầu ghi ảnh");
        byte[] jpegData = photo.getJpegData();
        try {
            int offset = 0;
            while (offset < jpegData.length) {
                int length = Math.min(
                        ApduCommands.PHOTO_CHUNK_BYTES,
                        jpegData.length - offset);
                cardService.transmit(
                        "WRITE_PHOTO_CHUNK",
                        ApduCommands.writePhotoChunk(jpegData, offset, length))
                        .requireSuccess("Ghi dữ liệu ảnh");
                offset += length;
            }
            cardService.transmit(
                    "COMMIT_PHOTO", ApduCommands.commitPhoto())
                    .requireSuccess("Hoàn tất ghi ảnh");
        } finally {
            Arrays.fill(jpegData, (byte) 0x00);
        }
    }

    private void showStudentPhoto(StudentPhoto photo) {
        if (photo == null) {
            studentPhotoImageView.setImage(null);
            photoPlaceholderLabel.setVisible(true);
            photoSizeLabel.setText("Chưa chọn ảnh");
            removePhotoButton.setDisable(true);
            return;
        }
        byte[] jpegData = photo.getJpegData();
        try {
            Image image = new Image(new ByteArrayInputStream(jpegData));
            if (image.isError()) {
                throw new IllegalArgumentException("Không thể hiển thị JPEG đã chuẩn hóa.");
            }
            studentPhotoImageView.setImage(image);
            photoPlaceholderLabel.setVisible(false);
            photoSizeLabel.setText(String.format(
                    "%d × %d • %.1f KiB / 12 KiB",
                    photo.getWidth(),
                    photo.getHeight(),
                    photo.getDataLength() / 1024.0));
            removePhotoButton.setDisable(false);
        } finally {
            Arrays.fill(jpegData, (byte) 0x00);
        }
    }

    public void shutdown() {
        invalidateBorrowAuthorization();
        cardService.close();
        cardExecutor.shutdownNow();
        if (managementController != null) {
            managementController.shutdown();
        }
    }

    private <T> void execute(
            String operation,
            Callable<T> action,
            Consumer<T> onSuccess) {
        if (busy) {
            setStatus("Đang xử lý thao tác khác.", "status-info");
            return;
        }
        setBusy(true);
        CompletableFuture.supplyAsync(() -> {
            try {
                return action.call();
            } catch (Exception exception) {
                throw new CompletionException(exception);
            }
        }, cardExecutor).whenComplete((result, failure) -> Platform.runLater(() -> {
            setBusy(false);
            if (failure != null) {
                handleFailure(operation, unwrap(failure));
                return;
            }
            try {
                onSuccess.accept(result);
            } catch (RuntimeException exception) {
                handleFailure(operation, exception);
            }
        }));
    }

    private void handleFailure(String operation, Throwable failure) {
        String message = failure.getMessage();
        if (message == null || message.trim().isEmpty()) {
            message = "Lỗi không xác định.";
        }
        setStatus(message, "status-error");
        appendLog(operation + " thất bại: " + message);

        if (failure instanceof CardOperationException
                && ((CardOperationException) failure).isTransportFailure()) {
            invalidateBorrowAuthorization();
            resetCardPresentation();
            setConnectedState(false);
        } else if (!cardService.isConnected()) {
            setConnectedState(false);
        }
        if (sessions != null && sessions.currentUser().isEmpty() && logoutCallback != null) {
            logoutCallback.run();
        }
    }

    private char[] capturePin(PasswordField field) {
        String value = field.getText();
        field.clear();
        return value.toCharArray();
    }

    private static byte[] requireDataLength(
            ApduResponse response,
            int expectedLength,
            String fieldName) {
        byte[] data = response.getData();
        if (data.length != expectedLength) {
            throw new IllegalArgumentException(
                    fieldName + " có độ dài phản hồi không hợp lệ.");
        }
        return data;
    }

    private void setBusy(boolean value) {
        busy = value;
        progressIndicator.setVisible(value);
        refreshControlState();
    }

    private void setConnectedState(boolean connected) {
        connectionStatusLabel.setText(connected ? "Đã kết nối" : "Chưa kết nối");
        connectionStatusLabel.getStyleClass().removeAll(
                "connection-online", "connection-offline");
        connectionStatusLabel.getStyleClass().add(
                connected ? "connection-online" : "connection-offline");
        refreshControlState();
    }

    private void refreshControlState() {
        boolean connected = cardService.isConnected();
        boolean readerSelected = readerComboBox.getValue() != null;
        readerComboBox.setDisable(busy || connected);
        refreshReadersButton.setDisable(busy || connected);
        connectButton.setDisable(busy || connected || !readerSelected);
        disconnectButton.setDisable(busy || !connected);
        cardActionsPane.setDisable(busy || !connected);
        pinActionsPane.setDisable(busy || !connected);
        profileActionsPane.setDisable(busy || !connected);
    }

    private void resetCardPresentation() {
        connectedReaderLabel.setText("—");
        cardIdLabel.setText("—");
        profileStatusLabel.setText("Chưa kiểm tra");
        pinRetriesLabel.setText("—");
        resetAuthenticationPresentation();
    }

    private void resetAuthenticationPresentation() {
        authenticationStatusLabel.setText("Chưa xác minh");
        keyFingerprintLabel.setText("—");
    }

    private void invalidateBorrowAuthorization() {
        if (borrowAuthorization != null) {
            borrowAuthorization.invalidate();
            borrowAuthorization = null;
        }
        if (managementController != null) managementController.invalidateBorrowAuthorization();
    }

    private void showAuthenticationSuccess(CardAuthenticationResult result) {
        authenticationStatusLabel.setText("Đã xác minh");
        keyFingerprintLabel.setText(groupFingerprint(result.getFingerprintHex()));
    }

    private static String groupFingerprint(String value) {
        StringBuilder grouped = new StringBuilder(value.length() + 15);
        for (int index = 0; index < value.length(); index += 4) {
            if (index > 0) {
                grouped.append(' ');
            }
            grouped.append(value, index, Math.min(index + 4, value.length()));
        }
        return grouped.toString();
    }

    private void setStatus(String message, String styleClass) {
        operationStatusLabel.setText(message);
        operationStatusLabel.getStyleClass().removeAll(
                "status-info", "status-success", "status-error");
        operationStatusLabel.getStyleClass().add(styleClass);
    }

    private void appendLog(String message) {
        String time = LocalTime.now().format(LOG_TIME);
        operationLogArea.appendText("[" + time + "] " + message + System.lineSeparator());
    }

    private static Throwable unwrap(Throwable failure) {
        Throwable current = failure;
        while ((current instanceof CompletionException)
                && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    private static final class DaemonThreadFactory implements ThreadFactory {
        @Override
        public Thread newThread(Runnable task) {
            Thread thread = new Thread(task, "smart-card-io");
            thread.setDaemon(true);
            return thread;
        }
    }

    private static final class ProfileReadResult {

        private final StudentProfile profile;
        private final StudentPhoto photo;

        private ProfileReadResult(StudentProfile profile, StudentPhoto photo) {
            this.profile = profile;
            this.photo = photo;
        }
    }
}
