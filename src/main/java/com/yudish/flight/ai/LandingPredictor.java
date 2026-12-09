package com.yudish.flight.ai;

import com.yudish.flight.model.LandingAssessment;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Predicts aircraft landing safety and alerts on unsafe pitch, roll, speed, or sink-rate conditions.
 *
 * Safe Landing Angle Envelope:
 *   - Pitch Angle : -3.0 deg to +10.0 deg (gentle flare up to +10 deg; < -3 deg risks nose strike)
 *   - Roll Angle  : -8.0 deg to +8.0 deg  (wings level; > 8 deg risks wingtip strike)
 *   - Speed       : 35 to 85 m/s
 *   - Sink Rate   : <= 6.0 m/s
 */
public final class LandingPredictor {

    private LandingPredictor() {}

    public static LandingAssessment assess(
            double altitudeAboveGround,
            double speed,
            double pitchDeg,
            double rollDeg
    ) {
        double agl = Math.max(0.0, altitudeAboveGround);
        // Positive sinkRate means aircraft is descending toward terrain
        double sinkRate = -Math.sin(Math.toRadians(pitchDeg)) * speed;
        double timeToTouchdown = sinkRate > 0.25 ? (agl / sinkRate) : -1.0;

        List<String> unsafeReasons = new ArrayList<>();
        List<String> cautionReasons = new ArrayList<>();

        // 1. Evaluate Pitch Angle (Safe: -3 deg to +10 deg)
        if (pitchDeg < -6.0) {
            unsafeReasons.add(String.format(Locale.US, "Steep Nose-Down Pitch (%.1f\u00B0 < -3\u00B0)", pitchDeg));
        } else if (pitchDeg < LandingAssessment.SAFE_PITCH_MIN) {
            cautionReasons.add(String.format(Locale.US, "Slightly Nose-Low (%.1f\u00B0; flare to -3\u00B0..+10\u00B0)", pitchDeg));
        } else if (pitchDeg > 14.0) {
            unsafeReasons.add(String.format(Locale.US, "Excessive Nose-Up Pitch (%.1f\u00B0 > +10\u00B0 Stall/Tailstrike)", pitchDeg));
        } else if (pitchDeg > LandingAssessment.SAFE_PITCH_MAX) {
            cautionReasons.add(String.format(Locale.US, "High Pitch Angle (%.1f\u00B0; lower below +10\u00B0)", pitchDeg));
        }

        // 2. Evaluate Roll / Bank Angle (Safe: -8 deg to +8 deg)
        double absRoll = Math.abs(rollDeg);
        if (absRoll > 14.0) {
            unsafeReasons.add(String.format(Locale.US, "Unsafe Bank Angle (%.1f\u00B0 exceeds +/-8\u00B0)", rollDeg));
        } else if (absRoll > LandingAssessment.SAFE_ROLL_MAX) {
            cautionReasons.add(String.format(Locale.US, "Bank Angle Caution (%.1f\u00B0; level within +/-8\u00B0)", rollDeg));
        }

        // 3. Evaluate Sink Rate (Safe: <= 6.0 m/s)
        if (sinkRate > 9.5) {
            unsafeReasons.add(String.format(Locale.US, "Excessive Sink Rate (%.1f m/s > 6.0 m/s)", sinkRate));
        } else if (sinkRate > LandingAssessment.MAX_SAFE_SINK_RATE) {
            cautionReasons.add(String.format(Locale.US, "High Descent Rate (%.1f m/s)", sinkRate));
        }

        // 4. Evaluate Approach Speed (Safe: 35 - 85 m/s)
        if (speed > 105.0) {
            unsafeReasons.add(String.format(Locale.US, "Overspeed Approach (%.1f m/s > 85 m/s)", speed));
        } else if (speed > LandingAssessment.SAFE_SPEED_MAX) {
            cautionReasons.add(String.format(Locale.US, "Fast Approach (%.1f m/s; slow to 35-85 m/s)", speed));
        } else if (speed > 1.0 && speed < 28.0) {
            unsafeReasons.add(String.format(Locale.US, "Stall Speed Risk (%.1f m/s < 35 m/s)", speed));
        } else if (speed >= 28.0 && speed < LandingAssessment.SAFE_SPEED_MIN) {
            cautionReasons.add(String.format(Locale.US, "Low Speed (%.1f m/s)", speed));
        }

        String status;
        boolean safeToLand = unsafeReasons.isEmpty() && cautionReasons.isEmpty();
        boolean alertActive;
        String predictedOutcome;
        String alertMessage;

        if (!unsafeReasons.isEmpty()) {
            status = "UNSAFE";
            alertActive = true;
            alertMessage = "UNSAFE CONDITION: " + String.join(" | ", unsafeReasons);
            predictedOutcome = timeToTouchdown > 0
                    ? String.format(Locale.US, "UNSAFE LANDING PREDICTED in %.1fs - Correct Angles / Pull Up!", timeToTouchdown)
                    : "UNSAFE ATTITUDE - Stabilize Pitch (-3\u00B0..+10\u00B0) & Roll (+/-8\u00B0)";
        } else if (!cautionReasons.isEmpty()) {
            status = "CAUTION";
            alertActive = agl < 65.0;
            alertMessage = "CAUTION: " + String.join(" | ", cautionReasons);
            predictedOutcome = timeToTouchdown > 0
                    ? String.format(Locale.US, "MARGINAL APPROACH (%.1fs to touchdown) - Adjust Angles", timeToTouchdown)
                    : "CAUTION - Minor Angle Adjustment Needed for Safe Landing";
        } else {
            status = "SAFE";
            alertActive = false;
            alertMessage = "All angles & speed within safe landing envelope.";
            predictedOutcome = timeToTouchdown > 0
                    ? String.format(Locale.US, "SAFE LANDING PREDICTED in %.1fs (Pitch %.1f\u00B0, Roll %.1f\u00B0)", timeToTouchdown, pitchDeg, rollDeg)
                    : String.format(Locale.US, "SAFE FLIGHT ATTITUDE (Pitch %.1f\u00B0, Roll %.1f\u00B0)", pitchDeg, rollDeg);
        }

        return new LandingAssessment(
                status,
                safeToLand,
                alertActive,
                predictedOutcome,
                alertMessage,
                pitchDeg,
                rollDeg,
                speed,
                agl,
                sinkRate,
                timeToTouchdown
        );
    }

    /**
     * Checks whether an actual ground touchdown at (pitchDeg, rollDeg, speed, terrainHeight)
     * succeeds as a Safe Landing or results in a Landing Crash.
     */
    public static boolean isSafeTouchdown(double pitchDeg, double rollDeg, double speed, double terrainHeight) {
        if (terrainHeight > 2.5) {
            return false; // uneven mountain/hillside terrain
        }
        double sinkRate = -Math.sin(Math.toRadians(pitchDeg)) * speed;
        return pitchDeg >= LandingAssessment.SAFE_PITCH_MIN
                && pitchDeg <= LandingAssessment.SAFE_PITCH_MAX
                && Math.abs(rollDeg) <= LandingAssessment.SAFE_ROLL_MAX
                && speed <= LandingAssessment.SAFE_SPEED_MAX
                && sinkRate <= 6.5;
    }
}
