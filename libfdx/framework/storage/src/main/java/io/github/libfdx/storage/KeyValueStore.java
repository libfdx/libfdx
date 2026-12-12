package io.github.libfdx.storage;

import io.github.libfdx.json.Json;
import io.github.libfdx.json.JsonValue;

/**
 * A named store that loads its entries on first access. Edits stay in memory
 * until {@link #flush()} succeeds. Keys must be non-null and non-blank.
 *
 * @author xpenatan
 */
public interface KeyValueStore {
    String name();

    StorageScope scope();

    boolean loaded();

    boolean dirty();

    /**
     * Replaces the current entries, including unsaved changes, after a successful read and decode.
     * If loading throws, the entries and the loaded and dirty flags retain their previous values.
     *
     * @return this store
     */
    KeyValueStore load();

    /**
     * Writes the current entries to storage. A failed write leaves unsaved edits dirty.
     *
     * @return this store
     */
    KeyValueStore flush();

    /**
     * Checks for an entry of any type, including a stored empty byte array.
     *
     * @param key the entry to look up
     * @return true if the key exists
     */
    boolean contains(String key);

    String[] keys();

    KeyValueStore remove(String key);

    KeyValueStore clear();

    String getString(String key, String fallback);

    KeyValueStore putString(String key, String value);

    int getInt(String key, int fallback);

    KeyValueStore putInt(String key, int value);

    long getLong(String key, long fallback);

    KeyValueStore putLong(String key, long value);

    float getFloat(String key, float fallback);

    KeyValueStore putFloat(String key, float value);

    double getDouble(String key, double fallback);

    KeyValueStore putDouble(String key, double value);

    boolean getBoolean(String key, boolean fallback);

    KeyValueStore putBoolean(String key, boolean value);

    /**
     * Returns a copy of the stored bytes. A missing key or a value of another
     * type yields a copy of the fallback. A null fallback yields an empty array.
     * Use {@link #contains(String)} to distinguish absence from a stored empty array.
     *
     * @param key the entry to read
     * @param fallback bytes to use when no byte array is stored, or null for an empty array
     * @return a non-null array the caller can modify
     */
    byte[] getBytes(String key, byte[] fallback);

    /**
     * Stores a copy of the supplied bytes. Passing null stores an empty array.
     * Use {@link #remove(String)} to delete the entry.
     *
     * @param key the entry to replace
     * @param value bytes to copy, or null for an empty array
     * @return this store
     */
    KeyValueStore putBytes(String key, byte[] value);

    JsonValue getJson(String key, JsonValue fallback);

    KeyValueStore putJson(String key, JsonValue value);

    <T> T getJson(String key, Class<T> type, Json json, T fallback);

    <T> KeyValueStore putJson(String key, Class<T> type, Json json, T value);
}
