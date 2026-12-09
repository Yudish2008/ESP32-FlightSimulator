package com.yudish.flight.fx;

import javafx.scene.AmbientLight;
import javafx.scene.Group;
import javafx.scene.PerspectiveCamera;
import javafx.scene.PointLight;
import javafx.scene.SceneAntialiasing;
import javafx.scene.SubScene;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import javafx.scene.paint.PhongMaterial;
import javafx.scene.shape.Box;
import javafx.scene.shape.Cylinder;
import javafx.scene.shape.MeshView;
import javafx.scene.shape.Sphere;
import javafx.scene.shape.TriangleMesh;
import javafx.scene.transform.Rotate;

import java.util.ArrayList;
import java.util.List;

/**
 * Hardware-accelerated JavaFX 3D Flight World:
 * - Procedural TriangleMesh terrain with height-colored texture
 * - Airport runway with centerlines, control tower & dynamic PAPI glide-slope lights
 * - Drifting 3D clouds, glowing sun, trees, and 3D level checkpoint rings
 * - Ground shadow tracking beneath the aircraft
 * - Smooth Chase, Cockpit, and Tower Orbit cameras
 */
public class FlightWorld3D {

    public enum CameraMode {
        CHASE("Chase Cam"),
        COCKPIT("Cockpit HUD"),
        TOWER("Tower Cam");

        private final String label;

        CameraMode(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }

        public CameraMode next() {
            CameraMode[] vals = values();
            return vals[(ordinal() + 1) % vals.length];
        }
    }

    public static class CheckpointRing {
        public final int id;
        public final double x;
        public final double altitude;
        public final double z;
        public final double radius = 26.0;
        public final Group node;
        public final PhongMaterial material;
        public boolean cleared = false;

        CheckpointRing(int id, double x, double altitude, double z, Group node, PhongMaterial material) {
            this.id = id;
            this.x = x;
            this.altitude = altitude;
            this.z = z;
            this.node = node;
            this.material = material;
        }
    }

    private static final int GRID_RES = 84;
    private static final double TERRAIN_SPAN = 2200.0;
    private static final double GRID_STEP = TERRAIN_SPAN / GRID_RES;

    private final Group worldRoot = new Group();
    private final SubScene subScene;
    private final PerspectiveCamera camera = new PerspectiveCamera(true);
    private final Aircraft3D aircraft = new Aircraft3D();

    private final TriangleMesh terrainMesh = new TriangleMesh();
    private final MeshView terrainView = new MeshView(terrainMesh);
    private final WritableImage terrainTexture = new WritableImage(GRID_RES + 1, GRID_RES + 1);
    private double lastTerrainSnapX = Double.NaN;
    private double lastTerrainSnapZ = Double.NaN;

    private final Cylinder aircraftShadow = new Cylinder(7.5, 0.15);
    private final Sphere sunSphere = new Sphere(55);
    private final PointLight sunLight = new PointLight(Color.web("#fff7e6"));

    private final List<CheckpointRing> rings = new ArrayList<>();
    private final List<Group> clouds = new ArrayList<>();
    private final List<PhongMaterial> papiLights = new ArrayList<>();

    private CameraMode cameraMode = CameraMode.CHASE;
    private final Rotate camYaw = new Rotate(0, Rotate.Y_AXIS);
    private final Rotate camPitch = new Rotate(-12, Rotate.X_AXIS);
    private final Rotate camRoll = new Rotate(0, Rotate.Z_AXIS);
    private double camX = 0;
    private double camAlt = 55;
    private double camZ = -35;
    private double camYawDeg = 0;

    public FlightWorld3D(double width, double height) {
        camera.setFieldOfView(58);
        camera.setNearClip(0.5);
        camera.setFarClip(4500.0);
        camera.getTransforms().addAll(camYaw, camPitch, camRoll);

        subScene = new SubScene(worldRoot, width, height, true, SceneAntialiasing.BALANCED);
        subScene.setFill(Color.web("#0b2c59"));
        subScene.setCamera(camera);

        buildLightingAndSky();
        buildTerrainMesh();
        buildRunwayAndAirport();
        buildTrees();
        buildClouds();
        buildCheckpointRings();

        aircraftShadow.setMaterial(new PhongMaterial(Color.color(0, 0, 0, 0.45)));
        worldRoot.getChildren().addAll(aircraftShadow, aircraft.getNode());
    }

    public SubScene getSubScene() {
        return subScene;
    }

    public CameraMode getCameraMode() {
        return cameraMode;
    }

    public CameraMode cycleCameraMode() {
        cameraMode = cameraMode.next();
        return cameraMode;
    }

    public List<CheckpointRing> getRings() {
        return rings;
    }

    public void resetRings() {
        for (CheckpointRing r : rings) {
            r.cleared = false;
            r.material.setDiffuseColor(Color.web("#00c8ff"));
            r.material.setSpecularColor(Color.CYAN);
            r.node.setVisible(true);
        }
    }

    private void buildLightingAndSky() {
        AmbientLight ambient = new AmbientLight(Color.web("#7aa8d6"));
        sunLight.setTranslateX(500);
        sunLight.setTranslateY(-900);
        sunLight.setTranslateZ(1200);

        PhongMaterial sunMat = new PhongMaterial(Color.web("#fde047"));
        sunSphere.setMaterial(sunMat);
        sunSphere.setTranslateX(650);
        sunSphere.setTranslateY(-820);
        sunSphere.setTranslateZ(1600);

        worldRoot.getChildren().addAll(ambient, sunLight, sunSphere);
    }

    private void buildTerrainMesh() {
        int vertsPerRow = GRID_RES + 1;
        float[] points = new float[vertsPerRow * vertsPerRow * 3];
        float[] texCoords = new float[vertsPerRow * vertsPerRow * 2];

        for (int gz = 0; gz < vertsPerRow; gz++) {
            for (int gx = 0; gx < vertsPerRow; gx++) {
                int idx = gz * vertsPerRow + gx;
                texCoords[idx * 2] = (float) gx / GRID_RES;
                texCoords[idx * 2 + 1] = (float) gz / GRID_RES;
            }
        }

        int[] faces = new int[GRID_RES * GRID_RES * 12];
        int f = 0;
        for (int gz = 0; gz < GRID_RES; gz++) {
            for (int gx = 0; gx < GRID_RES; gx++) {
                int p00 = gz * vertsPerRow + gx;
                int p10 = p00 + 1;
                int p01 = p00 + vertsPerRow;
                int p11 = p01 + 1;

                // Winding order facing upward (-Y)
                faces[f++] = p00; faces[f++] = p00;
                faces[f++] = p10; faces[f++] = p10;
                faces[f++] = p01; faces[f++] = p01;

                faces[f++] = p10; faces[f++] = p10;
                faces[f++] = p11; faces[f++] = p11;
                faces[f++] = p01; faces[f++] = p01;
            }
        }

        terrainMesh.getPoints().setAll(points);
        terrainMesh.getTexCoords().setAll(texCoords);
        terrainMesh.getFaces().setAll(faces);

        PhongMaterial terrainMat = new PhongMaterial();
        terrainMat.setDiffuseMap(terrainTexture);
        terrainMat.setSpecularPower(4);
        terrainView.setMaterial(terrainMat);

        rebuildTerrainAround(0, 0);
        worldRoot.getChildren().add(terrainView);
    }

    private void rebuildTerrainAround(double centerX, double centerZ) {
        double snapX = Math.round(centerX / GRID_STEP) * GRID_STEP;
        double snapZ = Math.round(centerZ / GRID_STEP) * GRID_STEP;
        if (snapX == lastTerrainSnapX && snapZ == lastTerrainSnapZ) {
            return;
        }
        lastTerrainSnapX = snapX;
        lastTerrainSnapZ = snapZ;

        terrainView.setTranslateX(snapX);
        terrainView.setTranslateZ(snapZ);

        int vertsPerRow = GRID_RES + 1;
        float[] points = new float[vertsPerRow * vertsPerRow * 3];
        PixelWriter pw = terrainTexture.getPixelWriter();
        double half = TERRAIN_SPAN * 0.5;

        for (int gz = 0; gz < vertsPerRow; gz++) {
            double localZ = -half + gz * GRID_STEP;
            double worldZ = localZ + snapZ;
            for (int gx = 0; gx < vertsPerRow; gx++) {
                double localX = -half + gx * GRID_STEP;
                double worldX = localX + snapX;

                double h = TerrainHeightMap.heightAt(worldX, worldZ);
                int idx = (gz * vertsPerRow + gx) * 3;
                points[idx] = (float) localX;
                points[idx + 1] = (float) -h; // JavaFX -Y is UP
                points[idx + 2] = (float) localZ;

                pw.setColor(gx, gz, colorForElevation(h));
            }
        }
        terrainMesh.getPoints().setAll(points);
    }

    private Color colorForElevation(double h) {
        if (h < 4.0) return Color.web("#2f6f44");
        if (h < 22.0) return Color.web("#4d7c3f");
        if (h < 58.0) return Color.web("#715c3e");
        if (h < 95.0) return Color.web("#64748b");
        return Color.web("#e2e8f0");
    }

    private void buildRunwayAndAirport() {
        Group airport = new Group();

        // Main asphalt runway strip along +Z
        double length = TerrainHeightMap.RUNWAY_Z_END - TerrainHeightMap.RUNWAY_Z_START;
        double centerZ = (TerrainHeightMap.RUNWAY_Z_END + TerrainHeightMap.RUNWAY_Z_START) * 0.5;
        Box runway = new Box(TerrainHeightMap.RUNWAY_HALF_WIDTH * 2.0, 0.35, length);
        runway.setMaterial(new PhongMaterial(Color.web("#1e293b")));
        runway.setTranslateY(-0.2);
        runway.setTranslateZ(centerZ);
        airport.getChildren().add(runway);

        // White dashed centerlines & cyan edge lights
        PhongMaterial stripeMat = new PhongMaterial(Color.web("#f8fafc"));
        PhongMaterial edgeLightMat = new PhongMaterial(Color.web("#00c8ff"));
        for (double z = TerrainHeightMap.RUNWAY_Z_START + 16; z < TerrainHeightMap.RUNWAY_Z_END - 12; z += 22) {
            Box stripe = new Box(0.9, 0.42, 10.0);
            stripe.setMaterial(stripeMat);
            stripe.setTranslateY(-0.25);
            stripe.setTranslateZ(z);
            airport.getChildren().add(stripe);

            Sphere leftLight = new Sphere(0.45);
            leftLight.setMaterial(edgeLightMat);
            leftLight.setTranslateX(-TerrainHeightMap.RUNWAY_HALF_WIDTH - 0.6);
            leftLight.setTranslateY(-0.5);
            leftLight.setTranslateZ(z);

            Sphere rightLight = new Sphere(0.45);
            rightLight.setMaterial(edgeLightMat);
            rightLight.setTranslateX(TerrainHeightMap.RUNWAY_HALF_WIDTH + 0.6);
            rightLight.setTranslateY(-0.5);
            rightLight.setTranslateZ(z);

            airport.getChildren().addAll(leftLight, rightLight);
        }

        // 4 PAPI Glide-Slope Lights on left side of runway approach threshold
        for (int i = 0; i < 4; i++) {
            PhongMaterial papiMat = new PhongMaterial(Color.WHITE);
            papiLights.add(papiMat);
            Box lightBox = new Box(1.8, 1.1, 1.2);
            lightBox.setMaterial(papiMat);
            lightBox.setTranslateX(-TerrainHeightMap.RUNWAY_HALF_WIDTH - 5.5 - i * 2.5);
            lightBox.setTranslateY(-0.8);
            lightBox.setTranslateZ(TerrainHeightMap.RUNWAY_Z_START + 45.0);
            airport.getChildren().add(lightBox);
        }

        // Control tower next to runway
        Box towerShaft = new Box(8, 28, 8);
        towerShaft.setMaterial(new PhongMaterial(Color.web("#cbd5e1")));
        towerShaft.setTranslateX(32);
        towerShaft.setTranslateY(-14);
        towerShaft.setTranslateZ(90);

        Box towerCab = new Box(13, 6, 13);
        towerCab.setMaterial(new PhongMaterial(Color.web("#0284c7")));
        towerCab.setTranslateX(32);
        towerCab.setTranslateY(-30);
        towerCab.setTranslateZ(90);

        Sphere towerBeacon = new Sphere(1.1);
        towerBeacon.setMaterial(new PhongMaterial(Color.web("#ef4444")));
        towerBeacon.setTranslateX(32);
        towerBeacon.setTranslateY(-34.2);
        towerBeacon.setTranslateZ(90);

        airport.getChildren().addAll(towerShaft, towerCab, towerBeacon);
        worldRoot.getChildren().add(airport);
    }

    private void buildTrees() {
        Group treeGroup = new Group();
        PhongMaterial trunkMat = new PhongMaterial(Color.web("#5c4033"));
        PhongMaterial leafMat = new PhongMaterial(Color.web("#14532d"));

        for (int i = 0; i < 85; i++) {
            double angle = i * 2.39996;
            double radius = 55.0 + (i * 8.1) % 380.0;
            double tx = Math.cos(angle) * radius;
            double tz = Math.sin(angle) * radius + 150.0;
            if (Math.abs(tx) < 42.0 && tz > -60 && tz < 360) continue;

            double ty = TerrainHeightMap.heightAt(tx, tz);
            if (ty > 42.0) continue;

            Cylinder trunk = new Cylinder(0.45, 3.6);
            trunk.setMaterial(trunkMat);
            trunk.setTranslateX(tx);
            trunk.setTranslateY(-(ty + 1.8));
            trunk.setTranslateZ(tz);

            Sphere crown = new Sphere(2.6);
            crown.setMaterial(leafMat);
            crown.setScaleY(1.8);
            crown.setTranslateX(tx);
            crown.setTranslateY(-(ty + 5.8));
            crown.setTranslateZ(tz);

            treeGroup.getChildren().addAll(trunk, crown);
        }
        worldRoot.getChildren().add(treeGroup);
    }

    private void buildClouds() {
        PhongMaterial cloudMat = new PhongMaterial(Color.color(0.95, 0.98, 1.0, 0.85));
        for (int i = 0; i < 24; i++) {
            Group cloud = new Group();
            for (int p = 0; p < 4; p++) {
                Sphere puff = new Sphere(12 + (p % 2) * 5);
                puff.setMaterial(cloudMat);
                puff.setScaleX(1.6);
                puff.setScaleY(0.65);
                puff.setTranslateX((p - 1.5) * 14);
                puff.setTranslateY((p % 2) * -3);
                puff.setTranslateZ((p % 3 - 1) * 7);
                cloud.getChildren().add(puff);
            }
            cloud.setTranslateX(((i * 197) % 1400) - 700);
            cloud.setTranslateY(-(125 + (i % 5) * 26));
            cloud.setTranslateZ(220 + i * 165);
            clouds.add(cloud);
            worldRoot.getChildren().add(cloud);
        }
    }

    private void buildCheckpointRings() {
        for (int i = 1; i <= 20; i++) {
            double rz = 320 + i * 240.0;
            double rx = Math.sin(i * 0.78) * 125.0;
            double rAlt = 55.0 + (i % 4) * 24.0;

            PhongMaterial ringMat = new PhongMaterial(Color.web("#00c8ff"));
            ringMat.setSpecularColor(Color.CYAN);

            Group ringGroup = new Group();
            int segments = 14;
            double radius = 26.0;
            for (int s = 0; s < segments; s++) {
                double a = (2.0 * Math.PI * s) / segments;
                Box seg = new Box(1.8, 12.2, 2.2);
                seg.setMaterial(ringMat);
                seg.setTranslateX(Math.cos(a) * radius);
                seg.setTranslateY(Math.sin(a) * radius);
                seg.setRotate(Math.toDegrees(a));
                ringGroup.getChildren().add(seg);
            }
            ringGroup.setTranslateX(rx);
            ringGroup.setTranslateY(-rAlt);
            ringGroup.setTranslateZ(rz);

            rings.add(new CheckpointRing(i, rx, rAlt, rz, ringGroup, ringMat));
            worldRoot.getChildren().add(ringGroup);
        }
    }

    /**
     * Advances animations, terrain scrolling, PAPI lights, cloud drift, and camera follow.
     */
    public void updateFrame(
            double dt,
            double acX, double acAlt, double acZ,
            double yawDeg, double pitchDeg, double rollDeg,
            double speed, boolean unsafeAlert
    ) {
        // 1. Update aircraft 3D model + shadow
        aircraft.updateTransform(acX, acAlt, acZ, yawDeg, pitchDeg, rollDeg, dt * speed * 28.0);
        double groundY = TerrainHeightMap.heightAt(acX, acZ);
        aircraftShadow.setTranslateX(acX);
        aircraftShadow.setTranslateY(-(groundY + 0.35));
        aircraftShadow.setTranslateZ(acZ);
        double agl = Math.max(0, acAlt - groundY);
        double shadowScale = Math.max(0.25, 1.0 - agl / 180.0);
        aircraftShadow.setScaleX(shadowScale);
        aircraftShadow.setScaleZ(shadowScale);

        // 2. Keep sky/sun/terrain centered near aircraft
        rebuildTerrainAround(acX, acZ);
        sunSphere.setTranslateX(acX + 650);
        sunSphere.setTranslateZ(acZ + 1600);
        sunLight.setTranslateX(acX + 500);
        sunLight.setTranslateZ(acZ + 1200);

        // 3. Sky background tint shifts subtly on unsafe alerts / altitude
        if (unsafeAlert) {
            subScene.setFill(Color.web("#2b1224"));
        } else {
            double highRatio = Math.min(1.0, acAlt / 600.0);
            Color horizon = Color.web("#1d4ed8").interpolate(Color.web("#041236"), highRatio);
            subScene.setFill(horizon);
        }

        // 4. Slowly drift clouds and recycle ahead of aircraft
        for (Group c : clouds) {
            c.setTranslateX(c.getTranslateX() + dt * 4.5);
            if (c.getTranslateZ() < acZ - 350) {
                c.setTranslateZ(acZ + 2200);
            }
        }

        // 5. Gently spin checkpoint rings
        for (CheckpointRing r : rings) {
            if (!r.cleared) {
                r.node.setRotate(r.node.getRotate() + dt * 28.0);
            }
        }

        // 6. Update runway PAPI approach lights (red when too low / unsafe pitch, white when safe)
        int whiteCount = unsafeAlert ? 0 : (agl > 55 ? 4 : agl > 25 ? 2 : 1);
        for (int i = 0; i < papiLights.size(); i++) {
            papiLights.get(i).setDiffuseColor(i < whiteCount ? Color.WHITE : Color.web("#ef4444"));
        }

        // 7. Update Camera
        updateCamera(dt, acX, acAlt, acZ, yawDeg, pitchDeg, rollDeg);
    }

    private void updateCamera(
            double dt,
            double acX, double acAlt, double acZ,
            double yawDeg, double pitchDeg, double rollDeg
    ) {
        double yawRad = Math.toRadians(yawDeg);
        double fx = Math.sin(yawRad);
        double fz = Math.cos(yawRad);

        switch (cameraMode) {
            case CHASE -> {
                double targetX = acX - fx * 30.0;
                double targetAlt = acAlt + 8.5 - Math.sin(Math.toRadians(pitchDeg)) * 5.0;
                double targetZ = acZ - fz * 30.0;
                double lerp = Math.min(1.0, dt * 6.5);

                camX += (targetX - camX) * lerp;
                camAlt += (targetAlt - camAlt) * lerp;
                camZ += (targetZ - camZ) * lerp;
                camYawDeg += shortestAngleDiff(camYawDeg, yawDeg) * lerp;

                camera.setTranslateX(camX);
                camera.setTranslateY(-camAlt);
                camera.setTranslateZ(camZ);
                camYaw.setAngle(camYawDeg);
                camPitch.setAngle(pitchDeg * 0.4 - 11.0);
                camRoll.setAngle(rollDeg * 0.25);
            }
            case COCKPIT -> {
                camera.setTranslateX(acX + fx * 2.2);
                camera.setTranslateY(-(acAlt + 1.35));
                camera.setTranslateZ(acZ + fz * 2.2);
                camYaw.setAngle(yawDeg);
                camPitch.setAngle(pitchDeg);
                camRoll.setAngle(rollDeg);
            }
            case TOWER -> {
                // Tower at (32, 34, 90) looks toward the aircraft
                double tx = 32.0;
                double tAlt = 34.0;
                double tz = 90.0;
                camera.setTranslateX(tx);
                camera.setTranslateY(-tAlt);
                camera.setTranslateZ(tz);

                double dx = acX - tx;
                double dy = acAlt - tAlt;
                double dz = acZ - tz;
                double horiz = Math.hypot(dx, dz);
                camYaw.setAngle(Math.toDegrees(Math.atan2(dx, dz)));
                camPitch.setAngle(Math.toDegrees(Math.atan2(dy, horiz)));
                camRoll.setAngle(0);
            }
        }
    }

    private double shortestAngleDiff(double from, double to) {
        double diff = (to - from + 540.0) % 360.0 - 180.0;
        return diff;
    }
}
