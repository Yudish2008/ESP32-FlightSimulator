package com.yudish.flight.storage;

import com.yudish.flight.model.FlightRecord;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure Java persistent repository for RMI FlightRecord objects.
 * Stores serialized flight sessions atomically to disk and exports a readable CSV log
 * so all start/stop times, distances, levels, max heights, and crash counts survive restarts.
 */
public class FlightRecordRepository {

    private final Path binaryStorePath;
    private final Path csvLogPath;

    public FlightRecordRepository(Path binaryStorePath) {
        this.binaryStorePath = binaryStorePath;
        String fileName = binaryStorePath.getFileName().toString().replace(".ser", ".csv");
        this.csvLogPath = binaryStorePath.getParent() != null
                ? binaryStorePath.getParent().resolve(fileName)
                : Path.of(fileName);
    }

    @SuppressWarnings("unchecked")
    public synchronized List<FlightRecord> loadAll() {
        if (!Files.exists(binaryStorePath)) {
            return new ArrayList<>();
        }
        try (ObjectInputStream ois = new ObjectInputStream(new FileInputStream(binaryStorePath.toFile()))) {
            Object obj = ois.readObject();
            if (obj instanceof List<?> list) {
                List<FlightRecord> result = new ArrayList<>();
                for (Object item : list) {
                    if (item instanceof FlightRecord rec) {
                        result.add(new FlightRecord(rec));
                    }
                }
                return result;
            }
        } catch (Exception e) {
            System.err.println("[Repository] Warning: could not load " + binaryStorePath + ": " + e.getMessage());
        }
        return new ArrayList<>();
    }

    public synchronized void saveAll(Map<Long, FlightRecord> sessions) {
        try {
            if (binaryStorePath.getParent() != null) {
                Files.createDirectories(binaryStorePath.getParent());
            }

            List<FlightRecord> snapshot = new ArrayList<>();
            for (FlightRecord rec : sessions.values()) {
                synchronized (rec) {
                    snapshot.add(new FlightRecord(rec));
                }
            }
            snapshot.sort(Comparator.comparingLong(FlightRecord::getSessionId));

            Path tmpFile = binaryStorePath.resolveSibling(binaryStorePath.getFileName() + ".tmp");
            try (ObjectOutputStream oos = new ObjectOutputStream(new FileOutputStream(tmpFile.toFile()))) {
                oos.writeObject(snapshot);
            }
            Files.move(tmpFile, binaryStorePath, StandardCopyOption.REPLACE_EXISTING);

            writeCsvSummary(snapshot);
        } catch (IOException e) {
            System.err.println("[Repository] Failed to save flight records: " + e.getMessage());
        }
    }

    private void writeCsvSummary(List<FlightRecord> records) throws IOException {
        StringBuilder csv = new StringBuilder();
        csv.append("session_id,pilot_name,status,start_time,stop_time,duration_sec,distance_m,levels_completed,max_height_m,safe_landings,crash_count,landing_status,last_gesture\n");
        for (FlightRecord r : records) {
            String landingStatus = r.getLandingAssessment() != null ? r.getLandingAssessment().getStatus() : "SAFE";
            csv.append(String.format(
                    Locale.US,
                    "%d,%s,%s,%s,%s,%d,%.2f,%d,%.2f,%d,%d,%s,%s\n",
                    r.getSessionId(),
                    safeCsv(r.getPilotName()),
                    safeCsv(r.getStatus()),
                    safeCsv(r.getStartTime()),
                    safeCsv(r.getStopTime()),
                    r.getDurationSeconds(),
                    r.getDistanceTraveled(),
                    r.getLevelsCompleted(),
                    r.getMaxAltitude(),
                    r.getSafeLandingsCount(),
                    r.getCrashCount(),
                    safeCsv(landingStatus),
                    safeCsv(r.getLastGesture())
            ));
        }
        Files.writeString(csvLogPath, csv.toString(), StandardCharsets.UTF_8);
    }

    private String safeCsv(String s) {
        if (s == null) return "";
        return s.replace(",", " ").replace("\n", " ").replace("\r", "");
    }
}
