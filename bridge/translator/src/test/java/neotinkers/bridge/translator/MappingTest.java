package neotinkers.bridge.translator;

import neotinkers.bridge.translator.mapping.Downloader;
import neotinkers.bridge.translator.mapping.MappingProvider;
import neotinkers.bridge.translator.mapping.SrgJoiner;
import neotinkers.bridge.translator.mapping.SrgTable;
import neotinkers.bridge.translator.util.Hashing;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.StringReader;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MappingTest {
    // obfuscated "a" is ItemStack, "b" is Item; MinecraftServer stays unobfuscated (dotted in ProGuard)
    static final String CLIENT = """
            # comment
            net.minecraft.world.item.ItemStack -> a:
                net.minecraft.world.item.Item item -> b
                1:1:net.minecraft.world.item.Item getItem() -> c
                2:3:void setCount(int) -> a
                boolean isEmpty() -> d
            net.minecraft.world.item.Item -> b:
                java.lang.String getDescriptionId(net.minecraft.world.item.ItemStack) -> a
            net.minecraft.server.MinecraftServer -> net.minecraft.server.MinecraftServer:
                int getTickCount() -> aA
            """;
    static final String SERVER = """
            net.minecraft.world.item.ItemStack -> a:
                boolean isEmpty() -> d
            """;
    static final String TSRG = """
            tsrg2 obf srg id
            a net/minecraft/src/C_1_ 1
            \tb f_41589_ 41589
            \tc ()Lb; m_41720_ 41720
            \ta (I)V m_41764_ 41764
            \t\tstatic
            \td ()Z m_41619_ 41619
            \t<init> ()V <init> 5
            b net/minecraft/src/C_2_ 2
            \ta (La;)Ljava/lang/String; m_5524_ 5524
            \tz ()V m_99999_ 99999
            net/minecraft/server/MinecraftServer net/minecraft/server/MinecraftServer 3
            \taA ()I m_129921_ 129921
            """;

    @Test
    void joinsLikeSrgjoinWithExactDescriptors() throws Exception {
        SrgTable t = SrgJoiner.join(new StringReader(TSRG), List.of(new StringReader(CLIENT), new StringReader(SERVER)));
        assertEquals("getItem", t.get("m_41720_"));
        assertEquals("setCount", t.get("m_41764_"));
        assertEquals("item", t.get("f_41589_"));
        assertEquals("getDescriptionId", t.get("m_5524_"));
        assertEquals("isEmpty", t.get("m_41619_"));
        // unobfuscated class: srgjoin.py lost these, the port keeps them
        assertEquals("getTickCount", t.get("m_129921_"));
        assertNull(t.get("m_99999_"));
        assertEquals(7, t.stats().memberIds());
        assertEquals(1, t.stats().withoutMojangName());
        assertEquals(0, t.stats().ambiguous());
        assertEquals(3, t.stats().classes());
        assertEquals("Lnet/x;getItem()V|m_99999_", t.replaceTokens("Lnet/x;m_41720_()V|m_99999_"));
        assertEquals("am_41720_x", t.replaceTokens("am_41720_x"));
    }

    /** Serves a fake piston-meta + Forge maven, counting requests. */
    static final class FakeNet implements Downloader {
        final Map<String, byte[]> files = new HashMap<>();
        final List<String> requests = new ArrayList<>();

        @Override
        public byte[] fetch(URI uri) throws IOException {
            requests.add(uri.toString());
            byte[] b = files.get(uri.toString());
            if (b == null) {
                throw new IOException("404 " + uri);
            }
            return b;
        }
    }

    @Test
    void downloadsVerifiesCachesAndReuses(@TempDir Path dir) throws Exception {
        byte[] client = TestJars.utf8(CLIENT);
        byte[] server = TestJars.utf8(SERVER);
        byte[] mcp = TestJars.zip(Map.of("config/joined.tsrg", TestJars.utf8(TSRG)));
        FakeNet net = new FakeNet();
        String version = "{\"downloads\":{\"client_mappings\":{\"sha1\":\"" + Hashing.sha1(client) + "\",\"size\":" + client.length
                + ",\"url\":\"https://x.invalid/client.txt\"},\"server_mappings\":{\"sha1\":\"" + Hashing.sha1(server) + "\",\"size\":"
                + server.length + ",\"url\":\"https://x.invalid/server.txt\"}}}";
        net.files.put("https://x.invalid/manifest.json", TestJars.utf8("{\"versions\":[{\"id\":\"1.20.1\",\"url\":\"https://x.invalid/1.20.1.json\",\"sha1\":\""
                + Hashing.sha1(TestJars.utf8(version)) + "\"}]}"));
        net.files.put("https://x.invalid/1.20.1.json", TestJars.utf8(version));
        net.files.put("https://x.invalid/client.txt", client);
        net.files.put("https://x.invalid/server.txt", server);
        net.files.put("https://x.invalid/mcp.zip", mcp);
        MappingProvider.Sources src = new MappingProvider.Sources(URI.create("https://x.invalid/manifest.json"),
                URI.create("https://x.invalid/mcp.zip"), Hashing.sha1(client), Hashing.sha1(server), Hashing.sha1(mcp));

        SrgTable first = new MappingProvider(dir, net, null, src).get();
        assertEquals("getItem", first.get("m_41720_"));
        assertTrue(Files.isRegularFile(dir.resolve("mappings-1.20.1/srg2moj.tsv")));
        int requests = net.requests.size();

        // second provider: cache hit, no network at all
        MappingProvider again = new MappingProvider(dir, Downloader.offline(), null, src);
        assertEquals("getTickCount", again.get().get("m_129921_"));
        assertEquals(requests, net.requests.size());
        assertTrue(again.events().get(0).startsWith("reused cached table"));

        // a corrupted table is detected through the stamp and rebuilt from the cached downloads
        Files.writeString(dir.resolve("mappings-1.20.1/srg2moj.tsv"), "m_41720_\tbogus\n");
        assertEquals("getItem", new MappingProvider(dir, Downloader.offline(), null, src).get().get("m_41720_"));
    }

    @Test
    void rejectsContentThatDoesNotMatchThePinnedHash(@TempDir Path dir) {
        FakeNet net = new FakeNet();
        // no manifest: the provider falls back to the content addressed URL, which serves tampered bytes
        net.files.put("https://piston-data.mojang.com/v1/objects/deadbeef/client.txt", TestJars.utf8(CLIENT));
        MappingProvider.Sources src = new MappingProvider.Sources(URI.create("https://x.invalid/manifest.json"),
                URI.create("https://x.invalid/mcp.zip"), "deadbeef", "0", "0");
        IOException e = assertThrows(IOException.class, () -> new MappingProvider(dir, net, null, src).get());
        assertTrue(e.getMessage().contains("does not match"), e.getMessage());
    }
}
