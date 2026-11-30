package neotinkers.legacy.compat.kubejs;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * KubeJS 6's {@code RegistryInfo} for the builder types a 1.20.1 plugin adds ({@code RegistryInfo.ITEM.addType(...)} in
 * its init): kept until KubeJS 7 asks plugins for their builder types.
 */
public final class LegacyRegistryInfo {
    public static final LegacyRegistryInfo ITEM = new LegacyRegistryInfo(Registries.ITEM);
    public static final LegacyRegistryInfo BLOCK = new LegacyRegistryInfo(Registries.BLOCK);
    public static final LegacyRegistryInfo FLUID = new LegacyRegistryInfo(Registries.FLUID);

    private static final List<Object[]> PENDING = new ArrayList<>();

    private final ResourceKey<? extends Registry<?>> key;

    private LegacyRegistryInfo(ResourceKey<? extends Registry<?>> key) {
        this.key = key;
    }

    /** {@code RegistryInfo.addType(type, builderClass, factory)}: the factory is KubeJS's BuilderFactory */
    public static void addType(Object info, String type, Class<?> builderClass, Object factory) {
        synchronized (PENDING) {
            PENDING.add(new Object[] {((LegacyRegistryInfo) info).key, type, builderClass, factory});
        }
    }

    static void registerPendingTypes(Object registry) {
        List<Object[]> types;
        synchronized (PENDING) {
            types = new ArrayList<>(PENDING);
            PENDING.clear();
        }
        ClassLoader loader = registry.getClass().getClassLoader();
        for (Object[] t : types) {
            try {
                // through the public interfaces: the implementations are not public
                Method of = Class.forName("dev.latvian.mods.kubejs.registry.BuilderTypeRegistry", false, loader).getMethod("of", ResourceKey.class, Consumer.class);
                Class<?> factory = Class.forName("dev.latvian.mods.kubejs.registry.BuilderFactory", false, loader);
                Method addType = Class.forName("dev.latvian.mods.kubejs.registry.BuilderTypeRegistry$Callback", false, loader)
                        .getMethod("add", ResourceLocation.class, Class.class, factory);
                Consumer<Object> add = callback -> {
                    try {
                        addType.invoke(callback, ResourceLocation.parse((String) t[1]), t[2], t[3]);
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException("KubeJS builder type " + t[1] + " could not be added", e);
                    }
                };
                of.invoke(registry, t[0], add);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("KubeJS builder type " + t[1] + " could not be added", e);
            }
        }
    }
}
