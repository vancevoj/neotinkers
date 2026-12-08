package slimeknights.tconstruct.shared.command.argument;

import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.arguments.SerializableArgument;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.commands.CommandSourceStack;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.library.client.materials.MaterialTooltipCache;
import slimeknights.tconstruct.library.materials.MaterialRegistry;
import slimeknights.tconstruct.library.materials.definition.IMaterial;
import slimeknights.tconstruct.library.materials.definition.MaterialId;
import slimeknights.tconstruct.library.utils.IdParser;

import java.util.Arrays;
import java.util.Collection;
import java.util.concurrent.CompletableFuture;

/** Argument for a material type */
public class MaterialArgument implements SerializableArgument.ContextFree<IMaterial> {
  private static final MaterialArgument INSTANCE = new MaterialArgument();
  /** Argument type, since 26.4 every argument type sent to clients is serializable */
  public static final SerializableArgument.Type<MaterialArgument> TYPE = SerializableArgument.singletonType(INSTANCE);

  private MaterialArgument() {}

  /** Creates the argument */
  public static ArgumentType<IMaterial> material() {
    return INSTANCE.toBrigadier();
  }

  @Override
  public SerializableArgument.Type<MaterialArgument> type() {
    return TYPE;
  }

  static final Collection<String> EXAMPLES = Arrays.asList("tconstruct:wood", "tconstruct:iron");
  // 26.3 dev only allows strings, numbers and components as translation arguments
  private static final DynamicCommandExceptionType NOT_FOUND = new DynamicCommandExceptionType(name -> TConstruct.makeTranslation("command", "material.not_found", String.valueOf(name)));

  /** Gets the tool stat from the context */
  public static IMaterial getMaterial(CommandContext<CommandSourceStack> context, String name) {
    return context.getArgument(name, IMaterial.class);
  }

  @Override
  public IMaterial parse(StringReader reader) throws CommandSyntaxException {
    MaterialId name = new MaterialId(IdParser.read(TConstruct.MOD_ID, reader));
    IMaterial material = MaterialRegistry.getMaterial(name);
    if (material == IMaterial.UNKNOWN) {
      throw NOT_FOUND.createWithContext(reader, name);
    }
    return material;
  }

  @Override
  public CompletableFuture<Suggestions> listSuggestions(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
    return TinkerSuggestionProvider.suggestResource(TConstruct.MOD_ID, MaterialRegistry.getInstance().getAllMaterials().stream().map(IMaterial::getIdentifier), builder, id -> id, MaterialTooltipCache::getColoredDisplayName);
  }

  @Override
  public Collection<String> getExamples() {
    return EXAMPLES;
  }
}
