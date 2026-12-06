package com.bluetoothailab;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.View.MeasureSpec;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.RobolectricTestRunner;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;

/**
 * Renders the real Activity to PNGs on the JVM so the layout can be inspected without a device.
 * Only a rendering aid: it proves the views measure, layout and draw, not that BLE or audio works.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class UiRenderTest {

    private static final int W = 1080;
    private static final int H = 2280;

    @Test
    public void renderEveryScreen() throws Exception {
        ActivityController<MainActivity> first = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity activity = first.get();
        render(activity, "01-dashboard");
        // A second activity, opened straight onto another page, to tell an app bug from a
        // re-render artefact in this harness.
        ActivityController<MainActivity> fresh = Robolectric.buildActivity(MainActivity.class).setup();
        renderPage(fresh.get(), "AI Assistant", "08-assistant-fresh");
        renderPage(activity, "Device Inspector", "02-inspector");
        selectFakeDevice(activity);
        renderPage(activity, "Device Inspector", "09-inspector-selected");
        renderPage(activity, "Device Panel", "03-panel");
        renderPage(activity, "BLE Scanner", "04-scanner");
        renderPage(activity, "Activity Log", "05-log");
        renderPage(activity, "Settings", "06-settings");
        renderPage(activity, "AI Assistant", "07-assistant");
        renderPage(activity, "Classic Scanner", "10-classic");
        addFakeBleDevice(activity, "A4:CF:12:34:56:78", "BtAILab Buds", -54, "0000180f-0000-1000-8000-00805f9b34fb, 0000110b-0000-1000-8000-00805f9b34fb");
        addFakeBleDevice(activity, "7C:2A:31:0B:9E:41", "(name not advertised)", -88, "0000fe9f-0000-1000-8000-00805f9b34fb");
        renderPage(activity, "BLE Scanner", "12-scanner-rows");
        renderPage(activity, "ESP32 Controller", "11-esp32");
    }

    private void renderPage(MainActivity activity, String page, String name) throws Exception {
        Method show = MainActivity.class.getDeclaredMethod("showPage", String.class);
        show.setAccessible(true);
        show.invoke(activity, page);
        render(activity, name);
    }

    /** Puts a synthetic BLE row into the selection so the Inspector can be rendered with content. */
    private void selectFakeDevice(MainActivity activity) throws Exception {
        android.bluetooth.BluetoothAdapter adapter = android.bluetooth.BluetoothAdapter.getDefaultAdapter();
        assert adapter != null;
        android.bluetooth.BluetoothDevice device = adapter.getRemoteDevice("A4:CF:12:34:56:78");
        Class<?> rowClass = Class.forName("com.bluetoothailab.MainActivity$DeviceRow");
        java.lang.reflect.Constructor<?> constructor = rowClass.getDeclaredConstructors()[0];
        constructor.setAccessible(true);
        Object row = constructor.newInstance(device, "BtAILab Buds", -54, "BLE", "0000180f-0000-1000-8000-00805f9b34fb");
        java.lang.reflect.Field selected = MainActivity.class.getDeclaredField("selected");
        selected.setAccessible(true);
        selected.set(activity, row);
    }


    /** Puts synthetic scan rows into the session so the result list can be rendered. */
    private void addFakeBleDevice(MainActivity activity, String address, String name, int rssi, String services) throws Exception {
        android.bluetooth.BluetoothAdapter adapter = android.bluetooth.BluetoothAdapter.getDefaultAdapter();
        android.bluetooth.BluetoothDevice device = adapter.getRemoteDevice(address);
        Class<?> rowClass = Class.forName("com.bluetoothailab.MainActivity$DeviceRow");
        java.lang.reflect.Constructor<?> constructor = rowClass.getDeclaredConstructors()[0];
        constructor.setAccessible(true);
        Object row = constructor.newInstance(device, name, rssi, "BLE", services);
        java.lang.reflect.Field devices = MainActivity.class.getDeclaredField("bleDevices");
        devices.setAccessible(true);
        @SuppressWarnings("unchecked")
        java.util.Map<String, Object> map = (java.util.Map<String, Object>) devices.get(activity);
        map.put(address, row);
    }

    private void render(MainActivity activity, String name) throws Exception {
        View root = activity.getWindow().getDecorView();
        root.measure(MeasureSpec.makeMeasureSpec(W, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(H, MeasureSpec.EXACTLY));
        root.layout(0, 0, W, H);
        Bitmap bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(bitmap));
        File dir = new File("build/ui");
        dir.mkdirs();
        File file = new File(dir, name + ".png");
        FileOutputStream out = new FileOutputStream(file);
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        out.close();
    }
}
