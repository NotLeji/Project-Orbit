package mchorse.bbs_mod.forms.forms.lights.values;

import mchorse.bbs_mod.data.IMapSerializable;
import mchorse.bbs_mod.data.types.MapType;

import java.util.Arrays;

/**
 * Schema-driven base for grouped light properties animated as a single timeline track.
 */
public abstract class LightStruct <T extends LightStruct<T>> implements IMapSerializable
{
    protected static boolean flag(float value)
    {
        return value > 0.5F;
    }


    protected static float flag(boolean value)
    {
        return value ? 1F : 0F;
    }


    /**
     * Returns the ordered schema fields matching {@link #fields()}.
     */
    public abstract LightField[] schema();


    /**
     * Returns a freshly allocated array of current field values in schema order.
     */
    public abstract float[] fields();


    /**
     * Updates fields from values in schema order, clamping each to its schema bounds.
     */
    public abstract void setFields(float[] values);


    /**
     * Returns a deep copy of this struct.
     */
    public abstract T copy();


    @Override
    public void toData(MapType data)
    {
        LightField[] schema = this.schema();
        float[] values = this.fields();

        for (int i = 0; i < schema.length; i++)
        {
            data.putFloat(schema[i].key, values[i]);
        }
    }


    @Override
    public void fromData(MapType data)
    {
        LightField[] schema = this.schema();
        float[] values = this.fields();

        for (int i = 0; i < schema.length; i++)
        {
            if (data.has(schema[i].key))
            {
                values[i] = data.getFloat(schema[i].key);
            }
        }

        this.setFields(values);
    }


    @Override
    public boolean equals(Object obj)
    {
        if (obj == this)
        {
            return true;
        }

        if (obj == null || obj.getClass() != this.getClass())
        {
            return false;
        }

        return Arrays.equals(this.fields(), ((LightStruct<?>) obj).fields());
    }


    @Override
    public int hashCode()
    {
        return Arrays.hashCode(this.fields());
    }
}
