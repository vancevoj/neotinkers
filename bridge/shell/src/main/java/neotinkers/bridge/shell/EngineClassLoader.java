package neotinkers.bridge.shell;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Private loader for the bridge engine, created only when a legacy addon was claimed. Holds the nested engine jar
 * in memory, delegates to the shell's loader first (FML API, ASM, Gson, slf4j from the service and boot layers)
 * and defines engine classes itself; whatever the engine jar bundles stays invisible to everything else.
 */
public final class EngineClassLoader extends ClassLoader {
    static {
        registerAsParallelCapable();
    }

    private final Map<String, byte[]> entries;

    public EngineClassLoader(Map<String, byte[]> entries, ClassLoader parent) {
        super("neotinkers-bridge-engine", parent);
        this.entries = Map.copyOf(entries);
    }

    /** Reads a jar (as a stream) into memory. */
    public static Map<String, byte[]> readJar(InputStream in) throws IOException {
        Map<String, byte[]> out = new HashMap<>();
        try (ZipInputStream zin = new ZipInputStream(in)) {
            ZipEntry e;
            while ((e = zin.getNextEntry()) != null) {
                if (!e.isDirectory()) {
                    out.putIfAbsent(e.getName(), zin.readAllBytes());
                }
            }
        }
        return out;
    }

    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException {
        byte[] b = entries.get(name.replace('.', '/') + ".class");
        if (b == null) {
            throw new ClassNotFoundException(name);
        }
        return defineClass(name, b, 0, b.length);
    }

    /** Engine resources first (the verified list), then the parent. */
    @Override
    public InputStream getResourceAsStream(String name) {
        byte[] b = entries.get(name);
        return b != null ? new ByteArrayInputStream(b) : super.getResourceAsStream(name);
    }

    public boolean has(String entryName) {
        return entries.containsKey(entryName);
    }
}
