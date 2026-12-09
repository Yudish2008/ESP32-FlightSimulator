package com.yudish.flight.model;

import java.io.Serializable;

/**
 * Serializable landing prediction and safe/unsafe angle assessment transmitted over Java RMI.
 */
public class LandingAssessment implements Serializable {
    private static final long serialVersionUID = 1L;

    public static final double SAFE_PITCH_MIN = -3.0;
    public static final double SAFE_PITCH_MAX = 10.0;
    public static final double SAFE_ROLL_MAX = 8.0;
    public static final double SAFE_SPEED_MIN = 35.0;
    public static final double SAFE_SPEED_MAX = 85.0;
    public static final double MAX_SAFE_SINK_RATE = 6.0;

    private final String status;            // SAFE | CAUTION | UNSAFE
    private final boolean safeToLand;
    private final boolean alertActive;
    private final String predictedOutcome;
    private final String alertMessage;
    private final double pitchDeg;
    private final double rollDeg;
    private final double speed;
    private final double altitudeAboveGround;
    private final double sinkRate;
    private final double timeToTouchdownSec;
    private final String safePitchRange;
    private final String safeRollRange;

    public LandingAssessment(
            String status,
            boolean safeToLand,
            boolean alertActive,
            String predictedOutcome,
            String alertMessage,
            double pitchDeg,
            double rollDeg,
            double speed,
            double altitudeAboveGround,
            double sinkRate,
            double timeToTouchdownSec
    ) {
        this.status = status;
        this.safeToLand = safeToLand;
        this.alertActive = alertActive;
        this.predictedOutcome = predictedOutcome;
        this.alertMessage = alertMessage;
        this.pitchDeg = pitchDeg;
        this.rollDeg = rollDeg;
        this.speed = speed;
        this.altitudeAboveGround = altitudeAboveGround;
        this.sinkRate = sinkRate;
        this.timeToTouchdownSec = timeToTouchdownSec;
        this.safePitchRange = "-3.0\u00B0 to +10.0\u00B0";
        this.safeRollRange = "-8.0\u00B0 to +8.0\u00B0";
    }

    public String getStatus() { return status; }
    public boolean isSafeToLand() { return safeToLand; }
    public boolean isAlertActive() { return alertActive; }
    public String getPredictedOutcome() { return predictedOutcome; }
    public String getAlertMessage() { return alertMessage; }
    public double getPitchDeg() { return pitchDeg; }
    public double getRollDeg() { return rollDeg; }
    public double getSpeed() { return speed; }
    public double getAltitudeAboveGround() { return altitudeAboveGround; }
    public double getSinkRate() { return sinkRate; }
    public double getTimeToTouchdownSec() { return timeToTouchdownSec; }
    public String getSafePitchRange() { return safePitchRange; }
    public String getSafeRollRange() { return safeRollRange; }
}
