package neotinkers.legacy.forge.network;

import neotinkers.legacy.forge.network.simple.SimpleChannel;
import net.minecraft.resources.ResourceLocation;

import java.util.Objects;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Forge's {@code NetworkRegistry}: creates simple channels. All legacy channels travel inside one NeoForge payload of
 * the runtime (see {@link LegacyChannels}); protocol versions are kept for the addon but not negotiated, since both
 * sides run the same translated addons.
 */
public final class NetworkRegistry {
    public static final String ABSENT = "ABSENT";
    public static final String ACCEPTVANILLA = "ALLOWVANILLA";

    private NetworkRegistry() {
    }

    public static SimpleChannel newSimpleChannel(ResourceLocation name, Supplier<String> networkProtocolVersion,
                                                 Predicate<String> clientAcceptedVersions, Predicate<String> serverAcceptedVersions) {
        return LegacyChannels.create(name, networkProtocolVersion.get());
    }

    public static Predicate<String> acceptMissingOr(String version) {
        return acceptMissingOr(version::equals);
    }

    public static Predicate<String> acceptMissingOr(Predicate<String> versionCheck) {
        return versionCheck.or(ABSENT::equals).or(ACCEPTVANILLA::equals);
    }

    /** Forge's fluent channel builder. */
    public static final class ChannelBuilder {
        private ResourceLocation name;
        private Supplier<String> version = () -> "1";

        private ChannelBuilder() {
        }

        public static ChannelBuilder named(ResourceLocation name) {
            ChannelBuilder builder = new ChannelBuilder();
            builder.name = name;
            return builder;
        }

        public ChannelBuilder networkProtocolVersion(Supplier<String> version) {
            this.version = version;
            return this;
        }

        public ChannelBuilder clientAcceptedVersions(Predicate<String> accepted) {
            return this;
        }

        public ChannelBuilder serverAcceptedVersions(Predicate<String> accepted) {
            return this;
        }

        public SimpleChannel simpleChannel() {
            return LegacyChannels.create(Objects.requireNonNull(name, "channel name"), version.get());
        }
    }
}
