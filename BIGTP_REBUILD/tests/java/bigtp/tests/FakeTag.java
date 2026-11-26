package bigtp.tests;

import bigtp.core.Tag;

import java.util.HashMap;
import java.util.Map;

/** In-memory {@link Tag} used to exercise storage rules without Minecraft. */
public final class FakeTag implements Tag {

    private final Map<String, Object> values = new HashMap<String, Object>();

    @Override
    public boolean has(String key) {
        return values.containsKey(key);
    }

    @Override
    public byte type(String key) {
        Object v = values.get(key);
        if (v instanceof Integer) {
            return TYPE_INT;
        }
        if (v instanceof Long) {
            return TYPE_LONG;
        }
        if (v instanceof Short) {
            return TYPE_SHORT;
        }
        return v == null ? TYPE_ABSENT : TYPE_COMPOUND;
    }

    @Override
    public int getInt(String key) {
        Object v = values.get(key);
        return v instanceof Integer ? (Integer) v : 0;
    }

    @Override
    public long getLong(String key) {
        Object v = values.get(key);
        return v instanceof Long ? (Long) v : 0L;
    }

    @Override
    public short getShort(String key) {
        Object v = values.get(key);
        return v instanceof Short ? (Short) v : 0;
    }

    @Override
    public void setInt(String key, int value) {
        values.put(key, value);
    }

    @Override
    public void setLong(String key, long value) {
        values.put(key, value);
    }

    public FakeTag withInt(String key, int value) {
        values.put(key, value);
        return this;
    }

    public FakeTag withLong(String key, long value) {
        values.put(key, value);
        return this;
    }

    public FakeTag withShort(String key, short value) {
        values.put(key, value);
        return this;
    }

    public boolean hasLong(String key) {
        return values.get(key) instanceof Long;
    }
}
