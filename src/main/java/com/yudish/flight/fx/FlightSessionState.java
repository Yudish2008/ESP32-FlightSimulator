package com.yudish.flight.fx;

import com.yudish.flight.ai.ESP32SerialBridge;
import com.yudish.flight.ai.GestureClass;
import com.yudish.flight.ai.LandingPredictor;
import com.yudish.flight.ai.ThresholdGestureDetector;
import com.yudish.flight.model.CrashEvent;
import com.yudish.flight.model.FlightRecord;
import com.yudish.flight.model.GesturePrediction;
import com.yudish.flight.model.LandingAssessment;
import com.yudish.flight.rmi.FlightRMIServer;
import com.yudish.flight.rmi.FlightService;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.input.KeyCode;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Shared state and RMI / Threshold Gesture / ESP32 controller synchronizing the
 * separate DashboardStage and Simulator3DStage windows in real time.
 */
public class FlightSessionState {

    private final FlightService rmiStub;
    private final String rmiPingMessage;
    private final ThresholdGestureDetector gestureDetector = new ThresholdGestureDetector();
    private final ESP32SerialBridge esp32Bridge;

    private final ExecutorService rmiExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "rmi-state-worker");
        t.setDaemon(true);
        return t;
    });

    // Live flight physics
    public double acX = 0;
    public double acAlt = 45;
    public double acZ = 0;
    public double yawDeg = 0;
    public double pitchDeg = 0;
    public double rollDeg = 0;
    public double speed = 0;
    public double targetSpeed = 70;
    public double distanceTraveled = 0;
    public int levelsCompleted = 0;
    public long activeSessionId = -1;
    public double touchdownCooldown = 0;
    private long lastRmiSyncMs = 0;

    // Observable status properties shared across both windows
    public final BooleanProperty flying = new SimpleBooleanProperty(false);
    public final BooleanProperty espConnected = new SimpleBooleanProperty(false);
    public final StringProperty espStatusText = new SimpleStringProperty("ESP32: DISCONNECTED");
    public final StringProperty rmiStatusText = new SimpleStringProperty("RMI :1099 CONNECTED");

    public GestureClass activeGesture = GestureClass.NEUTRAL;
    public double activeConfidence = 100.0;
    public String gestureSource = ThresholdGestureDetector.SOURCE_NAME;
    public double[] latestProbabilities = new double[]{100, 0, 0, 0, 0};

    public LandingAssessment latestAssessment = LandingPredictor.assess(45, 0, 0, 0);
    public FlightRecord latestRecord;

    public final ObservableList<FlightRecord> historyRecords = FXCollections.observableArrayList();
    public final ObservableList<String> eventLogItems = FXCollections.observableArrayList();
    public final ObservableList<String> serialLogLines = FXCollections.observableArrayList();

    private final List<Consumer<FlightRecord>> recordListeners = new CopyOnWriteArrayList<>();
    private final List<Consumer<double[]>> aiProbListeners = new CopyOnWriteArrayList<>();
    private final List<BiConsumer<String, String>> bannerListeners = new CopyOnWriteArrayList<>();
    private Runnable resetRingsCallback;

    public FlightSessionState() throws Exception {
        FlightRMIServer.startServer(FlightService.DEFAULT_PORT);
        Registry registry = LocateRegistry.getRegistry("localhost", FlightService.DEFAULT_PORT);
        this.rmiStub = (FlightService) registry.lookup(FlightService.BINDING_NAME);
        this.rmiPingMessage = rmiStub.ping();

        this.esp32Bridge = new ESP32SerialBridge(gestureDetector);

        refreshAllRecordsAsync();
    }

    public String getRmiPingMessage() {
        return rmiPingMessage;
    }

    public ThresholdGestureDetector getGestureDetector() {
        return gestureDetector;
    }

    public ESP32SerialBridge getEsp32Bridge() {
        return esp32Bridge;
    }

    public void setResetRingsCallback(Runnable callback) {
        this.resetRingsCallback = callback;
    }

    public void addRecordListener(Consumer<FlightRecord> listener) {
        recordListeners.add(listener);
    }

    public void addAiProbListener(Consumer<double[]> listener) {
        aiProbListeners.add(listener);
    }

    public void addBannerListener(BiConsumer<String, String> listener) {
        bannerListeners.add(listener);
    }

    public void startFlight(String pilotName) {
        String cleanPilot = (pilotName == null || pilotName.isBlank()) ? "Yudish" : pilotName.trim();
        rmiExecutor.submit(() -> {
            try {
                FlightRecord rec = rmiStub.startFlight(cleanPilot);
                Platform.runLater(() -> {
                    activeSessionId = rec.getSessionId();
                    flying.set(true);
                    acX = 0; acAlt = 45; acZ = 0;
                    yawDeg = 0; pitchDeg = 2.0; rollDeg = 0;
                    speed = 62; targetSpeed = 72;
                    distanceTraveled = 0;
                    levelsCompleted = 0;
                    activeGesture = GestureClass.NEUTRAL;
                    if (resetRingsCallback != null) resetRingsCallback.run();
                    eventLogItems.clear();
                    notifyRecordListeners(rec);
                    refreshAllRecordsAsync();
                });
            } catch (Exception ex) {
                rmiStatusText.set("RMI ERROR");
            }
        });
    }

    public void stopFlight() {
        if (activeSessionId <= 0) return;
        long sid = activeSessionId;
        rmiExecutor.submit(() -> {
            try {
                FlightRecord rec = rmiStub.stopFlight(sid, "COMPLETED");
                Platform.runLater(() -> {
                    flying.set(false);
                    speed = 0;
                    notifyRecordListeners(rec);
                    refreshAllRecordsAsync();
                });
            } catch (Exception ex) {
                ex.printStackTrace();
            }
        });
    }

    public void alignFinalApproach() {
        if (!flying.get()) return;
        acX = 0;
        acAlt = 28;
        acZ = -10;
        yawDeg = 0;
        pitchDeg = -1.6;
        rollDeg = 0;
        speed = 56;
        targetSpeed = 56;
        activeGesture = GestureClass.NEUTRAL;
        notifyBanners("FINAL APPROACH ALIGNED - HOLD PITCH -3\u00B0..+10\u00B0 & ROLL +/-8\u00B0", "#0284c7");
    }

    public void resetAircraftPosition() {
        acX = 0;
        acAlt = 48;
        acZ = 0;
        yawDeg = 0;
        pitchDeg = 2.0;
        rollDeg = 0;
        speed = 62;
        activeGesture = GestureClass.NEUTRAL;
        notifyBanners("AIRCRAFT RESET TO RUNWAY PATTERN", "#0284c7");
    }

    public void triggerCrash(String reason) {
        if (activeSessionId <= 0 || !flying.get()) return;
        touchdownCooldown = 2.8;
        FlightAudioFX.playCrashImpact();
        double alt = acAlt;
        double dist = distanceTraveled;
        long sid = activeSessionId;

        notifyBanners("UNSAFE IMPACT - CRASH RECORDED VIA RMI", "#dc2626");

        acAlt = TerrainHeightMap.heightAt(acX, acZ) + 60.0;
        pitchDeg = 2.5;
        rollDeg = 0;
        speed = 60;

        rmiExecutor.submit(() -> {
            try {
                FlightRecord rec = rmiStub.recordCrash(sid, alt, dist, reason);
                Platform.runLater(() -> {
                    notifyRecordListeners(rec);
                    refreshAllRecordsAsync();
                });
            } catch (Exception ex) {
                ex.printStackTrace();
            }
        });
    }

    public void recordSafeLanding(double pDeg, double rDeg, double sp, double dist) {
        touchdownCooldown = 2.8;
        FlightAudioFX.playSafeLanding();
        long sid = activeSessionId;

        notifyBanners(String.format(Locale.US, "SAFE LANDING RECORDED VIA RMI! (Pitch %.1f\u00B0, Roll %.1f\u00B0)", pDeg, rDeg), "#059669");

        acAlt = 42;
        pitchDeg = 2.0;
        rollDeg = 0;
        speed = 62;

        rmiExecutor.submit(() -> {
            try {
                FlightRecord rec = rmiStub.recordSafeLanding(sid, pDeg, rDeg, sp, dist);
                Platform.runLater(() -> {
                    eventLogItems.add(0, String.format(Locale.US, "[SAFE LANDING] Pitch=%.1f\u00B0 Roll=%.1f\u00B0 Dist=%.0fm", pDeg, rDeg, dist));
                    notifyRecordListeners(rec);
                    refreshAllRecordsAsync();
                });
            } catch (Exception ex) {
                ex.printStackTrace();
            }
        });
    }

    public void stepPhysics(double dt, Set<KeyCode> pressedKeys, List<FlightWorld3D.CheckpointRing> rings) {
        if (touchdownCooldown > 0) {
            touchdownCooldown = Math.max(0, touchdownCooldown - dt);
        }

        if (flying.get()) {
            double pitchCmd = 0;
            double rollCmd = 0;
            if (pressedKeys.contains(KeyCode.W)) pitchCmd += 1;
            if (pressedKeys.contains(KeyCode.S)) pitchCmd -= 1;
            if (pressedKeys.contains(KeyCode.A)) rollCmd -= 1;
            if (pressedKeys.contains(KeyCode.D)) rollCmd += 1;
            if (pressedKeys.contains(KeyCode.UP)) targetSpeed = Math.min(180, targetSpeed + 60 * dt);
            if (pressedKeys.contains(KeyCode.DOWN)) targetSpeed = Math.max(30, targetSpeed - 60 * dt);

            if (pitchCmd == 0 && rollCmd == 0) {
                switch (activeGesture) {
                    case TILT_BACK -> pitchCmd = 0.85;
                    case TILT_FORWARD -> pitchCmd = -0.85;
                    case TILT_LEFT -> rollCmd = -0.9;
                    case TILT_RIGHT -> rollCmd = 0.9;
                    default -> { }
                }
            }

            double targetPitch = pitchCmd * 26.0;
            double targetRoll = rollCmd * 34.0;
            pitchDeg += (targetPitch - pitchDeg) * Math.min(1.0, dt * 3.5);
            rollDeg += (targetRoll - rollDeg) * Math.min(1.0, dt * 4.0);
            yawDeg = (yawDeg + Math.sin(Math.toRadians(rollDeg)) * dt * 62.0 + 360.0) % 360.0;
            speed += (targetSpeed - speed) * Math.min(1.0, dt * 2.5);

            double pitchRad = Math.toRadians(pitchDeg);
            double yawRad = Math.toRadians(yawDeg);
            double vx = Math.sin(yawRad) * Math.cos(pitchRad) * speed;
            double vy = Math.sin(pitchRad) * speed;
            double vz = Math.cos(yawRad) * Math.cos(pitchRad) * speed;

            acX += vx * dt;
            acAlt += vy * dt;
            acZ += vz * dt;
            distanceTraveled += Math.hypot(vx, Math.hypot(vy, vz)) * dt;

            for (FlightWorld3D.CheckpointRing ring : rings) {
                if (!ring.cleared) {
                    double d = Math.hypot(acX - ring.x, Math.hypot(acAlt - ring.altitude, acZ - ring.z));
                    if (d < ring.radius + 9.0) {
                        ring.cleared = true;
                        ring.node.setVisible(false);
                        levelsCompleted++;
                        FlightAudioFX.playLevelCleared();
                        notifyBanners("LEVEL " + ring.id + " COMPLETED! (+1 via RMI)", "#0284c7");
                        syncTelemetryAsync();
                    }
                }
            }
        }

        double groundY = TerrainHeightMap.heightAt(acX, acZ);
        double agl = Math.max(0.0, acAlt - groundY);
        latestAssessment = LandingPredictor.assess(agl, speed, pitchDeg, rollDeg);

        if (flying.get() && latestAssessment.isAlertActive()) {
            FlightAudioFX.playUnsafeAlert();
        }

        if (flying.get() && acAlt <= groundY + 2.4 && touchdownCooldown <= 0) {
            if (LandingPredictor.isSafeTouchdown(pitchDeg, rollDeg, speed, groundY)) {
                recordSafeLanding(pitchDeg, rollDeg, speed, distanceTraveled);
            } else {
                String reason = String.format(
                        Locale.US,
                        "Unsafe Touchdown (Pitch=%.1f\u00B0, Roll=%.1f\u00B0, Speed=%.0f m/s, Terrain=%.1fm)",
                        pitchDeg, rollDeg, speed, groundY
                );
                triggerCrash(reason);
            }
        }

        long nowMs = System.currentTimeMillis();
        if (flying.get() && nowMs - lastRmiSyncMs >= 500) {
            lastRmiSyncMs = nowMs;
            syncTelemetryAsync();
        }
    }

    public void syncTelemetryAsync() {
        if (activeSessionId <= 0 || !flying.get()) return;
        long sid = activeSessionId;
        double dist = distanceTraveled;
        double alt = acAlt;
        double ground = TerrainHeightMap.heightAt(acX, acZ);
        double sp = speed;
        double p = pitchDeg;
        double r = rollDeg;
        int lvls = levelsCompleted;
        GesturePrediction gp = new GesturePrediction(
                activeGesture.getLabel(), activeConfidence, gestureSource, Instant.now().toString()
        );

        rmiExecutor.submit(() -> {
            try {
                FlightRecord rec = rmiStub.updateTelemetryWithAttitude(sid, dist, alt, ground, sp, p, r, lvls, gp);
                Platform.runLater(() -> notifyRecordListeners(rec));
            } catch (Exception ex) {
                Platform.runLater(() -> rmiStatusText.set("RMI ERROR"));
            }
        });
    }

    public void refreshAllRecordsAsync() {
        rmiExecutor.submit(() -> {
            try {
                List<FlightRecord> list = rmiStub.getAllFlightRecords();
                Platform.runLater(() -> historyRecords.setAll(list));
            } catch (Exception ignored) {
            }
        });
    }

    public void applyGestureSample(GestureClass hint) {
        double[] imu = gestureDetector.imuForGesture(hint);
        runImuThroughDetector(imu, hint);
    }

    public void runHandTiltSliders(double handPitchDeg, double handRollDeg) {
        double pRad = Math.toRadians(handPitchDeg);
        double rRad = Math.toRadians(handRollDeg);
        double[] imu = new double[]{
                Math.sin(pRad),
                Math.sin(rRad) * Math.cos(pRad),
                Math.cos(rRad) * Math.cos(pRad),
                handRollDeg * 0.65,
                handPitchDeg * 0.65,
                0.0
        };
        runImuThroughDetector(imu, null);
    }

    private void runImuThroughDetector(double[] imu, GestureClass explicitHint) {
        latestProbabilities = gestureDetector.computeActivationPercentages(imu);
        GesturePrediction pred = gestureDetector.detect(imu);
        activeGesture = explicitHint != null ? explicitHint : GestureClass.fromLabel(pred.getGesture());
        activeConfidence = pred.getConfidence();
        gestureSource = pred.getSource();
        for (Consumer<double[]> l : aiProbListeners) {
            l.accept(latestProbabilities);
        }
    }

    public void connectEsp32(String portName) {
        appendSerialLog("Connecting to " + portName + " at 115200 baud...");
        esp32Bridge.connect(
                portName,
                line -> Platform.runLater(() -> {
                    if (line.startsWith("ESP32_PORT_OPEN:")) {
                        espConnected.set(true);
                        espStatusText.set("ESP32: " + portName);
                    }
                    appendSerialLog("RX: " + line);
                }),
                pred -> Platform.runLater(() -> applyHardwareGesture(pred)),
                cmd -> Platform.runLater(() -> handleHardwareButton(cmd)),
                err -> Platform.runLater(() -> {
                    espConnected.set(false);
                    espStatusText.set("ESP32: DISCONNECTED");
                    appendSerialLog("ERR: " + err);
                })
        );
    }

    public void disconnectEsp32() {
        esp32Bridge.disconnect();
        espConnected.set(false);
        espStatusText.set("ESP32: DISCONNECTED");
        appendSerialLog("Disconnected ESP32 serial port.");
    }

    public void simulateEsp32Packet(String packet) {
        appendSerialLog("SIM RX: " + packet);
        esp32Bridge.dispatchLine(
                packet,
                this::applyHardwareGesture,
                this::handleHardwareButton
        );
    }

    private void applyHardwareGesture(GesturePrediction pred) {
        activeGesture = GestureClass.fromLabel(pred.getGesture());
        activeConfidence = pred.getConfidence();
        gestureSource = pred.getSource();

        double[] probs = new double[5];
        probs[activeGesture.getIndex()] = pred.getConfidence();
        double rem = Math.max(0.0, 100.0 - pred.getConfidence()) / 4.0;
        for (int i = 0; i < 5; i++) {
            if (i != activeGesture.getIndex()) probs[i] = rem;
        }
        latestProbabilities = probs;
        for (Consumer<double[]> l : aiProbListeners) {
            l.accept(latestProbabilities);
        }
    }

    private void handleHardwareButton(String cmd) {
        switch (cmd) {
            case "SPEED_UP" -> targetSpeed = Math.min(180, targetSpeed + 14);
            case "SPEED_DOWN" -> targetSpeed = Math.max(30, targetSpeed - 14);
            case "RESET" -> resetAircraftPosition();
            default -> appendSerialLog("Unknown button command: " + cmd);
        }
    }

    private void appendSerialLog(String line) {
        serialLogLines.add(line);
        if (serialLogLines.size() > 80) {
            serialLogLines.remove(0);
        }
    }

    private void notifyRecordListeners(FlightRecord rec) {
        this.latestRecord = rec;
        if (!rec.getCrashes().isEmpty()) {
            eventLogItems.clear();
            for (int i = rec.getCrashes().size() - 1; i >= 0; i--) {
                CrashEvent ce = rec.getCrashes().get(i);
                eventLogItems.add(ce.toString());
            }
        }
        for (Consumer<FlightRecord> l : recordListeners) {
            l.accept(rec);
        }
    }

    private void notifyBanners(String text, String color) {
        for (BiConsumer<String, String> l : bannerListeners) {
            l.accept(text, color);
        }
    }

    public void shutdown() {
        esp32Bridge.disconnect();
        rmiExecutor.shutdownNow();
    }
}
