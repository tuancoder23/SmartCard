package com.smartcard.equipment.controller;

import com.smartcard.equipment.card.ApduCommands;
import com.smartcard.equipment.card.ApduResponse;
import com.smartcard.equipment.card.CardOperationException;
import com.smartcard.equipment.card.CardService;
import com.smartcard.equipment.model.StudentProfile;
import com.smartcard.equipment.service.StudentProfileService;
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
import javafx.scene.layout.Pane;

/** Handles UI events while all PC/SC I/O runs on one background thread. */
public final class DashboardController {

    private static final DateTimeFormatter LOG_TIME =
            DateTimeFormatter.ofPattern("HH:mm:ss");

    private final CardService cardService = new CardService();
    private final StudentProfileService profileService = new StudentProfileService();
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
    @FXML private Label pinRetriesLabel;
    @FXML private Label operationStatusLabel;
    @FXML private Pane cardActionsPane;
    @FXML private Pane pinActionsPane;
    @FXML private Pane profileActionsPane;
    @FXML private PasswordField verifyPinField;
    @FXML private PasswordField oldPinField;
    @FXML private PasswordField newPinField;
    @FXML private TextField studentIdField;
    @FXML private TextField fullNameField;
    @FXML private DatePicker birthDatePicker;
    @FXML private TextField classNameField;
    @FXML private TextArea operationLogArea;

    private boolean busy;

    @FXML
    private void initialize() {
        readerComboBox.getSelectionModel().selectedItemProperty()
                .addListener((observable, previous, current) -> refreshControlState());
        operationLogArea.setText("");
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
                    setConnectedState(true);
                    connectedReaderLabel.setText(cardService.getConnectedReader());
                    setStatus("Đã kết nối và SELECT applet thành công.", "status-success");
                    appendLog("Kết nối thành công; ATR=" + atr + ".");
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
                    resetCardPresentation();
                    setConnectedState(false);
                    setStatus("Đã ngắt kết nối Smart Card.", "status-info");
                    appendLog("Đã ngắt kết nối.");
                });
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
        execute(
                "Đổi PIN",
                () -> {
                    try {
                        return cardService.transmit(
                                "CHANGE_PIN", ApduCommands.changePin(oldPin, newPin))
                                .requireSuccess("Đổi PIN");
                    } finally {
                        Arrays.fill(oldPin, '\0');
                        Arrays.fill(newPin, '\0');
                    }
                },
                response -> {
                    setStatus("Đổi PIN thành công.", "status-success");
                    appendLog("CHANGE_PIN thành công.");
                });
    }

    @FXML
    private void readProfile() {
        execute(
                "Đọc hồ sơ",
                () -> cardService.transmit(
                        "READ_PROFILE", ApduCommands.readProfile())
                        .requireSuccess("Đọc hồ sơ"),
                response -> {
                    StudentProfile profile = profileService.decode(response.getData());
                    studentIdField.setText(profile.getStudentId());
                    fullNameField.setText(profile.getFullName());
                    birthDatePicker.setValue(profile.getBirthDate());
                    classNameField.setText(profile.getClassName());
                    setStatus("Đọc hồ sơ sinh viên thành công.", "status-success");
                    appendLog("READ_PROFILE thành công; trạng thái PIN đã được tiêu thụ.");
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

        execute(
                "Ghi hồ sơ demo",
                () -> {
                    try {
                        return cardService.transmit(
                                "WRITE_PROFILE", ApduCommands.writeProfile(payload))
                                .requireSuccess("Ghi hồ sơ demo");
                    } finally {
                        Arrays.fill(payload, (byte) 0x00);
                    }
                },
                response -> {
                    profileStatusLabel.setText("Có hồ sơ đã ghi hoàn tất");
                    setStatus("Ghi hồ sơ demo thành công.", "status-success");
                    appendLog("WRITE_PROFILE thành công trong chế độ phát hành thử nghiệm.");
                });
    }

    public void shutdown() {
        cardService.close();
        cardExecutor.shutdownNow();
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
            resetCardPresentation();
            setConnectedState(false);
        } else if (!cardService.isConnected()) {
            setConnectedState(false);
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
}
