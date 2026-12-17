import java.lang.classfile.ClassFile;
import java.lang.classfile.constantpool.FieldRefEntry;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipFile;

/** Check the classes as packaged, without initializing Minecraft or any configuration. Requires JDK 24+. */
public final class ConfigLinkage {
    private static final String INTERNAL = "org/polyfrost/oneconfig/internal/";
    private static final Set<String> OWNERS = Set.of(INTERNAL + "OneConfigConfig", INTERNAL + "ThemeConfig");

    public static void main(String[] args) throws Exception {
        if (args.length == 0) throw new IllegalArgumentException("Expected one or more client JARs");
        var parser = ClassFile.of();
        int failures = 0;
        for (String file : args) {
            try (var jar = new ZipFile(file)) {
                var fields = new HashSet<String>();
                for (String owner : OWNERS) {
                    String type = owner;
                    while (type != null && !type.equals("java/lang/Object")) {
                        try (var stream = jar.getInputStream(jar.getEntry(type + ".class"))) {
                            var model = parser.parse(stream.readAllBytes());
                            for (var field : model.fields()) {
                                fields.add(owner + "." + field.fieldName().stringValue() + ":" + field.fieldType().stringValue());
                            }
                            type = model.superclass().map(c -> c.asInternalName()).orElse(null);
                        }
                    }
                }
                int classes = 0, refs = 0, missing = 0;
                var entries = jar.entries();
                while (entries.hasMoreElements()) {
                    var entry = entries.nextElement();
                    if (!entry.getName().endsWith(".class")) continue;
                    classes++;
                    try (var input = jar.getInputStream(entry)) {
                        for (var constant : parser.parse(input.readAllBytes()).constantPool()) {
                            if (!(constant instanceof FieldRefEntry ref)) continue;
                            String owner = ref.owner().asInternalName();
                            if (!OWNERS.contains(owner)) continue;
                            refs++;
                            String key = owner + "." + ref.name().stringValue() + ":" + ref.type().stringValue();
                            if (!fields.contains(key)) {
                                System.out.println("Missing " + key + " referenced from " + entry.getName());
                                missing++;
                            }
                        }
                    }
                }
                if (refs == 0) throw new AssertionError("No config field references found");
                System.out.printf("%s classes=%d configFields=%d missing=%d%n", Path.of(file).getFileName(), classes, refs, missing);
                failures += missing;
            }
        }
        if (failures != 0) throw new AssertionError(failures + " unresolved configuration references");
    }
}
