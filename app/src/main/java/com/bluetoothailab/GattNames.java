package com.bluetoothailab;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Names for the well-known Bluetooth SIG UUIDs, so the app can say "Battery Level" rather than
 * 2a19.
 *
 * <p>The tables carry the SIG's 16-bit assignments for services, characteristics and descriptors,
 * taken from the assigned numbers list (the same data the SIG publishes, so 0x2A5F is PLX Continuous
 * Measurement). A trailing "Characteristic" is dropped from the nine names that carry it, because
 * every characteristic row is one. UUIDs that are not in a table return null and keep their hex: a
 * vendor UUID, or an assigned number this table does not carry, must not be labelled with a guess,
 * or the panel would claim the device exposes something its own interface never said.
 *
 * <p>Anything the SIG assigns a different base for (the 36-character vendor and mesh UUIDs) is not
 * folded in, because {@link #key(String)} only understands the SIG base UUID and a bare 16/32-bit
 * value. Plain Java so this is tested without Android.
 */
public final class GattNames {

    private static final String BASE = "-0000-1000-8000-00805f9b34fb";
    private static final Map<String, String> CHARACTERISTICS = new HashMap<>();
    private static final Map<String, String> SERVICES = new HashMap<>();
    private static final Map<String, String> DESCRIPTORS = new HashMap<>();

    static {
        CHARACTERISTICS.put("1233", "Deprecated Fast Pair Model ID");
        CHARACTERISTICS.put("1234", "Deprecated Fast Pair Key-based Pairing");
        CHARACTERISTICS.put("1235", "Deprecated Fast Pair Passkey");
        CHARACTERISTICS.put("1236", "Deprecated Fast Pair Account Key");
        CHARACTERISTICS.put("1237", "Deprecated Fast Pair Data");
        CHARACTERISTICS.put("1524", "Throughput");
        CHARACTERISTICS.put("2a00", "Device Name");
        CHARACTERISTICS.put("2a01", "Appearance");
        CHARACTERISTICS.put("2a02", "Peripheral Privacy Flag");
        CHARACTERISTICS.put("2a03", "Reconnection Address");
        CHARACTERISTICS.put("2a04", "Peripheral Preferred Connection Parameters");
        CHARACTERISTICS.put("2a05", "Service Changed");
        CHARACTERISTICS.put("2a06", "Alert Level");
        CHARACTERISTICS.put("2a07", "Tx Power Level");
        CHARACTERISTICS.put("2a08", "Date Time");
        CHARACTERISTICS.put("2a09", "Day of Week");
        CHARACTERISTICS.put("2a0a", "Day Date Time");
        CHARACTERISTICS.put("2a0b", "Exact Time 100");
        CHARACTERISTICS.put("2a0c", "Exact Time 256");
        CHARACTERISTICS.put("2a0d", "DST Offset");
        CHARACTERISTICS.put("2a0e", "Time Zone");
        CHARACTERISTICS.put("2a0f", "Local Time Information");
        CHARACTERISTICS.put("2a10", "Secondary Time Zone");
        CHARACTERISTICS.put("2a11", "Time with DST");
        CHARACTERISTICS.put("2a12", "Time Accuracy");
        CHARACTERISTICS.put("2a13", "Time Source");
        CHARACTERISTICS.put("2a14", "Reference Time Information");
        CHARACTERISTICS.put("2a15", "Time Broadcast");
        CHARACTERISTICS.put("2a16", "Time Update Control Point");
        CHARACTERISTICS.put("2a17", "Time Update State");
        CHARACTERISTICS.put("2a18", "Glucose Measurement");
        CHARACTERISTICS.put("2a19", "Battery Level");
        CHARACTERISTICS.put("2a1a", "Battery Power State");
        CHARACTERISTICS.put("2a1b", "Battery Level State");
        CHARACTERISTICS.put("2a1c", "Temperature Measurement");
        CHARACTERISTICS.put("2a1d", "Temperature Type");
        CHARACTERISTICS.put("2a1e", "Intermediate Temperature");
        CHARACTERISTICS.put("2a1f", "Temperature Celsius");
        CHARACTERISTICS.put("2a20", "Temperature Fahrenheit");
        CHARACTERISTICS.put("2a21", "Measurement Interval");
        CHARACTERISTICS.put("2a22", "Boot Keyboard Input Report");
        CHARACTERISTICS.put("2a23", "System ID");
        CHARACTERISTICS.put("2a24", "Model Number String");
        CHARACTERISTICS.put("2a25", "Serial Number String");
        CHARACTERISTICS.put("2a26", "Firmware Revision String");
        CHARACTERISTICS.put("2a27", "Hardware Revision String");
        CHARACTERISTICS.put("2a28", "Software Revision String");
        CHARACTERISTICS.put("2a29", "Manufacturer Name String");
        CHARACTERISTICS.put("2a2a", "IEEE 11073-20601 Regulatory Certification Data List");
        CHARACTERISTICS.put("2a2b", "Current Time");
        CHARACTERISTICS.put("2a2c", "Magnetic Declination");
        CHARACTERISTICS.put("2a2f", "Position 2D");
        CHARACTERISTICS.put("2a30", "Position 3D");
        CHARACTERISTICS.put("2a31", "Scan Refresh");
        CHARACTERISTICS.put("2a32", "Boot Keyboard Output Report");
        CHARACTERISTICS.put("2a33", "Boot Mouse Input Report");
        CHARACTERISTICS.put("2a34", "Glucose Measurement Context");
        CHARACTERISTICS.put("2a35", "Blood Pressure Measurement");
        CHARACTERISTICS.put("2a36", "Intermediate Cuff Pressure");
        CHARACTERISTICS.put("2a37", "Heart Rate Measurement");
        CHARACTERISTICS.put("2a38", "Body Sensor Location");
        CHARACTERISTICS.put("2a39", "Heart Rate Control Point");
        CHARACTERISTICS.put("2a3a", "Removable");
        CHARACTERISTICS.put("2a3b", "Service Required");
        CHARACTERISTICS.put("2a3c", "Scientific Temperature Celsius");
        CHARACTERISTICS.put("2a3d", "String");
        CHARACTERISTICS.put("2a3e", "Network Availability");
        CHARACTERISTICS.put("2a3f", "Alert Status");
        CHARACTERISTICS.put("2a40", "Ringer Control point");
        CHARACTERISTICS.put("2a41", "Ringer Setting");
        CHARACTERISTICS.put("2a42", "Alert Category ID Bit Mask");
        CHARACTERISTICS.put("2a43", "Alert Category ID");
        CHARACTERISTICS.put("2a44", "Alert Notification Control Point");
        CHARACTERISTICS.put("2a45", "Unread Alert Status");
        CHARACTERISTICS.put("2a46", "New Alert");
        CHARACTERISTICS.put("2a47", "Supported New Alert Category");
        CHARACTERISTICS.put("2a48", "Supported Unread Alert Category");
        CHARACTERISTICS.put("2a49", "Blood Pressure Feature");
        CHARACTERISTICS.put("2a4a", "HID Information");
        CHARACTERISTICS.put("2a4b", "Report Map");
        CHARACTERISTICS.put("2a4c", "HID Control Point");
        CHARACTERISTICS.put("2a4d", "Report");
        CHARACTERISTICS.put("2a4e", "Protocol Mode");
        CHARACTERISTICS.put("2a4f", "Scan Interval Window");
        CHARACTERISTICS.put("2a50", "PnP ID");
        CHARACTERISTICS.put("2a51", "Glucose Feature");
        CHARACTERISTICS.put("2a52", "Record Access Control Point");
        CHARACTERISTICS.put("2a53", "RSC Measurement");
        CHARACTERISTICS.put("2a54", "RSC Feature");
        CHARACTERISTICS.put("2a55", "SC Control Point");
        CHARACTERISTICS.put("2a56", "Digital");
        CHARACTERISTICS.put("2a57", "Digital Output");
        CHARACTERISTICS.put("2a58", "Analog");
        CHARACTERISTICS.put("2a59", "Analog Output");
        CHARACTERISTICS.put("2a5a", "Aggregate");
        CHARACTERISTICS.put("2a5b", "CSC Measurement");
        CHARACTERISTICS.put("2a5c", "CSC Feature");
        CHARACTERISTICS.put("2a5d", "Sensor Location");
        CHARACTERISTICS.put("2a5e", "PLX Spot-Check Measurement");
        CHARACTERISTICS.put("2a5f", "PLX Continuous Measurement");
        CHARACTERISTICS.put("2a60", "PLX Features");
        CHARACTERISTICS.put("2a62", "Pulse Oximetry Control Point");
        CHARACTERISTICS.put("2a63", "Cycling Power Measurement");
        CHARACTERISTICS.put("2a64", "Cycling Power Vector");
        CHARACTERISTICS.put("2a65", "Cycling Power Feature");
        CHARACTERISTICS.put("2a66", "Cycling Power Control Point");
        CHARACTERISTICS.put("2a67", "Location and Speed");
        CHARACTERISTICS.put("2a68", "Navigation");
        CHARACTERISTICS.put("2a69", "Position Quality");
        CHARACTERISTICS.put("2a6a", "LN Feature");
        CHARACTERISTICS.put("2a6b", "LN Control Point");
        CHARACTERISTICS.put("2a6c", "Elevation");
        CHARACTERISTICS.put("2a6d", "Pressure");
        CHARACTERISTICS.put("2a6e", "Temperature");
        CHARACTERISTICS.put("2a6f", "Humidity");
        CHARACTERISTICS.put("2a70", "True Wind Speed");
        CHARACTERISTICS.put("2a71", "True Wind Direction");
        CHARACTERISTICS.put("2a72", "Apparent Wind Speed");
        CHARACTERISTICS.put("2a73", "Apparent Wind Direction");
        CHARACTERISTICS.put("2a74", "Gust Factor");
        CHARACTERISTICS.put("2a75", "Pollen Concentration");
        CHARACTERISTICS.put("2a76", "UV Index");
        CHARACTERISTICS.put("2a77", "Irradiance");
        CHARACTERISTICS.put("2a78", "Rainfall");
        CHARACTERISTICS.put("2a79", "Wind Chill");
        CHARACTERISTICS.put("2a7a", "Heat Index");
        CHARACTERISTICS.put("2a7b", "Dew Point");
        CHARACTERISTICS.put("2a7d", "Descriptor Value Changed");
        CHARACTERISTICS.put("2a7e", "Aerobic Heart Rate Lower Limit");
        CHARACTERISTICS.put("2a7f", "Aerobic Threshold");
        CHARACTERISTICS.put("2a80", "Age");
        CHARACTERISTICS.put("2a81", "Anaerobic Heart Rate Lower Limit");
        CHARACTERISTICS.put("2a82", "Anaerobic Heart Rate Upper Limit");
        CHARACTERISTICS.put("2a83", "Anaerobic Threshold");
        CHARACTERISTICS.put("2a84", "Aerobic Heart Rate Upper Limit");
        CHARACTERISTICS.put("2a85", "Date of Birth");
        CHARACTERISTICS.put("2a86", "Date of Threshold Assessment");
        CHARACTERISTICS.put("2a87", "Email Address");
        CHARACTERISTICS.put("2a88", "Fat Burn Heart Rate Lower Limit");
        CHARACTERISTICS.put("2a89", "Fat Burn Heart Rate Upper Limit");
        CHARACTERISTICS.put("2a8a", "First Name");
        CHARACTERISTICS.put("2a8b", "Five Zone Heart Rate Limits");
        CHARACTERISTICS.put("2a8c", "Gender");
        CHARACTERISTICS.put("2a8d", "Heart Rate Max");
        CHARACTERISTICS.put("2a8e", "Height");
        CHARACTERISTICS.put("2a8f", "Hip Circumference");
        CHARACTERISTICS.put("2a90", "Last Name");
        CHARACTERISTICS.put("2a91", "Maximum Recommended Heart Rate");
        CHARACTERISTICS.put("2a92", "Resting Heart Rate");
        CHARACTERISTICS.put("2a93", "Sport Type for Aerobic and Anaerobic Thresholds");
        CHARACTERISTICS.put("2a94", "Three Zone Heart Rate Limits");
        CHARACTERISTICS.put("2a95", "Two Zone Heart Rate Limit");
        CHARACTERISTICS.put("2a96", "VO2 Max");
        CHARACTERISTICS.put("2a97", "Waist Circumference");
        CHARACTERISTICS.put("2a98", "Weight");
        CHARACTERISTICS.put("2a99", "Database Change Increment");
        CHARACTERISTICS.put("2a9a", "User Index");
        CHARACTERISTICS.put("2a9b", "Body Composition Feature");
        CHARACTERISTICS.put("2a9c", "Body Composition Measurement");
        CHARACTERISTICS.put("2a9d", "Weight Measurement");
        CHARACTERISTICS.put("2a9e", "Weight Scale Feature");
        CHARACTERISTICS.put("2a9f", "User Control Point");
        CHARACTERISTICS.put("2aa0", "Magnetic Flux Density - 2D");
        CHARACTERISTICS.put("2aa1", "Magnetic Flux Density - 3D");
        CHARACTERISTICS.put("2aa2", "Language");
        CHARACTERISTICS.put("2aa3", "Barometric Pressure Trend");
        CHARACTERISTICS.put("2aa4", "Bond Management Control Point");
        CHARACTERISTICS.put("2aa5", "Bond Management Features");
        CHARACTERISTICS.put("2aa6", "Central Address Resolution");
        CHARACTERISTICS.put("2aa7", "CGM Measurement");
        CHARACTERISTICS.put("2aa8", "CGM Feature");
        CHARACTERISTICS.put("2aa9", "CGM Status");
        CHARACTERISTICS.put("2aaa", "CGM Session Start Time");
        CHARACTERISTICS.put("2aab", "CGM Session Run Time");
        CHARACTERISTICS.put("2aac", "CGM Specific Ops Control Point");
        CHARACTERISTICS.put("2aad", "Indoor Positioning Configuration");
        CHARACTERISTICS.put("2aae", "Latitude");
        CHARACTERISTICS.put("2aaf", "Longitude");
        CHARACTERISTICS.put("2ab0", "Local North Coordinate");
        CHARACTERISTICS.put("2ab1", "Local East Coordinate");
        CHARACTERISTICS.put("2ab2", "Floor Number");
        CHARACTERISTICS.put("2ab3", "Altitude");
        CHARACTERISTICS.put("2ab4", "Uncertainty");
        CHARACTERISTICS.put("2ab5", "Location Name");
        CHARACTERISTICS.put("2ab6", "URI");
        CHARACTERISTICS.put("2ab7", "HTTP Headers");
        CHARACTERISTICS.put("2ab8", "HTTP Status Code");
        CHARACTERISTICS.put("2ab9", "HTTP Entity Body");
        CHARACTERISTICS.put("2aba", "HTTP Control Point");
        CHARACTERISTICS.put("2abb", "HTTPS Security");
        CHARACTERISTICS.put("2abc", "TDS Control Point");
        CHARACTERISTICS.put("2abd", "OTS Feature");
        CHARACTERISTICS.put("2abe", "Object Name");
        CHARACTERISTICS.put("2abf", "Object Type");
        CHARACTERISTICS.put("2ac0", "Object Size");
        CHARACTERISTICS.put("2ac1", "Object First-Created");
        CHARACTERISTICS.put("2ac2", "Object Last-Modified");
        CHARACTERISTICS.put("2ac3", "Object ID");
        CHARACTERISTICS.put("2ac4", "Object Properties");
        CHARACTERISTICS.put("2ac5", "Object Action Control Point");
        CHARACTERISTICS.put("2ac6", "Object List Control Point");
        CHARACTERISTICS.put("2ac7", "Object List Filter");
        CHARACTERISTICS.put("2ac8", "Object Changed");
        CHARACTERISTICS.put("2ac9", "Resolvable Private Address Only");
        CHARACTERISTICS.put("2acc", "Fitness Machine Feature");
        CHARACTERISTICS.put("2acd", "Treadmill Data");
        CHARACTERISTICS.put("2ace", "Cross Trainer Data");
        CHARACTERISTICS.put("2acf", "Step Climber Data");
        CHARACTERISTICS.put("2ad0", "Stair Climber Data");
        CHARACTERISTICS.put("2ad1", "Rower Data");
        CHARACTERISTICS.put("2ad2", "Indoor Bike Data");
        CHARACTERISTICS.put("2ad3", "Training Status");
        CHARACTERISTICS.put("2ad4", "Supported Speed Range");
        CHARACTERISTICS.put("2ad5", "Supported Inclination Range");
        CHARACTERISTICS.put("2ad6", "Supported Resistance Level Range");
        CHARACTERISTICS.put("2ad7", "Supported Heart Rate Range");
        CHARACTERISTICS.put("2ad8", "Supported Power Range");
        CHARACTERISTICS.put("2ad9", "Fitness Machine Control Point");
        CHARACTERISTICS.put("2ada", "Fitness Machine Status");
        CHARACTERISTICS.put("2adb", "Mesh Provisioning Data In");
        CHARACTERISTICS.put("2adc", "Mesh Provisioning Data Out");
        CHARACTERISTICS.put("2add", "Mesh Proxy Data In");
        CHARACTERISTICS.put("2ade", "Mesh Proxy Data Out");
        CHARACTERISTICS.put("2ae0", "Average Current");
        CHARACTERISTICS.put("2ae1", "Average Voltage");
        CHARACTERISTICS.put("2ae2", "Boolean");
        CHARACTERISTICS.put("2ae3", "Chromatic Distance From Planckian");
        CHARACTERISTICS.put("2ae4", "Chromaticity Coordinates");
        CHARACTERISTICS.put("2ae5", "Chromaticity In CCT And Duv Values");
        CHARACTERISTICS.put("2ae6", "Chromaticity Tolerance");
        CHARACTERISTICS.put("2ae7", "CIE 13.3-1995 Color Rendering Index");
        CHARACTERISTICS.put("2ae8", "Coefficient");
        CHARACTERISTICS.put("2ae9", "Correlated Color Temperature");
        CHARACTERISTICS.put("2aea", "Count 16");
        CHARACTERISTICS.put("2aeb", "Count 24");
        CHARACTERISTICS.put("2aec", "Country Code");
        CHARACTERISTICS.put("2aed", "Date UTC");
        CHARACTERISTICS.put("2aee", "Electric Current");
        CHARACTERISTICS.put("2aef", "Electric Current Range");
        CHARACTERISTICS.put("2af0", "Electric Current Specification");
        CHARACTERISTICS.put("2af1", "Electric Current Statistics");
        CHARACTERISTICS.put("2af2", "Energy");
        CHARACTERISTICS.put("2af3", "Energy In A Period Of Day");
        CHARACTERISTICS.put("2af4", "Event Statistics");
        CHARACTERISTICS.put("2af5", "Fixed String 16");
        CHARACTERISTICS.put("2af6", "Fixed String 24");
        CHARACTERISTICS.put("2af7", "Fixed String 36");
        CHARACTERISTICS.put("2af8", "Fixed String 8");
        CHARACTERISTICS.put("2af9", "Generic Level");
        CHARACTERISTICS.put("2afa", "Global Trade Item Number");
        CHARACTERISTICS.put("2afb", "Illuminance");
        CHARACTERISTICS.put("2afc", "Luminous Efficacy");
        CHARACTERISTICS.put("2afd", "Luminous Energy");
        CHARACTERISTICS.put("2afe", "Luminous Exposure");
        CHARACTERISTICS.put("2aff", "Luminous Flux");
        CHARACTERISTICS.put("2b00", "Luminous Flux Range");
        CHARACTERISTICS.put("2b01", "Luminous Intensity");
        CHARACTERISTICS.put("2b02", "B02 Mass Flow");
        CHARACTERISTICS.put("2b03", "Perceived Lightness");
        CHARACTERISTICS.put("2b04", "Percentage 8");
        CHARACTERISTICS.put("2b05", "Power");
        CHARACTERISTICS.put("2b06", "Power Specification");
        CHARACTERISTICS.put("2b07", "Relative Runtime In A Current Range");
        CHARACTERISTICS.put("2b08", "Relative Runtime In A Generic Level Range");
        CHARACTERISTICS.put("2b09", "Relative Value In A Voltage Range");
        CHARACTERISTICS.put("2b0a", "Relative Value In An Illuminance Range");
        CHARACTERISTICS.put("2b0b", "Relative Value In A Period Of Day");
        CHARACTERISTICS.put("2b0c", "Relative Value In A Temperature Range");
        CHARACTERISTICS.put("2b0d", "Temperature 8");
        CHARACTERISTICS.put("2b0e", "Temperature 8 In A Period Of Day");
        CHARACTERISTICS.put("2b0f", "Temperature 8 Statistics");
        CHARACTERISTICS.put("2b10", "Temperature Range");
        CHARACTERISTICS.put("2b11", "Temperature Statistics");
        CHARACTERISTICS.put("2b12", "Time Decihour 8");
        CHARACTERISTICS.put("2b13", "Time Exponential 8");
        CHARACTERISTICS.put("2b14", "Time Hour 24");
        CHARACTERISTICS.put("2b15", "Time Millisecond 24");
        CHARACTERISTICS.put("2b16", "Time Second 16");
        CHARACTERISTICS.put("2b17", "Time Second 8");
        CHARACTERISTICS.put("2b18", "Voltage");
        CHARACTERISTICS.put("2b19", "Voltage Specification");
        CHARACTERISTICS.put("2b1a", "Voltage Statistics");
        CHARACTERISTICS.put("2b1b", "Volume Flow");
        CHARACTERISTICS.put("2b1c", "Chromaticity Coordinate");
        CHARACTERISTICS.put("2b1d", "RC Feature");
        CHARACTERISTICS.put("2b1e", "RC Settings");
        CHARACTERISTICS.put("2b1f", "Reconnection Configuration Control Point");
        CHARACTERISTICS.put("2b20", "IDD Status Changed");
        CHARACTERISTICS.put("2b21", "IDD Status");
        CHARACTERISTICS.put("2b22", "IDD Annunciation Status");
        CHARACTERISTICS.put("2b23", "IDD Features");
        CHARACTERISTICS.put("2b24", "IDD Status Reader Control Point");
        CHARACTERISTICS.put("2b25", "IDD Command Control Point");
        CHARACTERISTICS.put("2b26", "IDD Command Data");
        CHARACTERISTICS.put("2b27", "IDD Record Access Control Point");
        CHARACTERISTICS.put("2b28", "IDD History Data");
        CHARACTERISTICS.put("2b29", "Client Supported Features");
        CHARACTERISTICS.put("2b2a", "Database Hash");
        CHARACTERISTICS.put("2b2b", "BSS Control Point");
        CHARACTERISTICS.put("2b2c", "BSS Response");
        CHARACTERISTICS.put("2b2d", "Emergency ID");
        CHARACTERISTICS.put("2b2e", "Emergency Text");
        CHARACTERISTICS.put("2b34", "Enhanced Blood Pressure Measurement");
        CHARACTERISTICS.put("2b35", "Enhanced Intermediate Cuff Pressure");
        CHARACTERISTICS.put("2b36", "Blood Pressure Record");
        CHARACTERISTICS.put("2b38", "BR-EDR Handover Data");
        CHARACTERISTICS.put("2b39", "Bluetooth SIG Data");
        CHARACTERISTICS.put("2b3a", "Server Supported Features");
        CHARACTERISTICS.put("2b3b", "Physical Activity Monitor Features");
        CHARACTERISTICS.put("2b3c", "General Activity Instantaneous Data");
        CHARACTERISTICS.put("2b3d", "General Activity Summary Data");
        CHARACTERISTICS.put("2b3e", "CardioRespiratory Activity Instantaneous Data");
        CHARACTERISTICS.put("2b3f", "CardioRespiratory Activity Summary Data");
        CHARACTERISTICS.put("2b40", "Step Counter Activity Summary Data");
        CHARACTERISTICS.put("2b41", "Sleep Activity Instantaneous Data");
        CHARACTERISTICS.put("2b42", "Sleep Activity Summary Data");
        CHARACTERISTICS.put("2b43", "Physical Activity Monitor Control Point");
        CHARACTERISTICS.put("2b44", "Activity Current Session");
        CHARACTERISTICS.put("2b45", "Physical Activity Session Descriptor");
        CHARACTERISTICS.put("2b46", "Preferred Units");
        CHARACTERISTICS.put("2b47", "High Resolution Height");
        CHARACTERISTICS.put("2b48", "Middle Name");
        CHARACTERISTICS.put("2b49", "Stride Length");
        CHARACTERISTICS.put("2b4a", "Handedness");
        CHARACTERISTICS.put("2b4b", "Device Wearing Position");
        CHARACTERISTICS.put("2b4c", "Four Zone Heart Rate Limits");
        CHARACTERISTICS.put("2b4d", "High Intensity Exercise Threshold");
        CHARACTERISTICS.put("2b4e", "Activity Goal");
        CHARACTERISTICS.put("2b4f", "Sedentary Interval Notification");
        CHARACTERISTICS.put("2b50", "Caloric Intake");
        CHARACTERISTICS.put("2b51", "TMAP Role");
        CHARACTERISTICS.put("2b77", "Audio Input State");
        CHARACTERISTICS.put("2b78", "Gain Settings Attribute");
        CHARACTERISTICS.put("2b79", "Audio Input Type");
        CHARACTERISTICS.put("2b7a", "Audio Input Status");
        CHARACTERISTICS.put("2b7b", "Audio Input Control Point");
        CHARACTERISTICS.put("2b7c", "Audio Input Description");
        CHARACTERISTICS.put("2b7d", "Volume State");
        CHARACTERISTICS.put("2b7e", "Volume Control Point");
        CHARACTERISTICS.put("2b7f", "Volume Flags");
        CHARACTERISTICS.put("2b80", "Volume Offset State");
        CHARACTERISTICS.put("2b81", "Audio Location");
        CHARACTERISTICS.put("2b82", "Volume Offset Control Point");
        CHARACTERISTICS.put("2b83", "Audio Output Description");
        CHARACTERISTICS.put("2b84", "Set Identity Resolving Key");
        CHARACTERISTICS.put("2b85", "Coordinated Set Size");
        CHARACTERISTICS.put("2b86", "Set Member Lock");
        CHARACTERISTICS.put("2b87", "Set Member Rank");
        CHARACTERISTICS.put("2b8c", "Carbon Dioxide Concentration");
        CHARACTERISTICS.put("2b8e", "Device Time Feature");
        CHARACTERISTICS.put("2b8f", "Device Time Parameters");
        CHARACTERISTICS.put("2b90", "Device Time");
        CHARACTERISTICS.put("2b91", "Device Time Control Point");
        CHARACTERISTICS.put("2b92", "Time Change Log Data");
        CHARACTERISTICS.put("2b93", "Media Player Name");
        CHARACTERISTICS.put("2b94", "Media Player Icon Object ID");
        CHARACTERISTICS.put("2b95", "Media Player Icon URL");
        CHARACTERISTICS.put("2b96", "Track Changed");
        CHARACTERISTICS.put("2b97", "Track Title");
        CHARACTERISTICS.put("2b98", "Track Duration");
        CHARACTERISTICS.put("2b99", "Track Position");
        CHARACTERISTICS.put("2b9a", "Playback Speed");
        CHARACTERISTICS.put("2b9b", "Seeking Speed");
        CHARACTERISTICS.put("2b9c", "Current Track Segments Object ID");
        CHARACTERISTICS.put("2b9d", "Current Track Object ID");
        CHARACTERISTICS.put("2b9e", "Next Track Object ID");
        CHARACTERISTICS.put("2b9f", "Parent Group Object ID");
        CHARACTERISTICS.put("2ba0", "Current Group Object ID");
        CHARACTERISTICS.put("2ba1", "Playing Order");
        CHARACTERISTICS.put("2ba2", "Playing Orders Supported");
        CHARACTERISTICS.put("2ba3", "Media State");
        CHARACTERISTICS.put("2ba4", "Media Control Point");
        CHARACTERISTICS.put("2ba5", "Media Control Point Opcodes Supported");
        CHARACTERISTICS.put("2ba6", "Search Results Object ID");
        CHARACTERISTICS.put("2ba7", "Search Control Point");
        CHARACTERISTICS.put("2ba9", "Media Player Icon Object Type");
        CHARACTERISTICS.put("2baa", "Track Segments Object Type");
        CHARACTERISTICS.put("2bab", "Track Object Type");
        CHARACTERISTICS.put("2bac", "Group Object Type");
        CHARACTERISTICS.put("2bad", "Constant Tone Extension Enable");
        CHARACTERISTICS.put("2bae", "Advertising Constant Tone Extension Minimum Length");
        CHARACTERISTICS.put("2baf", "Advertising Constant Tone Extension Minimum Transmit Count");
        CHARACTERISTICS.put("2bb0", "Advertising Constant Tone Extension Transmit Duration");
        CHARACTERISTICS.put("2bb1", "Advertising Constant Tone Extension Interval");
        CHARACTERISTICS.put("2bb2", "Advertising Constant Tone Extension PHY");
        CHARACTERISTICS.put("2bb3", "Bearer Provider Name");
        CHARACTERISTICS.put("2bb4", "Bearer UCI");
        CHARACTERISTICS.put("2bb5", "Bearer Technology");
        CHARACTERISTICS.put("2bb6", "Bearer URI Schemes Supported List");
        CHARACTERISTICS.put("2bb7", "Bearer Signal Strength");
        CHARACTERISTICS.put("2bb8", "Bearer Signal Strength Reporting Interval");
        CHARACTERISTICS.put("2bb9", "Bearer List Current Calls");
        CHARACTERISTICS.put("2bba", "Content Control ID");
        CHARACTERISTICS.put("2bbb", "Status Flags");
        CHARACTERISTICS.put("2bbc", "Incoming Call Target Bearer URI");
        CHARACTERISTICS.put("2bbd", "Call State");
        CHARACTERISTICS.put("2bbe", "Call Control Point");
        CHARACTERISTICS.put("2bbf", "Call Control Point Optional Opcodes");
        CHARACTERISTICS.put("2bc0", "Termination Reason");
        CHARACTERISTICS.put("2bc1", "Incoming Call");
        CHARACTERISTICS.put("2bc2", "Call Friendly Name");
        CHARACTERISTICS.put("2bc3", "Mute");
        CHARACTERISTICS.put("2bc4", "Sink ASE");
        CHARACTERISTICS.put("2bc5", "Source ASE");
        CHARACTERISTICS.put("2bc6", "ASE Control Point");
        CHARACTERISTICS.put("2bc7", "Broadcast Audio Scan Control Point");
        CHARACTERISTICS.put("2bc8", "Broadcast Receive State");
        CHARACTERISTICS.put("2bc9", "Sink PAC");
        CHARACTERISTICS.put("2bca", "Sink Audio Locations");
        CHARACTERISTICS.put("2bcb", "Source PAC");
        CHARACTERISTICS.put("2bcc", "Source Audio Locations");
        CHARACTERISTICS.put("2bcd", "Available Audio Contexts");
        CHARACTERISTICS.put("2bce", "Supported Audio Contexts");
        CHARACTERISTICS.put("2bcf", "Ammonia Concentration");
        CHARACTERISTICS.put("2bd0", "Carbon Monoxide Concentration");
        CHARACTERISTICS.put("2bd1", "Methane Concentration");
        CHARACTERISTICS.put("2bd2", "Nitrogen Dioxide Concentration");
        CHARACTERISTICS.put("2bd3", "Non-Methane Volatile Organic Compounds Concentration");
        CHARACTERISTICS.put("2bd4", "Ozone Concentration");
        CHARACTERISTICS.put("2bd5", "Particulate Matter - PM1 Concentration");
        CHARACTERISTICS.put("2bd6", "Particulate Matter - PM2.5 Concentration");
        CHARACTERISTICS.put("2bd7", "Particulate Matter - PM10 Concentration");
        CHARACTERISTICS.put("2bd8", "Sulfur Dioxide Concentration");
        CHARACTERISTICS.put("2bd9", "Sulfur Hexafluoride Concentration");
        CHARACTERISTICS.put("2bda", "Hearing Aid Features");
        CHARACTERISTICS.put("2bdb", "Hearing Aid Preset Control Point");
        CHARACTERISTICS.put("2bdc", "Active Preset Index");
        CHARACTERISTICS.put("2bdd", "Stored Health Observations");
        CHARACTERISTICS.put("2bde", "Fixed String 64");
        CHARACTERISTICS.put("2bdf", "High Temperature");
        CHARACTERISTICS.put("2be0", "High Voltage");
        CHARACTERISTICS.put("2be1", "Light Distribution");
        CHARACTERISTICS.put("2be2", "Light Output");
        CHARACTERISTICS.put("2be3", "Light Source Type");
        CHARACTERISTICS.put("2be4", "Noise");
        CHARACTERISTICS.put("2be5", "Relative Runtime in a Correlated Color Temperature Range");
        CHARACTERISTICS.put("2be6", "Time Second 32");
        CHARACTERISTICS.put("2be7", "VOC Concentration");
        CHARACTERISTICS.put("2be8", "Voltage Frequency");
        CHARACTERISTICS.put("2be9", "Battery Critical Status");
        CHARACTERISTICS.put("2bea", "Battery Health Status");
        CHARACTERISTICS.put("2beb", "Battery Health Information");
        CHARACTERISTICS.put("2bec", "Battery Information");
        CHARACTERISTICS.put("2bed", "Battery Level Status");
        CHARACTERISTICS.put("2bee", "Battery Time Status");
        CHARACTERISTICS.put("2bef", "Estimated Service Date");
        CHARACTERISTICS.put("2bf0", "Battery Energy Status");
        CHARACTERISTICS.put("2bf1", "Observation Schedule Changed");
        CHARACTERISTICS.put("2bf2", "Current Elapsed Time");
        CHARACTERISTICS.put("2bf3", "Health Sensor Features");
        CHARACTERISTICS.put("2bf4", "GHS Control Point");
        CHARACTERISTICS.put("2bf5", "LE GATT Security Levels");
        CHARACTERISTICS.put("2bf6", "ESL Address");
        CHARACTERISTICS.put("2bf7", "AP Sync Key Material");
        CHARACTERISTICS.put("2bf8", "ESL Response Key Material");
        CHARACTERISTICS.put("2bf9", "ESL Current Absolute Time");
        CHARACTERISTICS.put("2bfa", "ESL Display Information");
        CHARACTERISTICS.put("2bfb", "ESL Image Information");
        CHARACTERISTICS.put("2bfc", "ESL Sensor Information");
        CHARACTERISTICS.put("2bfd", "ESL LED Information");
        CHARACTERISTICS.put("2bfe", "ESL Control Point");
        CHARACTERISTICS.put("2bff", "UDI for Medical Devices");
        CHARACTERISTICS.put("2c00", "GMAP Role");
        CHARACTERISTICS.put("2c01", "UGG Features");
        CHARACTERISTICS.put("2c02", "UGT Features");
        CHARACTERISTICS.put("2c03", "BGS Features");
        CHARACTERISTICS.put("2c04", "BGR Features");
        CHARACTERISTICS.put("2c05", "Percentage 8 Steps");
        CHARACTERISTICS.put("2c14", "RAS Features");
        CHARACTERISTICS.put("2c15", "Real-time Ranging Data");
        CHARACTERISTICS.put("2c16", "On-demand Ranging Data");
        CHARACTERISTICS.put("2c17", "RAS Control Point");
        CHARACTERISTICS.put("2c18", "Ranging Data Ready");
        CHARACTERISTICS.put("2c19", "Ranging Data Overwritten");
        CHARACTERISTICS.put("2c3b", "Tire Pressure");
        CHARACTERISTICS.put("2c3c", "Tire Temperature");
        CHARACTERISTICS.put("2c3d", "Tire Acceleration");
        CHARACTERISTICS.put("2c3e", "TPMS Properties");
        CHARACTERISTICS.put("2c3f", "TPMS Duty Cycle");
        CHARACTERISTICS.put("2c40", "TPMS Position");
        CHARACTERISTICS.put("2c41", "TPMS Signing Key");

        SERVICES.put("1800", "Generic Access");
        SERVICES.put("1801", "Generic Attribute");
        SERVICES.put("1802", "Immediate Alert");
        SERVICES.put("1803", "Link Loss");
        SERVICES.put("1804", "Tx Power");
        SERVICES.put("1805", "Current Time Service");
        SERVICES.put("1806", "Reference Time Update Service");
        SERVICES.put("1807", "Next DST Change Service");
        SERVICES.put("1808", "Glucose");
        SERVICES.put("1809", "Health Thermometer");
        SERVICES.put("180a", "Device Information");
        SERVICES.put("180d", "Heart Rate");
        SERVICES.put("180e", "Phone Alert Status Service");
        SERVICES.put("180f", "Battery Service");
        SERVICES.put("1810", "Blood Pressure");
        SERVICES.put("1811", "Alert Notification Service");
        SERVICES.put("1812", "Human Interface Device");
        SERVICES.put("1813", "Scan Parameters");
        SERVICES.put("1814", "Running Speed and Cadence");
        SERVICES.put("1815", "Automation IO");
        SERVICES.put("1816", "Cycling Speed and Cadence");
        SERVICES.put("1818", "Cycling Power");
        SERVICES.put("1819", "Location and Navigation");
        SERVICES.put("181a", "Environmental Sensing");
        SERVICES.put("181b", "Body Composition");
        SERVICES.put("181c", "User Data");
        SERVICES.put("181d", "Weight Scale");
        SERVICES.put("181e", "Bond Management Service");
        SERVICES.put("181f", "Continuous Glucose Monitoring");
        SERVICES.put("1820", "Internet Protocol Support Service");
        SERVICES.put("1821", "Indoor Positioning");
        SERVICES.put("1822", "Pulse Oximeter Service");
        SERVICES.put("1823", "HTTP Proxy");
        SERVICES.put("1824", "Transport Discovery");
        SERVICES.put("1825", "Object Transfer Service");
        SERVICES.put("1826", "Fitness Machine");
        SERVICES.put("1827", "Mesh Provisioning Service");
        SERVICES.put("1828", "Mesh Proxy Service");
        SERVICES.put("1829", "Reconnection Configuration");
        SERVICES.put("183a", "Insulin Delivery");
        SERVICES.put("183b", "Binary Sensor");
        SERVICES.put("183c", "Emergency Configuration");
        SERVICES.put("183e", "Physical Activity Monitor");
        SERVICES.put("1843", "Audio Input Control");
        SERVICES.put("1844", "Volume Control");
        SERVICES.put("1845", "Volume Offset Control");
        SERVICES.put("1846", "Coordinated Set Identification");
        SERVICES.put("1847", "Device Time");
        SERVICES.put("1848", "Media Control");
        SERVICES.put("1849", "Generic Media Control");
        SERVICES.put("184a", "Constant Tone Extension");
        SERVICES.put("184b", "Telephone Bearer");
        SERVICES.put("184c", "Generic Telephone Bearer");
        SERVICES.put("184d", "Microphone Control");
        SERVICES.put("184e", "Audio Stream Control");
        SERVICES.put("184f", "Broadcast Audio Scan");
        SERVICES.put("1850", "Published Audio Capabilities");
        SERVICES.put("1851", "Basic Audio Announcement");
        SERVICES.put("1852", "Broadcast Audio Announcement");
        SERVICES.put("1853", "Common Audio");
        SERVICES.put("1854", "Hearing Access");
        SERVICES.put("1855", "Telephony and Media Audio");
        SERVICES.put("1856", "Public Broadcast Announcement");
        SERVICES.put("1857", "Electronic Shelf Label");
        SERVICES.put("1858", "Gaming Audio");
        SERVICES.put("1859", "Mesh Proxy Solicitation");
        SERVICES.put("185b", "Ranging Service (RAS)");
        SERVICES.put("1860", "Tire Pressure Monitoring System Service");
        SERVICES.put("fcb2", "Location Enabled Advertisement Service");
        SERVICES.put("fd0d", "Blecon Advertising Service");
        SERVICES.put("fd6f", "Exposure Notification Service");
        SERVICES.put("fe0f", "Signify Netherlands B.V. (formerly Philips Lighting) Service");
        SERVICES.put("fe2c", "Fast Pair Service");
        SERVICES.put("fe59", "Secure DFU Service");
        SERVICES.put("feaa", "Eddystone");
        SERVICES.put("febb", "File Transfer Service by Adafruit");

        DESCRIPTORS.put("2900", "Characteristic Extended Properties");
        DESCRIPTORS.put("2901", "Characteristic User Descriptor");
        DESCRIPTORS.put("2902", "Client Characteristic Configuration");
        DESCRIPTORS.put("2903", "Server Characteristic Configuration");
        DESCRIPTORS.put("2904", "Characteristic Presentation Format");
        DESCRIPTORS.put("2905", "Characteristic Aggregate Format");
        DESCRIPTORS.put("2906", "Valid Range");
        DESCRIPTORS.put("2907", "External Report Reference");
        DESCRIPTORS.put("2908", "Report Reference");
        DESCRIPTORS.put("2909", "Number of Digitals");
        DESCRIPTORS.put("290a", "Value Trigger Setting");
        DESCRIPTORS.put("290b", "Environmental Sensing Configuration");
        DESCRIPTORS.put("290c", "Environmental Sensing Measurement");
        DESCRIPTORS.put("290d", "Environmental Sensing Trigger Setting");
        DESCRIPTORS.put("290e", "Time Trigger Setting");
        DESCRIPTORS.put("290f", "Complete BR-EDR Transport Block Data");
        DESCRIPTORS.put("2910", "Observation Schedule");
        DESCRIPTORS.put("2911", "Valid Range and Accuracy");
    }

    private GattNames() {
    }

    /** The whole characteristic table, for tests that check every entry rather than a sample. */
    static Map<String, String> characteristics() {
        return java.util.Collections.unmodifiableMap(new HashMap<>(CHARACTERISTICS));
    }

    /** The whole service table, for tests. */
    static Map<String, String> services() {
        return java.util.Collections.unmodifiableMap(new HashMap<>(SERVICES));
    }

    /** The whole descriptor table, for tests. */
    static Map<String, String> descriptors() {
        return java.util.Collections.unmodifiableMap(new HashMap<>(DESCRIPTORS));
    }

    /**
     * The 4- or 8-hex form of a SIG UUID, or the first eight characters of anything else.
     * Returns "?" for a null UUID.
     */
    public static String shortForm(String uuid) {
        String key = key(uuid);
        if (key != null) {
            return key;
        }
        if (uuid == null) {
            return "?";
        }
        return uuid.length() > 8 ? uuid.substring(0, 8) : uuid;
    }

    /** The standard characteristic name, or null when the UUID is not one of the curated ones. */
    public static String characteristicName(String uuid) {
        String key = key(uuid);
        return key == null ? null : CHARACTERISTICS.get(key);
    }

    /** The standard service name, or null when the UUID is not one of the curated ones. */
    public static String serviceName(String uuid) {
        String key = key(uuid);
        return key == null ? null : SERVICES.get(key);
    }

    /** A characteristic as the app labels it: its standard name, else its short form. */
    public static String characteristicLabel(String uuid) {
        String name = characteristicName(uuid);
        return name != null ? name : shortForm(uuid);
    }

    /** A descriptor as the app labels it: "Client Characteristic Configuration · 2902", else its UUID. */
    public static String descriptorLabel(String uuid) {
        String name = descriptorName(uuid);
        return name != null ? name + " · " + shortForm(uuid) : String.valueOf(uuid);
    }

    /** A service heading's text: "BATTERY SERVICE · 180f", else "SERVICE" and the short form. */
    public static String serviceHeading(String uuid) {
        String name = serviceName(uuid);
        if (name == null) {
            return "SERVICE · " + shortForm(uuid);
        }
        String upper = name.toUpperCase(Locale.ROOT);
        // The SIG already calls 19 of these "... Service"; appending another would read "SERVICE SERVICE".
        return (upper.endsWith(" SERVICE") ? upper : upper + " SERVICE") + " · " + shortForm(uuid);
    }

    /** The standard descriptor name, or null when the UUID is not one of the curated ones. */
    public static String descriptorName(String uuid) {
        String key = key(uuid);
        return key == null ? null : DESCRIPTORS.get(key);
    }

    /** One entry in the offline reference: what it is, its short UUID and its SIG name. */
    public static final class Entry {
        public final String kind;
        public final String uuid;
        public final String name;

        public Entry(String kind, String uuid, String name) {
            this.kind = kind;
            this.uuid = uuid;
            this.name = name;
        }

        public String describe() {
            return kind + " · " + uuid + " · " + name;
        }
    }

    /**
     * Searches the curated tables by name or short UUID, best match first. Used by the Assistant's
     * offline reference; a blank query returns nothing rather than the whole table.
     */
    public static List<Entry> search(String query, int limit) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (q.startsWith("0x")) {
            q = q.substring(2);
        }
        List<Entry> found = new ArrayList<>();
        if (q.isEmpty()) {
            return found;
        }
        collect(found, SERVICES, "SERVICE", q);
        collect(found, CHARACTERISTICS, "CHARACTERISTIC", q);
        collect(found, DESCRIPTORS, "DESCRIPTOR", q);
        final String needle = q;
        Collections.sort(found, new Comparator<Entry>() {
            @Override
            public int compare(Entry a, Entry b) {
                int byScore = Integer.compare(score(a, needle), score(b, needle));
                if (byScore != 0) {
                    return byScore;
                }
                int byKind = Integer.compare(kindOrder(a.kind), kindOrder(b.kind));
                return byKind != 0 ? byKind : a.uuid.compareTo(b.uuid);
            }
        });
        int max = limit <= 0 ? 20 : limit;
        return new ArrayList<>(found.subList(0, Math.min(max, found.size())));
    }

    private static void collect(List<Entry> out, Map<String, String> table, String kind, String query) {
        for (Map.Entry<String, String> row : table.entrySet()) {
            if (row.getKey().startsWith(query) || row.getValue().toLowerCase(Locale.ROOT).contains(query)) {
                out.add(new Entry(kind, row.getKey(), row.getValue()));
            }
        }
    }

    private static int score(Entry entry, String query) {
        if (entry.uuid.equals(query)) {
            return 0;
        }
        if (entry.uuid.startsWith(query)) {
            return 1;
        }
        if (entry.name.toLowerCase(Locale.ROOT).startsWith(query)) {
            return 2;
        }
        return 3;
    }

    private static int kindOrder(String kind) {
        if ("SERVICE".equals(kind)) {
            return 0;
        }
        return "CHARACTERISTIC".equals(kind) ? 1 : 2;
    }

    private static String key(String uuid) {
        if (uuid == null) {
            return null;
        }
        String lower = uuid.trim().toLowerCase(Locale.ROOT);
        String shortHex;
        if (lower.endsWith(BASE)) {
            shortHex = lower.substring(0, lower.length() - BASE.length());
        } else {
            shortHex = lower;
        }
        if (shortHex.length() == 8 && shortHex.startsWith("0000")) {
            shortHex = shortHex.substring(4);
        }
        if ((shortHex.length() != 4 && shortHex.length() != 8) || !isHex(shortHex)) {
            return null;
        }
        return shortHex;
    }

    private static boolean isHex(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'))) {
                return false;
            }
        }
        return true;
    }
}
