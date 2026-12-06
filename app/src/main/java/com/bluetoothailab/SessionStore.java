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

    /** Upper bound on retained sessions, so a long-lived install cannot fill its private storage. */
    public static final int MAX_SESSIONS = 20;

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
        // Written last: its presence is what makes the session visible, so an interrupted save is
        // never listed as a half-session and can be swept up later.
        write(new File(dir, id + META), exportedAt + "\n" + deviceCount + "\n" + logCount + "\n");
        pruneOldest();
        return id;
    }

    /**
     * Removes every file of a saved session. True only when they are actually gone: an id this
     * store does not own is false, and so is a file that refuses to be deleted, so a caller is
     * never told a session was removed while its export is still on disk.
     */
    public boolean delete(String id) {
        if (!validId(id)) {
            return false;
        }
        boolean existed = false;
        for (String extension : new String[] {JSON, CSV, META}) {
            File file = new File(dir, id + extension);
            if (!file.isFile()) {
                continue;
            }
            existed = true;
            if (!file.delete() && file.isFile()) {
                return false;
            }
        }
        return existed;
    }

    /**
     * Removes export files whose commit marker never arrived, left behind by a save interrupted by
     * the process dying. Only files named like a session are touched; anything else is left alone.
     */
    public int pruneIncomplete() {
        File[] files = dir.listFiles();
        if (files == null) {
            return 0;
        }
        int removed = 0;
        for (File file : files) {
            String name = file.getName();
            String extension = name.endsWith(JSON) ? JSON : name.endsWith(CSV) ? CSV : null;
            if (extension == null) {
                continue;
            }
            String id = name.substring(0, name.length() - extension.length());
            if (!validId(id) || new File(dir, id + META).isFile()) {
                continue;
            }
            if (file.delete()) {
                removed++;
            }
        }
        return removed;
    }

    /** Keeps the newest {@link #MAX_SESSIONS}; ids sort chronologically, so the tail is the oldest. */
    private void pruneOldest() {
        List<SavedSession> sessions = list();
        for (int i = MAX_SESSIONS; i < sessions.size(); i++) {
            delete(sessions.get(i).id);
        }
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
