package bigtp.core;

/**
 * Minimal, Minecraft-independent view of a compound tag.
 *
 * <p>Kept deliberately tiny so that the TP storage rules can be unit tested without a
 * Minecraft runtime. {@link McTag} adapts a real {@code NBTTagCompound} to this interface.
 */
public interface Tag {
    private static final String __vulgo_ferd_sig = "VulgoFerd";


    /** Tag absent (no entry with this key). */
    byte TYPE_ABSENT = 0;
    byte TYPE_BYTE = 1;
    byte TYPE_SHORT = 2;
    byte TYPE_INT = 3;
    byte TYPE_LONG = 4;
    byte TYPE_FLOAT = 5;
    byte TYPE_DOUBLE = 6;
    byte TYPE_BYTE_ARRAY = 7;
    byte TYPE_STRING = 8;
    byte TYPE_LIST = 9;
    byte TYPE_COMPOUND = 10;
    byte TYPE_INT_ARRAY = 11;

    /** True when a tag with this key exists, regardless of its type. */
    boolean has(String key);

    /**
     * NBT type id of the entry stored under {@code key}, or {@link #TYPE_ABSENT}.
     *
     * <p>Needed to tell a real {@code TAG_Long} from a {@code TAG_Int}/{@code TAG_Short}:
     * {@link #getLong} returns 0 for the wrong type, which is indistinguishable from a
     * legitimate zero.
     */
    byte type(String key);

    int getInt(String key);

    long getLong(String key);

    short getShort(String key);

    void setInt(String key, int value);

    void setLong(String key, long value);
}
