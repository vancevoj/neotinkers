package neotinkers.legacy.mc;

import net.minecraft.network.chat.Style;
import net.minecraft.world.item.Rarity;
import net.neoforged.fml.common.asm.enumextension.EnumProxy;

import java.util.function.UnaryOperator;

/**
 * Spare rarities added to {@link Rarity} through the runtime's enum extensions: 1.20.1 code made rarities with
 * {@code Rarity.create} at run time, which NeoForge 21.1 does not allow. Each spare's style forwards to a slot that
 * {@link LegacyRarities#create} fills. Only proxies live here (resolving them would run during enum initialization).
 */
public final class LegacyRarityProxies {
    static final int COUNT = 8;
    static final Slot[] SLOTS = new Slot[COUNT];

    static {
        for (int i = 0; i < COUNT; i++) {
            SLOTS[i] = new Slot();
        }
    }

    public static final EnumProxy<Rarity> R_0 = proxy(0);
    public static final EnumProxy<Rarity> R_1 = proxy(1);
    public static final EnumProxy<Rarity> R_2 = proxy(2);
    public static final EnumProxy<Rarity> R_3 = proxy(3);
    public static final EnumProxy<Rarity> R_4 = proxy(4);
    public static final EnumProxy<Rarity> R_5 = proxy(5);
    public static final EnumProxy<Rarity> R_6 = proxy(6);
    public static final EnumProxy<Rarity> R_7 = proxy(7);

    private LegacyRarityProxies() {
    }

    private static EnumProxy<Rarity> proxy(int i) {
        return new EnumProxy<>(Rarity.class, -1, "neotinkers_legacy:rarity_" + i, SLOTS[i]);
    }

    /** A style modifier that forwards to the one assigned later */
    static final class Slot implements UnaryOperator<Style> {
        volatile UnaryOperator<Style> delegate;

        @Override
        public Style apply(Style style) {
            UnaryOperator<Style> d = delegate;
            return d == null ? style : d.apply(style);
        }
    }
}
