package com.yudish.flight.ai;

import com.yudish.flight.model.GesturePrediction;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Pure Java + Windows Native Serial Bridge for ESP32 + MPU6050 over USB (115200 baud).
 * Uses built-in Windows .NET System.IO.Ports.SerialPort so no extra native JARs are required.
 */
public class ESP32SerialBridge {

    private static final Pattern VALID_COM_PORT = Pattern.compile("^COM\\d{1,3}$", Pattern.CASE_INSENSITIVE);

    private final ESP32SerialParser parser;
    private final AtomicBoolean connected = new AtomicBoolean(false);
    private Process serialProcess;
    private Thread readerThread;
    private String activePort = "";

    public ESP32SerialBridge(ThresholdGestureDetector detector) {
        this.parser = new ESP32SerialParser(detector);
    }

    /**
     * Scans available Windows COM ports.
     */
    public List<String> scanPorts() {
        List<String> ports = new ArrayList<>();
        try {
            ProcessBuilder pb = new ProcessBuilder(
                    "powershell", "-NoProfile", "-Command",
                    "[System.IO.Ports.SerialPort]::GetPortNames() | Sort-Object"
            );
            Process p = pb.start();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    String trimmed = line.trim();
                    if (VALID_COM_PORT.matcher(trimmed).matches()) {
                        ports.add(trimmed.toUpperCase());
                    }
                }
            }
            p.waitFor();
        } catch (Exception ignored) {
        }
        return ports;
    }

    /**
     * Opens the given COM port at 115200 baud and streams lines in real time.
     */
    public synchronized void connect(
            String portName,
            Consumer<String> rawLineListener,
            Consumer<GesturePrediction> gestureListener,
            Consumer<String> buttonCommandListener,
            Consumer<String> errorListener
    ) {
        disconnect();

        if (portName == null || !VALID_COM_PORT.matcher(portName.trim()).matches()) {
            errorListener.accept("Invalid COM port name: " + portName);
            return;
        }
        String cleanPort = portName.trim().toUpperCase();

        // PowerShell loop reading lines from SerialPort until process terminates
        String psScript = String.join("; ",
                "try {",
                "  $sp = New-Object System.IO.Ports.SerialPort '" + cleanPort + "', 115200, 'None', 8, 'One'",
                "  $sp.ReadTimeout = 500",
                "  $sp.Open()",
                "  [Console]::Out.WriteLine('ESP32_PORT_OPEN:" + cleanPort + "')",
                "  [Console]::Out.Flush()",
                "  while ($sp.IsOpen) { try { $line = $sp.ReadLine(); if ($line) { [Console]::Out.WriteLine($line.Trim()); [Console]::Out.Flush() } } catch [System.TimeoutException] { } }",
                "} catch {",
                "  [Console]::Out.WriteLine('ESP32_ERROR:' + $_.Exception.Message)",
                "  [Console]::Out.Flush()",
                "  exit 1",
                "}"
        );

        try {
            ProcessBuilder pb = new ProcessBuilder("powershell", "-NoProfile", "-Command", psScript);
            pb.redirectErrorStream(true);
            serialProcess = pb.start();
            connected.set(true);
            activePort = cleanPort;

            readerThread = new Thread(() -> {
                boolean reportedError = false;
                try (BufferedReader br = new BufferedReader(
                        new InputStreamReader(serialProcess.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while (connected.get() && (line = br.readLine()) != null) {
                        String trimmed = line.trim();
                        if (trimmed.isEmpty()) continue;
                        if (trimmed.startsWith("ESP32_ERROR:")) {
                            reportedError = true;
                            errorListener.accept(trimmed.substring("ESP32_ERROR:".length()).trim());
                            break;
                        }
                        rawLineListener.accept(trimmed);
                        dispatchLine(trimmed, gestureListener, buttonCommandListener);
                    }
                } catch (Exception ex) {
                    if (connected.get() && !reportedError) {
                        reportedError = true;
                        errorListener.accept("Serial read error: " + ex.getMessage());
                    }
                } finally {
                    boolean wasUnexpected = connected.getAndSet(false) && !reportedError;
                    activePort = "";
                    if (wasUnexpected) {
                        errorListener.accept("Serial port " + cleanPort + " closed.");
                    }
                }
            }, "esp32-serial-reader");
            readerThread.setDaemon(true);
            readerThread.start();
        } catch (Exception ex) {
            connected.set(false);
            errorListener.accept("Failed to open " + cleanPort + ": " + ex.getMessage());
        }
    }

    /**
     * Processes a single serial payload (usable both for live ESP32 and simulated packets).
     */
    public void dispatchLine(
            String trimmedLine,
            Consumer<GesturePrediction> gestureListener,
            Consumer<String> buttonCommandListener
    ) {
        if (trimmedLine.startsWith("CMD:")) {
            buttonCommandListener.accept(trimmedLine.substring("CMD:".length()).trim());
            return;
        }
        Optional<GesturePrediction> pred = parser.parseLine(trimmedLine);
        pred.ifPresent(gestureListener);
    }

    public synchronized void disconnect() {
        connected.set(false);
        activePort = "";
        if (serialProcess != null) {
            serialProcess.destroyForcibly();
            serialProcess = null;
        }
        if (readerThread != null) {
            readerThread.interrupt();
            readerThread = null;
        }
    }

    public boolean isConnected() {
        return connected.get();
    }

    public String getActivePort() {
        return activePort;
    }

    public List<String> getWiringGuideLines() {
        List<String> lines = new ArrayList<>();
        lines.add("MPU6050 VCC  -> ESP32 3.3V");
        lines.add("MPU6050 GND  -> ESP32 GND");
        lines.add("MPU6050 SDA  -> ESP32 GPIO 21");
        lines.add("MPU6050 SCL  -> ESP32 GPIO 22");
        lines.add("Button 1 (Speed +) -> ESP32 GPIO 12 (to GND)");
        lines.add("Button 2 (Speed -) -> ESP32 GPIO 13 (to GND)");
        lines.add("Button 3 (Reset)   -> ESP32 GPIO 14 (to GND)");
        return Collections.unmodifiableList(lines);
    }
}
