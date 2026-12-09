package com.yudish.flight.fx;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.stage.Stage;

/**
 * 100% Pure Java + JavaFX Application Launcher.
 * Opens two synchronized windows:
 *   1) DashboardStage (Separate Aviation Control, RMI Telemetry, ESP32 Setup & Tilt Monitor)
 *   2) Simulator3DStage (Dedicated Hardware-Accelerated 3D Flight Simulator & Glass Cockpit HUD)
 */
public class FlightSimulatorFXApp extends Application {

    private FlightSessionState sharedState;
    private DashboardStage dashboardStage;
    private Simulator3DStage simulatorStage;

    @Override
    public void start(Stage primaryStage) throws Exception {
        Platform.setImplicitExit(false);

        sharedState = new FlightSessionState();

        simulatorStage = new Simulator3DStage(sharedState, () -> dashboardStage.show());
        dashboardStage = new DashboardStage(sharedState, () -> simulatorStage.show());

        // Shut down cleanly when both windows are closed
        simulatorStage.getStage().setOnCloseRequest(e -> checkExit());
        dashboardStage.getStage().setOnCloseRequest(e -> checkExit());

        dashboardStage.show();
        simulatorStage.show();
    }

    private void checkExit() {
        boolean simShowing = simulatorStage.getStage().isShowing();
        boolean dashShowing = dashboardStage.getStage().isShowing();
        // If one window is closing while the other is hidden, exit cleanly
        Platform.runLater(() -> {
            if (!simulatorStage.getStage().isShowing() && !dashboardStage.getStage().isShowing()) {
                stop();
                Platform.exit();
                System.exit(0);
            }
        });
        if (!simShowing && !dashShowing) {
            stop();
            Platform.exit();
        }
    }

    @Override
    public void stop() {
        if (simulatorStage != null) simulatorStage.shutdown();
        if (sharedState != null) sharedState.shutdown();
    }
}
