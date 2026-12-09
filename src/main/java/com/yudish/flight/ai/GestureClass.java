package com.yudish.flight.ai;

/**
 * The five hand-gesture classes recognized by the Edge AI classifier.
 */
public enum GestureClass {
    NEUTRAL(0, "NEUTRAL", "Maintain Direction"),
    TILT_LEFT(1, "TILT_LEFT", "Turn Left"),
    TILT_RIGHT(2, "TILT_RIGHT", "Turn Right"),
    TILT_FORWARD(3, "TILT_FORWARD", "Dive"),
    TILT_BACK(4, "TILT_BACK", "Climb");

    private final int index;
    private final String label;
    private final String flightAction;

    GestureClass(int index, String label, String flightAction) {
        this.index = index;
        this.label = label;
        this.flightAction = flightAction;
    }

    public int getIndex() {
        return index;
    }

    public String getLabel() {
        return label;
    }

    public String getFlightAction() {
        return flightAction;
    }

    public static GestureClass fromIndex(int index) {
        for (GestureClass gc : values()) {
            if (gc.index == index) {
                return gc;
            }
        }
        return NEUTRAL;
    }

    public static GestureClass fromLabel(String label) {
        if (label == null) {
            return NEUTRAL;
        }
        String normalized = label.trim().toUpperCase();
        for (GestureClass gc : values()) {
            if (gc.label.equals(normalized)) {
                return gc;
            }
        }
        return NEUTRAL;
    }
}
