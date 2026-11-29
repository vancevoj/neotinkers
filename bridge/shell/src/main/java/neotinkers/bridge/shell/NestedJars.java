package neotinkers.bridge.shell;

import cpw.mods.jarhandling.JarContents;
import net.neoforged.neoforgespi.locating.IDiscoveryPipeline;
import net.neoforged.neoforgespi.locating.IModFile;
import net.neoforged.neoforgespi.locating.IncompatibleFileReporting;
import net.neoforged.neoforgespi.locating.ModFileDiscoveryAttributes;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.stream.Stream;

/** The two jars nested in the shell: the byte identical Neo Tinkers' mod jar and the bridge engine jar. */
final class NestedJars {
    static final String BASE = "META-INF/neotinkers-bridge/";
    static final String MOD_DIR = BASE + "mod/";
    static final String ENGINE_JAR = BASE + "engine.jar";
    static final String SHELL_PROPERTIES = BASE + "shell.properties";

    private NestedJars() {
    }

    /**
     * Root of the shell jar's contents. Service layer classes report their module location as code source: a plain
     * file path is opened as a zip file system (kept open for the whole launch, FML reads Neo Tinkers' through it),
     * a union file system root is used as is.
     */
    static Path shellRoot() throws Exception {
        URI location = NestedJars.class.getProtectionDomain().getCodeSource().getLocation().toURI();
        Path p = Path.of(location);
        if (Files.isRegularFile(p)) {
            FileSystem zip = FileSystems.newFileSystem(p);
            return zip.getPath("/");
        }
        return p;
    }

    /** The nested Neo Tinkers' jar: the single *.jar below META-INF/neotinkers-bridge/mod/. */
    static Path modJar(Path root) throws IOException {
        List<Path> jars;
        try (Stream<Path> s = Files.list(root.resolve(MOD_DIR))) {
            jars = s.filter(x -> x.getFileName().toString().endsWith(".jar")).toList();
        }
        if (jars.size() != 1) {
            throw new IOException("expected exactly one nested mod jar in " + MOD_DIR + ", found " + jars.size());
        }
        return jars.get(0);
    }

    /**
     * Adds Neo Tinkers' exactly the way FML adds a jar-in-jar mod (JarInJarDependencyLocator.loadModFileFrom): the
     * nested path is mounted with the JarJar "jij" file system and read by FML's own mod file readers, so it becomes
     * a normal MOD file in the GAME layer, and FML's JarInJarDependencyLocator later handles its own META-INF/jarjar.
     */
    static Optional<IModFile> addNeoTinkers(Path root, IDiscoveryPipeline pipeline) throws Exception {
        Path nested = modJar(root);
        URI uri = new URI("jij:" + nested.toAbsolutePath().toUri().getRawSchemeSpecificPart()).normalize();
        FileSystem fs = FileSystems.newFileSystem(uri, Map.of("packagePath", nested));
        JarContents contents = JarContents.of(fs.getPath("/"));
        return pipeline.addJarContent(contents, ModFileDiscoveryAttributes.DEFAULT, IncompatibleFileReporting.ERROR);
    }

    /** Opens the engine jar with a private loader. Called only when there is something to translate. */
    static EngineClassLoader engineLoader(Path root, ClassLoader parent) throws IOException {
        try (InputStream in = Files.newInputStream(root.resolve(ENGINE_JAR))) {
            return new EngineClassLoader(EngineClassLoader.readJar(in), parent);
        }
    }

    /** Version information written by the shellJar task. */
    static Properties shellProperties(Path root) {
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(root.resolve(SHELL_PROPERTIES))) {
            p.load(new java.io.InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException e) {
            // missing in hand made jars: the version falls back to "unknown"
        }
        return p;
    }
}
