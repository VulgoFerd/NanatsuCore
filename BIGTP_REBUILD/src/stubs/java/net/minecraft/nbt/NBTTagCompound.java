package net.minecraft.nbt;

import java.util.HashMap;
import java.util.Map;

/**
 * Compile-time stub of Minecraft 1.7.10 {@code NBTTagCompound}.
 *
 * <p>Only the SRG-named members reached by the BigTP runtime are modelled. The implementation
 * is backed by a map so that offline tests can exercise real behaviour; this class is never
 * packaged into a distributable JAR.
 */
public class NBTTagCompound extends NBTBase {

    public static final byte TYPE_BYTE = 1;
    public static final byte TYPE_SHORT = 2;
    public static final byte TYPE_INT = 3;
    public static final byte TYPE_LONG = 4;
    public static final byte TYPE_STRING = 8;

    private final Map<String, Object> values = new HashMap<String, Object>();
    private final Map<String, Byte> types = new HashMap<String, Byte>();

    public NBTBase func_74781_a(String key) {
        if (!values.containsKey(key)) {
            return null;
        }
        Byte type = types.get(key);
        return new NBTBase(type == null ? TYPE_BYTE : type);
    }

    public boolean func_74764_b(String key) {
        return values.containsKey(key);
    }

    public byte func_74770_j(String key) {
        Byte type = types.get(key);
        return type == null ? 0 : type;
    }

    public int func_74762_e(String key) {
        Object v = values.get(key);
        return v instanceof Integer ? (Integer) v : 0;
    }

    public void func_74768_a(String key, int value) {
        values.put(key, value);
        types.put(key, TYPE_INT);
    }

    public long func_74763_f(String key) {
        Object v = values.get(key);
        return v instanceof Long ? (Long) v : 0L;
    }

    public void func_74772_a(String key, long value) {
        values.put(key, value);
        types.put(key, TYPE_LONG);
    }

    public short func_74765_d(String key) {
        Object v = values.get(key);
        return v instanceof Short ? (Short) v : 0;
    }

    public void func_74777_a(String key, short value) {
        values.put(key, value);
        types.put(key, TYPE_SHORT);
    }

    public byte func_74771_c(String key) {
        Object v = values.get(key);
        return v instanceof Byte ? (Byte) v : 0;
    }

    public void func_74774_a(String key, byte value) {
        values.put(key, value);
        types.put(key, TYPE_BYTE);
    }

    public String func_74779_i(String key) {
        Object v = values.get(key);
        return v instanceof String ? (String) v : "";
    }

    public void func_74778_a(String key, String value) {
        values.put(key, value);
        types.put(key, TYPE_STRING);
    }

    public boolean func_74767_n(String key) {
        Object v = values.get(key);
        return v instanceof Boolean ? (Boolean) v : false;
    }

    public void func_74757_a(String key, boolean value) {
        values.put(key, value);
    }

    public void func_74782_a(String key, NBTBase value) {
        throw new UnsupportedOperationException("stub");
    }
}
