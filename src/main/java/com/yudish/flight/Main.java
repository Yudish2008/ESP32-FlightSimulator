package com.yudish.flight;

import com.yudish.flight.fx.FlightSimulatorFXApp;
import javafx.application.Application;

/**
 * Main entry point for the 100% Java + JavaFX 3D Flight Simulator.
 * Launches FlightSimulatorFXApp, which boots the Java RMI Server (port 1099),
 * connects as an RMI Client, initializes the MPU6050 tilt threshold detector, and opens
 * the hardware-accelerated JavaFX 3D Flight Simulator & Landing Predictor UI.
 */
public class Main {

    public static void main(String[] args) {
        Application.launch(FlightSimulatorFXApp.class, args);
    }
}
