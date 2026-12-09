package com.yudish.flight.rmi;

import com.yudish.flight.model.CrashEvent;
import com.yudish.flight.model.FlightRecord;
import com.yudish.flight.model.GesturePrediction;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.time.Instant;
import java.util.List;

/**
 * Stage 1 Verification Test:
 * Starts the Java RMI Server, looks up FlightService via RMI Registry,
 * and exercises start, telemetry (distance, levels, height), crash, stop, and history retrieval.
 */
public class RMIConnectionTest {

    public static void main(String[] args) throws Exception {
        // 1. Start embedded RMI server for standalone verification
        FlightRMIServer.startServer(FlightService.DEFAULT_PORT);

        // 2. Connect as an RMI Client via LocateRegistry
        Registry registry = LocateRegistry.getRegistry("localhost", FlightService.DEFAULT_PORT);
        FlightService stub = (FlightService) registry.lookup(FlightService.BINDING_NAME);

        System.out.println("\n--- Stage 1 Java RMI Verification ---");
        System.out.println("Ping response: " + stub.ping());

        // 3. Start flight
        FlightRecord started = stub.startFlight("Yudish");
        long sessionId = started.getSessionId();
        assertCondition(sessionId > 0L, "Expected positive sessionId");
        assertCondition("FLYING".equals(started.getStatus()), "Expected status FLYING");

        // 4. Send tilt gesture + telemetry update (distance, height, level completed)
        GesturePrediction climbGesture = new GesturePrediction(
                "TILT_BACK", 94.6, "MPU6050_TILT_THRESHOLD", Instant.now().toString()
        );
        FlightRecord updated = stub.updateTelemetry(sessionId, 1450.5, 320.0, 185.0, 2, climbGesture);
        assertCondition(updated.getDistanceTraveled() == 1450.5, "Distance mismatch");
        assertCondition(updated.getMaxAltitude() == 320.0, "Max altitude mismatch");
        assertCondition(updated.getLevelsCompleted() == 2, "Levels completed mismatch");

        // 5. Record a crash
        FlightRecord crashed = stub.recordCrash(sessionId, 12.5, 1620.0, "Low-altitude terrain collision");
        assertCondition(crashed.getCrashCount() == 1, "Expected crashCount == 1");

        // 6. Resume, climb higher, complete level 3, then stop
        stub.updateTelemetry(sessionId, 2380.0, 480.0, 210.0, 3,
                new GesturePrediction("NEUTRAL", 98.1, "MPU6050_TILT_THRESHOLD", Instant.now().toString()));
        FlightRecord stopped = stub.stopFlight(sessionId, "COMPLETED");

        assertCondition("COMPLETED".equals(stopped.getStatus()), "Expected status COMPLETED");
        assertCondition(stopped.getMaxAltitude() == 480.0, "Expected maxAltitude 480.0");
        assertCondition(stopped.getLevelsCompleted() == 3, "Expected levelsCompleted 3");
        assertCondition(stopped.getCrashCount() == 1, "Expected crashCount 1");

        // 7. Fetch all records via RMI
        List<FlightRecord> records = stub.getAllFlightRecords();
        FlightRecord r = stub.getFlightRecord(sessionId);
        assertCondition(records.stream().anyMatch(rec -> rec.getSessionId() == sessionId),
                "Expected flight record list to contain sessionId " + sessionId);

        System.out.println("\nRMI Flight Summary Retrieved:");
        System.out.println("  Pilot            : " + r.getPilotName());
        System.out.println("  Status           : " + r.getStatus());
        System.out.println("  Start Time       : " + r.getStartTime());
        System.out.println("  Stop Time        : " + r.getStopTime());
        System.out.println("  Distance Traveled: " + r.getDistanceTraveled() + " m");
        System.out.println("  Levels Completed : " + r.getLevelsCompleted());
        System.out.println("  Max Height       : " + r.getMaxAltitude() + " m");
        System.out.println("  Crash Count      : " + r.getCrashCount());
        for (CrashEvent ce : r.getCrashes()) {
            System.out.println("    -> " + ce);
        }
        System.out.println("  Last Gesture     : " + r.getLastGesture() + " (" + r.getLastGestureConfidence() + "%)");
        System.out.println("\nALL STAGE 1 RMI CHECKS PASSED.");
        System.exit(0);
    }

    private static void assertCondition(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("Verification failed: " + message);
        }
    }
}
