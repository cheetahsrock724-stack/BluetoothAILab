package com.bluetoothailab;

import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGattCharacteristic;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Passive security review of what Android reports for one device: bond state, GATT services,
 * characteristic properties and declared permissions. It never writes, pairs, or claims that a
 * declaration is exploitable; each finding keeps the evidence that triggered it.
 */
final class SecurityAudit {

    private SecurityAudit() {
    }

    enum Severity {HIGH, MEDIUM, LOW, INFO}

    enum Posture {EXPOSED, ATTENTION, REVIEW, CLEAR, INCOMPLETE}

    enum Code {
        WRITABLE_IDENTITY,
        CLINICAL_WRITE,
        UNBONDED_WRITE,
        UNAUTHENTICATED_WRITE,
        ENCRYPTED_WITHOUT_MITM,
        UNDECLARED_WRITE_PERMISSION,
        WRITE_WITHOUT_RESPONSE,
        SENSITIVE_SERVICE,
        VENDOR_SERVICE,
        NO_ADVERTISED_NAME,
        NO_GATT_COVERAGE,
        CLASSIC_LIMITED
    }

    static final class Characteristic {
        final String uuid;
        final int properties;
        final int permissions;

        Characteristic(String uuid, int properties, int permissions) {
            this.uuid = uuid == null ? "" : uuid.toLowerCase(Locale.ROOT);
            this.properties = properties;
            this.permissions = permissions;
        }
    }

    static final class Service {
        final String uuid;
        final List<Characteristic> characteristics;

        Service(String uuid, List<Characteristic> characteristics) {
            this.uuid = uuid == null ? "" : uuid.toLowerCase(Locale.ROOT);
            this.characteristics = characteristics == null
                    ? Collections.<Characteristic>emptyList() : characteristics;
        }
    }

    static final class Device {
        final String name;
        final String address;
        final String source;
        final int bondState;
        final boolean nameAdvertised;
        final boolean gattObserved;
        final List<Service> services;

        Device(String name, String address, String source, int bondState,
               boolean nameAdvertised, boolean gattObserved, List<Service> services) {
            this.name = name == null ? "" : name;
            this.address = address == null ? "" : address;
            this.source = source == null ? "" : source;
            this.bondState = bondState;
            this.nameAdvertised = nameAdvertised;
            this.gattObserved = gattObserved;
            this.services = services == null ? Collections.<Service>emptyList() : services;
        }
    }

    static final class Finding {
        final Code code;
        final Severity severity;
        final String evidence;

        Finding(Code code, Severity severity, String evidence) {
            this.code = code;
            this.severity = severity;
            this.evidence = evidence;
        }
    }

    static final class Report {
        final List<Finding> findings;
        final Posture posture;
        final int high;
        final int medium;
        final int low;
        final int info;
        final int serviceCount;
        final int characteristicCount;
        final int writableCount;
        final boolean gattObserved;

        Report(List<Finding> findings, int serviceCount, int characteristicCount,
               int writableCount, boolean gattObserved) {
            this.findings = Collections.unmodifiableList(findings);
            this.serviceCount = serviceCount;
            this.characteristicCount = characteristicCount;
            this.writableCount = writableCount;
            this.gattObserved = gattObserved;
            int h = 0, m = 0, l = 0, i = 0;
            for (Finding finding : findings) {
                if (finding.severity == Severity.HIGH) h++;
                else if (finding.severity == Severity.MEDIUM) m++;
                else if (finding.severity == Severity.LOW) l++;
                else i++;
            }
            high = h;
            medium = m;
            low = l;
            info = i;
            if (h > 0) posture = Posture.EXPOSED;
            else if (m > 0) posture = Posture.ATTENTION;
            else if (!gattObserved || serviceCount == 0) posture = Posture.INCOMPLETE;
            else if (l > 0) posture = Posture.REVIEW;
            else posture = Posture.CLEAR;
        }
    }

    private static final class Ref {
        final Service service;
        final Characteristic characteristic;

        Ref(Service service, Characteristic characteristic) {
            this.service = service;
            this.characteristic = characteristic;
        }
    }

    private static final Set<String> IDENTITY_CHARACTERISTICS = new HashSet<>(Arrays.asList(
            "2a00", // Device Name
            "2a24", // Model Number String
            "2a25", // Serial Number String
            "2a26", // Firmware Revision String
            "2a27", // Hardware Revision String
            "2a28", // Software Revision String
            "2a29", // Manufacturer Name String
            "2a2a"  // IEEE 11073-20601 Regulatory Certification Data List
    ));

    private static final Set<String> CLINICAL_SERVICES = new HashSet<>(Arrays.asList(
            "1809", // Health Thermometer
            "180d", // Heart Rate
            "1810", // Blood Pressure
            "1814", // Running Speed and Cadence
            "1816", // Cycling Speed and Cadence
            "1818", // Cycling Power
            "181d", // Weight Scale
            "181f", // Continuous Glucose Monitoring
            "1826", // Fitness Machine
            "183e"  // Physical Activity Monitor
    ));

    private static final Set<String> SENSITIVE_SERVICES = new HashSet<>(Arrays.asList(
            "1809", "180d", "1810", "1812", "1814", "1816", "1818", "181c", "181d",
            "181f", "1826", "183e", "1844"
    ));

    static Report audit(Device device) {
        List<Finding> findings = new ArrayList<>();
        boolean bonded = device.bondState == BluetoothDevice.BOND_BONDED;
        boolean classic = "CLASSIC".equalsIgnoreCase(device.source);
        boolean observed = device.gattObserved && !device.services.isEmpty();
        int characteristicCount = 0;
        int writableCount = 0;
        List<Ref> writable = new ArrayList<>();
        Set<Service> sensitive = new HashSet<>();
        Set<Service> vendor = new HashSet<>();

        for (Service service : device.services) {
            String serviceKey = GattNames.shortForm(service.uuid).toLowerCase(Locale.ROOT);
            if (SENSITIVE_SERVICES.contains(serviceKey)) sensitive.add(service);
            if (GattNames.serviceName(service.uuid) == null) vendor.add(service);
            for (Characteristic characteristic : service.characteristics) {
                characteristicCount++;
                int properties = characteristic.properties;
                if ((properties & (BluetoothGattCharacteristic.PROPERTY_WRITE
                        | BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) != 0) {
                    writableCount++;
                    writable.add(new Ref(service, characteristic));
                }
            }
        }

        if (!device.nameAdvertised) {
            add(findings, Code.NO_ADVERTISED_NAME, Severity.LOW,
                    "Address " + safe(device.address) + " has no advertised device name.");
        }
        if (classic) {
            add(findings, Code.CLASSIC_LIMITED, Severity.INFO,
                    "Transport CLASSIC; no GATT characteristic declarations are available.");
        } else if (!observed) {
            add(findings, Code.NO_GATT_COVERAGE, Severity.INFO,
                    "0 GATT services observed; characteristic properties were not checked.");
        }

        if (observed) {
            List<Ref> identity = filter(writable, true, false);
            List<Ref> clinical = filter(writable, false, true);
            List<Ref> unprotected = new ArrayList<>();
            for (Ref ref : writable) {
                if (!mitmProtected(ref.characteristic.permissions)) unprotected.add(ref);
            }
            List<Ref> remaining = new ArrayList<>(unprotected);
            remaining.removeAll(identity);
            remaining.removeAll(clinical);

            if (!identity.isEmpty()) {
                add(findings, Code.WRITABLE_IDENTITY,
                        !bonded && anyUnprotected(identity) ? Severity.HIGH : Severity.MEDIUM,
                        evidence(identity));
            }
            if (!clinical.isEmpty()) {
                add(findings, Code.CLINICAL_WRITE,
                        !bonded && anyUnprotected(clinical) ? Severity.HIGH : Severity.MEDIUM,
                        evidence(clinical));
            }
            if (!bonded && !remaining.isEmpty()) {
                add(findings, Code.UNBONDED_WRITE, Severity.MEDIUM, evidence(remaining));
            }
            if (bonded) {
                List<Ref> plain = new ArrayList<>();
                List<Ref> encryptedOnly = new ArrayList<>();
                for (Ref ref : writable) {
                    int permissions = ref.characteristic.permissions;
                    if (mitmProtected(permissions)) continue;
                    if ((permissions & BluetoothGattCharacteristic.PERMISSION_WRITE) != 0) {
                        plain.add(ref);
                    } else if ((permissions
                            & BluetoothGattCharacteristic.PERMISSION_WRITE_ENCRYPTED) != 0) {
                        encryptedOnly.add(ref);
                    }
                }
                if (!plain.isEmpty()) {
                    add(findings, Code.UNAUTHENTICATED_WRITE, Severity.MEDIUM, evidence(plain));
                }
                if (!encryptedOnly.isEmpty()) {
                    add(findings, Code.ENCRYPTED_WITHOUT_MITM, Severity.LOW, evidence(encryptedOnly));
                }
            }

            List<Ref> undeclared = new ArrayList<>();
            List<Ref> noResponse = new ArrayList<>();
            for (Ref ref : writable) {
                if (ref.characteristic.permissions == 0) undeclared.add(ref);
                if ((ref.characteristic.properties
                        & BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) {
                    noResponse.add(ref);
                }
            }
            if (!undeclared.isEmpty()) {
                add(findings, Code.UNDECLARED_WRITE_PERMISSION, Severity.INFO, evidence(undeclared));
            }
            if (!noResponse.isEmpty()) {
                add(findings, Code.WRITE_WITHOUT_RESPONSE, Severity.LOW, evidence(noResponse));
            }
            if (!sensitive.isEmpty()) {
                add(findings, Code.SENSITIVE_SERVICE, bonded ? Severity.INFO : Severity.LOW,
                        serviceEvidence(sensitive));
            }
            if (!vendor.isEmpty()) {
                add(findings, Code.VENDOR_SERVICE, Severity.INFO, serviceEvidence(vendor));
            }
        }

        Collections.sort(findings, (a, b) -> a.severity.ordinal() - b.severity.ordinal());
        return new Report(findings, device.services.size(), characteristicCount,
                writableCount, observed);
    }

    private static boolean mitmProtected(int permissions) {
        return (permissions & (BluetoothGattCharacteristic.PERMISSION_WRITE_ENCRYPTED_MITM
                | BluetoothGattCharacteristic.PERMISSION_WRITE_SIGNED_MITM)) != 0;
    }

    private static boolean anyUnprotected(List<Ref> refs) {
        for (Ref ref : refs) {
            if (!mitmProtected(ref.characteristic.permissions)) return true;
        }
        return false;
    }

    private static List<Ref> filter(List<Ref> refs, boolean identity, boolean clinical) {
        List<Ref> out = new ArrayList<>();
        for (Ref ref : refs) {
            String chr = GattNames.shortForm(ref.characteristic.uuid).toLowerCase(Locale.ROOT);
            String service = GattNames.shortForm(ref.service.uuid).toLowerCase(Locale.ROOT);
            if (identity && IDENTITY_CHARACTERISTICS.contains(chr)) out.add(ref);
            if (clinical && CLINICAL_SERVICES.contains(service)) out.add(ref);
        }
        return out;
    }

    private static String evidence(List<Ref> refs) {
        StringBuilder out = new StringBuilder();
        int shown = Math.min(refs.size(), 4);
        for (int i = 0; i < shown; i++) {
            Ref ref = refs.get(i);
            if (i > 0) out.append('\n');
            out.append(GattNames.characteristicLabel(ref.characteristic.uuid))
                    .append(" · ").append(GattNames.shortForm(ref.characteristic.uuid))
                    .append(" · ").append(serviceLabel(ref.service))
                    .append(" · props ").append(properties(ref.characteristic.properties))
                    .append(" · perms ").append(permissions(ref.characteristic.permissions));
        }
        if (refs.size() > shown) out.append("\n+ ").append(refs.size() - shown).append(" more");
        return out.toString();
    }

    private static String serviceEvidence(Set<Service> services) {
        List<String> labels = new ArrayList<>();
        for (Service service : services) labels.add(serviceLabel(service));
        Collections.sort(labels);
        StringBuilder out = new StringBuilder();
        int shown = Math.min(labels.size(), 6);
        for (int i = 0; i < shown; i++) {
            if (i > 0) out.append('\n');
            out.append(labels.get(i));
        }
        if (labels.size() > shown) out.append("\n+ ").append(labels.size() - shown).append(" more");
        return out.toString();
    }

    private static String serviceLabel(Service service) {
        String name = GattNames.serviceName(service.uuid);
        return (name == null ? "Vendor service" : name) + " · " + GattNames.shortForm(service.uuid);
    }

    private static String properties(int flags) {
        List<String> names = new ArrayList<>();
        if ((flags & BluetoothGattCharacteristic.PROPERTY_READ) != 0) names.add("READ");
        if ((flags & BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) names.add("WRITE_NO_RESPONSE");
        if ((flags & BluetoothGattCharacteristic.PROPERTY_WRITE) != 0) names.add("WRITE");
        if ((flags & BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) names.add("NOTIFY");
        if ((flags & BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0) names.add("INDICATE");
        if ((flags & BluetoothGattCharacteristic.PROPERTY_SIGNED_WRITE) != 0) names.add("SIGNED_WRITE");
        if ((flags & BluetoothGattCharacteristic.PROPERTY_BROADCAST) != 0) names.add("BROADCAST");
        if ((flags & BluetoothGattCharacteristic.PROPERTY_EXTENDED_PROPS) != 0) names.add("EXTENDED");
        return names.isEmpty() ? "none" : join(names);
    }

    private static String permissions(int flags) {
        if (flags == 0) return "none declared";
        List<String> names = new ArrayList<>();
        if ((flags & BluetoothGattCharacteristic.PERMISSION_READ) != 0) names.add("READ");
        if ((flags & BluetoothGattCharacteristic.PERMISSION_WRITE) != 0) names.add("WRITE");
        if ((flags & BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED) != 0) names.add("ENCRYPTED_READ");
        if ((flags & BluetoothGattCharacteristic.PERMISSION_WRITE_ENCRYPTED) != 0) names.add("ENCRYPTED_WRITE");
        if ((flags & BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED_MITM) != 0) names.add("MITM_READ");
        if ((flags & BluetoothGattCharacteristic.PERMISSION_WRITE_ENCRYPTED_MITM) != 0) names.add("MITM_WRITE");
        if ((flags & BluetoothGattCharacteristic.PERMISSION_WRITE_SIGNED) != 0) names.add("SIGNED_WRITE");
        if ((flags & BluetoothGattCharacteristic.PERMISSION_WRITE_SIGNED_MITM) != 0) names.add("SIGNED_MITM_WRITE");
        return join(names);
    }

    private static String join(List<String> values) {
        StringBuilder out = new StringBuilder();
        for (String value : values) {
            if (out.length() > 0) out.append('|');
            out.append(value);
        }
        return out.toString();
    }

    private static String safe(String value) {
        return value == null || value.trim().isEmpty() ? "(unknown)" : value;
    }

    private static void add(List<Finding> findings, Code code, Severity severity, String evidence) {
        findings.add(new Finding(code, severity, evidence));
    }
}
