package com.bluetoothailab;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Keeps finished sessions in a directory, one id per session.
 *
 * <p>A saved session is three files: {@code <id>.json} and {@code <id>.csv}, holding exactly the
 * text a live export would produce, plus {@code <id>.meta} with the exported time, device count and
 * log length used by the session list. Deliberately free of Android types so a JVM test can drive it
 * against a temporary directory.
 */
public final class SessionStore {

    private static final String META = ".meta";
    private static final String JSON = ".json";
    private static final String CSV = ".csv";

    private final File dir;

    public SessionStore(File dir) {
        this.dir = dir;
    }

    /** One saved session, as shown in the past-sessions list. */
    public static final class SavedSession {
        public final String id;
        public final String exportedAt;
        public final int deviceCount;
        public final int logCount;

        SavedSession(String id, String exportedAt, int deviceCount, int logCount) {
            this.id = id;
            this.exportedAt = exportedAt;
            this.deviceCount = deviceCount;
            this.logCount = logCount;
        }

        public String summary() {
            return exportedAt + " · " + deviceCount + " device(s) · " + logCount + " log entries";
        }
    }

    /** Writes both export formats for one session and returns the id it was stored under. */
    public String save(String exportedAt, int deviceCount, int logCount, String json, String csv) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("cannot create " + dir);
        }
        String base = baseId(exportedAt);
        if (!validId(base)) {
            throw new IOException("invalid exported time: " + exportedAt);
        }
        String id = uniqueId(base);
        write(new File(dir, id + JSON), json);
        write(new File(dir, id + CSV), csv);
        write(new File(dir, id + META), exportedAt + "\n" + deviceCount + "\n" + logCount + "\n");
        return id;
    }

    /** Saved sessions, newest first. Unreadable or incomplete entries are skipped. */
    public List<SavedSession> list() {
        List<SavedSession> sessions = new ArrayList<>();
        File[] files = dir.listFiles();
        if (files == null) {
            return sessions;
        }
        for (File file : files) {
            String name = file.getName();
            if (!name.endsWith(META)) {
                continue;
            }
            String id = name.substring(0, name.length() - META.length());
            if (!validId(id)) {
                continue;
            }
            try {
                String[] lines = read(file).split("\n");
                if (lines.length < 3) {
                    continue;
                }
                sessions.add(new SavedSession(id, lines[0].trim(),
                        Integer.parseInt(lines[1].trim()), Integer.parseInt(lines[2].trim())));
            } catch (IOException | NumberFormatException ignored) {
                // A half-written or hand-edited entry is left out of the list rather than failing it.
            }
        }
        Collections.sort(sessions, (a, b) -> b.id.compareTo(a.id));
        return sessions;
    }

    public String json(String id) throws IOException {
        return read(require(id, JSON));
    }

    public String csv(String id) throws IOException {
        return read(require(id, CSV));
    }

    private File require(String id, String extension) throws IOException {
        if (!validId(id)) {
            throw new IOException("invalid session id");
        }
        File file = new File(dir, id + extension);
        if (!file.isFile()) {
            throw new IOException("missing " + id + extension);
        }
        return file;
    }

    private String uniqueId(String base) {
        String id = base;
        for (int attempt = 2; new File(dir, id + META).exists() || new File(dir, id + JSON).exists()
                || new File(dir, id + CSV).exists(); attempt++) {
            id = base + "-" + attempt;
        }
        return id;
    }

    /** Strips everything but the first fourteen digits, so an ISO time becomes {@code session-20261206044712}. */
    static String baseId(String exportedAt) {
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < exportedAt.length() && digits.length() < 14; i++) {
            char c = exportedAt.charAt(i);
            if (c >= '0' && c <= '9') {
                digits.append(c);
            }
        }
        return "session-" + digits;
    }

    static boolean validId(String id) {
        return id != null && id.matches("session-[0-9]{14}(-[0-9]+)?");
    }

    private static void write(File file, String text) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static String read(File file) throws IOException {
        try (InputStream in = new FileInputStream(file)) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            int count;
            while ((count = in.read(chunk)) != -1) {
                buffer.write(chunk, 0, count);
            }
            return buffer.toString("UTF-8");
        }
    }
}
