package slimeknights.tconstruct.shared.command.argument;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import com.mojang.serialization.MapCodec;
import lombok.AccessLevel;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.arguments.SerializableArgument;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.Dynamic2CommandExceptionType;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import lombok.RequiredArgsConstructor;
import net.minecraft.commands.CommandSourceStack;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.library.tools.stat.IToolStat;
import slimeknights.tconstruct.library.tools.stat.ToolStatId;
import slimeknights.tconstruct.library.tools.stat.ToolStats;
import slimeknights.tconstruct.library.utils.IdParser;

import java.util.Arrays;
import java.util.Collection;
import java.util.concurrent.CompletableFuture;

/** Argument for a tool stat type */
@SuppressWarnings("rawtypes")
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public class ToolStatArgument<T extends IToolStat> implements SerializableArgument.ContextFree<T> {
  /** Unfiltered argument, used by clients for suggestions. The server still checks the filter when running the command. */
  private static final ToolStatArgument<IToolStat> ANY = new ToolStatArgument<>(IToolStat.class);
  /**
   * Argument type, since 26.4 every argument type sent to clients is serializable. The filter is not sent, same as before:
   * every instance writes nothing and reads back as {@link #ANY}. {@code StreamCodec.unit} would refuse filtered instances.
   */
  public static final SerializableArgument.Type<ToolStatArgument<?>> TYPE = new SerializableArgument.Type<>(
    MapCodec.unit(ANY), StreamCodec.<ByteBuf, ToolStatArgument<?>>of((buf, argument) -> {}, buf -> ANY));
  private static final Collection<String> EXAMPLES = Arrays.asList("tconstruct:mining_speed", "tconstruct:durability");
  // 26.3 dev only allows strings, numbers and components as translation arguments
  private static final DynamicCommandExceptionType NOT_FOUND = new DynamicCommandExceptionType(name -> TConstruct.makeTranslation("command", "stat_type.not_found", String.valueOf(name)));
  private static final Dynamic2CommandExceptionType WRONG_TYPE = new Dynamic2CommandExceptionType((name, clazz) -> TConstruct.makeTranslation("command", "stat_type.wrong_type", String.valueOf(name), String.valueOf(clazz)));

  /** Filter to limit types of tool stats supported */
  private final Class<T> filter;

  /** Creates a stat type argument for any tool stat */
  public static ArgumentType<IToolStat> stat() {
    return stat(IToolStat.class);
  }

  /** Creates a stat type argument for tool stats of the given class */
  public static <T extends IToolStat> ArgumentType<T> stat(Class<T> filter) {
    return new ToolStatArgument<>(filter).toBrigadier();
  }

  @SuppressWarnings({"unchecked", "rawtypes"})
  @Override
  public SerializableArgument.Type<? extends SerializableArgument.ContextFree<T>> type() {
    return (SerializableArgument.Type) TYPE;
  }

  /** Gets the tool stat from the context */
  public static IToolStat<?> getStat(CommandContext<CommandSourceStack> context, String name) {
    return context.getArgument(name, IToolStat.class);
  }

  @Override
  public T parse(StringReader reader) throws CommandSyntaxException {
    ToolStatId name = new ToolStatId(IdParser.read(TConstruct.MOD_ID, reader));
    IToolStat<?> stat = ToolStats.getToolStat(name);
    if (stat == null) {
      throw NOT_FOUND.createWithContext(reader, name);
    }
    if (!filter.isInstance(stat)) {
      throw WRONG_TYPE.createWithContext(reader, name, filter.getSimpleName());
    }
    return filter.cast(stat);
  }

  @Override
  public CompletableFuture<Suggestions> listSuggestions(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
    return TinkerSuggestionProvider.suggestResource(TConstruct.MOD_ID, ToolStats.getAllStats().stream().filter(filter::isInstance), builder, IToolStat::getName, IToolStat::getPrefix);
  }

  @Override
  public Collection<String> getExamples() {
    return EXAMPLES;
  }
}
