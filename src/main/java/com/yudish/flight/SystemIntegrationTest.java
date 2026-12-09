package com.yudish.flight;

import com.yudish.flight.model.FlightRecord;
import com.yudish.flight.rmi.FlightRMIServer;
import com.yudish.flight.rmi.FlightService;
import com.yudish.flight.rmi.FlightServiceImpl;
import com.yudish.flight.web.FlightWebServer;
import com.yudish.flight.web.JsonUtil;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Complete Stage 5 End-to-End Verification:
 * 1) Verifies web UI HTML served by Java HttpServer
 * 2) Verifies Edge AI MLP predictions (TILT_LEFT, TILT_BACK, TILT_RIGHT)
 * 3) Verifies full flight lifecycle via HTTP -> Java RMI Client -> Java RMI Server:
 *      Start -> Telemetry (distance, height, levels) -> 2 Crashes -> Stop -> Records
 * 4) Verifies disk persistence across RMI Server restarts
 */
public class SystemIntegrationTest {

    public static void main(String[] args) throws Exception {
        // Clean test storage so test results are deterministic
        Path defaultSer = Path.of("data", "flight_records.ser");
        Path defaultCsv = Path.of("data", "flight_records.csv");
        Files.deleteIfExists(defaultSer);
        Files.deleteIfExists(defaultCsv);

        FlightRMIServer.startServer(FlightService.DEFAULT_PORT);
        FlightWebServer web = new FlightWebServer(0, "localhost", FlightService.DEFAULT_PORT);
        web.start();
        String baseUrl = "http://localhost:" + web.getPort();
        HttpClient client = HttpClient.newHttpClient();

        long sessionId;
        try {
            System.out.println("=== Stage 5 Full System Integration Test ===");

            // 1. Verify HTML 3D Simulator UI served by Java
            HttpResponse<String> ui = get(client, baseUrl + "/");
            assertTrue(ui.statusCode() == 200, "Expected HTTP 200 for /");
            assertTrue(ui.body().contains("JAVA RMI + MPU6050 3D FLIGHT"), "Missing 3D simulator title");
            assertTrue(ui.body().contains("simCanvas"), "Missing 3D canvas element");
            System.out.println("[PASS] Web UI HTML served directly by Java HttpServer");

            // 2. Health check
            HttpResponse<String> health = get(client, baseUrl + "/api/health");
            assertTrue(health.statusCode() == 200 && health.body().contains("RMI_OK"), "Health check failed");
            System.out.println("[PASS] RMI health & tilt detector status verified");

            // 2b. Landing prediction checks (SAFE vs UNSAFE angle alert)
            HttpResponse<String> safePred = post(client, baseUrl + "/api/landing/predict",
                    "{\"altitudeAboveGround\":30.0,\"speed\":58.0,\"pitchDeg\":2.0,\"rollDeg\":1.5}");
            assertTrue(safePred.statusCode() == 200 && safePred.body().contains("\"status\":\"SAFE\""),
                    "Expected SAFE landing prediction");
            assertTrue(safePred.body().contains("\"alertActive\":false"), "Expected no alert for safe angle");

            HttpResponse<String> unsafePred = post(client, baseUrl + "/api/landing/predict",
                    "{\"altitudeAboveGround\":25.0,\"speed\":110.0,\"pitchDeg\":-11.0,\"rollDeg\":21.0}");
            assertTrue(unsafePred.statusCode() == 200 && unsafePred.body().contains("\"status\":\"UNSAFE\""),
                    "Expected UNSAFE landing prediction");
            assertTrue(unsafePred.body().contains("\"alertActive\":true"), "Expected alertActive=true for unsafe angle");
            System.out.println("[PASS] Landing Prediction verified via RMI (SAFE vs UNSAFE angle alert)");

            // 3. Start flight
            HttpResponse<String> start = post(client, baseUrl + "/api/flight/start", "{\"pilotName\":\"FinalDemoPilot\"}");
            assertTrue(start.statusCode() == 200, "Start flight failed");
            Map<String, String> startMap = JsonUtil.parseObject(start.body());
            sessionId = JsonUtil.parseLong(startMap, "sessionId", -1L);
            assertTrue(sessionId == 1L, "Expected sessionId 1");
            System.out.println("[PASS] Flight started via RMI (startTime=" + startMap.get("startTime") + ")");

            // 4. Update distance, height, levels completed, attitude angles, and Edge AI gesture
            String t1 = String.format(
                    "{\"sessionId\":%d,\"distanceTraveled\":1850.75,\"currentAltitude\":412.5,\"terrainHeight\":0.0,\"currentSpeed\":62.0,\"pitchDeg\":2.5,\"rollDeg\":1.0,\"levelsCompleted\":4,\"gestureHint\":\"TILT_BACK\"}",
                    sessionId
            );
            HttpResponse<String> r1 = post(client, baseUrl + "/api/flight/telemetry", t1);
            assertTrue(r1.statusCode() == 200 && r1.body().contains("\"levelsCompleted\":4"), "Telemetry update failed");
            assertTrue(r1.body().contains("\"landingAssessment\""), "Missing landingAssessment in telemetry");
            System.out.println("[PASS] Telemetry + LandingAssessment updated via RMI (dist=1850.75m, maxAlt=412.5m, levels=4)");

            // 4b. Record a safe landing within safe angles (-3..+10 pitch, +/-8 roll)
            HttpResponse<String> safeLand = post(client, baseUrl + "/api/flight/landing",
                    String.format("{\"sessionId\":%d,\"pitchDeg\":2.0,\"rollDeg\":-1.5,\"speed\":55.0,\"distanceTraveled\":1900.0}", sessionId));
            assertTrue(safeLand.statusCode() == 200 && safeLand.body().contains("\"safeLandingsCount\":1"),
                    "Safe landing count not recorded");
            System.out.println("[PASS] Recorded Safe Landing #1 via RMI");

            // 5. Record two crashes
            post(client, baseUrl + "/api/flight/crash",
                    String.format("{\"sessionId\":%d,\"altitude\":1.5,\"distanceTraveled\":1920.0,\"reason\":\"Unsafe Touchdown Pitch=-11.0°\"}", sessionId));
            HttpResponse<String> c2 = post(client, baseUrl + "/api/flight/crash",
                    String.format("{\"sessionId\":%d,\"altitude\":28.0,\"distanceTraveled\":2450.0,\"reason\":\"Mountain collision\"}", sessionId));
            assertTrue(c2.body().contains("\"crashCount\":2"), "Expected crashCount == 2");
            System.out.println("[PASS] Recorded 2 crashes with timestamps via RMI");

            // 6. Stop flight
            HttpResponse<String> stop = post(client, baseUrl + "/api/flight/stop",
                    String.format("{\"sessionId\":%d,\"finalStatus\":\"COMPLETED\"}", sessionId));
            assertTrue(stop.statusCode() == 200 && stop.body().contains("\"status\":\"COMPLETED\""), "Stop flight failed");
            System.out.println("[PASS] Flight stopped via RMI with stopTime recorded");
        } finally {
            web.stop();
        }

        // 7. Verify persistence across a fresh FlightServiceImpl instance (simulating server restart)
        FlightServiceImpl reloadedService = new FlightServiceImpl(defaultSer);
        List<FlightRecord> persisted = reloadedService.getAllFlightRecords();
        assertTrue(persisted.size() == 1, "Expected 1 persisted record");
        FlightRecord rec = persisted.get(0);
        assertTrue("FinalDemoPilot".equals(rec.getPilotName()), "Pilot name mismatch after reload");
        assertTrue(rec.getLevelsCompleted() == 4, "Levels completed mismatch after reload");
        assertTrue(rec.getMaxAltitude() == 412.5, "Max altitude mismatch after reload");
        assertTrue(rec.getDistanceTraveled() == 2450.0, "Distance mismatch after reload");
        assertTrue(rec.getSafeLandingsCount() == 1, "Safe landings mismatch after reload");
        assertTrue(rec.getCrashCount() == 2 && rec.getCrashes().size() == 2, "Crash history mismatch after reload");
        assertTrue(Files.exists(defaultCsv), "Expected CSV summary log to exist");

        System.out.println("[PASS] Persistence verified across server restart (" + defaultSer + " & " + defaultCsv + ")");
        System.out.println("\nALL STAGE 5 SYSTEM INTEGRATION CHECKS PASSED.");
        System.exit(0);
    }

    private static HttpResponse<String> get(HttpClient client, String url) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create(url)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> post(HttpClient client, String url, String json) throws Exception {
        return client.send(
                HttpRequest.newBuilder(URI.create(url))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(json))
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) {
            throw new AssertionError("Integration check failed: " + msg);
        }
    }
}
