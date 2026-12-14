package dev.joinrequests;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static dev.joinrequests.RequestQueue.Result.*;
import static org.junit.jupiter.api.Assertions.*;

class RequestQueueTest {
    @TempDir Path dir;
    private final UUID first = UUID.randomUUID();
    private final UUID second = UUID.randomUUID();
    private final long now = System.currentTimeMillis();

    private Path file() { return dir.resolve("queue.json"); }
    private RequestQueue reload() throws IOException { return new RequestQueue(file(), now); }

    @Test void restartAndRepeatDoNotDuplicate() throws IOException {
        assertEquals(NEW, reload().submit(first, "ExampleA"));
        String snapshot = Files.readString(file());
        assertEquals(PENDING, reload().submit(first, "ExampleA"));
        assertEquals(snapshot, Files.readString(file()));
        assertEquals(1, reload().pending().size());
    }

    @Test void renameKeepsIdentityAndPosition() throws IOException {
        reload().submit(first, "ExampleA");
        reload().submit(second, "ExampleB");
        assertEquals(PENDING, reload().submit(first, "Updated"));
        var entries = reload().pending();
        assertEquals(2, entries.size());
        assertEquals(first, entries.keySet().iterator().next());
        assertEquals("Updated", entries.get(first).name());
    }

    @Test void rejectedAccountGetsOneNoticeBeforeReapplying() throws IOException {
        reload().submit(first, "ExampleA");
        assertTrue(reload().reject(first));
        assertFalse(reload().reject(first));
        assertFalse(reload().pending(first));
        assertEquals(REJECTED, reload().submit(first, "Updated"));
        assertEquals(NEW, reload().submit(first, "Updated"));
    }

    @Test void removalLeavesOtherAccountsAlone() throws IOException {
        reload().submit(first, "ExampleA");
        reload().submit(second, "ExampleB");
        reload().remove(first);
        assertFalse(reload().pending(first));
        assertTrue(reload().pending(second));
        assertFalse(reload().reject(first));
    }

    @Test void expiryCoversRejectedAndPending() throws IOException {
        reload().submit(first, "ExampleA");
        reload().submit(second, "ExampleB");
        reload().reject(second);
        var later = new RequestQueue(file(), now + RequestQueue.RETENTION);
        assertTrue(later.pending().isEmpty());
        assertEquals("{}", Files.readString(file()));
    }

    @Test void rejectedInputsDoNotCreateAFile() throws IOException {
        var queue = reload();
        assertThrows(IOException.class, () -> queue.submit(null, "ExampleA"));
        assertThrows(IOException.class, () -> queue.submit(first, "two words"));
        assertThrows(IOException.class, () -> queue.submit(first, "a".repeat(17)));
        assertFalse(Files.exists(file()));
    }

    @Test void malformedStoreRemainsUntouched() throws IOException {
        for (String data : new String[] {"", "null", "{broken", "{\"bad-id\":null}",
                "{\"" + first + "\":{}}", "x".repeat(131073)}) {
            Files.writeString(file(), data);
            assertThrows(IOException.class, this::reload);
            assertEquals(data, Files.readString(file()));
        }
    }

    @Test void storageFailureDoesNotReportSuccess() throws IOException {
        var queue = new RequestQueue(dir.resolve("missing").resolve("queue.json"), now);
        assertThrows(IOException.class, () -> queue.submit(first, "ExampleA"));
        assertFalse(Files.exists(dir.resolve("missing")));
    }

    @Test void capacityDoesNotDisplaceExistingRequests() throws IOException {
        var entries = new LinkedHashMap<UUID, RequestQueue.Entry>();
        for (int i = 0; i < RequestQueue.LIMIT; i++)
            entries.put(UUID.randomUUID(), new RequestQueue.Entry("Example" + i, false, now));
        Files.writeString(file(), new Gson().toJson(entries));
        assertEquals(FULL, reload().submit(first, "Other"));
        assertEquals(entries, reload().pending());
        assertEquals(PENDING, reload().submit(entries.keySet().iterator().next(), "Updated"));
    }
}
