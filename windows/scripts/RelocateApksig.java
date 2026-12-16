// Keep the host verifier out of the package namespace of an APK loaded by
// AppClassLoader. On Android that package is not on the boot class path.
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

public class RelocateApksig {
    private static final String ORIGINAL = "com/android/apksig/";
    private static final String PRIVATE = "com/winapk/internal/apksig/";

    public static void main(String[] args) throws IOException {
        if (args.length != 2) throw new IllegalArgumentException("usage: RelocateApksig <input.jar> <output.jar>");
        Remapper remapper = new Remapper() {
            @Override public String map(String name) {
                return name.startsWith(ORIGINAL) ? PRIVATE + name.substring(ORIGINAL.length()) : name;
            }
        };
        try (ZipFile input = new ZipFile(args[0]);
                ZipOutputStream output = new ZipOutputStream(Files.newOutputStream(Path.of(args[1])))) {
            var entries = input.entries();
            int classes = 0;
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (entry.isDirectory()) continue;
                if (name.startsWith(ORIGINAL) && name.endsWith(".class")) {
                    try (var bytes = input.getInputStream(entry)) {
                        ClassWriter writer = new ClassWriter(0);
                        new ClassReader(bytes).accept(new ClassRemapper(writer, remapper), 0);
                        output.putNextEntry(new ZipEntry(remapper.map(name)));
                        output.write(writer.toByteArray());
                        output.closeEntry();
                    }
                    classes++;
                } else if (name.equals("LICENSE")) {
                    output.putNextEntry(new ZipEntry(name));
                    try (var bytes = input.getInputStream(entry)) {
                        bytes.transferTo(output);
                    }
                    output.closeEntry();
                }
            }
            if (classes == 0) throw new IOException("No apksig classes in " + args[0]);
        }
    }
}
