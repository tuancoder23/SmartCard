package com.smartcard.equipment.controller;

import com.smartcard.equipment.security.AuthenticatedUser;
import com.smartcard.equipment.security.AuthenticationService;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextField;

public final class LoginController {
    private final AuthenticationService authentication = new AuthenticationService();
    private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "authentication-worker"); thread.setDaemon(true); return thread;
    });
    @FXML private TextField usernameField;
    @FXML private PasswordField passwordField;
    @FXML private Label statusLabel;
    @FXML private ProgressIndicator progress;
    @FXML private Button loginButton;
    private Consumer<AuthenticatedUser> onAuthenticated;

    public void configure(Consumer<AuthenticatedUser> callback) { this.onAuthenticated = callback; }

    @FXML private void login() {
        if (onAuthenticated == null || loginButton.isDisable()) return;
        String username = usernameField.getText();
        char[] password = passwordField.getText().toCharArray();
        passwordField.clear();
        setBusy(true);
        CompletableFuture.supplyAsync(() -> {
            try { return authentication.login(username, password); }
            catch (Exception exception) { throw new CompletionException(exception); }
        }, executor).whenComplete((user, failure) -> Platform.runLater(() -> {
            setBusy(false);
            if (failure != null) {
                Throwable cause = failure instanceof CompletionException && failure.getCause() != null
                        ? failure.getCause() : failure;
                show(cause.getMessage() == null ? "Đăng nhập thất bại." : cause.getMessage(), true);
            } else onAuthenticated.accept(user);
        }));
    }

    private void setBusy(boolean busy) { loginButton.setDisable(busy); progress.setVisible(busy); }
    private void show(String message, boolean error) {
        statusLabel.setText(message);
        statusLabel.getStyleClass().removeAll("status-info", "status-success", "status-error");
        statusLabel.getStyleClass().add(error ? "status-error" : "status-info");
    }
    public void shutdown() { executor.shutdownNow(); }
}
