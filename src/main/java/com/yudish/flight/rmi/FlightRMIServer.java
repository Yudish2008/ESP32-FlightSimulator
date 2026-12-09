package com.yudish.flight.rmi;

import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;

/**
 * Boots the Java RMI Registry on port 1099 and binds FlightService.
 */
public class FlightRMIServer {

    private static Registry registry;
    private static FlightServiceImpl serviceInstance;

    public static synchronized FlightService startServer(int port) throws RemoteException {
        if (serviceInstance != null) {
            return serviceInstance;
        }
        try {
            registry = LocateRegistry.createRegistry(port);
        } catch (RemoteException alreadyRunning) {
            registry = LocateRegistry.getRegistry(port);
        }
        serviceInstance = new FlightServiceImpl();
        registry.rebind(FlightService.BINDING_NAME, serviceInstance);
        System.out.println("[RMI Server] Registry ready on port " + port + ", bound '" + FlightService.BINDING_NAME + "'");
        return serviceInstance;
    }

    public static void main(String[] args) {
        try {
            startServer(FlightService.DEFAULT_PORT);
            System.out.println("[RMI Server] Waiting for RMI client requests... (Press Ctrl+C to exit)");
            Thread.currentThread().join();
        } catch (RemoteException e) {
            System.err.println("[RMI Server] Failed to start: " + e.getMessage());
            e.printStackTrace();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
