package com.yudish.flight.ai;

import com.yudish.flight.model.GesturePrediction;

import java.time.Instant;

/**
 * Deterministic rule-based MPU6050 tilt gesture detector using trigonometry and angle thresholds.
 * Computes hand pitch and roll from 3-axis accelerometer readings (ax, ay, az in g)
 * and applies a +/-12 deg neutral deadband — no neural networks or Edge AI required.
 */
public class ThresholdGestureDetector {

    public static final double DEADBAND_DEG = 12.0;
    public static final double MAX_TILT_DEG = 45.0;
    public static final String SOURCE_NAME = "MPU6050_TILT_THRESHOLD";

    public record TiltAngles(double pitchDeg, double rollDeg) {}

    public TiltAngles computeTiltAngles(double[] imu6Axis) {
        if (imu6Axis == null || imu6Axis.length < 3) {
            throw new IllegalArgumentException("Expected at least [ax, ay, az] IMU values.");
        }
        double ax = imu6Axis[0];
        double ay = imu6Axis[1];
        double az = imu6Axis[2];

        double pitchDeg = Math.toDegrees(Math.atan2(ax, Math.hypot(ay, az)));
        double rollDeg = Math.toDegrees(Math.atan2(ay, Math.hypot(ax, az)));
        return new TiltAngles(pitchDeg, rollDeg);
    }

    public GesturePrediction detect(double[] imu6Axis) {
        TiltAngles angles = computeTiltAngles(imu6Axis);
        double pitch = angles.pitchDeg();
        double roll = angles.rollDeg();

        GestureClass gesture;
        double activeAngle;

        if (Math.abs(pitch) <= DEADBAND_DEG && Math.abs(roll) <= DEADBAND_DEG) {
            gesture = GestureClass.NEUTRAL;
            activeAngle = Math.max(Math.abs(pitch), Math.abs(roll));
        } else if (Math.abs(roll) >= Math.abs(pitch)) {
            gesture = roll < 0 ? GestureClass.TILT_LEFT : GestureClass.TILT_RIGHT;
            activeAngle = Math.abs(roll);
        } else {
            gesture = pitch < 0 ? GestureClass.TILT_FORWARD : GestureClass.TILT_BACK;
            activeAngle = Math.abs(pitch);
        }

        double strengthPct = gesture == GestureClass.NEUTRAL
                ? 100.0 - (activeAngle / DEADBAND_DEG) * 20.0
                : Math.min(100.0, 50.0 + ((activeAngle - DEADBAND_DEG) / (MAX_TILT_DEG - DEADBAND_DEG)) * 50.0);

        return new GesturePrediction(
                gesture.getLabel(),
                Math.round(Math.max(0.0, strengthPct) * 10.0) / 10.0,
                SOURCE_NAME,
                Instant.now().toString()
        );
    }

    public double[] computeActivationPercentages(double[] imu6Axis) {
        TiltAngles angles = computeTiltAngles(imu6Axis);
        double pitch = angles.pitchDeg();
        double roll = angles.rollDeg();
        double[] levels = new double[GestureClass.values().length];

        if (Math.abs(pitch) <= DEADBAND_DEG && Math.abs(roll) <= DEADBAND_DEG) {
            levels[GestureClass.NEUTRAL.getIndex()] = 100.0;
        }
        if (roll < -DEADBAND_DEG) {
            levels[GestureClass.TILT_LEFT.getIndex()] = tiltPercent(-roll);
        } else if (roll > DEADBAND_DEG) {
            levels[GestureClass.TILT_RIGHT.getIndex()] = tiltPercent(roll);
        }
        if (pitch < -DEADBAND_DEG) {
            levels[GestureClass.TILT_FORWARD.getIndex()] = tiltPercent(-pitch);
        } else if (pitch > DEADBAND_DEG) {
            levels[GestureClass.TILT_BACK.getIndex()] = tiltPercent(pitch);
        }
        return levels;
    }

    public double[] imuForGesture(GestureClass gesture) {
        double pitchDeg = 0.0;
        double rollDeg = 0.0;
        switch (gesture) {
            case TILT_LEFT -> rollDeg = -28.0;
            case TILT_RIGHT -> rollDeg = 28.0;
            case TILT_FORWARD -> pitchDeg = -28.0;
            case TILT_BACK -> pitchDeg = 28.0;
            case NEUTRAL -> { }
        }
        double pRad = Math.toRadians(pitchDeg);
        double rRad = Math.toRadians(rollDeg);
        return new double[]{
                Math.sin(pRad),
                Math.sin(rRad) * Math.cos(pRad),
                Math.cos(rRad) * Math.cos(pRad),
                rollDeg * 0.5,
                pitchDeg * 0.5,
                0.0
        };
    }

    private double tiltPercent(double absDeg) {
        return Math.min(100.0, Math.max(0.0, ((absDeg - DEADBAND_DEG) / (MAX_TILT_DEG - DEADBAND_DEG)) * 100.0));
    }
}
