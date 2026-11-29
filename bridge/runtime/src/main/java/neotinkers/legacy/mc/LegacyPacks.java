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

    /** Forge 1.20.1 {@code Pack.Info}: the description, the data and resource pack formats, features, hidden */
    public record Info(Component description, int dataFormat, int resourceFormat, net.minecraft.world.flag.FeatureFlagSet requestedFeatures,
                       boolean hidden) {
        /** Vanilla 1.20.1's three argument form: one format for both pack types */
        public Info(Component description, int format, net.minecraft.world.flag.FeatureFlagSet requestedFeatures) {
            this(description, format, format, requestedFeatures, false);
        }

        public int getFormat(PackType type) {
            return type == PackType.SERVER_DATA ? dataFormat : resourceFormat;
        }
    }

    /**
     * 1.20.1 {@code Pack.create(id, title, required, resources, info, type, position, fixedPosition, source)}. The pack is a
     * built-in one of a translated addon, so its 1.20.1 pack format counts as compatible.
     */
    public static Pack create(String id, Component title, boolean required, ResourcesSupplier supplier, Info info, PackType type,
                              Pack.Position position, boolean fixedPosition, PackSource source) {
        PackLocationInfo location = new PackLocationInfo(id, title, source, Optional.empty());
        Pack.ResourcesSupplier resources = new Pack.ResourcesSupplier() {
            @Override
            public PackResources openPrimary(PackLocationInfo l) {
                return supplier.open(l.id());
            }

            @Override
            public PackResources openFull(PackLocationInfo l, Pack.Metadata metadata) {
                return supplier.open(l.id());
            }
        };
        Pack.Metadata metadata = new Pack.Metadata(info.description(), net.minecraft.server.packs.repository.PackCompatibility.COMPATIBLE,
                info.requestedFeatures(), java.util.List.of(), info.hidden());
        return new Pack(location, resources, metadata, new PackSelectionConfig(required, position, fixedPosition));
    }

    /** Forge's {@code PackMetadataSection.getPackFormat(type)}: 1.21.1 packs have one format */
    public static int packFormat(net.minecraft.server.packs.metadata.pack.PackMetadataSection section, PackType type) {
        return section.packFormat();
    }
}
