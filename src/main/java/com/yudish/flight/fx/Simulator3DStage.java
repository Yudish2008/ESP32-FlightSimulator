package com.yudish.flight.fx;

import com.yudish.flight.ai.GestureClass;
import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Dedicated Separate JavaFX 3D Flight Simulator Window.
 * Renders the hardware-accelerated 3D world, Glass Cockpit HUD, and live Unsafe Landing alerts
 * while staying synchronized with the separate DashboardStage and Java RMI server.
 */
public class Simulator3DStage {

    private final Stage stage = new Stage();
    private final FlightSessionState state;
    private final Runnable openDashboardCallback;

    private final FlightWorld3D world3D = new FlightWorld3D(1020, 680);
    private final CockpitHudOverlay hudOverlay = new CockpitHudOverlay();
    private final Set<KeyCode> pressedKeys = new HashSet<>();

    private Label unsafeAlertBanner;
    private Label eventBanner;
    private Button btnStart;
    private Button btnStop;
    private Button btnApproach;
    private Button btnCamera;
    private Button btnMute;

    private AnimationTimer animationTimer;
    private final ScheduledExecutorService bannerTimer = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "banner-timer");
        t.setDaemon(true);
        return t;
    });

    public Simulator3DStage(FlightSessionState state, Runnable openDashboardCallback) {
        this.state = state;
        this.openDashboardCallback = openDashboardCallback;
        state.setResetRingsCallback(world3D::resetRings);
        buildUI();
        startLoop();
    }

    public void show() {
        stage.show();
        stage.toFront();
    }

    public Stage getStage() {
        return stage;
    }

    public void shutdown() {
        if (animationTimer != null) animationTimer.stop();
        bannerTimer.shutdownNow();
    }

    private void buildUI() {
        BorderPane root = new BorderPane();
        root.setStyle("-fx-background-color: #000;");

        // Compact Top Flight Bar
        Label title = new Label("\u2708  3D FLIGHT VIEWPORT");
        title.setStyle("-fx-text-fill: #00c8ff; -fx-font-weight: bold; -fx-font-size: 13px;");

        Label espBadge = new Label();
        espBadge.textProperty().bind(state.espStatusText);
        espBadge.setStyle("-fx-text-fill: #cbd5e1; -fx-font-family: Consolas; -fx-font-size: 11px;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        btnStart = styledButton("Start Flight", "#059669");
        btnStart.setOnAction(e -> { state.startFlight("Yudish"); refocusViewport(); });

        btnStop = styledButton("Stop Flight", "#dc2626");
        btnStop.setDisable(true);
        btnStop.setOnAction(e -> { state.stopFlight(); refocusViewport(); });

        btnApproach = styledButton("Final Approach", "#0284c7");
        btnApproach.setDisable(true);
        btnApproach.setOnAction(e -> { state.alignFinalApproach(); refocusViewport(); });

        btnCamera = styledButton("Cam: Chase", "#1d4ed8");
        btnCamera.setOnAction(e -> {
            btnCamera.setText("Cam: " + world3D.cycleCameraMode().getLabel());
            refocusViewport();
        });

        btnMute = styledButton("Sound: ON", "#334155");
        btnMute.setOnAction(e -> {
            boolean muted = !FlightAudioFX.isMuted();
            FlightAudioFX.setMuted(muted);
            btnMute.setText(muted ? "Sound: OFF" : "Sound: ON");
            refocusViewport();
        });

        Button dashBtn = styledButton("Show Dashboard", "#0f172a");
        dashBtn.setOnAction(e -> openDashboardCallback.run());

        HBox topBar = new HBox(8, title, espBadge, spacer, btnStart, btnStop, btnApproach, btnCamera, btnMute, dashBtn);
        topBar.setAlignment(Pos.CENTER_LEFT);
        topBar.setPadding(new Insets(7, 12, 7, 12));
        topBar.setStyle("-fx-background-color: #09101f; -fx-border-color: rgba(0,200,255,0.28); -fx-border-width: 0 0 1 0;");

        // 3D SubScene + HUD Canvas Stack
        unsafeAlertBanner = new Label();
        unsafeAlertBanner.setVisible(false);
        unsafeAlertBanner.setMouseTransparent(true);
        unsafeAlertBanner.setStyle(
                "-fx-background-color: rgba(153,27,27,0.92); -fx-border-color: #f87171; -fx-border-width: 2;"
                + "-fx-text-fill: #fee2e2; -fx-font-family: Consolas; -fx-font-weight: bold; -fx-font-size: 13px;"
                + "-fx-padding: 8 16; -fx-background-radius: 8; -fx-border-radius: 8;"
        );
        StackPane.setAlignment(unsafeAlertBanner, Pos.BOTTOM_CENTER);
        StackPane.setMargin(unsafeAlertBanner, new Insets(0, 0, 44, 0));

        eventBanner = new Label();
        eventBanner.setVisible(false);
        eventBanner.setMouseTransparent(true);
        StackPane.setAlignment(eventBanner, Pos.CENTER);

        Label controlsHint = new Label("Keys: W/S Pitch | A/D Bank/Turn | Up/Down Speed | Space Level Wings | C Camera | R Final Approach | Or tilt ESP32!");
        controlsHint.setMouseTransparent(true);
        controlsHint.setStyle("-fx-background-color: rgba(7,11,20,0.75); -fx-text-fill: #cbd5e1; -fx-font-family: Consolas; -fx-font-size: 11px; -fx-padding: 5 10; -fx-background-radius: 6;");
        StackPane.setAlignment(controlsHint, Pos.BOTTOM_CENTER);
        StackPane.setMargin(controlsHint, new Insets(0, 0, 10, 0));

        StackPane viewport = new StackPane(world3D.getSubScene(), hudOverlay, unsafeAlertBanner, eventBanner, controlsHint);
        viewport.setMinSize(400, 320);
        world3D.getSubScene().widthProperty().bind(viewport.widthProperty());
        world3D.getSubScene().heightProperty().bind(viewport.heightProperty());
        hudOverlay.widthProperty().bind(viewport.widthProperty());
        hudOverlay.heightProperty().bind(viewport.heightProperty());
        viewport.setOnMouseClicked(e -> viewport.requestFocus());

        root.setTop(topBar);
        root.setCenter(viewport);

        Scene scene = new Scene(root, 1020, 740);
        scene.setOnKeyPressed(e -> {
            pressedKeys.add(e.getCode());
            if (e.getCode() == KeyCode.SPACE) {
                state.rollDeg = 0;
                state.pitchDeg = 0;
                state.activeGesture = GestureClass.NEUTRAL;
            } else if (e.getCode() == KeyCode.C) {
                btnCamera.setText("Cam: " + world3D.cycleCameraMode().getLabel());
            } else if (e.getCode() == KeyCode.R && state.flying.get()) {
                state.alignFinalApproach();
            }
        });
        scene.setOnKeyReleased(e -> pressedKeys.remove(e.getCode()));

        state.flying.addListener((obs, ov, isFly) -> {
            btnStart.setDisable(isFly);
            btnStop.setDisable(!isFly);
            btnApproach.setDisable(!isFly);
            if (!isFly) unsafeAlertBanner.setVisible(false);
        });

        state.addBannerListener(this::showBanner);

        stage.setTitle("JavaFX 3D Flight Simulator — Glass Cockpit & Landing Predictor");
        stage.setScene(scene);
        stage.setX(480);
        stage.setY(40);
    }

    private void startLoop() {
        animationTimer = new AnimationTimer() {
            private long lastNs = 0;

            @Override
            public void handle(long now) {
                if (lastNs == 0) {
                    lastNs = now;
                    return;
                }
                double dt = Math.min(0.05, (now - lastNs) / 1e9);
                lastNs = now;

                state.stepPhysics(dt, pressedKeys, world3D.getRings());

                boolean alert = state.flying.get() && state.latestAssessment != null && state.latestAssessment.isAlertActive();
                if (alert) {
                    unsafeAlertBanner.setText("\u26A0 " + state.latestAssessment.getAlertMessage());
                    unsafeAlertBanner.setVisible(true);
                } else {
                    unsafeAlertBanner.setVisible(false);
                }

                world3D.updateFrame(
                        dt,
                        state.acX, state.acAlt, state.acZ,
                        state.yawDeg, state.pitchDeg, state.rollDeg,
                        state.speed, alert
                );

                double groundY = TerrainHeightMap.heightAt(state.acX, state.acZ);
                double agl = Math.max(0.0, state.acAlt - groundY);
                double nextRingDist = -1;
                for (FlightWorld3D.CheckpointRing r : world3D.getRings()) {
                    if (!r.cleared) {
                        nextRingDist = Math.hypot(state.acX - r.x, Math.hypot(state.acAlt - r.altitude, state.acZ - r.z));
                        break;
                    }
                }

                hudOverlay.render(
                        state.speed, agl,
                        state.latestAssessment != null ? state.latestAssessment.getSinkRate() : 0.0,
                        state.yawDeg, state.pitchDeg, state.rollDeg,
                        state.levelsCompleted, state.distanceTraveled, nextRingDist,
                        state.activeGesture.getLabel(), world3D.getCameraMode().getLabel(),
                        state.flying.get(), state.latestAssessment
                );
            }
        };
        animationTimer.start();
    }

    private void showBanner(String text, String color) {
        eventBanner.setText(text);
        eventBanner.setStyle(
                "-fx-background-color: " + color + "; -fx-text-fill: #ffffff;"
                + "-fx-font-family: Consolas; -fx-font-weight: bold; -fx-font-size: 16px;"
                + "-fx-padding: 12 20; -fx-background-radius: 10;"
        );
        eventBanner.setVisible(true);
        bannerTimer.schedule(() -> Platform.runLater(() -> eventBanner.setVisible(false)), 1700, TimeUnit.MILLISECONDS);
    }

    private void refocusViewport() {
        world3D.getSubScene().getParent().requestFocus();
    }

    private Button styledButton(String text, String color) {
        Button b = new Button(text);
        b.setStyle("-fx-background-color: " + color + "; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 11px; -fx-background-radius: 6; -fx-padding: 6 10; -fx-cursor: hand;");
        return b;
    }
}
