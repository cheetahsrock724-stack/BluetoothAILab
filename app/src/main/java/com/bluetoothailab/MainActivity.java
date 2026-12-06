package com.bluetoothailab;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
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
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Native, foreground-only Bluetooth lab. All device rows originate from Android Bluetooth APIs. */
public class MainActivity extends Activity {
    private static final int REQ_PERMS = 42;
    private static final int REQ_ENABLE = 43;
    private static final String PREFS = "bluetoothailab";
    private static final String KEY_PERMISSIONS_ASKED = "permissions_asked";
    private static final int REQ_EXPORT_CSV = 44, REQ_EXPORT_JSON = 45;
    private static final int GATT_TIMEOUT_MS = 8000;
    private static final int MAX_MTU = 517;
    private final int BG = 0xff070b10, PANEL = 0xff101922, CYAN = 0xff00d5e8, MAGENTA = 0xffff2d78, MUTED = 0xff9db0be;
    private LinearLayout root, body, header;
    private TextView status;
    private BluetoothAdapter adapter;
    private BluetoothLeScanner bleScanner;
    private boolean scanning = false, classicReceiverRegistered = false, askedPermissions = false;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, DeviceRow> bleDevices = new LinkedHashMap<>(), classicDevices = new LinkedHashMap<>();
    private final List<String> activityLog = new ArrayList<>();
    private String page = "Dashboard";
    private DeviceRow selected;
    private BluetoothGatt gatt;
    private BluetoothGattService activeService;
    private BluetoothGattCharacteristic activeCharacteristic;
    private String connectionStatus = "Not connected";
    private boolean initialized = false;
    private String pendingExport;
    private final ArrayDeque<GattOp> gattOps = new ArrayDeque<>();
    private GattOp gattCurrent;
    private boolean gattBusy = false;
    private int gattToken = 0, currentMtu = 23;

    private static class DeviceRow {
        BluetoothDevice device; String name, address, source, services=""; int rssi; long seen;
        DeviceRow(BluetoothDevice d, String n, int r, String src, String uuids) { device=d; name=n; address=d.getAddress(); rssi=r; source=src; services=uuids; seen=System.currentTimeMillis(); }
    }

    private static class GattOp { final String kind, label; final UUID uuid; final Runnable start; GattOp(String k,UUID u,String l,Runnable r){kind=k;uuid=u;label=l;start=r;} }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        askedPermissions=getPreferences().getBoolean(KEY_PERMISSIONS_ASKED,false);
        BluetoothManager manager=(BluetoothManager)getSystemService(BLUETOOTH_SERVICE); adapter=manager==null?null:manager.getAdapter();
        buildShell(); showPage("Dashboard"); initialized=true; log("App opened; Bluetooth actions are foreground-only.");
    }

    private void buildShell() {
        root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(BG);
        header=new LinearLayout(this); header.setOrientation(LinearLayout.VERTICAL); header.setPadding(dp(18),dp(17),dp(18),dp(8)); header.setBackgroundColor(0xff0b121a);
        TextView brand=text("BLUETOOTH  /  AI LAB",20,CYAN,true); header.addView(brand);
        TextView sub=text("PASSIVE DEVICE INSPECTION · LOCAL ONLY",10,MUTED,true); sub.setLetterSpacing(.08f); header.addView(sub);
        status=text("●  READY · SCANNING OFF",12,CYAN,true); status.setPadding(0,dp(12),0,dp(5)); header.addView(status);
        root.addView(header);
        ScrollView sc=new ScrollView(this); body=new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL); body.setPadding(dp(16),dp(10),dp(16),dp(24)); sc.addView(body); root.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);
    }
    private int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+.5f);}
    private TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color); if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD); return t;}
    private void showPage(String p) {
        page=p; body.removeAllViews();
        sectionNav();
        if(p.equals("Dashboard")) dashboard(); else if(p.equals("BLE Scanner")) bleScreen(); else if(p.equals("Classic Scanner")) classicScreen(); else if(p.equals("Device Inspector")) inspector(); else if(p.equals("ESP32 Controller")) controller(); else if(p.equals("AI Assistant")) assistant(); else if(p.equals("Activity Log")) logs(); else settings();
        status.setText(scanning?getString(R.string.status_scanning,page.toUpperCase(Locale.US)):getString(R.string.status_connection,connectionStatus.toUpperCase(Locale.US),page.toUpperCase(Locale.US)));
    }
    private void sectionNav(){
        String[][] rows={{"Dashboard","BLE Scanner","Classic Scanner","Device Inspector"},{"ESP32 Controller","AI Assistant","Activity Log","Settings"}};
        for(String[] row:rows){LinearLayout line=new LinearLayout(this); for(String label:row){Button b=button(label); b.setTextSize(10); b.setPadding(dp(5),dp(7),dp(5),dp(7)); b.setOnClickListener(v->showPage(label)); LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(42),1); lp.setMargins(dp(2),dp(2),dp(2),dp(4));line.addView(b,lp);} body.addView(line);}
    }
    private Button button(String label){Button b=new Button(this); b.setText(label); b.setTextColor(CYAN); b.setAllCaps(false); b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(PANEL)); return b;}
    private void heading(String s){TextView t=text(s,19,CYAN,true); t.setPadding(0,dp(14),0,dp(7)); body.addView(t);}
    private void note(String s){TextView t=text(s,13,MUTED,false); t.setLineSpacing(dp(3),1f); t.setPadding(0,dp(4),0,dp(8)); body.addView(t);}
    private void addButton(String label,Runnable action){Button b=button(label); b.setOnClickListener(v->action.run()); LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(48)); lp.setMargins(0,dp(4),0,dp(4)); body.addView(b,lp);}
    private void card(String title,String details,Runnable tap){LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);c.setPadding(dp(14),dp(11),dp(14),dp(11));c.setBackgroundColor(PANEL);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(5),0,dp(5));body.addView(c,lp);TextView a=text(title,15,0xffe8f7fb,true);c.addView(a);TextView d=text(details,12,MUTED,false);d.setPadding(0,dp(5),0,0);c.addView(d);if(tap!=null)c.setOnClickListener(v->tap.run());}
    private void dashboard(){
        heading("FIELD DASHBOARD"); note("Observe nearby Bluetooth radio traffic using this phone's hardware. No device connects unless you select it.");
        card("BLE DEVICES OBSERVED",bleDevices.size()+" unique device(s) in this session",()->showPage("BLE Scanner"));
        card("CLASSIC DEVICES OBSERVED",classicDevices.size()+" discovered · paired devices shown separately",()->showPage("Classic Scanner"));
        addButton(scanning?"STOP BLE SCAN":"START BLE SCAN",()->{if(scanning)stopBle();else startBle();showPage("Dashboard");});
        addButton("OPEN BLE SCANNER",()->showPage("BLE Scanner")); addButton("OPEN CLASSIC SCANNER",()->showPage("Classic Scanner"));
        addButton("INSPECT SELECTED DEVICE",()->showPage("Device Inspector"));
        note("Safety: passive discovery and user-authorized GATT inspection only. No jamming, bypass, spoofing, or credential attacks.");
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
    private String permissionRationaleText(){return Build.VERSION.SDK_INT>=31?"Android needs the Nearby devices permissions (BLUETOOTH_SCAN and BLUETOOTH_CONNECT) before this app can scan for real BLE and Classic devices, show their names and addresses, or connect to a device you select.":"Android 6–11 returns BLE and Classic scan results only to apps with foreground location access, so ACCESS_FINE_LOCATION is required for scanning on this device. This app never requests location on Android 12 or newer.";}
    private void showPermissionBlocked(){log("Bluetooth permission is blocked; waiting for the user to allow it in Android settings.");new AlertDialog.Builder(this).setTitle("Bluetooth permission blocked").setMessage(permissionRationaleText()+"\n\nAndroid will not show the permission prompt again until you allow it in Settings. Open this app's settings, choose Permissions, and allow the Bluetooth permission.").setNegativeButton("Not now",null).setPositiveButton("Open app settings",(d,w)->openAppSettings()).show();}
    private void openAppSettings(){try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}catch(Exception e){toast("Android settings could not be opened.");log("Could not open app settings: "+e.getMessage());}}
    private String permissionLabel(String p){if(Manifest.permission.BLUETOOTH_SCAN.equals(p))return "BLUETOOTH_SCAN · Nearby devices (scan)";if(Manifest.permission.BLUETOOTH_CONNECT.equals(p))return "BLUETOOTH_CONNECT · Nearby devices (connect)";if(Manifest.permission.ACCESS_FINE_LOCATION.equals(p))return "ACCESS_FINE_LOCATION · location (Android 6–11)";return "ACCESS_COARSE_LOCATION · location (Android 6–11)";}
    private String permissionState(String p){if(has(p))return "granted";if(deniedPermanently(p))return "blocked — allow it in Android settings";return "not granted";}
    private String permissionStatusText(){StringBuilder b=new StringBuilder();for(String p:requiredPermissions())b.append(permissionLabel(p)).append("\n    ").append(permissionState(p)).append("\n");return b.toString().trim();}
    private boolean ready(){if(adapter==null){toast("This device has no Bluetooth adapter.");return false;}if(!hasScanPermissions()){requestBtPermissions();return false;}if(Build.VERSION.SDK_INT>=31&&checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)!=PackageManager.PERMISSION_GRANTED){requestBtPermissions();return false;}boolean enabled;try{enabled=adapter.isEnabled();}catch(SecurityException e){requestBtPermissions();return false;}if(!enabled){startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE),REQ_ENABLE);return false;}return true;}
    private void bleScreen(){heading("BLE SCANNER");note("Live LE advertisements from BluetoothLeScanner. Names and service UUIDs may be absent from an advertisement; Android may mask addresses on some versions.");
        addButton(scanning?"STOP SCAN":"START / RESTART SCAN",()->{if(scanning)stopBle();startBle();});
        addButton("CLEAR SESSION RESULTS",()->{bleDevices.clear();showPage("BLE Scanner");});
        if(bleDevices.isEmpty())note("No results yet. Start scanning and keep this screen in the foreground.");
        for(DeviceRow d:new ArrayList<>(bleDevices.values()))deviceCard(d,false);
    }
    private void startBle(){if(!ready())return;try{if(bleScanner==null)bleScanner=adapter.getBluetoothLeScanner();if(bleScanner==null){toast("BLE scanner unavailable.");return;} bleScanner.startScan(bleCallback);scanning=true;log("BLE scan started.");showPage(page);}catch(SecurityException e){requestBtPermissions();log("BLE scan permission denied.");}catch(Exception e){toast("Scan could not start: "+e.getMessage());log("BLE scan error: "+e.getMessage());}}
    private void stopBle(){try{if(bleScanner!=null&&scanning)bleScanner.stopScan(bleCallback);}catch(SecurityException ignored){}scanning=false;log("BLE scan stopped.");}
    private final ScanCallback bleCallback=new ScanCallback(){
        @Override public void onScanResult(int callbackType,ScanResult result){runOnUiThread(()->acceptBle(result));}
        @Override public void onBatchScanResults(List<ScanResult> results){runOnUiThread(()->{for(ScanResult r:results)acceptBle(r);});}
        @Override public void onScanFailed(int errorCode){runOnUiThread(()->{scanning=false;toast("BLE scan failed ("+errorCode+"). Check Bluetooth, permissions, and scan availability.");log("BLE scan failed with code "+errorCode);showPage(page);});}
    };
    private void acceptBle(ScanResult r){try{BluetoothDevice dev=r.getDevice();String name=r.getScanRecord()!=null?r.getScanRecord().getDeviceName():null;if(name==null||name.trim().isEmpty())name=dev.getName();String uuids="";if(r.getScanRecord()!=null&&r.getScanRecord().getServiceUuids()!=null){List<String> a=new ArrayList<>();for(android.os.ParcelUuid u:r.getScanRecord().getServiceUuids())a.add(u.toString());uuids=join(a,", ");}String key=dev.getAddress();DeviceRow row=bleDevices.get(key);if(row==null){row=new DeviceRow(dev,name==null?"(name not advertised)":name,r.getRssi(),"BLE",uuids);bleDevices.put(key,row);log("BLE observed: "+row.name+" · "+key);}else{if(name!=null&&!name.isEmpty())row.name=name;row.rssi=r.getRssi();row.seen=System.currentTimeMillis();if(!uuids.isEmpty())row.services=uuids;} if(page.equals("BLE Scanner"))showPage(page);}catch(SecurityException e){requestBtPermissions();}}
    private String join(List<String> list,String sep){StringBuilder b=new StringBuilder();for(String s:list){if(b.length()>0)b.append(sep);b.append(s);}return b.toString();}
    private void deviceCard(DeviceRow d,boolean classic){String details="● "+signalLabel(d.rssi)+"  "+d.rssi+" dBm\n"+d.address+"\nServices: "+(d.services.isEmpty()?"not present in advertisement":d.services)+"\nLast seen: "+new SimpleDateFormat("HH:mm:ss",Locale.US).format(new Date(d.seen))+(classic?"\n"+d.source:"");card(d.name,details,()->{selected=d;showPage("Device Inspector");});}
    private String signalLabel(int r){return r>=-60?"STRONG":r>=-80?"MODERATE":"WEAK";}
    private void classicScreen(){heading("CLASSIC BLUETOOTH");note("Android adapter discovery (not BLE advertisements). Bonded devices are listed separately from newly discovered devices. Classic discovery can take up to about 12 seconds.");
        addButton("START CLASSIC DISCOVERY",this::startClassic);addButton("CANCEL DISCOVERY",this::stopClassic);
        if(adapter==null){note("Bluetooth adapter unavailable.");return;} if(!hasScanPermissions()){note("Grant Nearby devices permission to list paired or discover devices.");return;}
        try{heading("PAIRED DEVICES");for(BluetoothDevice d:adapter.getBondedDevices()){String nm=d.getName();DeviceRow row=new DeviceRow(d,nm==null?"(unnamed paired device)":nm,0,"PAIRED","");card(row.name,"PAIRED · "+row.address,()->{selected=row;showPage("Device Inspector");});}}catch(SecurityException e){requestBtPermissions();}
        heading("NEWLY DISCOVERED");if(classicDevices.isEmpty())note("No new classic devices discovered in this session.");for(DeviceRow d:new ArrayList<>(classicDevices.values()))deviceCard(d,true);
    }
    private final BroadcastReceiver classicReceiver=new BroadcastReceiver(){@Override public void onReceive(Context context,Intent intent){String action=intent.getAction();if(BluetoothDevice.ACTION_FOUND.equals(action)){BluetoothDevice d=intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);if(d==null)return;try{String name=intent.getStringExtra(BluetoothDevice.EXTRA_NAME);if(name==null)name=d.getName();int r=intent.getShortExtra(BluetoothDevice.EXTRA_RSSI,Short.MIN_VALUE);DeviceRow row=classicDevices.get(d.getAddress());if(row==null){row=new DeviceRow(d,name==null?"(unnamed device)":name,r,"NEWLY DISCOVERED","");classicDevices.put(row.address,row);log("Classic device observed: "+row.name+" · "+row.address);}else{row.rssi=r;row.seen=System.currentTimeMillis();}if(page.equals("Classic Scanner"))showPage(page);}catch(SecurityException e){requestBtPermissions();}}else if(BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(action)){log("Classic discovery finished.");toast("Classic discovery finished.");}}};
    private void startClassic(){if(!ready())return;try{if(!classicReceiverRegistered){IntentFilter f=new IntentFilter();f.addAction(BluetoothDevice.ACTION_FOUND);f.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);if(Build.VERSION.SDK_INT>=33)registerReceiver(classicReceiver,f,Context.RECEIVER_EXPORTED);else registerReceiver(classicReceiver,f);classicReceiverRegistered=true;}if(adapter.isDiscovering())adapter.cancelDiscovery();boolean started=adapter.startDiscovery();log(started?"Classic discovery started.":"Classic discovery did not start.");toast(started?"Classic discovery started.":"Discovery did not start.");}catch(SecurityException e){requestBtPermissions();}catch(Exception e){toast("Classic discovery error: "+e.getMessage());}}
    private void stopClassic(){try{if(adapter!=null&&has(Manifest.permission.BLUETOOTH_CONNECT))adapter.cancelDiscovery();}catch(SecurityException ignored){}toast("Discovery cancelled.");}
    private void inspector(){heading("DEVICE INSPECTOR");if(selected==null){note("Select an observed or paired device from a scanner first. The app never connects automatically.");addButton("GO TO BLE SCANNER",()->showPage("BLE Scanner"));addButton("GO TO CLASSIC SCANNER",()->showPage("Classic Scanner"));return;}
        card(selected.name,"Source: "+selected.source+"\nAddress: "+selected.address+"\nRSSI: "+(selected.rssi==0?"not reported":selected.rssi+" dBm")+"\nLast observed: "+new Date(selected.seen)+"\nAdvertised UUIDs: "+(selected.services.isEmpty()?"none reported":selected.services),null);
        TextView conn=text(connectionStatus,14,CYAN,true);body.addView(conn);
        if(gatt!=null)note("ATT MTU: "+currentMtu+" bytes · "+(currentMtu-3)+" payload bytes per operation. GATT operations run one at a time with a "+(GATT_TIMEOUT_MS/1000)+" s timeout.");
        if("BLE".equals(selected.source))addButton(gatt==null?"CONNECT AND DISCOVER GATT":"DISCONNECT",()->{if(gatt==null)connectSelected();else disconnectGatt();});else note("This selection came from Classic discovery or the bonded-device list. GATT connection is offered only for devices observed in the BLE scanner.");
        if(gatt!=null&&gatt.getServices()!=null){for(BluetoothGattService s:gatt.getServices()){heading("SERVICE · "+s.getUuid());for(BluetoothGattCharacteristic c:s.getCharacteristics())characteristicCard(s,c);}}
        if(gatt==null)note("GATT services appear only after a user-initiated connection to a connectable BLE peripheral. Classic profiles are not GATT.");
    }
    private void connectSelected(){if(selected==null)return;if(!ready())return;try{if(adapter.isDiscovering())adapter.cancelDiscovery();connectionStatus="Connecting…";showPage("Device Inspector");gatt=selected.device.connectGatt(this,false,gattCallback, BluetoothDevice.TRANSPORT_LE);log("User initiated GATT connection to "+selected.address);}catch(SecurityException e){requestBtPermissions();}catch(Exception e){connectionStatus="Connection failed";toast("Connect failed: "+e.getMessage());}}
    private final BluetoothGattCallback gattCallback=new BluetoothGattCallback(){
        @Override public void onConnectionStateChange(BluetoothGatt g,int statusCode,int newState){runOnUiThread(()->{if(statusCode!=BluetoothGatt.GATT_SUCCESS){connectionStatus="GATT error "+statusCode;log(connectionStatus);gattOps.clear();failPendingGatt("connection error "+statusCode);try{g.disconnect();g.close();}catch(SecurityException ignored){}if(gatt==g)gatt=null;resetGattQueue();}else if(newState==BluetoothProfile.STATE_CONNECTED){connectionStatus="Connected · negotiating MTU";log("GATT connected; requesting MTU.");queueGatt("mtu",null,"request mtu "+MAX_MTU,()->{try{if(!g.requestMtu(MAX_MTU))completeGatt(false,"MTU request rejected");}catch(SecurityException e){completeGatt(false,"permission revoked");requestBtPermissions();}});queueGatt("discover",null,"discover services",()->{try{if(!g.discoverServices())completeGatt(false,"service discovery rejected");}catch(SecurityException e){completeGatt(false,"permission revoked");requestBtPermissions();}});}else if(newState==BluetoothProfile.STATE_DISCONNECTED){connectionStatus="Disconnected";log("GATT disconnected.");gattOps.clear();failPendingGatt("connection closed");try{g.close();}catch(SecurityException ignored){}if(gatt==g)gatt=null;resetGattQueue();}showPage("Device Inspector");});}
        @Override public void onServicesDiscovered(BluetoothGatt g,int statusCode){runOnUiThread(()->{boolean ok=statusCode==BluetoothGatt.GATT_SUCCESS;connectionStatus=ok?"Connected · GATT services discovered":"Service discovery failed · "+statusCode;log(connectionStatus);if(gattMatches("discover",null))completeGatt(ok,ok?"services discovered":("discovery failed ("+statusCode+")"));showPage("Device Inspector");});}
        @Override public void onCharacteristicRead(BluetoothGatt g,BluetoothGattCharacteristic c,int statusCode){byte[] v=c.getValue();runOnUiThread(()->{toast(statusCode==0?"Read: "+hex(v):"Read failed · "+statusCode);log("Characteristic read "+c.getUuid()+": "+hex(v));if(gattMatches("read",c.getUuid()))completeGatt(statusCode==0,statusCode==0?"value received":("read failed ("+statusCode+")"));else log("Ignored unmatched read result for "+c.getUuid()+".");showPage("Device Inspector");});}
        @Override public void onCharacteristicWrite(BluetoothGatt g,BluetoothGattCharacteristic c,int statusCode){runOnUiThread(()->{toast(statusCode==0?"Write complete":"Write failed · "+statusCode);log("Characteristic write result "+c.getUuid()+" · "+statusCode);if(gattMatches("write",c.getUuid()))completeGatt(statusCode==0,statusCode==0?"value written":("write failed ("+statusCode+")"));else log("Ignored unmatched write result for "+c.getUuid()+".");showPage(page);});}
        @Override public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c){byte[] copy=c.getValue()==null?new byte[0]:c.getValue().clone();runOnUiThread(()->{log("Notification "+c.getUuid()+": "+hex(copy));toast("Notification: "+hex(copy));});}
        @Override public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] value){byte[] copy=value.clone();runOnUiThread(()->{log("Notification "+c.getUuid()+": "+hex(copy));toast("Notification: "+hex(copy));});}
        @Override public void onMtuChanged(BluetoothGatt g,int mtu,int status){runOnUiThread(()->{if(status==BluetoothGatt.GATT_SUCCESS){currentMtu=mtu;connectionStatus="Connected · MTU "+mtu+" bytes";log("MTU negotiated: "+mtu+" bytes ("+(mtu-3)+" usable).");if(gattMatches("mtu",null))completeGatt(true,"MTU "+mtu);}else{log("MTU request failed with status "+status+".");if(gattMatches("mtu",null))completeGatt(false,"MTU request failed ("+status+")");}showPage(page);});}
        @Override public void onDescriptorWrite(BluetoothGatt g,BluetoothGattDescriptor d,int statusCode){runOnUiThread(()->{toast("Descriptor write result: "+statusCode);UUID owner=d.getCharacteristic()==null?null:d.getCharacteristic().getUuid();if(gattMatches("subscribe",owner))completeGatt(statusCode==0,statusCode==0?"descriptor written":("descriptor write failed ("+statusCode+")"));else log("Ignored unmatched descriptor result for "+d.getUuid()+".");showPage(page);});}
    };
    private void disconnectGatt(){gattOps.clear();failPendingGatt("disconnected by user");try{if(gatt!=null){gatt.disconnect();gatt.close();gatt=null;}}catch(SecurityException ignored){}resetGattQueue();connectionStatus="Disconnected";log("User disconnected GATT.");showPage("Device Inspector");}
    private String properties(BluetoothGattCharacteristic c){int p=c.getProperties();List<String>x=new ArrayList<>();if((p&BluetoothGattCharacteristic.PROPERTY_READ)!=0)x.add("READ");if((p&BluetoothGattCharacteristic.PROPERTY_WRITE)!=0)x.add("WRITE");if((p&BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)!=0)x.add("WRITE_NO_RESPONSE");if((p&BluetoothGattCharacteristic.PROPERTY_NOTIFY)!=0)x.add("NOTIFY");if((p&BluetoothGattCharacteristic.PROPERTY_INDICATE)!=0)x.add("INDICATE");return x.isEmpty()?"No common properties":join(x," · ");}
    private void characteristicCard(BluetoothGattService s,BluetoothGattCharacteristic c){card("CHARACTERISTIC",c.getUuid()+"\n"+properties(c)+"\nDescriptors: "+c.getDescriptors().size(),null);int p=c.getProperties();if((p&BluetoothGattCharacteristic.PROPERTY_READ)!=0)addButton("READ "+shortUuid(c.getUuid()),()->readChar(s,c));if((p&(BluetoothGattCharacteristic.PROPERTY_WRITE|BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE))!=0)addButton("WRITE VALUE… "+shortUuid(c.getUuid()),()->promptWrite(s,c));if((p&(BluetoothGattCharacteristic.PROPERTY_NOTIFY|BluetoothGattCharacteristic.PROPERTY_INDICATE))!=0)addButton("ENABLE NOTIFICATIONS "+shortUuid(c.getUuid()),()->enableNotify(s,c));for(BluetoothGattDescriptor d:c.getDescriptors())note("Descriptor: "+d.getUuid());}
    private String shortUuid(UUID u){return u.toString().substring(0,8);}
    private void queueGatt(String kind,UUID uuid,String label,Runnable start){if(gatt==null){toast("Connect to a BLE device first.");log("GATT "+label+" skipped: no connection.");return;}if(gattBusy&&gattCurrent!=null)log("GATT "+label+" queued behind "+gattCurrent.label+".");gattOps.add(new GattOp(kind,uuid,label,start));pumpGatt();}
    private void pumpGatt(){if(gattBusy||gattOps.isEmpty())return;if(gatt==null){gattOps.clear();gattCurrent=null;return;}gattCurrent=gattOps.poll();gattBusy=true;final int token=++gattToken;handler.postDelayed(()->gattTimeout(token),GATT_TIMEOUT_MS);log("GATT "+gattCurrent.label+" started.");try{gattCurrent.start.run();}catch(SecurityException e){completeGatt(false,"permission revoked");requestBtPermissions();}catch(Exception e){completeGatt(false,"start failed: "+e.getMessage());}}
    private void gattTimeout(int token){if(!gattBusy||token!=gattToken||gattCurrent==null)return;completeGatt(false,"timed out after "+(GATT_TIMEOUT_MS/1000)+"s");}
    private void completeGatt(boolean ok,String detail){if(!gattBusy)return;gattBusy=false;gattToken++;String label=gattCurrent==null?"operation":gattCurrent.label;gattCurrent=null;log("GATT "+label+(ok?" complete: ":" failed: ")+detail);if(!ok)toast(label+" failed: "+detail);pumpGatt();}
    private void failPendingGatt(String reason){if(gattBusy)completeGatt(false,reason);}
    private boolean gattMatches(String kind,UUID uuid){return gattBusy&&gattCurrent!=null&&gattCurrent.kind.equals(kind)&&(uuid==null||uuid.equals(gattCurrent.uuid));}
    private void resetGattQueue(){gattOps.clear();gattCurrent=null;gattBusy=false;gattToken++;currentMtu=23;}
    private void readChar(BluetoothGattService s,BluetoothGattCharacteristic c){activeService=s;activeCharacteristic=c;queueGatt("read",c.getUuid(),"read "+shortUuid(c.getUuid()),()->{try{if(gatt==null){completeGatt(false,"no connection");return;}if(!gatt.readCharacteristic(c))completeGatt(false,"read request rejected");}catch(SecurityException e){completeGatt(false,"permission revoked");requestBtPermissions();}});}
    private void promptWrite(BluetoothGattService s,BluetoothGattCharacteristic c){EditText input=new EditText(this);input.setHint("Hex bytes, e.g. 01 00   (or UTF-8:hello)");new AlertDialog.Builder(this).setTitle("Configure characteristic value").setMessage(c.getUuid()+"\nProperties: "+properties(c)).setView(input).setNegativeButton("Cancel",null).setPositiveButton("Review write",(d,w)->{byte[] val=parseValue(input.getText().toString());if(val==null){toast("Enter valid hex bytes or UTF-8:text");return;}new AlertDialog.Builder(this).setTitle("Confirm hardware write").setMessage("Send "+hex(val)+" to "+c.getUuid()+"? Only proceed for hardware you own or are authorized to test.").setNegativeButton("Cancel",null).setPositiveButton("Send",(x,y)->writeValue(s,c,val)).show();}).show();}
    private byte[] parseValue(String raw){String s=raw.trim();if(s.startsWith("UTF-8:"))return s.substring(6).getBytes(java.nio.charset.StandardCharsets.UTF_8);s=s.replace("0x","").replace(","," ").trim();if(s.isEmpty())return null;String[] a=s.split("\\s+");byte[] b=new byte[a.length];try{for(int i=0;i<a.length;i++){if(a[i].length()>2)return null;b[i]=(byte)Integer.parseInt(a[i],16);}return b;}catch(Exception e){return null;}}
    private void writeValue(BluetoothGattService s,BluetoothGattCharacteristic c,byte[] val){if(val.length>currentMtu-3){toast("Too long for the current MTU: max "+(currentMtu-3)+" bytes.");log("Write skipped: "+val.length+" bytes exceeds the "+(currentMtu-3)+" byte payload limit at MTU "+currentMtu+".");return;}int p=c.getProperties();int type=(p&BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)!=0&&(p&BluetoothGattCharacteristic.PROPERTY_WRITE)==0?BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE:BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT;queueGatt("write",c.getUuid(),"write "+shortUuid(c.getUuid()),()->{try{if(gatt==null){completeGatt(false,"no connection");return;}if(Build.VERSION.SDK_INT>=33){int result=gatt.writeCharacteristic(c,val,type);if(result!=BluetoothStatus.SUCCESS)completeGatt(false,"write rejected ("+result+")");}else{c.setWriteType(type);c.setValue(val);if(!gatt.writeCharacteristic(c))completeGatt(false,"write rejected");}log("GATT write sent to "+c.getUuid()+": "+hex(val));}catch(SecurityException e){completeGatt(false,"permission revoked");requestBtPermissions();}});}
    private static class BluetoothStatus {static final int SUCCESS=0;}
    private void enableNotify(BluetoothGattService s,BluetoothGattCharacteristic c){queueGatt("subscribe",c.getUuid(),"subscribe "+shortUuid(c.getUuid()),()->{try{if(gatt==null){completeGatt(false,"no connection");return;}BluetoothGattDescriptor d=c.getDescriptor(UUID.fromString("00002902-0000-1000-8000-00805f9b34fb"));if(d==null){completeGatt(false,"no standard CCCD descriptor");return;}if(!gatt.setCharacteristicNotification(c,true)){completeGatt(false,"notification registration rejected");return;}byte[] v=(c.getProperties()&BluetoothGattCharacteristic.PROPERTY_NOTIFY)!=0?BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE:BluetoothGattDescriptor.ENABLE_INDICATION_VALUE;if(Build.VERSION.SDK_INT>=33){int result=gatt.writeDescriptor(d,v);if(result!=BluetoothStatus.SUCCESS)completeGatt(false,"descriptor write rejected ("+result+")");}else{d.setValue(v);if(!gatt.writeDescriptor(d))completeGatt(false,"descriptor write rejected");}log("Notification subscription requested for "+c.getUuid());}catch(SecurityException e){completeGatt(false,"permission revoked");requestBtPermissions();}});}
    private String hex(byte[] b){if(b==null)return "(no value)";StringBuilder s=new StringBuilder();for(byte x:b)s.append(String.format(Locale.US,"%02X ",x));return s.toString().trim();}
    private void controller(){heading("ESP32 CONTROLLER");note("Connect to your own ESP32 using Device Inspector first. No UUIDs, payloads, or commands are assumed. Configure values only from your device's documentation.");if(selected!=null)card("CURRENT SELECTION",selected.name+" · "+selected.address+"\n"+connectionStatus,null);else note("No device selected.");
        addButton("CHOOSE / INSPECT ESP32",()->showPage("BLE Scanner"));
        note("When connected, writable characteristics are listed with their actual observed UUIDs and properties in Device Inspector. Choose WRITE VALUE, enter bytes or UTF-8 text, review, then explicitly confirm before the write is sent.");
        if(gatt!=null&&gatt.getServices()!=null){heading("DOCUMENTED CHARACTERISTIC SHORTCUT");EditText su=edit("Service UUID (from device documentation)");EditText cu=edit("Writable characteristic UUID");EditText val=edit("Value: hex bytes or UTF-8:text");body.addView(su);body.addView(cu);body.addView(val);addButton("VALIDATE AND REVIEW CUSTOM WRITE",()->customWrite(su.getText().toString(),cu.getText().toString(),val.getText().toString()));}}
    private EditText edit(String hint){EditText e=new EditText(this);e.setSingleLine(true);e.setHint(hint);e.setHintTextColor(MUTED);e.setTextColor(0xffe8f7fb);e.setInputType(InputType.TYPE_CLASS_TEXT);return e;}
    private void customWrite(String su,String cu,String value){try{UUID sid=UUID.fromString(su.trim()),cid=UUID.fromString(cu.trim());BluetoothGattService s=gatt.getService(sid);BluetoothGattCharacteristic c=s==null?null:s.getCharacteristic(cid);if(c==null){toast("UUID not found among observed GATT services.");return;}if((c.getProperties()&(BluetoothGattCharacteristic.PROPERTY_WRITE|BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE))==0){toast("That observed characteristic is not writable.");return;}byte[] b=parseValue(value);if(b==null){toast("Value format invalid.");return;}new AlertDialog.Builder(this).setTitle("Confirm ESP32 command").setMessage("Service: "+sid+"\nCharacteristic: "+cid+"\nBytes: "+hex(b)+"\n\nSend to your authorized hardware?").setNegativeButton("Cancel",null).setPositiveButton("Send",(d,w)->writeValue(s,c,b)).show();}catch(Exception e){toast("Enter valid documented UUIDs and a value.");}}
    private void assistant(){heading("LOCAL AI ASSISTANT");note("Offline, rule-based explanations; no cloud, account, or API key. Responses separate observed data from general interpretation. This is not a machine-learning model.");EditText q=edit("Ask about device, UUID, ESP32, or Bluetooth security…");q.setSingleLine(false);q.setMinLines(2);body.addView(q);addButton("ANALYZE LOCALLY",()->answer(q.getText().toString()));if(selected!=null){addButton("EXPLAIN SELECTED DEVICE",()->{q.setText(R.string.assistant_selected_query);answer(q.getText().toString());});} }
    private void answer(String query){StringBuilder out=new StringBuilder();out.append("OBSERVED FACTS\n");if(selected==null)out.append("No device is selected. No device-specific facts are available.\n");else{out.append("Selected: ").append(selected.name).append(" (source ").append(selected.source).append("). Address: ").append(selected.address).append(". RSSI: ").append(selected.rssi==0?"not reported":selected.rssi+" dBm").append(". Advertised services: ").append(selected.services.isEmpty()?"none reported":selected.services).append(".\n");if(gatt!=null&&gatt.getServices()!=null){out.append("GATT services discovered: ").append(gatt.getServices().size()).append(".\n");for(BluetoothGattService s:gatt.getServices()){out.append("• ").append(s.getUuid()).append(" — ");List<String> chars=new ArrayList<>();for(BluetoothGattCharacteristic c:s.getCharacteristics())chars.add(c.getUuid()+" ["+properties(c)+"]");out.append(chars.isEmpty()?"no characteristics":"characteristics: "+join(chars,"; ")).append("\n");}}else out.append("GATT connection not established; GATT services are unknown.\n");}
        out.append("\nGENERAL INTERPRETATION\n");String lower=query.toLowerCase(Locale.US);if(lower.contains("uuid")||lower.contains("service")||lower.contains("characteristic")){out.append("A UUID identifies a service or attribute, but a UUID alone does not prove its meaning. Standard Bluetooth SIG UUIDs can be looked up in official assigned-number documentation; vendor-specific 128-bit UUID meanings require the manufacturer's/firmware documentation. Properties shown by Android are observed access capabilities, not proof of authorization or encryption.\n");}else if(lower.contains("security")||lower.contains("weak")||lower.contains("secure")){out.append("Security review: this app reports only observable properties. Check whether sensitive characteristics require authenticated encrypted pairing, whether writes are validated by firmware, whether secrets are absent from advertisements, and whether debug interfaces are disabled in production. A passive scan cannot establish that a link is secure or insecure.\n");}else if(lower.contains("esp32")||lower.contains("led")||lower.contains("sensor")||lower.contains("communicat")){out.append("For an ESP32, configure a documented GATT service and characteristic in firmware, define an explicit payload format (endianness, units, ranges), then select the device, connect, inspect its live services, and use Read or confirmed Write. The ESP32 firmware must implement the matching UUID and safely validate commands; this app does not assume a default UUID or command.\n");}else{out.append("Bluetooth Low Energy advertisements are broadcast metadata. The name, address, RSSI and advertised UUIDs above are only what Android observed. RSSI varies with distance, antenna orientation, and obstacles; missing fields are unknown, not evidence that a device lacks a feature.\n");}
        out.append("\nINFERENCE LIMIT\nThis local helper uses simple rules and general Bluetooth knowledge. It does not identify unknown vendor devices reliably, inspect unobserved firmware, or claim a vulnerability without evidence.");card("LOCAL ANALYSIS",out.toString(),null);log("Local assistant analysis run.");}
    private void logs(){heading("ACTIVITY LOG");note("Session-only log; it is not uploaded or retained after the process is removed.");addButton("CLEAR LOG",()->{activityLog.clear();showPage("Activity Log");});addButton("EXPORT SESSION (CSV / JSON)",this::exportSession);note("Exports contain every observed device row and this activity log. Nothing is written or shared until you choose a file location or a share target, so no storage permission is needed.");for(int i=activityLog.size()-1;i>=0;i--)note(activityLog.get(i));}
    private void exportSession(){new AlertDialog.Builder(this).setTitle("Export current session").setItems(new String[]{"Save CSV file…","Save JSON file…","Share CSV as text","Share JSON as text"},(d,which)->{if(which==0)createDocument(sessionCsv(),"text/csv","csv",REQ_EXPORT_CSV);else if(which==1)createDocument(sessionJson(),"application/json","json",REQ_EXPORT_JSON);else if(which==2)shareText(sessionCsv(),"Bluetooth AI Lab session (CSV)");else shareText(sessionJson(),"Bluetooth AI Lab session (JSON)");}).setNegativeButton("Cancel",null).show();}
    private void createDocument(String content,String mime,String ext,int requestCode){pendingExport=content;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime).putExtra(Intent.EXTRA_TITLE,exportFileName(ext));try{startActivityForResult(i,requestCode);}catch(Exception e){pendingExport=null;toast("No file picker available.");log("Export failed: "+e.getMessage());}}
    private void shareText(String content,String subject){Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT,subject).putExtra(Intent.EXTRA_TEXT,content);try{startActivity(Intent.createChooser(send,"Share session export"));log("Session export shared as text.");}catch(Exception e){toast("No app can receive the export.");log("Share failed: "+e.getMessage());}}
    private void writeExport(Uri uri){String content=pendingExport;pendingExport=null;if(content==null){toast("Nothing to export.");return;}try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IllegalStateException("no output stream");out.write(content.getBytes(StandardCharsets.UTF_8));toast("Session exported.");log("Session exported to a user-chosen file.");showPage(page);}catch(Exception e){toast("Export failed: "+e.getMessage());log("Export failed: "+e.getMessage());}}
    private String exportFileName(String ext){return "bluetoothailab-session-"+new SimpleDateFormat("yyyyMMdd-HHmmss",Locale.US).format(new Date())+"."+ext;}
    private List<DeviceRow> allDevices(){List<DeviceRow> all=new ArrayList<>(bleDevices.values());all.addAll(classicDevices.values());return all;}
    private String csvCell(String v){if(v==null)return "";if(v.indexOf(',')>=0||v.indexOf('"')>=0||v.indexOf('\n')>=0||v.indexOf('\r')>=0){StringBuilder s=new StringBuilder().append('"');for(int i=0;i<v.length();i++){char c=v.charAt(i);s.append(c);if(c=='"')s.append('"');}return s.append('"').toString();}return v;}
    private String iso(long t){return new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss",Locale.US).format(new Date(t));}
    private String[] splitLog(String e){int i=e.indexOf("  ");return i<0?new String[]{"",e}:new String[]{e.substring(0,i),e.substring(i+2)};}
    private String sessionCsv(){StringBuilder b=new StringBuilder("record_type,source,name,address,rssi_dbm,advertised_services,last_seen,time,message\n");for(DeviceRow d:allDevices())b.append("device").append(',').append(csvCell(d.source)).append(',').append(csvCell(d.name)).append(',').append(csvCell(d.address)).append(',').append(d.rssi==0?"":String.valueOf(d.rssi)).append(',').append(csvCell(d.services)).append(',').append(csvCell(iso(d.seen))).append(",,\n");for(String e:activityLog){String[] p=splitLog(e);b.append("log,,,,,,,").append(csvCell(p[0])).append(',').append(csvCell(p[1])).append('\n');}return b.toString();}
    private String sessionJson(){try{JSONObject root=new JSONObject();root.put("app","Bluetooth AI Lab");root.put("package",getPackageName());root.put("version",appVersion());root.put("exportedAt",iso(System.currentTimeMillis()));JSONArray devices=new JSONArray();for(DeviceRow d:allDevices()){JSONObject o=new JSONObject();o.put("source",d.source);o.put("name",d.name);o.put("address",d.address);if(d.rssi==0)o.put("rssiDbm",JSONObject.NULL);else o.put("rssiDbm",d.rssi);JSONArray services=new JSONArray();if(!d.services.isEmpty())for(String u:d.services.split(", "))services.put(u);o.put("advertisedServices",services);o.put("lastSeen",iso(d.seen));devices.put(o);}root.put("deviceCount",devices.length());root.put("devices",devices);JSONArray entries=new JSONArray();for(String e:activityLog){String[] p=splitLog(e);JSONObject o=new JSONObject();o.put("time",p[0]);o.put("message",p[1]);entries.put(o);}root.put("activityLog",entries);return root.toString(2)+"\n";}catch(JSONException e){log("JSON export failed: "+e.getMessage());return "{}";}}
    private String appVersion(){try{String v=getPackageManager().getPackageInfo(getPackageName(),0).versionName;return v==null?"unknown":v;}catch(Exception e){return "unknown";}}
    private void settings(){heading("SETTINGS & PERMISSIONS");note("Bluetooth AI Lab runs scans only while the app is in use. No background scan service, ads, analytics, cloud API, account, or API key.");card("ANDROID PERMISSIONS","Android 12+ uses Nearby devices (BLUETOOTH_SCAN / CONNECT). Android 6–11 requires foreground location permission for scan results. The app does not request location on Android 12+.",null);card("PERMISSION STATUS",permissionStatusText(),null);card("BLUETOOTH","Adapter: "+(adapter==null?"not available":adapter.isEnabled()?"enabled":"disabled")+"\nBLE rows are actual scan results; Classic rows come from Android discovery; paired rows come from the adapter bond list.",null);addButton("REQUEST BLUETOOTH PERMISSIONS",this::requestBtPermissions);addButton("OPEN APP SETTINGS",this::openAppSettings);addButton("STOP ALL SCANS",()->{stopBle();stopClassic();showPage("Settings");});addButton("DISCONNECT GATT",()->{disconnectGatt();showPage("Settings");});note("Data controls: clear scanner session results on their scanner screens. The activity log is local to this app process.");}
    private void log(String s){activityLog.add(new SimpleDateFormat("HH:mm:ss",Locale.US).format(new Date())+"  "+s);if(activityLog.size()>300)activityLog.remove(0);}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] results){super.onRequestPermissionsResult(requestCode,permissions,results);if(requestCode==REQ_PERMS){boolean ok=true;for(int r:results)if(r!=PackageManager.PERMISSION_GRANTED)ok=false;if(ok)toast("Permission granted.");else if(permissionsBlocked())showPermissionBlocked();else toast("Permission denied. Bluetooth scanning and device details may be unavailable.");showPage(page);}}
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){super.onActivityResult(requestCode,resultCode,data);if(requestCode==REQ_EXPORT_CSV||requestCode==REQ_EXPORT_JSON){if(resultCode==RESULT_OK&&data!=null&&data.getData()!=null)writeExport(data.getData());else{pendingExport=null;toast("Export cancelled.");}}else if(requestCode==REQ_ENABLE){if(resultCode==RESULT_OK)toast("Bluetooth enabled.");else toast("Bluetooth remains disabled.");showPage(page);}}
    @Override protected void onResume(){super.onResume();if(initialized&&"Settings".equals(page))showPage(page);}
    @Override protected void onStop(){super.onStop();if(scanning)stopBle();try{if(adapter!=null&&adapter.isDiscovering())adapter.cancelDiscovery();}catch(SecurityException ignored){}}
    @Override protected void onDestroy(){if(scanning)stopBle();gattOps.clear();gattBusy=false;if(gatt!=null){try{gatt.disconnect();gatt.close();}catch(SecurityException ignored){}gatt=null;}if(classicReceiverRegistered){try{unregisterReceiver(classicReceiver);}catch(Exception ignored){}classicReceiverRegistered=false;}super.onDestroy();}
}
