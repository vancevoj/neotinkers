package neotinkers.bridge.translator.util;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Internal name and descriptor helpers plus the namespace buckets used across the reports. */
public final class Names {
    private static final Pattern DESC_CLASS = Pattern.compile("L([^;<]+);");
    private static final Pattern LOADER_TYPE = Pattern.compile("L(net/minecraftforge|net/neoforged)/[^;]+;");

    private Names() {
    }

    /** Classes mentioned in a descriptor or array type (same rule as the survey: {@code L...;}). */
    public static Set<String> descClasses(String desc) {
        Set<String> out = new LinkedHashSet<>();
        if (desc == null) {
            return out;
        }
        Matcher m = DESC_CLASS.matcher(desc);
        while (m.find()) {
            out.add(m.group(1));
        }
        return out;
    }

    /** Replaces Forge and NeoForge types with a placeholder, for "only loader types differ" checks. */
    public static String normalizeLoaderTypes(String desc) {
        return desc == null ? null : LOADER_TYPE.matcher(desc).replaceAll("L#LOADER;");
    }

    public static boolean mentionsForge(String desc) {
        return desc != null && desc.contains("Lnet/minecraftforge/");
    }

    public static String packageOf(String internalName) {
        int i = internalName.lastIndexOf('/');
        return i < 0 ? "" : internalName.substring(0, i);
    }

    public static String simpleName(String internalName) {
        return internalName.substring(internalName.lastIndexOf('/') + 1);
    }

    /** Element class of an array descriptor or internal name, null for primitive arrays. */
    public static String elementClass(String nameOrDesc) {
        if (nameOrDesc == null) {
            return null;
        }
        if (!nameOrDesc.startsWith("[")) {
            return nameOrDesc;
        }
        String s = nameOrDesc.replaceFirst("^\\[+", "");
        return s.startsWith("L") && s.endsWith(";") ? s.substring(1, s.length() - 1) : null;
    }

    /** Namespace bucket of a class, mirroring the survey's {@code ns()}. */
    public static String namespace(String c) {
        if (c.startsWith("net/minecraftforge/")) {
            return "forge";
        }
        if (c.startsWith("net/minecraft/") || c.startsWith("com/mojang/")) {
            return "minecraft";
        }
        if (c.startsWith("slimeknights/tconstruct/")) {
            return "tconstruct";
        }
        if (c.startsWith("slimeknights/mantle/")) {
            return "mantle";
        }
        if (c.startsWith("net/neoforged/")) {
            return "neoforge";
        }
        if ((c.startsWith("java/") || c.startsWith("javax/") || c.startsWith("jdk/") || c.startsWith("sun/"))
                && !c.startsWith("javax/annotation/")) {
            return "jdk";
        }
        if (c.startsWith("org/spongepowered/") || c.startsWith("com/llamalad7/")) {
            return "mixin";
        }
        for (String p : STDLIBS) {
            if (c.startsWith(p)) {
                return "libs";
            }
        }
        return "other";
    }

    /** Libraries that ship with Minecraft or the mod loader (the survey's STDLIBS list). */
    public static final String[] STDLIBS = {
        "org/apache/", "com/google/", "it/unimi/", "org/slf4j/", "org/joml/", "io/netty/", "org/lwjgl/",
        "org/jetbrains/", "javax/annotation/", "org/objectweb/", "cpw/mods/", "org/openjdk/", "org/checkerframework/",
        "kotlin/", "net/jodah/", "org/antlr/", "oshi/", "com/electronwill/", "org/intellij/", "joptsimple/", "org/jline/",
        "org/codehaus/", "net/minecrell/"
    };
}
