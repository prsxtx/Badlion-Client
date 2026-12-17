package org.polyfrost.forgecompat;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.UUID;
import java.util.Map;
import java.nio.charset.StandardCharsets;
import org.badlion.titans.ServerAccount;
import org.badlion.titans.TitansApi;
import org.oneclient.unified.runtime.UnifiedPlatform;
import org.objectweb.asm.*;

/** Optional, local 1.8.9 addon. Neither a cached rank nor a JVM flag grants access. */
final class AdminForgeMod {
    static final String SHA256 = "3b668a283f05cacc67af40f3a2de22a234459fc03ac7a59eafad1db99766ef20";
    static final long SIZE = 951_771;
    private static final String SERVICE = "https://169.58.79.130";

    static Path localJar(Path gameDir) {
        return gameDir.resolve(".badlion/admin-mods/1.8.9/sativa-v10.jar");
    }

    /** Hash the same in-memory snapshot that will subsequently be remapped. */
    static byte[] snapshot(Path jar) throws IOException {
        if (Files.size(jar) != SIZE) return null;
        byte[] bytes;
        try (var stream = Files.newInputStream(jar)) { bytes = stream.readNBytes((int) SIZE + 1); }
        return matches(bytes) ? bytes : null;
    }

    static boolean matches(byte[] bytes) {
        if (bytes.length != SIZE) return false;
        try {
            return SHA256.equals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)));
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    static Map<String, byte[]> entries(byte[] snapshot) throws IOException {
        if (!matches(snapshot)) throw new IOException("Unreviewed Forge addon");
        Map<String, byte[]> entries = ForgeCompat.readJar(snapshot);
        JsonObject mixins = JsonParser.parseString(new String(entries.get("mixins.client.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        // Allow Badlion's higher-priority injectors to attach to Sativa's overwritten methods.
        mixins.addProperty("mixinPriority", 900);
        entries.put("mixins.client.json", mixins.toString().getBytes(StandardCharsets.UTF_8));
        // Set only the addon's initial binding; saved custom bindings still take precedence.
        String client = "net/bplaced/azoq/Client.class";
        ClassWriter writer = new ClassWriter(0);
        int[] changed = {0};
        new ClassReader(entries.get(client)).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                MethodVisitor next = super.visitMethod(access, name, desc, signature, exceptions);
                if (!name.equals("startShit") || !desc.equals("()V")) return next;
                return new MethodVisitor(Opcodes.ASM9, next) {
                    @Override public void visitIntInsn(int opcode, int operand) {
                        if (opcode == Opcodes.BIPUSH && operand == 54) {
                            // Right Control leaves Right Shift available for Badlion's settings.
                            changed[0]++; super.visitIntInsn(Opcodes.SIPUSH, 157);
                        } else super.visitIntInsn(opcode, operand);
                    }
                };
            }
        }, 0);
        if (changed[0] != 1) throw new IOException("Unexpected addon key binding layout");
        entries.put(client, writer.toByteArray());
        String gui = "net/bplaced/azoq/module/modules/render/ModuleClickGui.class";
        ClassWriter guiWriter = new ClassWriter(0);
        int[] annotationChanged = {0};
        new ClassReader(entries.get(gui)).accept(new ClassVisitor(Opcodes.ASM9, guiWriter) {
            @Override public AnnotationVisitor visitAnnotation(String desc, boolean visible) {
                AnnotationVisitor next = super.visitAnnotation(desc, visible);
                if (!desc.equals("Lnet/bplaced/azoq/module/Module$Information;")) return next;
                return new AnnotationVisitor(Opcodes.ASM9, next) {
                    @Override public void visit(String name, Object value) {
                        if (name.equals("keyBind") && Integer.valueOf(54).equals(value)) {
                            annotationChanged[0]++; value = 157;
                        }
                        super.visit(name, value);
                    }
                };
            }
        }, 0);
        if (annotationChanged[0] != 1) throw new IOException("Unexpected addon GUI binding annotation");
        entries.put(gui, guiWriter.toByteArray());
        return entries;
    }

    static boolean authorized() {
        try {
            Class<?> privacy = Class.forName("org.polyfrost.polyplus.privacy.PrivacyConsent");
            if (!Boolean.TRUE.equals(privacy.getMethod("allowsOnlineServices").invoke(null))) return false;
            String[] args = UnifiedPlatform.loader().getLaunchArguments(false);
            UUID id = identity(argument(args, "--uuid"));
            String name = argument(args, "--username");
            String token = argument(args, "--accessToken");
            if (token.length() < 16 || token.length() > 16384) return false;
            try (TitansApi api = new TitansApi(SERVICE, id, name, serverId -> join(id, token, serverId))) {
                ServerAccount account = api.account();
                return account.fresh() && account.rank().isAdministrator();
            }
        } catch (Exception | LinkageError unavailable) {
            // Exceptions from authentication must never log credentials or response bodies.
            return false;
        }
    }

    static String argument(String[] args, String key) {
        String result = null;
        for (int i = 0; i < args.length; i++) {
            if (!args[i].equals(key)) continue;
            if (result != null || ++i >= args.length) throw new IllegalArgumentException("Ambiguous game identity");
            result = args[i];
        }
        if (result == null || result.isEmpty()) throw new IllegalArgumentException("Missing game identity");
        return result;
    }

    static UUID identity(String value) {
        if (value.matches("[0-9a-fA-F]{32}")) value = value.replaceFirst(
                "(.{8})(.{4})(.{4})(.{4})(.{12})", "$1-$2-$3-$4-$5");
        if (!value.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}"))
            throw new IllegalArgumentException("Invalid game identity");
        return UUID.fromString(value);
    }

    private static void join(UUID id, String token, String serverId) throws Exception {
        JsonObject proof = new JsonObject();
        proof.addProperty("accessToken", token);
        proof.addProperty("selectedProfile", id.toString().replace("-", ""));
        proof.addProperty("serverId", serverId);
        HttpRequest request = HttpRequest.newBuilder(URI.create("https://sessionserver.mojang.com/session/minecraft/join"))
                .timeout(Duration.ofSeconds(8)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(proof.toString())).build();
        try (HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4))
                .followRedirects(HttpClient.Redirect.NEVER).build()) {
            if (client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode() != 204)
                throw new IOException("Minecraft identity could not be verified");
        }
    }
}
