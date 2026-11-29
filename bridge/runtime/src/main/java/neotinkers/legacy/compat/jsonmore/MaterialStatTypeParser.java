/*
 * Ported from JSON More 1.20.1 (https://github.com/Qikahome/JsonMore) by Qikahome, MIT license, to NeoForge 1.21.1,
 * JSON Things 0.13.7 and Neo Tinkers' by the Neo Tinkers' addon bridge. JSON More for 1.21.1 dropped its Tinkers and
 * Mantle parts; 1.20.1 JSON Things addons that use them (Tinkers' Useful Items) get them from here.
 */
package neotinkers.legacy.compat.jsonmore;

import com.google.gson.JsonObject;
import dev.gigaherz.jsonthings.things.builders.BaseBuilder;
import dev.gigaherz.jsonthings.things.parsers.ThingParser;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.library.materials.MaterialRegistry;
import slimeknights.tconstruct.library.materials.stats.IMaterialStats;
import slimeknights.tconstruct.library.materials.stats.MaterialStatType;
import slimeknights.tconstruct.library.materials.stats.MaterialStatsId;
import slimeknights.tconstruct.library.tools.stat.ModifierStatsBuilder;

import java.util.List;
import java.util.function.Consumer;

/**
 * {@code material_stat_type} things: new Tinkers material stat types made in JSON, registered at common setup. JSON More's
 * {@code jsonmore:plain} type with its stat fields; only stat types without fields are needed by the addons the bridge
 * supports (Tinkers' Useful Items' torch head), so stat fields are reported and left out.
 */
public class MaterialStatTypeParser extends ThingParser<MaterialStatTypeParser.Builder> {
    public MaterialStatTypeParser() {
        super(GSON, "material_stat_type");
    }

    void registerAll() {
        processAndConsumeErrors(getThingType(), getBuilders(), b -> MaterialRegistry.getInstance().registerStatType(b.build()), BaseBuilder::getRegistryName);
    }

    @Override
    protected Builder processThing(ResourceLocation key, JsonObject data, Consumer<Builder> modification) {
        Builder builder = new Builder(this, key, data);
        modification.accept(builder);
        return builder;
    }

    /** Stats of a stat type without stat fields: no stats, as JSON More showed them */
    static final class PlainStats implements IMaterialStats {
        private static final List<Component> NO_STATS = List.of(IMaterialStats.makeTooltip(TConstruct.getResource("extra.no_stats")));
        MaterialStatType<PlainStats> type;

        @Override
        public MaterialStatType<?> getType() {
            return type;
        }

        @Override
        public List<Component> getLocalizedInfo() {
            return NO_STATS;
        }

        @Override
        public List<Component> getLocalizedDescriptions() {
            return List.of();
        }

        @Override
        public void apply(ModifierStatsBuilder builder, float scale) {
        }
    }

    public static class Builder extends BaseBuilder<MaterialStatType<?>, Builder> {
        private final MaterialStatType<?> type;

        Builder(ThingParser<Builder> parser, ResourceLocation key, JsonObject data) {
            super(parser, key);
            String kind = GsonHelper.getAsString(data, "type", "jsonmore:plain");
            if (!kind.equals("jsonmore:plain")) {
                throw new IllegalArgumentException("unknown material stat type kind " + kind);
            }
            if (data.has("stats") && !GsonHelper.getAsJsonArray(data, "stats").isEmpty()) {
                neotinkers.legacy.LegacyRuntime.LOG.warn("Material stat type {} has stat fields, which the bridge does not support yet; it has no stats", key);
            }
            PlainStats stats = new PlainStats();
            stats.type = MaterialStatType.singleton(new MaterialStatsId(key), stats);
            this.type = stats.type;
        }

        @Override
        protected String getThingTypeDisplayName() {
            return "Dynamic Material Stat Type";
        }

        @Override
        protected MaterialStatType<?> buildInternal() {
            return type;
        }
    }
}
