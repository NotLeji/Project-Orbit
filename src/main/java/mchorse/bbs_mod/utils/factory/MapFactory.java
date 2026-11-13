package mchorse.bbs_mod.utils.factory;

import mchorse.bbs_mod.resources.Link;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Basic implementation of factory based on a map of
 * String key and Class value
 */
public class MapFactory <T, D> implements IFactory<T, D>
{
    protected Map<Link, Class<? extends T>> factory = new LinkedHashMap<>();
    protected Map<Class<? extends T>, Link> factoryInverse = new LinkedHashMap<>();

    protected Map<Link, D> data = new HashMap<>();
    protected Map<Link, Link> aliases = new HashMap<>();

    public MapFactory<T, D> copy()
    {
        MapFactory<T, D> factory = new MapFactory<>();

        for (Map.Entry<Link, Class<? extends T>> entry : this.factory.entrySet())
        {
            factory.register(entry.getKey(), entry.getValue(), this.data.get(entry.getKey()));
        }

        for (Map.Entry<Link, Link> entry : this.aliases.entrySet())
        {
            factory.alias(entry.getKey(), entry.getValue());
        }
        return factory;
    }

    public MapFactory<T, D> register(Link type, Class<? extends T> clazz)
    {
        return this.register(type, clazz, null);
    }

    public MapFactory<T, D> register(Link type, Class<? extends T> clazz, D data)
    {
        this.factory.put(type, clazz);
        this.factoryInverse.put(clazz, type);
        this.data.put(type, data);

        return this;
    }

    public MapFactory<T, D> unregister(Link type)
    {
        Class<? extends T> clazz = this.factory.remove(type);

        this.factoryInverse.remove(clazz);
        this.data.remove(type);

        return this;
    }

    /**
     * Registers a legacy id alias that resolves to {@code canonical} during lookup and creation
     * without adding the alias to {@link #getKeys()} or {@link #factoryInverse}.
     */
    public MapFactory<T, D> alias(Link legacy, Link canonical)
    {
        if (legacy != null && canonical != null)
        {
            this.aliases.put(legacy, canonical);
        }

        return this;
    }

    public Link resolveAlias(Link type)
    {
        if (type == null)
        {
            return null;
        }

        return this.aliases.getOrDefault(type, type);
    }

    public Link getTypeSilent(T object)
    {
        /* A stand-in answers for the type it stands in for, so saving one writes back the type
         * the data named rather than failing over a class this factory never registered. */
        if (object instanceof IUnknownType unknown)
        {
            return unknown.getUnknownType();
        }

        return this.factoryInverse.get(object.getClass());
    }

    @Override
    public Link getType(T object)
    {
        Link type = this.getTypeSilent(object);

        if (type != null)
        {
            return type;
        }

        throw new IllegalStateException("Object " + object.getClass() + " is not part of this factory!");
    }

    public Class<? extends T> getTypeClass(String type)
    {
        return this.getTypeClass(Link.create(type));
    }

    public Class<? extends T> getTypeClass(Link type)
    {
        return this.factory.get(this.resolveAlias(type));
    }

    @Override
    public T create(Link type)
    {
        Class<? extends T> clazz = this.factory.get(this.resolveAlias(type));

        if (clazz != null)
        {
            try
            {
                return clazz.getConstructor().newInstance();
            }
            catch (Exception e)
            {}
        }

        throw new IllegalStateException("Object type " + type + " is not part of this factory!");
    }

    @Override
    public D getData(T object)
    {
        return this.data.get(this.getTypeSilent(object));
    }

    @Override
    public D getData(Link type)
    {
        return this.data.get(this.resolveAlias(type));
    }

    @Override
    public Collection<Link> getKeys()
    {
        return this.factory.keySet();
    }
}
