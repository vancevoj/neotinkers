package neotinkers.legacy.mc;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BannerPattern;

import java.util.HashMap;
import java.util.Map;

/**
 * Banner patterns were a built in registry with short hash names in 1.20.1 ("bs", "cre"...); in 1.21.1 they are a
 * data driven registry keyed by id. The 1.20.1 hash names of the vanilla patterns are kept here.
 */
public final class LegacyBanners {
    private static final Map<String, String> HASH_BY_PATH = new HashMap<>();
    private static final Map<String, String> PATH_BY_HASH = new HashMap<>();

    static {
        String[] pairs = {
            "base", "b", "square_bottom_left", "bl", "square_bottom_right", "br", "square_top_left", "tl", "square_top_right", "tr",
            "stripe_bottom", "bs", "stripe_top", "ts", "stripe_left", "ls", "stripe_right", "rs", "stripe_center", "cs",
            "stripe_middle", "ms", "stripe_downright", "drs", "stripe_downleft", "dls", "small_stripes", "ss", "cross", "cr",
            "straight_cross", "sc", "triangle_bottom", "bt", "triangle_top", "tt", "triangles_bottom", "bts", "triangles_top", "tts",
            "diagonal_left", "ld", "diagonal_up_right", "rd", "diagonal_up_left", "lud", "diagonal_right", "rud", "circle", "mc",
            "rhombus", "mr", "half_vertical", "vh", "half_horizontal", "hh", "half_vertical_right", "vhr",
            "half_horizontal_bottom", "hhb", "border", "bo", "curly_border", "cbo", "gradient", "gra", "gradient_up", "gru",
            "bricks", "bri", "globe", "glb", "creeper", "cre", "skull", "sku", "flower", "flo", "mojang", "moj", "piglin", "pig"
        };
        for (int i = 0; i < pairs.length; i += 2) {
            HASH_BY_PATH.put(pairs[i], pairs[i + 1]);
            PATH_BY_HASH.put(pairs[i + 1], pairs[i]);
        }
    }

    private LegacyBanners() {
    }

    /** {@code BuiltInRegistries.BANNER_PATTERN}: the banner pattern registry of the current world. */
    public static Registry<BannerPattern> registry() {
        RegistryAccess access = LegacyContext.live();
        if (access == null) {
            throw new IllegalStateException("banner patterns are not available before a world is loaded");
        }
        return access.registryOrThrow(Registries.BANNER_PATTERN);
    }

    /** {@code pattern.getHashname()}: the 1.20.1 short name, or the id for patterns that did not exist then. */
    public static String getHashname(BannerPattern pattern) {
        RegistryAccess access = LegacyContext.live();
        ResourceLocation id = access == null ? null : access.registryOrThrow(Registries.BANNER_PATTERN).getKey(pattern);
        if (id == null) {
            return pattern.assetId().toString();
        }
        String hash = id.getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE) ? HASH_BY_PATH.get(id.getPath()) : null;
        return hash != null ? hash : id.toString();
    }

    /** {@code BannerPattern.byHash(hash)}: null when unknown, like 1.20.1. */
    public static Holder<BannerPattern> byHash(String hash) {
        RegistryAccess access = LegacyContext.live();
        if (access == null || hash == null) {
            return null;
        }
        String path = PATH_BY_HASH.get(hash);
        ResourceLocation id = path != null ? ResourceLocation.withDefaultNamespace(path) : ResourceLocation.tryParse(hash);
        if (id == null) {
            return null;
        }
        return access.registryOrThrow(Registries.BANNER_PATTERN).getHolder(ResourceKey.create(Registries.BANNER_PATTERN, id)).orElse(null);
    }
}
