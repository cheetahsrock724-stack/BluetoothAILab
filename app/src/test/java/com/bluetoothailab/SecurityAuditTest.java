package com.bluetoothailab;

import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGattCharacteristic;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SecurityAuditTest {

    private static final int WRITE = BluetoothGattCharacteristic.PROPERTY_WRITE;
    private static final int WRITE_NO_RESPONSE = BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE;
    private static final int READ = BluetoothGattCharacteristic.PROPERTY_READ;
    private static final int PERM_READ = BluetoothGattCharacteristic.PERMISSION_READ;
    private static final int PERM_WRITE = BluetoothGattCharacteristic.PERMISSION_WRITE;
    private static final int PERM_WRITE_MITM = BluetoothGattCharacteristic.PERMISSION_WRITE_ENCRYPTED_MITM;
    private static final String BATTERY = "0000180f-0000-1000-8000-00805f9b34fb";
    private static final String BATTERY_LEVEL = "00002a19-0000-1000-8000-00805f9b34fb";
    private static final String DEVICE_INFO = "0000180a-0000-1000-8000-00805f9b34fb";
    private static final String SERIAL = "00002a25-0000-1000-8000-00805f9b34fb";
    private static final String HEART_RATE = "0000180d-0000-1000-8000-00805f9b34fb";
    private static final String HEART_RATE_CONTROL = "00002a39-0000-1000-8000-00805f9b34fb";
    private static final String VENDOR = "0000fe9f-0000-1000-8000-00805f9b34fb";

    @Test
    public void unbondedWritableControlIsMediumWithEvidence() {
        SecurityAudit.Report report = audit(false, false, true,
                service(BATTERY, characteristic(BATTERY_LEVEL, READ | WRITE, PERM_WRITE)));
        assertTrue(has(report, SecurityAudit.Code.UNBONDED_WRITE));
        SecurityAudit.Finding finding = finding(report, SecurityAudit.Code.UNBONDED_WRITE);
        assertEquals(SecurityAudit.Severity.MEDIUM, finding.severity);
        assertTrue(finding.evidence.contains("Battery Level"));
        assertTrue(finding.evidence.contains("2a19"));
        assertTrue(finding.evidence.contains("props READ|WRITE"));
        assertTrue(finding.evidence.contains("perms WRITE"));
        assertEquals(SecurityAudit.Posture.ATTENTION, report.posture);
        assertEquals(1, report.writableCount);
    }

    @Test
    public void writableIdentityWithoutBondIsHigh() {
        SecurityAudit.Report report = audit(false, false, true,
                service(DEVICE_INFO, characteristic(SERIAL, READ | WRITE, PERM_WRITE)));
        SecurityAudit.Finding finding = finding(report, SecurityAudit.Code.WRITABLE_IDENTITY);
        assertEquals(SecurityAudit.Severity.HIGH, finding.severity);
        assertTrue(finding.evidence.contains("Serial Number"));
        assertTrue(finding.evidence.contains("perms WRITE"));
        assertEquals(SecurityAudit.Posture.EXPOSED, report.posture);
        assertTrue(!has(report, SecurityAudit.Code.UNBONDED_WRITE));
    }

    @Test
    public void writableClinicalControlWithoutBondIsHigh() {
        SecurityAudit.Report report = audit(false, false, true,
                service(HEART_RATE, characteristic(HEART_RATE_CONTROL, WRITE, PERM_WRITE)));
        assertEquals(SecurityAudit.Severity.HIGH,
                finding(report, SecurityAudit.Code.CLINICAL_WRITE).severity);
        assertEquals(SecurityAudit.Severity.LOW,
                finding(report, SecurityAudit.Code.SENSITIVE_SERVICE).severity);
        assertEquals(SecurityAudit.Posture.EXPOSED, report.posture);
    }

    @Test
    public void mitmProtectedIdentityIsMediumEvenWithoutBond() {
        SecurityAudit.Report report = audit(false, false, true,
                service(DEVICE_INFO, characteristic(SERIAL, READ | WRITE, PERM_WRITE_MITM)));
        assertEquals(SecurityAudit.Severity.MEDIUM,
                finding(report, SecurityAudit.Code.WRITABLE_IDENTITY).severity);
        assertFalse(has(report, SecurityAudit.Code.UNBONDED_WRITE));
        assertEquals(SecurityAudit.Posture.ATTENTION, report.posture);
    }

    @Test
    public void bondedPlainWriteIsUnauthenticated() {
        SecurityAudit.Report report = audit(true, false, true,
                service(BATTERY, characteristic(BATTERY_LEVEL, WRITE, PERM_WRITE)));
        SecurityAudit.Finding finding = finding(report, SecurityAudit.Code.UNAUTHENTICATED_WRITE);
        assertEquals(SecurityAudit.Severity.MEDIUM, finding.severity);
        assertTrue(finding.evidence.contains("perms WRITE"));
        assertEquals(SecurityAudit.Posture.ATTENTION, report.posture);
    }

    @Test
    public void readOnlyKnownDeviceHasNoFindings() {
        SecurityAudit.Report report = audit(true, true, true,
                service(BATTERY, characteristic(BATTERY_LEVEL, READ, PERM_READ)));
        assertTrue("expected a clean report, got " + report.findings,
                report.findings.isEmpty());
        assertEquals(0, report.writableCount);
        assertEquals(1, report.serviceCount);
        assertEquals(1, report.characteristicCount);
        assertEquals(SecurityAudit.Posture.CLEAR, report.posture);
    }

    @Test
    public void noGattIsIncompleteNotClear() {
        SecurityAudit.Report report = audit(false, false, false);
        assertEquals(SecurityAudit.Severity.INFO,
                finding(report, SecurityAudit.Code.NO_GATT_COVERAGE).severity);
        assertEquals(SecurityAudit.Posture.INCOMPLETE, report.posture);
    }

    @Test
    public void classicAuditIsExplicitlyLimited() {
        SecurityAudit.Device device = new SecurityAudit.Device("Paired Keyboard", "18:00:2D:11:22:33",
                "CLASSIC", BluetoothDevice.BOND_BONDED, true, false,
                Collections.<SecurityAudit.Service>emptyList());
        SecurityAudit.Report report = SecurityAudit.audit(device);
        assertTrue(has(report, SecurityAudit.Code.CLASSIC_LIMITED));
        assertFalse(has(report, SecurityAudit.Code.NO_GATT_COVERAGE));
        assertEquals(SecurityAudit.Posture.INCOMPLETE, report.posture);
    }

    @Test
    public void unnamedAndVendorServicesAreLowerSeverity() {
        SecurityAudit.Report report = audit(true, false, true,
                service(VENDOR, characteristic("0000fff1-0000-1000-8000-00805f9b34fb", READ, PERM_READ)));
        assertEquals(SecurityAudit.Severity.LOW,
                finding(report, SecurityAudit.Code.NO_ADVERTISED_NAME).severity);
        assertEquals(SecurityAudit.Severity.INFO,
                finding(report, SecurityAudit.Code.VENDOR_SERVICE).severity);
        assertEquals(SecurityAudit.Posture.REVIEW, report.posture);
    }

    @Test
    public void zeroPermissionsAreReportedAsUndeclared() {
        SecurityAudit.Report report = audit(false, false, true,
                service(BATTERY, characteristic(BATTERY_LEVEL, WRITE, 0)));
        SecurityAudit.Finding finding = finding(report, SecurityAudit.Code.UNDECLARED_WRITE_PERMISSION);
        assertEquals(SecurityAudit.Severity.INFO, finding.severity);
        assertTrue(finding.evidence.contains("perms none declared"));
        assertTrue(has(report, SecurityAudit.Code.UNBONDED_WRITE));
    }

    @Test
    public void writeWithoutResponseIsLowAndEvidenceIsCapped() {
        List<SecurityAudit.Characteristic> chars = new ArrayList<>();
        chars.add(characteristic(BATTERY_LEVEL, WRITE_NO_RESPONSE, PERM_WRITE));
        chars.add(characteristic("00002a1a-0000-1000-8000-00805f9b34fb", WRITE_NO_RESPONSE, PERM_WRITE));
        SecurityAudit.Report report = audit(false, false, true, service(BATTERY, chars));
        SecurityAudit.Finding finding = finding(report, SecurityAudit.Code.WRITE_WITHOUT_RESPONSE);
        assertEquals(SecurityAudit.Severity.LOW, finding.severity);
        assertFalse(finding.evidence.contains("+ 0 more"));
    }

    private SecurityAudit.Report audit(boolean bonded, boolean named, boolean gatt,
                                       SecurityAudit.Service... services) {
        SecurityAudit.Device device = new SecurityAudit.Device(
                named ? "Lab Device" : "(name not advertised)", "A4:CF:12:34:56:78", "BLE",
                bonded ? BluetoothDevice.BOND_BONDED : BluetoothDevice.BOND_NONE,
                named, gatt, Arrays.asList(services));
        return SecurityAudit.audit(device);
    }

    private SecurityAudit.Service service(String uuid, SecurityAudit.Characteristic... chars) {
        return service(uuid, Arrays.asList(chars));
    }

    private SecurityAudit.Service service(String uuid, List<SecurityAudit.Characteristic> chars) {
        return new SecurityAudit.Service(uuid, chars);
    }

    private SecurityAudit.Characteristic characteristic(String uuid, int props, int permissions) {
        return new SecurityAudit.Characteristic(uuid, props, permissions);
    }

    private SecurityAudit.Finding finding(SecurityAudit.Report report, SecurityAudit.Code code) {
        for (SecurityAudit.Finding finding : report.findings) {
            if (finding.code == code) return finding;
        }
        throw new AssertionError("missing finding " + code + " in " + codes(report));
    }

    private boolean has(SecurityAudit.Report report, SecurityAudit.Code code) {
        for (SecurityAudit.Finding finding : report.findings) {
            if (finding.code == code) return true;
        }
        return false;
    }

    private String codes(SecurityAudit.Report report) {
        List<String> names = new ArrayList<>();
        for (SecurityAudit.Finding finding : report.findings) names.add(finding.code.name());
        return names.toString();
    }
}
