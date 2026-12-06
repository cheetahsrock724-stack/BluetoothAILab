package com.bluetoothailab;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;


import java.io.File;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Native, foreground-only Bluetooth lab. All device rows originate from Android Bluetooth APIs. */
public class MainActivity extends Activity {
    private static final int REQ_PERMS = 42;
    private static final int REQ_ENABLE = 43;
    private static final String PREFS = "bluetoothailab";
    private static final String KEY_PERMISSIONS_ASKED = "permissions_asked";
    private static final int REQ_EXPORT_CSV = 44, REQ_EXPORT_JSON = 45, REQ_EXPORT_STREAM = 46;
    private static final String KEY_PINNED = "pinned_devices", KEY_RECENT = "recent_devices", KEY_REMEMBER = "remember_recent";
    private static final int GATT_TIMEOUT_MS = 8000;
    private static final int CONNECT_TIMEOUT_MS = 15000;
    private static final int NOTIFICATION_ROWS_SHOWN = 20;
    private static final String KEY_SNAPSHOT = "session_snapshot";
    private final int BG = Ui.BG, CYAN = Ui.ACCENT, MUTED = Ui.MUTED;
    private final AudioOut audioOut = new AudioOut(this);
    private LinearLayout root, body, header, bottomNav;
    private ScrollView scroll;
    private final Map<View, String> navTabs = new LinkedHashMap<>();
    private final Map<View, LabIcon> navTabIcons = new LinkedHashMap<>();
    private final Map<View, TextView> navTabLabels = new LinkedHashMap<>();
    private final Map<View, View> navTabBars = new LinkedHashMap<>();
    private TextView status, scanStatus, scanDuration, heroCount, heroMix;
    private View scanDot;
    private RadarView radar;
    private long scanStartedAt, scanElapsedMs;
    private boolean scanClockRunning;
    private BluetoothAdapter adapter;
    private BluetoothLeScanner bleScanner;
    private boolean scanning = false, classicDiscovering = false, classicReceiverRegistered = false, askedPermissions = false;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, DeviceRow> bleDevices = new LinkedHashMap<>(), classicDevices = new LinkedHashMap<>();
    private final ActivityLog activityLog = new ActivityLog();
    private String page = "Dashboard";
    private DeviceRow selected;
    private BluetoothGatt gatt;
    private boolean initialized = false;
    private String pendingExport;
    private final AndroidGattTransport transport = new AndroidGattTransport();
    private SessionStore sessionStore;
    private GattSession session;
    private DeviceRow connectTarget;
    private final BondRetry bondRetry = new BondRetry();
    private boolean bondReceiverRegistered = false;
    private int cacheRefreshes;
    private boolean hackArmed, hackRunActive;
    private int hackReadable, hackReads, hackReadTarget;
    private final HackReport hackReport = new HackReport();
    private String hackOriginPage;
    private final Map<String, TextView> panelValues = new LinkedHashMap<>();
    private final Map<String, String> descriptorReadings = new LinkedHashMap<>();
    private final Map<String, byte[]> infoValues = new LinkedHashMap<>();
    private int infoReads, infoReadTarget;
    private boolean infoRunActive;
    private final Map<String, String> panelLastValues = new LinkedHashMap<>();
    private BluetoothGatt ignoredGatt;
    private final NotificationLog notifications = new NotificationLog();
    private final List<SessionSnapshot.Subscription> rearmSubscriptions = new ArrayList<>();
    private LinearLayout bleListHost;
    private TextView bleCount;
    private TextView latestDetails, notificationSummary, notificationStatsLine;
    private LinearLayout notificationList;
    private boolean emphasisUsed;
    private TextView soundDetails;
    private TextView soundToneDetails;
    private TextView soundDiagnostic;
    private TextView audioCheckDetails;
    private TextView notificationTrend;
    private boolean refreshPending;
    private RecentDevices recentDevices = new RecentDevices();
    private final Set<String> pinned = new LinkedHashSet<>();
    private boolean rememberRecent = true;
    private final Set<String> animatedDevices = new LinkedHashSet<>();
    private String bleQuery = "";
    private boolean hideUnnamed;
    private ScanFilter.Sort bleSort = ScanFilter.Sort.SIGNAL;
    private final LinkQuality linkQuality = new LinkQuality();
    private String lastToneRoute = "not played yet";
    private ToneTrace lastToneTrace = ToneTrace.empty();
    private AudioCheck lastAudioCheck;
    private final Runnable refreshRunnable = new Runnable() {
        @Override public void run() {
            refreshPending = false;
            if ("BLE Scanner".equals(page)) renderBleList();
            else if ("Dashboard".equals(page)) {
                if (scanning || classicDiscovering) updateDashboardLive();
                else showPage(page);
            } else if ("Classic Scanner".equals(page)) showPage(page);
        }
    };
    private final Runnable scanClock = new Runnable() {
        @Override public void run() {
            if (!scanning && !classicDiscovering) return;
            scanElapsedMs = System.currentTimeMillis() - scanStartedAt;
            paintScanDuration();
            handler.postDelayed(this, 1000);
        }
    };

    private static class DeviceRow {
        BluetoothDevice device; String name, address, source, services="", adv=""; int rssi; long seen; int bond=BondState.NONE;
        DeviceRow(BluetoothDevice d, String n, int r, String src, String uuids) { device=d; name=n; address=d.getAddress(); bond=bondOf(d); rssi=r; source=src; services=uuids; seen=System.currentTimeMillis(); }
        /** A row can be built before the connect permission is granted, so a refused read is not fatal. */
        private static int bondOf(BluetoothDevice d) { try { return d.getBondState(); } catch (SecurityException e) { return BondState.NONE; } }
    }


    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        askedPermissions=getPreferences().getBoolean(KEY_PERMISSIONS_ASKED,false);loadStoredLists();
        BluetoothManager manager=(BluetoothManager)getSystemService(BLUETOOTH_SERVICE); adapter=manager==null?null:manager.getAdapter();
        sessionStore=new SessionStore(new File(getFilesDir(),"sessions")); sessionStore.pruneIncomplete(); buildShell(); createSession();
        boolean restored=restore(state); if(!restored)showPage("Dashboard"); initialized=true;
        log(restored?"Session restored after Android recreated the screen.":"App opened; Bluetooth actions are foreground-only.");
    }

    private void buildShell() {
        root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackground(Ui.backdrop(this));
        header=new LinearLayout(this); header.setOrientation(LinearLayout.VERTICAL); header.setPadding(dp(18),dp(12),dp(18),dp(10)); header.setBackgroundColor(Ui.BG);
        LinearLayout brandRow=new LinearLayout(this); brandRow.setOrientation(LinearLayout.HORIZONTAL); brandRow.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout logoBox=new FrameLayout(this); logoBox.setBackground(Ui.iconTile(this,Ui.ACCENT));
        LabIcon logo=new LabIcon(this,LabIcon.BLUETOOTH,Ui.ACCENT); logoBox.addView(logo,new FrameLayout.LayoutParams(dp(24),dp(24),Gravity.CENTER));
        brandRow.addView(logoBox,new LinearLayout.LayoutParams(dp(40),dp(40)));
        LinearLayout brandText=new LinearLayout(this); brandText.setOrientation(LinearLayout.VERTICAL);
        brandText.setPadding(dp(12),0,0,0);
        TextView brand=Ui.label(this,"BLUETOOTH AI LAB",Ui.TEXT,15.5f,.10f,true); brand.setSingleLine(true); brand.setEllipsize(TextUtils.TruncateAt.END); brandText.addView(brand);
        if(getResources().getConfiguration().fontScale>=1.8f){brand.setTextSize(11f);brand.setLetterSpacing(0f);brand.setSingleLine(true);}
        TextView sub=Ui.label(this,getString(R.string.lab_subtitle),Ui.MUTED,9f,.14f,true); sub.setSingleLine(true); sub.setEllipsize(TextUtils.TruncateAt.END); sub.setTextScaleX(.9f); sub.setPadding(0,dp(3),0,0); brandText.addView(sub);
        LinearLayout.LayoutParams btlp=new LinearLayout.LayoutParams(0,-2,1); brandRow.addView(brandText,btlp);
        FrameLayout settingsButton=new FrameLayout(this); settingsButton.setBackground(Ui.button(this)); settingsButton.setClickable(true); settingsButton.setFocusable(true);
        settingsButton.setContentDescription(getString(R.string.tab_settings));
        settingsButton.addView(new LabIcon(this,LabIcon.SETTINGS,Ui.MUTED),new FrameLayout.LayoutParams(dp(21),dp(21),Gravity.CENTER));
        settingsButton.setOnClickListener(v->showPage("Settings"));
        LinearLayout.LayoutParams sblp=new LinearLayout.LayoutParams(dp(40),dp(40)); sblp.setMargins(dp(8),0,0,0); brandRow.addView(settingsButton,sblp);
        header.addView(brandRow);
        boolean stacked=getResources().getConfiguration().fontScale>=1.5f;
        LinearLayout telemetry=new LinearLayout(this); telemetry.setOrientation(stacked?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL); telemetry.setGravity(Gravity.CENTER_VERTICAL);
        status=Ui.label(this,getString(R.string.state_ready),Ui.MUTED,10f,.08f,true); status.setSingleLine(true); status.setEllipsize(TextUtils.TruncateAt.END); status.setPadding(dp(10),dp(5),dp(10),dp(5)); status.setBackground(Ui.chip(Ui.MUTED,dp(8)));
        telemetry.addView(status,new LinearLayout.LayoutParams(-2,-2));
        LinearLayout scanRow=new LinearLayout(this); scanRow.setOrientation(LinearLayout.HORIZONTAL); scanRow.setGravity(Gravity.CENTER_VERTICAL);
        if(stacked){
            // Match the connection chip's inset and height so the two status rows form one tidy stack.
            scanRow.setPadding(dp(10),dp(5),dp(10),dp(5));
            scanRow.setBackground(Ui.rounded(Ui.SURFACE,dp(8),Math.max(1,dp(1)),Ui.STROKE));
        }
        scanDot=new View(this); scanDot.setBackground(Ui.rounded(Ui.MUTED,dp(4),0,0));
        LinearLayout.LayoutParams dlp=new LinearLayout.LayoutParams(dp(5),dp(5)); dlp.setMargins(stacked?0:dp(12),0,dp(6),0); scanRow.addView(scanDot,dlp);
        scanStatus=Ui.label(this,getString(R.string.scan_idle),Ui.MUTED,10f,.10f,true); scanStatus.setSingleLine(true); scanStatus.setEllipsize(TextUtils.TruncateAt.END); scanRow.addView(scanStatus);
        LinearLayout.LayoutParams srp=new LinearLayout.LayoutParams(-2,-2); if(stacked)srp.setMargins(0,dp(6),0,0); telemetry.addView(scanRow,srp);
        LinearLayout.LayoutParams tlp=new LinearLayout.LayoutParams(-1,-2); tlp.setMargins(0,dp(10),0,0); header.addView(telemetry,tlp);
        root.addView(header,new LinearLayout.LayoutParams(-1,-2));
        View hair=new View(this); hair.setBackgroundColor(Ui.STROKE); root.addView(hair,new LinearLayout.LayoutParams(-1,Math.max(1,dp(1))));
        scroll=new ScrollView(this); scroll.setVerticalScrollBarEnabled(false); scroll.setClipToPadding(false);
        body=new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL); body.setPadding(dp(16),dp(8),dp(16),dp(28)); scroll.addView(body);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        View hair2=new View(this); hair2.setBackgroundColor(Ui.STROKE); root.addView(hair2,new LinearLayout.LayoutParams(-1,Math.max(1,dp(1))));
        bottomNav=new LinearLayout(this); bottomNav.setOrientation(LinearLayout.HORIZONTAL); bottomNav.setBackgroundColor(Ui.SURFACE);
        bottomNav.setPadding(dp(4),dp(5),dp(4),dp(5)); root.addView(bottomNav,new LinearLayout.LayoutParams(-1,-2));
        buildNav();
        setContentView(root);
    }
    private void createSession() {
        session = new GattSession(transport, GATT_TIMEOUT_MS, CONNECT_TIMEOUT_MS, new GattOperationQueue.Scheduler() {
            @Override public void schedule(Runnable task, long delayMs) { handler.postDelayed(task, delayMs); }
            @Override public void cancel(Runnable task) { handler.removeCallbacks(task); }
        }, new GattSession.Listener() {
            @Override public void onLog(String message) { log("GATT " + message); }
            @Override public void onStateChanged() { if ("Device Inspector".equals(page) || "ESP32 Controller".equals(page) || "Device Panel".equals(page) || "Security Audit".equals(page) || "AI Assistant".equals(page)) showPage(page); }
            @Override public void onMessage(String message) { toast(message); }
            @Override public void onNotification(String characteristicUuid, byte[] value, boolean indication) { notifications.add(System.currentTimeMillis(), characteristicUuid, value, indication); notificationArrived(); }
            @Override public void onConnectRequested() { startConnection(); }
            @Override public void onConnectTimedOut() { if(gatt!=null)closeGatt(gatt); }
        });
    }
    /**
     * Rebuilds the session from a saved snapshot: log, device rows, notification history, page and
     * selection, then reopens the link and re-arms the subscriptions once services are reported.
     * Rotation never reaches here because the Activity handles that configuration change itself;
     * this covers process death and the changes Android still recreates for (font size, locale).
     */
    private boolean restore(Bundle state) {
        if (state == null) return false;
        SessionSnapshot snapshot = SessionSnapshot.decode(state.getString(KEY_SNAPSHOT));
        if (snapshot.isEmpty()) return false;
        for (String entry : snapshot.logEntries) activityLog.add(entry);
        for (NotificationLog.Entry e : snapshot.notifications) notifications.add(e.at, e.characteristicUuid, e.value, e.indication);
        for (SessionSnapshot.Device d : snapshot.devices) { DeviceRow row = rowFor(d); if (row != null) ("BLE".equals(d.source) ? bleDevices : classicDevices).put(row.address, row); }
        selected = deviceByAddress(snapshot.selectedAddress); connectTarget = deviceByAddress(snapshot.targetAddress);
        rearmSubscriptions.addAll(snapshot.subscriptions);
        showPage(snapshot.page.isEmpty() ? "Dashboard" : snapshot.page);
        if (connectTarget != null) { log("Reopening the GATT link to " + connectTarget.address + " after the restore."); session.connect(); }
        return true;
    }
    private DeviceRow rowFor(SessionSnapshot.Device d) {
        if (adapter == null) return null;
        try { DeviceRow row = new DeviceRow(adapter.getRemoteDevice(d.address), d.name, d.rssi, d.source, d.services); row.seen = d.seen; return row; }
        catch (SecurityException | IllegalArgumentException e) { return null; }
    }
    private DeviceRow deviceByAddress(String address) {
        if (address == null || address.isEmpty()) return null;
        DeviceRow row = bleDevices.get(address); return row != null ? row : classicDevices.get(address);
    }
    /**
     * Drops the link so Android re-reads the peripheral's attribute table, then connects again.
     * Android offers no in-place refresh to apps, so a fresh link is the supported path; the old
     * link's callback is ignored so its close cannot tear down the new session.
     */
    private void refreshGattCache(String reason,boolean automatic){
        if(gatt==null||connectTarget==null){if(!automatic)toast("Connect to a device first.");return;}
        if(automatic&&!GattCache.shouldRefreshAutomatically(cacheRefreshes)){log("GATT cache refresh skipped: it was already refreshed for this connection.");return;}
        cacheRefreshes++;
        BluetoothGatt stale=gatt;gatt=null;transport.setGatt(null);ignoredGatt=stale;
        try{stale.disconnect();stale.close();}catch(SecurityException ignored){}
        session.disconnect("refreshing the GATT cache");
        log("Refreshing the GATT cache ("+reason+"): closing the link so Android re-reads the services, then reconnecting.");
        session.connect();
        showPage("Device Inspector");
    }
    /** Confirms authorization, then runs only the checks Android allows: connect, enumerate, read. */
    private void hackSelected(){
        if(selected==null){toast("Select a device first.");return;}
        if(!ready())return;
        int title="AI Assistant".equals(page)?R.string.ai_hack_dialog_title:R.string.copy_199;
        new AlertDialog.Builder(this).setTitle(getString(title,selected.address))
                .setMessage("This runs only what Android allows an app: connect, enumerate services and characteristics, and read each characteristic that exposes READ.\n\nOnly continue for hardware you own or are authorized to test.")
                .setNegativeButton(getString(R.string.copy_118),null)
                .setPositiveButton("I am authorized · run",(d,w)->hackRun()).show();
    }
    private void hackRun(){
        if(selected==null)return;
        if(hackRunActive){toast("A HACK run is already in progress.");return;}
        hackOriginPage=page;
        // Never read through a link that belongs to a different device than the one on screen.
        if(gatt!=null&&connectTarget!=null&&!connectTarget.address.equals(selected.address)){
            log("HACK run: closing the link to "+connectTarget.address+" so the selected device is used.");
            disconnectGatt();
            if(hackOriginPage!=null&&!hackOriginPage.equals("Device Inspector"))showPage(hackOriginPage);
        }
        hackReads=0;hackReadTarget=0;hackReport.clear();
        log("HACK run authorized for "+selected.address+".");
        if(gatt==null){hackArmed=true;connectSelected();}else hackReadAll();
    }
    /** Queues a read for every READ characteristic on the connected link and counts the surface. */
    private void hackReadAll(){
        hackArmed=false;hackRunActive=false;hackReads=0;hackReadTarget=0;hackReport.clear();
        if(gatt==null||gatt.getServices()==null||gatt.getServices().isEmpty()){log("HACK run aborted: no services on this link.");toast("No GATT services are visible yet.");finishHackRun();return;}
        int services=0,characteristics=0,readable=0;
        List<BluetoothGattCharacteristic> toRead=new ArrayList<>();
        for(BluetoothGattService s:gatt.getServices()){services++;for(BluetoothGattCharacteristic c:s.getCharacteristics()){characteristics++;if((c.getProperties()&BluetoothGattCharacteristic.PROPERTY_READ)!=0){readable++;toRead.add(c);}}}
        hackReadable=readable;
        log(TargetBrief.surface(services,characteristics,readable));
        for(BluetoothGattCharacteristic c:toRead){if(session.readCharacteristic(c.getUuid().toString()))hackReadTarget++;}
        if(hackReadTarget==0){log(TargetBrief.finished(0,0));toast("Nothing on this device exposes READ.");finishHackRun();return;}
        hackRunActive=true;
        log("HACK run reading "+hackReadTarget+" value(s)…");
    }
    /** Rebuilds the page that started the run, if the user is still on it. */
    private void finishHackRun(){
        String origin=hackOriginPage;hackOriginPage=null;
        if(origin!=null&&page.equals(origin))showPage(origin);
        else if("Device Inspector".equals(page)||"AI Assistant".equals(page))showPage(page);
    }
    /** Re-enables the subscriptions the snapshot captured, once the new link has reported its services. */
    private void rearmSubscriptions() {
        if (rearmSubscriptions.isEmpty() || gatt == null || gatt.getServices() == null) return;
        List<SessionSnapshot.Subscription> pending = new ArrayList<>(rearmSubscriptions); rearmSubscriptions.clear();
        for (SessionSnapshot.Subscription s : pending) { if (session.subscribe(s.characteristicUuid, s.indication)) log("Re-subscribed " + GattNames.characteristicLabel(s.characteristicUuid) + " after the restore."); }
    }
    private SessionSnapshot currentSnapshot() {
        List<SessionSnapshot.Device> rows = new ArrayList<>();
        addRows(rows, bleDevices.values()); addRows(rows, classicDevices.values());
        Map<String, Boolean> subscriptions = session == null ? new LinkedHashMap<String, Boolean>() : session.subscriptions();
        return SessionSnapshot.of(page, selected == null ? "" : selected.address, connectTarget == null ? "" : connectTarget.address, activityLog.entries(), rows, notifications.entries(), subscriptions);
    }
    private void addRows(List<SessionSnapshot.Device> out, java.util.Collection<DeviceRow> rows) {
        for (DeviceRow r : rows) out.add(new SessionSnapshot.Device(r.source, r.name, r.address, r.rssi, r.services, r.seen));
    }
    /** True only once the link is actually up; while connecting the chip must not read as green. */
    private void sampleRssi(){if(gatt==null){toast("Connect first.");return;}try{if(!gatt.readRemoteRssi())toast("This link did not accept an RSSI read.");}catch(SecurityException e){requestBtPermissions();}}
    private boolean linkUp(){return gatt!=null&&session.status().toUpperCase(Locale.US).startsWith("CONNECTED");}
    /** A short connection state for the header chip; the page name is already in the nav. */
    private String stateChip(){String s=session.status();String u=s.toUpperCase(Locale.US);if(u.contains("NOT CONNECTED"))return "●  "+getString(R.string.state_not_connected);if(u.startsWith("CONNECTED"))return "●  "+getString(R.string.state_connected);if(u.startsWith("DISCONNECTED"))return "●  "+getString(R.string.state_not_connected);if(u.startsWith("CONNECTING"))return "●  "+getString(R.string.state_connecting);return "●  "+(u.length()>26?u.substring(0,26)+"…":u);}
    /** Which build is installed, so a stale APK is visible at a glance. */
    private String buildStamp(){try{android.content.pm.PackageInfo info=getPackageManager().getPackageInfo(getPackageName(),0);return getString(R.string.build_stamp,info.versionName,new SimpleDateFormat("HH:mm",Locale.US).format(new Date(info.lastUpdateTime)));}catch(Exception e){return getString(R.string.build_stamp,appVersion(),"");}}
    private int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+.5f);}
    private TextView text(String s,int size,int color,boolean bold){return Ui.label(this,s,color,size,0f,bold);}
    private void showPage(String p) {
        String previous=page; int previousScroll=scroll==null?0:scroll.getScrollY();
        page=p; bleListHost=null; bleCount=null; latestDetails=null; notificationSummary=null; notificationStatsLine=null; notificationTrend=null; notificationList=null; panelValues.clear(); body.removeAllViews(); emphasisUsed=false; soundDetails=null; soundToneDetails=null; soundDiagnostic=null; audioCheckDetails=null; radar=null; scanDuration=null; heroCount=null; heroMix=null;
        sectionNav();
        if(p.equals("Dashboard")) dashboard(); else if(p.equals("BLE Scanner")) bleScreen(); else if(p.equals("Classic Scanner")) classicScreen(); else if(p.equals("Devices")) devicesPage(); else if(p.equals("Device Inspector")) inspector(); else if(p.equals("Device Panel")) panel(); else if(p.equals("ESP32 Controller")) controller(); else if(p.equals("AI Assistant")) assistant(); else if(p.equals("Security Audit")) securityAudit(); else if(p.equals("Activity Log")) logs(); else settings();
        updateStatusChip();
        body.animate().cancel();
        body.setAlpha(1f);
        if(!p.equals(previous)){
            // Slide only: fading content from zero would leave a blank body when system animations
            // are disabled, and reduced-motion users must still see every screen immediately.
            body.setTranslationY(dp(8));
            body.animate().translationY(0f).setDuration(180).start();
        } else {
            body.setTranslationY(0f);
        }
        // A page change opens at the top; a same-page rebuild (scan refresh, bond, resume) keeps the
        // reader where they were, because yanking the screen back to the top interrupts them.
        if(scroll!=null){
            if(p.equals(previous))scroll.post(()->scroll.scrollTo(0,previousScroll));
            else scroll.scrollTo(0,0);
        }
    }
    /** The header chip: scanning, connected, or the session state, in one colour-coded place. */
    private void updateStatusChip(){
        if(status==null)return;
        boolean live=scanning||classicDiscovering;
        status.setText(live?getString(R.string.state_scanning):stateChip());
        int tone=live?Ui.ACCENT:linkUp()?Ui.OK:gatt!=null?Ui.ACCENT:Ui.MUTED;
        status.setTextColor(tone);status.setContentDescription(getString(R.string.cd_status,status.getText()));status.setBackground(Ui.chip(tone,dp(8)));
        if(scanStatus!=null){
            scanStatus.setText(getString(live?R.string.scan_active:R.string.scan_idle));
            scanStatus.setTextColor(live?Ui.ACCENT:Ui.MUTED);
        }
        if(scanDot!=null)scanDot.setBackground(Ui.rounded(live?Ui.OK:Ui.MUTED,dp(4),0,0));
    }
    private void sectionNav(){
        if(bottomNav==null)return;
        String active=tabForPage(page);
        for(Map.Entry<View,String> entry:navTabs.entrySet()){
            boolean on=entry.getValue().equals(active);
            View item=entry.getKey();
            LabIcon icon=navTabIcons.get(item);
            TextView label=navTabLabels.get(item);
            View bar=navTabBars.get(item);
            if(icon!=null)icon.setColor(on?Ui.ACCENT:Ui.MUTED);
            if(label!=null)label.setTextColor(on?Ui.ACCENT:Ui.MUTED);
            if(bar!=null)bar.setBackground(on?Ui.rounded(Ui.ACCENT,dp(1),0,0):Ui.rounded(0x00000000,0,0,0));
            item.setSelected(on);
        }
    }
    /** Which bottom tab owns a screen; advanced consoles stay under Settings. */
    private String tabForPage(String p){
        if("Dashboard".equals(p))return "Dashboard";
        if("BLE Scanner".equals(p)||"Classic Scanner".equals(p))return "BLE Scanner";
        if("Devices".equals(p)||"Device Inspector".equals(p)||"Device Panel".equals(p)||"Security Audit".equals(p))return "Devices";
        return "Settings";
    }
    /** Four fixed destinations, each an icon, a label and a cyan selection rail. */
    private void buildNav(){
        bottomNav.removeAllViews(); navTabs.clear(); navTabIcons.clear(); navTabLabels.clear(); navTabBars.clear();
        String[][] tabs={
                {getString(R.string.tab_dashboard),"Dashboard",String.valueOf(LabIcon.DASHBOARD)},
                {getString(R.string.tab_scanner),"BLE Scanner",String.valueOf(LabIcon.SCANNER)},
                {getString(R.string.tab_devices),"Devices",String.valueOf(LabIcon.DEVICES)},
                {getString(R.string.tab_settings),"Settings",String.valueOf(LabIcon.SETTINGS)}};
        for(String[] tab:tabs){
            LinearLayout item=new LinearLayout(this); item.setOrientation(LinearLayout.VERTICAL); item.setGravity(Gravity.CENTER);
            item.setPadding(dp(2),dp(3),dp(2),dp(4)); item.setClickable(true); item.setFocusable(true);
            item.setContentDescription(tab[0]); item.setMinimumHeight(dp(52));
            View bar=new View(this); item.addView(bar,new LinearLayout.LayoutParams(dp(18),dp(2)));
            LabIcon icon=new LabIcon(this,Integer.parseInt(tab[2]),Ui.MUTED);
            LinearLayout.LayoutParams ilp=new LinearLayout.LayoutParams(dp(21),dp(21)); ilp.setMargins(0,dp(5),0,dp(4)); item.addView(icon,ilp);
            TextView label=Ui.label(this,tab[0],Ui.MUTED,10f,.0f,true); label.setSingleLine(true); label.setGravity(Gravity.CENTER); label.setTextScaleX(.68f);
            item.addView(label,new LinearLayout.LayoutParams(-2,-2));
            final String destination=tab[1];
            item.setOnClickListener(v->showPage(destination));
            navTabs.put(item,destination); navTabIcons.put(item,icon); navTabLabels.put(item,label); navTabBars.put(item,bar);
            bottomNav.addView(item,new LinearLayout.LayoutParams(0,dp(58),1));
        }
    }
    private Button button(String label){Button b=new Button(this); b.setText(label); b.setTextColor(CYAN); b.setAllCaps(false); b.setTextSize(12); b.setLetterSpacing(.05f); b.setTypeface(Ui.TITLE); b.setStateListAnimator(null); b.setBackground(Ui.button(this)); b.setPadding(dp(14),0,dp(14),0); return b;}
    private void heading(String s){LinearLayout row=new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL); View bar=new View(this); bar.setBackground(Ui.rounded(Ui.ACCENT,dp(2),0,0)); row.addView(bar,new LinearLayout.LayoutParams(dp(3),dp(14))); TextView t=Ui.label(this,s,Ui.TEXT,13,.13f,true); LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2); lp.setMargins(dp(10),0,0,0); row.addView(t,lp); LinearLayout.LayoutParams rlp=new LinearLayout.LayoutParams(-1,-2); rlp.setMargins(0,dp(24),0,dp(10)); body.addView(row,rlp);}
    private void note(String s){noteInto(body,s);}
    private TextView noteInto(LinearLayout host,String s){TextView t=Ui.label(this,s,MUTED,12.5f,0f,false); t.setText(Ui.mono(s)); t.setLineSpacing(dp(4),1f); t.setPadding(dp(2),dp(5),dp(2),dp(9)); host.addView(t); return t;}
    private void addButton(String label,Runnable action){Button b=button(label); b.setMaxLines(2); b.setOnClickListener(v->action.run()); LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(largeText()?60:48)); lp.setMargins(0,dp(5),0,dp(5)); body.addView(b,lp);}
    private boolean largeText(){return getResources().getConfiguration().fontScale>=1.5f;}
    /** The one filled action a screen exists for; every later action stays outlined. */
    private void addEmphasisButton(String label,Runnable action){boolean filled=!emphasisUsed; emphasisUsed=true; Button b=button(label); b.setMaxLines(2); if(filled){b.setTextColor(Ui.BG); b.setBackground(Ui.filledButton(this));} b.setOnClickListener(v->action.run()); LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(largeText()?62:(filled?52:48))); lp.setMargins(0,dp(5),0,dp(5)); body.addView(b,lp);}
    private void card(String title,String details,Runnable tap){cardInto(body,title,details,tap);}
    /** A card that fills the space a screen would otherwise leave blank, with the next step in it. */
    /** Empty state in the instrument language: icon tile, short title, explanation. */
    private void emptyCardInto(LinearLayout host,String title,String body){emptyStateInto(host,LabIcon.SCANNER,title,body);}
    private void emptyStateInto(LinearLayout host,int icon,String title,String body){
        LinearLayout c=cardShell();c.setGravity(Gravity.CENTER_HORIZONTAL);c.setPadding(dp(18),dp(20),dp(18),dp(20));
        FrameLayout box=new FrameLayout(this);box.setBackground(Ui.iconTile(this,Ui.ACCENT));
        box.addView(new LabIcon(this,icon,Ui.ACCENT),new FrameLayout.LayoutParams(dp(22),dp(22),Gravity.CENTER));
        c.addView(box,new LinearLayout.LayoutParams(dp(42),dp(42)));
        TextView heading=Ui.label(this,title,Ui.TEXT,12,.10f,true);heading.setGravity(Gravity.CENTER);heading.setPadding(0,dp(12),0,0);c.addView(heading);
        TextView detail=Ui.label(this,body,MUTED,12,.01f,false);detail.setGravity(Gravity.CENTER);detail.setLineSpacing(dp(4),1f);detail.setPadding(0,dp(7),0,0);c.addView(detail);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(5),0,dp(5));host.addView(c,lp);
    }
    private void emptyState(int icon,String title,String detail,String actionLabel,Runnable action){
        emptyStateInto(body,icon,title,detail);
        if(action!=null&&actionLabel!=null)addButton(actionLabel,action);
    }
    /** Shared identity plate for the advanced consoles. */
    private LinearLayout consoleHero(int icon,String title,String subtitle,String badgeText,int badgeTone){
        LinearLayout card=cardShell();
        LinearLayout head=new LinearLayout(this);head.setOrientation(LinearLayout.HORIZONTAL);head.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout box=new FrameLayout(this);box.setBackground(Ui.iconTile(this,Ui.ACCENT));box.addView(new LabIcon(this,icon,Ui.ACCENT),new FrameLayout.LayoutParams(dp(22),dp(22),Gravity.CENTER));
        head.addView(box,new LinearLayout.LayoutParams(dp(40),dp(40)));
        TextView name=Ui.label(this,title,Ui.TEXT,15,.04f,true);name.setSingleLine(false);name.setMaxLines(2);name.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nlp=new LinearLayout.LayoutParams(0,-2,1);nlp.setMargins(dp(11),0,dp(8),0);head.addView(name,nlp);
        if(badgeText!=null)head.addView(badge(badgeText,badgeTone));
        card.addView(head);
        if(subtitle!=null){TextView sub=Ui.label(this,subtitle,MUTED,11.5f,0f,false);sub.setLineSpacing(dp(3),1f);sub.setPadding(0,dp(9),0,0);card.addView(sub);}
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(4),0,dp(4));body.addView(card,lp);
        return card;
    }
    /** Compact action used inside a control card; standard Button, no custom text drawing. */
    private Button smallButton(String label,Runnable action){
        Button b=button(label);b.setTextSize(10f);b.setMaxLines(2);b.setTextScaleX(.82f);
        b.setOnClickListener(v->action.run());return b;
    }
    private void cardInto(LinearLayout host,String title,String details,Runnable tap){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(5),0,dp(5));host.addView(cardView(title,details,tap),lp);}
    private LinearLayout cardShell(){LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);c.setPadding(dp(16),dp(14),dp(16),dp(15));c.setBackground(Ui.card(this));return c;}
    private LinearLayout cardView(String title,String details,Runnable tap){LinearLayout c=cardShell();c.setOnLongClickListener(v->{copyToClipboard(title+"\n"+details);return true;});c.addView(Ui.label(this,title,Ui.TEXT,12,.09f,true));TextView d=Ui.label(this,details,MUTED,12.5f,0f,false);d.setText(Ui.mono(details));d.setLineSpacing(dp(3),1f);d.setPadding(0,dp(7),0,0);c.addView(d);if(tap!=null){c.setClickable(true);c.setBackground(Ui.cardTappable(this));c.setOnClickListener(v->tap.run());}return c;}
    private void loadStoredLists(){
        rememberRecent=getPreferences().getBoolean(KEY_REMEMBER,true);
        recentDevices=RecentDevices.decode(getPreferences().getString(KEY_RECENT,""));
        pinned.clear();
        String stored=getPreferences().getString(KEY_PINNED,"");
        if(!stored.isEmpty())for(String address:stored.split(","))if(!address.trim().isEmpty())pinned.add(address.trim());
    }
    private void savePinned(){getPreferences().edit().putString(KEY_PINNED,join(new ArrayList<>(pinned),",")).apply();}
    private void saveRecent(){getPreferences().edit().putString(KEY_RECENT,recentDevices.encode()).apply();}
    /** Opt-in only: a device name comes from a broadcaster, so remembering must be the user's choice. */
    private void rememberDevice(DeviceRow row){
        if(!rememberRecent||row==null)return;
        recentDevices.add(new RecentDevices.Entry(row.name,row.address,row.source,row.rssi,row.seen,row.bond));
        saveRecent();
    }
    private void toggleRemembered(){
        rememberRecent=!rememberRecent;
        getPreferences().edit().putBoolean(KEY_REMEMBER,rememberRecent).apply();
        if(!rememberRecent){recentDevices.clear();saveRecent();}
        log(rememberRecent?"Recent-device history enabled.":"Recent-device history disabled and cleared.");
        showPage("Settings");
    }
    private void clearRecent(){
        recentDevices.clear();saveRecent();log("Recent-device history cleared.");
        toast("Recent devices cleared.");showPage("Settings");
    }
    private void togglePin(String address){
        if(pinned.contains(address)){pinned.remove(address);log("Unpinned "+address+".");}
        else{pinned.add(address);log("Pinned "+address+".");}
        savePinned();
    }
    /** Remembered devices from earlier launches; tap a row to select it without rescanning. */
    private void recentSection(){
        if(!rememberRecent||recentDevices.isEmpty())return;
        sectionHeader(getString(R.string.copy_013));
        int shown=0;
        for(RecentDevices.Entry entry:recentDevices.entries()){
            if(shown++>=6)break;
            LinearLayout card=cardShell();card.setClickable(true);card.setBackground(Ui.cardTappable(this));
            LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(Gravity.CENTER_VERTICAL);
            FrameLayout box=new FrameLayout(this);box.setBackground(Ui.iconTile(this,Ui.MUTED));box.addView(new LabIcon(this,LabIcon.DEVICES,Ui.MUTED),new FrameLayout.LayoutParams(dp(19),dp(19),Gravity.CENTER));
            row.addView(box,new LinearLayout.LayoutParams(dp(34),dp(34)));
            LinearLayout textCol=new LinearLayout(this);textCol.setOrientation(LinearLayout.VERTICAL);textCol.setPadding(dp(11),0,0,0);
            TextView name=Ui.label(this,entry.name,Ui.TEXT,12,.01f,true);name.setSingleLine(true);name.setEllipsize(TextUtils.TruncateAt.END);textCol.addView(name);
            TextView address=Ui.label(this,entry.address,Ui.MUTED,9.5f,.02f,false);address.setTypeface(Ui.MONO);address.setPadding(0,dp(3),0,0);textCol.addView(address);
            row.addView(textCol,new LinearLayout.LayoutParams(0,-2,1));
            TextView when=Ui.label(this,new SimpleDateFormat("MMM d · HH:mm",Locale.US).format(new Date(entry.lastSeen)),Ui.MUTED,8.5f,.04f,false);when.setSingleLine(true);row.addView(when);
            card.addView(row);card.setOnClickListener(v->selectRecent(entry));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(3),0,dp(3));body.addView(card,lp);
        }
    }
    private void selectRecent(RecentDevices.Entry entry){
        if(adapter==null){toast("This phone has no Bluetooth adapter.");return;}
        try{
            DeviceRow row=new DeviceRow(adapter.getRemoteDevice(entry.address),entry.name,entry.rssi,entry.source,"");
            row.bond=entry.bond;row.seen=entry.lastSeen;
            select(row);
        }catch(SecurityException e){requestBtPermissions();}
        catch(IllegalArgumentException e){toast("Android no longer recognises that address.");}
    }
    private boolean locationEnabled(){
        try{
            LocationManager manager=(LocationManager)getSystemService(LOCATION_SERVICE);
            if(manager==null)return false;
            if(Build.VERSION.SDK_INT>=28)return manager.isLocationEnabled();
            return manager.isProviderEnabled(LocationManager.GPS_PROVIDER)||manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
        }catch(Exception e){return false;}
    }
    private void openLocationSettings(){
        try{startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));}
        catch(Exception e){toast("Location settings could not be opened.");}
    }
    private String locationState(){
        if(Build.VERSION.SDK_INT>=31)return "not required on Android 12+";
        return locationEnabled()?"enabled":"disabled";
    }
    private String permissionReport(){
        StringBuilder out=new StringBuilder();
        for(String p:requiredPermissions()){
            if(out.length()>0)out.append('\n');
            out.append(permissionName(p)).append(": ").append(permissionState(p));
        }
        return out.toString();
    }
    /** A single shareable report of everything the app can observe about this phone and session. */
    private void showDiagnostics(){
        List<Diagnostics.Fact> facts=new ArrayList<>();
        facts.add(Diagnostics.fact("Android",Build.VERSION.RELEASE+" (SDK "+Build.VERSION.SDK_INT+")"));
        facts.add(Diagnostics.fact("Device",Build.MANUFACTURER+" "+Build.MODEL));
        facts.add(Diagnostics.fact("Adapter",adapter==null?"not available":adapter.isEnabled()?"enabled":"disabled"));
        facts.add(Diagnostics.fact("Permissions",permissionReport()));
        facts.add(Diagnostics.fact("Location services",locationState()));
        facts.add(Diagnostics.fact("BLE scan",scanning?"running":"stopped"));
        facts.add(Diagnostics.fact("Classic discovery",classicDiscovering?"running":"stopped"));
        facts.add(Diagnostics.fact("Session",session.status()+" · MTU "+session.mtu()+" bytes"));
        facts.add(Diagnostics.fact("Link tuning",(session.isHighPriorityRequested()?"high priority":"default priority")+" · "+(session.isTwoMPhyRequested()?"2M PHY":"1M / default PHY")));
        facts.add(Diagnostics.fact("Subscriptions",session.subscriptions().size()));
        facts.add(Diagnostics.fact("GATT services",gatt==null||gatt.getServices()==null?"not connected":gatt.getServices().size()));
        facts.add(Diagnostics.fact("Selected",selected==null?"none":selected.name+" · "+selected.address+" ("+selected.source+")"));
        facts.add(Diagnostics.fact("Connected target",connectTarget==null?"none":connectTarget.name+" · "+connectTarget.address));
        facts.add(Diagnostics.fact("Observed",bleDevices.size()+" BLE · "+classicDevices.size()+" Classic · "+notifications.size()+" notification value(s)"));
        facts.add(Diagnostics.fact("Recent devices",rememberRecent?recentDevices.size()+" remembered · "+pinned.size()+" pinned":"disabled"));
        facts.add(Diagnostics.fact("Audio routes",AudioRoute.summary(audioOut.outputs())));
        facts.add(Diagnostics.fact("Last tone route",lastToneRoute));
        String report=Diagnostics.report(appVersion(),SessionExport.iso(System.currentTimeMillis()),facts);
        log("Diagnostic report generated ("+facts.size()+" facts).");
        new AlertDialog.Builder(this).setTitle(getString(R.string.copy_128)).setMessage(report)
                .setNegativeButton(getString(R.string.copy_126),null)
                .setPositiveButton(getString(R.string.copy_129),(d,w)->shareText(report,"Bluetooth AI Lab diagnostic report")).show();
    }
    /** Runs the scripted session engine end to end, without a radio, and shows every step. */
    private void showSelfCheck(){
        List<SessionSelfCheck.Step> steps=SessionSelfCheck.run();
        StringBuilder out=new StringBuilder();
        int passed=0;
        for(SessionSelfCheck.Step step:steps){
            if(step.passed)passed++;
            out.append(step.passed?"PASS · ":"FAIL · ").append(step.name).append("\n  ").append(step.detail).append('\n');
        }
        String report=out.toString();
        log("Session self-check: "+passed+"/"+steps.size()+" steps passed.");
        new AlertDialog.Builder(this).setTitle(getString(SessionSelfCheck.allPassed(steps)?R.string.copy_182:R.string.copy_183))
                .setMessage(report)
                .setNegativeButton(getString(R.string.copy_126),null)
                .setPositiveButton(getString(R.string.copy_129),(d,w)->shareText(report,"Bluetooth AI Lab session self-check")).show();
    }
    private void dashboard(){
        heading(getString(R.string.dashboard_title));
        if(adapter==null){card(getString(R.string.copy_002),getString(R.string.copy_003),null);}
        else if(!hasScanPermissions()){card(getString(R.string.copy_004),permissionRationaleText(),null);addButton(getString(R.string.action_set_up),this::requestBtPermissions);}
        else if(Build.VERSION.SDK_INT<31&&!locationEnabled()){card(getString(R.string.copy_005),getString(R.string.copy_006),null);addButton(getString(R.string.copy_007),this::openLocationSettings);}
        scanHero("Dashboard");
        sectionHeader(getString(R.string.quick_access));
        LinearLayout quick=new LinearLayout(this);quick.setOrientation(LinearLayout.HORIZONTAL);
        quick.addView(quickTile(LabIcon.DEVICES,getString(R.string.tab_devices),()->showPage("Devices")),new LinearLayout.LayoutParams(0,dp(76),1));
        LinearLayout.LayoutParams qgap=new LinearLayout.LayoutParams(dp(8),1);quick.addView(new View(this),qgap);
        quick.addView(quickTile(LabIcon.SHIELD,getString(R.string.nav_assistant),()->showPage("AI Assistant")),new LinearLayout.LayoutParams(0,dp(76),1));
        LinearLayout.LayoutParams qgap2=new LinearLayout.LayoutParams(dp(8),1);quick.addView(new View(this),qgap2);
        quick.addView(quickTile(LabIcon.TERMINAL,getString(R.string.nav_log),()->showPage("Activity Log")),new LinearLayout.LayoutParams(0,dp(76),1));
        body.addView(quick);
        recentSection();
        if(selected!=null){sectionHeader(getString(R.string.copy_008));playToneButton(true);soundCard();}
        if(debugPeripheralAvailable())addButton(getString(R.string.action_virtual_peripheral),this::runDebugPeripheral);
        note(getString(R.string.copy_012));
    }
    /** The radar instrument, live counters and the single primary scan action. */
    private LinearLayout scanHero(String destination){
        boolean scanner="BLE Scanner".equals(destination)||"Classic Scanner".equals(destination);
        boolean live=scanner?("Classic Scanner".equals(destination)?classicDiscovering:scanning):(scanning||classicDiscovering);
        int count="Classic Scanner".equals(destination)?classicDevices.size():scanner?bleDevices.size():bleDevices.size()+classicDevices.size();
        LinearLayout card=cardShell();
        LinearLayout head=new LinearLayout(this);head.setOrientation(LinearLayout.HORIZONTAL);head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.label(this,getString(R.string.scan_live),Ui.MUTED,9,.16f,true),new LinearLayout.LayoutParams(0,-2,1));
        TextView state=Ui.label(this,getString(live?R.string.scan_active:R.string.scan_idle),live?Ui.ACCENT:Ui.MUTED,9,.10f,true);
        state.setPadding(dp(8),dp(4),dp(8),dp(4));state.setBackground(Ui.chip(live?Ui.ACCENT:Ui.MUTED,dp(7)));head.addView(state);
        card.addView(head);
        RadarView view=new RadarView(this);view.setScanning(live);view.setContacts(count);radar=view;
        LinearLayout.LayoutParams rlp=new LinearLayout.LayoutParams(-1,dp(142));rlp.setMargins(0,dp(4),0,dp(2));card.addView(view,rlp);
        boolean large=getResources().getConfiguration().fontScale>=1.5f;
        LinearLayout metrics=new LinearLayout(this);metrics.setOrientation(large?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams mlp=large?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-2,1);
        TextView countValue=Ui.label(this,String.valueOf(count),count>0?Ui.OK:Ui.TEXT,15,.06f,true);
        LinearLayout countCol=new LinearLayout(this);countCol.setOrientation(LinearLayout.VERTICAL);countCol.setPadding(0,dp(4),0,dp(4));countCol.addView(countValue);countCol.addView(Ui.label(this,getString(R.string.scan_devices),Ui.MUTED,10f,.08f,true));
        metrics.addView(countCol,mlp);
        if("Dashboard".equals(destination))heroCount=countValue;
        TextView mixValue=Ui.label(this,getString(R.string.scan_mix,bleDevices.size(),classicDevices.size()),Ui.MUTED,15,.06f,true);
        LinearLayout mixCol=new LinearLayout(this);mixCol.setOrientation(LinearLayout.VERTICAL);mixCol.setPadding(0,dp(4),0,dp(4));mixCol.addView(mixValue);mixCol.addView(Ui.label(this,getString(R.string.type_ble)+" / "+getString(R.string.scan_classic),Ui.MUTED,10f,.08f,true));
        metrics.addView(mixCol,large?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-2,1));
        if("Dashboard".equals(destination))heroMix=mixValue;
        scanDuration=Ui.label(this,"00:00",Ui.TEXT,15,.06f,true);LinearLayout timeCol=new LinearLayout(this);timeCol.setOrientation(LinearLayout.VERTICAL);timeCol.addView(scanDuration);timeCol.addView(Ui.label(this,getString(R.string.scan_time),Ui.MUTED,10f,.10f,true));
        metrics.addView(timeCol,large?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-2,1));paintScanDuration();
        card.addView(metrics);
        TextView scan=primaryButton(getString(live?R.string.scan_stop:R.string.scan_start));scan.setOnClickListener(v->{
            if("Classic Scanner".equals(destination)){if(classicDiscovering)stopClassic();else startClassic();showPage(destination);}
            else if("Dashboard".equals(destination)){
                if(scanning||classicDiscovering){stopBle();stopClassic();}else startBle();
                showPage(destination);
            }
            else{if(scanning)stopBle();else startBle();showPage(destination);}
        });
        LinearLayout.LayoutParams blp=new LinearLayout.LayoutParams(-1,dp(large?58:46));blp.setMargins(0,dp(12),0,0);card.addView(scan,blp);
        if(!scanner){
            Button open=button(getString(R.string.action_open_scanner));open.setOnClickListener(v->showPage("BLE Scanner"));
            LinearLayout.LayoutParams olp=new LinearLayout.LayoutParams(-1,dp(42));olp.setMargins(0,dp(7),0,0);card.addView(open,olp);
        }
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(4),0,dp(8));body.addView(card,lp);
        return card;
    }
    /** Refreshes the dashboard counters and radar in place, so live scan results do not restart
     * the sweep or rebuild the page every quarter second. */
    /** The filled primary action: accent fill, dark label, one line. */
    private Button primaryButton(String label){
        Button button=button(label);button.setTextColor(Ui.BG);button.setBackground(Ui.filledButton(this));
        button.setSingleLine(false);button.setMaxLines(1);button.setContentDescription(label);return button;
    }
    private void updateDashboardLive(){
        int total=bleDevices.size()+classicDevices.size();
        if(heroCount!=null)heroCount.setText(String.valueOf(total));
        if(heroMix!=null)heroMix.setText(getString(R.string.scan_mix,bleDevices.size(),classicDevices.size()));
        if(radar!=null){radar.setContacts(total);radar.setScanning(scanning||classicDiscovering);}
        updateStatusChip();
    }
    private LinearLayout quickTile(int icon,String label,Runnable action){
        LinearLayout tile=new LinearLayout(this);tile.setOrientation(LinearLayout.VERTICAL);tile.setGravity(Gravity.CENTER);
        tile.setBackground(Ui.cardTappable(this));tile.setClickable(true);tile.setOnClickListener(v->action.run());
        LabIcon view=new LabIcon(this,icon,Ui.ACCENT);tile.addView(view,new LinearLayout.LayoutParams(dp(21),dp(21)));
        TextView text=Ui.label(this,label,Ui.MUTED,10f,.04f,true);text.setSingleLine(true);text.setEllipsize(TextUtils.TruncateAt.END);text.setTextScaleX(.85f);text.setPadding(0,dp(6),0,0);tile.addView(text);
        return tile;
    }
    private void sectionHeader(String text){
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(Gravity.CENTER_VERTICAL);
        TextView label=Ui.label(this,text,Ui.MUTED,9,.16f,true);row.addView(label,new LinearLayout.LayoutParams(-2,-2));
        View line=new View(this);line.setBackgroundColor(Ui.STROKE);
        LinearLayout.LayoutParams llp=new LinearLayout.LayoutParams(-1,Math.max(1,dp(1)));llp.setMargins(dp(10),0,0,0);row.addView(line,llp);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(22),0,dp(9));body.addView(row,lp);
    }
    private void paintScanDuration(){
        if(scanDuration==null)return;
        long ms=scanElapsedMs;long seconds=ms/1000;
        scanDuration.setText(String.format(Locale.US,"%02d:%02d",seconds/60,seconds%60));
    }
    private void startScanClock(){
        scanStartedAt=System.currentTimeMillis();scanElapsedMs=0;scanClockRunning=true;
        handler.removeCallbacks(scanClock);handler.post(scanClock);paintScanDuration();
    }
    private void stopScanClock(){
        if(!scanClockRunning)return;scanClockRunning=false;handler.removeCallbacks(scanClock);
        scanElapsedMs=System.currentTimeMillis()-scanStartedAt;paintScanDuration();
    }
    /** Devices tab: details once something is selected, otherwise an explicit empty state. */
    private void devicesPage(){
        if(selected!=null){inspector();return;}
        heading(getString(R.string.tab_devices));note(getString(R.string.device_none_body));
        if(!bleDevices.isEmpty()||!classicDevices.isEmpty()){
            for(DeviceRow row:new ArrayList<>(bleDevices.values()))deviceCard(row,false);
            for(DeviceRow row:new ArrayList<>(classicDevices.values()))deviceCard(row,true);
        }else{
            emptyCardInto(body,getString(R.string.device_none),getString(R.string.device_none_body));
        }
        addEmphasisButton(getString(R.string.action_open_scanner),()->showPage("BLE Scanner"));
        addButton(getString(R.string.nav_classic),()->showPage("Classic Scanner"));
    }
    private boolean has(String permission){return checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED;}
    private boolean hasScanPermissions(){return Build.VERSION.SDK_INT>=31 ? has(Manifest.permission.BLUETOOTH_SCAN)&&has(Manifest.permission.BLUETOOTH_CONNECT) : has(Manifest.permission.ACCESS_FINE_LOCATION);}
    private String[] requiredPermissions(){return Build.VERSION.SDK_INT>=31?new String[]{Manifest.permission.BLUETOOTH_SCAN,Manifest.permission.BLUETOOTH_CONNECT}:new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION};}
    private boolean deniedPermanently(String permission){return !has(permission)&&askedPermissions&&!shouldShowRequestPermissionRationale(permission);}
    private boolean permissionsBlocked(){for(String p:requiredPermissions())if(deniedPermanently(p))return true;return false;}
    private void requestBtPermissions(){
        List<String> missing=new ArrayList<>();
        for(String p:requiredPermissions())if(!has(p))missing.add(p);
        if(missing.isEmpty())return;
        if(permissionsBlocked()){showPermissionBlocked();return;}
        markPermissionsAsked();
        requestPermissions(missing.toArray(new String[0]),REQ_PERMS);
    }
    private SharedPreferences getPreferences(){return getSharedPreferences(PREFS,MODE_PRIVATE);}
    private void markPermissionsAsked(){askedPermissions=true;getPreferences().edit().putBoolean(KEY_PERMISSIONS_ASKED,true).apply();}
    private String permissionRationaleText(){return getString(Build.VERSION.SDK_INT>=31?R.string.copy_110:R.string.copy_111);}
    private void showPermissionBlocked(){log("Bluetooth permission is blocked; waiting for the user to allow it in Android settings.");new AlertDialog.Builder(this).setTitle(getString(R.string.copy_112)).setMessage(permissionRationaleText()+"\n\n"+getString(R.string.copy_113)).setNegativeButton(getString(R.string.copy_114),null).setPositiveButton(getString(R.string.copy_115),(d,w)->openAppSettings()).show();}
    private void openAppSettings(){try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}catch(Exception e){toast("Android settings could not be opened.");log("Could not open app settings: "+e.getMessage());}}
    private String permissionName(String p){if(Manifest.permission.BLUETOOTH_SCAN.equals(p))return "BLUETOOTH_SCAN";if(Manifest.permission.BLUETOOTH_CONNECT.equals(p))return "BLUETOOTH_CONNECT";if(Manifest.permission.ACCESS_FINE_LOCATION.equals(p))return "ACCESS_FINE_LOCATION";return "ACCESS_COARSE_LOCATION";}
    private String permissionScope(String p){if(Manifest.permission.BLUETOOTH_SCAN.equals(p))return getString(R.string.copy_104);if(Manifest.permission.BLUETOOTH_CONNECT.equals(p))return getString(R.string.copy_105);return getString(R.string.copy_106);}
    private String permissionState(String p){if(has(p))return getString(R.string.copy_107);if(deniedPermanently(p))return getString(R.string.copy_108);return getString(R.string.copy_109);}
    /** One row per permission with a coloured state, so a blocked grant is visible at a glance. */
    private void permissionCard(){
        LinearLayout c=cardShell();
        c.addView(Ui.label(this,getString(R.string.copy_103),Ui.TEXT,12,.09f,true));
        for(String p:requiredPermissions()){
            // Name, scope and state stack: at a large font the state chip would otherwise squeeze
            // the permission name until it broke mid-word.
            LinearLayout entry=new LinearLayout(this); entry.setOrientation(LinearLayout.VERTICAL); entry.setPadding(0,dp(10),0,dp(2));
            TextView name=Ui.label(this,permissionName(p),Ui.TEXT,11.5f,.03f,false); name.setTypeface(Ui.MONO); entry.addView(name);
            entry.addView(Ui.label(this,permissionScope(p),MUTED,10.5f,0f,false));
            int tone=has(p)?Ui.OK:deniedPermanently(p)?Ui.MAGENTA:Ui.MUTED;
            TextView chip=Ui.label(this,permissionState(p).toUpperCase(Locale.US),tone,10f,.08f,true);
            chip.setSingleLine(true); chip.setPadding(dp(8),dp(4),dp(8),dp(4)); chip.setBackground(Ui.chip(tone,dp(10)));
            LinearLayout.LayoutParams clp=new LinearLayout.LayoutParams(-2,-2); clp.setMargins(0,dp(7),0,0); entry.addView(chip,clp);
            c.addView(entry);
        }
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.setMargins(0,dp(5),0,dp(5)); body.addView(c,lp);
    }
    private boolean ready(){if(adapter==null){toast("This device has no Bluetooth adapter.");return false;}if(!hasScanPermissions()){requestBtPermissions();return false;}if(Build.VERSION.SDK_INT>=31&&checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)!=PackageManager.PERMISSION_GRANTED){requestBtPermissions();return false;}boolean enabled;try{enabled=adapter.isEnabled();}catch(SecurityException e){requestBtPermissions();return false;}if(!enabled){try{startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE),REQ_ENABLE);}catch(Exception e){toast("Bluetooth could not be enabled here; use Android settings.");}return false;}return true;}
    /** Shared scanner instrument: title, radar, and the BLE/Classic frequency selector. */
    private void scannerChrome(String mode){
        heading(getString("Classic Scanner".equals(mode)?R.string.heading_classic:R.string.tab_scanner));
        scanHero(mode);
        LinearLayout filter=new LinearLayout(this);filter.setOrientation(LinearLayout.HORIZONTAL);filter.setGravity(Gravity.CENTER_VERTICAL);
        filter.addView(Ui.label(this,getString(R.string.scan_filter),Ui.MUTED,8.5f,.12f,true),new LinearLayout.LayoutParams(0,-2,1));
        Button ble=button(getString(R.string.type_ble));Button classic=button(getString(R.string.scan_classic));
        ble.setTextSize(10f);classic.setTextSize(10f);ble.setMaxLines(1);classic.setMaxLines(1);ble.setTextScaleX(.9f);classic.setTextScaleX(.9f);
        ble.setPadding(dp(10),0,dp(10),0);classic.setPadding(dp(10),0,dp(10),0);
        boolean bleOn="BLE Scanner".equals(mode);
        if(bleOn){ble.setTextColor(Ui.BG);ble.setBackground(Ui.filledButton(this));}else{classic.setTextColor(Ui.BG);classic.setBackground(Ui.filledButton(this));}
        ble.setOnClickListener(v->{if(!"BLE Scanner".equals(mode)){if(classicDiscovering)stopClassic();showPage("BLE Scanner");}});
        classic.setOnClickListener(v->{if(!"Classic Scanner".equals(mode)){if(scanning)stopBle();showPage("Classic Scanner");}});
        LinearLayout.LayoutParams b1=new LinearLayout.LayoutParams(-2,dp(38));b1.setMargins(dp(4),0,dp(6),0);filter.addView(ble,b1);
        filter.addView(classic,new LinearLayout.LayoutParams(-2,dp(38)));
        LinearLayout.LayoutParams flp=new LinearLayout.LayoutParams(-1,-2);flp.setMargins(0,dp(2),0,dp(10));body.addView(filter,flp);
    }
    private void bleScreen(){scannerChrome("BLE Scanner");
        EditText search=edit(getString(R.string.copy_017));
        search.setText(bleQuery);
        search.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence text,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence text,int start,int before,int count){bleQuery=text==null?"":text.toString();renderBleList();}
            @Override public void afterTextChanged(Editable text){}
        });
        LinearLayout.LayoutParams searchLp=new LinearLayout.LayoutParams(-1,dp(40));searchLp.setMargins(0,0,0,dp(6));body.addView(search,searchLp);
        LinearLayout tools=new LinearLayout(this);tools.setOrientation(LinearLayout.HORIZONTAL);
        Button clear=button(getString(R.string.action_clear));clear.setTextSize(10);clear.setOnClickListener(v->{bleDevices.clear();showPage("BLE Scanner");});
        Button unnamed=button(getString(R.string.action_hide_unnamed)+(hideUnnamed?"  ON":"  OFF"));unnamed.setTextSize(10);unnamed.setOnClickListener(v->{hideUnnamed=!hideUnnamed;showPage("BLE Scanner");});
        LinearLayout.LayoutParams clp=new LinearLayout.LayoutParams(0,dp(36),.7f);clp.setMargins(0,0,dp(5),0);tools.addView(clear,clp);
        tools.addView(unnamed,new LinearLayout.LayoutParams(0,dp(36),1.3f));
        body.addView(tools);
        LinearLayout sorts=new LinearLayout(this); sorts.setOrientation(LinearLayout.HORIZONTAL);
        String[] sortLabels={getString(R.string.copy_148),getString(R.string.copy_149),getString(R.string.copy_150)};
        ScanFilter.Sort[] sortValues={ScanFilter.Sort.SIGNAL,ScanFilter.Sort.NAME,ScanFilter.Sort.SEEN};
        for(int i=0;i<sortValues.length;i++){
            final ScanFilter.Sort chosen=sortValues[i];
            Button sort=button(sortLabels[i]);
            sort.setTextSize(10);sort.setSingleLine(false);sort.setMaxLines(1);sort.setTextScaleX(.85f);sort.setPadding(dp(4),0,dp(4),0);
            if(bleSort==chosen){sort.setTextColor(Ui.BG);sort.setBackground(Ui.filledButton(this));}
            sort.setOnClickListener(v->{bleSort=chosen;showPage("BLE Scanner");});
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(34),1);
            lp.setMargins(dp(2),dp(6),dp(2),dp(3)); sorts.addView(sort,lp);
        }
        body.addView(sorts);
        bleCount=noteInto(body,""); bleListHost=new LinearLayout(this); bleListHost.setOrientation(LinearLayout.VERTICAL); body.addView(bleListHost);
        renderBleList();
    }
    private String sortLabel(){
        if(bleSort==ScanFilter.Sort.NAME)return getString(R.string.copy_171);
        if(bleSort==ScanFilter.Sort.SEEN)return getString(R.string.copy_172);
        return getString(R.string.copy_170);
    }
    private void renderBleList(){if(bleListHost==null)return;bleListHost.removeAllViews();int total=bleDevices.size();List<DeviceRow> rows=new ArrayList<>();for(DeviceRow d:bleDevices.values())if(ScanFilter.matches(d.name,d.address,bleQuery,hideUnnamed))rows.add(d);java.util.Collections.sort(rows,(a,b)->ScanFilter.compare(pinned.contains(a.address),a.rssi,a.seen,a.name,pinned.contains(b.address),b.rssi,b.seen,b.name,bleSort));if(bleCount!=null)bleCount.setText(total==0?"":(rows.size()==total?getString(R.string.copy_168,total,sortLabel()):getString(R.string.copy_169,rows.size(),total,sortLabel())));if(rows.isEmpty()){emptyCardInto(bleListHost,getString(total==0?R.string.copy_020:R.string.copy_021),getString(total==0?R.string.copy_022:R.string.copy_023,total));return;}for(DeviceRow d:rows)deviceCardInto(bleListHost,d,false,true);}
    private void requestRefresh(){if(refreshPending)return;refreshPending=true;handler.postDelayed(refreshRunnable,250);}
    private void startBle(){if(!ready())return;try{if(bleScanner==null)bleScanner=adapter.getBluetoothLeScanner();if(bleScanner==null){toast("BLE scanner unavailable.");return;} bleScanner.startScan(bleCallback);scanning=true;startScanClock();updateStatusChip();log("BLE scan started.");showPage(page);}catch(SecurityException e){requestBtPermissions();log("BLE scan permission denied.");}catch(Exception e){toast("Scan could not start: "+e.getMessage());log("BLE scan error: "+e.getMessage());}}
    private void stopBle(){boolean was=scanning;try{if(bleScanner!=null&&scanning)bleScanner.stopScan(bleCallback);}catch(SecurityException ignored){}scanning=false;if(!classicDiscovering)stopScanClock();updateStatusChip();if(was)log("BLE scan stopped.");}
    private final ScanCallback bleCallback=new ScanCallback(){
        @Override public void onScanResult(int callbackType,ScanResult result){runOnUiThread(()->acceptBle(result));}
        @Override public void onBatchScanResults(List<ScanResult> results){runOnUiThread(()->{for(ScanResult r:results)acceptBle(r);});}
        @Override public void onScanFailed(int errorCode){runOnUiThread(()->{scanning=false;stopScanClock();updateStatusChip();ScanError.Explanation explained=ScanError.explain(errorCode);toast(explained.message);log("BLE scan failed with code "+errorCode+(explained.throttled?" (Android scan throttle)":"")+": "+explained.message);showPage(page);});}
    };
    private void acceptBle(ScanResult r){try{BluetoothDevice dev=r.getDevice();String name=r.getScanRecord()!=null?r.getScanRecord().getDeviceName():null;if(name==null||name.trim().isEmpty())name=dev.getName();String uuids="";if(r.getScanRecord()!=null&&r.getScanRecord().getServiceUuids()!=null){List<String> a=new ArrayList<>();for(android.os.ParcelUuid u:r.getScanRecord().getServiceUuids())a.add(u.toString());uuids=join(a,", ");}String adv="";List<String> advLines=AdvData.parse(r.getScanRecord()==null?null:r.getScanRecord().getBytes()).describe();if(!advLines.isEmpty())adv=join(advLines,"\n");if(android.os.Build.VERSION.SDK_INT>=26)adv=(adv.isEmpty()?"":"\n")+"connectable: "+(r.isConnectable()?"yes":"no");String key=dev.getAddress();DeviceRow row=bleDevices.get(key);if(row==null){row=new DeviceRow(dev,name==null?"(name not advertised)":name,r.getRssi(),"BLE",uuids);bleDevices.put(key,row);log("BLE observed: "+row.name+" · "+key);rememberDevice(row);}else{if(name!=null&&!name.isEmpty()&&!name.equals(row.name)){row.name=name;rememberDevice(row);}row.rssi=r.getRssi();row.seen=System.currentTimeMillis();if(!uuids.isEmpty())row.services=uuids;}row.adv=adv; requestRefresh();}catch(SecurityException e){requestBtPermissions();}}
    private String join(List<String> list,String sep){StringBuilder b=new StringBuilder();for(String s:list){if(b.length()>0)b.append(sep);b.append(s);}return b.toString();}
    private void deviceCard(DeviceRow d,boolean classic){deviceCardInto(body,d,classic,true);}
    /**
     * The UUIDs Android has cached for a paired device, which is the other way to recognise audio
     * when the device reports no usable Bluetooth class. Empty when the read is refused or absent.
     */
    private String deviceUuids(BluetoothDevice device){
        try{
            android.os.ParcelUuid[] uuids=device.getUuids();
            if(uuids==null)return "";
            List<String> list=new ArrayList<>();
            for(android.os.ParcelUuid u:uuids)list.add(u.toString());
            return join(list,", ");
        }catch(SecurityException e){return "";}
    }
    /** A paired device Android already knows; an audio one can be tested without selecting it. */
    private void pairedCard(DeviceRow row){
        deviceCardInto(body,row,true,true);
    }
    /** The shared tone action on an audio-class card, so earbuds can be tested where they are listed. */
    private void addToneAction(LinearLayout card,DeviceRow row){
        if(!audioLike(row))return;
        Button toneButton=button("PLAY TEST TONE");
        toneButton.setOnClickListener(v->playTone(row));
        LinearLayout.LayoutParams tlp=new LinearLayout.LayoutParams(-1,dp(48));
        tlp.setMargins(0,dp(10),0,0);
        card.addView(toneButton,tlp);
    }
    /** One result card: identity, radio type, bond, RSSI meter and a live signal readout. */
    private void deviceCardInto(LinearLayout host,DeviceRow d,boolean classic,boolean toneAction){
        LinearLayout c=cardShell(); final String details=deviceDetails(d,classic);
        boolean active=selected!=null&&selected.address.equals(d.address);
        if(active)c.setBackground(Ui.selectedCard(this));
        c.setOnLongClickListener(v->{new AlertDialog.Builder(this).setTitle(d.name).setItems(new String[]{getString(R.string.copy_024),getString(pinned.contains(d.address)?R.string.copy_026:R.string.copy_025)},(dialog,which)->{if(which==0)copyToClipboard(d.name+"\n"+details);else{togglePin(d.address);toast(pinned.contains(d.address)?"Pinned to the top.":"Unpinned.");showPage(page);}}).show();return true;});
        LinearLayout head=new LinearLayout(this);head.setOrientation(LinearLayout.HORIZONTAL);head.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout iconBox=new FrameLayout(this);iconBox.setBackground(Ui.iconTile(this,active?Ui.ACCENT:Ui.MUTED));
        iconBox.addView(new LabIcon(this,LabIcon.DEVICES,active?Ui.ACCENT:Ui.MUTED),new FrameLayout.LayoutParams(dp(22),dp(22),Gravity.CENTER));
        head.addView(iconBox,new LinearLayout.LayoutParams(dp(40),dp(40)));
        LinearLayout identity=new LinearLayout(this);identity.setOrientation(LinearLayout.VERTICAL);identity.setPadding(dp(11),0,dp(8),0);
        TextView name=Ui.label(this,d.name,Ui.TEXT,13,.01f,true);name.setSingleLine(true);name.setEllipsize(TextUtils.TruncateAt.END);identity.addView(name);
        TextView address=Ui.label(this,d.address,Ui.MUTED,10,.02f,false);address.setTypeface(Ui.MONO);address.setSingleLine(true);address.setEllipsize(TextUtils.TruncateAt.END);address.setTextScaleX(.94f);address.setPadding(0,dp(4),0,0);identity.addView(address);
        head.addView(identity,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout signalCol=new LinearLayout(this);signalCol.setOrientation(LinearLayout.VERTICAL);signalCol.setGravity(Gravity.CENTER_VERTICAL);
        SignalBars bars=new SignalBars(this);bars.setRssi(d.rssi);signalCol.addView(bars,new LinearLayout.LayoutParams(dp(28),dp(20)));
        head.addView(signalCol,new LinearLayout.LayoutParams(-2,-2));
        c.addView(head);
        int tone=d.rssi==0?Ui.MUTED:d.rssi>=-60?Ui.OK:d.rssi>=-80?Ui.ACCENT:Ui.MAGENTA;
        LinearLayout meta=new LinearLayout(this);meta.setOrientation(LinearLayout.HORIZONTAL);meta.setGravity(Gravity.CENTER_VERTICAL);
        int typeTone=classic?Ui.BLUE:Ui.ACCENT;
        meta.addView(badge(classic?getString(R.string.type_classic):getString(R.string.type_ble),typeTone));
        int bondTone=BondState.isBonded(d.bond)?Ui.OK:Ui.MUTED;
        LinearLayout.LayoutParams gap=new LinearLayout.LayoutParams(-2,-2);gap.setMargins(dp(6),0,0,0);meta.addView(badge(bondLabel(d.bond),bondTone),gap);
        LinearLayout.LayoutParams sigGap=new LinearLayout.LayoutParams(-2,-2);sigGap.setMargins(dp(6),0,0,0);meta.addView(badge(d.rssi==0?getString(R.string.copy_157):d.rssi+" dBm",tone),sigGap);
        if(pinned.contains(d.address)){LinearLayout.LayoutParams pinGap=new LinearLayout.LayoutParams(-2,-2);pinGap.setMargins(dp(6),0,0,0);meta.addView(badge(getString(R.string.pin_badge),Ui.WARN),pinGap);}
        if(active&&gatt!=null){LinearLayout.LayoutParams connGap=new LinearLayout.LayoutParams(-2,-2);connGap.setMargins(dp(6),0,0,0);meta.addView(badge(getString(R.string.connected_badge),Ui.OK),connGap);}
        TextView seen=Ui.label(this,new SimpleDateFormat("HH:mm:ss",Locale.US).format(new Date(d.seen)),Ui.MUTED,10f,.04f,false);
        LinearLayout.LayoutParams seenLp=new LinearLayout.LayoutParams(-2,-2);seenLp.setMargins(dp(8),0,dp(2),0);meta.addView(seen,seenLp);
        android.widget.HorizontalScrollView strip=new android.widget.HorizontalScrollView(this);strip.setHorizontalScrollBarEnabled(false);strip.setFillViewport(true);
        strip.addView(meta,new android.widget.HorizontalScrollView.LayoutParams(-2,-2));
        LinearLayout.LayoutParams stripLp=new LinearLayout.LayoutParams(-1,-2);stripLp.setMargins(0,dp(11),0,0);c.addView(strip,stripLp);
        if(!d.services.isEmpty()){TextView services=Ui.label(this,d.services,Ui.MUTED,10.5f,.0f,false);services.setTypeface(Ui.MONO);services.setPadding(0,dp(9),0,0);services.setMaxLines(2);services.setEllipsize(TextUtils.TruncateAt.END);c.addView(services);}
        if(!d.adv.isEmpty()){TextView adv=Ui.label(this,d.adv,Ui.MUTED,10.5f,.0f,false);adv.setTypeface(Ui.MONO);adv.setPadding(0,dp(7),0,0);adv.setMaxLines(2);adv.setEllipsize(TextUtils.TruncateAt.END);c.addView(adv);}
        if(toneAction)addToneAction(c,d);
        c.setClickable(true);c.setContentDescription(getString(R.string.cd_device,d.name,d.address,d.rssi==0?getString(R.string.copy_184):d.rssi+" dBm"));c.setOnClickListener(v->select(d));
        if(animatedDevices.add(d.address)){c.setTranslationY(dp(8));c.animate().translationY(0f).setDuration(260).start();}
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(4),0,dp(4));host.addView(c,lp);
    }
    private TextView badge(String text,int tone){
        TextView chip=Ui.label(this,text,tone,8.5f,.09f,true);chip.setSingleLine(true);
        chip.setPadding(dp(7),dp(3),dp(7),dp(3));chip.setBackground(Ui.chip(tone,dp(6)));return chip;
    }
    /** The same information as plain text, for the clipboard and for TalkBack. */
    private String deviceDetails(DeviceRow d,boolean classic){return (d.rssi==0?getString(R.string.copy_166):signalLabel(d.rssi)+" · "+d.rssi+" dBm")+"\n"+d.address+"\n"+getString(R.string.copy_163,bondLabel(d.bond))+"\n"+getString(R.string.copy_164,d.services.isEmpty()?getString(R.string.copy_167):d.services)+(d.adv.isEmpty()?"":"\nAdv: "+d.adv.replace("\n","\nAdv: "))+"\n"+getString(R.string.copy_165,new SimpleDateFormat("HH:mm:ss",Locale.US).format(new Date(d.seen)))+(classic?"\n"+d.source:"");}
    private String signalLabel(int r){return getString(r>=-60?R.string.copy_154:r>=-80?R.string.copy_155:R.string.copy_156);}
    private String bondLabel(int state){if(state==BondState.BONDED)return getString(R.string.copy_159);if(state==BondState.BONDING)return getString(R.string.copy_160);if(state==BondState.NONE)return getString(R.string.copy_161);return getString(R.string.copy_162);}
    private void classicScreen(){scannerChrome("Classic Scanner");
        if(adapter==null){emptyState(LabIcon.BLUETOOTH,getString(R.string.copy_002),getString(R.string.copy_028),null,null);return;}
        if(!hasScanPermissions()){emptyState(LabIcon.SHIELD,getString(R.string.copy_029),getString(R.string.copy_030),getString(R.string.copy_031),this::requestBtPermissions);return;}
        sectionHeader(getString(R.string.copy_032));
        try{
            java.util.Set<BluetoothDevice> bonded=adapter.getBondedDevices();
            if(bonded==null||bonded.isEmpty())emptyStateInto(body,LabIcon.DEVICES,getString(R.string.no_paired),getString(R.string.no_paired_body));
            else for(BluetoothDevice d:bonded){String nm=d.getName();DeviceRow row=new DeviceRow(d,nm==null?getString(R.string.copy_215):nm,0,"PAIRED",deviceUuids(d));pairedCard(row);}
        }catch(SecurityException e){requestBtPermissions();}
        sectionHeader(getString(R.string.copy_033));
        if(classicDevices.isEmpty())emptyStateInto(body,LabIcon.SCANNER,getString(R.string.no_results),getString(R.string.copy_034));
        for(DeviceRow d:new ArrayList<>(classicDevices.values()))deviceCard(d,true);
    }
    private final BroadcastReceiver classicReceiver=new BroadcastReceiver(){@Override public void onReceive(Context context,Intent intent){String action=intent.getAction();if(BluetoothDevice.ACTION_FOUND.equals(action)){BluetoothDevice d=intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);if(d==null)return;try{String name=intent.getStringExtra(BluetoothDevice.EXTRA_NAME);if(name==null)name=d.getName();int r=Rssi.of(intent.getShortExtra(BluetoothDevice.EXTRA_RSSI,Short.MIN_VALUE));DeviceRow row=classicDevices.get(d.getAddress());if(row==null){row=new DeviceRow(d,name==null?getString(R.string.copy_215):name,r,"NEWLY DISCOVERED","");classicDevices.put(row.address,row);log("Classic device observed: "+row.name+" · "+row.address);rememberDevice(row);}else{row.rssi=r;row.seen=System.currentTimeMillis();}requestRefresh();}catch(SecurityException e){requestBtPermissions();}}else if(BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(action)){boolean was=classicDiscovering;classicDiscovering=false;if(!scanning)stopScanClock();updateStatusChip();if(was){log("Classic discovery finished.");toast("Classic discovery finished.");if("Classic Scanner".equals(page))showPage(page);}}}};
    private void startClassic(){if(!ready())return;try{ensureBondReceiver();if(!classicReceiverRegistered){IntentFilter f=new IntentFilter();f.addAction(BluetoothDevice.ACTION_FOUND);f.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);if(Build.VERSION.SDK_INT>=33)registerReceiver(classicReceiver,f,Context.RECEIVER_EXPORTED);else registerReceiver(classicReceiver,f);classicReceiverRegistered=true;}if(adapter.isDiscovering())adapter.cancelDiscovery();boolean started=adapter.startDiscovery();classicDiscovering=started;if(started)startScanClock();updateStatusChip();log(started?"Classic discovery started.":"Classic discovery did not start.");toast(started?"Classic discovery started.":"Discovery did not start.");showPage("Classic Scanner");}catch(SecurityException e){requestBtPermissions();}catch(Exception e){toast("Classic discovery error: "+e.getMessage());}}
    /**
     * Bond transitions come from the system Bluetooth app, so the receiver is EXPORTED like the
     * discovery one on Android 13+. It is registered lazily, at the first moment bonding can be
     * offered, because registering needs BLUETOOTH_CONNECT which may not be granted at launch.
     */
    private void ensureBondReceiver(){if(bondReceiverRegistered)return;try{IntentFilter f=new IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED);if(Build.VERSION.SDK_INT>=33)registerReceiver(bondReceiver,f,Context.RECEIVER_EXPORTED);else registerReceiver(bondReceiver,f);bondReceiverRegistered=true;}catch(SecurityException e){requestBtPermissions();}}
    private final BroadcastReceiver bondReceiver=new BroadcastReceiver(){@Override public void onReceive(Context context,Intent intent){if(!BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(intent.getAction()))return;BluetoothDevice d=intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);if(d==null)return;int state=intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE,BondState.NONE);int previous=intent.getIntExtra(BluetoothDevice.EXTRA_PREVIOUS_BOND_STATE,BondState.NONE);try{applyBondState(d.getAddress(),previous,state);}catch(SecurityException e){requestBtPermissions();}}};
    /** Logs the transition, updates the rows that show it, and reopens the link once a requested bond completes. */
    private void applyBondState(String address,int previous,int state){
        log("Bond state for "+address+": "+BondState.label(previous)+" → "+BondState.label(state));
        DeviceRow row=deviceByAddress(address);
        if(row!=null)row.bond=state;
        if(connectTarget!=null&&connectTarget.address.equals(address))connectTarget.bond=state;
        if(selected!=null&&selected.address.equals(address))selected.bond=state;
        boolean bondWasRequested=bondRetry.isPendingFor(address);
        boolean bondCompleted=bondRetry.onBondState(address,state);
        if(bondCompleted){DeviceRow target=row!=null?row:(connectTarget!=null&&connectTarget.address.equals(address)?connectTarget:null);if(target!=null&&gatt==null){connectTarget=target;log("Bonded; opening the GATT link to "+address+".");session.connect();}}
        else if(bondWasRequested&&state==BondState.NONE){log("Bond did not complete for "+address+"; no automatic connection will be made.");}
        if("Device Inspector".equals(page)||"BLE Scanner".equals(page)||"Classic Scanner".equals(page)||"Security Audit".equals(page))showPage(page);
    }
    /** Asks the system to bond the selected device; the bond receiver reopens the link when it completes. */
    private void bondSelected(){if(selected==null)return;if(!ready())return;try{ensureBondReceiver();boolean started=selected.device.createBond();if(started)bondRetry.request(selected.address);else bondRetry.clear();log(started?"Bonding requested for "+selected.address+".":"Bond request refused for "+selected.address+".");toast(started?"Bonding… confirm the pairing prompt.":"Bond request was refused.");showPage("Device Inspector");}catch(SecurityException e){requestBtPermissions();}}
    private void stopClassic(){boolean discovering=false;try{if(adapter!=null&&has(Manifest.permission.BLUETOOTH_CONNECT)){discovering=adapter.isDiscovering();if(discovering)adapter.cancelDiscovery();}}catch(SecurityException ignored){}classicDiscovering=false;if(!scanning)stopScanClock();updateStatusChip();if(discovering)toast("Discovery cancelled.");}
    /** Identity plate for the selected device, with its radio type, bond and live link state. */
    private void deviceDetailHero(DeviceRow d){
        LinearLayout card=cardShell();
        LinearLayout head=new LinearLayout(this);head.setOrientation(LinearLayout.HORIZONTAL);head.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout iconBox=new FrameLayout(this);iconBox.setBackground(Ui.iconTile(this,Ui.ACCENT));
        iconBox.addView(new LabIcon(this,LabIcon.DEVICES,Ui.ACCENT),new FrameLayout.LayoutParams(dp(25),dp(25),Gravity.CENTER));
        head.addView(iconBox,new LinearLayout.LayoutParams(dp(46),dp(46)));
        LinearLayout identity=new LinearLayout(this);identity.setOrientation(LinearLayout.VERTICAL);identity.setPadding(dp(12),0,dp(8),0);
        TextView name=Ui.label(this,d.name,Ui.TEXT,16,.01f,true);name.setSingleLine(true);name.setEllipsize(TextUtils.TruncateAt.END);identity.addView(name);
        TextView address=Ui.label(this,d.address,Ui.MUTED,10.5f,.03f,false);address.setTypeface(Ui.MONO);address.setPadding(0,dp(5),0,0);identity.addView(address);
        head.addView(identity,new LinearLayout.LayoutParams(0,-2,1));
        SignalBars bars=new SignalBars(this);bars.setRssi(d.rssi);head.addView(bars,new LinearLayout.LayoutParams(dp(28),dp(20)));
        card.addView(head);
        LinearLayout meta=new LinearLayout(this);meta.setOrientation(LinearLayout.HORIZONTAL);meta.setGravity(Gravity.CENTER_VERTICAL);
        meta.addView(badge("BLE".equals(d.source)?getString(R.string.type_ble):getString(R.string.type_classic),"BLE".equals(d.source)?Ui.ACCENT:Ui.BLUE));
        int bondTone=BondState.isBonded(d.bond)?Ui.OK:Ui.MUTED;LinearLayout.LayoutParams gap=new LinearLayout.LayoutParams(-2,-2);gap.setMargins(dp(6),0,0,0);meta.addView(badge(bondLabel(d.bond),bondTone),gap);
        int tone=linkUp()?Ui.OK:gatt!=null?Ui.ACCENT:Ui.MUTED;LinearLayout.LayoutParams gap2=new LinearLayout.LayoutParams(-2,-2);gap2.setMargins(dp(6),0,0,0);meta.addView(badge(session.status().toUpperCase(Locale.US),tone),gap2);
        LinearLayout.LayoutParams gap3=new LinearLayout.LayoutParams(-2,-2);gap3.setMargins(dp(6),0,0,0);meta.addView(badge(d.rssi==0?getString(R.string.copy_157):d.rssi+" dBm",Ui.MUTED),gap3);
        android.widget.HorizontalScrollView strip=new android.widget.HorizontalScrollView(this);strip.setHorizontalScrollBarEnabled(false);strip.setFillViewport(true);
        strip.addView(meta,new android.widget.HorizontalScrollView.LayoutParams(-2,-2));
        LinearLayout.LayoutParams stripLp=new LinearLayout.LayoutParams(-1,-2);stripLp.setMargins(0,dp(12),0,0);card.addView(strip,stripLp);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(4),0,dp(4));body.addView(card,lp);
    }
    private void inspector(){
        heading(getString(R.string.device_details));
        if(selected==null){emptyState(LabIcon.CHIP,getString(R.string.device_none),getString(R.string.device_none_body),getString(R.string.action_open_scanner),()->showPage("BLE Scanner"));addButton(getString(R.string.nav_classic),()->showPage("Classic Scanner"));return;}
        deviceDetailHero(selected);
        if("BLE".equals(selected.source))addEmphasisButton(getString(gatt==null?R.string.copy_047:R.string.copy_048),()->{if(gatt==null)connectSelected();else disconnectGatt();});
        if(gatt!=null)addButton(getString(R.string.copy_040),()->refreshGattCache("requested by the user",false));
        if(gatt!=null){card(getString(R.string.copy_041),linkQuality.describe(this),null);addButton(getString(R.string.action_sample_rssi),this::sampleRssi);}
        if(gatt!=null)note(getString(R.string.copy_053,session.mtu(),session.payloadLimit(),GATT_TIMEOUT_MS/1000,CONNECT_TIMEOUT_MS/1000,GattSession.MAX_RECONNECT_ATTEMPTS));
        playToneButton(true);
        soundCard();
        if(!BondState.isBonded(selected.bond))addButton(getString(R.string.copy_042),this::bondSelected);
        if("BLE".equals(selected.source))addButton(getString(R.string.copy_043),this::hackSelected);
        if(!hackReport.isEmpty()){card(getString(R.string.copy_044),hackReport.summary(this),null);note(getString(R.string.copy_045));}
        addButton(getString(R.string.copy_046),()->showPage("Device Panel"));
        addButton(getString(R.string.audit_open),()->showPage("Security Audit"));
        if(gatt!=null)addButton(getString(R.string.copy_049),this::deviceInfo);
        DeviceRow infoTarget=gatt!=null&&connectTarget!=null?connectTarget:selected;
        if(!infoValues.isEmpty())card(getString(R.string.copy_050),DeviceInfo.card(infoTarget.name,infoTarget.address,infoValues),null);else note(getString(R.string.copy_051));
        if(gatt!=null&&connectTarget!=null&&selected!=null&&!selected.address.equals(connectTarget.address))note(getString(R.string.copy_054,connectTarget.name,connectTarget.address));
        if(gatt!=null&&gatt.getServices()!=null){for(BluetoothGattService s:gatt.getServices()){heading(GattNames.serviceHeading(s.getUuid().toString()));for(BluetoothGattCharacteristic c:s.getCharacteristics())characteristicCard(s,c);}}
        notificationSection();
        if(gatt==null)note(getString(R.string.copy_052));
    }
    /** True when the selected device's class or advertised profile says it can make sound. */
    private boolean audioLike(DeviceRow d){return d!=null&&AudioTarget.looksLikeAudio(majorOf(d),classOf(d),d.services);}
    private int majorOf(DeviceRow d){try{BluetoothClass c=d.device.getBluetoothClass();return c==null?0:c.getMajorDeviceClass();}catch(SecurityException e){return 0;}}
    private int classOf(DeviceRow d){try{BluetoothClass c=d.device.getBluetoothClass();return c==null?0:c.getDeviceClass();}catch(SecurityException e){return 0;}}
    private String audioLabel(DeviceRow d){return AudioTarget.label(majorOf(d),classOf(d));}
    private void playToneButton(){playToneButton(false);}
    private void playToneButton(boolean emphasize){
        String label=audioLike(selected)?getString(R.string.copy_177,audioLabel(selected).toUpperCase(Locale.US)):getString(R.string.copy_058);
        if(emphasize)addEmphasisButton(label,this::playTone);else addButton(label,this::playTone);
        note(selected==null?getString(R.string.copy_055):getString(R.string.copy_056));
    }
    /** Plays the jingle and reports which media route Android actually used. */
    /** The audio routes Android offers right now, with the fix when there are none. */
    private void soundCard(){
        LinearLayout c=cardShell();
        c.addView(Ui.label(this,getString(R.string.copy_057),Ui.TEXT,12,.09f,true));
        soundDetails=Ui.label(this,"",MUTED,12.5f,0f,false);
        soundDetails.setText(AudioRoute.summary(this,audioOut.outputs()));
        soundDetails.setLineSpacing(dp(3),1f); soundDetails.setPadding(0,dp(7),0,0);
        c.addView(soundDetails);
        TextView checkLabel=Ui.label(this,getString(R.string.audio_check_title),Ui.MUTED,9.5f,.10f,true);
        checkLabel.setPadding(0,dp(12),0,0);c.addView(checkLabel);
        audioCheckDetails=Ui.label(this,audioCheckText(),Ui.MUTED,11.0f,0f,false);
        audioCheckDetails.setLineSpacing(dp(3),1f);audioCheckDetails.setPadding(0,dp(4),0,0);c.addView(audioCheckDetails);
        Button checkAudio=smallButton(getString(R.string.audio_check_button),this::runAudioCheck);
        LinearLayout.LayoutParams checkLp=new LinearLayout.LayoutParams(-1,dp(38));checkLp.setMargins(0,dp(8),0,0);
        c.addView(checkAudio,checkLp);
        TextView toneLabel=Ui.label(this,getString(R.string.audio_last_tone),Ui.MUTED,9.5f,.10f,true);
        toneLabel.setPadding(0,dp(12),0,0);c.addView(toneLabel);
        soundToneDetails=Ui.label(this,toneStatusText(),ToneReport.failed(lastToneRoute)?Ui.MAGENTA:Ui.MUTED,11.5f,.01f,false);
        soundToneDetails.setLineSpacing(dp(3),1f);soundToneDetails.setPadding(0,dp(4),0,0);c.addView(soundToneDetails);
        TextView diagnosticLabel=Ui.label(this,getString(R.string.audio_diagnostic),Ui.MUTED,9.5f,.10f,true);
        diagnosticLabel.setPadding(0,dp(12),0,0);c.addView(diagnosticLabel);
        soundDiagnostic=Ui.label(this,diagnosticText(),Ui.MUTED,10.5f,0f,false);
        soundDiagnostic.setLineSpacing(dp(3),1f);soundDiagnostic.setPadding(0,dp(4),0,0);c.addView(soundDiagnostic);
        Button copyDiagnostic=smallButton(getString(R.string.audio_diagnostic_copy),
                ()->copyToClipboard(audioReport()));
        LinearLayout.LayoutParams copyLp=new LinearLayout.LayoutParams(-1,dp(38));copyLp.setMargins(0,dp(10),0,0);
        c.addView(copyDiagnostic,copyLp);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.setMargins(0,dp(5),0,dp(5)); body.addView(c,lp);
    }
    private String toneStatusText(){return "not played yet".equals(lastToneRoute)?getString(R.string.audio_not_played):lastToneRoute;}
    private String diagnosticText(){String text=lastToneTrace.format();return text.isEmpty()?getString(R.string.audio_diagnostic_empty):text;}
    private String audioCheckText(){return lastAudioCheck==null?getString(R.string.audio_check_help):lastAudioCheck.summary();}
    /** One paste covers the connection check and the tone's route attempts. */
    private String audioReport(){
        StringBuilder report=new StringBuilder();
        report.append(getString(R.string.audio_check_title)).append('\n');
        report.append(lastAudioCheck==null?getString(R.string.audio_check_copy_not_run):lastAudioCheck.summary());
        report.append("\n\n").append(getString(R.string.audio_diagnostic)).append('\n');
        report.append(diagnosticText());
        return report.toString();
    }
    private void runAudioCheck(){
        if(audioCheckDetails!=null)audioCheckDetails.setText(getString(R.string.audio_check_running));
        audioOut.check(result->runOnUiThread(()->{lastAudioCheck=result;refreshSoundCard();}));
    }
    private void refreshSoundCard(){
        if(soundDetails!=null)soundDetails.setText(AudioRoute.summary(this,audioOut.outputs()));
        if(soundToneDetails!=null){
            soundToneDetails.setText(toneStatusText());
            soundToneDetails.setTextColor(ToneReport.failed(lastToneRoute)?Ui.MAGENTA:Ui.MUTED);
        }
        if(soundDiagnostic!=null)soundDiagnostic.setText(diagnosticText());
        if(audioCheckDetails!=null)audioCheckDetails.setText(audioCheckText());
    }
    private void playTone(){playTone(selected);}
    /** The same tone path for the selected device and for an audio-class card in a scan list. */
    private void playTone(DeviceRow row){BluetoothDevice device=row==null?null:row.device;toast("Test tone…");audioOut.play(device,route->runOnUiThread(()->{lastToneRoute=route;lastToneTrace=audioOut.lastTrace();log("Test tone → "+route+".");toast("Test tone → "+route);refreshSoundCard();}));}
    private void connectSelected(){if(selected==null)return;if(!ready())return;try{if(adapter.isDiscovering())adapter.cancelDiscovery();ensureBondReceiver();cacheRefreshes=0;connectTarget=selected;linkQuality.clear();log("User initiated GATT connection to "+connectTarget.address);session.connect();showPage("Device Inspector");}catch(SecurityException e){requestBtPermissions();}}
    private void select(DeviceRow d){if(session.isRetrying()&&(connectTarget==null||!connectTarget.address.equals(d.address)))session.stopRetrying("device selection changed");if(selected!=null&&!selected.address.equals(d.address)){hackReport.clear();panelLastValues.clear();descriptorReadings.clear();infoValues.clear();infoReads=0;infoReadTarget=0;infoRunActive=false;hackArmed=false;hackRunActive=false;}selected=d;showPage("Device Inspector");}
    private void startConnection(){if(connectTarget==null){session.connectionAttemptFailed();return;}try{gatt=connectTarget.device.connectGatt(this,false,gattCallback, BluetoothDevice.TRANSPORT_LE);transport.setGatt(gatt);if(gatt==null){toast("Connect request was refused.");session.connectionAttemptFailed();}}catch(SecurityException e){requestBtPermissions();session.connectionAttemptFailed();}catch(Exception e){toast("Connect failed: "+e.getMessage());session.connectionAttemptFailed();}}
    private final BluetoothGattCallback gattCallback=new BluetoothGattCallback(){
        @Override public void onConnectionStateChange(BluetoothGatt g,int statusCode,int newState){runOnUiThread(()->{if(g==ignoredGatt){log("Ignored the close of the link replaced for a cache refresh.");return;}boolean up=statusCode==BluetoothGatt.GATT_SUCCESS&&newState==BluetoothProfile.STATE_CONNECTED;if(!up){closeGatt(g);hackArmed=false;hackRunActive=false;log("GATT connection failure: "+GattFailures.explain(statusCode));}session.connectionStateChanged(statusCode,up);});}
        @Override public void onServicesDiscovered(BluetoothGatt g,int statusCode){runOnUiThread(()->{int services=g.getServices()==null?0:g.getServices().size();session.servicesDiscovered(statusCode);if(GattCache.looksStale(statusCode==BluetoothGatt.GATT_SUCCESS,services))refreshGattCache("discovery reported success but no services",true);else if(statusCode==BluetoothGatt.GATT_SUCCESS){rearmSubscriptions();if(hackArmed)hackReadAll();if("Security Audit".equals(page))showPage(page);}});}
        @Override public void onCharacteristicRead(BluetoothGatt g,BluetoothGattCharacteristic c,int statusCode){byte[] v=c.getValue();runOnUiThread(()->{boolean ok=statusCode==0;String reading=ok?GattValues.decode(c.getUuid().toString(),v):null;if(hackRunActive)hackReport.add(c.getUuid().toString(),ok?v:null);else{toast(ok?"Read: "+(reading!=null?reading:hex(v)):"Read failed · "+statusCode);log("Characteristic read "+titleOf(c)+": "+(reading!=null?reading+" ("+hex(v)+")":hex(v)));}session.characteristicRead(c.getUuid().toString(),statusCode);updatePanelValue(c.getUuid().toString(),ok?v:null);if(infoRunActive&&DeviceInfo.targets().contains(c.getUuid().toString())){infoValues.put(c.getUuid().toString(),ok?v:null);infoReads++;if(infoReads>=infoReadTarget){infoRunActive=false;log("Device info read: "+infoValues.size()+" field(s).");toast("Device info read.");if("Device Inspector".equals(page)||"Device Panel".equals(page))showPage(page);}}if(hackRunActive){hackReads++;if(hackReads>=hackReadTarget){hackRunActive=false;log(TargetBrief.finished(hackReadable,hackReads)+" "+hackReport.failures()+" failed.");toast("HACK run complete · "+hackReport.size()+" value(s).");if("Device Inspector".equals(page)||"AI Assistant".equals(page))showPage(page);}}});}
        @Override public void onCharacteristicWrite(BluetoothGatt g,BluetoothGattCharacteristic c,int statusCode){runOnUiThread(()->{toast(statusCode==0?"Write complete":"Write failed · "+statusCode);log("Characteristic write result "+titleOf(c)+" · "+statusCode);session.characteristicWrite(c.getUuid().toString(),statusCode);});}
        @Override public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c){byte[] copy=c.getValue()==null?new byte[0]:c.getValue().clone();runOnUiThread(()->{session.notification(c.getUuid().toString(),copy);updatePanelValue(c.getUuid().toString(),copy);});}
        @Override public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] value){byte[] copy=value.clone();runOnUiThread(()->{session.notification(c.getUuid().toString(),copy);updatePanelValue(c.getUuid().toString(),copy);});}
        @Override public void onDescriptorRead(BluetoothGatt g,BluetoothGattDescriptor d,int statusCode){byte[] v=d.getValue();runOnUiThread(()->descriptorReadResult(d,v,statusCode));}
        @Override public void onMtuChanged(BluetoothGatt g,int mtu,int status){runOnUiThread(()->session.mtuChanged(mtu,status));}
        @Override public void onReadRemoteRssi(BluetoothGatt g,int rssi,int status){runOnUiThread(()->{if(g!=gatt)return;if(status!=0){toast("RSSI read failed · "+status);log("Connected RSSI read failed: "+status);return;}linkQuality.add(rssi);log("Connected RSSI: "+rssi+" dBm.");if("Device Inspector".equals(page))showPage(page);else toast("RSSI "+rssi+" dBm");});}
        @Override public void onDescriptorWrite(BluetoothGatt g,BluetoothGattDescriptor d,int statusCode){runOnUiThread(()->{toast("Descriptor write result: "+(d.getUuid()==null?"no UUID":GattNames.descriptorLabel(d.getUuid().toString()))+" · "+statusCode);UUID owner=d.getCharacteristic()==null?null:d.getCharacteristic().getUuid();session.descriptorWrite(owner==null?null:owner.toString(),statusCode);});}
    };
    private void disconnectGatt(){bondRetry.clear();cacheRefreshes=0;linkQuality.clear();hackArmed=false;hackRunActive=false;session.disconnect("disconnected by user");try{if(gatt!=null){gatt.disconnect();gatt.close();gatt=null;}}catch(SecurityException ignored){}transport.setGatt(null);log("User disconnected GATT.");showPage("Device Inspector");}
    private void closeGatt(BluetoothGatt g){try{if(g!=null){g.disconnect();g.close();}}catch(SecurityException ignored){}if(gatt==g){gatt=null;transport.setGatt(null);}}
    private String properties(BluetoothGattCharacteristic c){int p=c.getProperties();List<String>x=new ArrayList<>();if((p&BluetoothGattCharacteristic.PROPERTY_READ)!=0)x.add("READ");if((p&BluetoothGattCharacteristic.PROPERTY_WRITE)!=0)x.add("WRITE");if((p&BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)!=0)x.add("WRITE_NO_RESPONSE");if((p&BluetoothGattCharacteristic.PROPERTY_NOTIFY)!=0)x.add("NOTIFY");if((p&BluetoothGattCharacteristic.PROPERTY_INDICATE)!=0)x.add("INDICATE");return x.isEmpty()?"No common properties":join(x," · ");}
    private void characteristicCard(BluetoothGattService s,BluetoothGattCharacteristic c){String name=GattNames.characteristicName(c.getUuid().toString());card(name!=null?name:getString(R.string.copy_202),(name!=null?GattNames.shortForm(c.getUuid().toString())+" · ":"")+c.getUuid()+"\n"+properties(c)+"\n"+getString(R.string.copy_203,c.getDescriptors().size()),null);int p=c.getProperties();if((p&BluetoothGattCharacteristic.PROPERTY_READ)!=0)addButton(getString(R.string.copy_173,titleOf(c)),()->readChar(c));if((p&(BluetoothGattCharacteristic.PROPERTY_WRITE|BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE))!=0)addButton(getString(R.string.copy_174,titleOf(c)),()->promptWrite(c));if((p&(BluetoothGattCharacteristic.PROPERTY_NOTIFY|BluetoothGattCharacteristic.PROPERTY_INDICATE))!=0)addButton(toggleLabel(c),()->toggleNotify(c));for(BluetoothGattDescriptor d:c.getDescriptors()){String descriptorLabel=GattNames.descriptorLabel(d.getUuid().toString());String read=descriptorReadings.get(c.getUuid().toString()+"|"+d.getUuid().toString());note(getString(R.string.copy_176,descriptorLabel,read==null?"":"\n"+read));addButton(getString(R.string.copy_175,GattNames.shortForm(d.getUuid().toString())),()->session.readDescriptor(c.getUuid().toString(),d.getUuid().toString()));}}
    private String shortUuid(UUID u){return GattNames.shortForm(u.toString());}
    /** The standard characteristic name when there is one, otherwise its short hex. */
    private String titleOf(BluetoothGattCharacteristic c){String name=GattNames.characteristicName(c.getUuid().toString());return name!=null?name:GattNames.shortForm(c.getUuid().toString());}
    private void readChar(BluetoothGattCharacteristic c){session.readCharacteristic(c.getUuid().toString());}
    private void promptWrite(BluetoothGattCharacteristic c){EditText input=new EditText(this);input.setHint(getString(R.string.copy_117));new AlertDialog.Builder(this).setTitle(getString(R.string.copy_116)).setMessage(describe(c)+"\n"+getString(R.string.copy_200,properties(c))).setView(input).setNegativeButton(getString(R.string.copy_118),null).setPositiveButton(getString(R.string.copy_119),(d,w)->{byte[] val=parseValue(input.getText().toString());if(val==null){toast("Enter valid hex bytes or UTF-8:text");return;}new AlertDialog.Builder(this).setTitle(getString(R.string.copy_120)).setMessage(getString(R.string.copy_121,hex(val),describe(c))).setNegativeButton(getString(R.string.copy_118),null).setPositiveButton(getString(R.string.copy_122),(x,y)->writeValue(c,val)).show();}).show();}
    /** The name when the characteristic has one, with its short and full UUID beside it for the dialog. */
    private String describe(BluetoothGattCharacteristic c){String name=GattNames.characteristicName(c.getUuid().toString());return name!=null?name+" · "+GattNames.shortForm(c.getUuid().toString())+"\n"+c.getUuid():c.getUuid().toString();}
    private byte[] parseValue(String raw){String s=raw.trim();if(s.startsWith("UTF-8:"))return s.substring(6).getBytes(java.nio.charset.StandardCharsets.UTF_8);s=s.replace("0x","").replace(","," ").trim();if(s.isEmpty())return null;String[] a=s.split("\\s+");byte[] b=new byte[a.length];try{for(int i=0;i<a.length;i++){if(a[i].length()>2)return null;b[i]=(byte)Integer.parseInt(a[i],16);}return b;}catch(Exception e){return null;}}
    private void writeValue(BluetoothGattCharacteristic c,byte[] val){int p=c.getProperties();boolean withoutResponse=(p&BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)!=0&&(p&BluetoothGattCharacteristic.PROPERTY_WRITE)==0;if(session.writeCharacteristic(c.getUuid().toString(),val,withoutResponse))log("GATT write sent to "+titleOf(c)+": "+hex(val));}
    private String toggleLabel(BluetoothGattCharacteristic c){return getString(R.string.copy_209,getString(session.isSubscribed(c.getUuid().toString())?R.string.copy_208:R.string.copy_207),titleOf(c));}
    private void toggleNotify(BluetoothGattCharacteristic c){String uuid=c.getUuid().toString();if(session.isSubscribed(uuid)){session.unsubscribe(uuid);return;}session.subscribe(uuid,(c.getProperties()&BluetoothGattCharacteristic.PROPERTY_NOTIFY)==0);}
    private void notificationSection(){heading(getString(R.string.copy_060));notificationSummary=noteInto(body,"");notificationStatsLine=noteInto(body,"");notificationTrend=noteInto(body,"");notificationTrend.setTypeface(Ui.MONO);latestCard();addButton(getString(R.string.copy_059),this::renderNotificationList);addButton(getString(R.string.action_stream),this::exportStream);updateTrend();notificationList=new LinearLayout(this);notificationList.setOrientation(LinearLayout.VERTICAL);body.addView(notificationList);renderNotificationList();}
    /** Re-snapshots the history and count in place, so values received while this page was open appear without leaving it. */
    private void renderNotificationList(){int count=notifications.size();notificationSummary.setText(count==0?getString(R.string.notification_empty):getResources().getQuantityString(R.plurals.notification_summary,count,count,NOTIFICATION_ROWS_SHOWN,NotificationLog.MAX_ENTRIES));notificationList.removeAllViews();List<NotificationLog.Entry> list=notifications.entries();if(notificationStatsLine!=null)notificationStatsLine.setText(NotificationStats.of(list).describe(this));for(int i=list.size()-1;i>=0&&i>=list.size()-NOTIFICATION_ROWS_SHOWN;i--){NotificationLog.Entry e=list.get(i);cardInto(notificationList,NotificationText.heading(e),NotificationText.details(e),null);}updateTrend();}
    /** The only live part of the section: four fixed lines rewritten in place, so nothing below it moves. */
    private void latestCard(){LinearLayout c=cardShell();c.addView(text(getString(R.string.notification_latest),15,0xffe8f7fb,true));latestDetails=text(getString(R.string.notification_waiting),12,MUTED,false);latestDetails.setPadding(0,dp(5),0,0);latestDetails.setMinLines(4);latestDetails.setMaxLines(4);latestDetails.setEllipsize(TextUtils.TruncateAt.END);c.addView(latestDetails);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(5),0,dp(5));body.addView(c,lp);}
    private void notificationArrived(){updateTrend();if(latestDetails==null)return;NotificationLog.Entry e=notifications.latest();latestDetails.setText(Ui.mono(e==null?getString(R.string.notification_waiting):NotificationText.card(e)));}
    /** A block-character trend for the newest characteristic, with its numeric range. */
    private void updateTrend(){
        if(notificationTrend==null)return;
        NotificationLog.Entry latest=notifications.latest();
        if(latest==null){notificationTrend.setText(getString(R.string.notification_trend_empty));return;}
        String spark=Sparkline.of(NotificationStream.points(notifications.entries(),latest.characteristicUuid),44);
        notificationTrend.setText(getString(R.string.notification_trend,GattNames.characteristicLabel(latest.characteristicUuid),spark.isEmpty()?getString(R.string.notification_trend_no_numeric):spark,NotificationStream.summary(notifications.entries(),latest.characteristicUuid)));
    }
    private void exportStream(){
        if(notifications.size()==0){toast("No notifications to export.");return;}
        String name=connectTarget==null?"":connectTarget.name;
        String address=connectTarget==null?"":connectTarget.address;
        createDocument(NotificationStream.csv(notifications.entries(),name,address),"text/csv","csv",REQ_EXPORT_STREAM);
    }
    private String hex(byte[] b){if(b==null)return "(no value)";StringBuilder s=new StringBuilder();for(byte x:b)s.append(String.format(Locale.US,"%02X ",x));return s.toString().trim();}
    /**
     * A control panel generated from the connected device's own characteristics, one row per
     * actionable characteristic, with live values while the page is open. Local rules, not a model.
     */
    private void panel(){
        heading(getString(R.string.heading_panel));
        note(getString(R.string.copy_062));
        if(selected==null){emptyState(LabIcon.CHIP,getString(R.string.copy_063),getString(R.string.copy_064),getString(R.string.copy_038),()->showPage("BLE Scanner"));return;}
        DeviceRow shown=gatt!=null&&connectTarget!=null?connectTarget:selected;
        int tone=linkUp()?Ui.OK:gatt!=null?Ui.ACCENT:Ui.MUTED;
        consoleHero(LabIcon.CHIP,shown.name,getString(R.string.copy_178,shown.address,bondLabel(shown.bond),session.status()),session.status().toUpperCase(Locale.US),tone);
        addButton(getString(R.string.audit_open),()->showPage("Security Audit"));
        if(gatt==null){
            addEmphasisButton(getString(R.string.copy_047),this::connectSelected);
            playToneButton();
            emptyStateInto(body,LabIcon.CHIP,getString(R.string.copy_071),getString(R.string.copy_064));
            return;
        }
        sectionHeader(getString(R.string.section_link));
        addButton(getString(R.string.copy_048),this::disconnectGatt);
        addButton(getString(R.string.copy_049),this::deviceInfo);
        playToneButton();
        if(!infoValues.isEmpty())card(getString(R.string.copy_050),DeviceInfo.card(shown.name,shown.address,infoValues),null);
        if(gatt.getServices()==null||gatt.getServices().isEmpty()){emptyStateInto(body,LabIcon.CHIP,getString(R.string.no_services),getString(R.string.copy_065));return;}
        boolean any=false;
        for(BluetoothGattService s:gatt.getServices()){
            List<DevicePanel.Control> controls=new ArrayList<>();
            for(BluetoothGattCharacteristic c:s.getCharacteristics())controls.add(DevicePanel.control(c.getUuid().toString(),c.getProperties()));
            if(DevicePanel.actionable(controls).isEmpty())continue;
            sectionHeader(GattNames.serviceHeading(s.getUuid().toString()));
            for(BluetoothGattCharacteristic c:s.getCharacteristics()){
                DevicePanel.Control control=DevicePanel.control(c.getUuid().toString(),c.getProperties());
                if(control.actionable()){panelControl(c,control);any=true;}
            }
        }
        if(!any)emptyStateInto(body,LabIcon.CHIP,getString(R.string.no_services),getString(R.string.copy_065));
    }
    private void panelControl(BluetoothGattCharacteristic c,DevicePanel.Control control){
        LinearLayout shell=cardShell();
        LinearLayout head=new LinearLayout(this);head.setOrientation(LinearLayout.HORIZONTAL);head.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout icon=new FrameLayout(this);icon.setBackground(Ui.iconTile(this,Ui.ACCENT));
        icon.addView(new LabIcon(this,LabIcon.CHIP,Ui.ACCENT),new FrameLayout.LayoutParams(dp(19),dp(19),Gravity.CENTER));
        head.addView(icon,new LinearLayout.LayoutParams(dp(34),dp(34)));
        TextView title=Ui.label(this,control.title(),Ui.TEXT,12.5f,.02f,true);title.setSingleLine(true);title.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tlp=new LinearLayout.LayoutParams(0,-2,1);tlp.setMargins(dp(10),0,dp(6),0);head.addView(title,tlp);
        shell.addView(head);
        TextView uuid=Ui.label(this,c.getUuid().toString(),Ui.MUTED,9.5f,0f,false);uuid.setTypeface(Ui.MONO);uuid.setSingleLine(true);uuid.setEllipsize(TextUtils.TruncateAt.END);uuid.setPadding(0,dp(7),0,0);shell.addView(uuid);
        TextView ops=Ui.label(this,panelOps(control),control.canWrite()?Ui.WARN:Ui.ACCENT,10f,.06f,true);ops.setMaxLines(2);ops.setPadding(0,dp(5),0,0);shell.addView(ops);
        String lastValue=panelLastValues.get(control.characteristicUuid);
        TextView value=Ui.label(this,lastValue!=null?lastValue:getString(R.string.panel_value_pending),Ui.ACCENT,11.5f,0f,false);
        value.setText(Ui.mono(value.getText().toString()));value.setPadding(dp(10),dp(9),dp(10),dp(9));value.setBackground(Ui.rounded(Ui.BG,dp(6),Math.max(1,dp(1)),Ui.STROKE));
        LinearLayout.LayoutParams vlp=new LinearLayout.LayoutParams(-1,-2);vlp.setMargins(0,dp(9),0,dp(3));shell.addView(value,vlp);
        panelValues.put(control.characteristicUuid,value);
        LinearLayout actions=new LinearLayout(this);actions.setOrientation(LinearLayout.HORIZONTAL);
        if(control.canRead()){Button read=smallButton(getString(R.string.action_read_short),()->readChar(c));read.setContentDescription(getString(R.string.copy_173,control.title()));actions.addView(read,new LinearLayout.LayoutParams(0,dp(38),1));}
        if(control.canWrite()){Button write=smallButton(getString(R.string.action_write_short),()->promptWrite(c));write.setContentDescription(getString(R.string.copy_174,control.title()));LinearLayout.LayoutParams wlp=new LinearLayout.LayoutParams(0,dp(38),1);wlp.setMargins(dp(5),0,0,0);actions.addView(write,wlp);}
        if(control.canSubscribe()){boolean subscribed=session.isSubscribed(control.characteristicUuid);Button notify=smallButton(getString(subscribed?R.string.action_stop_short:R.string.action_notify_short),()->toggleNotify(c));notify.setContentDescription(getString(R.string.copy_209,getString(subscribed?R.string.copy_208:R.string.copy_207),control.title()));LinearLayout.LayoutParams slp=new LinearLayout.LayoutParams(0,dp(38),1);slp.setMargins(dp(5),0,0,0);actions.addView(notify,slp);}
        if(actions.getChildCount()>0){LinearLayout.LayoutParams alp=new LinearLayout.LayoutParams(-1,-2);alp.setMargins(0,dp(9),0,0);shell.addView(actions,alp);}
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(4),0,dp(4));body.addView(shell,lp);
    }
    /** Keeps the panel's own value line current while it is open; null means the read failed. */
    private void updatePanelValue(String characteristicUuid,byte[] value){
        TextView label=panelValues.get(characteristicUuid);
        if(label==null)return;
        String shown;
        if(value==null){shown=getString(R.string.panel_value_failed);}
        else{String reading=GattValues.decode(characteristicUuid,value);String asText=reading!=null?reading:NotificationLog.text(value);shown=getString(R.string.panel_value,asText!=null?asText:hex(value),value.length);}
        panelLastValues.put(characteristicUuid,shown);
        label.setText(shown);
    }
    /**
     * Reads the standard identity characteristics on request, then shows them as one card. Lazy on
     * purpose: no reads happen on connect, and a HACK run keeps the link to itself.
     */
    private void deviceInfo(){if(gatt==null){toast("Connect first.");return;}if(infoRunActive){toast("Device info is already being read.");return;}if(hackRunActive){toast("A HACK run is in progress.");return;}if(gatt.getServices()==null||gatt.getServices().isEmpty()){toast("No services discovered yet.");return;}List<String> readable=new ArrayList<>();for(BluetoothGattService s:gatt.getServices())for(BluetoothGattCharacteristic c:s.getCharacteristics())if((c.getProperties()&BluetoothGattCharacteristic.PROPERTY_READ)!=0)readable.add(c.getUuid().toString());List<String> targets=DeviceInfo.readableTargets(readable);infoValues.clear();infoReads=0;infoReadTarget=0;for(String t:targets)if(session.readCharacteristic(t))infoReadTarget++;if(infoReadTarget==0){toast("This device exposes no standard identity characteristics.");log("Device info: no readable identity characteristics.");showPage(page);return;}infoRunActive=true;log("Device info: queued "+infoReadTarget+" read(s).");toast("Reading device info…");showPage(page);}
    /** Shows a descriptor value in its row and completes the session's queued read. */
    private void descriptorReadResult(BluetoothGattDescriptor d,byte[] value,int statusCode){String owner=d.getCharacteristic()==null?null:d.getCharacteristic().getUuid().toString();boolean ok=statusCode==0;if(owner!=null)session.descriptorRead(owner,d.getUuid().toString(),statusCode);String key=owner+"|"+d.getUuid().toString();String shown=ok?(value==null?"value · (no value)":"value · "+hex(value)+" ("+value.length+" B)"):"value · read failed ("+statusCode+")";descriptorReadings.put(key,shown);log("Descriptor read "+GattNames.descriptorLabel(d.getUuid().toString())+" of "+(owner==null?"?":GattNames.characteristicLabel(owner))+": "+(ok?hex(value):"failed "+statusCode));toast("Descriptor: "+GattNames.descriptorLabel(d.getUuid().toString())+(ok?" · "+hex(value):" · failed "+statusCode));if("Device Inspector".equals(page))showPage(page);}
    private void controller(){
        heading(getString(R.string.heading_esp32));
        note(getString(R.string.copy_066));
        if(selected==null){emptyState(LabIcon.DEVICES,getString(R.string.copy_068),getString(R.string.copy_070),getString(R.string.copy_069),()->showPage("BLE Scanner"));return;}
        int tone=linkUp()?Ui.OK:gatt!=null?Ui.ACCENT:Ui.MUTED;
        consoleHero(LabIcon.DEVICES,selected.name,selected.address+"\n"+selected.source,session.status().toUpperCase(Locale.US),tone);
        if(gatt==null){
            addEmphasisButton(getString(R.string.copy_047),this::connectSelected);
            emptyStateInto(body,LabIcon.CHIP,getString(R.string.copy_071),getString(R.string.copy_072));
            addButton(getString(R.string.copy_069),()->showPage("BLE Scanner"));
            return;
        }
        sectionHeader(getString(R.string.copy_073));
        LinearLayout form=cardShell();
        TextView caption=Ui.label(this,getString(R.string.copy_070),Ui.MUTED,11.5f,0f,false);caption.setLineSpacing(dp(3),1f);form.addView(caption);
        EditText su=edit(getString(R.string.copy_074));EditText cu=edit(getString(R.string.copy_075));EditText val=edit(getString(R.string.copy_076));
        LinearLayout.LayoutParams flp=new LinearLayout.LayoutParams(-1,dp(42));flp.setMargins(0,dp(10),0,0);form.addView(su,flp);
        LinearLayout.LayoutParams flp2=new LinearLayout.LayoutParams(-1,dp(42));flp2.setMargins(0,dp(7),0,0);form.addView(cu,flp2);
        LinearLayout.LayoutParams flp3=new LinearLayout.LayoutParams(-1,dp(42));flp3.setMargins(0,dp(7),0,0);form.addView(val,flp3);
        Button send=primaryButton(getString(R.string.copy_077));
        send.setOnClickListener(v->customWrite(su.getText().toString(),cu.getText().toString(),val.getText().toString()));
        LinearLayout.LayoutParams slp=new LinearLayout.LayoutParams(-1,dp(44));slp.setMargins(0,dp(11),0,0);form.addView(send,slp);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(4),0,dp(4));body.addView(form,lp);
        note(getString(R.string.copy_066));
    }
    private EditText edit(String hint){EditText e=new EditText(this);e.setSingleLine(true);e.setHint(hint);e.setHintTextColor(Ui.MUTED);e.setTextColor(Ui.TEXT);e.setTextSize(12.5f);e.setInputType(InputType.TYPE_CLASS_TEXT);e.setBackground(Ui.rounded(Ui.RAISED,dp(8),Math.max(1,dp(1)),Ui.STROKE));e.setPadding(dp(12),dp(10),dp(12),dp(10));return e;}
    private void customWrite(String su,String cu,String value){if(gatt==null){toast("Connect first.");return;}try{UUID sid=UUID.fromString(su.trim()),cid=UUID.fromString(cu.trim());BluetoothGattService s=gatt.getService(sid);BluetoothGattCharacteristic c=s==null?null:s.getCharacteristic(cid);if(c==null){toast("UUID not found among observed GATT services.");return;}if((c.getProperties()&(BluetoothGattCharacteristic.PROPERTY_WRITE|BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE))==0){toast("That observed characteristic is not writable.");return;}byte[] b=parseValue(value);if(b==null){toast("Value format invalid.");return;}new AlertDialog.Builder(this).setTitle(getString(R.string.copy_123)).setMessage(getString(R.string.copy_124,sid,cid,hex(b))).setNegativeButton(getString(R.string.copy_118),null).setPositiveButton(getString(R.string.copy_122),(d,w)->writeValue(c,b)).show();}catch(Exception e){toast("Enter valid documented UUIDs and a value.");}}
    /** The target brief in the current language; the engine copy stays for the log. */
    private String targetBrief(DeviceRow d){
        String name=d.name==null||d.name.trim().isEmpty()?getString(R.string.copy_184):d.name;
        String signal=d.rssi==0?getString(R.string.copy_166):d.rssi+" dBm";
        String brief=getString(R.string.copy_204,name,d.address,d.source,signal);
        if(!"BLE".equals(d.source))return brief+"\n"+getString(R.string.copy_205,d.source);
        return brief+"\n"+getString(R.string.copy_206);
    }
    /** The panel operation list in the current language. */
    private String panelOps(DevicePanel.Control control){
        java.util.List<String> parts=new java.util.ArrayList<>();
        if(control.canRead())parts.add(getString(R.string.copy_211));
        if(control.canWrite())parts.add(getString(R.string.copy_212));
        if(control.canSubscribe())parts.add(getString((control.properties&DevicePanel.PROPERTY_INDICATE)!=0&&(control.properties&DevicePanel.PROPERTY_NOTIFY)==0?R.string.copy_213:R.string.copy_214));
        if(parts.isEmpty())return getString(R.string.copy_210);
        return join(parts," · ");
    }
    private void assistant(){
        heading(getString(R.string.heading_assistant));
        consoleHero(LabIcon.SHIELD,getString(R.string.heading_assistant),getString(R.string.copy_078),getString(R.string.badge_local),Ui.OK);
        sectionHeader(getString(R.string.section_query));
        LinearLayout ask=cardShell();
        EditText q=edit(getString(R.string.copy_079));
        q.setSingleLine(false);q.setMinLines(2);q.setGravity(Gravity.TOP|Gravity.START);
        q.setPadding(dp(12),dp(11),dp(12),dp(11));
        ask.addView(q,new LinearLayout.LayoutParams(-1,dp(68)));
        Button run=primaryButton(getString(R.string.copy_080));run.setOnClickListener(v->answer(q.getText().toString()));
        LinearLayout.LayoutParams rlp=new LinearLayout.LayoutParams(-1,dp(44));rlp.setMargins(0,dp(9),0,0);ask.addView(run,rlp);
        LinearLayout.LayoutParams alp=new LinearLayout.LayoutParams(-1,-2);alp.setMargins(0,dp(4),0,dp(4));body.addView(ask,alp);
        sectionHeader(getString(R.string.copy_081));
        note(getString(R.string.copy_082));
        LinearLayout refCard=cardShell();
        EditText ref=edit(getString(R.string.copy_083));refCard.addView(ref,new LinearLayout.LayoutParams(-1,dp(42)));
        Button lookup=button(getString(R.string.action_reference));lookup.setOnClickListener(v->showReference(ref.getText().toString()));
        LinearLayout.LayoutParams llp=new LinearLayout.LayoutParams(-1,dp(40));llp.setMargins(0,dp(8),0,0);refCard.addView(lookup,llp);
        LinearLayout.LayoutParams rclp=new LinearLayout.LayoutParams(-1,-2);rclp.setMargins(0,dp(4),0,dp(4));body.addView(refCard,rclp);
        if(selected==null){emptyStateInto(body,LabIcon.BLUETOOTH,getString(R.string.copy_063),getString(R.string.copy_064));return;}
        sectionHeader(getString(R.string.copy_084));
        card(selected.name,targetBrief(selected),null);
        if("BLE".equals(selected.source)){
            addEmphasisButton(getString(R.string.ai_hack_action),this::hackSelected);
            note(getString(R.string.ai_hack_note));
        }else note(getString(R.string.ai_hack_ble_only));
        playToneButton();soundCard();
        if(!hackReport.isEmpty()){
            card(getString(R.string.copy_044),hackReport.summary(this),null);note(getString(R.string.copy_045));
            addButton(getString(R.string.ai_explain_hack),()->{q.setText(R.string.ai_explain_hack_query);answer(q.getText().toString());});
        }
        addButton(getString(R.string.copy_046),()->showPage("Device Panel"));
        addButton(getString(R.string.copy_085),()->{q.setText(R.string.assistant_selected_query);answer(q.getText().toString());});
    }
    private void answerCard(String text){
        LinearLayout shell=cardShell();
        LinearLayout head=new LinearLayout(this);head.setOrientation(LinearLayout.HORIZONTAL);head.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout icon=new FrameLayout(this);icon.setBackground(Ui.iconTile(this,Ui.OK));
        icon.addView(new LabIcon(this,LabIcon.SHIELD,Ui.OK),new FrameLayout.LayoutParams(dp(19),dp(19),Gravity.CENTER));
        head.addView(icon,new LinearLayout.LayoutParams(dp(34),dp(34)));
        TextView title=Ui.label(this,getString(R.string.copy_152),Ui.TEXT,12,.06f,true);
        LinearLayout.LayoutParams tlp=new LinearLayout.LayoutParams(0,-2,1);tlp.setMargins(dp(10),0,0,0);head.addView(title,tlp);
        head.addView(badge(getString(R.string.badge_local),Ui.OK));
        shell.addView(head);
        TextView output=Ui.label(this,text,MUTED,11.5f,0f,false);output.setText(Ui.mono(text));output.setLineSpacing(dp(4),1f);output.setPadding(0,dp(10),0,0);shell.addView(output);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(4),0,dp(4));body.addView(shell,lp);
    }
    private void showReference(String query){
        List<GattNames.Entry> results=GattNames.search(query,12);
        StringBuilder out=new StringBuilder();
        if(results.isEmpty())out.append("No curated entry matches \"").append(query==null?"":query.trim()).append("\".\n\nVendor UUIDs keep their hex; consult the manufacturer's documentation for those.");
        else for(GattNames.Entry entry:results)out.append(entry.describe()).append('\n');
        log("SIG reference search: "+results.size()+" match(es).");
        new AlertDialog.Builder(this).setTitle(getString(R.string.copy_125)).setMessage(out.toString())
                .setNegativeButton(getString(R.string.copy_126),null)
                .setPositiveButton(getString(R.string.copy_127),(d,w)->copyToClipboard(out.toString())).show();
    }
    private void answer(String query){
        StringBuilder out=new StringBuilder(getString(R.string.answer_facts)).append('\n');
        if(selected==null)out.append(getString(R.string.answer_no_device)).append('\n');
        else{
            out.append(getString(R.string.answer_selected,selected.name,selected.source,selected.address,
                    selected.rssi==0?getString(R.string.answer_not_reported):selected.rssi+" dBm",
                    selected.services.isEmpty()?getString(R.string.answer_none_reported):selected.services)).append('\n');
            if(gatt!=null&&gatt.getServices()!=null){
                out.append(getString(R.string.answer_gatt_count,gatt.getServices().size())).append('\n');
                for(BluetoothGattService service:gatt.getServices()){
                    List<String> chars=new ArrayList<>();
                    for(BluetoothGattCharacteristic c:service.getCharacteristics())chars.add(c.getUuid()+" ["+properties(c)+"]");
                    out.append("• ").append(service.getUuid()).append(" — ")
                            .append(chars.isEmpty()?getString(R.string.answer_no_chars):getString(R.string.answer_chars,join(chars,"; ")))
                            .append('\n');
                }
            }else out.append(getString(R.string.answer_no_gatt)).append('\n');
        }
        if(!hackReport.isEmpty())out.append('\n').append(getString(R.string.answer_hack_results,hackReport.summary(this))).append('\n');
        out.append('\n').append(getString(R.string.answer_interp)).append('\n');
        String lower=query.toLowerCase(Locale.US);
        if(lower.contains(getString(R.string.answer_uuid_label))||lower.contains(getString(R.string.answer_service_label))||lower.contains(getString(R.string.answer_characteristic_label))){
            out.append(getString(R.string.answer_uuid));
        }else if(lower.contains(getString(R.string.answer_security_label))||lower.contains(getString(R.string.answer_weak_label))||lower.contains(getString(R.string.answer_secure_label))){
            out.append(getString(R.string.answer_security));
        }else if(lower.contains(getString(R.string.answer_esp32_label))||lower.contains(getString(R.string.answer_led_label))||lower.contains(getString(R.string.answer_sensor_label))||lower.contains(getString(R.string.answer_comms_label))){
            out.append(getString(R.string.answer_esp32));
        }else{
            out.append(getString(R.string.answer_general));
        }
        out.append("\n\n").append(getString(R.string.answer_limit)).append('\n').append(getString(R.string.answer_limit_text));
        answerCard(out.toString());log("Local assistant analysis run.");
        if(AssistantIntent.wantsHack(query)&&selected!=null&&"BLE".equals(selected.source))hackSelected();
    }
    private void logs(){
        heading(getString(R.string.heading_log));
        consoleHero(LabIcon.TERMINAL,getString(R.string.heading_log),getString(R.string.copy_086),activityLog.size()==1?getString(R.string.badge_event_one):getString(R.string.badge_events,activityLog.size()),Ui.ACCENT);
        Button save=primaryButton(getString(R.string.copy_087));save.setOnClickListener(v->saveSession());
        body.addView(save,new LinearLayout.LayoutParams(-1,dp(44)));
        addButton(getString(R.string.copy_088),this::exportSession);
        addButton(getString(R.string.copy_089),()->{activityLog.clear();notifications.clear();showPage("Activity Log");});
        sectionHeader(getString(R.string.copy_090));
        List<SessionStore.SavedSession> saved=sessionStore.list();
        if(saved.isEmpty())emptyStateInto(body,LabIcon.TERMINAL,getString(R.string.no_saved),getString(R.string.copy_091));
        else{note(getString(R.string.copy_092,saved.size(),SessionStore.MAX_SESSIONS));for(SessionStore.SavedSession savedSession:saved)savedSessionCard(savedSession);}
        sectionHeader(getString(R.string.copy_093));
        List<String> entries=activityLog.entries();
        if(entries.isEmpty())emptyStateInto(body,LabIcon.TERMINAL,getString(R.string.copy_093),getString(R.string.copy_094));
        else for(int i=entries.size()-1;i>=0;i--)logRow(entries.get(i));
    }
    private void savedSessionCard(SessionStore.SavedSession savedSession){
        LinearLayout shell=cardShell();
        LinearLayout head=new LinearLayout(this);head.setOrientation(LinearLayout.HORIZONTAL);head.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout icon=new FrameLayout(this);icon.setBackground(Ui.iconTile(this,Ui.ACCENT));
        icon.addView(new LabIcon(this,LabIcon.TERMINAL,Ui.ACCENT),new FrameLayout.LayoutParams(dp(18),dp(18),Gravity.CENTER));
        head.addView(icon,new LinearLayout.LayoutParams(dp(32),dp(32)));
        TextView id=Ui.label(this,savedSession.id,Ui.TEXT,12,.03f,true);id.setSingleLine(true);id.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams ilp=new LinearLayout.LayoutParams(0,-2,1);ilp.setMargins(dp(9),0,dp(6),0);head.addView(id,ilp);
        head.addView(badge(getString(R.string.badge_saved),Ui.OK));shell.addView(head);
        TextView summary=Ui.label(this,savedSession.summary()+"\n"+getString(R.string.copy_201),Ui.MUTED,11.5f,0f,false);summary.setLineSpacing(dp(3),1f);summary.setPadding(0,dp(8),0,0);shell.addView(summary);
        LinearLayout actions=new LinearLayout(this);actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.addView(smallButton(getString(R.string.copy_088),()->reExportSaved(savedSession.id)),new LinearLayout.LayoutParams(0,dp(36),1));
        LinearLayout.LayoutParams dlp=new LinearLayout.LayoutParams(0,dp(36),1);dlp.setMargins(dp(5),0,0,0);
        actions.addView(smallButton(getString(R.string.copy_132,savedSession.id),()->confirmDeleteSaved(savedSession.id)),dlp);
        LinearLayout.LayoutParams alp=new LinearLayout.LayoutParams(-1,-2);alp.setMargins(0,dp(9),0,0);shell.addView(actions,alp);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(4),0,dp(4));body.addView(shell,lp);
    }
    private void saveSession(){try{String exportedAt=SessionExport.iso(System.currentTimeMillis());String id=sessionStore.save(exportedAt,allDevices().size(),activityLog.size(),sessionJson(exportedAt),sessionCsv());log("Session saved to app storage as "+id+".");toast("Session saved.");showPage("Activity Log");}catch(Exception e){toast("Save failed: "+e.getMessage());log("Session save failed: "+e.getMessage());}}
    private void reExportSaved(String id){new AlertDialog.Builder(this).setTitle(getString(R.string.copy_130)).setMessage(id).setItems(new String[]{getString(R.string.copy_136),getString(R.string.copy_137),getString(R.string.copy_138),getString(R.string.copy_139)},(d,which)->exportSaved(id,which)).setNegativeButton(getString(R.string.copy_118),null).show();}
    private void confirmDeleteSaved(String id){new AlertDialog.Builder(this).setTitle(getString(R.string.copy_131)).setMessage(getString(R.string.copy_198,id)).setNegativeButton(getString(R.string.copy_118),null).setPositiveButton(getString(R.string.copy_133),(d,w)->{if(sessionStore.delete(id)){log("Saved session removed: "+id+".");toast("Saved session deleted.");}else{log("Saved session delete failed: "+id+" (already gone, or a file could not be removed).");toast("Could not delete "+id+".");}showPage("Activity Log");}).show();}
    private void exportSaved(String id,int which){try{if(which==0)createDocument(sessionStore.csv(id),"text/csv","csv",REQ_EXPORT_CSV);else if(which==1)createDocument(sessionStore.json(id),"application/json","json",REQ_EXPORT_JSON);else if(which==2)shareText(sessionStore.csv(id),"Bluetooth AI Lab session (CSV)");else shareText(sessionStore.json(id),"Bluetooth AI Lab session (JSON)");}catch(Exception e){toast("Saved session could not be read.");log("Saved session read failed: "+e.getMessage());}}
    private void exportSession(){new AlertDialog.Builder(this).setTitle(getString(R.string.copy_134)).setItems(new String[]{getString(R.string.copy_136),getString(R.string.copy_137),getString(R.string.copy_138),getString(R.string.copy_139)},(d,which)->{if(which==0)createDocument(sessionCsv(),"text/csv","csv",REQ_EXPORT_CSV);else if(which==1)createDocument(sessionJson(),"application/json","json",REQ_EXPORT_JSON);else if(which==2)shareText(sessionCsv(),"Bluetooth AI Lab session (CSV)");else shareText(sessionJson(),"Bluetooth AI Lab session (JSON)");}).setNegativeButton(getString(R.string.copy_118),null).show();}
    private void createDocument(String content,String mime,String ext,int requestCode){pendingExport=content;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime).putExtra(Intent.EXTRA_TITLE,exportFileName(ext));try{startActivityForResult(i,requestCode);}catch(Exception e){pendingExport=null;toast("No file picker available.");log("Export failed: "+e.getMessage());}}
    private void shareText(String content,String subject){Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT,subject).putExtra(Intent.EXTRA_TEXT,content);try{startActivity(Intent.createChooser(send,getString(R.string.copy_135)));log("Session export shared as text.");}catch(Exception e){toast("No app can receive the export.");log("Share failed: "+e.getMessage());}}
    private void writeExport(Uri uri){String content=pendingExport;pendingExport=null;if(content==null){toast("Nothing to export.");return;}try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IllegalStateException("no output stream");out.write(content.getBytes(StandardCharsets.UTF_8));toast("Session exported.");log("Session exported to a user-chosen file.");showPage(page);}catch(Exception e){toast("Export failed: "+e.getMessage());log("Export failed: "+e.getMessage());}}
    private String exportFileName(String ext){return "bluetoothailab-session-"+new SimpleDateFormat("yyyyMMdd-HHmmss",Locale.US).format(new Date())+"."+ext;}
    private List<DeviceRow> allDevices(){List<DeviceRow> all=new ArrayList<>(bleDevices.values());all.addAll(classicDevices.values());return all;}
    private String sessionCsv(){List<SessionExport.Device> rows=new ArrayList<>();for(DeviceRow d:allDevices())rows.add(new SessionExport.Device(d.source,d.name,d.address,d.rssi,d.services,SessionExport.iso(d.seen)));return SessionExport.csv(rows,notificationRowsForCsv(),activityLog.entries());}
    private List<SessionExport.Notification> notificationRowsForCsv(){List<SessionExport.Notification> rows=new ArrayList<>();String name=connectTarget==null?"":connectTarget.name;String address=connectTarget==null?"":connectTarget.address;SimpleDateFormat clock=new SimpleDateFormat("HH:mm:ss",Locale.US);for(NotificationLog.Entry e:notifications.entries())rows.add(new SessionExport.Notification(e.type(),name,address,clock.format(new Date(e.at)),e.characteristicUuid,NotificationLog.hex(e.value)));return rows;}
    private String sessionJson(){return sessionJson(SessionExport.iso(System.currentTimeMillis()));}
    private String sessionJson(String exportedAt){List<SessionJson.Device> devices=new ArrayList<>();for(DeviceRow d:allDevices()){List<String> uuids=new ArrayList<>();if(!d.services.isEmpty())uuids.addAll(Arrays.asList(d.services.split(", ")));devices.add(new SessionJson.Device(d.source,d.name,d.address,d.rssi==0?null:d.rssi,uuids,SessionExport.iso(d.seen)));}List<SessionJson.Notification> notes=new ArrayList<>();for(NotificationLog.Entry e:notifications.entries())notes.add(new SessionJson.Notification(SessionExport.iso(e.at),e.characteristicUuid,e.type(),NotificationLog.hex(e.value),e.value.length));return SessionJson.build(getPackageName(),appVersion(),exportedAt,devices,notes,NotificationStats.of(notifications.entries()),activityLog.entries());}
    /** The debug source set returns true here; the release no-op returns false. */
    private boolean debugPeripheralAvailable(){
        return DebugHooks.available();
    }
    /** Debug-only entry point; release builds contain neither this path nor the class. */
    private void runDebugPeripheral(){
        try{DebugHooks.attach(this);}
        catch(Throwable error){toast("The debug virtual peripheral is unavailable in this build.");}
    }
    private String appVersion(){try{String v=getPackageManager().getPackageInfo(getPackageName(),0).versionName;return v==null?"unknown":v;}catch(Exception e){return "unknown";}}
    private void securityAudit(){
        heading(getString(R.string.audit_heading));
        note(getString(R.string.audit_intro));
        if(selected==null){emptyState(LabIcon.SHIELD,getString(R.string.audit_no_device),getString(R.string.audit_select_device),getString(R.string.copy_038),()->showPage("BLE Scanner"));return;}
        DeviceRow shown=gatt!=null&&connectTarget!=null?connectTarget:selected;
        SecurityAudit.Report report=auditReport(shown);
        consoleHero(LabIcon.SHIELD,shown.name,shown.address+" · "+shown.source,auditPostureLabel(report.posture),auditPostureTone(report.posture));
        auditSummary(report);
        sectionHeader(getString(R.string.audit_findings));
        if(report.findings.isEmpty())emptyStateInto(body,LabIcon.SHIELD,getString(R.string.audit_no_findings_title),getString(R.string.audit_no_findings_body));
        else for(SecurityAudit.Finding finding:report.findings)auditFindingCard(finding);
        sectionHeader(getString(R.string.audit_scope_title));
        note(getString(R.string.audit_scope_body));
        addButton(getString(R.string.audit_refresh),()->showPage("Security Audit"));
        addButton(getString(R.string.audit_inspector),()->showPage("Device Inspector"));
    }
    private SecurityAudit.Report auditReport(DeviceRow d){
        List<SecurityAudit.Service> services=new ArrayList<>();
        boolean observed=false;
        try{
            if(gatt!=null&&gatt.getServices()!=null){
                observed=true;
                for(BluetoothGattService service:gatt.getServices()){
                    List<SecurityAudit.Characteristic> characteristics=new ArrayList<>();
                    for(BluetoothGattCharacteristic characteristic:service.getCharacteristics()){
                        characteristics.add(new SecurityAudit.Characteristic(characteristic.getUuid().toString(),characteristic.getProperties(),characteristic.getPermissions()));
                    }
                    services.add(new SecurityAudit.Service(service.getUuid().toString(),characteristics));
                }
            }
        }catch(Exception ignored){observed=false;}
        String unnamed=getString(R.string.copy_215);
        boolean named=d.name!=null&&!d.name.trim().isEmpty()&&!d.name.equals(unnamed);
        String transport="BLE".equals(d.source)?"BLE":"CLASSIC";
        return SecurityAudit.audit(new SecurityAudit.Device(d.name,d.address,transport,d.bond,named,observed,services));
    }
    private void auditSummary(SecurityAudit.Report report){
        LinearLayout card=cardShell();
        String coverageText=report.gattObserved?getString(R.string.audit_coverage,getResources().getQuantityString(R.plurals.audit_service_count,report.serviceCount,report.serviceCount),getResources().getQuantityString(R.plurals.audit_characteristic_count,report.characteristicCount,report.characteristicCount)):getString(R.string.audit_coverage_none);
        TextView coverage=Ui.label(this,coverageText,Ui.MUTED,11.5f,.01f,false);
        coverage.setLineSpacing(dp(3),1f);card.addView(coverage);
        LinearLayout counts=new LinearLayout(this);counts.setOrientation(LinearLayout.HORIZONTAL);counts.setGravity(Gravity.CENTER_VERTICAL);
        counts.addView(badge(getString(R.string.audit_high)+" "+report.high,report.high>0?Ui.MAGENTA:Ui.MUTED));
        LinearLayout.LayoutParams gap=new LinearLayout.LayoutParams(-2,-2);gap.setMargins(dp(6),0,0,0);counts.addView(badge(getString(R.string.audit_medium)+" "+report.medium,report.medium>0?Ui.WARN:Ui.MUTED),gap);
        LinearLayout.LayoutParams gap2=new LinearLayout.LayoutParams(-2,-2);gap2.setMargins(dp(6),0,0,0);counts.addView(badge(getString(R.string.audit_low)+" "+report.low,report.low>0?Ui.BLUE:Ui.MUTED),gap2);
        LinearLayout.LayoutParams gap3=new LinearLayout.LayoutParams(-2,-2);gap3.setMargins(dp(6),0,0,0);counts.addView(badge(getString(R.string.audit_info)+" "+report.info,report.info>0?Ui.MUTED:Ui.MUTED),gap3);
        android.widget.HorizontalScrollView strip=new android.widget.HorizontalScrollView(this);strip.setHorizontalScrollBarEnabled(false);strip.setFillViewport(true);
        strip.addView(counts,new android.widget.HorizontalScrollView.LayoutParams(-2,-2));
        LinearLayout.LayoutParams slp=new LinearLayout.LayoutParams(-1,-2);slp.setMargins(0,dp(10),0,0);card.addView(strip,slp);
        if(report.gattObserved){
            TextView writable=Ui.label(this,report.writableCount==0?getString(R.string.audit_writable_none):getResources().getQuantityString(R.plurals.audit_writable_count,report.writableCount,report.writableCount),Ui.MUTED,11,.01f,false);
            writable.setPadding(0,dp(8),0,0);card.addView(writable);
        }
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(6),0,dp(4));body.addView(card,lp);
    }
    private void auditFindingCard(SecurityAudit.Finding finding){
        int tone=auditSeverityTone(finding.severity);
        LinearLayout card=cardShell();
        LinearLayout head=new LinearLayout(this);head.setOrientation(LinearLayout.HORIZONTAL);head.setGravity(Gravity.TOP);
        head.addView(badge(getString(auditSeverityRes(finding.severity)),tone));
        TextView title=Ui.label(this,getString(auditTitleRes(finding.code)),Ui.TEXT,13,.01f,true);
        title.setMaxLines(3);title.setLineSpacing(dp(2),1f);
        LinearLayout.LayoutParams tlp=new LinearLayout.LayoutParams(0,-2,1);tlp.setMargins(dp(9),0,0,0);head.addView(title,tlp);
        card.addView(head);
        TextView evidenceLabel=Ui.label(this,getString(R.string.audit_evidence),tone,9.5f,.10f,true);evidenceLabel.setPadding(0,dp(12),0,0);card.addView(evidenceLabel);
        TextView evidence=Ui.label(this,finding.evidence,Ui.TEXT,10.5f,0f,false);evidence.setText(Ui.mono(finding.evidence));evidence.setLineSpacing(dp(3),1f);evidence.setPadding(dp(9),dp(8),dp(9),dp(8));evidence.setBackground(Ui.rounded(Ui.BG,dp(6),Math.max(1,dp(1)),Ui.STROKE));
        LinearLayout.LayoutParams elp=new LinearLayout.LayoutParams(-1,-2);elp.setMargins(0,dp(5),0,0);card.addView(evidence,elp);
        TextView assessmentLabel=Ui.label(this,getString(R.string.audit_assessment),Ui.MUTED,9.5f,.10f,true);assessmentLabel.setPadding(0,dp(10),0,0);card.addView(assessmentLabel);
        TextView detail=Ui.label(this,getString(auditDetailRes(finding.code)),Ui.MUTED,11.5f,.005f,false);detail.setLineSpacing(dp(3),1f);detail.setPadding(0,dp(4),0,0);card.addView(detail);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(4),0,dp(4));body.addView(card,lp);
    }
    private int auditTitleRes(SecurityAudit.Code code){
        if(code==SecurityAudit.Code.WRITABLE_IDENTITY)return R.string.audit_title_writable_identity;
        if(code==SecurityAudit.Code.CLINICAL_WRITE)return R.string.audit_title_clinical_write;
        if(code==SecurityAudit.Code.UNBONDED_WRITE)return R.string.audit_title_unbonded_write;
        if(code==SecurityAudit.Code.UNAUTHENTICATED_WRITE)return R.string.audit_title_unauth_write;
        if(code==SecurityAudit.Code.ENCRYPTED_WITHOUT_MITM)return R.string.audit_title_encrypted_no_mitm;
        if(code==SecurityAudit.Code.UNDECLARED_WRITE_PERMISSION)return R.string.audit_title_undeclared_write;
        if(code==SecurityAudit.Code.WRITE_WITHOUT_RESPONSE)return R.string.audit_title_no_response;
        if(code==SecurityAudit.Code.SENSITIVE_SERVICE)return R.string.audit_title_sensitive_service;
        if(code==SecurityAudit.Code.VENDOR_SERVICE)return R.string.audit_title_vendor_service;
        if(code==SecurityAudit.Code.NO_ADVERTISED_NAME)return R.string.audit_title_no_name;
        if(code==SecurityAudit.Code.NO_GATT_COVERAGE)return R.string.audit_title_no_gatt;
        return R.string.audit_title_classic;
    }
    private int auditDetailRes(SecurityAudit.Code code){
        if(code==SecurityAudit.Code.WRITABLE_IDENTITY)return R.string.audit_detail_writable_identity;
        if(code==SecurityAudit.Code.CLINICAL_WRITE)return R.string.audit_detail_clinical_write;
        if(code==SecurityAudit.Code.UNBONDED_WRITE)return R.string.audit_detail_unbonded_write;
        if(code==SecurityAudit.Code.UNAUTHENTICATED_WRITE)return R.string.audit_detail_unauth_write;
        if(code==SecurityAudit.Code.ENCRYPTED_WITHOUT_MITM)return R.string.audit_detail_encrypted_no_mitm;
        if(code==SecurityAudit.Code.UNDECLARED_WRITE_PERMISSION)return R.string.audit_detail_undeclared_write;
        if(code==SecurityAudit.Code.WRITE_WITHOUT_RESPONSE)return R.string.audit_detail_no_response;
        if(code==SecurityAudit.Code.SENSITIVE_SERVICE)return R.string.audit_detail_sensitive_service;
        if(code==SecurityAudit.Code.VENDOR_SERVICE)return R.string.audit_detail_vendor_service;
        if(code==SecurityAudit.Code.NO_ADVERTISED_NAME)return R.string.audit_detail_no_name;
        if(code==SecurityAudit.Code.NO_GATT_COVERAGE)return R.string.audit_detail_no_gatt;
        return R.string.audit_detail_classic;
    }
    private int auditSeverityRes(SecurityAudit.Severity severity){
        if(severity==SecurityAudit.Severity.HIGH)return R.string.audit_high;
        if(severity==SecurityAudit.Severity.MEDIUM)return R.string.audit_medium;
        if(severity==SecurityAudit.Severity.LOW)return R.string.audit_low;
        return R.string.audit_info;
    }
    private int auditSeverityTone(SecurityAudit.Severity severity){
        if(severity==SecurityAudit.Severity.HIGH)return Ui.MAGENTA;
        if(severity==SecurityAudit.Severity.MEDIUM)return Ui.WARN;
        if(severity==SecurityAudit.Severity.LOW)return Ui.BLUE;
        return Ui.MUTED;
    }
    private String auditPostureLabel(SecurityAudit.Posture posture){
        if(posture==SecurityAudit.Posture.EXPOSED)return getString(R.string.audit_posture_exposed);
        if(posture==SecurityAudit.Posture.ATTENTION)return getString(R.string.audit_posture_attention);
        if(posture==SecurityAudit.Posture.REVIEW)return getString(R.string.audit_posture_review);
        if(posture==SecurityAudit.Posture.INCOMPLETE)return getString(R.string.audit_posture_incomplete);
        return getString(R.string.audit_posture_clear);
    }
    private int auditPostureTone(SecurityAudit.Posture posture){
        if(posture==SecurityAudit.Posture.EXPOSED)return Ui.MAGENTA;
        if(posture==SecurityAudit.Posture.ATTENTION)return Ui.WARN;
        if(posture==SecurityAudit.Posture.REVIEW)return Ui.BLUE;
        if(posture==SecurityAudit.Posture.INCOMPLETE)return Ui.MUTED;
        return Ui.OK;
    }
    private void settings(){
        heading(getString(R.string.tab_settings));note(getString(R.string.copy_095));
        sectionHeader(getString(R.string.system_title));
        card(getString(R.string.copy_096),getString(R.string.copy_097),null);
        permissionCard();
        card(getString(R.string.copy_153),getString(R.string.copy_098,adapter==null?getString(R.string.copy_181):adapter.isEnabled()?getString(R.string.copy_179):getString(R.string.copy_180)),null);
        addButton(getString(R.string.copy_031),this::requestBtPermissions);
        addButton(getString(R.string.copy_099),this::openAppSettings);
        addButton(getString(R.string.copy_100),()->{stopBle();stopClassic();showPage("Settings");});
        if(gatt!=null)addButton(getString(R.string.copy_101),()->{disconnectGatt();showPage("Settings");});
        sectionHeader(getString(R.string.tools_title));note(getString(R.string.tools_note));
        toolRow(LabIcon.DEVICES,getString(R.string.nav_inspector),()->showPage(selected==null?"Devices":"Device Inspector"));
        toolRow(LabIcon.SHIELD,getString(R.string.nav_audit),()->showPage("Security Audit"));
        toolRow(LabIcon.CHIP,getString(R.string.nav_panel),()->showPage("Device Panel"));
        toolRow(LabIcon.BLUETOOTH,getString(R.string.nav_esp32),()->showPage("ESP32 Controller"));
        toolRow(LabIcon.SHIELD,getString(R.string.nav_assistant),()->showPage("AI Assistant"));
        toolRow(LabIcon.TERMINAL,getString(R.string.nav_log),()->showPage("Activity Log"));
        sectionHeader(getString(R.string.action_diagnostics));
        addButton(getString(R.string.action_diagnostics),this::showDiagnostics);
        addButton(getString(R.string.action_self_check),this::showSelfCheck);
        addButton(rememberRecent?getString(R.string.action_recent_on,recentDevices.size()):getString(R.string.action_recent_off),this::toggleRemembered);
        if(!recentDevices.isEmpty())addButton(getString(R.string.action_clear_recent),this::clearRecent);
        note(getString(R.string.copy_102));
        note(buildStamp());
    }
    /** A settings destination: icon, label and a quiet chevron in one tappable instrument row. */
    private void toolRow(int icon,String label,Runnable action){
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12),dp(10),dp(12),dp(10));row.setBackground(Ui.cardTappable(this));row.setClickable(true);row.setOnClickListener(v->action.run());
        FrameLayout box=new FrameLayout(this);box.setBackground(Ui.iconTile(this,Ui.ACCENT));box.addView(new LabIcon(this,icon,Ui.ACCENT),new FrameLayout.LayoutParams(dp(20),dp(20),Gravity.CENTER));
        row.addView(box,new LinearLayout.LayoutParams(dp(36),dp(36)));
        TextView text=Ui.label(this,label,Ui.TEXT,11.5f,.05f,true);LinearLayout.LayoutParams tlp=new LinearLayout.LayoutParams(0,-2,1);tlp.setMargins(dp(12),0,0,0);row.addView(text,tlp);
        row.addView(Ui.label(this,"›",Ui.MUTED,18,0f,false));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(3),0,dp(3));body.addView(row,lp);
    }
    /** One log entry: the stamp column, then the message, so a long session scans vertically. */
    private void logRow(String entry){
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);row.setPadding(0,dp(10),0,dp(10));
        View dot=new View(this);dot.setBackground(Ui.rounded(Ui.ACCENT,dp(3),0,0));
        LinearLayout.LayoutParams dotlp=new LinearLayout.LayoutParams(dp(6),dp(6));dotlp.setMargins(0,dp(6),dp(9),0);row.addView(dot,dotlp);
        TextView time=Ui.label(this,LogLine.time(entry),Ui.ACCENT,10f,0f,false);time.setTypeface(Ui.MONO);time.setSingleLine(true);
        LinearLayout.LayoutParams tlp=new LinearLayout.LayoutParams(-2,-2);tlp.setMargins(0,0,dp(8),0);row.addView(time,tlp);
        TextView text=Ui.label(this,LogLine.body(entry),MUTED,12f,0f,false);text.setText(Ui.mono(LogLine.body(entry)));text.setLineSpacing(dp(3),1f);
        row.addView(text,new LinearLayout.LayoutParams(0,-2,1));
        body.addView(row);
        View divider=new View(this);divider.setBackgroundColor(Ui.STROKE);body.addView(divider,new LinearLayout.LayoutParams(-1,Math.max(1,dp(1))));
    }
    /** Long-press on a card puts its text on the clipboard, e.g. a MAC or UUID to paste elsewhere. */
    private void copyToClipboard(String text){ClipboardManager cm=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(cm==null){toast("Clipboard unavailable.");return;}cm.setPrimaryClip(ClipData.newPlainText("Bluetooth AI Lab",text));toast("Copied to clipboard.");}
    private void log(String s){activityLog.add(new SimpleDateFormat("HH:mm:ss",Locale.US).format(new Date())+"  "+s);}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] results){super.onRequestPermissionsResult(requestCode,permissions,results);if(requestCode==REQ_PERMS){boolean ok=true;for(int r:results)if(r!=PackageManager.PERMISSION_GRANTED)ok=false;if(ok)toast("Permission granted.");else if(permissionsBlocked())showPermissionBlocked();else toast("Permission denied. Bluetooth scanning and device details may be unavailable.");showPage(page);}}
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){super.onActivityResult(requestCode,resultCode,data);if(requestCode==REQ_EXPORT_CSV||requestCode==REQ_EXPORT_JSON||requestCode==REQ_EXPORT_STREAM){if(resultCode==RESULT_OK&&data!=null&&data.getData()!=null)writeExport(data.getData());else{pendingExport=null;toast("Export cancelled.");}}else if(requestCode==REQ_ENABLE){if(resultCode==RESULT_OK)toast("Bluetooth enabled.");else toast("Bluetooth remains disabled.");showPage(page);}}
    @Override protected void onResume(){super.onResume();refreshSoundCard();updateStatusChip();if(initialized&&"Settings".equals(page))showPage(page);}
    /** Back returns to the Dashboard before it leaves the app, because the nav is the way around. */
    @Override public void onBackPressed(){if(!"Dashboard".equals(page)){showPage("Dashboard");return;}super.onBackPressed();}
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putString(KEY_SNAPSHOT,currentSnapshot().encode());}
    @Override protected void onStop(){super.onStop();if(scanning){stopBle();updateStatusChip();if(initialized&&("Dashboard".equals(page)||"BLE Scanner".equals(page)))showPage(page);}try{if(adapter!=null&&adapter.isDiscovering())adapter.cancelDiscovery();}catch(SecurityException ignored){}classicDiscovering=false;}
    @Override protected void onDestroy(){if(scanning)stopBle();session.clear();handler.removeCallbacksAndMessages(null);if(gatt!=null){try{gatt.disconnect();gatt.close();}catch(SecurityException ignored){}gatt=null;}if(classicReceiverRegistered){try{unregisterReceiver(classicReceiver);}catch(Exception ignored){}classicReceiverRegistered=false;}if(bondReceiverRegistered){try{unregisterReceiver(bondReceiver);}catch(Exception ignored){}bondReceiverRegistered=false;}super.onDestroy();}
}
