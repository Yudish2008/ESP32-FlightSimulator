package com.yudish.flight.rmi;

import com.yudish.flight.ai.LandingPredictor;
import com.yudish.flight.model.CrashEvent;
import com.yudish.flight.model.FlightRecord;
import com.yudish.flight.model.GesturePrediction;
import com.yudish.flight.model.LandingAssessment;
import com.yudish.flight.storage.FlightRecordRepository;

import java.nio.file.Path;
import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Java RMI Server implementation of FlightService.
 * Maintains live and persistent flight telemetry, crash logs, safe landings,
 * landing angle predictions, distance, height, level completions, and Edge AI gestures.
 */
public class FlightServiceImpl extends UnicastRemoteObject implements FlightService {
    private static final long serialVersionUID = 1L;
    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    private final AtomicLong sessionIdSequence = new AtomicLong(1);
    private final Map<Long, FlightRecord> sessions = new ConcurrentHashMap<>();
    private final transient Map<Long, Instant> startInstants = new ConcurrentHashMap<>();
    private final transient FlightRecordRepository repository;

    public FlightServiceImpl() throws RemoteException {
        this(Path.of("data", "flight_records.ser"));
    }

    public FlightServiceImpl(Path storagePath) throws RemoteException {
        super();
        this.repository = new FlightRecordRepository(storagePath);
        loadExistingRecords();
    }

    private void loadExistingRecords() {
        List<FlightRecord> existing = repository.loadAll();
        long maxId = 0;
        for (FlightRecord rec : existing) {
            sessions.put(rec.getSessionId(), rec);
            if (rec.getSessionId() > maxId) {
                maxId = rec.getSessionId();
            }
        }
        sessionIdSequence.set(maxId + 1);
        if (!existing.isEmpty()) {
            System.out.println("[RMI Server] Loaded " + existing.size() + " persisted flight record(s).");
        }
    }

    @Override
    public String ping() throws RemoteException {
        return "RMI_OK: Java RMI FlightService active at " + TIME_FORMAT.format(Instant.now());
    }

    @Override
    public FlightRecord startFlight(String pilotName) throws RemoteException {
        long id = sessionIdSequence.getAndIncrement();
        Instant now = Instant.now();
        String cleanPilot = (pilotName == null || pilotName.isBlank()) ? "Pilot" : pilotName.trim();

        FlightRecord record = new FlightRecord(id, cleanPilot, TIME_FORMAT.format(now));
        sessions.put(id, record);
        startInstants.put(id, now);
        repository.saveAll(sessions);

        System.out.println("[RMI Server] Flight STARTED -> " + record);
        return new FlightRecord(record);
    }

    @Override
    public FlightRecord updateTelemetry(
            long sessionId,
            double distanceTraveled,
            double currentAltitude,
            double currentSpeed,
            int levelsCompleted,
            GesturePrediction gesture
    ) throws RemoteException {
        return updateTelemetryWithAttitude(
                sessionId, distanceTraveled, currentAltitude, 0.0,
                currentSpeed, 0.0, 0.0, levelsCompleted, gesture
        );
    }

    @Override
    public FlightRecord updateTelemetryWithAttitude(
            long sessionId,
            double distanceTraveled,
            double currentAltitude,
            double terrainHeight,
            double currentSpeed,
            double pitchDeg,
            double rollDeg,
            int levelsCompleted,
            GesturePrediction gesture
    ) throws RemoteException {
        FlightRecord record = requireRecord(sessionId);
        double agl = Math.max(0.0, currentAltitude - terrainHeight);
        LandingAssessment assessment = LandingPredictor.assess(agl, currentSpeed, pitchDeg, rollDeg);

        synchronized (record) {
            record.setDistanceTraveled(Math.max(record.getDistanceTraveled(), distanceTraveled));
            record.setCurrentAltitude(Math.max(0.0, currentAltitude));
            record.setCurrentSpeed(Math.max(0.0, currentSpeed));
            record.setLevelsCompleted(Math.max(record.getLevelsCompleted(), levelsCompleted));
            record.setLastPitchDeg(pitchDeg);
            record.setLastRollDeg(rollDeg);
            record.setLandingAssessment(assessment);

            if (gesture != null) {
                record.setLastGesture(gesture.getGesture());
                record.setLastGestureConfidence(gesture.getConfidence());
                record.setGestureSource(gesture.getSource());
            }

            Instant start = startInstants.get(sessionId);
            if (start != null && "FLYING".equals(record.getStatus())) {
                record.setDurationSeconds(Duration.between(start, Instant.now()).getSeconds());
            }
        }
        repository.saveAll(sessions);
        synchronized (record) {
            return new FlightRecord(record);
        }
    }

    @Override
    public LandingAssessment predictLanding(
            double altitudeAboveGround,
            double speed,
            double pitchDeg,
            double rollDeg
    ) throws RemoteException {
        return LandingPredictor.assess(altitudeAboveGround, speed, pitchDeg, rollDeg);
    }

    @Override
    public FlightRecord recordSafeLanding(
            long sessionId,
            double pitchDeg,
            double rollDeg,
            double speed,
            double distanceTraveled
    ) throws RemoteException {
        FlightRecord record = requireRecord(sessionId);
        LandingAssessment safeAssessment = LandingPredictor.assess(0.0, speed, pitchDeg, rollDeg);
        synchronized (record) {
            record.incrementSafeLandings();
            record.setDistanceTraveled(Math.max(record.getDistanceTraveled(), distanceTraveled));
            record.setCurrentAltitude(0.0);
            record.setCurrentSpeed(0.0);
            record.setLastPitchDeg(pitchDeg);
            record.setLastRollDeg(rollDeg);
            record.setLandingAssessment(safeAssessment);
            System.out.println("[RMI Server] SAFE LANDING #" + record.getSafeLandingsCount()
                    + " on Session #" + sessionId + " (pitch=" + pitchDeg + " deg, roll=" + rollDeg + " deg)");
        }
        repository.saveAll(sessions);
        synchronized (record) {
            return new FlightRecord(record);
        }
    }

    @Override
    public FlightRecord recordCrash(
            long sessionId,
            double altitude,
            double distanceTraveled,
            String reason
    ) throws RemoteException {
        FlightRecord record = requireRecord(sessionId);
        synchronized (record) {
            int nextCrashNo = record.getCrashCount() + 1;
            String crashTime = TIME_FORMAT.format(Instant.now());
            String cleanReason = (reason == null || reason.isBlank()) ? "Terrain Impact" : reason.trim();

            CrashEvent event = new CrashEvent(nextCrashNo, crashTime, altitude, distanceTraveled, cleanReason);
            record.addCrash(event);
            record.setDistanceTraveled(Math.max(record.getDistanceTraveled(), distanceTraveled));
            record.setCurrentAltitude(0.0);
            record.setCurrentSpeed(0.0);

            System.out.println("[RMI Server] Crash RECORDED on Session #" + sessionId + " -> " + event);
        }
        repository.saveAll(sessions);
        synchronized (record) {
            return new FlightRecord(record);
        }
    }

    @Override
    public FlightRecord stopFlight(long sessionId, String finalStatus) throws RemoteException {
        FlightRecord record = requireRecord(sessionId);
        synchronized (record) {
            Instant now = Instant.now();
            record.setStopTime(TIME_FORMAT.format(now));
            record.setStatus((finalStatus == null || finalStatus.isBlank()) ? "STOPPED" : finalStatus.trim());

            Instant start = startInstants.get(sessionId);
            if (start != null) {
                record.setDurationSeconds(Duration.between(start, now).getSeconds());
            }

            System.out.println("[RMI Server] Flight STOPPED -> " + record);
        }
        repository.saveAll(sessions);
        synchronized (record) {
            return new FlightRecord(record);
        }
    }

    @Override
    public FlightRecord getFlightRecord(long sessionId) throws RemoteException {
        FlightRecord record = requireRecord(sessionId);
        synchronized (record) {
            return new FlightRecord(record);
        }
    }

    @Override
    public List<FlightRecord> getAllFlightRecords() throws RemoteException {
        List<FlightRecord> snapshot = new ArrayList<>();
        for (FlightRecord record : sessions.values()) {
            synchronized (record) {
                snapshot.add(new FlightRecord(record));
            }
        }
        snapshot.sort(Comparator.comparingLong(FlightRecord::getSessionId).reversed());
        return snapshot;
    }

    private FlightRecord requireRecord(long sessionId) throws RemoteException {
        FlightRecord record = sessions.get(sessionId);
        if (record == null) {
            throw new RemoteException("Flight session not found for ID: " + sessionId);
        }
        return record;
    }
}
