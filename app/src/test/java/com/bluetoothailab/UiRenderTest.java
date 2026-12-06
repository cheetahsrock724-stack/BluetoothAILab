package com.bluetoothailab;

import android.content.Context;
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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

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
        assertHasText(activity, "body", "SECURITY AUDIT");
        // The tone must appear once: the card carries no action and the page has one button.
        assertOnlyAudioCardsOfferATone(activity, "body", 1);
        renderPage(activity, "Device Panel", "03-panel");
        renderPage(activity, "BLE Scanner", "04-scanner");
        renderPage(activity, "Activity Log", "05-log");
        renderPage(activity, "Security Audit", "36-security-audit-empty");
        renderPage(activity, "Settings", "06-settings");
        assertHasText(activity, "body", "RUN DIAGNOSTICS");
        assertHasText(activity, "body", "RUN SESSION SELF-CHECK");
        assertHasText(activity, "body", "RECENT DEVICES: ON");
        assertHasText(activity, "body", "SECURITY AUDIT");
        renderPage(activity, "AI Assistant", "07-assistant");
        assertHasText(activity, "body", "RUN AUTHORIZED AI HACK");
        assertHasText(activity, "body", "SEARCH SIGNAL REFERENCE");
        assertHasText(activity, "body", "OFFLINE SIGNAL REFERENCE");
        renderPage(activity, "Classic Scanner", "10-classic");
        addFakeBleDevice(activity, "A4:CF:12:34:56:78", "BtAILab Buds", -54, "0000180f-0000-1000-8000-00805f9b34fb, 0000110b-0000-1000-8000-00805f9b34fb");
        addFakeBleDevice(activity, "7C:2A:31:0B:9E:41", "(name not advertised)", -88, "0000fe9f-0000-1000-8000-00805f9b34fb");
        renderPage(activity, "BLE Scanner", "12-scanner-rows");
        assertHasText(activity, "body", "HIDE UNNAMED");
        assertHasText(activity, "body", "SIGNAL");
        assertHasText(activity, "bleListHost", "BtAILab Buds");
        assertOnlyAudioCardsOfferATone(activity, "bleListHost", 1);
        // Taller than a phone so the whole result card, including its tone action, is visible.
        renderPage(activity, "BLE Scanner", "17-scanner-tone-action", 1080, 3300);
        renderPage(activity, "ESP32 Controller", "11-esp32");
        addPairedDevices(activity);
        renderPage(activity, "Classic Scanner", "18-classic-paired-tone", 1080, 3300);
        assertOnlyAudioCardsOfferATone(activity, "body", 2);
    }





    /** The full audit page with a synthetic writable serial characteristic. */
    @Test
    public void renderSecurityAuditFindings() throws Exception {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        selectFakeDevice(activity);
        attachFakeGatt(activity);
        renderPage(activity, "Security Audit", "35-security-audit", 1080, 3000);
        assertHasText(activity, "body", "Writable identity characteristic");
        assertHasText(activity, "body", "2a25");
        assertHasText(activity, "body", "HIGH");
        assertHasText(activity, "body", "SCOPE & LIMITS");
    }

    /** At 2x on a 360dp phone the two header status rows read as one left-aligned stack. */
    @Test
    @Config(qualifiers = "w360dp-h740dp-xxhdpi", fontScale = 2.0f)
    public void headerTelemetryStacksCleanly() throws Exception {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        layout(activity, 1080, 2220);
        android.widget.TextView status = (android.widget.TextView) privateField(activity, "status");
        android.widget.TextView scanStatus = (android.widget.TextView) privateField(activity, "scanStatus");
        android.widget.LinearLayout telemetry = (android.widget.LinearLayout) status.getParent();
        android.view.View scanRow = (android.view.View) scanStatus.getParent();
        assertEquals("the status rows must stack at 2x", android.widget.LinearLayout.VERTICAL,
                telemetry.getOrientation());
        int inset = Math.round(activity.getResources().getDisplayMetrics().density * 10f);
        assertEquals("both rows need the same internal inset",
                status.getLeft() + status.getPaddingLeft(),
                scanRow.getLeft() + scanRow.getPaddingLeft());
        assertTrue("the scan row needs a gap below the connection chip",
                scanRow.getTop() >= status.getBottom() + inset / 2);
        assertTrue("the scan row must stay inside the header", scanRow.getRight() <= telemetry.getWidth());
        assertEquals("the scan label must stay on one line", 1, scanStatus.getLayout().getLineCount());
        render(activity, "34-scale2-header", 1080, 2220);
    }

    /** A single populated control card, laid out directly so its action row can be inspected. */
    @Test
    public void renderPanelControlCard() throws Exception {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        android.widget.LinearLayout body = (android.widget.LinearLayout) privateField(activity, "body");
        body.removeAllViews();
        android.bluetooth.BluetoothGattCharacteristic characteristic =
                new android.bluetooth.BluetoothGattCharacteristic(
                        java.util.UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb"),
                        android.bluetooth.BluetoothGattCharacteristic.PROPERTY_READ
                                | android.bluetooth.BluetoothGattCharacteristic.PROPERTY_WRITE
                                | android.bluetooth.BluetoothGattCharacteristic.PROPERTY_NOTIFY,
                        android.bluetooth.BluetoothGattCharacteristic.PERMISSION_READ
                                | android.bluetooth.BluetoothGattCharacteristic.PERMISSION_WRITE);
        DevicePanel.Control control = DevicePanel.control(
                characteristic.getUuid().toString(), characteristic.getProperties());
        java.lang.reflect.Method panelControl = MainActivity.class.getDeclaredMethod(
                "panelControl", android.bluetooth.BluetoothGattCharacteristic.class, DevicePanel.Control.class);
        panelControl.setAccessible(true);
        panelControl.invoke(activity, characteristic, control);
        render(activity, "33-panel-control", 1080, 1300);
        assertHasText(activity, "body", "Battery Level");
    }

    /** Advanced consoles with a selected device and an answer, using a synthetic link in the harness. */
    @Test
    public void renderAdvancedConsoleStates() throws Exception {
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity activity = controller.get();
        selectFakeDevice(activity);
        attachFakeGatt(activity);
        renderPage(activity, "Device Panel", "30-panel-connected", 1080, 3000);
        renderPage(activity, "ESP32 Controller", "31-esp32-connected", 1080, 2600);
        java.lang.reflect.Method answer = MainActivity.class.getDeclaredMethod("answer", String.class);
        answer.setAccessible(true);
        answer.invoke(activity, "Which UUIDs does this service use?");
        renderPage(activity, "AI Assistant", "32-assistant-answer", 1080, 4200);
        assertHasText(activity, "body", "DEVICE PANEL");
        renderPage(activity, "AI Assistant", "33-assistant-ai-hack", 1080, 4200);
        assertHasText(activity, "body", "RUN AUTHORIZED AI HACK");
        assertHasText(activity, "body", "AI HACK");
    }

    /**
     * Starts AI HACK from the assistant page, confirms the authorization dialog, and feeds one
     * characteristic read back through the real callback. The result must return to the assistant,
     * not the Inspector.
     */
    @Test
    public void assistantHackReturnsResultsToAssistant() throws Exception {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        org.robolectric.Shadows.shadowOf(activity.getApplication())
                .grantPermissions(android.Manifest.permission.BLUETOOTH_SCAN,
                        android.Manifest.permission.BLUETOOTH_CONNECT);
        org.robolectric.Shadows.shadowOf(android.bluetooth.BluetoothAdapter.getDefaultAdapter()).setEnabled(true);
        selectFakeDevice(activity);
        attachFakeGatt(activity);
        makeSessionConnected(activity);
        renderPage(activity, "AI Assistant", "39-assistant-before-hack", 1080, 4200);
        android.widget.Button action = findButton(activity, "RUN AUTHORIZED AI HACK");
        assertNotNull("assistant must offer the AI HACK action", action);
        action.performClick();

        android.app.AlertDialog dialog = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull("AI HACK must ask for authorization", dialog);
        android.widget.Button confirm = dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE);
        assertNotNull("authorization dialog must have a confirm action", confirm);
        confirm.performClick();
        org.robolectric.shadows.ShadowLooper.idleMainLooper();

        android.bluetooth.BluetoothGatt gatt = (android.bluetooth.BluetoothGatt)
                field(activity, "gatt");
        android.bluetooth.BluetoothGattCharacteristic serial =
                gatt.getServices().get(0).getCharacteristics().get(0);
        serial.setValue(new byte[]{0x31, 0x32, 0x33});
        android.bluetooth.BluetoothGattCallback callback = (android.bluetooth.BluetoothGattCallback)
                field(activity, "gattCallback");
        callback.onCharacteristicRead(gatt, serial, 0);
        org.robolectric.shadows.ShadowLooper.idleMainLooper();

        assertEquals("AI Assistant", field(activity, "page"));
        assertHasText(activity, "body", "HACK RESULTS");
        assertHasText(activity, "body", "Values: 1");
        assertHasText(activity, "body", "Serial Number");
        assertHasText(activity, "body", "EXPLAIN HACK RESULTS");
        renderPage(activity, "AI Assistant", "40-assistant-hack-results", 1080, 4600);
    }

    /** The AUDIO ROUTES card must show a failed AudioTrack instead of claiming phone-speaker playback. */
    @Test
    public void failedToneIsShownInAudioRoutesCard() throws Exception {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        selectFakeDevice(activity);
        setField(activity, "lastToneRoute",
                ToneReport.failure("AudioTrack write returned 0 of 139356 samples"));
        renderPage(activity, "Device Inspector", "38-tone-failure", 1080, 3300);
        assertHasText(activity, "body", "LAST TONE");
        assertHasText(activity, "body", "test tone failed");
        assertHasText(activity, "body", "AudioTrack write returned 0 of 139356 samples");
    }

    @Test
    public void routeDiagnosticShowsOutputsAttemptsAndFinalRoute() throws Exception {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        selectFakeDevice(activity);
        ToneTrace trace = new ToneTrace();
        trace.output("BtAILab Buds · Bluetooth media (A2DP) (#12)", true);
        trace.output("BtAILab Buds · Bluetooth call audio (SCO) (#13)", false);
        trace.attempt("First try — Bluetooth music", "this phone's speaker");
        trace.attempt("Second try — Android's normal music route", "this phone's speaker");
        trace.attempt("Third try — Bluetooth call mode", "could not start");
        trace.attempt("Last try — phone speaker", "this phone's speaker");
        trace.finalRoute("this phone's speaker");
        setField(activity, "lastToneRoute", "this phone's speaker");
        setField(activity, "lastToneTrace", trace);
        setField(activity, "lastAudioCheck", AudioCheck.of(true,
                "BtAILab Buds · Bluetooth media (A2DP)", true,
                AudioRoute.BUILTIN_SPEAKER, "this phone's speaker"));
        renderPage(activity, "Device Inspector", "41-route-diagnostic", 1080, 3800);
        assertHasText(activity, "body", "ROUTE DIAGNOSTIC");
        assertHasText(activity, "body", "App request: accepted");
        assertHasText(activity, "body", "App request: rejected");
        assertHasText(activity, "body", "First try — Bluetooth music");
        assertHasText(activity, "body", "Final: phone speaker");
        assertHasText(activity, "body", "COPY DIAGNOSTIC");
        findButton(activity, "COPY DIAGNOSTIC").performClick();
        android.content.ClipboardManager clipboard = (android.content.ClipboardManager)
                activity.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
        String copied = clipboard.getPrimaryClip().getItemAt(0).getText().toString();
        assertTrue(copied, copied.contains("BLUETOOTH AUDIO CHECK"));
        assertTrue(copied, copied.contains("Media audio: ON"));
        assertTrue(copied, copied.contains("Phone speaker selected: YES"));
        assertTrue(copied, copied.contains("ROUTE DIAGNOSTIC"));
        assertTrue(copied, copied.contains("First try — Bluetooth music"));
    }

    @Test
    public void bluetoothAudioCheckShowsPlainAnswers() throws Exception {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        selectFakeDevice(activity);
        setField(activity, "lastAudioCheck", AudioCheck.of(true,
                "BtAILab Buds · Bluetooth media (A2DP)", true,
                AudioRoute.BUILTIN_SPEAKER, "this phone's speaker"));
        renderPage(activity, "Device Inspector", "43-audio-check", 1080, 3900);
        assertHasText(activity, "body", "BLUETOOTH AUDIO CHECK");
        assertHasText(activity, "body", "CHECK AUDIO");
        assertHasText(activity, "body", "Media audio: ON");
        assertHasText(activity, "body", "Earbuds for music: YES");
        assertHasText(activity, "body", "Phone speaker selected: YES");
        assertHasText(activity, "body", "silent route probe");
    }

    private Object field(MainActivity activity, String name) throws Exception {
        java.lang.reflect.Field field = MainActivity.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(activity);
    }

    private void setField(MainActivity activity, String name, Object value) throws Exception {
        java.lang.reflect.Field field = MainActivity.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(activity, value);
    }

    /** Makes the real session accept reads through the synthetic GATT link used by the harness. */
    private void makeSessionConnected(MainActivity activity) throws Exception {
        android.bluetooth.BluetoothGatt gatt = (android.bluetooth.BluetoothGatt) field(activity, "gatt");
        AndroidGattTransport transport = (AndroidGattTransport) field(activity, "transport");
        transport.setGatt(gatt);
        GattSession session = (GattSession) field(activity, "session");
        java.lang.reflect.Field connected = GattSession.class.getDeclaredField("connected");
        connected.setAccessible(true);
        connected.setBoolean(session, true);
        java.lang.reflect.Field status = GattSession.class.getDeclaredField("status");
        status.setAccessible(true);
        status.set(session, "Connected · GATT services discovered");
    }

    private android.widget.Button findButton(MainActivity activity, String label) throws Exception {
        return findButtonIn((View) field(activity, "body"), label);
    }

    private android.widget.Button findButtonIn(View view, String label) {
        if (view instanceof android.widget.Button
                && ((android.widget.Button) view).getText().toString().contains(label)) {
            return (android.widget.Button) view;
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                android.widget.Button found = findButtonIn(group.getChildAt(i), label);
                if (found != null) return found;
            }
        }
        return null;
    }

    /** Mirrors the service/characteristic shape Android reports after discovery, without a radio. */
    private void attachFakeGatt(MainActivity activity) throws Exception {
        android.bluetooth.BluetoothDevice device = android.bluetooth.BluetoothAdapter.getDefaultAdapter()
                .getRemoteDevice("A4:CF:12:34:56:78");
        android.bluetooth.BluetoothGatt gatt = org.robolectric.shadows.ShadowBluetoothGatt.newInstance(device);
        android.bluetooth.BluetoothGattService service = new android.bluetooth.BluetoothGattService(
                java.util.UUID.fromString("0000180a-0000-1000-8000-00805f9b34fb"),
                android.bluetooth.BluetoothGattService.SERVICE_TYPE_PRIMARY);
        service.addCharacteristic(new android.bluetooth.BluetoothGattCharacteristic(
                java.util.UUID.fromString("00002a25-0000-1000-8000-00805f9b34fb"),
                android.bluetooth.BluetoothGattCharacteristic.PROPERTY_READ
                        | android.bluetooth.BluetoothGattCharacteristic.PROPERTY_WRITE,
                android.bluetooth.BluetoothGattCharacteristic.PERMISSION_READ
                        | android.bluetooth.BluetoothGattCharacteristic.PERMISSION_WRITE));
        org.robolectric.shadows.ShadowBluetoothGatt shadow =
                (org.robolectric.shadows.ShadowBluetoothGatt) org.robolectric.shadow.api.Shadow.extract(gatt);
        shadow.addDiscoverableService(service);
        gatt.discoverServices();
        java.lang.reflect.Field field = MainActivity.class.getDeclaredField("gatt");
        field.setAccessible(true);
        field.set(activity, gatt);
    }

    /** The Spanish resources must actually reach the real screens, not just the resource files. */
    @Test
    @Config(sdk = 33, qualifiers = "es-rES-w411dp-h891dp-xxhdpi")
    public void spanishCopyIsRendered() throws Exception {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        activity.getWindow().getDecorView().measure(
                View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        activity.getWindow().getDecorView().layout(0, 0, W, H);
        assertHasText(activity, "body", "CUBIERTA DE CONTROL");
        assertHasText(activity, "body", "RADAR EN VIVO");
        assertHasText(activity, "body", "SE NECESITA ACCESO A BLUETOOTH");
        assertHasText(activity, "header", "NO CONECTADO");
        assertHasText(activity, "body", "ABRIR ESCÁNER");
        render(activity, "26-spanish-dashboard");
        renderPage(activity, "BLE Scanner", "27-spanish-scanner");
        assertHasText(activity, "body", "ESCÁNER");
        assertHasText(activity, "body", "LIMPIAR");
        renderPage(activity, "Security Audit", "37-spanish-audit");
        assertHasText(activity, "body", "AUDITORÍA DE SEGURIDAD");
        assertHasText(activity, "body", "Selecciona un dispositivo");
    }

    /** An opt-in remembered device must be visible on the Dashboard across an app start. */
    @Test
    public void rememberedDevicesAppearOnDashboard() throws Exception {
        android.content.SharedPreferences prefs = org.robolectric.RuntimeEnvironment.getApplication()
                .getSharedPreferences("bluetoothailab", Context.MODE_PRIVATE);
        RecentDevices devices = new RecentDevices();
        devices.add(new RecentDevices.Entry("BtAILab Buds", "A4:CF:12:34:56:78", "BLE",
                -54, System.currentTimeMillis(), BondState.NONE));
        prefs.edit().putString("recent_devices", devices.encode()).putBoolean("remember_recent", true).apply();
        try {
            ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup();
            MainActivity activity = controller.get();
            render(activity, "24-recent-dashboard");
            assertHasText(activity, "body", "RECENTLY SEEN");
            assertHasText(activity, "body", "BtAILab Buds");
        } finally {
            prefs.edit().clear().apply();
        }
    }

    private void assertHasText(MainActivity activity, String hostField, String expected) throws Exception {
        java.lang.reflect.Field field = MainActivity.class.getDeclaredField(hostField);
        field.setAccessible(true);
        assertTrue("missing \"" + expected + "\" in " + hostField,
                hasText((View) field.get(activity), expected));
    }

    private boolean hasText(View view, String expected) {
        if (view instanceof android.widget.TextView
                && ((android.widget.TextView) view).getText().toString().contains(expected)) {
            return true;
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (hasText(group.getChildAt(i), expected)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Only cards the class or UUIDs mark as audio offer their own tone action. */
    private void assertOnlyAudioCardsOfferATone(MainActivity activity, String hostField, int expected)
            throws Exception {
        java.lang.reflect.Field field = MainActivity.class.getDeclaredField(hostField);
        field.setAccessible(true);
        View host = (View) field.get(activity);
        assertEquals(expected, countToneButtons(host));
    }

    /**
     * Three paired devices as Android would report them: an audio-class one, an earbud that reports
     * no class but has audio UUIDs cached, and a keyboard that is neither.
     */
    private void addPairedDevices(MainActivity activity) throws Exception {
        java.lang.reflect.Field adapterField = MainActivity.class.getDeclaredField("adapter");
        adapterField.setAccessible(true);
        android.bluetooth.BluetoothAdapter adapter =
                (android.bluetooth.BluetoothAdapter) adapterField.get(activity);
        assert adapter != null;
        org.robolectric.Shadows.shadowOf(activity.getApplication())
                .grantPermissions(android.Manifest.permission.BLUETOOTH_SCAN,
                        android.Manifest.permission.BLUETOOTH_CONNECT);
        java.util.Set<android.bluetooth.BluetoothDevice> bonded = new java.util.HashSet<>();
        bonded.add(pairedDevice(adapter, "C8:1F:66:AA:BB:CC", "Paired Buds", 0x0404, null));
        bonded.add(pairedDevice(adapter, "04:5D:4B:AA:BB:CC", "Cleer Buds", null,
                "0000110b-0000-1000-8000-00805f9b34fb"));
        bonded.add(pairedDevice(adapter, "18:00:2D:11:22:33", "Paired Keyboard", 0x0540, null));
        org.robolectric.Shadows.shadowOf(adapter).setBondedDevices(bonded);
    }

    private android.bluetooth.BluetoothDevice pairedDevice(
            android.bluetooth.BluetoothAdapter adapter, String address, String name,
            Integer deviceClass, String audioUuid) throws Exception {
        android.bluetooth.BluetoothDevice device = adapter.getRemoteDevice(address);
        org.robolectric.shadows.ShadowBluetoothDevice shadow = org.robolectric.Shadows.shadowOf(device);
        shadow.setName(name);
        shadow.setBondState(android.bluetooth.BluetoothDevice.BOND_BONDED);
        if (deviceClass != null) {
            // The platform constructor is hidden; the harness mirrors what a real class value holds.
            java.lang.reflect.Constructor<android.bluetooth.BluetoothClass> constructor =
                    android.bluetooth.BluetoothClass.class.getDeclaredConstructor(int.class);
            constructor.setAccessible(true);
            shadow.setBluetoothClass(constructor.newInstance(deviceClass));
        }
        if (audioUuid != null) {
            shadow.setUuids(new android.os.ParcelUuid[]{
                    android.os.ParcelUuid.fromString(audioUuid)});
        }
        return device;
    }

    private int countToneButtons(View view) {
        int count = 0;
        if (view instanceof android.widget.Button
                && ((android.widget.Button) view).getText().toString().startsWith("PLAY TEST TONE")) {
            count++;
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                count += countToneButtons(group.getChildAt(i));
            }
        }
        return count;
    }

    /**
     * The smallest phone width the app targets at the largest supported font scale: the navigation
     * must stay readable and every chip 48dp tall, which a default-size render cannot show.
     */
    @Test
    @Config(qualifiers = "w360dp-h740dp-xxhdpi", fontScale = 1.3f)
    public void renderAt360dpAndLargeFontScale() throws Exception {
        final int w = 1080, h = 2220;
        // Ask for the blocked state, so the longest permission chip label is the one measured.
        org.robolectric.RuntimeEnvironment.getApplication()
                .getSharedPreferences("bluetoothailab", android.content.Context.MODE_PRIVATE)
                .edit().putBoolean("permissions_asked", true).commit();
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity activity = controller.get();
        render(activity, "13-small-dashboard", w, h);
        renderPage(activity, "Settings", "16-small-settings", w, h);
        assertCardChipsAreReadable(activity, "body");
        // Taller than a phone, so the stacked permission rows and their chips are visible.
        render(activity, "19-small-settings-tall", w, 3300);
        selectFakeDevice(activity);
        renderPage(activity, "Device Inspector", "14-small-inspector-selected", w, h);
        assertCardChipsAreReadable(activity, "body");
        addFakeBleDevice(activity, "A4:CF:12:34:56:78", "BtAILab Buds", -54, "0000180f-0000-1000-8000-00805f9b34fb, 0000110b-0000-1000-8000-00805f9b34fb");
        addFakeBleDevice(activity, "7C:2A:31:0B:9E:41", "(name not advertised)", -88, "0000fe9f-0000-1000-8000-00805f9b34fb");
        renderPage(activity, "BLE Scanner", "15-small-scanner-rows", w, h);
        assertCardChipsAreReadable(activity, "bleListHost");
        assertChipsAreReadableAndTappable(activity);
        assertScrollBehaviour(activity, w, h);
        sweepAllPages(activity, w, h, "1.3");
    }

    /**
     * The same phone at double the normal font size. Anything that wrapped, clipped or shrank at
     * 1.3 is measured again here, where there is half as much room per label.
     */
    @Test
    @Config(qualifiers = "w360dp-h740dp-xxhdpi", fontScale = 2.0f)
    public void renderAt360dpAndFontScale2() throws Exception {
        final int w = 1080, h = 2220;
        org.robolectric.RuntimeEnvironment.getApplication()
                .getSharedPreferences("bluetoothailab", android.content.Context.MODE_PRIVATE)
                .edit().putBoolean("permissions_asked", true).commit();
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        render(activity, "20-scale2-dashboard", w, h);
        selectFakeDevice(activity);
        addFakeBleDevice(activity, "A4:CF:12:34:56:78", "BtAILab Buds", -54, "0000180f-0000-1000-8000-00805f9b34fb, 0000110b-0000-1000-8000-00805f9b34fb");
        addFakeBleDevice(activity, "7C:2A:31:0B:9E:41", "(name not advertised)", -88, "0000fe9f-0000-1000-8000-00805f9b34fb");
        renderPage(activity, "BLE Scanner", "21-scale2-scanner", w, h);
        renderPage(activity, "Settings", "22-scale2-settings", w, h);
        renderPage(activity, "Device Inspector", "23-scale2-inspector", w, h);
        assertChipsAreReadableAndTappable(activity);
        sweepAllPages(activity, w, h, "2.0");
    }

    /**
     * Lays out every screen at one text scale and reports every label under 10sp and every
     * single-line label wider than its view, all at once so one run gives the whole inventory.
     */
    private void sweepAllPages(MainActivity activity, int width, int height, String scale)
            throws Exception {
        String[] pages = {"Dashboard", "BLE Scanner", "Classic Scanner", "Devices", "Device Inspector",
                "Device Panel", "ESP32 Controller", "AI Assistant", "Security Audit", "Activity Log", "Settings"};
        float scaledDensity = activity.getResources().getDisplayMetrics().scaledDensity;
        float minPx = 10f * scaledDensity;
        StringBuilder problems = new StringBuilder();
        for (String page : pages) {
            openPage(activity, page);
            layout(activity, width, height);
            java.util.List<android.widget.TextView> texts = new java.util.ArrayList<>();
            collectTexts(activity.getWindow().getDecorView(), texts);
            assertFalse("no text laid out on " + page, texts.isEmpty());
            for (android.widget.TextView view : texts) {
                String text = view.getText().toString();
                if (view.getTextSize() + 0.5f < minPx) {
                    problems.append(scale).append(' ').append(page).append(": \"").append(text)
                            .append("\" is ").append(view.getTextSize() / scaledDensity)
                            .append("sp, below 10sp\n");
                }
                if (overflowsItsContainer(view)) {
                    problems.append(scale).append(' ').append(page).append(": \"").append(text)
                            .append("\" extends past its container\n");
                }
                android.text.Layout layout = view.getLayout();
                if (layout != null && view.getMaxLines() > 0
                        && layout.getLineCount() > view.getMaxLines()) {
                    problems.append(scale).append(' ').append(page).append(": \"").append(text)
                            .append("\" wraps into ").append(layout.getLineCount())
                            .append(" lines, more than its ").append(view.getMaxLines()).append('\n');
                }
                if (view.getMaxLines() != 1) {
                    continue;
                }
                float available = view.getWidth() - view.getPaddingLeft() - view.getPaddingRight();
                float used = layout == null || layout.getLineCount() == 0 ? 0 : layout.getLineWidth(0);
                if (layout == null || layout.getLineCount() > 1 || used > available + 1f) {
                    problems.append(scale).append(' ').append(page).append(": \"").append(text)
                            .append("\" needs ").append(used).append("px of ").append(available)
                            .append(" and is clipped\n");
                }
            }
        }
        assertTrue("layout problems:\n" + problems, problems.length() == 0);
    }

    /**
     * The large-text nav must say that more screens exist and fade the edge that hides them, then
     * drop the fade once the row is scrolled to its end.
     */
    private void assertLargeTextNavIsDiscoverable(MainActivity activity) throws Exception {
        android.os.Looper looper = android.os.Looper.getMainLooper();
        org.robolectric.Shadows.shadowOf(looper).idle();
        android.widget.TextView hint = (android.widget.TextView) privateField(activity, "navHint");
        assertNotNull("large-text nav has no scroll hint", hint);
        assertEquals("the scroll hint must be visible", View.VISIBLE, hint.getVisibility());
        assertTrue("the hint should name the swipe gesture",
                hint.getText().toString().contains("SWIPE FOR MORE"));
        View fade = (View) privateField(activity, "navFade");
        assertNotNull("large-text nav has no edge fade", fade);
        assertEquals("the fade should mark hidden chips at the start", View.VISIBLE, fade.getVisibility());
        android.widget.HorizontalScrollView sc =
                (android.widget.HorizontalScrollView) privateField(activity, "navScroll");
        View row = sc.getChildAt(0);
        assertTrue("the nav row must be wider than its viewport for this check",
                row.getWidth() > sc.getWidth());
        sc.scrollTo(row.getWidth(), 0);
        org.robolectric.Shadows.shadowOf(looper).idle();
        assertEquals("the fade must disappear at the end of the row", View.GONE, fade.getVisibility());
        sc.scrollTo(0, 0);
        org.robolectric.Shadows.shadowOf(looper).idle();
        assertEquals("the fade must return at the start of the row", View.VISIBLE, fade.getVisibility());
    }

    /** A refresh of the same page keeps the reader's position; a different page opens at the top. */
    private void assertScrollBehaviour(MainActivity activity, int w, int h) throws Exception {
        android.widget.ScrollView scroll =
                (android.widget.ScrollView) privateField(activity, "scroll");
        openPage(activity, "Dashboard");
        layout(activity, w, h);
        scroll.scrollTo(0, 200);
        assertEquals("the test needs a scrollable dashboard", 200, scroll.getScrollY());
        openPage(activity, "Dashboard");
        layout(activity, w, h);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals("a same-page rebuild must keep the scroll position", 200, scroll.getScrollY());
        openPage(activity, "Settings");
        layout(activity, w, h);
        assertEquals("a different page must open at the top", 0, scroll.getScrollY());
    }

    private Object privateField(MainActivity activity, String name) throws Exception {
        java.lang.reflect.Field field = MainActivity.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(activity);
    }

    private boolean navScrolls(MainActivity activity) throws Exception {
        return containsScroll((View) privateField(activity, "navInner"));
    }

    private boolean containsScroll(View view) {
        if (view instanceof android.widget.HorizontalScrollView) {
            return true;
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (containsScroll(group.getChildAt(i))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** True when a view is drawn past a parent's content box, which clips it without wrapping. */
    private boolean overflowsItsContainer(View view) {
        View child = view;
        android.view.ViewParent parent = child.getParent();
        while (parent instanceof View) {
            View host = (View) parent;
            if (host instanceof android.widget.HorizontalScrollView) {
                return false;
            }
            if (child.getRight() > host.getWidth() - host.getPaddingRight() + 1
                    || child.getLeft() < host.getPaddingLeft() - 1) {
                return true;
            }
            child = host;
            parent = host.getParent();
        }
        return false;
    }

    private void collectTexts(View view, java.util.List<android.widget.TextView> out) {
        if (view instanceof android.widget.TextView && ((android.widget.TextView) view).getText().length() > 0) {
            out.add((android.widget.TextView) view);
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                collectTexts(group.getChildAt(i), out);
            }
        }
    }

    /**
     * Every chip label inside a card must be at least 10sp and drawn on one line inside its own
     * width, so a small screen with large text cannot shrink or clip the signal, bond or permission
     * state. Buttons and text fields are skipped; only backgrounded labels count as chips.
     */
    private void assertCardChipsAreReadable(MainActivity activity, String hostField)
            throws Exception {
        java.lang.reflect.Field field = MainActivity.class.getDeclaredField(hostField);
        field.setAccessible(true);
        java.util.List<android.widget.TextView> chips = new java.util.ArrayList<>();
        collectChips((View) field.get(activity), chips);
        assertFalse("no chip labels inside " + hostField, chips.isEmpty());
        float minPx = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 10f,
                activity.getResources().getDisplayMetrics());
        for (android.widget.TextView chip : chips) {
            String text = chip.getText().toString();
            assertTrue(text + " is " + chip.getTextSize() + "px, below 10sp",
                    chip.getTextSize() + 0.5f >= minPx);
            android.text.Layout layout = chip.getLayout();
            assertNotNull(text + " was not laid out", layout);
            float available = chip.getWidth() - chip.getPaddingLeft() - chip.getPaddingRight();
            assertEquals(text + " wraps inside its chip", 1, layout.getLineCount());
            assertTrue(text + " needs " + layout.getLineWidth(0) + "px of " + available,
                    layout.getLineWidth(0) <= available + 1f);
        }
    }

    private void collectChips(View view, java.util.List<android.widget.TextView> out) {
        if (view instanceof android.widget.TextView && !(view instanceof android.widget.Button)
                && !(view instanceof android.widget.EditText) && view.getBackground() != null
                && ((android.widget.TextView) view).getText().length() > 0) {
            out.add((android.widget.TextView) view);
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                collectChips(group.getChildAt(i), out);
            }
        }
    }

    /**
     * Reads the measured navigation chips: every one must be at least 48dp tall and wide enough for
     * its whole label, so a small screen with large text cannot clip a screen name.
     */
    private void assertChipsAreReadableAndTappable(MainActivity activity) throws Exception {
        java.lang.reflect.Field field = MainActivity.class.getDeclaredField("navTabs");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        java.util.Map<View, String> tabs = (java.util.Map<View, String>) field.get(activity);
        assertEquals("four bottom navigation tabs", 4, tabs.size());
        float density = activity.getResources().getDisplayMetrics().density;
        int minHeight = (int) (48 * density + 0.5f);
        for (java.util.Map.Entry<View, String> entry : tabs.entrySet()) {
            View tab = entry.getKey();
            assertTrue(entry.getValue() + " tab is " + tab.getHeight() + "px tall, below 48dp",
                    tab.getHeight() >= minHeight);
            assertNotNull(entry.getValue() + " tab has no accessibility label", tab.getContentDescription());
        }
    }

    private void renderPage(MainActivity activity, String page, String name) throws Exception {
        renderPage(activity, page, name, W, H);
    }

    private void renderPage(MainActivity activity, String page, String name, int width, int height) throws Exception {
        openPage(activity, page);
        render(activity, name, width, height);
    }

    private void openPage(MainActivity activity, String page) throws Exception {
        Method show = MainActivity.class.getDeclaredMethod("showPage", String.class);
        show.setAccessible(true);
        show.invoke(activity, page);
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
        render(activity, name, W, H);
    }

    private void render(MainActivity activity, String name, int width, int height) throws Exception {
        layout(activity, width, height);
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        // Warm the native text/display-list cache, then draw the finished frame. Some platform
        // controls do not paint their label on the first draw under Robolectric native graphics;
        // the second pass is the rendered frame a device shows.
        activity.getWindow().getDecorView().draw(canvas);
        activity.getWindow().getDecorView().draw(canvas);
        File dir = new File("build/ui");
        dir.mkdirs();
        File file = new File(dir, name + ".png");
        FileOutputStream out = new FileOutputStream(file);
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        out.close();
    }

    private void layout(MainActivity activity, int width, int height) {
        View root = activity.getWindow().getDecorView();
        root.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
        root.layout(0, 0, width, height);
    }
}
