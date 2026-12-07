package slimeknights.tconstruct.library.tools.layout;

import com.google.common.annotations.VisibleForTesting;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSerializer;
import com.google.gson.JsonSyntaxException;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.netty.handler.codec.DecoderException;
import lombok.RequiredArgsConstructor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import slimeknights.mantle.data.loadable.common.ItemStackLoadable;
import slimeknights.mantle.util.JsonHelper;
import slimeknights.tconstruct.library.recipe.partbuilder.Pattern;
import slimeknights.tconstruct.library.tools.item.IModifiableDisplay;
import slimeknights.tconstruct.library.tools.nbt.ToolDataComponents;
import slimeknights.tconstruct.library.utils.LegacyData;

import javax.annotation.Nullable;

/** Data holder for a button icon, currently supports item stack icons and pattern icons */
public abstract class LayoutIcon {
  /** JSON serializer for a layout button icon */
  public static final Serializer SERIALIZER = new Serializer();

  /** Empty icon, used primarily as a fallback */
  public static final LayoutIcon EMPTY = new LayoutIcon() {
    @Nullable
    @Override
    public <T> T getValue(Class<T> clazz) {
      return null;
    }

    @Override
    public void write(RegistryFriendlyByteBuf buffer) {
      buffer.writeEnum(Type.EMPTY);
    }

    @Override
    public JsonObject toJson() {
      return new JsonObject();
    }
  };

  /** Creates a stack icon */
  public static LayoutIcon ofItem(ItemStack stack) {
    return new ItemStackIcon(stack);
  }

  /** Creates an icon from a pattern */
  public static LayoutIcon ofPattern(Pattern pattern) {
    return new PatternIcon(pattern);
  }

  /** Gets the value of this icon, done this way to separate the drawing logic out */
  @Nullable
  public abstract <T> T getValue(Class<T> clazz);

  /** Reads the button icon from the buffer */
  public static LayoutIcon read(RegistryFriendlyByteBuf buffer) {
    Type type = buffer.readEnum(Type.class);
    switch (type) {
      case EMPTY: return EMPTY;
      case ITEM: {
        ItemStack stack = ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer);
        return new ItemStackIcon(stack);
      }
      case PATTERN: {
        Pattern pattern = new Pattern(buffer.readResourceLocation());
        return new PatternIcon(pattern);
      }
    }
    throw new DecoderException("Invalid LayoutButtonIcon " + type);
  }

  /** Writes this to the packet buffer */
  public abstract void write(RegistryFriendlyByteBuf buffer);

  /** Writes this object to json */
  public abstract JsonObject toJson();

  /** Icon drawing an item stack */
  @RequiredArgsConstructor @VisibleForTesting
  protected static class ItemStackIcon extends LayoutIcon {
    private final ItemStack stack;
    /** Stack to draw, see {@link #displayStack(ItemStack)} */
    @Nullable
    private ItemStack display;

    @SuppressWarnings("unchecked")
    @Override
    public <T> T getValue(Class<T> clazz) {
      if (clazz == ItemStack.class) {
        // created lazily, the display tool needs loaded tool definitions
        if (display == null) {
          display = displayStack(stack);
        }
        return (T) display;
      }
      return null;
    }

    /** A tool without tool data draws as a bare outline, so it draws as its display tool instead, the same as 1.20.1 layouts with materials */
    private static ItemStack displayStack(ItemStack stack) {
      if (stack.getItem() instanceof IModifiableDisplay display && !stack.has(ToolDataComponents.TOOL_DATA)) {
        ItemStack tool = display.getRenderTool();
        return stack.getCount() > 1 ? tool.copyWithCount(stack.getCount()) : tool;
      }
      return stack;
    }

    @Override
    public void write(RegistryFriendlyByteBuf buffer) {
      buffer.writeEnum(Type.ITEM);
      ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, stack);
    }

    @Override
    public JsonObject toJson() {
      // Mantle's item stack loadable writes custom data as the NBT and nothing else, so tool data goes in the NBT
      // the same as 1.20.1 layouts, the serializer moves it back to the tool data component
      ItemStack legacy = stack;
      CompoundTag tool = stack.get(ToolDataComponents.TOOL_DATA);
      if (tool != null && !tool.isEmpty()) {
        legacy = stack.copy();
        CompoundTag nbt = legacy.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        nbt.merge(tool);
        legacy.set(DataComponents.CUSTOM_DATA, CustomData.of(nbt));
      }
      JsonObject json = new JsonObject();
      ItemStackLoadable.OPTIONAL_ITEM_NBT.serialize(legacy, json);
      return json;
    }
  }

  /** Icon drawing a static patttern sprite */
  @RequiredArgsConstructor @VisibleForTesting
  protected static class PatternIcon extends LayoutIcon {
    private final Pattern pattern;

    @SuppressWarnings("unchecked")
    @Override
    public <T> T getValue(Class<T> clazz) {
      if (clazz == Pattern.class) {
        return (T) pattern;
      }
      return null;
    }

    @Override
    public void write(RegistryFriendlyByteBuf buffer) {
      buffer.writeEnum(Type.PATTERN);
      buffer.writeResourceLocation(pattern);
    }

    @Override
    public JsonObject toJson() {
      JsonObject json = new JsonObject();
      json.addProperty("pattern", pattern.toString());
      return json;
    }
  }

  /** enum of icon types for serialization */
  private enum Type {
    EMPTY,
    ITEM,
    PATTERN
  }

  /** Serializer class */
  protected static class Serializer implements JsonSerializer<LayoutIcon>, JsonDeserializer<LayoutIcon> {
    @Override
    public LayoutIcon deserialize(JsonElement json, java.lang.reflect.Type typeOfT, JsonDeserializationContext context) throws JsonParseException {
      JsonObject object = GsonHelper.convertToJsonObject(json, "button_icon");
      if (object.has("pattern")) {
        Pattern pattern = new Pattern(JsonHelper.getResourceLocation(object, "pattern"));
        return new PatternIcon(pattern);
      }
      if (object.has("item")) {
        ItemStack stack;
        JsonElement nbt = object.get("nbt");
        if (nbt != null && nbt.isJsonPrimitive()) {
          // 1.20.1 layouts write the NBT as a string, which Forge's item parser read but Mantle's does not
          JsonObject withoutNbt = object.deepCopy();
          withoutNbt.remove("nbt");
          stack = ItemStackLoadable.OPTIONAL_ITEM_NBT.deserialize(withoutNbt);
          if (!stack.isEmpty()) {
            try {
              stack.set(DataComponents.CUSTOM_DATA, CustomData.of(TagParser.parseTag(nbt.getAsString())));
            } catch (CommandSyntaxException e) {
              throw new JsonSyntaxException("Invalid NBT in layout icon: " + e.getMessage(), e);
            }
          }
        } else {
          stack = ItemStackLoadable.OPTIONAL_ITEM_NBT.deserialize(object);
        }
        // tool data in the NBT (our layouts, layouts from 1.20.1) loads as custom data
        LegacyData.migrateToolStack(stack);
        return new ItemStackIcon(stack);
      }
      // not sure why this would be needed, but might as well
      if (object.entrySet().isEmpty()) {
        return EMPTY;
      }
      throw new JsonSyntaxException("LayoutButtonIcon must have either pattern or item");
    }

    @Override
    public JsonElement serialize(LayoutIcon icon, java.lang.reflect.Type typeOfSrc, JsonSerializationContext context) {
      return icon.toJson();
    }
  }
}
