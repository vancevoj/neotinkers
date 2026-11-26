package neotinkers.bridge.translator.verify;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Read only access to class files by internal name. */
public interface ClassSource extends Closeable {
    /** Class file bytes or null. */
    byte[] read(String internalName) throws IOException;

    boolean contains(String internalName);

    /** Non-class resource bytes or null (used for mod metadata). */
    default byte[] resource(String path) throws IOException {
        return null;
    }

    String label();

    @Override
    default void close() throws IOException {
    }

    /** A jar on disk, read through its central directory; entries are listed once. */
    static ClassSource jar(Path path) throws IOException {
        return new JarSource(path);
    }

    /** The running JDK's classes through the jrt file system. */
    static ClassSource jdk() throws IOException {
        return new JrtSource();
    }

    /** In-memory class files (tests, translated addons). */
    static ClassSource memory(String label, Map<String, byte[]> classes) {
        Map<String, byte[]> copy = Map.copyOf(classes);
        return new ClassSource() {
            @Override
            public byte[] read(String internalName) {
                return copy.get(internalName);
            }

            @Override
            public boolean contains(String internalName) {
                return copy.containsKey(internalName);
            }

            @Override
            public String label() {
                return label;
            }
        };
    }

    final class JarSource implements ClassSource {
        private final Path path;
        private final ZipFile zip;
        private final Set<String> classes = new HashSet<>();

        JarSource(Path path) throws IOException {
            this.path = path;
            this.zip = new ZipFile(path.toFile());
            Enumeration<? extends ZipEntry> en = zip.entries();
            while (en.hasMoreElements()) {
                String n = en.nextElement().getName();
                if (n.endsWith(".class") && !n.startsWith("META-INF/")) {
                    classes.add(n.substring(0, n.length() - 6));
                }
            }
        }

        @Override
        public synchronized byte[] read(String internalName) throws IOException {
            if (!classes.contains(internalName)) {
                return null;
            }
            return resource(internalName + ".class");
        }

        @Override
        public boolean contains(String internalName) {
            return classes.contains(internalName);
        }

        @Override
        public synchronized byte[] resource(String p) throws IOException {
            ZipEntry e = zip.getEntry(p);
            if (e == null) {
                return null;
            }
            try (InputStream in = zip.getInputStream(e)) {
                return in.readAllBytes();
            }
        }

        public Set<String> classNames() {
            return Collections.unmodifiableSet(classes);
        }

        @Override
        public String label() {
            return path.getFileName().toString();
        }

        @Override
        public void close() throws IOException {
            zip.close();
        }
    }

    final class JrtSource implements ClassSource {
        private final FileSystem fs;
        /** a package can be listed under several modules (java.awt: java.datatransfer and java.desktop) */
        private final Map<String, java.util.List<String>> packageToModules = new HashMap<>();

        JrtSource() throws IOException {
            this.fs = FileSystems.getFileSystem(URI.create("jrt:/"));
            Path packages = fs.getPath("/packages");
            try (Stream<Path> pk = Files.list(packages)) {
                for (Path p : (Iterable<Path>) pk::iterator) {
                    String pkg = p.getFileName().toString().replace('.', '/');
                    try (Stream<Path> mods = Files.list(p)) {
                        mods.forEach(m -> packageToModules.computeIfAbsent(pkg, k -> new java.util.ArrayList<>()).add(m.getFileName().toString()));
                    }
                }
            }
        }

        private Path pathOf(String internalName) {
            int i = internalName.lastIndexOf('/');
            String pkg = i < 0 ? "" : internalName.substring(0, i);
            java.util.List<String> mods = packageToModules.get(pkg);
            if (mods == null) {
                return null;
            }
            for (String mod : mods) {
                Path p = fs.getPath("/modules", mod, internalName + ".class");
                if (Files.isRegularFile(p)) {
                    return p;
                }
            }
            return null;
        }

        @Override
        public byte[] read(String internalName) throws IOException {
            Path p = pathOf(internalName);
            return p != null && Files.isRegularFile(p) ? Files.readAllBytes(p) : null;
        }

        @Override
        public boolean contains(String internalName) {
            Path p = pathOf(internalName);
            return p != null && Files.isRegularFile(p);
        }

        @Override
        public String label() {
            return "jdk-" + Runtime.version().feature();
        }
    }
}
