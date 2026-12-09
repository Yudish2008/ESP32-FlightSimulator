package com.yudish.flight.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.yudish.flight.ai.ESP32SerialParser;
import com.yudish.flight.ai.GestureClass;
import com.yudish.flight.ai.ThresholdGestureDetector;
import com.yudish.flight.model.FlightRecord;
import com.yudish.flight.model.GesturePrediction;
import com.yudish.flight.model.LandingAssessment;
import com.yudish.flight.rmi.FlightRMIServer;
import com.yudish.flight.rmi.FlightService;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.rmi.NotBoundException;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Executors;

/**
 * Pure Java Web Server (com.sun.net.httpserver.HttpServer) acting as the Java RMI Client.
 * Serves the web application UI and translates browser API requests directly into
 * Java RMI calls on FlightService (start, stop, crash, distance, height, levels, records).
 */
public class FlightWebServer {

    private final HttpServer server;
    private final FlightService rmiStub;
    private final ThresholdGestureDetector gestureDetector;
    private final ESP32SerialParser serialParser;

    public FlightWebServer(int httpPort, String rmiHost, int rmiPort)
            throws IOException, NotBoundException {

        // 1. Connect as an RMI Client to FlightRMIServer
        Registry registry = LocateRegistry.getRegistry(rmiHost, rmiPort);
        this.rmiStub = (FlightService) registry.lookup(FlightService.BINDING_NAME);
        System.out.println("[Web Server / RMI Client] Connected to rmi://" + rmiHost + ":" + rmiPort + "/" + FlightService.BINDING_NAME);

        // 2. Initialize deterministic MPU6050 tilt threshold detector
        this.gestureDetector = new ThresholdGestureDetector();
        this.serialParser = new ESP32SerialParser(gestureDetector);

        // 3. Create Java HttpServer
        this.server = HttpServer.create(new InetSocketAddress(httpPort), 0);
        this.server.setExecutor(Executors.newFixedThreadPool(8));
        registerRoutes();
    }

    private void registerRoutes() {
        server.createContext("/", this::handleRoot);
        server.createContext("/api/health", this::handleHealth);
        server.createContext("/api/flight/start", this::handleFlightStart);
        server.createContext("/api/flight/telemetry", this::handleFlightTelemetry);
        server.createContext("/api/flight/landing", this::handleFlightSafeLanding);
        server.createContext("/api/flight/crash", this::handleFlightCrash);
        server.createContext("/api/flight/stop", this::handleFlightStop);
        server.createContext("/api/flight/records", this::handleFlightRecords);
        server.createContext("/api/flight/record", this::handleFlightRecordById);
        server.createContext("/api/landing/predict", this::handleLandingPredict);
        server.createContext("/api/ai/predict", this::handleAiPredict);
    }

    public void start() {
        server.start();
        System.out.println("[Web Server] Listening at http://localhost:" + server.getAddress().getPort());
    }

    public void stop() {
        server.stop(0);
    }

    public int getPort() {
        return server.getAddress().getPort();
    }

    private void handleRoot(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }
        Path webFile = Path.of("src", "main", "resources", "web", "index.html");
        if (!Files.exists(webFile)) {
            sendHtml(exchange, 200, "<html><body><h1>Java RMI Flight Simulator Server Running</h1></body></html>");
            return;
        }
        byte[] html = Files.readAllBytes(webFile);
        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
        exchange.sendResponseHeaders(200, html.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(html);
        }
    }

    private void handleHealth(HttpExchange exchange) throws IOException {
        try {
            String rmiPing = rmiStub.ping();
            String json = String.format(
                    Locale.US,
                    "{\"status\":\"UP\",\"rmi\":\"%s\",\"tiltDetectorReady\":true,\"detectorMode\":\"THRESHOLD\"}",
                    JsonUtil.escape(rmiPing)
            );
            sendJson(exchange, 200, json);
        } catch (RemoteException e) {
            sendJson(exchange, 500, "{\"status\":\"RMI_ERROR\",\"error\":\"" + JsonUtil.escape(e.getMessage()) + "\"}");
        }
    }

    private void handleFlightStart(HttpExchange exchange) throws IOException {
        if (!requirePost(exchange)) return;
        try {
            Map<String, String> body = JsonUtil.parseObject(readBody(exchange));
            String pilotName = body.getOrDefault("pilotName", "Pilot");
            FlightRecord record = rmiStub.startFlight(pilotName);
            sendJson(exchange, 200, JsonUtil.toJson(record));
        } catch (Exception e) {
            sendJson(exchange, 500, "{\"error\":\"" + JsonUtil.escape(e.getMessage()) + "\"}");
        }
    }

    private void handleFlightTelemetry(HttpExchange exchange) throws IOException {
        if (!requirePost(exchange)) return;
        try {
            Map<String, String> body = JsonUtil.parseObject(readBody(exchange));
            long sessionId = JsonUtil.parseLong(body, "sessionId", -1L);
            if (sessionId <= 0) {
                sendJson(exchange, 400, "{\"error\":\"Missing or invalid sessionId\"}");
                return;
            }

            double distance = JsonUtil.parseDouble(body, "distanceTraveled", 0.0);
            double altitude = JsonUtil.parseDouble(body, "currentAltitude", 0.0);
            double terrainHeight = JsonUtil.parseDouble(body, "terrainHeight", 0.0);
            double speed = JsonUtil.parseDouble(body, "currentSpeed", 0.0);
            double pitchDeg = JsonUtil.parseDouble(body, "pitchDeg", 0.0);
            double rollDeg = JsonUtil.parseDouble(body, "rollDeg", 0.0);
            int levels = JsonUtil.parseInt(body, "levelsCompleted", 0);

            GesturePrediction gesture = resolveGesture(body);
            FlightRecord updated = rmiStub.updateTelemetryWithAttitude(
                    sessionId, distance, altitude, terrainHeight, speed, pitchDeg, rollDeg, levels, gesture
            );
            sendJson(exchange, 200, JsonUtil.toJson(updated));
        } catch (Exception e) {
            sendJson(exchange, 500, "{\"error\":\"" + JsonUtil.escape(e.getMessage()) + "\"}");
        }
    }

    private void handleFlightSafeLanding(HttpExchange exchange) throws IOException {
        if (!requirePost(exchange)) return;
        try {
            Map<String, String> body = JsonUtil.parseObject(readBody(exchange));
            long sessionId = JsonUtil.parseLong(body, "sessionId", -1L);
            if (sessionId <= 0) {
                sendJson(exchange, 400, "{\"error\":\"Missing or invalid sessionId\"}");
                return;
            }
            double pitchDeg = JsonUtil.parseDouble(body, "pitchDeg", 0.0);
            double rollDeg = JsonUtil.parseDouble(body, "rollDeg", 0.0);
            double speed = JsonUtil.parseDouble(body, "speed", 55.0);
            double distance = JsonUtil.parseDouble(body, "distanceTraveled", 0.0);

            FlightRecord updated = rmiStub.recordSafeLanding(sessionId, pitchDeg, rollDeg, speed, distance);
            sendJson(exchange, 200, JsonUtil.toJson(updated));
        } catch (Exception e) {
            sendJson(exchange, 500, "{\"error\":\"" + JsonUtil.escape(e.getMessage()) + "\"}");
        }
    }

    private void handleLandingPredict(HttpExchange exchange) throws IOException {
        if (!requirePost(exchange)) return;
        try {
            Map<String, String> body = JsonUtil.parseObject(readBody(exchange));
            double agl = JsonUtil.parseDouble(body, "altitudeAboveGround", 50.0);
            double speed = JsonUtil.parseDouble(body, "speed", 60.0);
            double pitchDeg = JsonUtil.parseDouble(body, "pitchDeg", 0.0);
            double rollDeg = JsonUtil.parseDouble(body, "rollDeg", 0.0);

            LandingAssessment assessment = rmiStub.predictLanding(agl, speed, pitchDeg, rollDeg);
            sendJson(exchange, 200, JsonUtil.toJson(assessment));
        } catch (Exception e) {
            sendJson(exchange, 500, "{\"error\":\"" + JsonUtil.escape(e.getMessage()) + "\"}");
        }
    }

    private void handleFlightCrash(HttpExchange exchange) throws IOException {
        if (!requirePost(exchange)) return;
        try {
            Map<String, String> body = JsonUtil.parseObject(readBody(exchange));
            long sessionId = JsonUtil.parseLong(body, "sessionId", -1L);
            if (sessionId <= 0) {
                sendJson(exchange, 400, "{\"error\":\"Missing or invalid sessionId\"}");
                return;
            }
            double altitude = JsonUtil.parseDouble(body, "altitude", 0.0);
            double distance = JsonUtil.parseDouble(body, "distanceTraveled", 0.0);
            String reason = body.getOrDefault("reason", "Terrain Impact");

            FlightRecord updated = rmiStub.recordCrash(sessionId, altitude, distance, reason);
            sendJson(exchange, 200, JsonUtil.toJson(updated));
        } catch (Exception e) {
            sendJson(exchange, 500, "{\"error\":\"" + JsonUtil.escape(e.getMessage()) + "\"}");
        }
    }

    private void handleFlightStop(HttpExchange exchange) throws IOException {
        if (!requirePost(exchange)) return;
        try {
            Map<String, String> body = JsonUtil.parseObject(readBody(exchange));
            long sessionId = JsonUtil.parseLong(body, "sessionId", -1L);
            if (sessionId <= 0) {
                sendJson(exchange, 400, "{\"error\":\"Missing or invalid sessionId\"}");
                return;
            }
            String finalStatus = body.getOrDefault("finalStatus", "STOPPED");
            FlightRecord stopped = rmiStub.stopFlight(sessionId, finalStatus);
            sendJson(exchange, 200, JsonUtil.toJson(stopped));
        } catch (Exception e) {
            sendJson(exchange, 500, "{\"error\":\"" + JsonUtil.escape(e.getMessage()) + "\"}");
        }
    }

    private void handleFlightRecords(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }
        try {
            List<FlightRecord> records = rmiStub.getAllFlightRecords();
            sendJson(exchange, 200, JsonUtil.toJson(records));
        } catch (Exception e) {
            sendJson(exchange, 500, "{\"error\":\"" + JsonUtil.escape(e.getMessage()) + "\"}");
        }
    }

    private void handleFlightRecordById(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }
        try {
            String query = exchange.getRequestURI().getQuery();
            long id = -1L;
            if (query != null && query.startsWith("id=")) {
                id = Long.parseLong(query.substring(3).split("&")[0]);
            }
            if (id <= 0) {
                sendJson(exchange, 400, "{\"error\":\"Provide ?id=<sessionId>\"}");
                return;
            }
            FlightRecord record = rmiStub.getFlightRecord(id);
            sendJson(exchange, 200, JsonUtil.toJson(record));
        } catch (Exception e) {
            sendJson(exchange, 500, "{\"error\":\"" + JsonUtil.escape(e.getMessage()) + "\"}");
        }
    }

    private void handleAiPredict(HttpExchange exchange) throws IOException {
        if (!requirePost(exchange)) return;
        try {
            Map<String, String> body = JsonUtil.parseObject(readBody(exchange));
            GesturePrediction prediction = resolveGesture(body);
            sendJson(exchange, 200, JsonUtil.toJson(prediction));
        } catch (Exception e) {
            sendJson(exchange, 400, "{\"error\":\"" + JsonUtil.escape(e.getMessage()) + "\"}");
        }
    }

    private GesturePrediction resolveGesture(Map<String, String> body) {
        if (body.containsKey("serialLine")) {
            Optional<GesturePrediction> parsed = serialParser.parseLine(body.get("serialLine"));
            if (parsed.isPresent()) {
                return parsed.get();
            }
        }
        if (body.containsKey("ax") && body.containsKey("ay") && body.containsKey("az")) {
            double[] imu = new double[]{
                    JsonUtil.parseDouble(body, "ax", 0.0),
                    JsonUtil.parseDouble(body, "ay", 0.0),
                    JsonUtil.parseDouble(body, "az", 1.0),
                    JsonUtil.parseDouble(body, "gx", 0.0),
                    JsonUtil.parseDouble(body, "gy", 0.0),
                    JsonUtil.parseDouble(body, "gz", 0.0)
            };
            return gestureDetector.detect(imu);
        }
        if (body.containsKey("gestureHint")) {
            GestureClass gc = GestureClass.fromLabel(body.get("gestureHint"));
            double[] sample = gestureDetector.imuForGesture(gc);
            return gestureDetector.detect(sample);
        }
        String label = body.getOrDefault("gesture", "NEUTRAL");
        double conf = JsonUtil.parseDouble(body, "confidence", 99.0);
        String source = body.getOrDefault("source", ThresholdGestureDetector.SOURCE_NAME);
        return new GesturePrediction(
                GestureClass.fromLabel(label).getLabel(),
                conf,
                source,
                Instant.now().toString()
        );
    }

    private boolean requirePost(HttpExchange exchange) throws IOException {
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 204, "");
            return false;
        }
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, "{\"error\":\"POST required\"}");
            return false;
        }
        return true;
    }

    private String readBody(HttpExchange exchange) throws IOException {
        try (InputStream is = exchange.getRequestBody()) {
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length > 0) {
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        }
    }

    private void sendHtml(HttpExchange exchange, int status, String html) throws IOException {
        byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    /**
     * Boots the embedded Java RMI server (port 1099) and launches the web UI on http://localhost:8080.
     */
    public static void main(String[] args) throws Exception {
        int httpPort = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
        FlightRMIServer.startServer(FlightService.DEFAULT_PORT);
        FlightWebServer webServer = new FlightWebServer(httpPort, "localhost", FlightService.DEFAULT_PORT);
        webServer.start();
        System.out.println("Open http://localhost:" + webServer.getPort() + " in your browser.");
        Thread.currentThread().join();
    }
}
