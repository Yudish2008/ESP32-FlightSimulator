/*
 * ESP32 + MPU6050 Threshold-Based Gesture Controller Firmware (No Edge AI)
 * Computes real-time hand tilt angles (pitch & roll) from the MPU6050 accelerometer
 * using trigonometry and transmits the recognized gesture over USB Serial (115200 baud).
 *
 * Wiring:
 *   MPU6050 VCC -> ESP32 3.3V
 *   MPU6050 GND -> ESP32 GND
 *   MPU6050 SDA -> ESP32 GPIO 21
 *   MPU6050 SCL -> ESP32 GPIO 22
 *   Button 1 (Speed Up)   -> GPIO 12 (INPUT_PULLUP)
 *   Button 2 (Speed Down) -> GPIO 13 (INPUT_PULLUP)
 *   Button 3 (Reset)      -> GPIO 14 (INPUT_PULLUP)
 */

#include <Wire.h>
#include <math.h>

#define MPU_ADDR 0x68
#define BTN_SPEED_UP   12
#define BTN_SPEED_DOWN 13
#define BTN_RESET      14

const float DEADBAND_DEG = 12.0f;
const float MAX_TILT_DEG = 45.0f;

void setup() {
  Serial.begin(115200);
  Wire.begin(21, 22);

  pinMode(BTN_SPEED_UP, INPUT_PULLUP);
  pinMode(BTN_SPEED_DOWN, INPUT_PULLUP);
  pinMode(BTN_RESET, INPUT_PULLUP);

  Wire.beginTransmission(MPU_ADDR);
  Wire.write(0x6B);
  Wire.write(0);
  Wire.endTransmission(true);

  Serial.println("READY:ESP32_TILT_CONTROLLER");
}

bool readMPU6050(float* ax, float* ay, float* az) {
  Wire.beginTransmission(MPU_ADDR);
  Wire.write(0x3B);
  if (Wire.endTransmission(false) != 0) {
    return false;
  }
  uint8_t received = Wire.requestFrom(MPU_ADDR, 6, true);
  if (received < 6) {
    return false;
  }

  int16_t rawAx = (int16_t)((Wire.read() << 8) | Wire.read());
  int16_t rawAy = (int16_t)((Wire.read() << 8) | Wire.read());
  int16_t rawAz = (int16_t)((Wire.read() << 8) | Wire.read());

  *ax = rawAx / 16384.0f;
  *ay = rawAy / 16384.0f;
  *az = rawAz / 16384.0f;
  return true;
}

void detectTiltGesture(float ax, float ay, float az, const char** label, float* strengthPct) {
  float pitchDeg = atan2f(ax, sqrtf(ay * ay + az * az)) * (180.0f / PI);
  float rollDeg  = atan2f(ay, sqrtf(ax * ax + az * az)) * (180.0f / PI);

  float absPitch = fabsf(pitchDeg);
  float absRoll  = fabsf(rollDeg);

  if (absPitch <= DEADBAND_DEG && absRoll <= DEADBAND_DEG) {
    *label = "NEUTRAL";
    *strengthPct = 100.0f;
    return;
  }

  float activeAngle = 0.0f;
  if (absRoll >= absPitch) {
    *label = (rollDeg < 0.0f) ? "TILT_LEFT" : "TILT_RIGHT";
    activeAngle = absRoll;
  } else {
    *label = (pitchDeg < 0.0f) ? "TILT_FORWARD" : "TILT_BACK";
    activeAngle = absPitch;
  }

  float pct = 50.0f + ((activeAngle - DEADBAND_DEG) / (MAX_TILT_DEG - DEADBAND_DEG)) * 50.0f;
  if (pct > 100.0f) pct = 100.0f;
  if (pct < 50.0f) pct = 50.0f;
  *strengthPct = pct;
}

void loop() {
  if (digitalRead(BTN_RESET) == LOW) {
    Serial.println("CMD:RESET");
    delay(250);
  } else if (digitalRead(BTN_SPEED_UP) == LOW) {
    Serial.println("CMD:SPEED_UP");
    delay(150);
  } else if (digitalRead(BTN_SPEED_DOWN) == LOW) {
    Serial.println("CMD:SPEED_DOWN");
    delay(150);
  }

  float ax, ay, az;
  if (!readMPU6050(&ax, &ay, &az)) {
    Serial.println("WARN:MPU6050_NOT_FOUND_CHECK_SDA21_SCL22");
    delay(500);
    return;
  }

  const char* gesture = "NEUTRAL";
  float strength = 100.0f;
  detectTiltGesture(ax, ay, az, &gesture, &strength);

  Serial.print("GESTURE:");
  Serial.print(gesture);
  Serial.print(",CONF:");
  Serial.println(strength, 1);

  delay(60);
}
