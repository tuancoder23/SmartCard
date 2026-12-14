package com.smartcard.equipment;

import com.smartcard.equipment.controller.DashboardController;
import com.smartcard.equipment.controller.LoginController;
import com.smartcard.equipment.security.AuthenticatedUser;
import com.smartcard.equipment.security.SessionManager;
import java.io.IOException;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

/** JavaFX entry point for Smart Card equipment management. */
public final class MainApp extends Application {

    private DashboardController controller;
    private LoginController loginController;
    private Stage stage;
    private final SessionManager sessions = new SessionManager();

    @Override
    public void start(Stage stage) throws IOException {
        this.stage = stage;
        stage.setMinWidth(1024);
        stage.setMinHeight(680);
        showLogin();
        stage.show();
    }

    private void showLogin() {
        shutdownControllers();
        sessions.clear();
        try {
            FXMLLoader loader = new FXMLLoader(MainApp.class.getResource("/fxml/login.fxml"));
            Parent root = loader.load();
            loginController = loader.getController();
            loginController.configure(this::showDashboard);
            stage.setTitle("Đăng nhập — Smart Card Equipment Management");
            stage.setScene(scene(root, 1024, 680));
        } catch (IOException exception) { throw new IllegalStateException("Không thể mở Login Screen.", exception); }
    }

    private void showDashboard(AuthenticatedUser user) {
        sessions.start(user);
        try {
            if (loginController != null) { loginController.shutdown(); loginController = null; }
            FXMLLoader loader = new FXMLLoader(MainApp.class.getResource("/fxml/dashboard.fxml"));
            Parent root = loader.load();
            controller = loader.getController();
            controller.configure(sessions, this::showLogin);
            stage.setTitle(user.role() + " — Smart Card Equipment Management");
            stage.setScene(scene(root, 1180, 760));
        } catch (IOException exception) { sessions.clear(); throw new IllegalStateException("Không thể mở Dashboard.", exception); }
    }

    private Scene scene(Parent root, double width, double height) {
        Scene scene = new Scene(root, width, height);
        scene.getStylesheets().add(MainApp.class.getResource("/css/app.css").toExternalForm());
        return scene;
    }

    private void shutdownControllers() {
        if (controller != null) { controller.shutdown(); controller = null; }
        if (loginController != null) { loginController.shutdown(); loginController = null; }
    }

    @Override
    public void stop() {
        shutdownControllers();
        sessions.clear();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
