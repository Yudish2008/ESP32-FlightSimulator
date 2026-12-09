package com.yudish.flight.model;

import java.io.Serializable;

/**
 * Serializable Edge AI gesture classification output transmitted over Java RMI.
 */
public class GesturePrediction implements Serializable {
    private static final long serialVersionUID = 1L;

    private final String gesture;
    private final double confidence;
    private final String source;
    private final String timestamp;

    public GesturePrediction(String gesture, double confidence, String source, String timestamp) {
        this.gesture = gesture;
        this.confidence = confidence;
        this.source = source;
        this.timestamp = timestamp;
    }

    public String getGesture() {
        return gesture;
    }

    public double getConfidence() {
        return confidence;
    }

    public String getSource() {
        return source;
    }

    public String getTimestamp() {
        return timestamp;
    }

    @Override
    public String toString() {
        return String.format("%s (%.1f%% via %s)", gesture, confidence, source);
    }
}
