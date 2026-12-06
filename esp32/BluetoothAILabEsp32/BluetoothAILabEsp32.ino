/*
 * Bluetooth AI Lab - minimal ESP32 test peripheral
 *
 * Gives the Android app's Device Inspector and ESP32 Controller screens a real,
 * documented GATT contract. Uses only the BLE library bundled with the ESP32
 * Arduino core; no external libraries.
 *
 * Device name        : BluetoothAILab-ESP32
 * Service UUID       : 6b1d0001-9a4f-4d1c-8a3e-2f7c5d6e8b01
 * Characteristic UUID: 6b1d0002-9a4f-4d1c-8a3e-2f7c5d6e8b01
 * Properties         : READ | WRITE | NOTIFY, with the standard CCCD (0x2902)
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

#include <BLEDevice.h>
#include <BLEServer.h>
#include <BLEUtils.h>
#include <BLE2902.h>

#include <string>

static const char *DEVICE_NAME = "BluetoothAILab-ESP32";
static const char *SERVICE_UUID = "6b1d0001-9a4f-4d1c-8a3e-2f7c5d6e8b01";
static const char *CHARACTERISTIC_UUID = "6b1d0002-9a4f-4d1c-8a3e-2f7c5d6e8b01";

// Most ESP32 dev boards wire the on-board LED to GPIO2. Change it if yours differs.
static const int LED_PIN = 2;

static BLECharacteristic *stateCharacteristic = nullptr;
static bool ledOn = false;
static unsigned int commandsReceived = 0;

static void publish(const char *text) {
    stateCharacteristic->setValue(std::string(text));
    stateCharacteristic->notify();
}

static void setLed(bool on) {
    ledOn = on;
    digitalWrite(LED_PIN, on ? HIGH : LOW);
    publish(on ? "STATE LED=1" : "STATE LED=0");
}

class CommandCallbacks : public BLECharacteristicCallbacks {
    void onWrite(BLECharacteristic *characteristic) override {
        String command(characteristic->getValue().c_str());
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
    }
};

class ServerCallbacks : public BLEServerCallbacks {
    void onDisconnect(BLEServer *server) override {
        BLEDevice::startAdvertising(); // stay discoverable for the next connection
    }
};

void setup() {
    pinMode(LED_PIN, OUTPUT);
    digitalWrite(LED_PIN, LOW);

    BLEDevice::init(DEVICE_NAME);
    BLEDevice::setMTU(517);

    BLEServer *server = BLEDevice::createServer();
    server->setCallbacks(new ServerCallbacks());

    BLEService *service = server->createService(SERVICE_UUID);
    stateCharacteristic = service->createCharacteristic(
            CHARACTERISTIC_UUID,
            BLECharacteristic::PROPERTY_READ | BLECharacteristic::PROPERTY_WRITE | BLECharacteristic::PROPERTY_NOTIFY);
    stateCharacteristic->addDescriptor(new BLE2902());
    stateCharacteristic->setCallbacks(new CommandCallbacks());
    stateCharacteristic->setValue(std::string("STATE LED=0 RX=0"));
    service->start();

    BLEAdvertising *advertising = BLEDevice::getAdvertising();
    advertising->addServiceUUID(SERVICE_UUID);
    BLEDevice::startAdvertising();
}

void loop() {
    delay(1000);
}
