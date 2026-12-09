package com.yudish.flight.fx;

import com.yudish.flight.model.LandingAssessment;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.shape.ArcType;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;

/**
 * Glass Cockpit HUD drawn directly on a transparent JavaFX Canvas overlaid on the 3D SubScene.
 * Renders an Artificial Horizon with Safe Landing Pitch/Roll zones, Compass Strip,
 * Speed & Altitude Tapes, Sink Rate indicator, and Next-Ring guidance.
 */
public class CockpitHudOverlay extends Canvas {

    private static final Font FONT_MONO_SM = Font.font("Consolas", FontWeight.BOLD, 11);
    private static final Font FONT_MONO_MD = Font.font("Consolas", FontWeight.BOLD, 13);
    private static final Font FONT_MONO_LG = Font.font("Consolas", FontWeight.BOLD, 16);

    public CockpitHudOverlay() {
        setMouseTransparent(true);
    }

    public void render(
            double speed,
            double agl,
            double sinkRate,
            double headingDeg,
            double pitchDeg,
            double rollDeg,
            int levelsCompleted,
            double distanceTraveled,
            double nextRingDist,
            String gesture,
            String cameraModeLabel,
            boolean flying,
            LandingAssessment assessment
    ) {
        double w = getWidth();
        double h = getHeight();
        if (w <= 10 || h <= 10) return;

        GraphicsContext gc = getGraphicsContext2D();
        gc.clearRect(0, 0, w, h);

        String safetyStatus = assessment != null ? assessment.getStatus() : "SAFE";
        Color statusColor = switch (safetyStatus) {
            case "UNSAFE" -> Color.web("#ef4444");
            case "CAUTION" -> Color.web("#f59e0b");
            default -> Color.web("#22c55e");
        };

        drawCompassBar(gc, w, headingDeg, nextRingDist, cameraModeLabel);
        drawSpeedTape(gc, h, speed);
        drawAltitudeTape(gc, w, h, agl, sinkRate);
        drawArtificialHorizon(gc, h, pitchDeg, rollDeg, statusColor, safetyStatus);
        drawTopRightSummary(gc, w, levelsCompleted, distanceTraveled, gesture, flying);
    }

    private void drawCompassBar(
            GraphicsContext gc, double w,
            double headingDeg, double nextRingDist, String cameraLabel
    ) {
        double cx = w * 0.5;
        double barW = 280;
        double x0 = cx - barW * 0.5;

        gc.setFill(Color.color(0.03, 0.06, 0.12, 0.78));
        gc.fillRoundRect(x0, 12, barW, 46, 10, 10);
        gc.setStroke(Color.color(0.0, 0.78, 1.0, 0.45));
        gc.setLineWidth(1.2);
        gc.strokeRoundRect(x0, 12, barW, 46, 10, 10);

        gc.setTextAlign(TextAlignment.CENTER);
        gc.setFont(FONT_MONO_MD);
        gc.setFill(Color.web("#00c8ff"));
        gc.fillText(String.format("HDG %03.0f\u00B0  |  %s", headingDeg, cameraLabel), cx, 31);

        gc.setFont(FONT_MONO_SM);
        gc.setFill(Color.web("#cbd5e1"));
        String ringTxt = nextRingDist >= 0
                ? String.format("NEXT RING: %.0f m", nextRingDist)
                : "ALL RINGS CLEARED";
        gc.fillText(ringTxt, cx, 49);
    }

    private void drawSpeedTape(GraphicsContext gc, double h, double speed) {
        double x = 16;
        double y = h * 0.28;
        double boxW = 92;
        double boxH = 148;

        gc.setFill(Color.color(0.03, 0.06, 0.12, 0.76));
        gc.fillRoundRect(x, y, boxW, boxH, 10, 10);
        gc.setStroke(Color.color(0.0, 0.78, 1.0, 0.4));
        gc.strokeRoundRect(x, y, boxW, boxH, 10, 10);

        gc.setTextAlign(TextAlignment.LEFT);
        gc.setFont(FONT_MONO_SM);
        gc.setFill(Color.web("#94a3b8"));
        gc.fillText("AIRSPEED", x + 10, y + 20);

        gc.setFont(FONT_MONO_LG);
        boolean safeSpeed = speed >= 35 && speed <= 85;
        gc.setFill(speed > 105 ? Color.web("#ef4444") : safeSpeed ? Color.web("#22c55e") : Color.web("#00c8ff"));
        gc.fillText(String.format("%.1f", speed), x + 10, y + 46);

        gc.setFont(FONT_MONO_SM);
        gc.setFill(Color.web("#cbd5e1"));
        gc.fillText("m/s", x + 10, y + 63);

        // Speed bar with green safe landing band (35-85 m/s out of 180)
        double barX = x + 12;
        double barY = y + 76;
        double barH = 58;
        gc.setFill(Color.web("#0f172a"));
        gc.fillRect(barX, barY, 14, barH);

        double safeTop = barY + barH * (1.0 - 85.0 / 180.0);
        double safeBot = barY + barH * (1.0 - 35.0 / 180.0);
        gc.setFill(Color.color(0.13, 0.77, 0.37, 0.35));
        gc.fillRect(barX, safeTop, 14, safeBot - safeTop);

        double fillH = barH * Math.min(1.0, Math.max(0.0, speed / 180.0));
        gc.setFill(Color.web("#00c8ff"));
        gc.fillRect(barX + 3, barY + barH - fillH, 8, fillH);

        gc.setFill(Color.web("#94a3b8"));
        gc.fillText("SAFE:", x + 34, barY + 18);
        gc.setFill(Color.web("#22c55e"));
        gc.fillText("35-85", x + 34, barY + 34);
    }

    private void drawAltitudeTape(GraphicsContext gc, double w, double h, double agl, double sinkRate) {
        double boxW = 108;
        double boxH = 148;
        double x = w - boxW - 16;
        double y = h * 0.28;

        gc.setFill(Color.color(0.03, 0.06, 0.12, 0.76));
        gc.fillRoundRect(x, y, boxW, boxH, 10, 10);
        gc.setStroke(Color.color(0.0, 0.78, 1.0, 0.4));
        gc.strokeRoundRect(x, y, boxW, boxH, 10, 10);

        gc.setTextAlign(TextAlignment.LEFT);
        gc.setFont(FONT_MONO_SM);
        gc.setFill(Color.web("#94a3b8"));
        gc.fillText("ALT (AGL)", x + 10, y + 20);

        gc.setFont(FONT_MONO_LG);
        gc.setFill(agl < 20 ? Color.web("#f59e0b") : Color.web("#00c8ff"));
        gc.fillText(String.format("%.1f m", agl), x + 10, y + 46);

        gc.setFont(FONT_MONO_SM);
        gc.setFill(Color.web("#94a3b8"));
        gc.fillText("SINK RATE", x + 10, y + 76);

        Color sinkColor = sinkRate > 9.5 ? Color.web("#ef4444")
                : sinkRate > 6.0 ? Color.web("#f59e0b")
                : Color.web("#22c55e");
        gc.setFont(FONT_MONO_MD);
        gc.setFill(sinkColor);
        gc.fillText(String.format("%+.1f m/s", -sinkRate), x + 10, y + 98);

        gc.setFont(FONT_MONO_SM);
        gc.setFill(Color.web("#94a3b8"));
        gc.fillText("SAFE <= 6.0", x + 10, y + 124);
    }

    private void drawArtificialHorizon(
            GraphicsContext gc, double h,
            double pitchDeg, double rollDeg,
            Color statusColor, String safetyStatus
    ) {
        double radius = 64;
        double cx = 16 + radius;
        double cy = h - radius - 22;

        // Outer glass bezel
        gc.setFill(Color.color(0.03, 0.06, 0.12, 0.82));
        gc.fillOval(cx - radius - 6, cy - radius - 6, (radius + 6) * 2, (radius + 6) * 2);

        gc.save();
        gc.beginPath();
        gc.arc(cx, cy, radius, radius, 0, 360);
        gc.clip();

        // Rotate and shift sky/ground by aircraft roll & pitch
        gc.translate(cx, cy);
        gc.rotate(-rollDeg);
        double pitchOffset = pitchDeg * 2.1;

        gc.setFill(Color.web("#0369a1"));
        gc.fillRect(-radius * 2, -radius * 2 + pitchOffset, radius * 4, radius * 2);

        gc.setFill(Color.web("#3f2e1d"));
        gc.fillRect(-radius * 2, pitchOffset, radius * 4, radius * 2);

        // Safe Landing Pitch Band (-3 to +10 deg) shaded lightly
        double safePitchTop = pitchOffset - 10.0 * 2.1;
        double safePitchBot = pitchOffset - (-3.0) * 2.1;
        gc.setFill(Color.color(0.13, 0.77, 0.37, 0.25));
        gc.fillRect(-radius, safePitchTop, radius * 2, safePitchBot - safePitchTop);

        // Horizon line & pitch ladder
        gc.setStroke(Color.WHITE);
        gc.setLineWidth(1.8);
        gc.strokeLine(-radius, pitchOffset, radius, pitchOffset);

        gc.setLineWidth(1.0);
        for (int p : new int[]{-10, -3, 10}) {
            double py = pitchOffset - p * 2.1;
            gc.setStroke(p == -3 || p == 10 ? Color.web("#22c55e") : Color.WHITE);
            gc.strokeLine(-22, py, 22, py);
        }
        gc.restore();

        // Safe Roll Arc (+/- 8 deg) at top of instrument
        gc.setStroke(Color.web("#22c55e"));
        gc.setLineWidth(3.0);
        gc.strokeArc(cx - radius, cy - radius, radius * 2, radius * 2, 90 - 8, 16, ArcType.OPEN);

        // Outer status ring
        gc.setStroke(statusColor);
        gc.setLineWidth(2.6);
        gc.strokeOval(cx - radius, cy - radius, radius * 2, radius * 2);

        // Fixed aircraft nose reticle
        gc.setStroke(Color.web("#facc15"));
        gc.setLineWidth(2.4);
        gc.strokeLine(cx - 24, cy, cx - 8, cy);
        gc.strokeLine(cx + 8, cy, cx + 24, cy);
        gc.strokeOval(cx - 4, cy - 4, 8, 8);

        // Text readout beside horizon
        double tx = cx + radius + 14;
        gc.setTextAlign(TextAlignment.LEFT);
        gc.setFont(FONT_MONO_SM);
        gc.setFill(statusColor);
        gc.fillText("ATTITUDE: " + safetyStatus, tx, cy - 22);
        gc.setFill(Color.WHITE);
        gc.fillText(String.format("PITCH: %+5.1f\u00B0 (Safe -3..+10)", pitchDeg), tx, cy - 2);
        gc.fillText(String.format("ROLL : %+5.1f\u00B0 (Safe +/-8)", rollDeg), tx, cy + 16);
    }

    private void drawTopRightSummary(
            GraphicsContext gc, double w,
            int levels, double distance, String gesture, boolean flying
    ) {
        double boxW = 196;
        double x = w - boxW - 14;
        gc.setFill(Color.color(0.03, 0.06, 0.12, 0.78));
        gc.fillRoundRect(x, 12, boxW, 82, 10, 10);
        gc.setStroke(Color.color(0.0, 0.78, 1.0, 0.4));
        gc.strokeRoundRect(x, 12, boxW, 82, 10, 10);

        gc.setTextAlign(TextAlignment.LEFT);
        gc.setFont(FONT_MONO_SM);
        gc.setFill(flying ? Color.web("#22c55e") : Color.web("#94a3b8"));
        gc.fillText(flying ? "● FLIGHT ACTIVE (RMI)" : "○ STANDBY", x + 12, 30);

        gc.setFill(Color.WHITE);
        gc.fillText(String.format("LEVELS: %d   DIST: %.0fm", levels, distance), x + 12, 50);

        gc.setFill(Color.web("#00c8ff"));
        gc.fillText("TILT GESTURE: " + gesture, x + 12, 70);
    }
}
