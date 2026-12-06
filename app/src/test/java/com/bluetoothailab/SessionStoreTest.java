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

    private static String at(int second) {
        return String.format("2026-12-06T04:%02d:%02d.000Z", second / 60, second % 60);
    }

    private File stored(String id, String extension) {
        return new File(new File(folder.getRoot(), "sessions"), id + extension);
    }

    @Test
    public void deleteRemovesEveryFileOfOneSessionAndKeepsTheRest() throws IOException {
        SessionStore store = store();
        String keep = store.save(at(1), 1, 1, "{}", "");
        String gone = store.save(at(2), 1, 1, "{}", "");

        assertTrue(store.delete(gone));

        assertEquals(1, store.list().size());
        assertEquals(keep, store.list().get(0).id);
        assertEquals("{}", store.json(keep));
        for (String extension : new String[] {".json", ".csv", ".meta"}) {
            assertFalse(gone + extension + " should be gone", stored(gone, extension).exists());
        }
        try {
            store.json(gone);
            fail("expected a deleted session to be unreadable");
        } catch (IOException expected) {
            // gone, as asked
        }
    }

    @Test
    public void aFileThatCannotBeRemovedIsReportedAsFailure() throws IOException {
        SessionStore store = store();
        String id = store.save(at(1), 1, 1, "{}", "");
        File dir = new File(folder.getRoot(), "sessions");
        File json = stored(id, ".json");
        assertTrue(json.isFile());

        assertTrue("this test needs a platform that enforces directory permissions", dir.setWritable(false, false));
        try {
            assertFalse("a failed delete must not be reported as success", store.delete(id));
            assertTrue("the export is still on disk", json.isFile());
            assertEquals(1, store.list().size());
        } finally {
            dir.setWritable(true, false);
        }

        assertTrue("once the directory is writable again the session can be removed", store.delete(id));
        assertTrue(store.list().isEmpty());
    }

    @Test
    public void deletingSomethingTheStoreDoesNotOwnTouchesNothing() throws IOException {
        SessionStore store = store();
        store.save(at(1), 1, 1, "{}", "");
        write("outside.meta", "mine\n");

        assertFalse("an unknown id", store.delete("session-20260101000000"));
        assertFalse("a traversal attempt", store.delete("../outside"));
        assertFalse("an unrelated name", store.delete("notes"));

        assertTrue(new File(folder.getRoot(), "outside.meta").isFile());
        assertEquals(1, store.list().size());
    }

    @Test
    public void onlyTheNewestSessionsAreKept() throws IOException {
        SessionStore store = store();
        String first = store.save(at(0), 1, 1, "{}", "");
        for (int i = 1; i < SessionStore.MAX_SESSIONS + 3; i++) {
            store.save(at(i), 1, 1, "{}", "");
        }

        List<SessionStore.SavedSession> sessions = store.list();

        assertEquals(SessionStore.MAX_SESSIONS, sessions.size());
        assertEquals("session-20261206040022", sessions.get(0).id);
        assertFalse("the oldest save is pruned", stored(first, ".json").exists());
        assertFalse(stored(first, ".meta").exists());
        assertEquals(SessionStore.MAX_SESSIONS * 3, new File(folder.getRoot(), "sessions").list().length);
    }

    @Test
    public void anInterruptedSaveIsNeverListedAndIsSweptUp() throws IOException {
        SessionStore store = store();
        write("sessions/session-20261206044712.json", "{}");
        write("sessions/session-20261206044712.csv", "x");

        assertTrue("no commit marker, so not a session yet", store.list().isEmpty());
        assertEquals(2, store.pruneIncomplete());

        assertFalse(stored("session-20261206044712", ".json").exists());
        assertFalse(stored("session-20261206044712", ".csv").exists());
        assertEquals(0, store.pruneIncomplete());
    }

    @Test
    public void pruningLeavesCompleteSessionsAndUnrelatedFilesAlone() throws IOException {
        SessionStore store = store();
        String id = store.save(at(1), 1, 1, "{}", "");
        write("sessions/notes.meta", "x\ny\nz\n");
        write("sessions/notes.json", "keep me");

        assertEquals(0, store.pruneIncomplete());

        assertTrue(stored("notes", ".json").isFile());
        assertEquals(1, store.list().size());
        assertEquals(id, store.list().get(0).id);
        assertEquals(0, store().pruneIncomplete());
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
