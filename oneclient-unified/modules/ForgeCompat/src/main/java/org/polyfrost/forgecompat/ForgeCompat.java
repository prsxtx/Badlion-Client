package org.polyfrost.forgecompat;

import org.oneclient.unified.runtime.UnifiedPlatform;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.jar.Attributes;
import java.util.jar.Manifest;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import net.fabricmc.loader.impl.FabricLoaderImpl;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;
import net.minecraft.launchwrapper.IClassTransformer;
import net.minecraft.launchwrapper.ITweaker;
import net.minecraft.launchwrapper.LaunchClassLoader;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.relauncher.IFMLLoadingPlugin;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.TypePath;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.FabricUtil;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.transformer.Config;

/**
 * Finds Forge mods in the mods folder, remaps them to intermediary, puts them on the game class
 * path and collects their tweakers, coremod transformers and @Mod classes.
 */
public class ForgeCompat implements PreLaunchEntrypoint {
    static final Logger LOGGER = LogManager.getLogger("ForgeCompat");
    public static final Map<String, ModContainer> MODS = new ConcurrentHashMap<>();
    public static final Map<String, Object> INSTANCES = new ConcurrentHashMap<>();
    static final Map<String, String> GUI_FACTORIES = new ConcurrentHashMap<>();
    /** remapped Forge mod jars, loaded as resource packs like FML does */
    public static final List<Path> RESOURCE_JARS = new CopyOnWriteArrayList<>();
    private static final List<IClassTransformer> TRANSFORMERS = new CopyOnWriteArrayList<>();
    /** class name -> modid */
    private static final Map<String, String> MOD_CLASSES = new LinkedHashMap<>();
    private static final List<String> SUPPORTED = Arrays.asList(
            "com.spiderfrog.gadgets.main.OAMTweaker", // OldAnimationsMod Cosmetics
            "de.hdskins.forge.v1855.HdSkinsPlugin", // HDSkins
            "mixins.hitdelayfix.json", // HitDelayFix
            "ragonohitdelay", // Rago NoHitDelay
            "accountmanager", // Account Manager
            "godplace", // GodPlace
            "kegiultimatelatency", // Kegi Ultimate Latency
            "keystrokes", // KeystrokesMod
            "keystrokesmod", // Sk1er KeystrokesMod
            "MumbleLink", // MumbleLink
            "mixins.meowtils.json", // Meowtils
            Essential.TWEAKER
    );
    private static final String MIXIN_TWEAKER = "org.spongepowered.asm.launch.MixinTweaker";
    private static final Pattern DESC_CLASS = Pattern.compile("L([\\w/$]+);");
    private static final Pattern MODID = Pattern.compile("\"modid\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern REFMAP_VALUE = Pattern.compile("(:\\s*\")([^\"]*)\"");
    private static final String FORGE_DRAW_SCREEN = "Lnet/minecraftforge/client/ForgeHooksClient;drawScreen(Lnet/minecraft/client/gui/GuiScreen;IIF)V";
    private static final String MOD_DESC ="L" + Mod.class.getName().replace('.', '/') + ";";
    private static final String MINECRAFT = "ave";
    private static final String START_GAME = "am";
    private static Mappings mappings;
    private static boolean active;
    private static boolean modsInitialized;

    @Override
    public void onPreLaunch() {
        Path gameDir = UnifiedPlatform.loader().getGameDir();
        String version = UnifiedPlatform.loader().getModContainer("forgecompat").get().getMetadata().getVersion().getFriendlyString();
        Path outDir = gameDir.resolve(".forgecompat").resolve(version + "-java25-r2");
        List<String> tweakers = new ArrayList<>();
        List<String> plugins = new ArrayList<>();
        List<Path> essentialJars = new ArrayList<>();
        try {
            List<Path> jars = new ArrayList<>();
            try (DirectoryStream<Path> folder = Files.newDirectoryStream(FabricLoaderImpl.INSTANCE.getModsDirectory().toPath(), "*.jar")) {
                folder.forEach(jars::add);
            }
            Path adminJar = AdminForgeMod.localJar(gameDir);
            if (Files.isRegularFile(adminJar) && jars.stream().noneMatch(path -> path.toAbsolutePath().normalize().equals(adminJar.toAbsolutePath().normalize()))) jars.add(adminJar);
            for (Path jar : jars) {
                try (ZipFile zip = new ZipFile(jar.toFile())) {
                    if (zip.getEntry("fabric.mod.json") != null) continue;
                    byte[] adminSnapshot = AdminForgeMod.snapshot(jar);
                    boolean adminAddon = adminSnapshot != null;
                    if (adminAddon && !AdminForgeMod.authorized()) {
                        LOGGER.warn("Sativa v10 was not loaded: a currently verified admin account and online services are required.");
                        continue;
                    }
                    ZipEntry manifestEntry = zip.getEntry("META-INF/MANIFEST.MF");
                    Attributes manifest = new Attributes();
                    if (manifestEntry != null) {
                        try (InputStream in = zip.getInputStream(manifestEntry)) {
                            manifest = new Manifest(in).getMainAttributes();
                        }
                    }
                    String tweaker = manifest.getValue("TweakClass");
                    String plugin = manifest.getValue("FMLCorePlugin");
                    String configs = manifest.getValue("MixinConfigs");
                    List<String> mixinConfigs = configs == null ? new ArrayList<>() : Arrays.asList(configs.trim().split("\\s*,\\s*"));
                    if (tweaker == null && plugin == null && configs == null && zip.getEntry("mcmod.info") == null) continue;
                    if (!adminAddon && !SUPPORTED.contains(tweaker) && !SUPPORTED.contains(plugin) && mixinConfigs.stream().noneMatch(SUPPORTED::contains) && !SUPPORTED.contains(modId(zip))) {
                        LOGGER.warn("Skipping unsupported Forge mod {}", jar.getFileName());
                        continue;
                    }

                    if (!active) {
                        active = true;
                        Files.createDirectories(outDir);
                    }
                    Path remapped = outDir.resolve(adminAddon ? "admin-sativa-v10-" + AdminForgeMod.SHA256 + ".jar" : jar.getFileName().toString());
                    long start = System.nanoTime();
                    FileTime mtime = Files.getLastModifiedTime(jar);
                    boolean cached = !adminAddon && Files.exists(remapped) && Files.getLastModifiedTime(remapped).toMillis() == mtime.toMillis();
                    if (Essential.TWEAKER.equals(tweaker)) {
                        essentialJars.add(jar);
                        if (zip.getEntry("essential.mod.json") != null || !SUPPORTED.contains(modId(zip))) continue;
                        tweaker = null;
                    }
                    if (cached) scanMods(zip, jar);
                    else remapJar(adminAddon ? AdminForgeMod.entries(adminSnapshot) : readJar(zip), jar, remapped, mtime);
                    FabricLauncherBase.getLauncher().addToClassPath(remapped);
                    RESOURCE_JARS.add(remapped);
                    if (tweaker != null && !tweaker.equals(MIXIN_TWEAKER)) tweakers.add(tweaker);
                    if (plugin != null) plugins.add(plugin);
                    for (String config : mixinConfigs) addMixinConfig(config);
                    LOGGER.info("Loaded Forge mod {} in {} ms{}", jar.getFileName(), (System.nanoTime() - start) / 1_000_000, cached ? " (cached)" : "");
                }
            }
            if (!essentialJars.isEmpty()) {
                long start = System.nanoTime();
                Essential.load(essentialJars, outDir);
                LOGGER.info("Loaded Essential in {} ms", (System.nanoTime() - start) / 1_000_000);
            }
        } catch (IOException e) {
            throw new RuntimeException("Failed to load Forge mods", e);
        }

        long start = System.nanoTime();
        try {
            for (String name : tweakers) {
                ITweaker tweaker = (ITweaker) newInstance(name);
                tweaker.acceptOptions(new ArrayList<>(), gameDir.toFile(), null, null);
                tweaker.injectIntoClassLoader(new LaunchClassLoader());
            }
            for (String name : plugins) {
                IFMLLoadingPlugin plugin = (IFMLLoadingPlugin) newInstance(name);
                plugin.injectData(new HashMap<>());
                String[] transformers = plugin.getASMTransformerClass();
                if (transformers != null) for (String transformer : transformers) addTransformer(transformer);
            }
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Failed to load Forge coremod", e);
        }
        LOGGER.info("Set up Forge tweakers and coremods in {} ms", (System.nanoTime() - start) / 1_000_000);
    }

    private static String modId(ZipFile zip) throws IOException {
        ZipEntry entry = zip.getEntry("mcmod.info");
        if (entry == null) return null;
        try (InputStream in = zip.getInputStream(entry)) {
            Matcher matcher = MODID.matcher(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            return matcher.find() ? matcher.group(1) : null;
        }
    }

    public static void addTransformer(String name) {
        try {
            TRANSFORMERS.add((IClassTransformer) newInstance(name));
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Failed to load Forge transformer " + name, e);
        }
    }

    static void addMixinConfig(String name) {
        Mixins.addConfiguration(name);
        for (Config config : Mixins.getConfigs()) {
            if (config.getName().equals(name)) config.getConfig().decorate(FabricUtil.KEY_COMPATIBILITY, FabricUtil.COMPATIBILITY_0_17_1);
        }
        try {
            Object transformer = MixinEnvironment.getCurrentEnvironment().getActiveTransformer();
            Field processorField = transformer.getClass().getDeclaredField("processor");
            processorField.setAccessible(true);
            Object processor = processorField.get(transformer);
            Field transformedCount = processor.getClass().getDeclaredField("transformedCount");
            transformedCount.setAccessible(true);
            transformedCount.setInt(processor, 0);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Failed to select Forge mixin config " + name, e);
        }
    }

    static boolean active() {
        return active;
    }

    static synchronized Mappings mappings() {
        if (mappings == null) {
            long start = System.nanoTime();
            try (InputStream in = ForgeCompat.class.getResourceAsStream("/forgecompat_mappings.gz")) {
                mappings = new Mappings(in);
            } catch (IOException e) {
                throw new RuntimeException("Failed to load ForgeCompat mappings", e);
            }
            LOGGER.info("Loaded mappings in {} ms", (System.nanoTime() - start) / 1_000_000);
        }
        return mappings;
    }

    static byte[] transform(String intName, byte[] bytes) {
        Mappings mappings = mappings();
        String notch = mappings.intToNotch.getOrDefault(intName, intName);
        String mcp = mappings.intToMcp.getOrDefault(intName, intName);
        bytes = remap(bytes, mappings.toNotch, false, true);
        if (notch.equals(MINECRAFT)) bytes = addInitHook(bytes);
        for (IClassTransformer transformer : TRANSFORMERS) {
            try {
                bytes = transformer.transform(notch.replace('/', '.'), mcp.replace('/', '.'), bytes);
            } catch (Throwable t) {
                LOGGER.error("Forge transformer {} failed on {}", transformer.getClass().getName(), mcp, t);
            }
        }
        return remap(bytes, mappings.toInt, false, false);
    }

    private static byte[] addInitHook(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        String handler = "net/minecraftforge/fml/client/FMLClientHandler";
        for (MethodNode method : node.methods) {
            if (!method.name.equals(START_GAME) || !method.desc.equals("()V")) continue;
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() != Opcodes.RETURN) continue;
                InsnList hook = new InsnList();
                hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, handler, "instance", "()L" + handler + ";", false));
                hook.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, handler, "onInitializationComplete", "()V", false));
                method.instructions.insertBefore(insn, hook);
            }
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    public static void initMods() {
        if (modsInitialized) return;
        modsInitialized = true;
        ForgeCompatCommand command = new ForgeCompatCommand();
        ClientCommandHandler.instance.register(command);
        MinecraftForge.EVENT_BUS.register(command);
        Map<String, Object> mods = new LinkedHashMap<>();
        MOD_CLASSES.forEach((name, modid) -> {
            try {
                Object mod = newInstance(name);
                INSTANCES.put(modid, mod);
                mods.put(name, mod);
            } catch (Throwable t) {
                LOGGER.error("Failed to construct Forge mod {}", name, t);
            }
        });
        mods.entrySet().removeIf(entry -> {
            try {
                injectInstances(entry.getValue(), MOD_CLASSES.get(entry.getKey()));
                fire(entry.getValue(), new FMLPreInitializationEvent(MOD_CLASSES.get(entry.getKey())));
                return false;
            } catch (Throwable t) {
                LOGGER.error("Failed to pre-initialize Forge mod {}", entry.getKey(), t);
                return true;
            }
        });
        mods.forEach((name, mod) -> {
            long start = System.nanoTime();
            try {
                fire(mod, new FMLInitializationEvent());
            } catch (Throwable t) {
                LOGGER.error("Failed to initialize Forge mod {}", name, t);
            }
            LOGGER.info("Initialized Forge mod {} in {} ms", name, (System.nanoTime() - start) / 1_000_000);
        });
    }

    private static void injectInstances(Object mod, String modid) throws ReflectiveOperationException {
        for (Field field : mod.getClass().getDeclaredFields()) {
            Mod.Instance annotation = field.getAnnotation(Mod.Instance.class);
            if (annotation == null) continue;
            Object instance = INSTANCES.get(annotation.value().isEmpty() ? modid : annotation.value());
            if (instance == null) continue;
            field.setAccessible(true);
            field.set(Modifier.isStatic(field.getModifiers()) ? null : mod, instance);
        }
    }

    private static void fire(Object mod, Object event) throws ReflectiveOperationException {
        for (Method method : mod.getClass().getDeclaredMethods()) {
            Class<?>[] params = method.getParameterTypes();
            if (method.isAnnotationPresent(Mod.EventHandler.class) && params.length == 1 && params[0] == event.getClass()) {
                method.setAccessible(true);
                method.invoke(mod, event);
            }
        }
    }

    private static Object newInstance(String name) throws ReflectiveOperationException {
        return Class.forName(name, true, ForgeCompat.class.getClassLoader()).getDeclaredConstructor().newInstance();
    }

    static void scanMods(ZipFile zip, Path source) throws IOException {
        for (Enumeration<? extends ZipEntry> it = zip.entries(); it.hasMoreElements(); ) {
            ZipEntry entry = it.nextElement();
            if (!entry.getName().endsWith(".class")) continue;
            try (InputStream in = zip.getInputStream(entry)) {
                scanMod(new ClassReader(in), source);
            }
        }
    }

    private static void scanMod(ClassReader reader, Path source) {
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public AnnotationVisitor visitAnnotation(String desc, boolean visible) {
                if (!desc.equals(MOD_DESC)) return null;
                return new AnnotationVisitor(Opcodes.ASM9) {
                    private String modid;
                    private String name = "";
                    private String version = "";
                    private String guiFactory = "";

                    @Override
                    public void visit(String key, Object value) {
                        if (key.equals("modid")) modid = (String) value;
                        else if (key.equals("name")) name = (String) value;
                        else if (key.equals("version")) version = (String) value;
                        else if (key.equals("guiFactory")) guiFactory = (String) value;
                    }

                    @Override
                    public void visitEnd() {
                        if (modid == null) return;
                        if (!guiFactory.isEmpty()) GUI_FACTORIES.put(modid, guiFactory);
                        MOD_CLASSES.put(reader.getClassName().replace('/', '.'), modid);
                        MODS.put(modid, new Loader.Container(modid, name.isEmpty() ? modid : name, version, source.toFile()));
                    }
                };
            }
        }, ClassReader.SKIP_CODE);
    }

    static Map<String, byte[]> readJar(ZipFile zip) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        for (Enumeration<? extends ZipEntry> it = zip.entries(); it.hasMoreElements(); ) {
            ZipEntry entry = it.nextElement();
            if (entry.isDirectory()) continue;
            try (InputStream in = zip.getInputStream(entry)) {
                entries.put(entry.getName(), readAll(in));
            }
        }
        return entries;
    }

    static Map<String, byte[]> readJar(byte[] jar) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(jar))) {
            for (ZipEntry entry; (entry = in.getNextEntry()) != null; ) {
                if (!entry.isDirectory()) entries.put(entry.getName(), readAll(in));
            }
        }
        return entries;
    }

    static void remapJar(Map<String, byte[]> entries, Path source, Path out, FileTime mtime) throws IOException {
        Mappings mappings = mappings();
        entries.keySet().removeIf(name -> name.startsWith("META-INF/") && (name.endsWith(".SF") || name.endsWith(".RSA") || name.endsWith(".DSA"))
                || name.startsWith("org/spongepowered/") || name.startsWith("org/objectweb/asm/") || name.startsWith("META-INF/services/org.spongepowered.") || name.equals("META-INF/services/javax.annotation.processing.Processor"));
        mappings.modClasses.clear();
        mappings.mixinTargets.clear();
        mappings.capturedFields.clear();
        for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
            if (!entry.getKey().endsWith(".class")) continue;
            ClassReader reader = new ClassReader(entry.getValue());
            mappings.modClasses.put(reader.getClassName(), new Mappings.ClassInfo(reader));
            scanMod(reader, source);
            scanMixin(reader, mappings);
        }
        Map<String, byte[]> transformed = new LinkedHashMap<>();
        entries.forEach((name, bytes) -> transformed.put(name, name.endsWith(".class")
                ? legacyAnnotations(remap(bytes, mappings.toInt, true, false))
                : name.endsWith(".refmap.json") || name.endsWith("-refmap.json") ? remapRefmap(bytes, mappings) : bytes));
        Path tmp = out.resolveSibling(out.getFileName() + ".tmp");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(tmp))) {
            for (Map.Entry<String, byte[]> entry : transformed.entrySet()) {
                byte[] bytes = entry.getValue();
                zos.putNextEntry(new ZipEntry(entry.getKey()));
                zos.write(bytes);
                zos.closeEntry();
            }
        }
        Files.move(tmp, out, StandardCopyOption.REPLACE_EXISTING);
        Files.setLastModifiedTime(out, mtime);
    }

    /** Java 25 ignores synthetic annotation members; old obfuscators marked real members synthetic. */
    static byte[] legacyAnnotations(byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        if ((reader.getAccess() & Opcodes.ACC_ANNOTATION) == 0) return bytes;
        ClassWriter writer = new ClassWriter(0);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                if ((access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT)) == (Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT)
                        && desc.startsWith("()")) access &= ~Opcodes.ACC_SYNTHETIC;
                return super.visitMethod(access, name, desc, signature, exceptions);
            }
        }, 0);
        return writer.toByteArray();
    }

    private static void scanMixin(ClassReader reader, Mappings mappings) {
        ClassNode node = new ClassNode();
        reader.accept(node, ClassReader.SKIP_CODE);
        if (node.invisibleAnnotations == null) return;
        for (AnnotationNode annotation : node.invisibleAnnotations) {
            if (!annotation.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;") || annotation.values == null) continue;
            for (Object value : annotation.values) {
                if (value instanceof List<?> list && !list.isEmpty()) {
                    mappings.mixinTargets.put(node.name, list.get(0) instanceof Type type ? type.getInternalName() : ((String) list.get(0)).replace('.', '/'));
                }
            }
        }
        for (FieldNode field : node.fields) {
            if (field.visibleAnnotations == null) continue;
            for (AnnotationNode annotation : field.visibleAnnotations) {
                if (annotation.desc.equals("Lorg/spongepowered/asm/mixin/Shadow;") && annotation.values != null && annotation.values.toString().contains("val$")) {
                    mappings.capturedFields.add(node.name + "/" + field.name);
                }
            }
        }
    }

    private static byte[] remapRefmap(byte[] bytes, Mappings mappings) {
        Matcher matcher = REFMAP_VALUE.matcher(new String(bytes, StandardCharsets.UTF_8));
        StringBuffer out = new StringBuffer();
        while (matcher.find()) matcher.appendReplacement(out, Matcher.quoteReplacement(matcher.group(1) + mappings.mapReference(matcher.group(2)) + "\""));
        matcher.appendTail(out);
        return out.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] remap(byte[] bytes, Remapper remapper, boolean hooks, boolean legacy) {
        ClassWriter writer = new ClassWriter(0);
        ClassVisitor next = hooks ? new HookVisitor(writer) : legacy ? new LegacyVisitor(writer) : writer;
        new ClassReader(bytes).accept(new ClassRemapper(next, remapper), 0);
        return writer.toByteArray();
    }

    static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        for (int n; (n = in.read(buffer)) != -1; ) out.write(buffer, 0, n);
        return out.toByteArray();
    }

    private static final class LegacyVisitor extends ClassVisitor {
        LegacyVisitor(ClassVisitor next) {
            super(Opcodes.ASM9, next);
        }

        @Override
        public AnnotationVisitor visitTypeAnnotation(int typeRef, TypePath typePath, String desc, boolean visible) {
            return null;
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
            return new MethodVisitor(Opcodes.ASM9, super.visitMethod(access, name, desc, signature, exceptions)) {
                @Override
                public void visitParameter(String name, int access) {
                }

                @Override
                public AnnotationVisitor visitTypeAnnotation(int typeRef, TypePath typePath, String desc, boolean visible) {
                    return null;
                }

                @Override
                public AnnotationVisitor visitInsnAnnotation(int typeRef, TypePath typePath, String desc, boolean visible) {
                    return null;
                }

                @Override
                public AnnotationVisitor visitTryCatchAnnotation(int typeRef, TypePath typePath, String desc, boolean visible) {
                    return null;
                }

                @Override
                public AnnotationVisitor visitLocalVariableAnnotation(int typeRef, TypePath typePath, Label[] start, Label[] end, int[] index, String desc, boolean visible) {
                    return null;
                }
            };
        }
    }

    private static AnnotationVisitor forgeTargets(AnnotationVisitor next) {
        return next == null ? null : new AnnotationVisitor(Opcodes.ASM9, next) {
            @Override
            public void visit(String name, Object value) {
                // the vanilla call stays in place so Fabric mixins can target it, see GameRendererMixin
                if (FORGE_DRAW_SCREEN.equals(value)) {
                    value = "L" + mappings().mcpToRuntime("net/minecraft/client/gui/GuiScreen") + ";" + mappings().srgToRuntime("func_73863_a") + "(IIF)V";
                } else if (value instanceof String s && s.contains("net/minecraftforge/")) {
                    Matcher matcher = DESC_CLASS.matcher(s);
                    StringBuilder out = new StringBuilder();
                    while (matcher.find()) {
                        String mapped = mappings().mcpToRuntime(matcher.group(1));
                        matcher.appendReplacement(out, Matcher.quoteReplacement("L" + (mapped == null ? matcher.group(1) : mapped) + ";"));
                    }
                    value = matcher.appendTail(out).toString();
                }
                super.visit(name, value);
            }

            @Override
            public AnnotationVisitor visitAnnotation(String name, String desc) {
                return forgeTargets(super.visitAnnotation(name, desc));
            }

            @Override
            public AnnotationVisitor visitArray(String name) {
                return forgeTargets(super.visitArray(name));
            }
        };
    }

    private static final class HookVisitor extends ClassVisitor {
        private final String handshake = mappings().mcpToRuntime("net/minecraft/network/handshake/client/C00Handshake");
        private final String handshakeDesc = "(ILjava/lang/String;IL" + mappings().mcpToRuntime("net/minecraft/network/EnumConnectionState") + ";";
        private final String simpleResourceManager = mappings().mcpToRuntime("net/minecraft/client/resources/SimpleReloadableResourceManager");
        private final String reloadableResourceManager = mappings().mcpToRuntime("net/minecraft/client/resources/IReloadableResourceManager");

        private String name;
        private String mixinTarget;

        HookVisitor(ClassVisitor next) {
            super(Opcodes.ASM9, next);
        }

        @Override
        public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
            this.name = name;
            super.visit(version, access, name, signature, superName, interfaces);
        }

        @Override
        public AnnotationVisitor visitAnnotation(String desc, boolean visible) {
            AnnotationVisitor next = super.visitAnnotation(desc, visible);
            if (!desc.equals("Lorg/spongepowered/asm/mixin/Mixin;")) return next;
            return new AnnotationVisitor(Opcodes.ASM9, next) {
                @Override
                public AnnotationVisitor visitArray(String key) {
                    return new AnnotationVisitor(Opcodes.ASM9, super.visitArray(key)) {
                        @Override
                        public void visit(String key, Object value) {
                            if (mixinTarget == null) mixinTarget = value instanceof Type type ? type.getInternalName() : mappings().mcpToRuntime(((String) value).replace('.', '/'));
                            super.visit(key, value);
                        }
                    };
                }
            };
        }

        private String outerInstance(String owner, String name, String desc) {
            if (mixinTarget == null || !owner.equals(this.name) || !name.startsWith("this$") && !mappings().capturedFields.contains(owner + "/" + name)) return name;
            String mapped = mappings().fieldByDesc(mixinTarget, desc);
            return mapped == null ? name : mapped;
        }

        @Override
        public FieldVisitor visitField(int access, String name, String desc, String signature, Object value) {
            return super.visitField(access, outerInstance(this.name, name, desc), desc, signature, value);
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
            if (mixinTarget == null) return hooks(access, name, desc, signature, exceptions);
            return new MethodNode(Opcodes.ASM9, access, name, desc, signature, exceptions) {
                @Override
                public void visitEnd() {
                    if ((access & Opcodes.ACC_PRIVATE) == 0 && (isOverwrite(visibleAnnotations) || isOverwrite(invisibleAnnotations))) {
                        access = access & ~Opcodes.ACC_PROTECTED | Opcodes.ACC_PUBLIC;
                    }
                    accept(hooks(access, name, desc, signature, exceptions.toArray(new String[0])));
                }
            };
        }

        private static boolean isOverwrite(List<AnnotationNode> annotations) {
            return annotations != null && annotations.stream().anyMatch(annotation -> annotation.desc.equals("Lorg/spongepowered/asm/mixin/Overwrite;"));
        }

        private MethodVisitor hooks(int access, String name, String desc, String signature, String[] exceptions) {
            return new MethodVisitor(Opcodes.ASM9, super.visitMethod(access, name, desc, signature, exceptions)) {
                @Override
                public AnnotationVisitor visitAnnotation(String desc, boolean visible) {
                    return forgeTargets(super.visitAnnotation(desc, visible));
                }

                @Override
                public void visitFieldInsn(int opcode, String owner, String name, String desc) {
                    super.visitFieldInsn(opcode, owner, outerInstance(owner, name, desc), desc);
                }

                @Override
                public void visitTypeInsn(int opcode, String type) {
                    super.visitTypeInsn(opcode, opcode == Opcodes.CHECKCAST && type.equals(simpleResourceManager) ? reloadableResourceManager : type);
                }

                @Override
                public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
                    if (opcode == Opcodes.INVOKEVIRTUAL && owner.equals(simpleResourceManager)) {
                        super.visitMethodInsn(Opcodes.INVOKEINTERFACE, reloadableResourceManager, name, desc, true);
                    } else if (opcode == Opcodes.INVOKESPECIAL && owner.equals(handshake) && desc.equals(handshakeDesc + "Z)V")) {
                        super.visitInsn(Opcodes.POP);
                        super.visitMethodInsn(opcode, owner, name, handshakeDesc + ")V", itf);
                    } else if (opcode == Opcodes.INVOKEVIRTUAL && owner.equals("java/lang/Class") && name.equals("getDeclaredField")) {
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, "org/polyfrost/forgecompat/Hooks", "getDeclaredField", "(Ljava/lang/Class;Ljava/lang/String;)Ljava/lang/reflect/Field;", false);
                    } else {
                        super.visitMethodInsn(opcode, owner, name, desc, itf);
                    }
                }
            };
        }
    }
}
