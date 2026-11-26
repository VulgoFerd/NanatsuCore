package bigtp.core;

/**
 * Minimal, Minecraft-independent view of a compound tag.
 *
 * <p>Kept deliberately tiny so that the TP storage rules can be unit tested without a
 * Minecraft runtime. {@link McTag} adapts a real {@code NBTTagCompound} to this interface.
 */
public interface Tag {

    /** True when a tag with this key exists, regardless of its type. */
    boolean has(String key);

    int getInt(String key);

    long getLong(String key);

    short getShort(String key);

    void setInt(String key, int value);

    void setLong(String key, long value);
}
