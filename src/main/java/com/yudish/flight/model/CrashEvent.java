package com.yudish.flight.model;

import java.io.Serializable;

/**
 * Serializable crash event transmitted over Java RMI.
 * Records each aircraft collision/crash during a flight session.
 */
public class CrashEvent implements Serializable {
    private static final long serialVersionUID = 1L;

    private final int crashNumber;
    private final String timestamp;
    private final double altitude;
    private final double distanceTraveled;
    private final String reason;

    public CrashEvent(int crashNumber, String timestamp, double altitude, double distanceTraveled, String reason) {
        this.crashNumber = crashNumber;
        this.timestamp = timestamp;
        this.altitude = altitude;
        this.distanceTraveled = distanceTraveled;
        this.reason = reason;
    }

    public int getCrashNumber() {
        return crashNumber;
    }

    public String getTimestamp() {
        return timestamp;
    }

    public double getAltitude() {
        return altitude;
    }

    public double getDistanceTraveled() {
        return distanceTraveled;
    }

    public String getReason() {
        return reason;
    }

    @Override
    public String toString() {
        return String.format(
            "Crash #%d at %s (alt=%.1fm, dist=%.1fm, reason=%s)",
            crashNumber, timestamp, altitude, distanceTraveled, reason
        );
    }
}
