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
    private LinearLayout root, body, header, navInner;
    private ScrollView scroll;
    private android.widget.HorizontalScrollView navScroll;
    private View navFade;
    private TextView navHint;
    private final Map<Button, String> navChips = new LinkedHashMap<>();
    private TextView status;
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
    private TextView notificationTrend;
    private boolean refreshPending;
    private RecentDevices recentDevices = new RecentDevices();
    private final Set<String> pinned = new LinkedHashSet<>();
    private boolean rememberRecent = true;
    private String bleQuery = "";
    private boolean hideUnnamed;
    private ScanFilter.Sort bleSort = ScanFilter.Sort.SIGNAL;
    private final LinkQuality linkQuality = new LinkQuality();
    private String lastToneRoute = "not played yet";
    private final Runnable refreshRunnable = new Runnable() {
        @Override public void run() {
            refreshPending = false;
            if ("BLE Scanner".equals(page)) renderBleList();
            else if ("Dashboard".equals(page) || "Classic Scanner".equals(page)) showPage(page);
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
        header=new LinearLayout(this); header.setOrientation(LinearLayout.VERTICAL); header.setPadding(dp(20),dp(20),dp(20),dp(15)); header.setBackgroundColor(Ui.SURFACE);
        LinearLayout brandRow=new LinearLayout(this); brandRow.setOrientation(LinearLayout.HORIZONTAL); brandRow.setGravity(Gravity.CENTER_VERTICAL);
        View mark=new View(this); mark.setBackground(Ui.rounded(Ui.ACCENT,dp(3),0,0)); LinearLayout.LayoutParams mlp=new LinearLayout.LayoutParams(dp(4),dp(23)); mlp.setMargins(0,0,dp(11),0); brandRow.addView(mark,mlp);
        TextView brand=Ui.label(this,"BLUETOOTH / AI LAB",Ui.TEXT,19,.06f,true); brandRow.addView(brand);
        header.addView(brandRow);
        TextView sub=Ui.label(this,"PASSIVE INSPECTION · LOCAL ONLY",Ui.MUTED,10,.10f,true); sub.setSingleLine(false); sub.setMaxLines(2); sub.setPadding(dp(15),dp(7),0,0); header.addView(sub,new LinearLayout.LayoutParams(-1,-2));
        // The stamp gets its own line under the status chip: at a large font the two together
        // could not share one row, and they already only just fit at 1.3.
        LinearLayout statusRow=new LinearLayout(this); statusRow.setOrientation(LinearLayout.VERTICAL);
        status=Ui.label(this,"●  READY",Ui.MUTED,10,.06f,true); status.setSingleLine(true); status.setPadding(dp(12),dp(7),dp(12),dp(7)); status.setBackground(Ui.chip(Ui.MUTED,dp(20)));
        statusRow.addView(status,new LinearLayout.LayoutParams(-2,-2));
        TextView build=Ui.label(this,buildStamp(),Ui.MUTED,10,.04f,true); build.setGravity(Gravity.END); build.setSingleLine(true);
        // Wrap the stamp and align it to the row end: a full-width text view could be clipped to its
        // first measure on the very first screen, which cut the version off in the render harness.
        LinearLayout.LayoutParams blp=new LinearLayout.LayoutParams(-2,-2); blp.gravity=Gravity.END; blp.setMargins(0,dp(8),0,0); statusRow.addView(build,blp);
        LinearLayout.LayoutParams srp=new LinearLayout.LayoutParams(-1,-2); srp.setMargins(dp(15),dp(14),0,0); header.addView(statusRow,srp);
        root.addView(header,new LinearLayout.LayoutParams(-1,-2));
        View hair=new View(this); hair.setBackgroundColor(Ui.STROKE); root.addView(hair,new LinearLayout.LayoutParams(-1,Math.max(1,dp(1))));
        navInner=new LinearLayout(this); navInner.setOrientation(LinearLayout.VERTICAL); navInner.setBackgroundColor(Ui.BG); navInner.setPadding(dp(14),dp(10),dp(14),dp(4));
        root.addView(navInner,new LinearLayout.LayoutParams(-1,-2));
        View hair2=new View(this); hair2.setBackgroundColor(Ui.STROKE); root.addView(hair2,new LinearLayout.LayoutParams(-1,Math.max(1,dp(1))));
        scroll=new ScrollView(this); scroll.setVerticalScrollBarEnabled(false); scroll.setClipToPadding(false); body=new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL); body.setPadding(dp(18),dp(10),dp(18),dp(32)); scroll.addView(body); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);
    }
    private void createSession() {
        session = new GattSession(transport, GATT_TIMEOUT_MS, CONNECT_TIMEOUT_MS, new GattOperationQueue.Scheduler() {
            @Override public void schedule(Runnable task, long delayMs) { handler.postDelayed(task, delayMs); }
            @Override public void cancel(Runnable task) { handler.removeCallbacks(task); }
        }, new GattSession.Listener() {
            @Override public void onLog(String message) { log("GATT " + message); }
            @Override public void onStateChanged() { if ("Device Inspector".equals(page) || "ESP32 Controller".equals(page) || "Device Panel".equals(page)) showPage(page); }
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
        new AlertDialog.Builder(this).setTitle("HACK DEVICE · "+selected.address)
                .setMessage("This runs only what Android allows an app: connect, enumerate services and characteristics, and read each characteristic that exposes READ.\n\nOnly continue for hardware you own or are authorized to test.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("I am authorized · run",(d,w)->hackRun()).show();
    }
    private void hackRun(){
        if(selected==null)return;
        if(hackRunActive){toast("A HACK run is already in progress.");return;}
        // Never read through a link that belongs to a different device than the one on screen.
        if(gatt!=null&&connectTarget!=null&&!connectTarget.address.equals(selected.address)){
            log("HACK run: closing the link to "+connectTarget.address+" so the selected device is used.");
            disconnectGatt();
        }
        hackReads=0;hackReadTarget=0;hackReport.clear();
        log("HACK run authorized for "+selected.address+".");
        if(gatt==null){hackArmed=true;connectSelected();}else hackReadAll();
    }
    /** Queues a read for every READ characteristic on the connected link and counts the surface. */
    private void hackReadAll(){
        hackArmed=false;hackRunActive=false;hackReads=0;hackReadTarget=0;hackReport.clear();
        if(gatt==null||gatt.getServices()==null||gatt.getServices().isEmpty()){log("HACK run aborted: no services on this link.");return;}
        int services=0,characteristics=0,readable=0;
        List<BluetoothGattCharacteristic> toRead=new ArrayList<>();
        for(BluetoothGattService s:gatt.getServices()){services++;for(BluetoothGattCharacteristic c:s.getCharacteristics()){characteristics++;if((c.getProperties()&BluetoothGattCharacteristic.PROPERTY_READ)!=0){readable++;toRead.add(c);}}}
        hackReadable=readable;
        log(TargetBrief.surface(services,characteristics,readable));
        for(BluetoothGattCharacteristic c:toRead){if(session.readCharacteristic(c.getUuid().toString()))hackReadTarget++;}
        if(hackReadTarget==0){log(TargetBrief.finished(0,0));toast("Nothing on this device exposes READ.");return;}
        hackRunActive=true;
        log("HACK run reading "+hackReadTarget+" value(s)…");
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
    private String stateChip(){String s=session.status();String u=s.toUpperCase(Locale.US);if(u.startsWith("CONNECTED"))return "●  CONNECTED";if(u.startsWith("DISCONNECTED"))return "●  NOT CONNECTED";if(u.startsWith("CONNECTING"))return "●  CONNECTING";return "●  "+(u.length()>26?u.substring(0,26)+"…":u);}
    /** Which build is installed, so a stale APK is visible at a glance. */
    private String buildStamp(){try{android.content.pm.PackageInfo info=getPackageManager().getPackageInfo(getPackageName(),0);return "BUILD "+info.versionName+" · "+new SimpleDateFormat("HH:mm",Locale.US).format(new Date(info.lastUpdateTime));}catch(Exception e){return "BUILD "+appVersion();}}
    private int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+.5f);}
    private TextView text(String s,int size,int color,boolean bold){return Ui.label(this,s,color,size,0f,bold);}
    private void showPage(String p) {
        String previous=page; int previousScroll=scroll==null?0:scroll.getScrollY();
        page=p; bleListHost=null; bleCount=null; latestDetails=null; notificationSummary=null; notificationStatsLine=null; notificationTrend=null; notificationList=null; panelValues.clear(); body.removeAllViews(); emphasisUsed=false; soundDetails=null;
        sectionNav();
        if(p.equals("Dashboard")) dashboard(); else if(p.equals("BLE Scanner")) bleScreen(); else if(p.equals("Classic Scanner")) classicScreen(); else if(p.equals("Device Inspector")) inspector(); else if(p.equals("Device Panel")) panel(); else if(p.equals("ESP32 Controller")) controller(); else if(p.equals("AI Assistant")) assistant(); else if(p.equals("Activity Log")) logs(); else settings();
        updateStatusChip();
        // A page change opens at the top; a same-page rebuild (scan refresh, bond, resume) keeps the
        // reader where they were, because yanking the screen back to the top interrupts them.
        if(scroll!=null){
            if(p.equals(previous))scroll.post(()->scroll.scrollTo(0,previousScroll));
            else scroll.scrollTo(0,0);
        }
    }
    /** The header chip: scanning, connected, or the session state, in one colour-coded place. */
    private void updateStatusChip(){if(status==null)return;status.setText(scanning?"●  SCANNING":stateChip());int tone=scanning?Ui.ACCENT:linkUp()?Ui.OK:gatt!=null?Ui.ACCENT:Ui.MUTED;status.setTextColor(tone);status.setContentDescription(getString(R.string.cd_status,status.getText()));status.setBackground(Ui.chip(tone,dp(20)));
    }
    private void sectionNav(){
        if(navInner==null)return;
        if(navChips.isEmpty())buildNav();
        for(Map.Entry<Button,String> entry:navChips.entrySet()){
            boolean on=entry.getValue().equals(page);
            entry.getKey().setTextColor(on?Ui.BG:Ui.MUTED);
            entry.getKey().setBackground(on?Ui.rounded(Ui.ACCENT,dp(18),0,0):Ui.button(this));
        }
    }
    /** At 1.5x text and above no three-across grid can hold a screen name, so the nav scrolls. */
    private boolean largeText(){return getResources().getConfiguration().fontScale>=1.5f;}
    /**
     * Three chip rows of three, built once; a page change only restyles them. Three across keeps a
     * full screen name on one line at 360dp width and 1.3 font scale, and every chip is 48dp tall
     * so it stays inside Android's minimum touch target. At 1.5x and above the grid becomes one
     * horizontally scrollable row, each chip sized to its label, so nothing shrinks or clips.
     */
    private void buildNav(){
        navInner.removeAllViews();
        String[][] rows={{getString(R.string.nav_dashboard),"Dashboard"},{getString(R.string.nav_scanner),"BLE Scanner"},{getString(R.string.nav_classic),"Classic Scanner"}};
        String[][] rows2={{getString(R.string.nav_inspector),"Device Inspector"},{getString(R.string.nav_panel),"Device Panel"},{getString(R.string.nav_esp32),"ESP32 Controller"}};
        String[][] rows3={{getString(R.string.nav_assistant),"AI Assistant"},{getString(R.string.nav_log),"Activity Log"},{getString(R.string.nav_settings),"Settings"}};
        if(largeText()){
            String[][] all=new String[9][];
            System.arraycopy(rows,0,all,0,3);System.arraycopy(rows2,0,all,3,3);System.arraycopy(rows3,0,all,6,3);
            navScroll=new android.widget.HorizontalScrollView(this);
            navScroll.setHorizontalScrollBarEnabled(false);
            navScroll.addView(navRow(all,false),new android.widget.FrameLayout.LayoutParams(-2,-2));
            // The fade and the hint are the only cue that seven more screens sit off-screen.
            android.widget.FrameLayout holder=new android.widget.FrameLayout(this);
            holder.addView(navScroll,new android.widget.FrameLayout.LayoutParams(-1,dp(48)));
            navFade=new View(this);
            navFade.setBackground(Ui.edgeFade(Ui.BG));
            android.widget.FrameLayout.LayoutParams fade=new android.widget.FrameLayout.LayoutParams(dp(32),dp(48));
            fade.gravity=Gravity.END; holder.addView(navFade,fade);
            navInner.addView(holder,new LinearLayout.LayoutParams(-1,dp(48)));
            navHint=Ui.label(this,"SWIPE FOR MORE SCREENS  →",Ui.MUTED,10,.08f,true);
            navHint.setPadding(dp(4),dp(7),0,dp(2));
            navInner.addView(navHint,new LinearLayout.LayoutParams(-1,-2));
            navScroll.setOnScrollChangeListener((v,sx,sy,osx,osy)->refreshNavAffordance());
            navScroll.post(this::refreshNavAffordance);
            return;
        }
        navInner.addView(navRow(rows,true),new LinearLayout.LayoutParams(-1,-2));
        navInner.addView(navRow(rows2,true),new LinearLayout.LayoutParams(-1,-2));
        navInner.addView(navRow(rows3,true),new LinearLayout.LayoutParams(-1,-2));
    }
    /** Hides the fade at the end of the row and the hint when the whole nav already fits. */
    private void refreshNavAffordance(){
        if(navScroll==null)return;
        if(navFade!=null)navFade.setVisibility(navScroll.canScrollHorizontally(1)?View.VISIBLE:View.GONE);
        if(navHint!=null){
            View row=navScroll.getChildAt(0);
            boolean wider=row!=null&&row.getWidth()>navScroll.getWidth();
            navHint.setVisibility(wider?View.VISIBLE:View.GONE);
        }
    }
    private LinearLayout navRow(String[][] items,boolean stretch){
        LinearLayout row=new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
        for(String[] item:items){
            Button chip=new Button(this); chip.setText(item[0]); chip.setAllCaps(false); chip.setSingleLine(true);
            chip.setTextSize(11f); chip.setLetterSpacing(.03f); chip.setTypeface(Ui.TITLE); chip.setGravity(Gravity.CENTER);
            chip.setStateListAnimator(null);
            chip.setMinHeight(0); chip.setMinimumHeight(0); chip.setMinWidth(0); chip.setMinimumWidth(0);
            chip.setPadding(stretch?dp(2):dp(14),0,stretch?dp(2):dp(14),0);
            chip.setContentDescription(getString(R.string.cd_nav_open,item[1]));chip.setOnClickListener(v->showPage(item[1]));
            navChips.put(chip,item[1]);
            LinearLayout.LayoutParams lp=stretch?new LinearLayout.LayoutParams(0,dp(48),1):new LinearLayout.LayoutParams(-2,dp(48));
            lp.setMargins(dp(2),0,dp(2),dp(5)); row.addView(chip,lp);
        }
        return row;
    }
    private Button button(String label){Button b=new Button(this); b.setText(label); b.setTextColor(CYAN); b.setAllCaps(false); b.setTextSize(12); b.setLetterSpacing(.05f); b.setTypeface(Ui.TITLE); b.setStateListAnimator(null); b.setBackground(Ui.button(this)); b.setPadding(dp(14),0,dp(14),0); return b;}
    private void heading(String s){LinearLayout row=new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL); View bar=new View(this); bar.setBackground(Ui.rounded(Ui.ACCENT,dp(2),0,0)); row.addView(bar,new LinearLayout.LayoutParams(dp(3),dp(14))); TextView t=Ui.label(this,s,Ui.TEXT,13,.13f,true); LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2); lp.setMargins(dp(10),0,0,0); row.addView(t,lp); LinearLayout.LayoutParams rlp=new LinearLayout.LayoutParams(-1,-2); rlp.setMargins(0,dp(24),0,dp(10)); body.addView(row,rlp);}
    private void note(String s){noteInto(body,s);}
    private TextView noteInto(LinearLayout host,String s){TextView t=Ui.label(this,s,MUTED,12.5f,0f,false); t.setText(Ui.mono(s)); t.setLineSpacing(dp(4),1f); t.setPadding(dp(2),dp(5),dp(2),dp(9)); host.addView(t); return t;}
    private void addButton(String label,Runnable action){Button b=button(label); b.setOnClickListener(v->action.run()); LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(48)); lp.setMargins(0,dp(5),0,dp(5)); body.addView(b,lp);}
    /** The one filled action a screen exists for; every later action stays outlined. */
    private void addEmphasisButton(String label,Runnable action){boolean filled=!emphasisUsed; emphasisUsed=true; Button b=button(label); if(filled){b.setTextColor(Ui.BG); b.setBackground(Ui.filledButton(this));} b.setOnClickListener(v->action.run()); LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(filled?52:48)); lp.setMargins(0,dp(5),0,dp(5)); body.addView(b,lp);}
    private void card(String title,String details,Runnable tap){cardInto(body,title,details,tap);}
    /** A card that fills the space a screen would otherwise leave blank, with the next step in it. */
    private void emptyCardInto(LinearLayout host,String title,String body){LinearLayout c=cardShell();c.addView(Ui.label(this,title,Ui.TEXT,12,.09f,true));TextView t=Ui.label(this,body,MUTED,12.5f,0f,false);t.setLineSpacing(dp(4),1f);t.setPadding(0,dp(7),0,0);c.addView(t);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(5),0,dp(5));host.addView(c,lp);}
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
        heading("RECENTLY SEEN");
        note("Remembered on this phone only; nothing is uploaded. Tap a device to select it, or turn this off in Settings.");
        int shown=0;
        for(RecentDevices.Entry entry:recentDevices.entries()){
            if(shown++>=6)break;
            String details=entry.source+" · "+entry.address+"\nBond: "+BondState.label(entry.bond)
                    +"\nLast seen: "+new SimpleDateFormat("MMM d · HH:mm",Locale.US).format(new Date(entry.lastSeen));
            card(entry.name,details,()->selectRecent(entry));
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
        new AlertDialog.Builder(this).setTitle("Diagnostic report").setMessage(report)
                .setNegativeButton("Close",null)
                .setPositiveButton("Share",(d,w)->shareText(report,"Bluetooth AI Lab diagnostic report")).show();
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
        new AlertDialog.Builder(this).setTitle(SessionSelfCheck.allPassed(steps)?"Self-check passed":"Self-check found a failure")
                .setMessage(report)
                .setNegativeButton("Close",null)
                .setPositiveButton("Share",(d,w)->shareText(report,"Bluetooth AI Lab session self-check")).show();
    }
    private void dashboard(){
        heading(getString(R.string.heading_dashboard)); note("Observe nearby Bluetooth radio traffic using this phone's hardware. No device connects unless you select it.");
        if(adapter==null){card("NO BLUETOOTH ADAPTER","This phone reports no Bluetooth adapter, so scanning and GATT are unavailable here.",null);}
        else if(!hasScanPermissions()){card("BLUETOOTH ACCESS NEEDED",permissionRationaleText(),null);addButton(getString(R.string.action_set_up),this::requestBtPermissions);}
        else if(Build.VERSION.SDK_INT<31&&!locationEnabled()){card("LOCATION SERVICES ARE OFF","Android 6–11 returns BLE and Classic scan results only while Location is on. Turn it on in Android settings, then scan again.",null);addButton("OPEN LOCATION SETTINGS",this::openLocationSettings);}
        LinearLayout tiles=new LinearLayout(this); tiles.setOrientation(LinearLayout.HORIZONTAL);
        tiles.addView(statTile(String.valueOf(bleDevices.size()),"BLE OBSERVED",()->showPage("BLE Scanner")),new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout.LayoutParams gap=new LinearLayout.LayoutParams(dp(10),1); tiles.addView(new View(this),gap);
        tiles.addView(statTile(String.valueOf(classicDevices.size()),"CLASSIC OBSERVED",()->showPage("Classic Scanner")),new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout.LayoutParams tlp=new LinearLayout.LayoutParams(-1,-2); tlp.setMargins(0,dp(6),0,dp(6)); body.addView(tiles,tlp);
        if(selected!=null){heading("EARBUDS / SPEAKER");playToneButton(true);soundCard();}
        addEmphasisButton(scanning?"STOP BLE SCAN":"START BLE SCAN",()->{if(scanning)stopBle();else startBle();showPage("Dashboard");});
        if(selected==null){heading("SOUND CHECK");note("Play the tone now to hear where Android is sending audio. Pick an earbud or speaker from a scanner for the device-specific path.");playToneButton();soundCard();}
        addButton("INSPECT SELECTED DEVICE",()->showPage("Device Inspector"));
        recentSection();
        note("Safety: passive discovery and user-authorized GATT inspection only. No jamming, bypass, spoofing, or credential attacks.");
    }
    /** A dashboard tile: the count large, the label small, the whole tile tappable. */
    private LinearLayout statTile(String value,String label,Runnable tap){LinearLayout t=new LinearLayout(this);t.setOrientation(LinearLayout.VERTICAL);t.setPadding(dp(16),dp(16),dp(16),dp(16));t.setBackground(Ui.cardTappable(this));t.setClickable(true);t.setOnClickListener(v->tap.run());t.addView(Ui.label(this,value,Ui.ACCENT,30,.0f,true));t.addView(Ui.label(this,label,Ui.MUTED,10,.12f,true));return t;}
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
    private String permissionRationaleText(){return Build.VERSION.SDK_INT>=31?"Android needs the Nearby devices permissions (BLUETOOTH_SCAN and BLUETOOTH_CONNECT) before this app can scan for real BLE and Classic devices, show their names and addresses, or connect to a device you select.":"Android 6–11 returns BLE and Classic scan results only to apps with foreground location access, so ACCESS_FINE_LOCATION is required for scanning on this device. This app never requests location on Android 12 or newer.";}
    private void showPermissionBlocked(){log("Bluetooth permission is blocked; waiting for the user to allow it in Android settings.");new AlertDialog.Builder(this).setTitle("Bluetooth permission blocked").setMessage(permissionRationaleText()+"\n\nAndroid will not show the permission prompt again until you allow it in Settings. Open this app's settings, choose Permissions, and allow the Bluetooth permission.").setNegativeButton("Not now",null).setPositiveButton("Open app settings",(d,w)->openAppSettings()).show();}
    private void openAppSettings(){try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}catch(Exception e){toast("Android settings could not be opened.");log("Could not open app settings: "+e.getMessage());}}
    private String permissionName(String p){if(Manifest.permission.BLUETOOTH_SCAN.equals(p))return "BLUETOOTH_SCAN";if(Manifest.permission.BLUETOOTH_CONNECT.equals(p))return "BLUETOOTH_CONNECT";if(Manifest.permission.ACCESS_FINE_LOCATION.equals(p))return "ACCESS_FINE_LOCATION";return "ACCESS_COARSE_LOCATION";}
    private String permissionScope(String p){if(Manifest.permission.BLUETOOTH_SCAN.equals(p))return "Nearby devices · scan";if(Manifest.permission.BLUETOOTH_CONNECT.equals(p))return "Nearby devices · connect";return "Location · Android 6–11";}
    private String permissionState(String p){if(has(p))return "granted";if(deniedPermanently(p))return "blocked in settings";return "not granted";}
    /** One row per permission with a coloured state, so a blocked grant is visible at a glance. */
    private void permissionCard(){
        LinearLayout c=cardShell();
        c.addView(Ui.label(this,"PERMISSION STATUS",Ui.TEXT,12,.09f,true));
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
    private void bleScreen(){heading(getString(R.string.heading_scanner));note("Live LE advertisements from BluetoothLeScanner, strongest first. Names and service UUIDs may be absent from an advertisement; Android may mask addresses on some versions. Long-press a card to copy or pin it.");
        addEmphasisButton(scanning?"STOP SCAN":"START / RESTART SCAN",()->{if(scanning)stopBle();else startBle();showPage("BLE Scanner");});
        addButton("CLEAR SESSION RESULTS",()->{bleDevices.clear();showPage("BLE Scanner");});
        EditText search=edit("Search name or address…");
        search.setText(bleQuery);
        search.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence text,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence text,int start,int before,int count){bleQuery=text==null?"":text.toString();renderBleList();}
            @Override public void afterTextChanged(Editable text){}
        });
        body.addView(search);
        LinearLayout sorts=new LinearLayout(this); sorts.setOrientation(LinearLayout.HORIZONTAL);
        String[] sortLabels={"SIGNAL","NAME","SEEN"};
        ScanFilter.Sort[] sortValues={ScanFilter.Sort.SIGNAL,ScanFilter.Sort.NAME,ScanFilter.Sort.SEEN};
        for(int i=0;i<sortValues.length;i++){
            final ScanFilter.Sort chosen=sortValues[i];
            Button sort=button(sortLabels[i]+(bleSort==chosen?" ✓":""));
            sort.setTextSize(10.5f);
            sort.setOnClickListener(v->{bleSort=chosen;showPage("BLE Scanner");});
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(44),1);
            lp.setMargins(dp(2),dp(3),dp(2),dp(3)); sorts.addView(sort,lp);
        }
        body.addView(sorts);
        addButton("HIDE UNNAMED: "+(hideUnnamed?"ON":"OFF"),()->{hideUnnamed=!hideUnnamed;showPage("BLE Scanner");});
        bleCount=noteInto(body,""); bleListHost=new LinearLayout(this); bleListHost.setOrientation(LinearLayout.VERTICAL); body.addView(bleListHost);
        renderBleList();
    }
    private String sortLabel(){
        if(bleSort==ScanFilter.Sort.NAME)return "name order";
        if(bleSort==ScanFilter.Sort.SEEN)return "newest first";
        return "strongest first";
    }
    private void renderBleList(){if(bleListHost==null)return;bleListHost.removeAllViews();int total=bleDevices.size();List<DeviceRow> rows=new ArrayList<>();for(DeviceRow d:bleDevices.values())if(ScanFilter.matches(d.name,d.address,bleQuery,hideUnnamed))rows.add(d);java.util.Collections.sort(rows,(a,b)->ScanFilter.compare(pinned.contains(a.address),a.rssi,a.seen,a.name,pinned.contains(b.address),b.rssi,b.seen,b.name,bleSort));if(bleCount!=null)bleCount.setText(total==0?"":(rows.size()==total?total+" observed · "+sortLabel()+" · long-press to pin":rows.size()+" of "+total+" shown · "+sortLabel()));if(rows.isEmpty()){emptyCardInto(bleListHost,total==0?"NOTHING OBSERVED YET":"NO MATCH",total==0?"Start a scan and keep this screen open. A device that is not advertising cannot appear, and Android may hide names or addresses. Results arrive as they are broadcast.":"Change the search or filters; "+total+" device(s) are in this session.");return;}for(DeviceRow d:rows)deviceCardInto(bleListHost,d,false,true);}
    private void requestRefresh(){if(refreshPending)return;refreshPending=true;handler.postDelayed(refreshRunnable,250);}
    private void startBle(){if(!ready())return;try{if(bleScanner==null)bleScanner=adapter.getBluetoothLeScanner();if(bleScanner==null){toast("BLE scanner unavailable.");return;} bleScanner.startScan(bleCallback);scanning=true;log("BLE scan started.");showPage(page);}catch(SecurityException e){requestBtPermissions();log("BLE scan permission denied.");}catch(Exception e){toast("Scan could not start: "+e.getMessage());log("BLE scan error: "+e.getMessage());}}
    private void stopBle(){boolean was=scanning;try{if(bleScanner!=null&&scanning)bleScanner.stopScan(bleCallback);}catch(SecurityException ignored){}scanning=false;if(was)log("BLE scan stopped.");}
    private final ScanCallback bleCallback=new ScanCallback(){
        @Override public void onScanResult(int callbackType,ScanResult result){runOnUiThread(()->acceptBle(result));}
        @Override public void onBatchScanResults(List<ScanResult> results){runOnUiThread(()->{for(ScanResult r:results)acceptBle(r);});}
        @Override public void onScanFailed(int errorCode){runOnUiThread(()->{scanning=false;ScanError.Explanation explained=ScanError.explain(errorCode);toast(explained.message);log("BLE scan failed with code "+errorCode+(explained.throttled?" (Android scan throttle)":"")+": "+explained.message);showPage(page);});}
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
        LinearLayout c=cardView(row.name,"PAIRED · "+BondState.label(row.bond)+" · "+row.address,()->select(row));
        addToneAction(c,row);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.setMargins(0,dp(5),0,dp(5)); body.addView(c,lp);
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
    /** One result card; {@code toneAction} adds the audio test right where an earbud was found. */
    private void deviceCardInto(LinearLayout host,DeviceRow d,boolean classic,boolean toneAction){
        LinearLayout c=cardShell(); final String details=deviceDetails(d,classic);
        c.setOnLongClickListener(v->{new AlertDialog.Builder(this).setTitle(d.name).setItems(new String[]{"Copy details",pinned.contains(d.address)?"Unpin device":"Pin device"},(dialog,which)->{if(which==0)copyToClipboard(d.name+"\n"+details);else{togglePin(d.address);toast(pinned.contains(d.address)?"Pinned to the top.":"Unpinned.");showPage(page);}}).show();return true;});
        LinearLayout head=new LinearLayout(this); head.setOrientation(LinearLayout.HORIZONTAL); head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.label(this,(pinned.contains(d.address)?"★ ":"")+d.name,Ui.TEXT,13,.02f,true),new LinearLayout.LayoutParams(0,-2,1));
        int tone=d.rssi==0?Ui.MUTED:d.rssi>=-60?Ui.OK:d.rssi>=-80?Ui.ACCENT:Ui.MAGENTA;
        TextView signal=Ui.label(this,d.rssi==0?"NOT MEASURED":signalLabel(d.rssi)+" · "+d.rssi+" dBm",tone,10.5f,.08f,true);
        signal.setSingleLine(true); signal.setPadding(dp(9),dp(4),dp(9),dp(4)); signal.setBackground(Ui.chip(tone,dp(10))); head.addView(signal);
        c.addView(head);
        TextView address=Ui.label(this,d.address,MUTED,12.5f,0f,false); address.setTypeface(Ui.MONO); address.setPadding(0,dp(8),0,0); c.addView(address);
        LinearLayout meta=new LinearLayout(this); meta.setOrientation(LinearLayout.HORIZONTAL); meta.setGravity(Gravity.CENTER_VERTICAL); meta.setPadding(0,dp(10),0,0);
        int bondTone=BondState.isBonded(d.bond)?Ui.OK:Ui.MUTED;
        TextView bond=Ui.label(this,BondState.label(d.bond),bondTone,10.5f,.08f,true); bond.setSingleLine(true); bond.setPadding(dp(8),dp(4),dp(8),dp(4)); bond.setBackground(Ui.chip(bondTone,dp(10))); meta.addView(bond);
        TextView seen=Ui.label(this,(classic?d.source+" · ":"")+"seen "+new SimpleDateFormat("HH:mm:ss",Locale.US).format(new Date(d.seen)),Ui.MUTED,10.5f,0f,false);
        LinearLayout.LayoutParams slp=new LinearLayout.LayoutParams(0,-2,1); slp.setMargins(dp(10),0,0,0); meta.addView(seen,slp);
        c.addView(meta);
        if(!d.services.isEmpty()){TextView services=Ui.label(this,d.services,MUTED,11,.0f,false); services.setTypeface(Ui.MONO); services.setPadding(0,dp(9),0,0); services.setLineSpacing(dp(2),1f); c.addView(services);}
        if(!d.adv.isEmpty()){TextView adv=Ui.label(this,d.adv,Ui.MUTED,11,.0f,false); adv.setTypeface(Ui.MONO); adv.setPadding(0,dp(8),0,0); adv.setLineSpacing(dp(3),1f); c.addView(adv);}
        if(toneAction)addToneAction(c,d);
        c.setClickable(true); c.setBackground(Ui.cardTappable(this)); c.setContentDescription(getString(R.string.cd_device,d.name,d.address,d.rssi==0?"not measured":d.rssi+" dBm"));c.setOnClickListener(v->select(d));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.setMargins(0,dp(5),0,dp(5)); host.addView(c,lp);
    }
    /** The same information as plain text, for the clipboard and for TalkBack. */
    private String deviceDetails(DeviceRow d,boolean classic){return (d.rssi==0?"signal not reported":signalLabel(d.rssi)+" · "+d.rssi+" dBm")+"\n"+d.address+"\nBond: "+BondState.label(d.bond)+"\nServices: "+(d.services.isEmpty()?"not present in advertisement":d.services)+(d.adv.isEmpty()?"":"\nAdv: "+d.adv.replace("\n","\nAdv: "))+"\nLast seen: "+new SimpleDateFormat("HH:mm:ss",Locale.US).format(new Date(d.seen))+(classic?"\n"+d.source:"");}
    private String signalLabel(int r){return r>=-60?"STRONG":r>=-80?"MODERATE":"WEAK";}
    private void classicScreen(){heading(getString(R.string.heading_classic));note("Android adapter discovery (not BLE advertisements). Bonded devices are listed separately from newly discovered devices. Classic discovery can take up to about 12 seconds.");
        addEmphasisButton(classicDiscovering?"STOP DISCOVERY":"START CLASSIC DISCOVERY",()->{if(classicDiscovering){stopClassic();showPage("Classic Scanner");}else startClassic();});
        if(adapter==null){emptyCardInto(body,"NO BLUETOOTH ADAPTER","This phone reports no Bluetooth adapter, so Classic discovery cannot run here.");return;} if(!hasScanPermissions()){emptyCardInto(body,"PERMISSION NEEDED","Android returns Classic discovery results only to an app with Nearby devices access. Allow it, then start discovery.");addButton("REQUEST BLUETOOTH PERMISSIONS",this::requestBtPermissions);return;}
        try{heading("PAIRED DEVICES");for(BluetoothDevice d:adapter.getBondedDevices()){String nm=d.getName();DeviceRow row=new DeviceRow(d,nm==null?"(unnamed paired device)":nm,0,"PAIRED",deviceUuids(d));pairedCard(row);}}catch(SecurityException e){requestBtPermissions();}
        heading("NEWLY DISCOVERED");if(classicDevices.isEmpty())note("No new classic devices discovered in this session.");for(DeviceRow d:new ArrayList<>(classicDevices.values()))deviceCard(d,true);
    }
    private final BroadcastReceiver classicReceiver=new BroadcastReceiver(){@Override public void onReceive(Context context,Intent intent){String action=intent.getAction();if(BluetoothDevice.ACTION_FOUND.equals(action)){BluetoothDevice d=intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);if(d==null)return;try{String name=intent.getStringExtra(BluetoothDevice.EXTRA_NAME);if(name==null)name=d.getName();int r=Rssi.of(intent.getShortExtra(BluetoothDevice.EXTRA_RSSI,Short.MIN_VALUE));DeviceRow row=classicDevices.get(d.getAddress());if(row==null){row=new DeviceRow(d,name==null?"(unnamed device)":name,r,"NEWLY DISCOVERED","");classicDevices.put(row.address,row);log("Classic device observed: "+row.name+" · "+row.address);rememberDevice(row);}else{row.rssi=r;row.seen=System.currentTimeMillis();}requestRefresh();}catch(SecurityException e){requestBtPermissions();}}else if(BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(action)){boolean was=classicDiscovering;classicDiscovering=false;if(was){log("Classic discovery finished.");toast("Classic discovery finished.");if("Classic Scanner".equals(page))showPage(page);}}}};
    private void startClassic(){if(!ready())return;try{ensureBondReceiver();if(!classicReceiverRegistered){IntentFilter f=new IntentFilter();f.addAction(BluetoothDevice.ACTION_FOUND);f.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);if(Build.VERSION.SDK_INT>=33)registerReceiver(classicReceiver,f,Context.RECEIVER_EXPORTED);else registerReceiver(classicReceiver,f);classicReceiverRegistered=true;}if(adapter.isDiscovering())adapter.cancelDiscovery();boolean started=adapter.startDiscovery();classicDiscovering=started;log(started?"Classic discovery started.":"Classic discovery did not start.");toast(started?"Classic discovery started.":"Discovery did not start.");showPage("Classic Scanner");}catch(SecurityException e){requestBtPermissions();}catch(Exception e){toast("Classic discovery error: "+e.getMessage());}}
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
        if("Device Inspector".equals(page)||"BLE Scanner".equals(page)||"Classic Scanner".equals(page))showPage(page);
    }
    /** Asks the system to bond the selected device; the bond receiver reopens the link when it completes. */
    private void bondSelected(){if(selected==null)return;if(!ready())return;try{ensureBondReceiver();boolean started=selected.device.createBond();if(started)bondRetry.request(selected.address);else bondRetry.clear();log(started?"Bonding requested for "+selected.address+".":"Bond request refused for "+selected.address+".");toast(started?"Bonding… confirm the pairing prompt.":"Bond request was refused.");showPage("Device Inspector");}catch(SecurityException e){requestBtPermissions();}}
    private void stopClassic(){boolean discovering=false;try{if(adapter!=null&&has(Manifest.permission.BLUETOOTH_CONNECT)){discovering=adapter.isDiscovering();if(discovering)adapter.cancelDiscovery();}}catch(SecurityException ignored){}classicDiscovering=false;if(discovering)toast("Discovery cancelled.");}
    private void inspector(){heading(getString(R.string.heading_inspector));if(selected==null){note("Select an observed or paired device from a scanner first. The app never connects automatically.");card("HOW TO START","1 · Scan for BLE or Classic devices.\n2 · Tap a result to select it.\n3 · Play the test tone if it is an earbud or speaker.",null);addEmphasisButton("GO TO BLE SCANNER",()->showPage("BLE Scanner"));addButton("GO TO CLASSIC SCANNER",()->showPage("Classic Scanner"));return;}
        deviceCardInto(body,selected,!"BLE".equals(selected.source),false);
        int linkTone=linkUp()?Ui.OK:gatt!=null?Ui.ACCENT:Ui.MUTED;
        TextView conn=Ui.label(this,session.status().toUpperCase(Locale.US),linkTone,10,.08f,true);conn.setSingleLine(true);conn.setPadding(dp(12),dp(7),dp(12),dp(7));conn.setBackground(Ui.chip(linkTone,dp(20)));
        LinearLayout.LayoutParams connLp=new LinearLayout.LayoutParams(-2,-2);connLp.setMargins(0,dp(8),0,dp(8));body.addView(conn,connLp);
        if(gatt!=null)addButton("REFRESH GATT CACHE",()->refreshGattCache("requested by the user",false));
        if(gatt!=null){card("LINK QUALITY",linkQuality.describe(),null);addButton(getString(R.string.action_sample_rssi),this::sampleRssi);}
        if(gatt!=null)note("ATT MTU: "+session.mtu()+" bytes · "+session.payloadLimit()+" payload bytes per operation. GATT operations run one at a time with a "+(GATT_TIMEOUT_MS/1000)+" s timeout; a connection attempt that never answers is abandoned after "+(CONNECT_TIMEOUT_MS/1000)+" s and retried up to "+GattSession.MAX_RECONNECT_ATTEMPTS+" times.");
        playToneButton(true);
        soundCard();
        if(!BondState.isBonded(selected.bond))addButton("BOND DEVICE",this::bondSelected);
        if("BLE".equals(selected.source))addButton("HACK DEVICE",this::hackSelected);
        if(!hackReport.isEmpty()){card("HACK RESULTS",hackReport.summary(),null);note("A HACK run maps services and reads values only; it does not route audio. For sound, use PLAY TEST TONE.");}
        addButton("BUILD DEVICE PANEL",()->showPage("Device Panel"));
        if("BLE".equals(selected.source))addButton(gatt==null?"CONNECT AND DISCOVER GATT":"DISCONNECT",()->{if(gatt==null)connectSelected();else disconnectGatt();});
        if(gatt!=null)addButton("READ DEVICE INFO",this::deviceInfo);
        DeviceRow infoTarget=gatt!=null&&connectTarget!=null?connectTarget:selected;
        if(!infoValues.isEmpty())card("DEVICE FINGERPRINT",DeviceInfo.card(infoTarget.name,infoTarget.address,infoValues),null);else note("This selection came from Classic discovery or the bonded-device list. GATT connection is offered only for devices observed in the BLE scanner.");
        if(gatt!=null&&connectTarget!=null&&selected!=null&&!selected.address.equals(connectTarget.address))note("GATT is connected to "+connectTarget.name+" · "+connectTarget.address+"; the services below belong to that device, not to the new selection.");
        if(gatt!=null&&gatt.getServices()!=null){for(BluetoothGattService s:gatt.getServices()){heading(GattNames.serviceHeading(s.getUuid().toString()));for(BluetoothGattCharacteristic c:s.getCharacteristics())characteristicCard(s,c);}}
        notificationSection();
        if(gatt==null)note("GATT services appear only after a user-initiated connection to a connectable BLE peripheral. Classic profiles are not GATT.");
    }
    /** True when the selected device's class or advertised profile says it can make sound. */
    private boolean audioLike(DeviceRow d){return d!=null&&AudioTarget.looksLikeAudio(majorOf(d),classOf(d),d.services);}
    private int majorOf(DeviceRow d){try{BluetoothClass c=d.device.getBluetoothClass();return c==null?0:c.getMajorDeviceClass();}catch(SecurityException e){return 0;}}
    private int classOf(DeviceRow d){try{BluetoothClass c=d.device.getBluetoothClass();return c==null?0:c.getDeviceClass();}catch(SecurityException e){return 0;}}
    private String audioLabel(DeviceRow d){return AudioTarget.label(majorOf(d),classOf(d));}
    private void playToneButton(){playToneButton(false);}
    private void playToneButton(boolean emphasize){
        String label=audioLike(selected)?"PLAY TEST TONE · "+audioLabel(selected).toUpperCase(Locale.US):"PLAY TEST TONE";
        if(emphasize)addEmphasisButton(label,this::playTone);else addButton(label,this::playTone);
        note(selected==null?"Plays through the route Android is using right now, then reports the output it actually reached. GATT carries no audio, so a link alone never makes sound.":"Tries this device's A2DP media route first, then its call-audio (SCO) route, and reports which one Android actually routed to. GATT carries no audio, so Android must already have the device as a Bluetooth audio route.");
    }
    /** Plays the jingle and reports which media route Android actually used. */
    /** The audio routes Android offers right now, with the fix when there are none. */
    private void soundCard(){
        LinearLayout c=cardShell();
        c.addView(Ui.label(this,"AUDIO ROUTES",Ui.TEXT,12,.09f,true));
        soundDetails=Ui.label(this,"",MUTED,12.5f,0f,false);
        soundDetails.setText(AudioRoute.summary(audioOut.outputs()));
        soundDetails.setLineSpacing(dp(3),1f); soundDetails.setPadding(0,dp(7),0,0);
        c.addView(soundDetails);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.setMargins(0,dp(5),0,dp(5)); body.addView(c,lp);
    }
    private void refreshSoundCard(){if(soundDetails!=null)soundDetails.setText(AudioRoute.summary(audioOut.outputs()));}
    private void playTone(){playTone(selected);}
    /** The same tone path for the selected device and for an audio-class card in a scan list. */
    private void playTone(DeviceRow row){BluetoothDevice device=row==null?null:row.device;toast("Test tone…");audioOut.play(device,route->runOnUiThread(()->{lastToneRoute=route;log("Test tone → "+route+".");toast("Test tone → "+route);refreshSoundCard();}));}
    private void connectSelected(){if(selected==null)return;if(!ready())return;try{if(adapter.isDiscovering())adapter.cancelDiscovery();ensureBondReceiver();cacheRefreshes=0;connectTarget=selected;linkQuality.clear();log("User initiated GATT connection to "+connectTarget.address);session.connect();showPage("Device Inspector");}catch(SecurityException e){requestBtPermissions();}}
    private void select(DeviceRow d){if(session.isRetrying()&&(connectTarget==null||!connectTarget.address.equals(d.address)))session.stopRetrying("device selection changed");if(selected!=null&&!selected.address.equals(d.address)){hackReport.clear();panelLastValues.clear();descriptorReadings.clear();infoValues.clear();infoReads=0;infoReadTarget=0;infoRunActive=false;hackArmed=false;hackRunActive=false;}selected=d;showPage("Device Inspector");}
    private void startConnection(){if(connectTarget==null){session.connectionAttemptFailed();return;}try{gatt=connectTarget.device.connectGatt(this,false,gattCallback, BluetoothDevice.TRANSPORT_LE);transport.setGatt(gatt);if(gatt==null){toast("Connect request was refused.");session.connectionAttemptFailed();}}catch(SecurityException e){requestBtPermissions();session.connectionAttemptFailed();}catch(Exception e){toast("Connect failed: "+e.getMessage());session.connectionAttemptFailed();}}
    private final BluetoothGattCallback gattCallback=new BluetoothGattCallback(){
        @Override public void onConnectionStateChange(BluetoothGatt g,int statusCode,int newState){runOnUiThread(()->{if(g==ignoredGatt){log("Ignored the close of the link replaced for a cache refresh.");return;}boolean up=statusCode==BluetoothGatt.GATT_SUCCESS&&newState==BluetoothProfile.STATE_CONNECTED;if(!up){closeGatt(g);hackArmed=false;hackRunActive=false;log("GATT connection failure: "+GattFailures.explain(statusCode));}session.connectionStateChanged(statusCode,up);});}
        @Override public void onServicesDiscovered(BluetoothGatt g,int statusCode){runOnUiThread(()->{int services=g.getServices()==null?0:g.getServices().size();session.servicesDiscovered(statusCode);if(GattCache.looksStale(statusCode==BluetoothGatt.GATT_SUCCESS,services))refreshGattCache("discovery reported success but no services",true);else if(statusCode==BluetoothGatt.GATT_SUCCESS){rearmSubscriptions();if(hackArmed)hackReadAll();}});}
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
    private void characteristicCard(BluetoothGattService s,BluetoothGattCharacteristic c){String name=GattNames.characteristicName(c.getUuid().toString());card(name!=null?name:"CHARACTERISTIC",(name!=null?GattNames.shortForm(c.getUuid().toString())+" · ":"")+c.getUuid()+"\n"+properties(c)+"\nDescriptors: "+c.getDescriptors().size(),null);int p=c.getProperties();if((p&BluetoothGattCharacteristic.PROPERTY_READ)!=0)addButton("READ "+titleOf(c),()->readChar(c));if((p&(BluetoothGattCharacteristic.PROPERTY_WRITE|BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE))!=0)addButton("WRITE VALUE… "+titleOf(c),()->promptWrite(c));if((p&(BluetoothGattCharacteristic.PROPERTY_NOTIFY|BluetoothGattCharacteristic.PROPERTY_INDICATE))!=0)addButton(toggleLabel(c),()->toggleNotify(c));for(BluetoothGattDescriptor d:c.getDescriptors()){String descriptorLabel=GattNames.descriptorLabel(d.getUuid().toString());String read=descriptorReadings.get(c.getUuid().toString()+"|"+d.getUuid().toString());note("Descriptor: "+descriptorLabel+(read==null?"":"\n"+read));addButton("READ DESCRIPTOR "+GattNames.shortForm(d.getUuid().toString()),()->session.readDescriptor(c.getUuid().toString(),d.getUuid().toString()));}}
    private String shortUuid(UUID u){return GattNames.shortForm(u.toString());}
    /** The standard characteristic name when there is one, otherwise its short hex. */
    private String titleOf(BluetoothGattCharacteristic c){String name=GattNames.characteristicName(c.getUuid().toString());return name!=null?name:GattNames.shortForm(c.getUuid().toString());}
    private void readChar(BluetoothGattCharacteristic c){session.readCharacteristic(c.getUuid().toString());}
    private void promptWrite(BluetoothGattCharacteristic c){EditText input=new EditText(this);input.setHint("Hex bytes, e.g. 01 00   (or UTF-8:hello)");new AlertDialog.Builder(this).setTitle("Configure characteristic value").setMessage(describe(c)+"\nProperties: "+properties(c)).setView(input).setNegativeButton("Cancel",null).setPositiveButton("Review write",(d,w)->{byte[] val=parseValue(input.getText().toString());if(val==null){toast("Enter valid hex bytes or UTF-8:text");return;}new AlertDialog.Builder(this).setTitle("Confirm hardware write").setMessage("Send "+hex(val)+" to "+describe(c)+"? Only proceed for hardware you own or are authorized to test.").setNegativeButton("Cancel",null).setPositiveButton("Send",(x,y)->writeValue(c,val)).show();}).show();}
    /** The name when the characteristic has one, with its short and full UUID beside it for the dialog. */
    private String describe(BluetoothGattCharacteristic c){String name=GattNames.characteristicName(c.getUuid().toString());return name!=null?name+" · "+GattNames.shortForm(c.getUuid().toString())+"\n"+c.getUuid():c.getUuid().toString();}
    private byte[] parseValue(String raw){String s=raw.trim();if(s.startsWith("UTF-8:"))return s.substring(6).getBytes(java.nio.charset.StandardCharsets.UTF_8);s=s.replace("0x","").replace(","," ").trim();if(s.isEmpty())return null;String[] a=s.split("\\s+");byte[] b=new byte[a.length];try{for(int i=0;i<a.length;i++){if(a[i].length()>2)return null;b[i]=(byte)Integer.parseInt(a[i],16);}return b;}catch(Exception e){return null;}}
    private void writeValue(BluetoothGattCharacteristic c,byte[] val){int p=c.getProperties();boolean withoutResponse=(p&BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)!=0&&(p&BluetoothGattCharacteristic.PROPERTY_WRITE)==0;if(session.writeCharacteristic(c.getUuid().toString(),val,withoutResponse))log("GATT write sent to "+titleOf(c)+": "+hex(val));}
    private String toggleLabel(BluetoothGattCharacteristic c){return (session.isSubscribed(c.getUuid().toString())?"DISABLE":"ENABLE")+" NOTIFICATIONS "+titleOf(c);}
    private void toggleNotify(BluetoothGattCharacteristic c){String uuid=c.getUuid().toString();if(session.isSubscribed(uuid)){session.unsubscribe(uuid);return;}session.subscribe(uuid,(c.getProperties()&BluetoothGattCharacteristic.PROPERTY_NOTIFY)==0);}
    private void notificationSection(){heading("NOTIFICATIONS");notificationSummary=noteInto(body,"");notificationStatsLine=noteInto(body,"");notificationTrend=noteInto(body,"");notificationTrend.setTypeface(Ui.MONO);latestCard();addButton("REFRESH NOTIFICATIONS",this::renderNotificationList);addButton(getString(R.string.action_stream),this::exportStream);updateTrend();notificationList=new LinearLayout(this);notificationList.setOrientation(LinearLayout.VERTICAL);body.addView(notificationList);renderNotificationList();}
    /** Re-snapshots the history and count in place, so values received while this page was open appear without leaving it. */
    private void renderNotificationList(){int count=notifications.size();notificationSummary.setText(count==0?getString(R.string.notification_empty):getResources().getQuantityString(R.plurals.notification_summary,count,count,NOTIFICATION_ROWS_SHOWN,NotificationLog.MAX_ENTRIES));notificationList.removeAllViews();List<NotificationLog.Entry> list=notifications.entries();if(notificationStatsLine!=null)notificationStatsLine.setText(NotificationStats.of(list).describe());for(int i=list.size()-1;i>=0&&i>=list.size()-NOTIFICATION_ROWS_SHOWN;i--){NotificationLog.Entry e=list.get(i);cardInto(notificationList,NotificationText.heading(e),NotificationText.details(e),null);}updateTrend();}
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
        note("Generated from the connected device's own characteristics by local rules, not a trained model. Every button maps to one GATT operation the device reports, and a write still asks for confirmation.");
        if(selected==null){note("Select a device in a scanner first; the panel is built from its services.");addButton("GO TO BLE SCANNER",()->showPage("BLE Scanner"));return;}
        // With a link open the controls come from that link, so the header must name its device.
        DeviceRow shown=gatt!=null&&connectTarget!=null?connectTarget:selected;
        card(shown.name,"PANEL FOR · "+shown.address+"\nBond: "+BondState.label(shown.bond)+"\nLink: "+session.status(),null);
        if(gatt==null){addEmphasisButton("CONNECT AND DISCOVER GATT",this::connectSelected);playToneButton();}
        else{addButton("DISCONNECT",this::disconnectGatt);playToneButton(true);}
        if(gatt!=null)addButton("READ DEVICE INFO",this::deviceInfo);
        if(!infoValues.isEmpty())card("DEVICE FINGERPRINT",DeviceInfo.card(shown.name,shown.address,infoValues),null);
        if(gatt==null){note("Controls appear once the device's services are discovered.");return;}
        if(gatt.getServices()==null||gatt.getServices().isEmpty()){note("No services reported yet. If this stays empty, use REFRESH GATT CACHE in the Inspector.");return;}
        for(BluetoothGattService s:gatt.getServices()){
            List<DevicePanel.Control> controls=new ArrayList<>();
            for(BluetoothGattCharacteristic c:s.getCharacteristics())controls.add(DevicePanel.control(c.getUuid().toString(),c.getProperties()));
            if(DevicePanel.actionable(controls).isEmpty())continue;
            heading(GattNames.serviceHeading(s.getUuid().toString()));
            for(BluetoothGattCharacteristic c:s.getCharacteristics()){
                DevicePanel.Control control=DevicePanel.control(c.getUuid().toString(),c.getProperties());
                if(control.actionable())panelControl(c,control);
            }
        }
    }
    private void panelControl(BluetoothGattCharacteristic c,DevicePanel.Control control){
        LinearLayout shell=cardShell();
        shell.addView(text(control.title(),15,0xffe8f7fb,true));
        TextView detail=text((control.standard()?control.label()+" · ":"")+control.subtitle()+"\n"+c.getUuid().toString(),12,MUTED,false);
        detail.setPadding(0,dp(4),0,0);shell.addView(detail);
        String lastValue=panelLastValues.get(control.characteristicUuid);
        TextView value=text(lastValue!=null?lastValue:getString(R.string.panel_value_pending),13,CYAN,false);value.setPadding(0,dp(6),0,0);shell.addView(value);
        panelValues.put(control.characteristicUuid,value);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(5),0,dp(5));body.addView(shell,lp);
        if(control.canRead())addButton("READ "+control.title(),()->readChar(c));
        if(control.canWrite())addButton("WRITE "+control.title()+"…",()->promptWrite(c));
        if(control.canSubscribe())addButton(DevicePanel.toggleLabel(control,session.isSubscribed(control.characteristicUuid)),()->toggleNotify(c));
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
    private void controller(){heading(getString(R.string.heading_esp32));note("Connect to your own ESP32 using Device Inspector first. No UUIDs, payloads, or commands are assumed. Configure values only from your device's documentation.");if(selected!=null)card("CURRENT SELECTION",selected.name+" · "+selected.address+"\n"+session.status(),null);else note("No device selected.");
        addEmphasisButton("CHOOSE / INSPECT ESP32",()->showPage("BLE Scanner"));
        note("When connected, writable characteristics are listed with their actual observed UUIDs and properties in Device Inspector. Choose WRITE VALUE, enter bytes or UTF-8 text, review, then explicitly confirm before the write is sent.");if(gatt==null)emptyCardInto(body,"NO LINK YET","Start a BLE scan, select your ESP32, connect, then come back here to write a documented characteristic.");
        if(gatt!=null&&gatt.getServices()!=null){heading("DOCUMENTED CHARACTERISTIC SHORTCUT");EditText su=edit("Service UUID (from device documentation)");EditText cu=edit("Writable characteristic UUID");EditText val=edit("Value: hex bytes or UTF-8:text");body.addView(su);body.addView(cu);body.addView(val);addButton("VALIDATE AND REVIEW CUSTOM WRITE",()->customWrite(su.getText().toString(),cu.getText().toString(),val.getText().toString()));}}
    private EditText edit(String hint){EditText e=new EditText(this);e.setSingleLine(true);e.setHint(hint);e.setHintTextColor(Ui.MUTED);e.setTextColor(Ui.TEXT);e.setTextSize(13);e.setInputType(InputType.TYPE_CLASS_TEXT);e.setBackground(Ui.rounded(Ui.SURFACE,dp(12),Math.max(1,dp(1)),Ui.STROKE));e.setPadding(dp(14),dp(12),dp(14),dp(12));return e;}
    private void customWrite(String su,String cu,String value){if(gatt==null){toast("Connect first.");return;}try{UUID sid=UUID.fromString(su.trim()),cid=UUID.fromString(cu.trim());BluetoothGattService s=gatt.getService(sid);BluetoothGattCharacteristic c=s==null?null:s.getCharacteristic(cid);if(c==null){toast("UUID not found among observed GATT services.");return;}if((c.getProperties()&(BluetoothGattCharacteristic.PROPERTY_WRITE|BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE))==0){toast("That observed characteristic is not writable.");return;}byte[] b=parseValue(value);if(b==null){toast("Value format invalid.");return;}new AlertDialog.Builder(this).setTitle("Confirm ESP32 command").setMessage("Service: "+sid+"\nCharacteristic: "+cid+"\nBytes: "+hex(b)+"\n\nSend to your authorized hardware?").setNegativeButton("Cancel",null).setPositiveButton("Send",(d,w)->writeValue(c,b)).show();}catch(Exception e){toast("Enter valid documented UUIDs and a value.");}}
    private void assistant(){heading(getString(R.string.heading_assistant));note("Offline, rule-based explanations; no cloud, account, or API key. Responses separate observed data from general interpretation. This is not a machine-learning model.");EditText q=edit("Ask about device, UUID, ESP32, or Bluetooth security…");q.setSingleLine(false);q.setMinLines(2);body.addView(q);addButton("ANALYZE LOCALLY",()->answer(q.getText().toString()));
        heading("OFFLINE SIGNAL REFERENCE");
        note("Search the curated Bluetooth SIG tables by name or short UUID. The same names the app uses for services, characteristics and descriptors; nothing is sent anywhere.");
        EditText ref=edit("Battery, heart rate, 2a19, 2902…"); body.addView(ref);
        addButton(getString(R.string.action_reference),()->showReference(ref.getText().toString()));if(selected!=null){heading("TARGET BRIEF");note(TargetBrief.acquired(selected.name,selected.address,selected.source,selected.rssi));if("BLE".equals(selected.source))addButton("HACK DEVICE",this::hackSelected);playToneButton(true);soundCard();if(!hackReport.isEmpty()){card("HACK RESULTS",hackReport.summary(),null);note("A HACK run maps services and reads values only; it does not route audio. For sound, use PLAY TEST TONE.");}addButton("BUILD DEVICE PANEL",()->showPage("Device Panel"));addButton("EXPLAIN SELECTED DEVICE",()->{q.setText(R.string.assistant_selected_query);answer(q.getText().toString());});} }
    private void showReference(String query){
        List<GattNames.Entry> results=GattNames.search(query,12);
        StringBuilder out=new StringBuilder();
        if(results.isEmpty())out.append("No curated entry matches \"").append(query==null?"":query.trim()).append("\".\n\nVendor UUIDs keep their hex; consult the manufacturer's documentation for those.");
        else for(GattNames.Entry entry:results)out.append(entry.describe()).append('\n');
        log("SIG reference search: "+results.size()+" match(es).");
        new AlertDialog.Builder(this).setTitle("Bluetooth SIG reference").setMessage(out.toString())
                .setNegativeButton("Close",null)
                .setPositiveButton("Copy",(d,w)->copyToClipboard(out.toString())).show();
    }
    private void answer(String query){StringBuilder out=new StringBuilder();out.append("OBSERVED FACTS\n");if(selected==null)out.append("No device is selected. No device-specific facts are available.\n");else{out.append("Selected: ").append(selected.name).append(" (source ").append(selected.source).append("). Address: ").append(selected.address).append(". RSSI: ").append(selected.rssi==0?"not reported":selected.rssi+" dBm").append(". Advertised services: ").append(selected.services.isEmpty()?"none reported":selected.services).append(".\n");if(gatt!=null&&gatt.getServices()!=null){out.append("GATT services discovered: ").append(gatt.getServices().size()).append(".\n");for(BluetoothGattService s:gatt.getServices()){out.append("• ").append(s.getUuid()).append(" — ");List<String> chars=new ArrayList<>();for(BluetoothGattCharacteristic c:s.getCharacteristics())chars.add(c.getUuid()+" ["+properties(c)+"]");out.append(chars.isEmpty()?"no characteristics":"characteristics: "+join(chars,"; ")).append("\n");}}else out.append("GATT connection not established; GATT services are unknown.\n");}
        out.append("\nGENERAL INTERPRETATION\n");String lower=query.toLowerCase(Locale.US);if(lower.contains("uuid")||lower.contains("service")||lower.contains("characteristic")){out.append("A UUID identifies a service or attribute, but a UUID alone does not prove its meaning. Standard Bluetooth SIG UUIDs can be looked up in official assigned-number documentation; vendor-specific 128-bit UUID meanings require the manufacturer's/firmware documentation. Properties shown by Android are observed access capabilities, not proof of authorization or encryption.\n");}else if(lower.contains("security")||lower.contains("weak")||lower.contains("secure")){out.append("Security review: this app reports only observable properties. Check whether sensitive characteristics require authenticated encrypted pairing, whether writes are validated by firmware, whether secrets are absent from advertisements, and whether debug interfaces are disabled in production. A passive scan cannot establish that a link is secure or insecure.\n");}else if(lower.contains("esp32")||lower.contains("led")||lower.contains("sensor")||lower.contains("communicat")){out.append("For an ESP32, configure a documented GATT service and characteristic in firmware, define an explicit payload format (endianness, units, ranges), then select the device, connect, inspect its live services, and use Read or confirmed Write. The ESP32 firmware must implement the matching UUID and safely validate commands; this app does not assume a default UUID or command.\n");}else{out.append("Bluetooth Low Energy advertisements are broadcast metadata. The name, address, RSSI and advertised UUIDs above are only what Android observed. RSSI varies with distance, antenna orientation, and obstacles; missing fields are unknown, not evidence that a device lacks a feature.\n");}
        out.append("\nINFERENCE LIMIT\nThis local helper uses simple rules and general Bluetooth knowledge. It does not identify unknown vendor devices reliably, inspect unobserved firmware, or claim a vulnerability without evidence.");card("LOCAL ANALYSIS",out.toString(),null);log("Local assistant analysis run.");}
    private void logs(){heading(getString(R.string.heading_log));note("Session-only log; nothing is uploaded. SAVE SESSION keeps a copy in this app's private storage, so saved sessions survive leaving the app and can be re-exported later.");
        addEmphasisButton("SAVE SESSION",this::saveSession);
        addButton("EXPORT SESSION (CSV / JSON)",this::exportSession);
        addButton("CLEAR LOG",()->{activityLog.clear();notifications.clear();showPage("Activity Log");});
        heading("SAVED SESSIONS");
        List<SessionStore.SavedSession> saved=sessionStore.list();
        if(saved.isEmpty())note("No saved sessions yet. SAVE SESSION stores this one.");
        else note("Saved sessions: "+saved.size()+" of "+SessionStore.MAX_SESSIONS+" kept; the oldest is removed once a new save takes the last slot.");
        for(SessionStore.SavedSession s:saved){card(s.id,s.summary()+"\nTap to re-export",()->reExportSaved(s.id));addButton("DELETE "+s.id,()->confirmDeleteSaved(s.id));}
        heading("SESSION LOG");
        List<String> entries=activityLog.entries();if(entries.isEmpty())note("The log is empty.");for(int i=entries.size()-1;i>=0;i--)logRow(entries.get(i));
    }
    private void saveSession(){try{String exportedAt=SessionExport.iso(System.currentTimeMillis());String id=sessionStore.save(exportedAt,allDevices().size(),activityLog.size(),sessionJson(exportedAt),sessionCsv());log("Session saved to app storage as "+id+".");toast("Session saved.");showPage("Activity Log");}catch(Exception e){toast("Save failed: "+e.getMessage());log("Session save failed: "+e.getMessage());}}
    private void reExportSaved(String id){new AlertDialog.Builder(this).setTitle("Re-export saved session").setMessage(id).setItems(new String[]{"Save CSV file…","Save JSON file…","Share CSV as text","Share JSON as text"},(d,which)->exportSaved(id,which)).setNegativeButton("Cancel",null).show();}
    private void confirmDeleteSaved(String id){new AlertDialog.Builder(this).setTitle("Delete saved session").setMessage(id+" will be removed from this app's private storage. This cannot be undone.").setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{if(sessionStore.delete(id)){log("Saved session removed: "+id+".");toast("Saved session deleted.");}else{log("Saved session delete failed: "+id+" (already gone, or a file could not be removed).");toast("Could not delete "+id+".");}showPage("Activity Log");}).show();}
    private void exportSaved(String id,int which){try{if(which==0)createDocument(sessionStore.csv(id),"text/csv","csv",REQ_EXPORT_CSV);else if(which==1)createDocument(sessionStore.json(id),"application/json","json",REQ_EXPORT_JSON);else if(which==2)shareText(sessionStore.csv(id),"Bluetooth AI Lab session (CSV)");else shareText(sessionStore.json(id),"Bluetooth AI Lab session (JSON)");}catch(Exception e){toast("Saved session could not be read.");log("Saved session read failed: "+e.getMessage());}}
    private void exportSession(){new AlertDialog.Builder(this).setTitle("Export current session").setItems(new String[]{"Save CSV file…","Save JSON file…","Share CSV as text","Share JSON as text"},(d,which)->{if(which==0)createDocument(sessionCsv(),"text/csv","csv",REQ_EXPORT_CSV);else if(which==1)createDocument(sessionJson(),"application/json","json",REQ_EXPORT_JSON);else if(which==2)shareText(sessionCsv(),"Bluetooth AI Lab session (CSV)");else shareText(sessionJson(),"Bluetooth AI Lab session (JSON)");}).setNegativeButton("Cancel",null).show();}
    private void createDocument(String content,String mime,String ext,int requestCode){pendingExport=content;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime).putExtra(Intent.EXTRA_TITLE,exportFileName(ext));try{startActivityForResult(i,requestCode);}catch(Exception e){pendingExport=null;toast("No file picker available.");log("Export failed: "+e.getMessage());}}
    private void shareText(String content,String subject){Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT,subject).putExtra(Intent.EXTRA_TEXT,content);try{startActivity(Intent.createChooser(send,"Share session export"));log("Session export shared as text.");}catch(Exception e){toast("No app can receive the export.");log("Share failed: "+e.getMessage());}}
    private void writeExport(Uri uri){String content=pendingExport;pendingExport=null;if(content==null){toast("Nothing to export.");return;}try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IllegalStateException("no output stream");out.write(content.getBytes(StandardCharsets.UTF_8));toast("Session exported.");log("Session exported to a user-chosen file.");showPage(page);}catch(Exception e){toast("Export failed: "+e.getMessage());log("Export failed: "+e.getMessage());}}
    private String exportFileName(String ext){return "bluetoothailab-session-"+new SimpleDateFormat("yyyyMMdd-HHmmss",Locale.US).format(new Date())+"."+ext;}
    private List<DeviceRow> allDevices(){List<DeviceRow> all=new ArrayList<>(bleDevices.values());all.addAll(classicDevices.values());return all;}
    private String sessionCsv(){List<SessionExport.Device> rows=new ArrayList<>();for(DeviceRow d:allDevices())rows.add(new SessionExport.Device(d.source,d.name,d.address,d.rssi,d.services,SessionExport.iso(d.seen)));return SessionExport.csv(rows,notificationRowsForCsv(),activityLog.entries());}
    private List<SessionExport.Notification> notificationRowsForCsv(){List<SessionExport.Notification> rows=new ArrayList<>();String name=connectTarget==null?"":connectTarget.name;String address=connectTarget==null?"":connectTarget.address;SimpleDateFormat clock=new SimpleDateFormat("HH:mm:ss",Locale.US);for(NotificationLog.Entry e:notifications.entries())rows.add(new SessionExport.Notification(e.type(),name,address,clock.format(new Date(e.at)),e.characteristicUuid,NotificationLog.hex(e.value)));return rows;}
    private String sessionJson(){return sessionJson(SessionExport.iso(System.currentTimeMillis()));}
    private String sessionJson(String exportedAt){List<SessionJson.Device> devices=new ArrayList<>();for(DeviceRow d:allDevices()){List<String> uuids=new ArrayList<>();if(!d.services.isEmpty())uuids.addAll(Arrays.asList(d.services.split(", ")));devices.add(new SessionJson.Device(d.source,d.name,d.address,d.rssi==0?null:d.rssi,uuids,SessionExport.iso(d.seen)));}List<SessionJson.Notification> notes=new ArrayList<>();for(NotificationLog.Entry e:notifications.entries())notes.add(new SessionJson.Notification(SessionExport.iso(e.at),e.characteristicUuid,e.type(),NotificationLog.hex(e.value),e.value.length));return SessionJson.build(getPackageName(),appVersion(),exportedAt,devices,notes,NotificationStats.of(notifications.entries()),activityLog.entries());}
    private String appVersion(){try{String v=getPackageManager().getPackageInfo(getPackageName(),0).versionName;return v==null?"unknown":v;}catch(Exception e){return "unknown";}}
    private void settings(){heading(getString(R.string.heading_settings));note("Bluetooth AI Lab runs scans only while the app is in use. No background scan service, ads, analytics, cloud API, account, or API key.");card("ANDROID PERMISSIONS","Android 12+ uses Nearby devices (BLUETOOTH_SCAN / CONNECT). Android 6–11 requires foreground location permission for scan results. The app does not request location on Android 12+.",null);permissionCard();card("BLUETOOTH","Adapter: "+(adapter==null?"not available":adapter.isEnabled()?"enabled":"disabled")+"\nBLE rows are actual scan results; Classic rows come from Android discovery; paired rows come from the adapter bond list.",null);addButton("REQUEST BLUETOOTH PERMISSIONS",this::requestBtPermissions);addButton("OPEN APP SETTINGS",this::openAppSettings);addButton("STOP ALL SCANS",()->{stopBle();stopClassic();showPage("Settings");});if(gatt!=null)addButton("DISCONNECT GATT",()->{disconnectGatt();showPage("Settings");});addButton(getString(R.string.action_diagnostics),this::showDiagnostics);addButton(getString(R.string.action_self_check),this::showSelfCheck);addButton(rememberRecent?getString(R.string.action_recent_on,recentDevices.size()):getString(R.string.action_recent_off),this::toggleRemembered);if(!recentDevices.isEmpty())addButton(getString(R.string.action_clear_recent),this::clearRecent);note("Data controls: clear scanner session results on their scanner screens. The activity log is local to this app process.");}
    /** One log entry: the stamp column, then the message, so a long session scans vertically. */
    private void logRow(String entry){
        LinearLayout row=new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
        TextView time=Ui.label(this,LogLine.time(entry),Ui.ACCENT,10f,0f,false); time.setTypeface(Ui.MONO); time.setSingleLine(true); time.setPadding(dp(2),dp(4),dp(8),dp(4));
        TextView text=Ui.label(this,LogLine.body(entry),MUTED,12.5f,0f,false); text.setText(Ui.mono(LogLine.body(entry))); text.setLineSpacing(dp(3),1f); text.setPadding(0,dp(4),dp(2),dp(4));
        row.addView(time,new LinearLayout.LayoutParams(-2,-2));
        row.addView(text,new LinearLayout.LayoutParams(0,-2,1));
        body.addView(row);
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
