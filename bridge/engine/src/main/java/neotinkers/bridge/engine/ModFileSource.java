package neotinkers.bridge.engine;

import net.neoforged.neoforgespi.locating.IModFile;
import neotinkers.bridge.translator.verify.ClassSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Classes of a mod file FML found, read through FML's own view of it. For Minecraft on a dedicated server that view is
 * the vanilla jar with NeoForge's patched classes on top, and it also reaches jars nested in other jars.
 */
final class ModFileSource implements ClassSource {
    private final IModFile file;

    ModFileSource(IModFile file) {
        this.file = file;
    }

    @Override
    public byte[] read(String internalName) throws IOException {
        Path p = file.findResource(internalName + ".class");
        return p != null && Files.isRegularFile(p) ? Files.readAllBytes(p) : null;
    }

    @Override
    public boolean contains(String internalName) {
        Path p = file.findResource(internalName + ".class");
        return p != null && Files.isRegularFile(p);
    }

    @Override
    public String label() {
        return file.getFilePath().getFileName().toString();
    }
}
