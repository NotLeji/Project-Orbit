package mchorse.bbs_mod.forms.renderers.mob;

import com.mojang.datafixers.util.Pair;
import mchorse.bbs_mod.mixin.client.BoatEntityRendererAccessor;
import mchorse.bbs_mod.mixin.client.MinecartEntityRendererAccessor;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.CompositeEntityModel;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.entity.Entity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.util.Identifier;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Resolves the backing vanilla {@link EntityModel} for both living and non-living entity renderers
 * (Minecart, Boat, Trident, Evoker Fangs, Shulker Bullet, etc.).
 */
public class MobModelResolver
{
    private static final Map<Class<?>, Optional<Field>> MODEL_FIELD_CACHE = new ConcurrentHashMap<>();


    public static EntityModel<?> resolveModel(EntityRenderer<?> renderer, Entity entity)
    {
        if (renderer == null)
        {
            return null;
        }

        if (renderer instanceof LivingEntityRenderer<?, ?> living)
        {
            return living.getModel();
        }

        if (renderer instanceof MinecartEntityRendererAccessor minecart)
        {
            return minecart.bbs$getModel();
        }

        if (renderer instanceof BoatEntityRendererAccessor boat && entity instanceof BoatEntity boatEntity)
        {
            Map<BoatEntity.Type, Pair<Identifier, CompositeEntityModel<BoatEntity>>> map = boat.bbs$getTexturesAndModels();

            if (map != null)
            {
                Pair<Identifier, CompositeEntityModel<BoatEntity>> pair = map.get(boatEntity.getVariant());

                if (pair != null)
                {
                    return pair.getSecond();
                }
            }
        }

        return resolveModelReflectively(renderer);
    }


    private static EntityModel<?> resolveModelReflectively(EntityRenderer<?> renderer)
    {
        Optional<Field> field = MODEL_FIELD_CACHE.computeIfAbsent(renderer.getClass(), MobModelResolver::findModelField);

        if (field.isEmpty())
        {
            return null;
        }

        try
        {
            Object value = field.get().get(renderer);

            return value instanceof EntityModel<?> model ? model : null;
        }
        catch (IllegalAccessException ignored)
        {
            return null;
        }
    }


    private static Optional<Field> findModelField(Class<?> type)
    {
        Class<?> current = type;

        while (current != null && current != Object.class)
        {
            for (Field field : current.getDeclaredFields())
            {
                if (EntityModel.class.isAssignableFrom(field.getType()))
                {
                    field.setAccessible(true);

                    return Optional.of(field);
                }
            }

            current = current.getSuperclass();
        }

        return Optional.empty();
    }
}
