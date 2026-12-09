package com.yudish.flight.web;

import com.yudish.flight.rmi.FlightRMIServer;
import com.yudish.flight.rmi.FlightService;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;

/**
 * Stage 3 Verification Test:
 * Starts FlightRMIServer + FlightWebServer (RMI Client) and issues real HTTP calls
 * to confirm that every web endpoint triggers Java RMI and returns accurate JSON.
 */
public class WebRMIIntegrationTest {

    public static void main(String[] args) throws Exception {
        FlightRMIServer.startServer(FlightService.DEFAULT_PORT);

        // Bind HTTP server on ephemeral port 0 to avoid port conflicts
        FlightWebServer web = new FlightWebServer(0, "localhost", FlightService.DEFAULT_PORT);
        web.start();
        String baseUrl = "http://localhost:" + web.getPort();
        HttpClient client = HttpClient.newHttpClient();

        try {
            System.out.println("--- Stage 3 Java Web Server (RMI Client) Verification ---");

            // 1. Health endpoint (calls rmi.ping())
            HttpResponse<String> health = get(client, baseUrl + "/api/health");
            assertStatus(health, 200);
            System.out.println("GET /api/health -> " + health.body());
            if (!health.body().contains("RMI_OK")) {
                throw new AssertionError("Expected RMI_OK in health response");
            }

            // 2. Start flight (calls rmi.startFlight)
            HttpResponse<String> start = post(client, baseUrl + "/api/flight/start", "{\"pilotName\":\"WebPilot\"}");
            assertStatus(start, 200);
            Map<String, String> startMap = JsonUtil.parseObject(start.body());
            long sessionId = JsonUtil.parseLong(startMap, "sessionId", -1L);
            if (sessionId <= 0) throw new AssertionError("Invalid sessionId returned");
            System.out.println("POST /api/flight/start -> sessionId=" + sessionId + ", startTime=" + startMap.get("startTime"));

            // 3. Edge AI prediction via HTTP
            HttpResponse<String> ai = post(client, baseUrl + "/api/ai/predict", "{\"gestureHint\":\"TILT_RIGHT\"}");
            assertStatus(ai, 200);
            System.out.println("POST /api/ai/predict -> " + ai.body());
            if (!ai.body().contains("TILT_RIGHT")) {
                throw new AssertionError("Expected TILT_RIGHT prediction");
            }

            // 4. Update telemetry (distance, height, level completed) via HTTP -> RMI
            String telemetryBody = String.format(
                    "{\"sessionId\":%d,\"distanceTraveled\":925.5,\"currentAltitude\":240.0,\"currentSpeed\":175.0,\"levelsCompleted\":2,\"gestureHint\":\"TILT_BACK\"}",
                    sessionId
            );
            HttpResponse<String> telemetry = post(client, baseUrl + "/api/flight/telemetry", telemetryBody);
            assertStatus(telemetry, 200);
            System.out.println("POST /api/flight/telemetry -> " + telemetry.body());

            // 5. Record crash via HTTP -> RMI
            String crashBody = String.format(
                    "{\"sessionId\":%d,\"altitude\":4.5,\"distanceTraveled\":1040.0,\"reason\":\"Mountain ridge impact\"}",
                    sessionId
            );
            HttpResponse<String> crash = post(client, baseUrl + "/api/flight/crash", crashBody);
            assertStatus(crash, 200);
            if (!crash.body().contains("\"crashCount\":1")) {
                throw new AssertionError("Expected crashCount:1");
            }
            System.out.println("POST /api/flight/crash -> crashCount=1 recorded via RMI");

            // 6. Stop flight via HTTP -> RMI
            HttpResponse<String> stop = post(client, baseUrl + "/api/flight/stop",
                    String.format("{\"sessionId\":%d,\"finalStatus\":\"COMPLETED\"}", sessionId));
            assertStatus(stop, 200);
            System.out.println("POST /api/flight/stop -> " + stop.body());

            // 7. Fetch all RMI flight records via HTTP
            HttpResponse<String> records = get(client, baseUrl + "/api/flight/records");
            assertStatus(records, 200);
            System.out.println("GET /api/flight/records -> " + records.body());
            if (!records.body().contains("WebPilot") || !records.body().contains("\"levelsCompleted\":2")) {
                throw new AssertionError("Expected WebPilot record with levelsCompleted:2");
            }

            System.out.println("\nALL STAGE 3 WEB-TO-RMI CHECKS PASSED.");
        } finally {
            web.stop();
        }
        System.exit(0);
    }

    private static HttpResponse<String> get(HttpClient client, String url) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).GET().build();
        return client.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> post(HttpClient client, String url, String json) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        return client.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private static void assertStatus(HttpResponse<String> res, int expected) {
        if (res.statusCode() != expected) {
            throw new AssertionError("Expected HTTP " + expected + " got " + res.statusCode() + ": " + res.body());
        }
    }
}
