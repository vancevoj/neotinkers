package slimeknights.tconstruct.shared.command.argument;

import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.arguments.SerializableArgument;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.library.client.materials.MaterialTooltipCache;
import slimeknights.tconstruct.library.materials.MaterialRegistry;
import slimeknights.tconstruct.library.materials.definition.IMaterial;
import slimeknights.tconstruct.library.materials.definition.MaterialVariantId;

import java.util.Collection;
import java.util.concurrent.CompletableFuture;

/** Argument for a material variant type */
public class MaterialVariantArgument implements SerializableArgument.ContextFree<MaterialVariantId> {
  private static final MaterialVariantArgument INSTANCE = new MaterialVariantArgument();
  /** Argument type, since 26.4 every argument type sent to clients is serializable */
  public static final SerializableArgument.Type<MaterialVariantArgument> TYPE = SerializableArgument.singletonType(INSTANCE);

  private MaterialVariantArgument() {}

  /** Creates the argument */
  public static ArgumentType<MaterialVariantId> material() {
    return INSTANCE.toBrigadier();
  }

  @Override
  public SerializableArgument.Type<MaterialVariantArgument> type() {
    return TYPE;
  }

  /** Error called on invalid argument */
  private static final SimpleCommandExceptionType ERROR_INVALID = new SimpleCommandExceptionType(Component.translatable("argument.id.invalid"));

  /** Gets the tool stat from the context */
  public static MaterialVariantId getMaterial(CommandContext<CommandSourceStack> context, String name) {
    return context.getArgument(name, MaterialVariantId.class);
  }

  @Override
  public MaterialVariantId parse(StringReader reader) throws CommandSyntaxException {
    MaterialVariantId material = MaterialVariantId.read(TConstruct.MOD_ID, reader);
    if (material == null) {
      throw ERROR_INVALID.createWithContext(reader);
    }
    return material;
  }

  @Override
  public CompletableFuture<Suggestions> listSuggestions(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
    return TinkerSuggestionProvider.suggestResource(TConstruct.MOD_ID, MaterialRegistry.getInstance().getAllMaterials().stream().map(IMaterial::getIdentifier), builder, id -> id, MaterialTooltipCache::getColoredDisplayName);
  }

  @Override
  public Collection<String> getExamples() {
    return MaterialArgument.EXAMPLES;
  }
}
