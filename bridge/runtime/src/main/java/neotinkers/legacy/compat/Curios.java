package neotinkers.legacy.compat;

import neotinkers.legacy.forge.common.util.LazyOptional;
import net.minecraft.world.entity.LivingEntity;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;

/**
 * Curios API members whose shape changed between Curios 5 on 1.20.1 and Curios 9 on 1.21.1. Reached by reflection, so
 * this class needs nothing from Curios.
 */
public final class Curios {
    private static volatile Method getCuriosInventory;

    private Curios() {
    }

    /** {@code CuriosApi.getCuriosInventory(entity)}: a LazyOptional on 1.20.1, an Optional on 1.21.1 */
    public static LazyOptional<Object> getCuriosInventory(LivingEntity entity) {
        try {
            Method m = getCuriosInventory;
            if (m == null) {
                Class<?> api = Class.forName("top.theillusivec4.curios.api.CuriosApi", true, Curios.class.getClassLoader());
                m = api.getMethod("getCuriosInventory", LivingEntity.class);
                getCuriosInventory = m;
            }
            Optional<?> inventory = (Optional<?>) m.invoke(null, entity);
            if (inventory.isEmpty()) {
                return LazyOptional.empty();
            }
            Object handler = inventory.get();
            return LazyOptional.of(() -> handler);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Curios has no getCuriosInventory(LivingEntity)", e);
        }
    }

    /**
     * {@code CuriosApi.getSlotUuid(slotContext)}, gone in Curios 9 (slots are named by id): the same UUID Curios 5 made,
     * from the slot's identifier and index.
     */
    public static UUID getSlotUuid(Object slotContext) {
        try {
            Object identifier = slotContext.getClass().getMethod("identifier").invoke(slotContext);
            Object index = slotContext.getClass().getMethod("index").invoke(slotContext);
            return UUID.nameUUIDFromBytes((identifier + "" + index).getBytes(StandardCharsets.UTF_8));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("not a Curios slot context: " + slotContext, e);
        }
    }
}
