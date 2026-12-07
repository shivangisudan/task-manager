package service;

import java.util.HashMap;
import java.util.Map;

/**
 * Singleton idempotency store. Maps a key to the fingerprint of the request
 * and the response that key produced, so a retry can replay the stored
 * response without doing the work (or calling the LLM) again.
 * Only successful responses are stored. Synchronized for thread safety.
 */
public final class IdempotencyStore {

    private static final IdempotencyStore INSTANCE = new IdempotencyStore();

    private final Map<String, StoredRecord> records = new HashMap<>();

    private IdempotencyStore() {}

    public static IdempotencyStore getInstance() {
        return INSTANCE;
    }

    /** A stored outcome: the request fingerprint and the response that was returned. */
    public record StoredRecord(String fingerprint, int statusCode, Object body) {}

    /** Returns the record for this key, or null when the key is new. */
    public synchronized StoredRecord lookup(String key) {
        return key == null ? null : records.get(key);
    }

    /** Stores a successful response under the key. */
    public synchronized void store(String key, String fingerprint, int statusCode, Object body) {
        if (key != null) {
            records.put(key, new StoredRecord(fingerprint, statusCode, body));
        }
    }

    /** Test hook: clears the store. */
    public synchronized void clear() {
        records.clear();
    }
}
