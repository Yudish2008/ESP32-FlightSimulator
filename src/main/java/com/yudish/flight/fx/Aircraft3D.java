package com.yudish.flight.fx;

import javafx.scene.Group;
import javafx.scene.paint.Color;
import javafx.scene.paint.PhongMaterial;
import javafx.scene.shape.Box;
import javafx.scene.shape.Cylinder;
import javafx.scene.shape.Sphere;
import javafx.scene.transform.Rotate;

/**
 * Detailed 3D JavaFX aircraft model facing +Z (up is -Y).
 * Includes fuselage, swept main wings, wingtip navigation lights,
 * tinted cockpit canopy, tail stabilizers, landing gear, and spinning propeller.
 */
public class Aircraft3D {

    private final Group root = new Group();
    private final Group propellerGroup = new Group();

    private final Rotate yawRotate = new Rotate(0, Rotate.Y_AXIS);
    private final Rotate pitchRotate = new Rotate(0, Rotate.X_AXIS);
    private final Rotate rollRotate = new Rotate(0, Rotate.Z_AXIS);
    private final Rotate propSpin = new Rotate(0, Rotate.Z_AXIS);

    public Aircraft3D() {
        buildModel();
        root.getTransforms().addAll(yawRotate, pitchRotate, rollRotate);
    }

    private void buildModel() {
        PhongMaterial bodyMat = new PhongMaterial(Color.web("#f1f5f9"));
        bodyMat.setSpecularColor(Color.WHITE);
        bodyMat.setSpecularPower(48);

        PhongMaterial accentBlue = new PhongMaterial(Color.web("#0284c7"));
        accentBlue.setSpecularColor(Color.CYAN);

        PhongMaterial cockpitMat = new PhongMaterial(Color.web("#0f172a"));
        cockpitMat.setSpecularColor(Color.LIGHTSKYBLUE);
        cockpitMat.setSpecularPower(90);

        PhongMaterial wingMat = new PhongMaterial(Color.web("#e2e8f0"));
        wingMat.setSpecularColor(Color.WHITE);

        PhongMaterial gearMat = new PhongMaterial(Color.web("#334155"));

        // Fuselage along Z axis (Cylinder defaults to Y axis -> rotate 90 on X)
        Cylinder fuselage = new Cylinder(1.15, 11.0);
        fuselage.setMaterial(bodyMat);
        fuselage.setRotationAxis(Rotate.X_AXIS);
        fuselage.setRotate(90);

        // Nose cone (+Z front)
        Sphere nose = new Sphere(1.15);
        nose.setMaterial(accentBlue);
        nose.setScaleZ(1.9);
        nose.setTranslateZ(5.5);

        // Tinted cockpit canopy (top is -Y in JavaFX 3D)
        Sphere canopy = new Sphere(1.0);
        canopy.setMaterial(cockpitMat);
        canopy.setScaleX(0.85);
        canopy.setScaleY(0.75);
        canopy.setScaleZ(2.2);
        canopy.setTranslateY(-0.85);
        canopy.setTranslateZ(1.2);

        // Main wings (wide along X)
        Box mainWing = new Box(16.5, 0.25, 2.7);
        mainWing.setMaterial(wingMat);
        mainWing.setTranslateY(0.15);
        mainWing.setTranslateZ(0.6);

        // Cyan wing stripe
        Box wingStripe = new Box(16.55, 0.28, 0.45);
        wingStripe.setMaterial(accentBlue);
        wingStripe.setTranslateY(0.15);
        wingStripe.setTranslateZ(0.2);

        // Left (red) and Right (green) navigation beacons on wingtips
        PhongMaterial redGlow = new PhongMaterial(Color.RED);
        redGlow.setSelfIlluminationMap(null);
        Sphere leftTip = new Sphere(0.32);
        leftTip.setMaterial(new PhongMaterial(Color.web("#ef4444")));
        leftTip.setTranslateX(-8.35);
        leftTip.setTranslateY(0.15);
        leftTip.setTranslateZ(0.6);

        Sphere rightTip = new Sphere(0.32);
        rightTip.setMaterial(new PhongMaterial(Color.web("#22c55e")));
        rightTip.setTranslateX(8.35);
        rightTip.setTranslateY(0.15);
        rightTip.setTranslateZ(0.6);

        // Horizontal tail stabilizer
        Box hTail = new Box(5.8, 0.2, 1.4);
        hTail.setMaterial(wingMat);
        hTail.setTranslateY(-0.15);
        hTail.setTranslateZ(-4.8);

        // Vertical tail fin (-Y is up)
        Box vTail = new Box(0.24, 2.5, 1.8);
        vTail.setMaterial(accentBlue);
        vTail.setTranslateY(-1.35);
        vTail.setTranslateZ(-4.7);

        // Tricycle landing gear (+Y is down)
        Box noseStrut = new Box(0.18, 1.1, 0.18);
        noseStrut.setMaterial(gearMat);
        noseStrut.setTranslateY(1.25);
        noseStrut.setTranslateZ(3.4);

        Cylinder noseWheel = new Cylinder(0.35, 0.25);
        noseWheel.setMaterial(cockpitMat);
        noseWheel.setRotationAxis(Rotate.Z_AXIS);
        noseWheel.setRotate(90);
        noseWheel.setTranslateY(1.8);
        noseWheel.setTranslateZ(3.4);

        Box leftGear = new Box(0.18, 1.1, 0.18);
        leftGear.setMaterial(gearMat);
        leftGear.setTranslateX(-2.2);
        leftGear.setTranslateY(1.25);
        leftGear.setTranslateZ(-0.2);

        Box rightGear = new Box(0.18, 1.1, 0.18);
        rightGear.setMaterial(gearMat);
        rightGear.setTranslateX(2.2);
        rightGear.setTranslateY(1.25);
        rightGear.setTranslateZ(-0.2);

        // Spinning propeller at front nose
        PhongMaterial propMat = new PhongMaterial(Color.web("#38bdf8"));
        Box blade1 = new Box(4.2, 0.28, 0.08);
        blade1.setMaterial(propMat);
        Box blade2 = new Box(0.28, 4.2, 0.08);
        blade2.setMaterial(propMat);
        Sphere spinner = new Sphere(0.38);
        spinner.setMaterial(new PhongMaterial(Color.web("#0f172a")));
        propellerGroup.getChildren().addAll(blade1, blade2, spinner);
        propellerGroup.setTranslateZ(6.85);
        propellerGroup.getTransforms().add(propSpin);

        root.getChildren().addAll(
                fuselage, nose, canopy,
                mainWing, wingStripe, leftTip, rightTip,
                hTail, vTail,
                noseStrut, noseWheel, leftGear, rightGear,
                propellerGroup
        );
    }

    public Group getNode() {
        return root;
    }

    /**
     * Updates 3D position and attitude. Note JavaFX Y = -altitude.
     */
    public void updateTransform(
            double x, double altitude, double z,
            double yawDeg, double pitchDeg, double rollDeg,
            double propDeltaDeg
    ) {
        root.setTranslateX(x);
        root.setTranslateY(-altitude);
        root.setTranslateZ(z);

        yawRotate.setAngle(yawDeg);
        pitchRotate.setAngle(pitchDeg);
        rollRotate.setAngle(rollDeg);
        propSpin.setAngle((propSpin.getAngle() + propDeltaDeg) % 360.0);
    }
}
