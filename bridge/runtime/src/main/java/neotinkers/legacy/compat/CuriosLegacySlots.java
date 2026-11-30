package neotinkers.legacy.compat;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import neotinkers.legacy.LegacyRuntime;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.InterModComms;
import net.neoforged.neoforge.event.AddPackFindersEvent;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentSkipListSet;
import java.util.function.Supplier;

/**
 * Curios slot types that 1.20.1 addons register through IMC ({@code InterModComms.sendTo("curios", "register_type", ...)}).
 * Curios 5 on 1.20.1 gave every slot type registered that way to players. Curios 9 on 1.21.1 still registers them, but
 * only gives players the slots named in {@code curios/entities} data, so an addon that relied on IMC (Tinkers' Jewelry's
 * rings, Tinker's Newlife) had slot types nobody could use. Legacy IMC calls pass through here, which notes the slot ids;
 * a required built-in data pack then assigns exactly those slots to players, as Curios 5 did. Curios is reached by
 * reflection, so this class needs nothing from it.
 */
public final class CuriosLegacySlots {
    private static final Set<String> SLOTS = new ConcurrentSkipListSet<>();
    private static final String PACK_ID = "neotinkers_legacy_curios_slots";
    private static final ResourceLocation FILE = ResourceLocation.fromNamespaceAndPath(LegacyRuntime.MOD_ID, "curios/entities/legacy_imc_slots.json");

    private CuriosLegacySlots() {
    }

    public static void init(IEventBus modBus) {
        modBus.addListener(CuriosLegacySlots::packs);
    }

    /** Forge's {@code InterModComms.sendTo(modId, method, thing)} */
    public static boolean sendTo(String modId, String method, Supplier<?> thing) {
        return InterModComms.sendTo(modId, method, note(modId, method, thing));
    }

    /** Forge's {@code InterModComms.sendTo(senderModId, modId, method, thing)} */
    public static boolean sendTo(String senderModId, String modId, String method, Supplier<?> thing) {
        return InterModComms.sendTo(senderModId, modId, method, note(modId, method, thing));
    }

    /** Notes the slot ids of a Curios slot registration; the message is made once and handed on as it was. */
    private static Supplier<?> note(String modId, String method, Supplier<?> thing) {
        if (!"curios".equals(modId) || !"register_type".equals(method) || thing == null) {
            return thing;
        }
        Object message = thing.get();
        if (message instanceof Iterable<?> messages) {
            for (Object m : messages) {
                noteOne(m);
            }
        } else {
            noteOne(message);
        }
        return () -> message;
    }

    private static void noteOne(Object message) {
        if (message == null || !message.getClass().getName().equals("top.theillusivec4.curios.api.SlotTypeMessage")) {
            return;
        }
        try {
            Object id = message.getClass().getMethod("getIdentifier").invoke(message);
            if (id instanceof String s && !s.isEmpty()) {
                SLOTS.add(s);
            }
        } catch (ReflectiveOperationException e) {
            LegacyRuntime.LOG.warn("Cannot read a legacy Curios slot registration", e);
        }
    }

    private static void packs(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.SERVER_DATA) {
            return;
        }
        // the repository is read when a world loads, after IMC: an empty set means no legacy addon asked for slots
        event.addRepositorySource(consumer -> {
            if (SLOTS.isEmpty()) {
                return;
            }
            PackLocationInfo location = new PackLocationInfo(PACK_ID, Component.literal("Neo Tinkers' legacy Curios slots"), PackSource.BUILT_IN,
                    Optional.of(new net.minecraft.server.packs.repository.KnownPack(LegacyRuntime.MOD_ID, "curios_slots", "1")));
            Pack pack = Pack.readMetaAndCreate(location, new Pack.ResourcesSupplier() {
                @Override
                public PackResources openPrimary(PackLocationInfo info) {
                    return new SlotPack(info);
                }

                @Override
                public PackResources openFull(PackLocationInfo info, Pack.Metadata metadata) {
                    return new SlotPack(info);
                }
            }, PackType.SERVER_DATA, new PackSelectionConfig(true, Pack.Position.TOP, false));
            if (pack != null) {
                consumer.accept(pack);
            }
        });
    }

    /** {@code curios/entities} JSON giving players every slot type legacy addons registered through IMC */
    private static byte[] file() {
        JsonObject json = new JsonObject();
        JsonArray entities = new JsonArray();
        entities.add("minecraft:player");
        json.add("entities", entities);
        JsonArray slots = new JsonArray();
        new TreeSet<>(SLOTS).forEach(slots::add);
        json.add("slots", slots);
        return json.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static final class SlotPack implements PackResources {
        private final PackLocationInfo location;
        private byte[] file;

        SlotPack(PackLocationInfo location) {
            this.location = location;
        }

        private byte[] bytes() {
            if (file == null) {
                file = file();
            }
            return file;
        }

        @Override
        public IoSupplier<InputStream> getRootResource(String... elements) {
            return null;
        }

        @Override
        public IoSupplier<InputStream> getResource(PackType type, ResourceLocation id) {
            return type == PackType.SERVER_DATA && id.equals(FILE) ? () -> new ByteArrayInputStream(bytes()) : null;
        }

        @Override
        public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
            if (type == PackType.SERVER_DATA && namespace.equals(FILE.getNamespace()) && FILE.getPath().startsWith(path + "/")) {
                output.accept(FILE, () -> new ByteArrayInputStream(bytes()));
            }
        }

        @Override
        public Set<String> getNamespaces(PackType type) {
            return type == PackType.SERVER_DATA ? Set.of(FILE.getNamespace()) : Set.of();
        }

        @Override
        public <T> T getMetadataSection(MetadataSectionSerializer<T> serializer) {
            if (!serializer.getMetadataSectionName().equals("pack")) {
                return null;
            }
            JsonObject pack = new JsonObject();
            pack.addProperty("pack_format", SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA));
            pack.addProperty("description", "Curios slots 1.20.1 addons registered through IMC");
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
