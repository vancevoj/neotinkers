package neotinkers.bridge.translator;

import com.google.gson.JsonObject;
import neotinkers.bridge.translator.jar.JarModel;
import neotinkers.bridge.translator.mapping.SrgTable;
import neotinkers.bridge.translator.remap.AddonRemapper;
import neotinkers.bridge.translator.remap.RemappedClass;
import neotinkers.bridge.translator.util.Json;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RemapTest {
    static final SrgTable TABLE = new SrgTable(Map.of(
            "m_41720_", "getItem", "f_41583_", "EMPTY", "m_7373_", "appendHoverText", "m_155267_", "create",
            "m_5524_", "getDescriptionId"), new SrgTable.Stats(0, 5, 0, 0, List.of(), "test"));

    static byte[] addonClass() {
        return TestJars.cls("com/example/MyItem", "net/minecraft/world/item/Item", cw -> {
            // override of a Minecraft method, SRG named in the 1.20.1 jar
            TestJars.method(cw, Opcodes.ACC_PUBLIC, "m_7373_", "()V", mv -> mv.visitInsn(Opcodes.RETURN));
            TestJars.method(cw, Opcodes.ACC_PUBLIC, "use", "()V", mv -> {
                mv.visitFieldInsn(Opcodes.GETSTATIC, "net/minecraft/world/item/ItemStack", "f_41583_", "Lnet/minecraft/world/item/ItemStack;");
                mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "net/minecraft/world/item/ItemStack", "m_41720_", "()Lnet/minecraft/world/item/Item;", false);
                mv.visitInsn(Opcodes.POP);
                // reflection string (ObfuscationReflectionHelper style) and a member reference string
                mv.visitLdcInsn("m_41720_");
                mv.visitInsn(Opcodes.POP);
                mv.visitLdcInsn("Lnet/minecraft/world/item/Item;m_5524_(Lnet/minecraft/world/item/ItemStack;)Ljava/lang/String;");
                mv.visitInsn(Opcodes.POP);
                mv.visitLdcInsn("not_m_41720_srg");
                mv.visitInsn(Opcodes.POP);
                // lambda implementing a Minecraft functional interface whose method is SRG named
                Handle meta = new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                        "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);
                mv.visitInvokeDynamicInsn("m_155267_", "()Lnet/minecraft/world/level/block/entity/BlockEntityType$BlockEntitySupplier;", meta,
                        Type.getType("()V"), new Handle(Opcodes.H_INVOKEVIRTUAL, "net/minecraft/world/item/ItemStack", "m_41720_", "()Lnet/minecraft/world/item/Item;", false),
                        Type.getType("()V"));
                mv.visitInsn(Opcodes.POP);
                mv.visitInsn(Opcodes.RETURN);
            });
        });
    }

    @Test
    void remapsClassesStringsRefmapsAndAts() throws Exception {
        String refmap = "{\"mappings\":{\"com/example/mixin/M\":{\"getItem\":\"Lnet/minecraft/world/item/ItemStack;m_41720_()Lnet/minecraft/world/item/Item;\"}},"
                + "\"data\":{\"searge\":{\"com/example/mixin/M\":{\"EMPTY\":\"f_41583_:Lnet/minecraft/world/item/ItemStack;\"}}}}";
        JarModel jar = JarModel.fromBytes("t.jar", TestJars.entries()
                .cls(addonClass())
                .put("META-INF/accesstransformer.cfg", "public net.minecraft.world.item.ItemStack f_41583_ # EMPTY\npublic net.minecraft.world.item.Item m_5524_(Lnet/minecraft/world/item/ItemStack;)Ljava/lang/String;\n")
                .put("t.refmap.json", refmap)
                .zip());
        AddonRemapper.Result r = new AddonRemapper(TABLE).remap(jar);
        RemappedClass rc = r.classes().get("com/example/MyItem");
        ClassNode n = rc.node();
        List<String> names = new ArrayList<>();
        for (MethodNode m : n.methods) {
            names.add(m.name);
        }
        assertTrue(names.contains("appendHoverText"), names.toString());
        assertTrue(rc.srgMethods().contains("appendHoverText()V"));
        List<String> seen = new ArrayList<>();
        for (MethodNode m : n.methods) {
            for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                if (in instanceof FieldInsnNode f) {
                    seen.add("F " + f.name);
                } else if (in instanceof MethodInsnNode mi) {
                    seen.add("M " + mi.name);
                } else if (in instanceof LdcInsnNode l) {
                    seen.add("L " + l.cst);
                } else if (in instanceof InvokeDynamicInsnNode indy) {
                    seen.add("I " + indy.name + " " + ((Handle) indy.bsmArgs[1]).getName());
                }
            }
        }
        assertTrue(seen.contains("F EMPTY"), seen.toString());
        assertTrue(seen.contains("M getItem"), seen.toString());
        assertTrue(seen.contains("L getItem"), seen.toString());
        assertTrue(seen.contains("L Lnet/minecraft/world/item/Item;getDescriptionId(Lnet/minecraft/world/item/ItemStack;)Ljava/lang/String;"), seen.toString());
        assertTrue(seen.contains("L not_m_41720_srg"), seen.toString());
        assertTrue(seen.contains("I create getItem"), seen.toString());
        assertEquals(2, r.stringRenames());

        // round trip: the written class is valid and keeps the new names
        ClassNode back = new ClassNode();
        new ClassReader(rc.toBytes()).accept(back, 0);
        assertEquals("com/example/MyItem", back.name);

        JsonObject rm = r.refmaps().get("t.refmap.json");
        assertEquals("Lnet/minecraft/world/item/ItemStack;getItem()Lnet/minecraft/world/item/Item;",
                Json.obj(Json.obj(rm, "mappings"), "com/example/mixin/M").get("getItem").getAsString());
        assertEquals(2, r.refmapRenames());
        assertTrue(r.accessTransformerText().contains("public net.minecraft.world.item.ItemStack EMPTY # EMPTY"));
        assertEquals("getDescriptionId", r.accessTransformer().entries().get(1).member());
        assertEquals(2, r.atRenames());
    }
}
