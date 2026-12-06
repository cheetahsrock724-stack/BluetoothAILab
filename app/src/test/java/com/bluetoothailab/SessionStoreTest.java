package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class SessionStoreTest {

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    private SessionStore store() {
        return new SessionStore(new File(folder.getRoot(), "sessions"));
    }

    private void write(String relativePath, String content) throws IOException {
        File file = new File(folder.getRoot(), relativePath);
        assertTrue(file.getParentFile().isDirectory() || file.getParentFile().mkdirs());
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(content.getBytes(StandardCharsets.UTF_8));
        }
    }

    @Test
    public void savedSessionCanBeReadBackInBothFormats() throws IOException {
        SessionStore store = store();

        String id = store.save("2026-12-06T04:47:12.000Z", 3, 118, "{\"a\":1}", "record_type\nlog\n");

        assertEquals("session-20261206044712", id);
        assertEquals("{\"a\":1}", store.json(id));
        assertEquals("record_type\nlog\n", store.csv(id));
    }

    @Test
    public void savesFromTheSameSecondGetDistinctIds() throws IOException {
        SessionStore store = store();

        String first = store.save("2026-12-06T04:47:12.000Z", 1, 1, "one", "one");
        String second = store.save("2026-12-06T04:47:12.000Z", 2, 2, "two", "two");

        assertEquals("session-20261206044712", first);
        assertEquals("session-20261206044712-2", second);
        assertEquals("one", store.json(first));
        assertEquals("two", store.json(second));
        assertEquals(2, store.list().size());
    }

    @Test
    public void listReturnsNewestFirstWithCounts() throws IOException {
        SessionStore store = store();
        store.save("2026-12-06T04:47:12.000Z", 3, 118, "{}", "");
        store.save("2026-12-07T09:00:00.000Z", 1, 7, "{}", "");

        List<SessionStore.SavedSession> sessions = store.list();

        assertEquals(2, sessions.size());
        assertEquals("session-20261207090000", sessions.get(0).id);
        assertEquals("session-20261206044712", sessions.get(1).id);
        assertEquals(3, sessions.get(1).deviceCount);
        assertEquals(118, sessions.get(1).logCount);
        assertTrue(sessions.get(1).summary().contains("2026-12-06T04:47:12.000Z"));
        assertTrue(sessions.get(1).summary().contains("3 device(s)"));
        assertTrue(sessions.get(1).summary().contains("118 log entries"));
    }

    @Test
    public void listingSkipsUnrelatedAndIncompleteEntries() throws IOException {
        SessionStore store = store();
        store.save("2026-12-06T04:47:12.000Z", 1, 1, "{}", "");
        write("sessions/notes.meta", "x\ny\nz\n");
        write("sessions/session-20261206044713.meta", "only one line\n");
        write("sessions/session-20261206044714.meta", "2026-12-06T04:47:14.000Z\nnot-a-number\n4\n");

        assertEquals(1, store.list().size());
    }

    @Test
    public void listingANonexistentDirectoryIsEmpty() {
        assertTrue(store().list().isEmpty());
    }

    @Test
    public void readingAnUnknownOrUnsafeIdFails() throws IOException {
        SessionStore store = store();
        store.save("2026-12-06T04:47:12.000Z", 1, 1, "{}", "");

        try {
            store.json("../sessions");
            fail("expected traversal to be rejected");
        } catch (IOException expected) {
            // rejected before touching the filesystem
        }

        try {
            store.csv("session-20260101000000");
            fail("expected a missing session to be reported");
        } catch (IOException expected) {
            // no such session
        }
    }

    @Test
    public void aMalformedExportedTimeIsRejectedInsteadOfStoringAnUnlistableSession() throws IOException {
        SessionStore store = store();

        try {
            store.save("not a timestamp", 1, 1, "{}", "");
            fail("expected an invalid timestamp to be rejected");
        } catch (IOException expected) {
            // nothing written, so nothing can be listed
        }

        assertTrue(store.list().isEmpty());
        assertFalse(new File(folder.getRoot(), "sessions").list() != null
                && new File(folder.getRoot(), "sessions").list().length > 0);
    }
}
