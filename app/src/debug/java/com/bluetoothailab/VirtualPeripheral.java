package com.bluetoothailab;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;

/**
 * Debug-build-only scripted peripheral.
 *
 * <p>This class lives in {@code src/debug}, so it is not part of a release APK at all. It is
 * reached only through the debug-guarded entry in {@link MainActivity}. It does not construct a
 * {@code BluetoothGatt} or pretend a radio exists: it adds one clearly labelled row to the same
 * scanner list, selects it through the ordinary selection path, and seeds the same notification
 * history the Inspector charts. Every screen it opens is the real screen; no hardware is required.
 */
public final class VirtualPeripheral {

    public static final String ADDRESS = "02:00:00:00:00:01";
    public static final String NAME = "VIRTUAL PERIPHERAL · DEBUG";
    public static final String BATTERY_LEVEL = "00002a19-0000-1000-8000-00805f9b34fb";

    private VirtualPeripheral() {
    }

    /** Adds the scripted device and its sample notifications, then opens the real BLE scanner. */
    @SuppressWarnings("unchecked")
    public static void attach(MainActivity activity) throws Exception {
        BluetoothAdapter adapter = (BluetoothAdapter) field(activity, "adapter");
        if (adapter == null) {
            throw new IllegalStateException("no Bluetooth adapter on this device");
        }
        BluetoothDevice device = adapter.getRemoteDevice(ADDRESS);
        Class<?> rowType = Class.forName("com.bluetoothailab.MainActivity$DeviceRow");
        Constructor<?> constructor = rowType.getDeclaredConstructor(
                BluetoothDevice.class, String.class, int.class, String.class, String.class);
        constructor.setAccessible(true);
        Object row = constructor.newInstance(device, NAME, -48, "VIRTUAL", BATTERY_LEVEL);
        set(row, "adv", "DEBUG SCRIPT · NO RADIO");

        Map<String, Object> devices = (Map<String, Object>) field(activity, "bleDevices");
        devices.put(device.getAddress(), row);
        set(activity, "selected", row);

        NotificationLog notifications = (NotificationLog) field(activity, "notifications");
        notifications.clear();
        long now = System.currentTimeMillis();
        for (int i = 0; i < 12; i++) {
            notifications.add(now + i * 1000L, BATTERY_LEVEL, new byte[]{(byte) (62 + i * 2)}, false);
        }

        call(activity, "log", "Debug virtual peripheral added; no Bluetooth radio was used.");
        call(activity, "showPage", "BLE Scanner");
        call(activity, "notificationArrived");
    }

    private static Object field(Object target, String name) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }

    private static void set(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static void call(Object target, String name, Object... args) throws Exception {
        for (Method method : target.getClass().getDeclaredMethods()) {
            if (method.getName().equals(name) && method.getParameterTypes().length == args.length) {
                method.setAccessible(true);
                method.invoke(target, args);
                return;
            }
        }
        throw new NoSuchMethodException(name);
    }
}
