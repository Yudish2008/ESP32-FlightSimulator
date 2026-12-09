package com.yudish.flight.web;

import com.yudish.flight.model.CrashEvent;
import com.yudish.flight.model.FlightRecord;
import com.yudish.flight.model.GesturePrediction;
import com.yudish.flight.model.LandingAssessment;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure Java JSON utility (zero external dependencies) for serializing RMI DTOs
 * and parsing simple JSON request payloads.
 */
public final class JsonUtil {

    private static final Pattern KEY_VALUE_PATTERN = Pattern.compile(
            "\"([^\"]+)\"\\s*:\\s*(\"(?:\\\\\"|[^\"])*\"|-?\\d+(?:\\.\\d+)?|true|false|null)"
    );

    private JsonUtil() {}

    public static String escape(String text) {
        if (text == null) return "";
        return text
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r");
    }

    public static String toJson(GesturePrediction g) {
        if (g == null) return "null";
        return String.format(
                Locale.US,
                "{\"gesture\":\"%s\",\"confidence\":%.2f,\"source\":\"%s\",\"timestamp\":\"%s\"}",
                escape(g.getGesture()),
                g.getConfidence(),
                escape(g.getSource()),
                escape(g.getTimestamp())
        );
    }

    public static String toJson(CrashEvent c) {
        return String.format(
                Locale.US,
                "{\"crashNumber\":%d,\"timestamp\":\"%s\",\"altitude\":%.2f,\"distanceTraveled\":%.2f,\"reason\":\"%s\"}",
                c.getCrashNumber(),
                escape(c.getTimestamp()),
                c.getAltitude(),
                c.getDistanceTraveled(),
                escape(c.getReason())
        );
    }

    public static String toJson(LandingAssessment a) {
        if (a == null) return "null";
        return String.format(
                Locale.US,
                "{\"status\":\"%s\",\"safeToLand\":%b,\"alertActive\":%b,"
                        + "\"predictedOutcome\":\"%s\",\"alertMessage\":\"%s\","
                        + "\"pitchDeg\":%.2f,\"rollDeg\":%.2f,\"speed\":%.2f,"
                        + "\"altitudeAboveGround\":%.2f,\"sinkRate\":%.2f,\"timeToTouchdownSec\":%.2f,"
                        + "\"safePitchRange\":\"%s\",\"safeRollRange\":\"%s\"}",
                escape(a.getStatus()),
                a.isSafeToLand(),
                a.isAlertActive(),
                escape(a.getPredictedOutcome()),
                escape(a.getAlertMessage()),
                a.getPitchDeg(),
                a.getRollDeg(),
                a.getSpeed(),
                a.getAltitudeAboveGround(),
                a.getSinkRate(),
                a.getTimeToTouchdownSec(),
                escape(a.getSafePitchRange()),
                escape(a.getSafeRollRange())
        );
    }

    public static String toJson(FlightRecord r) {
        StringBuilder crashesJson = new StringBuilder("[");
        List<CrashEvent> crashes = r.getCrashes();
        for (int i = 0; i < crashes.size(); i++) {
            if (i > 0) crashesJson.append(",");
            crashesJson.append(toJson(crashes.get(i)));
        }
        crashesJson.append("]");

        return String.format(
                Locale.US,
                "{\"sessionId\":%d,\"pilotName\":\"%s\",\"status\":\"%s\","
                        + "\"startTime\":\"%s\",\"stopTime\":\"%s\",\"durationSeconds\":%d,"
                        + "\"distanceTraveled\":%.2f,\"levelsCompleted\":%d,"
                        + "\"currentAltitude\":%.2f,\"maxAltitude\":%.2f,"
                        + "\"currentSpeed\":%.2f,\"maxSpeed\":%.2f,"
                        + "\"crashCount\":%d,\"safeLandingsCount\":%d,"
                        + "\"lastPitchDeg\":%.2f,\"lastRollDeg\":%.2f,"
                        + "\"landingAssessment\":%s,"
                        + "\"lastGesture\":\"%s\","
                        + "\"lastGestureConfidence\":%.2f,\"gestureSource\":\"%s\","
                        + "\"crashes\":%s}",
                r.getSessionId(),
                escape(r.getPilotName()),
                escape(r.getStatus()),
                escape(r.getStartTime()),
                escape(r.getStopTime()),
                r.getDurationSeconds(),
                r.getDistanceTraveled(),
                r.getLevelsCompleted(),
                r.getCurrentAltitude(),
                r.getMaxAltitude(),
                r.getCurrentSpeed(),
                r.getMaxSpeed(),
                r.getCrashCount(),
                r.getSafeLandingsCount(),
                r.getLastPitchDeg(),
                r.getLastRollDeg(),
                toJson(r.getLandingAssessment()),
                escape(r.getLastGesture()),
                r.getLastGestureConfidence(),
                escape(r.getGestureSource()),
                crashesJson
        );
    }

    public static String toJson(List<FlightRecord> records) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < records.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(toJson(records.get(i)));
        }
        sb.append("]");
        return sb.toString();
    }

    /**
     * Parses flat JSON key-value fields into a String map (quotes stripped).
     */
    public static Map<String, String> parseObject(String json) {
        Map<String, String> map = new HashMap<>();
        if (json == null || json.isBlank()) {
            return map;
        }
        Matcher matcher = KEY_VALUE_PATTERN.matcher(json);
        while (matcher.find()) {
            String key = matcher.group(1);
            String val = matcher.group(2);
            if (val.startsWith("\"") && val.endsWith("\"") && val.length() >= 2) {
                val = val.substring(1, val.length() - 1).replace("\\\"", "\"");
            }
            map.put(key, val);
        }
        return map;
    }

    public static double parseDouble(Map<String, String> map, String key, double fallback) {
        String v = map.get(key);
        if (v == null || "null".equals(v)) return fallback;
        try {
            return Double.parseDouble(v);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public static long parseLong(Map<String, String> map, String key, long fallback) {
        String v = map.get(key);
        if (v == null || "null".equals(v)) return fallback;
        try {
            return Long.parseLong(v);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public static int parseInt(Map<String, String> map, String key, int fallback) {
        String v = map.get(key);
        if (v == null || "null".equals(v)) return fallback;
        try {
            return Integer.parseInt(v);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
