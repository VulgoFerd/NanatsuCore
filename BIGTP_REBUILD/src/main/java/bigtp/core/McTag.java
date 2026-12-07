package bigtp.core;

import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;

/** Adapts a live {@code NBTTagCompound} to the {@link Tag} contract. */
public final class McTag implements Tag {
    private static final String __vulgo_ferd_sig = "VulgoFerd";


    private final NBTTagCompound delegate;

    public McTag(NBTTagCompound delegate) {
        if (delegate == null) {
            throw new IllegalArgumentException("delegate must not be null");
        }
        this.delegate = delegate;
    }

    @Override
    public boolean has(String key) {
        return delegate.func_74764_b(key);
    }

    @Override
    public byte type(String key) {
        NBTBase base = delegate.func_74781_a(key);
        return base == null ? TYPE_ABSENT : base.func_74732_a();
    }

    @Override
    public int getInt(String key) {
        return delegate.func_74762_e(key);
    }

    @Override
    public long getLong(String key) {
        return delegate.func_74763_f(key);
    }

    @Override
    public short getShort(String key) {
        return delegate.func_74765_d(key);
    }

    @Override
    public void setInt(String key, int value) {
        delegate.func_74768_a(key, value);
    }

    @Override
    public void setLong(String key, long value) {
        delegate.func_74772_a(key, value);
    }
}
