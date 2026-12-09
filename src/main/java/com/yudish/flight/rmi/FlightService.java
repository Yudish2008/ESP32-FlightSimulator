package com.yudish.flight.rmi;

import com.yudish.flight.model.FlightRecord;
import com.yudish.flight.model.GesturePrediction;
import com.yudish.flight.model.LandingAssessment;

import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.List;

/**
 * Java RMI Remote Interface for the Edge AI 3D Flight Simulator.
 * All flight lifecycle events (start, stop, crash, safe landing), distance traveled,
 * levels completed, altitude/height, landing safety predictions, and Edge AI gestures
 * pass through this contract.
 */
public interface FlightService extends Remote {

    String BINDING_NAME = "FlightService";
    int DEFAULT_PORT = 1099;

    /**
     * Health check to confirm RMI connectivity.
     */
    String ping() throws RemoteException;

    /**
     * Starts a new flight session and records its start timestamp.
     */
    FlightRecord startFlight(String pilotName) throws RemoteException;

    /**
     * Updates live flight telemetry (backward-compatible signature).
     */
    FlightRecord updateTelemetry(
            long sessionId,
            double distanceTraveled,
            double currentAltitude,
            double currentSpeed,
            int levelsCompleted,
            GesturePrediction gesture
    ) throws RemoteException;

    /**
     * Updates live flight telemetry including pitch/roll angles and terrain height,
     * and computes a LandingAssessment (safe vs. unsafe angle prediction) via RMI.
     */
    FlightRecord updateTelemetryWithAttitude(
            long sessionId,
            double distanceTraveled,
            double currentAltitude,
            double terrainHeight,
            double currentSpeed,
            double pitchDeg,
            double rollDeg,
            int levelsCompleted,
            GesturePrediction gesture
    ) throws RemoteException;

    /**
     * Standalone RMI landing prediction and unsafe-angle evaluation.
     */
    LandingAssessment predictLanding(
            double altitudeAboveGround,
            double speed,
            double pitchDeg,
            double rollDeg
    ) throws RemoteException;

    /**
     * Records a successful safe landing within the safe angle and speed envelope.
     */
    FlightRecord recordSafeLanding(
            long sessionId,
            double pitchDeg,
            double rollDeg,
            double speed,
            double distanceTraveled
    ) throws RemoteException;

    /**
     * Records a crash/collision event with timestamp, altitude, distance, and cause.
     */
    FlightRecord recordCrash(
            long sessionId,
            double altitude,
            double distanceTraveled,
            String reason
    ) throws RemoteException;

    /**
     * Stops the flight session, records stop timestamp and duration.
     */
    FlightRecord stopFlight(long sessionId, String finalStatus) throws RemoteException;

    /**
     * Retrieves a single flight session record by ID.
     */
    FlightRecord getFlightRecord(long sessionId) throws RemoteException;

    /**
     * Retrieves all flight records sorted newest first.
     */
    List<FlightRecord> getAllFlightRecords() throws RemoteException;
}
