package neotinkers.bridge.translator.remap;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import neotinkers.bridge.translator.jar.AccessTransformer;
import neotinkers.bridge.translator.jar.JarModel;
import neotinkers.bridge.translator.mapping.SrgTable;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.tree.ClassNode;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Remaps a whole addon: classes (own and jar-in-jar), refmaps and the access transformer. */
public final class AddonRemapper {
    private final SrgTable table;

    public AddonRemapper(SrgTable table) {
        this.table = table;
    }

    /** Result of remapping one jar. */
    public record Result(Map<String, RemappedClass> classes, Map<String, RemappedClass> nestedClasses,
                         Map<String, JsonObject> refmaps, String accessTransformerText, AccessTransformer accessTransformer,
                         int memberRenames, int stringRenames, int refmapRenames, int atRenames, List<String> errors) {
    }

    public Result remap(JarModel jar) {
        SrgRemapper remapper = new SrgRemapper(table);
        List<String> errors = new ArrayList<>();
        Map<String, RemappedClass> classes = new LinkedHashMap<>();
        for (String entry : jar.classEntries()) {
            RemappedClass rc = remapClass(jar.entry(entry), remapper, errors, entry);
            if (rc != null) {
                classes.putIfAbsent(rc.name(), rc);
            }
        }
        Map<String, RemappedClass> nested = new LinkedHashMap<>();
        for (JarModel.NestedJar nj : jar.nestedJars()) {
            if (nj.model() == null) {
                continue;
            }
            SrgRemapper inner = new SrgRemapper(table);
            for (String entry : nj.model().classEntries()) {
                RemappedClass rc = remapClass(nj.model().entry(entry), inner, errors, nj.path() + "!" + entry);
                if (rc != null && !classes.containsKey(rc.name())) {
                    nested.putIfAbsent(rc.name(), rc);
                }
            }
        }
        int[] refmapRenames = {0};
        Map<String, JsonObject> refmaps = new LinkedHashMap<>();
        for (Map.Entry<String, JsonObject> e : jar.refmaps().entrySet()) {
            refmaps.put(e.getKey(), remapJson(e.getValue(), refmapRenames).getAsJsonObject());
        }
        String atText = null;
        AccessTransformer at = null;
        int atRenames = 0;
        if (jar.accessTransformer() != null) {
            StringBuilder sb = new StringBuilder();
            for (String line : jar.accessTransformer().lines()) {
                String r = table.replaceTokens(line);
                if (!r.equals(line)) {
                    atRenames++;
                }
                sb.append(r).append('\n');
            }
            atText = sb.toString();
            at = new AccessTransformer(atText);
        }
        return new Result(classes, nested, refmaps, atText, at, remapper.memberRenames(), remapper.stringRenames(),
                refmapRenames[0], atRenames, errors);
    }

    /** Remaps one class file; returns null (and records why) when ASM cannot read it. */
    public RemappedClass remapClass(byte[] bytes, SrgRemapper remapper, List<String> errors, String where) {
        try {
            ClassReader cr = new ClassReader(bytes);
            ClassNode node = new ClassNode();
            Set<String> srgMethods = new HashSet<>();
            ClassVisitor recorder = new ClassVisitor(Opcodes.ASM9, new ClassRemapper(node, remapper)) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    if (SrgTable.isSrgId(name)) {
                        srgMethods.add(table.mapOrSelf(name) + descriptor);
                    }
                    return super.visitMethod(access, name, descriptor, signature, exceptions);
                }
            };
            cr.accept(recorder, 0);
            return new RemappedClass(node.name, node, Set.copyOf(srgMethods), bytes);
        } catch (RuntimeException e) {
            errors.add(where + ": " + e);
            return null;
        }
    }

    /** Deep copy of a JSON tree with SRG tokens replaced in every string value (keys are kept). */
    private JsonElement remapJson(JsonElement e, int[] counter) {
        if (e.isJsonObject()) {
            JsonObject o = new JsonObject();
            for (Map.Entry<String, JsonElement> x : e.getAsJsonObject().entrySet()) {
                o.add(x.getKey(), remapJson(x.getValue(), counter));
            }
            return o;
        }
        if (e.isJsonArray()) {
            JsonArray a = new JsonArray();
            for (JsonElement x : e.getAsJsonArray()) {
                a.add(remapJson(x, counter));
            }
            return a;
        }
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) {
            String s = e.getAsString();
            String r = table.replaceTokens(s);
            if (!r.equals(s)) {
                counter[0]++;
                return new JsonPrimitive(r);
            }
        }
        return e.deepCopy();
    }

    /** Remaps a standalone refmap file (bytes in, bytes out). */
    public byte[] remapRefmap(JsonObject refmap) {
        return neotinkers.bridge.translator.util.Json.pretty(remapJson(refmap, new int[1])).getBytes(StandardCharsets.UTF_8);
    }
}
