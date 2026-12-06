/*
 * Bluetooth AI Lab - minimal ESP32 test peripheral
 *
 * Gives the Android app's Device Inspector and ESP32 Controller screens a real,
 * documented GATT contract. Uses only the BLE library bundled with the ESP32
 * Arduino core (4.0 or newer); no external libraries.
 *
 * Device name        : BluetoothAILab-ESP32
 * Service UUID       : 6b1d0001-9a4f-4d1c-8a3e-2f7c5d6e8b01
 * Characteristic UUID: 6b1d0002-9a4f-4d1c-8a3e-2f7c5d6e8b01
 * Properties         : READ | WRITE | NOTIFY, with the standard CCCD (0x2902),
 *                      which the BLE library adds automatically for NOTIFY.
 *
 * Payload format: UTF-8 text. Writes are at most 20 bytes and every reply fits
 * in 20 bytes, so the contract holds at the default ATT MTU (23) as well as at
 * the larger MTU the app tries to negotiate.
 *
 *   Write "LED ON"   -> LED on,  notify "STATE LED=1"
 *   Write "LED OFF"  -> LED off, notify "STATE LED=0"
 *   Write "PING"     -> notify "PONG"
 *   Any other write  -> notify "ERR UNKNOWN"
 *   READ             -> "STATE LED=<0|1> RX=<0..999>"
 *
 * "RX" is the number of write commands received since boot, saturating at 999
 * so the read value stays inside 20 bytes.
 */

#include <Arduino.h>
#include <BLE.h>

static const char *DEVICE_NAME = "BluetoothAILab-ESP32";
static const BLEUUID SERVICE_UUID("6b1d0001-9a4f-4d1c-8a3e-2f7c5d6e8b01");
static const BLEUUID CHARACTERISTIC_UUID("6b1d0002-9a4f-4d1c-8a3e-2f7c5d6e8b01");

// Most ESP32 dev boards wire the on-board LED to GPIO2. Change it if yours differs.
static const int LED_PIN = 2;

static BLECharacteristic stateCharacteristic;
static bool ledOn = false;
static unsigned int commandsReceived = 0;

static void publish(const String &text) {
    if (!stateCharacteristic) {
        return;
    }
    stateCharacteristic.setValue(text);
    stateCharacteristic.notify();
}

static void setLed(bool on) {
    ledOn = on;
    digitalWrite(LED_PIN, on ? HIGH : LOW);
    publish(on ? "STATE LED=1" : "STATE LED=0");
}

static void halt(const char *what, const BTStatus &status) {
    Serial.printf("%s failed: %s\n", what, status.toString());
    while (true) {
        delay(1000);
    }
}

void setup() {
    Serial.begin(115200);
    pinMode(LED_PIN, OUTPUT);
    digitalWrite(LED_PIN, LOW);

    BTStatus status = BLE.begin(DEVICE_NAME);
    if (!status) {
        halt("BLE.begin", status);
    }

    BLEServer server = BLE.createServer();
    if (!server) {
        Serial.println("createServer failed");
        while (true) {
            delay(1000);
        }
    }

    // Stay discoverable for the next connection.
    server.onDisconnect([](BLEServer s, const BLEConnInfo &conn, uint8_t reason) {
        (void)conn;
        (void)reason;
        s.startAdvertising();
    });

    BLEService service = server.createService(SERVICE_UUID);
    if (!service) {
        Serial.println("createService failed");
        while (true) {
            delay(1000);
        }
    }

    stateCharacteristic = service.createCharacteristic(
            CHARACTERISTIC_UUID,
            BLEProperty::Read | BLEProperty::Write | BLEProperty::Notify,
            BLEPermission::ReadWriteOpen);
    if (!stateCharacteristic) {
        Serial.println("createCharacteristic failed");
        while (true) {
            delay(1000);
        }
    }

    stateCharacteristic.setDescription("Bluetooth AI Lab test peripheral state");
    stateCharacteristic.setValue("STATE LED=0 RX=0");
    stateCharacteristic.onWrite([](BLECharacteristic characteristic, const BLEConnInfo &conn) {
        (void)conn;
        String command = characteristic.getStringValue();
        command.trim();
        command.toUpperCase();

        if (commandsReceived < 999) {
            commandsReceived++;
        }

        if (command == "LED ON") {
            setLed(true);
        } else if (command == "LED OFF") {
            setLed(false);
        } else if (command == "PING") {
            publish("PONG");
        } else {
            publish("ERR UNKNOWN");
        }
    });

    status = server.start();
    if (!status) {
        halt("server.start", status);
    }

    BLEAdvertising advertising = BLE.getAdvertising();
    advertising.addServiceUUID(SERVICE_UUID);
    status = advertising.start();
    if (!status) {
        halt("advertising.start", status);
    }

    Serial.printf("%s ready on service %s\n", BLE.getDeviceName().c_str(), SERVICE_UUID.toString().c_str());
}

void loop() {
    delay(1000);
}
