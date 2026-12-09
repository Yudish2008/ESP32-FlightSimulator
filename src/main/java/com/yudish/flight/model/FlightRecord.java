package com.yudish.flight.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Complete flight session record transferred between the Java RMI Server and RMI Clients.
 * Includes start/stop times, distance traveled, levels completed, height traveled,
 * crash count/history, safe landings count, landing prediction assessment, and tilt gesture controls.
 */
public class FlightRecord implements Serializable {
    private static final long serialVersionUID = 2L;

    private final long sessionId;
    private final String pilotName;
    private String status;
    private final String startTime;
    private String stopTime;
    private long durationSeconds;

    private double distanceTraveled;
    private int levelsCompleted;
    private double currentAltitude;
    private double maxAltitude;
    private double currentSpeed;
    private double maxSpeed;
    private int crashCount;
    private int safeLandingsCount;

    private double lastPitchDeg;
    private double lastRollDeg;
    private LandingAssessment landingAssessment;

    private String lastGesture;
    private double lastGestureConfidence;
    private String gestureSource;

    private final List<CrashEvent> crashes;

    public FlightRecord(long sessionId, String pilotName, String startTime) {
        this.sessionId = sessionId;
        this.pilotName = pilotName;
        this.status = "FLYING";
        this.startTime = startTime;
        this.stopTime = "-";
        this.durationSeconds = 0;
        this.distanceTraveled = 0.0;
        this.levelsCompleted = 0;
        this.currentAltitude = 0.0;
        this.maxAltitude = 0.0;
        this.currentSpeed = 0.0;
        this.maxSpeed = 0.0;
        this.crashCount = 0;
        this.safeLandingsCount = 0;
        this.lastPitchDeg = 0.0;
        this.lastRollDeg = 0.0;
        this.landingAssessment = new LandingAssessment(
                "SAFE", true, false,
                "SAFE FLIGHT ATTITUDE", "All angles within safe landing envelope.",
                0.0, 0.0, 0.0, 0.0, 0.0, -1.0
        );
        this.lastGesture = "NEUTRAL";
        this.lastGestureConfidence = 100.0;
        this.gestureSource = "MPU6050_TILT_THRESHOLD";
        this.crashes = new ArrayList<>();
    }

    /**
     * Copy constructor for thread-safe RMI snapshots.
     */
    public FlightRecord(FlightRecord other) {
        this.sessionId = other.sessionId;
        this.pilotName = other.pilotName;
        this.status = other.status;
        this.startTime = other.startTime;
        this.stopTime = other.stopTime;
        this.durationSeconds = other.durationSeconds;
        this.distanceTraveled = other.distanceTraveled;
        this.levelsCompleted = other.levelsCompleted;
        this.currentAltitude = other.currentAltitude;
        this.maxAltitude = other.maxAltitude;
        this.currentSpeed = other.currentSpeed;
        this.maxSpeed = other.maxSpeed;
        this.crashCount = other.crashCount;
        this.safeLandingsCount = other.safeLandingsCount;
        this.lastPitchDeg = other.lastPitchDeg;
        this.lastRollDeg = other.lastRollDeg;
        this.landingAssessment = other.landingAssessment;
        this.lastGesture = other.lastGesture;
        this.lastGestureConfidence = other.lastGestureConfidence;
        this.gestureSource = other.gestureSource;
        this.crashes = new ArrayList<>(other.crashes);
    }

    public long getSessionId() { return sessionId; }
    public String getPilotName() { return pilotName; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getStartTime() { return startTime; }
    public String getStopTime() { return stopTime; }
    public void setStopTime(String stopTime) { this.stopTime = stopTime; }

    public long getDurationSeconds() { return durationSeconds; }
    public void setDurationSeconds(long durationSeconds) { this.durationSeconds = durationSeconds; }

    public double getDistanceTraveled() { return distanceTraveled; }
    public void setDistanceTraveled(double distanceTraveled) { this.distanceTraveled = distanceTraveled; }

    public int getLevelsCompleted() { return levelsCompleted; }
    public void setLevelsCompleted(int levelsCompleted) { this.levelsCompleted = levelsCompleted; }

    public double getCurrentAltitude() { return currentAltitude; }
    public void setCurrentAltitude(double currentAltitude) {
        this.currentAltitude = currentAltitude;
        if (currentAltitude > this.maxAltitude) {
            this.maxAltitude = currentAltitude;
        }
    }

    public double getMaxAltitude() { return maxAltitude; }
    public void setMaxAltitude(double maxAltitude) { this.maxAltitude = maxAltitude; }

    public double getCurrentSpeed() { return currentSpeed; }
    public void setCurrentSpeed(double currentSpeed) {
        this.currentSpeed = currentSpeed;
        if (currentSpeed > this.maxSpeed) {
            this.maxSpeed = currentSpeed;
        }
    }

    public double getMaxSpeed() { return maxSpeed; }

    public int getCrashCount() { return crashCount; }

    public void addCrash(CrashEvent event) {
        this.crashes.add(event);
        this.crashCount = this.crashes.size();
    }

    public List<CrashEvent> getCrashes() {
        return Collections.unmodifiableList(crashes);
    }

    public int getSafeLandingsCount() { return safeLandingsCount; }
    public void incrementSafeLandings() { this.safeLandingsCount++; }

    public double getLastPitchDeg() { return lastPitchDeg; }
    public void setLastPitchDeg(double lastPitchDeg) { this.lastPitchDeg = lastPitchDeg; }

    public double getLastRollDeg() { return lastRollDeg; }
    public void setLastRollDeg(double lastRollDeg) { this.lastRollDeg = lastRollDeg; }

    public LandingAssessment getLandingAssessment() { return landingAssessment; }
    public void setLandingAssessment(LandingAssessment landingAssessment) { this.landingAssessment = landingAssessment; }

    public String getLastGesture() { return lastGesture; }
    public void setLastGesture(String lastGesture) { this.lastGesture = lastGesture; }

    public double getLastGestureConfidence() { return lastGestureConfidence; }
    public void setLastGestureConfidence(double lastGestureConfidence) {
        this.lastGestureConfidence = lastGestureConfidence;
    }

    public String getGestureSource() { return gestureSource; }
    public void setGestureSource(String gestureSource) { this.gestureSource = gestureSource; }

    @Override
    public String toString() {
        return String.format(
            "Session #%d [%s] Pilot=%s | Start=%s | Stop=%s | Dist=%.1fm | Levels=%d | MaxAlt=%.1fm | SafeLandings=%d | Crashes=%d | Landing=%s",
            sessionId, status, pilotName, startTime, stopTime,
            distanceTraveled, levelsCompleted, maxAltitude, safeLandingsCount, crashCount,
            landingAssessment != null ? landingAssessment.getStatus() : "UNKNOWN"
        );
    }
}
