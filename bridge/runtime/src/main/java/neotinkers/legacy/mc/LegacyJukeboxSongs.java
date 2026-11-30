package neotinkers.legacy.mc;

import com.google.gson.JsonObject;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.world.item.EitherHolder;
import net.minecraft.world.item.JukeboxPlayable;
import net.minecraft.world.item.JukeboxSong;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Jukebox songs for legacy music discs ({@link LegacyRecordItem}): a required built-in data pack holds a jukebox song per
 * disc (named like the disc), and each disc gets the jukebox component that points at it.
 */
public final class LegacyJukeboxSongs {
    private static final List<LegacyRecordItem> DISCS = new CopyOnWriteArrayList<>();
    private static final String PACK_ID = "neotinkers_legacy_jukebox_songs";

    private LegacyJukeboxSongs() {
    }

    static void add(LegacyRecordItem disc) {
        DISCS.add(disc);
    }

    public static void init(IEventBus modBus) {
        modBus.addListener(LegacyJukeboxSongs::components);
        modBus.addListener(LegacyJukeboxSongs::packs);
    }

    private static void components(ModifyDefaultComponentsEvent event) {
        for (LegacyRecordItem disc : DISCS) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(disc);
            event.modify(disc, builder -> builder.set(DataComponents.JUKEBOX_PLAYABLE,
                    new JukeboxPlayable(new EitherHolder<>(ResourceKey.create(Registries.JUKEBOX_SONG, id)), true)));
        }
    }

    private static void packs(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.SERVER_DATA) {
            return;
        }
        event.addRepositorySource(consumer -> {
            if (DISCS.isEmpty()) {
                return;
            }
            // a known pack: registry entries from packs without one are experimental in 1.21.1, and every world would
            // then warn about experimental settings
            PackLocationInfo location = new PackLocationInfo(PACK_ID, Component.literal("Neo Tinkers' legacy music discs"), PackSource.BUILT_IN,
                    Optional.of(new net.minecraft.server.packs.repository.KnownPack("neotinkers_legacy", "jukebox_songs", "1")));
            Pack pack = Pack.readMetaAndCreate(location, new Pack.ResourcesSupplier() {
                @Override
                public PackResources openPrimary(PackLocationInfo info) {
                    return new SongPack(info);
                }

                @Override
                public PackResources openFull(PackLocationInfo info, Pack.Metadata metadata) {
                    return new SongPack(info);
                }
            }, PackType.SERVER_DATA, new PackSelectionConfig(true, Pack.Position.TOP, false));
            if (pack != null) {
                consumer.accept(pack);
            }
        });
    }

    /** The songs as 1.21.1 jukebox song JSON, by resource path */
    private static Map<ResourceLocation, byte[]> files() {
        Map<ResourceLocation, byte[]> out = new LinkedHashMap<>();
        for (LegacyRecordItem disc : DISCS) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(disc);
            JsonObject json = new JsonObject();
            json.addProperty("sound_event", disc.getSound().getLocation().toString());
            JsonObject description = new JsonObject();
            description.addProperty("translate", disc.getDescriptionId() + ".desc");
            json.add("description", description);
            json.addProperty("length_in_seconds", disc.getLengthInTicks() / 20.0F);
            json.addProperty("comparator_output", disc.getAnalogOutput());
            out.put(ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "jukebox_song/" + id.getPath() + ".json"),
                    json.toString().getBytes(StandardCharsets.UTF_8));
        }
        return out;
    }

    private static final class SongPack implements PackResources {
        private final PackLocationInfo location;
        private Map<ResourceLocation, byte[]> files;

        SongPack(PackLocationInfo location) {
            this.location = location;
        }

        private Map<ResourceLocation, byte[]> files() {
            if (files == null) {
                files = LegacyJukeboxSongs.files();
            }
            return files;
        }

        @Override
        public IoSupplier<InputStream> getRootResource(String... elements) {
            return null;
        }

        @Override
        public IoSupplier<InputStream> getResource(PackType type, ResourceLocation location) {
            byte[] bytes = type == PackType.SERVER_DATA ? files().get(location) : null;
            return bytes == null ? null : () -> new ByteArrayInputStream(bytes);
        }

        @Override
        public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
            if (type != PackType.SERVER_DATA) {
                return;
            }
            files().forEach((id, bytes) -> {
                if (id.getNamespace().equals(namespace) && id.getPath().startsWith(path + "/")) {
                    output.accept(id, () -> new ByteArrayInputStream(bytes));
                }
            });
        }

        @Override
        public Set<String> getNamespaces(PackType type) {
            Set<String> out = new LinkedHashSet<>();
            if (type == PackType.SERVER_DATA) {
                files().keySet().forEach(id -> out.add(id.getNamespace()));
            }
            return out;
        }

        @Override
        public <T> T getMetadataSection(MetadataSectionSerializer<T> serializer) {
            if (!serializer.getMetadataSectionName().equals("pack")) {
                return null;
            }
            JsonObject pack = new JsonObject();
            pack.addProperty("pack_format", SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA));
            pack.addProperty("description", "Jukebox songs of 1.20.1 music discs");
            return serializer.fromJson(pack);
        }

        @Override
        public PackLocationInfo location() {
            return location;
        }

        @Override
        public void close() {
        }
    }
}
