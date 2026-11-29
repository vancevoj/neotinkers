package neotinkers.legacy.mc;

import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;

import java.nio.file.Path;
import java.util.Optional;

/** Built-in resource packs the 1.20.1 way: a pack id and a supplier that opens it by id. */
public final class LegacyPacks {
    private LegacyPacks() {
    }

    /** 1.20.1 {@code Pack.ResourcesSupplier} */
    @FunctionalInterface
    public interface ResourcesSupplier {
        PackResources open(String id);
    }

    public static Pack readMetaAndCreate(String id, Component title, boolean required, ResourcesSupplier supplier, PackType type,
                                         Pack.Position position, PackSource source) {
        PackLocationInfo info = new PackLocationInfo(id, title, source, Optional.empty());
        Pack.ResourcesSupplier resources = new Pack.ResourcesSupplier() {
            @Override
            public PackResources openPrimary(PackLocationInfo location) {
                return supplier.open(location.id());
            }

            @Override
            public PackResources openFull(PackLocationInfo location, Pack.Metadata metadata) {
                return supplier.open(location.id());
            }
        };
        return Pack.readMetaAndCreate(info, resources, type, new PackSelectionConfig(required, position, false));
    }

    /** Vanilla 1.20.1 {@code new PathPackResources(name, root, builtin)} */
    public static PathPackResources pathResources(String name, Path root, boolean builtin) {
        return new PathPackResources(new PackLocationInfo(name, Component.literal(name), PackSource.BUILT_IN, Optional.empty()), root);
    }

    /** Forge 1.20.1 {@code new PathPackResources(name, builtin, root)} */
    public static PathPackResources forgePathResources(String name, boolean builtin, Path root) {
        return pathResources(name, root, builtin);
    }
}
