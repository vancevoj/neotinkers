package neotinkers.bridge.translator.verify;

import neotinkers.bridge.translator.util.Names;

/** Why a reference does not resolve on 1.21.1. Letters match the survey and the plan. */
public enum RefCategory {
    /** Minecraft 1.20.1 to 1.21.1 change (including the libraries Minecraft ships). */
    A_MINECRAFT("A"),
    /** Forge to NeoForge: any {@code net.minecraftforge} reference, owner or descriptor. */
    B_FORGE("B"),
    /** Tinkers' Construct or Mantle changed in Neo Tinkers' / Neo Mantle. */
    C_TINKERS("C"),
    /** A class of another mod that is not on the target classpath. */
    D_FOREIGN("D"),
    /** Inside the addon itself (its own hierarchy), informational. */
    S_SELF("S");

    private final String letter;

    RefCategory(String letter) {
        this.letter = letter;
    }

    public String letter() {
        return letter;
    }

    /** Category by the namespace of the class a reference points at. */
    public static RefCategory of(String internalName) {
        if (internalName == null) {
            return S_SELF;
        }
        return switch (Names.namespace(internalName)) {
            case "forge" -> B_FORGE;
            case "minecraft", "jdk", "libs", "mixin" -> A_MINECRAFT;
            case "tconstruct", "mantle" -> C_TINKERS;
            default -> D_FOREIGN;
        };
    }
}
