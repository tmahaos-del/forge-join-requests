package dev.joinrequests;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/** Short-lived snapshot. All reads and mutations run on the server thread. */
final class RequestQueue {
    enum Result { NEW, PENDING, REJECTED, FULL }
    record Entry(String name, boolean rejected, long created) {}
    private static final Gson JSON = new Gson();
    private static final TypeToken<LinkedHashMap<UUID, Entry>> TYPE = new TypeToken<>() {};
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
    static final int LIMIT = 256;
    static final long RETENTION = Duration.ofDays(7).toMillis();

    private final Path file;
    private final long now;
    private final Map<UUID, Entry> entries;

    RequestQueue(Path file, long now) throws IOException {
        this.file = file.toAbsolutePath();
        this.now = now;
        if (Files.notExists(file)) {
            entries = new LinkedHashMap<>();
            return;
        }
        if (Files.size(file) > 131072) throw new IOException("Oversized queue");
        try {
            entries = JSON.fromJson(Files.readString(file), TYPE.getType());
        } catch (JsonParseException | IllegalArgumentException ex) {
            throw new IOException("Unreadable queue", ex);
        }
        if (entries == null || entries.size() > LIMIT) throw new IOException("Invalid queue");
        for (var pair : entries.entrySet()) {
            Entry entry = pair.getValue();
            if (entry == null || !valid(pair.getKey(), entry.name()) || entry.created() <= 0)
                throw new IOException("Invalid entry");
        }
        if (entries.values().removeIf(e -> e.created() <= now - RETENTION)) save();
    }

    static boolean valid(UUID id, String name) {
        return id != null && name != null && NAME.matcher(name).matches();
    }

    Map<UUID, Entry> pending() {
        var copy = new LinkedHashMap<>(entries);
        copy.values().removeIf(Entry::rejected);
        return copy;
    }

    boolean pending(UUID id) {
        Entry entry = entries.get(id);
        return entry != null && !entry.rejected();
    }

    Result submit(UUID id, String name) throws IOException {
        if (!valid(id, name)) throw new IOException("Invalid profile");
        Entry before = entries.get(id);
        if (before != null && before.rejected()) {
            remove(id);
            return Result.REJECTED;
        }
        if (before != null && before.name().equals(name)) return Result.PENDING;
        if (before == null && entries.size() >= LIMIT) return Result.FULL;
        entries.put(id, new Entry(name, false, before == null ? now : before.created()));
        save();
        return before == null ? Result.NEW : Result.PENDING;
    }

    boolean reject(UUID id) throws IOException {
        if (!pending(id)) return false;
        entries.put(id, new Entry(entries.get(id).name(), true, now));
        save();
        return true;
    }

    void remove(UUID id) throws IOException {
        if (entries.remove(id) != null) save();
    }

    private void save() throws IOException {
        Path tmp = Files.createTempFile(file.getParent(), "requests-", ".tmp");
        try {
            Files.writeString(tmp, JSON.toJson(entries));
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
