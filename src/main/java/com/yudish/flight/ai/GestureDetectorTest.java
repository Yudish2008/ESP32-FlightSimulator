package com.yudish.flight.ai;

import com.yudish.flight.model.GesturePrediction;

/**
 * Automated verification for deterministic MPU6050 tilt threshold detection
 * and ESP32 serial packet parsing (No Edge AI).
 */
public class GestureDetectorTest {

    public static void main(String[] args) {
        System.out.println("=== Threshold Gesture Detector & ESP32 Parser Test ===");

        ThresholdGestureDetector detector = new ThresholdGestureDetector();

        for (GestureClass gc : GestureClass.values()) {
            double[] imu = detector.imuForGesture(gc);
            GesturePrediction prediction = detector.detect(imu);
            assertCondition(gc.getLabel().equals(prediction.getGesture()),
                    "Expected gesture " + gc.getLabel() + " but got " + prediction.getGesture());
            assertCondition(ThresholdGestureDetector.SOURCE_NAME.equals(prediction.getSource()),
                    "Unexpected source: " + prediction.getSource());
            double[] levels = detector.computeActivationPercentages(imu);
            assertCondition(levels.length == GestureClass.values().length, "Expected 5 activation levels");
            assertCondition(levels[gc.getIndex()] > 0.0, "Expected positive activation for " + gc.getLabel());
            System.out.printf("[PASS] Detected %-12s strength=%.1f%%%n",
                    prediction.getGesture(), prediction.getConfidence());
        }

        // Neutral deadband boundary check (within +/-12 deg)
        GesturePrediction slightTilt = detector.detect(new double[]{0.12, -0.10, 0.98, 0, 0, 0});
        assertCondition("NEUTRAL".equals(slightTilt.getGesture()),
                "Expected NEUTRAL inside +/-12 deg deadband, got " + slightTilt.getGesture());

        // ESP32 serial parser tests
        ESP32SerialParser parser = new ESP32SerialParser(detector);
        GesturePrediction preclassified = parser.parseLine("GESTURE:TILT_LEFT,CONF:94.2")
                .orElseThrow(() -> new AssertionError("Failed to parse GESTURE serial line"));
        assertCondition("TILT_LEFT".equals(preclassified.getGesture()), "Expected TILT_LEFT from ESP32 line");
        assertCondition("ESP32_TILT_SENSOR".equals(preclassified.getSource()), "Expected ESP32_TILT_SENSOR source");

        GesturePrediction rawImu = parser.parseLine("IMU:0.47,0.0,0.88,0,0,0")
                .orElseThrow(() -> new AssertionError("Failed to parse IMU serial line"));
        assertCondition("TILT_BACK".equals(rawImu.getGesture()), "Expected TILT_BACK from raw IMU line");

        System.out.println("=== Threshold Gesture Detector Test PASSED ===");
    }

    private static void assertCondition(boolean cond, String msg) {
        if (!cond) {
            throw new AssertionError(msg);
        }
    }
}
