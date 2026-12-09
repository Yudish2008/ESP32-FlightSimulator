package com.yudish.flight.ai;

import com.yudish.flight.model.GesturePrediction;

import java.time.Instant;
import java.util.Optional;

/**
 * Parses incoming serial payloads from the ESP32 + MPU6050 tilt controller.
 * Supports:
 *   1) Pre-classified on ESP32: "GESTURE:TILT_LEFT,CONF:94.2"
 *   2) Raw 6-axis IMU packet:  "IMU:0.02,-0.55,0.83,-24.5,1.2,-0.8" -> ThresholdGestureDetector
 */
public class ESP32SerialParser {

    private final ThresholdGestureDetector gestureDetector;

    public ESP32SerialParser(ThresholdGestureDetector gestureDetector) {
        this.gestureDetector = gestureDetector;
    }

    public Optional<GesturePrediction> parseLine(String rawLine) {
        if (rawLine == null || rawLine.isBlank()) {
            return Optional.empty();
        }
        String line = rawLine.trim();

        if (line.startsWith("GESTURE:")) {
            return parsePreclassified(line);
        }
        if (line.startsWith("IMU:")) {
            return parseRawImu(line);
        }
        return Optional.empty();
    }

    private Optional<GesturePrediction> parsePreclassified(String line) {
        try {
            String[] parts = line.split(",");
            String label = parts[0].substring("GESTURE:".length()).trim();
            double conf = 95.0;
            if (parts.length > 1 && parts[1].startsWith("CONF:")) {
                conf = Double.parseDouble(parts[1].substring("CONF:".length()).trim());
            }
            GestureClass gc = GestureClass.fromLabel(label);
            return Optional.of(new GesturePrediction(
                    gc.getLabel(),
                    conf,
                    "ESP32_TILT_SENSOR",
                    Instant.now().toString()
            ));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    private Optional<GesturePrediction> parseRawImu(String line) {
        try {
            String csv = line.substring("IMU:".length()).trim();
            String[] tokens = csv.split(",");
            if (tokens.length != 6) {
                return Optional.empty();
            }
            double[] imu = new double[6];
            for (int i = 0; i < 6; i++) {
                imu[i] = Double.parseDouble(tokens[i].trim());
            }
            return Optional.of(gestureDetector.detect(imu));
        } catch (Exception e) {
            return Optional.empty();
        }
    }
}
