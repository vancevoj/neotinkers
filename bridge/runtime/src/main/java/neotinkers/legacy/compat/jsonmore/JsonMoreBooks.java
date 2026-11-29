/*
 * Ported from JSON More 1.20.1 (https://github.com/Qikahome/JsonMore) by Qikahome, MIT license, to NeoForge 1.21.1,
 * JSON Things 0.13.7 and Neo Tinkers' by the Neo Tinkers' addon bridge. JSON More for 1.21.1 dropped its Tinkers and
 * Mantle parts; 1.20.1 JSON Things addons that use them (Tinkers' Useful Items) get them from here.
 */
package neotinkers.legacy.compat.jsonmore;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import slimeknights.mantle.client.book.BookLoader;
import slimeknights.mantle.client.book.BookScreenOpener;
import slimeknights.mantle.client.book.data.BookData;
import slimeknights.mantle.client.book.repository.FileRepository;
import slimeknights.mantle.client.book.transformer.BookTransformer;
import slimeknights.tconstruct.library.client.book.sectiontransformer.ModifierSectionTransformer;
import slimeknights.tconstruct.library.client.book.sectiontransformer.ModifierTagInjectorTransformer;
import slimeknights.tconstruct.library.client.book.sectiontransformer.ToolSectionTransformer;
import slimeknights.tconstruct.library.client.book.sectiontransformer.ToolTagInjectorTransformer;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * Books of {@code jsonmore:book} items: registered with Mantle on the client when the item is parsed, their book data
 * entries (repository and transformers, by id) applied at client setup, as JSON More's Mantle plugin did.
 */
public final class JsonMoreBooks {
    /** book id to its book_data entries; filled on both sides, used on the client */
    static final Map<ResourceLocation, JsonArray> DEFINITIONS = new LinkedHashMap<>();

    private JsonMoreBooks() {
    }

    static void define(ResourceLocation id, JsonArray data) {
        DEFINITIONS.put(id, data);
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            Client.register(id);
        }
    }

    /** The book screen of a book item (client only). */
    static BookScreenOpener get(ResourceLocation id) {
        return Client.BOOKS.get(id);
    }

    static void onClientSetup() {
        Client.applyTransformers();
    }

    /** Client side: Mantle's book classes */
    static final class Client {
        static final Map<ResourceLocation, BookData> BOOKS = new LinkedHashMap<>();
        private static final Map<ResourceLocation, BiConsumer<JsonObject, BookData>> TRANSFORMERS = new LinkedHashMap<>();
        private static Font unicode;

        static {
            TRANSFORMERS.put(ResourceLocation.parse("mantle:index"), (json, book) -> book.addTransformer(BookTransformer.indexTranformer()));
            TRANSFORMERS.put(ResourceLocation.parse("mantle:padding"), (json, book) -> book.addTransformer(BookTransformer.paddingTransformer()));
            TRANSFORMERS.put(ResourceLocation.parse("mantle:content_table"), (json, book) -> book.addTransformer(BookTransformer.contentTableTransformer()));
            TRANSFORMERS.put(ResourceLocation.parse("mantle:repository"), (json, book) -> {
                if (json == null || !json.has("id")) {
                    throw new IllegalArgumentException("mantle:repository requires a JSON object with 'id' field");
                }
                book.addRepository(new FileRepository(ResourceLocation.parse(json.get("id").getAsString())));
            });
            TRANSFORMERS.put(ResourceLocation.parse("mantle:set_unicode"), (json, book) -> book.fontRenderer = unicodeFont());
            TRANSFORMERS.put(ResourceLocation.parse("tconstruct:tool_tag_injector"), (json, book) -> book.addTransformer(ToolTagInjectorTransformer.INSTANCE));
            TRANSFORMERS.put(ResourceLocation.parse("tconstruct:modifier_tag_injector"), (json, book) -> book.addTransformer(ModifierTagInjectorTransformer.INSTANCE));
            TRANSFORMERS.put(ResourceLocation.parse("tconstruct:tool_section"), (json, book) -> {
                if (json == null) {
                    book.addTransformer(ToolSectionTransformer.INSTANCE);
                } else if (json.has("tool_type")) {
                    book.addTransformer(new ToolSectionTransformer(GsonHelper.getAsString(json, "tool_type"),
                            GsonHelper.getAsBoolean(json, "large_title", false), GsonHelper.getAsBoolean(json, "center_title", false)));
                } else {
                    neotinkers.legacy.LegacyRuntime.LOG.warn("tconstruct:tool_section object form requires 'tool_type'; using the default");
                    book.addTransformer(ToolSectionTransformer.INSTANCE);
                }
            });
            TRANSFORMERS.put(ResourceLocation.parse("tconstruct:modifier_section"), (json, book) -> {
                if (json == null) {
                    book.addTransformer(ModifierSectionTransformer.INSTANCE);
                } else if (json.has("modifier_type")) {
                    book.addTransformer(new ModifierSectionTransformer(GsonHelper.getAsString(json, "modifier_type"),
                            GsonHelper.getAsBoolean(json, "large_title", false), GsonHelper.getAsBoolean(json, "center_title", false)));
                } else {
                    neotinkers.legacy.LegacyRuntime.LOG.warn("tconstruct:modifier_section object form requires 'modifier_type'; using the default");
                    book.addTransformer(ModifierSectionTransformer.INSTANCE);
                }
            });
        }

        private Client() {
        }

        static void register(ResourceLocation id) {
            BOOKS.put(id, BookLoader.registerBook(id, false, false));
        }

        static void applyTransformers() {
            for (Map.Entry<ResourceLocation, JsonArray> e : DEFINITIONS.entrySet()) {
                BookData book = BOOKS.get(e.getKey());
                if (book == null) {
                    continue;
                }
                for (JsonElement element : e.getValue()) {
                    ResourceLocation id;
                    JsonObject json = null;
                    if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
                        id = ResourceLocation.parse(element.getAsString());
                    } else if (element.isJsonObject()) {
                        json = element.getAsJsonObject();
                        id = ResourceLocation.parse(GsonHelper.getAsString(json, "type"));
                    } else {
                        neotinkers.legacy.LegacyRuntime.LOG.error("Book data of {} must be a string or an object: {}", e.getKey(), element);
                        continue;
                    }
                    BiConsumer<JsonObject, BookData> transformer = TRANSFORMERS.get(id);
                    if (transformer == null) {
                        neotinkers.legacy.LegacyRuntime.LOG.error("Book data transformer not found for book {}: {}", e.getKey(), id);
                        continue;
                    }
                    transformer.accept(json, book);
                }
            }
        }

        /** The uniform (unicode) font, as JSON More made it */
        @SuppressWarnings("unchecked")
        private static Font unicodeFont() {
            if (unicode == null) {
                unicode = new Font(rl -> {
                    try {
                        Object manager = null;
                        for (java.lang.reflect.Field f : Minecraft.class.getDeclaredFields()) {
                            if (f.getType() == net.minecraft.client.gui.font.FontManager.class) {
                                f.setAccessible(true);
                                manager = f.get(Minecraft.getInstance());
                            }
                        }
                        for (java.lang.reflect.Field f : net.minecraft.client.gui.font.FontManager.class.getDeclaredFields()) {
                            if (Map.class.isAssignableFrom(f.getType())) {
                                f.setAccessible(true);
                                Object set = ((Map<ResourceLocation, FontSet>) f.get(manager)).get(Minecraft.UNIFORM_FONT);
                                if (set != null) {
                                    return (FontSet) set;
                                }
                            }
                        }
                    } catch (ReflectiveOperationException e) {
                        neotinkers.legacy.LegacyRuntime.LOG.warn("Unicode book font unavailable", e);
                    }
                    throw new IllegalStateException("no uniform font");
                }, false);
            }
            return unicode;
        }
    }
}
