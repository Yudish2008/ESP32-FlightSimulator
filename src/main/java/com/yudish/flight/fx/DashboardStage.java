package com.yudish.flight.fx;

import com.yudish.flight.ai.GestureClass;
import com.yudish.flight.model.FlightRecord;
import com.yudish.flight.model.LandingAssessment;
import javafx.animation.AnimationTimer;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.Slider;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Separate Dedicated JavaFX Aviation Control & Telemetry Dashboard Window.
 * Provides 4 views:
 *   1. Flight & Landing Overview (Live RMI Telemetry + Safe/Unsafe Angle Monitor)
 *   2. ESP32 Controller & Setup Guide (COM Port Connect, Live Serial Monitor, Pin Wiring & Controls)
 *   3. Edge AI Neural Network (Live 5-class Softmax Probabilities + Virtual Hand-Tilt Sliders)
 *   4. RMI Flight History & Crash Log (All persisted flight records)
 */
public class DashboardStage {

    private final Stage stage = new Stage();
    private final FlightSessionState state;
    private final Runnable openSimulatorCallback;

    private final StackPane contentArea = new StackPane();
    private Node overviewPane;
    private Node esp32Pane;
    private Node edgeAiPane;
    private Node historyPane;

    // Live overview labels
    private TextField pilotField;
    private Button btnStart;
    private Button btnStop;
    private Button btnApproach;
    private Button btnCrash;
    private Label landingBadge;
    private VBox landingBox;
    private Label landingOutcomeLabel;
    private Label landingAlertLabel;
    private Label pitchLiveLabel;
    private Label rollLiveLabel;
    private Label speedSinkLabel;
    private Label etaLabel;

    private Label sessionVal;
    private Label distanceVal;
    private Label levelsVal;
    private Label maxAltVal;
    private Label currAltVal;
    private Label safeCrashVal;
    private Label startTimeVal;
    private Label stopTimeVal;
    private Label durationVal;
    private Label statusVal;

    // ESP32 controls
    private ComboBox<String> portCombo;
    private Button btnConnectEsp;
    private Button btnDisconnectEsp;
    private Label espConnBadge;

    // Edge AI controls
    private Label aiPredictedLabel;
    private final Map<GestureClass, ProgressBar> aiProbBars = new EnumMap<>(GestureClass.class);
    private final Map<GestureClass, Label> aiProbLabels = new EnumMap<>(GestureClass.class);

    public DashboardStage(FlightSessionState state, Runnable openSimulatorCallback) {
        this.state = state;
        this.openSimulatorCallback = openSimulatorCallback;
        buildUI();
        bindStateListeners();
    }

    public void show() {
        stage.show();
        stage.toFront();
    }

    public Stage getStage() {
        return stage;
    }

    private void buildUI() {
        BorderPane root = new BorderPane();
        root.setStyle("-fx-background-color: #070b14;");

        root.setTop(buildTopHeader());
        root.setLeft(buildNavRail());

        overviewPane = buildOverviewPane();
        esp32Pane = buildEsp32Pane();
        edgeAiPane = buildEdgeAiPane();
        historyPane = buildHistoryPane();

        contentArea.getChildren().add(overviewPane);
        root.setCenter(contentArea);

        Scene scene = new Scene(root, 980, 740);
        stage.setTitle("JavaFX Flight Control Dashboard - RMI + ESP32 Tilt Controller");
        stage.setScene(scene);
        stage.setX(24);
        stage.setY(40);
    }

    private HBox buildTopHeader() {
        Label title = new Label("\u2708  AVIATION CONTROL DASHBOARD");
        title.setStyle("-fx-text-fill: #00c8ff; -fx-font-size: 15px; -fx-font-weight: bold;");

        Label sub = new Label("Separate RMI Telemetry, Landing Safety & ESP32 Hardware Console");
        sub.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px;");
        VBox brand = new VBox(2, title, sub);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Label rmiPill = new Label();
        rmiPill.textProperty().bind(state.rmiStatusText);
        rmiPill.setStyle(pillStyle("#22c55e", "rgba(34,197,94,0.14)"));

        espConnBadge = new Label();
        espConnBadge.textProperty().bind(state.espStatusText);
        espConnBadge.setStyle(pillStyle("#ef4444", "rgba(239,68,68,0.14)"));
        state.espConnected.addListener((obs, oldV, isConn) -> espConnBadge.setStyle(
                isConn ? pillStyle("#22c55e", "rgba(34,197,94,0.14)")
                       : pillStyle("#ef4444", "rgba(239,68,68,0.14)")
        ));

        Button open3DBtn = styledButton("Open 3D Simulator Window", "#0284c7");
        open3DBtn.setOnAction(e -> openSimulatorCallback.run());

        HBox bar = new HBox(10, brand, spacer, rmiPill, espConnBadge, open3DBtn);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(10, 16, 10, 16));
        bar.setStyle("-fx-background-color: #0a1120; -fx-border-color: rgba(0,200,255,0.28); -fx-border-width: 0 0 1 0;");
        return bar;
    }

    private VBox buildNavRail() {
        Button navOverview = navButton("Flight & Landing", true);
        Button navEsp32 = navButton("ESP32 & Wiring", false);
        Button navEdgeAi = navButton("Tilt Gestures", false);
        Button navHistory = navButton("RMI Flight Logs", false);

        List<Button> navButtons = List.of(navOverview, navEsp32, navEdgeAi, navHistory);

        navOverview.setOnAction(e -> switchTab(overviewPane, navOverview, navButtons));
        navEsp32.setOnAction(e -> switchTab(esp32Pane, navEsp32, navButtons));
        navEdgeAi.setOnAction(e -> switchTab(edgeAiPane, navEdgeAi, navButtons));
        navHistory.setOnAction(e -> {
            state.refreshAllRecordsAsync();
            switchTab(historyPane, navHistory, navButtons);
        });

        Label tip = new Label("Tip: Keep this Dashboard beside the 3D Simulator window to monitor RMI & ESP32 live.");
        tip.setWrapText(true);
        tip.setStyle("-fx-text-fill: #64748b; -fx-font-size: 10.5px;");

        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);

        VBox rail = new VBox(8, navOverview, navEsp32, navEdgeAi, navHistory, spacer, tip);
        rail.setPadding(new Insets(14, 10, 14, 10));
        rail.setPrefWidth(178);
        rail.setStyle("-fx-background-color: #09101f; -fx-border-color: rgba(0,200,255,0.22); -fx-border-width: 0 1 0 0;");
        return rail;
    }

    private void switchTab(Node target, Button activeBtn, List<Button> allBtns) {
        contentArea.getChildren().setAll(target);
        for (Button b : allBtns) {
            b.setStyle(navBtnStyle(b == activeBtn));
        }
    }

    // ── Tab 1: Flight & Landing Overview ──────────────────────────────────
    private Node buildOverviewPane() {
        pilotField = new TextField("Yudish");
        pilotField.setPrefWidth(130);
        pilotField.setStyle("-fx-background-color: #0f172a; -fx-text-fill: #f8fafc; -fx-border-color: rgba(0,200,255,0.4); -fx-border-radius: 6; -fx-background-radius: 6; -fx-padding: 6 10;");

        btnStart = styledButton("Start Flight", "#059669");
        btnStart.setOnAction(e -> state.startFlight(pilotField.getText()));

        btnStop = styledButton("Stop Flight", "#dc2626");
        btnStop.setDisable(true);
        btnStop.setOnAction(e -> state.stopFlight());

        btnApproach = styledButton("Align Final Approach", "#0284c7");
        btnApproach.setDisable(true);
        btnApproach.setOnAction(e -> state.alignFinalApproach());

        btnCrash = styledButton("Simulate Crash", "#d97706");
        btnCrash.setDisable(true);
        btnCrash.setOnAction(e -> state.triggerCrash("Dashboard Crash Test"));

        HBox controlsRow = new HBox(10, new Label("Pilot:"), pilotField, btnStart, btnStop, btnApproach, btnCrash);
        controlsRow.setAlignment(Pos.CENTER_LEFT);
        ((Label) controlsRow.getChildren().get(0)).setStyle("-fx-text-fill: #94a3b8;");

        // Landing Prediction Card
        landingBadge = new Label("SAFE");
        landingBadge.setStyle(pillStyle("#22c55e", "rgba(34,197,94,0.14)"));
        HBox landingHdr = new HBox(sectionTitle("LANDING PREDICTION & SAFE ANGLE MONITOR"), new Region(), landingBadge);
        HBox.setHgrow(landingHdr.getChildren().get(1), Priority.ALWAYS);
        landingHdr.setAlignment(Pos.CENTER_LEFT);

        landingOutcomeLabel = new Label("SAFE FLIGHT ATTITUDE");
        landingOutcomeLabel.setStyle("-fx-text-fill: #ffffff; -fx-font-weight: bold; -fx-font-size: 13px;");
        landingAlertLabel = new Label("All angles & speed within safe landing envelope.");
        landingAlertLabel.setWrapText(true);
        landingAlertLabel.setStyle("-fx-text-fill: #cbd5e1; -fx-font-size: 12px;");

        landingBox = new VBox(4, landingOutcomeLabel, landingAlertLabel);
        landingBox.setPadding(new Insets(10));
        landingBox.setStyle("-fx-background-color: rgba(15,23,42,0.92); -fx-border-color: #22c55e; -fx-border-width: 0 0 0 4; -fx-background-radius: 6;");

        pitchLiveLabel = monoValue("0.0\u00B0 (Safe: -3.0\u00B0 to +10.0\u00B0)");
        rollLiveLabel = monoValue("0.0\u00B0 (Safe: -8.0\u00B0 to +8.0\u00B0)");
        speedSinkLabel = monoValue("0.0 m/s | Sink 0.0 m/s");
        etaLabel = monoValue("Level / Climbing");

        VBox landingCard = card(
                landingHdr,
                landingBox,
                kvRow("Pitch Angle", pitchLiveLabel),
                kvRow("Roll (Bank) Angle", rollLiveLabel),
                kvRow("Speed / Sink Rate", speedSinkLabel),
                kvRow("Predicted Touchdown ETA", etaLabel)
        );

        // Live RMI Metrics Grid
        sessionVal = bigVal("#00c8ff", "#--");
        distanceVal = bigVal("#00c8ff", "0.0 m");
        levelsVal = bigVal("#22c55e", "0");
        maxAltVal = bigVal("#00c8ff", "0.0 m");
        currAltVal = bigVal("#f8fafc", "0.0 m");
        safeCrashVal = bigVal("#f8fafc", "0 / 0");

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);
        grid.add(metricBox("RMI SESSION", sessionVal), 0, 0);
        grid.add(metricBox("DISTANCE TRAVELED", distanceVal), 1, 0);
        grid.add(metricBox("LEVELS COMPLETED", levelsVal), 2, 0);
        grid.add(metricBox("MAX HEIGHT TRAVELED", maxAltVal), 0, 1);
        grid.add(metricBox("CURRENT HEIGHT (AGL)", currAltVal), 1, 1);
        grid.add(metricBox("SAFE LANDINGS / CRASHES", safeCrashVal), 2, 1);

        startTimeVal = monoValue("-");
        stopTimeVal = monoValue("-");
        durationVal = monoValue("0 s");
        statusVal = monoValue("STANDBY");

        VBox rmiCard = card(
                sectionTitle("LIVE JAVA RMI TELEMETRY"),
                grid,
                new Separator(),
                kvRow("Start Time (RMI)", startTimeVal),
                kvRow("Stop Time (RMI)", stopTimeVal),
                kvRow("Flight Duration", durationVal),
                kvRow("Flight Status", statusVal)
        );

        VBox container = new VBox(12, card(sectionTitle("FLIGHT SESSION CONTROLS"), controlsRow), landingCard, rmiCard);
        container.setPadding(new Insets(14));
        return wrapScroll(container);
    }

    // ── Tab 2: ESP32 Controller & Setup Guide ─────────────────────────────
    private Node buildEsp32Pane() {
        portCombo = new ComboBox<>();
        portCombo.setPromptText("Select COM Port");
        portCombo.setPrefWidth(140);

        Button scanBtn = styledButton("Scan Ports", "#1e3a5f");
        scanBtn.setOnAction(e -> refreshComPorts());

        btnConnectEsp = styledButton("Connect ESP32", "#059669");
        btnConnectEsp.setOnAction(e -> {
            String port = portCombo.getValue();
            if (port != null && !port.isBlank()) {
                state.connectEsp32(port);
            }
        });

        btnDisconnectEsp = styledButton("Disconnect", "#dc2626");
        btnDisconnectEsp.setDisable(true);
        btnDisconnectEsp.setOnAction(e -> state.disconnectEsp32());

        state.espConnected.addListener((obs, ov, conn) -> {
            btnConnectEsp.setDisable(conn);
            btnDisconnectEsp.setDisable(!conn);
        });

        HBox connRow = new HBox(10, new Label("USB Port (115200 baud):"), portCombo, scanBtn, btnConnectEsp, btnDisconnectEsp);
        connRow.setAlignment(Pos.CENTER_LEFT);
        ((Label) connRow.getChildren().get(0)).setStyle("-fx-text-fill: #94a3b8;");

        // Quick hardware packet simulator buttons for testing without ESP32 plugged in
        Button simLeft = styledButton("Sim ESP32: TILT_LEFT", "#132038");
        simLeft.setOnAction(e -> state.simulateEsp32Packet("GESTURE:TILT_LEFT,CONF:96.4"));
        Button simBack = styledButton("Sim ESP32: TILT_BACK", "#132038");
        simBack.setOnAction(e -> state.simulateEsp32Packet("GESTURE:TILT_BACK,CONF:95.2"));
        Button simImu = styledButton("Sim Raw IMU Packet", "#132038");
        simImu.setOnAction(e -> state.simulateEsp32Packet("IMU:0.55,0.01,0.82,1.2,24.0,0.4"));
        Button simBtn1 = styledButton("Sim Button 1 (Speed +)", "#132038");
        simBtn1.setOnAction(e -> state.simulateEsp32Packet("CMD:SPEED_UP"));

        HBox simRow = new HBox(8, simLeft, simBack, simImu, simBtn1);

        ListView<String> serialConsole = new ListView<>(state.serialLogLines);
        serialConsole.setPrefHeight(135);
        serialConsole.setStyle("-fx-control-inner-background: #050a14; -fx-text-fill: #38bdf8; -fx-font-family: Consolas; -fx-font-size: 11px;");

        VBox connCard = card(
                sectionTitle("ESP32 HARDWARE CONNECTION (USB SERIAL)"),
                connRow,
                simRow,
                serialConsole
        );

        // Step-by-step How to Control Using ESP32 Guide
        VBox wiringRows = new VBox(4);
        for (String line : state.getEsp32Bridge().getWiringGuideLines()) {
            Label l = new Label("  • " + line);
            l.setStyle("-fx-text-fill: #e2e8f0; -fx-font-family: Consolas; -fx-font-size: 12px;");
            wiringRows.getChildren().add(l);
        }

        Label stepsLbl = new Label(
                "How to Control the Simulator with ESP32 + MPU6050:\n"
                + "1. Wire MPU6050 (I2C) and 3 push buttons to your ESP32-WROOM-32 DevKit V1 as shown above.\n"
                + "2. Open 'esp32/GestureController/GestureController.ino' in Arduino IDE (uses built-in Wire.h, no extra files needed).\n"
                + "3. Select Board: 'ESP32 Dev Module' and Port, then click Upload.\n"
                + "4. Close Arduino Serial Monitor so the port is free, click 'Scan Ports' above, select your COM port, and click 'Connect ESP32'.\n"
                + "5. Tilt your hand to fly (+/-12 deg threshold): Left/Right = Bank & Turn | Forward = Dive | Back = Climb | Flat = Neutral | Buttons = Speed+/Speed-/Reset."
        );
        stepsLbl.setWrapText(true);
        stepsLbl.setStyle("-fx-text-fill: #cbd5e1; -fx-font-size: 12px; -fx-line-spacing: 3;");

        VBox guideCard = card(
                sectionTitle("CIRCUIT WIRING & ESP32 CONTROL GUIDE"),
                wiringRows,
                new Separator(),
                stepsLbl
        );

        refreshComPorts();
        VBox container = new VBox(12, connCard, guideCard);
        container.setPadding(new Insets(14));
        return wrapScroll(container);
    }

    // ── Tab 3: MPU6050 Tilt Gesture Thresholds ────────────────────────────
    private Node buildEdgeAiPane() {
        aiPredictedLabel = new Label("NEUTRAL (100.0%)");
        aiPredictedLabel.setStyle("-fx-text-fill: #00c8ff; -fx-font-family: Consolas; -fx-font-size: 14px; -fx-font-weight: bold;");
        HBox hdr = new HBox(sectionTitle("MPU6050 TILT GESTURE THRESHOLDS (+/-12 DEG DEADBAND)"), new Region(), aiPredictedLabel);
        HBox.setHgrow(hdr.getChildren().get(1), Priority.ALWAYS);

        Slider pitchSlider = new Slider(-45, 45, 0);
        pitchSlider.setShowTickLabels(true);
        Slider rollSlider = new Slider(-45, 45, 0);
        rollSlider.setShowTickLabels(true);
        Runnable onTilt = () -> state.runHandTiltSliders(pitchSlider.getValue(), rollSlider.getValue());
        pitchSlider.valueProperty().addListener((o, ov, nv) -> onTilt.run());
        rollSlider.valueProperty().addListener((o, ov, nv) -> onTilt.run());

        HBox quickGestures = new HBox(8);
        for (GestureClass gc : GestureClass.values()) {
            Button b = styledButton(gc.getLabel(), "#132038");
            b.setOnAction(e -> state.applyGestureSample(gc));
            quickGestures.getChildren().add(b);
        }

        VBox probsBox = new VBox(8);
        for (GestureClass gc : GestureClass.values()) {
            ProgressBar pb = new ProgressBar(gc == GestureClass.NEUTRAL ? 1.0 : 0.0);
            pb.setPrefWidth(380);
            pb.setStyle("-fx-accent: #00c8ff;");
            Label pctLbl = monoValue(gc == GestureClass.NEUTRAL ? "100.0%" : "0.0%");
            pctLbl.setPrefWidth(65);
            Label nameLbl = monoValue(String.format("%-13s (%s)", gc.getLabel(), gc.getFlightAction()));
            nameLbl.setPrefWidth(260);
            aiProbBars.put(gc, pb);
            aiProbLabels.put(gc, pctLbl);
            HBox row = new HBox(10, nameLbl, pb, pctLbl);
            row.setAlignment(Pos.CENTER_LEFT);
            probsBox.getChildren().add(row);
        }

        VBox aiCard = card(
                hdr,
                quickGestures,
                kvRow("Simulated MPU6050 Hand Pitch (deg)", pitchSlider),
                kvRow("Simulated MPU6050 Hand Roll (deg)", rollSlider),
                new Separator(),
                probsBox
        );

        VBox container = new VBox(12, aiCard);
        container.setPadding(new Insets(14));
        return wrapScroll(container);
    }

    // ── Tab 4: RMI Flight History & Crash Log ─────────────────────────────
    @SuppressWarnings("unchecked")
    private Node buildHistoryPane() {
        Button refreshBtn = styledButton("Refresh via Java RMI", "#0284c7");
        refreshBtn.setOnAction(e -> state.refreshAllRecordsAsync());
        HBox hdr = new HBox(sectionTitle("ALL FLIGHT SESSIONS (FROM JAVA RMI SERVER)"), new Region(), refreshBtn);
        HBox.setHgrow(hdr.getChildren().get(1), Priority.ALWAYS);

        TableView<FlightRecord> table = new TableView<>(state.historyRecords);
        table.setPrefHeight(330);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        table.setStyle("-fx-background-color: #090f1d; -fx-control-inner-background: #0b1324;");

        table.getColumns().addAll(
                col("Session", r -> "#" + r.getSessionId()),
                col("Pilot", FlightRecord::getPilotName),
                col("Status", FlightRecord::getStatus),
                col("Start Time", FlightRecord::getStartTime),
                col("Stop Time", FlightRecord::getStopTime),
                col("Distance", r -> String.format(Locale.US, "%.1f m", r.getDistanceTraveled())),
                col("Levels", r -> String.valueOf(r.getLevelsCompleted())),
                col("Max Height", r -> String.format(Locale.US, "%.1f m", r.getMaxAltitude())),
                col("Safe Landings", r -> String.valueOf(r.getSafeLandingsCount())),
                col("Crashes", r -> String.valueOf(r.getCrashCount())),
                col("Landing Safety", r -> r.getLandingAssessment() != null ? r.getLandingAssessment().getStatus() : "SAFE")
        );

        ListView<String> crashList = new ListView<>(state.eventLogItems);
        crashList.setPrefHeight(160);
        crashList.setStyle("-fx-control-inner-background: #050a14; -fx-text-fill: #fca5a5; -fx-font-family: Consolas; -fx-font-size: 11px;");

        VBox container = new VBox(12, card(hdr, table), card(sectionTitle("ACTIVE SESSION CRASH & LANDING EVENTS"), crashList));
        container.setPadding(new Insets(14));
        return wrapScroll(container);
    }

    private void bindStateListeners() {
        state.flying.addListener((obs, ov, isFly) -> {
            btnStart.setDisable(isFly);
            btnStop.setDisable(!isFly);
            btnApproach.setDisable(!isFly);
            btnCrash.setDisable(!isFly);
        });

        state.addRecordListener(this::updateRmiLabels);
        state.addAiProbListener(probs -> {
            aiPredictedLabel.setText(String.format(Locale.US, "%s (%.1f%%)",
                    state.activeGesture.getLabel(), state.activeConfidence));
            for (GestureClass gc : GestureClass.values()) {
                double pct = probs[gc.getIndex()];
                aiProbBars.get(gc).setProgress(pct / 100.0);
                aiProbLabels.get(gc).setText(String.format(Locale.US, "%.1f%%", pct));
            }
        });

        // Smooth UI refresh of live pitch/roll/landing prediction at ~15 Hz
        AnimationTimer uiRefresh = new AnimationTimer() {
            private long lastNs = 0;

            @Override
            public void handle(long now) {
                if (now - lastNs < 66_000_000L) return;
                lastNs = now;
                updateLandingLabels(state.latestAssessment);
            }
        };
        uiRefresh.start();
    }

    private void updateRmiLabels(FlightRecord rec) {
        sessionVal.setText("#" + rec.getSessionId());
        distanceVal.setText(String.format(Locale.US, "%.1f m", rec.getDistanceTraveled()));
        levelsVal.setText(String.valueOf(rec.getLevelsCompleted()));
        maxAltVal.setText(String.format(Locale.US, "%.1f m", rec.getMaxAltitude()));
        double agl = Math.max(0, state.acAlt - TerrainHeightMap.heightAt(state.acX, state.acZ));
        currAltVal.setText(String.format(Locale.US, "%.1f m", agl));
        safeCrashVal.setText(rec.getSafeLandingsCount() + " / " + rec.getCrashCount());
        startTimeVal.setText(rec.getStartTime());
        stopTimeVal.setText(rec.getStopTime());
        durationVal.setText(rec.getDurationSeconds() + " s");
        statusVal.setText(rec.getStatus());
    }

    private void updateLandingLabels(LandingAssessment a) {
        if (a == null) return;
        String st = a.getStatus();
        landingBadge.setText(st);
        if ("UNSAFE".equals(st)) {
            landingBadge.setStyle(pillStyle("#ef4444", "rgba(239,68,68,0.16)"));
            landingBox.setStyle("-fx-background-color: rgba(127,29,29,0.28); -fx-border-color: #ef4444; -fx-border-width: 0 0 0 4; -fx-background-radius: 6;");
        } else if ("CAUTION".equals(st)) {
            landingBadge.setStyle(pillStyle("#f59e0b", "rgba(245,158,11,0.16)"));
            landingBox.setStyle("-fx-background-color: rgba(120,53,15,0.24); -fx-border-color: #f59e0b; -fx-border-width: 0 0 0 4; -fx-background-radius: 6;");
        } else {
            landingBadge.setStyle(pillStyle("#22c55e", "rgba(34,197,94,0.14)"));
            landingBox.setStyle("-fx-background-color: rgba(15,23,42,0.92); -fx-border-color: #22c55e; -fx-border-width: 0 0 0 4; -fx-background-radius: 6;");
        }

        landingOutcomeLabel.setText(a.getPredictedOutcome());
        landingAlertLabel.setText(a.getAlertMessage());
        pitchLiveLabel.setText(String.format(Locale.US, "%+.1f\u00B0 (Safe: -3.0\u00B0 to +10.0\u00B0)", a.getPitchDeg()));
        rollLiveLabel.setText(String.format(Locale.US, "%+.1f\u00B0 (Safe: -8.0\u00B0 to +8.0\u00B0)", a.getRollDeg()));
        speedSinkLabel.setText(String.format(Locale.US, "%.1f m/s | Sink %.1f m/s (Safe <= 6.0)", a.getSpeed(), a.getSinkRate()));
        etaLabel.setText(a.getTimeToTouchdownSec() > 0 ? String.format(Locale.US, "%.1f sec", a.getTimeToTouchdownSec()) : "Level / Climbing");
    }

    private void refreshComPorts() {
        List<String> ports = state.getEsp32Bridge().scanPorts();
        portCombo.getItems().setAll(ports);
        if (!ports.isEmpty()) {
            portCombo.getSelectionModel().selectFirst();
        }
    }

    private ScrollPane wrapScroll(Node content) {
        ScrollPane sp = new ScrollPane(content);
        sp.setFitToWidth(true);
        sp.setStyle("-fx-background: #070b14; -fx-background-color: #070b14;");
        return sp;
    }

    private TableColumn<FlightRecord, String> col(String title, java.util.function.Function<FlightRecord, String> mapper) {
        TableColumn<FlightRecord, String> c = new TableColumn<>(title);
        c.setCellValueFactory(cell -> new SimpleStringProperty(mapper.apply(cell.getValue())));
        return c;
    }

    private Button navButton(String text, boolean active) {
        Button b = new Button(text);
        b.setMaxWidth(Double.MAX_VALUE);
        b.setAlignment(Pos.CENTER_LEFT);
        b.setStyle(navBtnStyle(active));
        return b;
    }

    private String navBtnStyle(boolean active) {
        return active
                ? "-fx-background-color: #0284c7; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 12px; -fx-padding: 9 12; -fx-background-radius: 6; -fx-cursor: hand;"
                : "-fx-background-color: #111c33; -fx-text-fill: #cbd5e1; -fx-font-size: 12px; -fx-padding: 9 12; -fx-background-radius: 6; -fx-cursor: hand;";
    }

    private Button styledButton(String text, String color) {
        Button b = new Button(text);
        b.setStyle("-fx-background-color: " + color + "; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 11px; -fx-background-radius: 6; -fx-padding: 7 12; -fx-cursor: hand;");
        return b;
    }

    private String pillStyle(String fg, String bg) {
        return "-fx-text-fill: " + fg + "; -fx-background-color: " + bg
                + "; -fx-border-color: " + fg + "; -fx-border-radius: 999; -fx-background-radius: 999;"
                + "-fx-padding: 3 9; -fx-font-size: 10px; -fx-font-weight: bold;";
    }

    private Label sectionTitle(String text) {
        Label l = new Label(text);
        l.setStyle("-fx-text-fill: #00c8ff; -fx-font-size: 11.5px; -fx-font-weight: bold;");
        return l;
    }

    private VBox card(Node... children) {
        VBox box = new VBox(8, children);
        box.setPadding(new Insets(12));
        box.setStyle("-fx-background-color: rgba(15,23,42,0.88); -fx-border-color: rgba(0,200,255,0.28); -fx-border-radius: 8; -fx-background-radius: 8;");
        return box;
    }

    private VBox metricBox(String label, Label val) {
        Label l = new Label(label);
        l.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 10px;");
        VBox box = new VBox(3, l, val);
        box.setPadding(new Insets(8, 10, 8, 10));
        box.setPrefWidth(220);
        box.setStyle("-fx-background-color: #091020; -fx-border-color: rgba(148,163,184,0.18); -fx-border-radius: 6; -fx-background-radius: 6;");
        return box;
    }

    private Label bigVal(String color, String text) {
        Label l = new Label(text);
        l.setStyle("-fx-text-fill: " + color + "; -fx-font-family: Consolas; -fx-font-size: 16px; -fx-font-weight: bold;");
        return l;
    }

    private Label monoValue(String text) {
        Label l = new Label(text);
        l.setStyle("-fx-text-fill: #f8fafc; -fx-font-family: Consolas; -fx-font-size: 11.5px;");
        return l;
    }

    private HBox kvRow(String key, Node rightNode) {
        Label k = new Label(key);
        k.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11.5px;");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        HBox row = new HBox(8, k, sp, rightNode);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }
}
