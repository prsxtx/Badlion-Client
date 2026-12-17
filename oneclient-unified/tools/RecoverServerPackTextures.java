import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** Builds a local resource pack from exact missing texture paths in two verified downloads. */
public class RecoverServerPackTextures {
    private static final String TEXTURE = "([a-z0-9_./-]+)";
    private static final Pattern FONT = Pattern.compile("FileNotFoundException: hugosmp:textures/" + TEXTURE + "\\.png$");
    private static final Pattern SPRITE = Pattern.compile("^ {4}hugosmp:" + TEXTURE + "$");

    public static void main(String[] args) throws Exception {
        if (args.length != 5) throw new IllegalArgumentException("Expected active pack, prior pack, log, pack format and output");
        Path current = Path.of(args[0]);
        Path previous = Path.of(args[1]);
        verifyDownload(current);
        verifyDownload(previous);
        int format = Integer.parseInt(args[3]);

        var fonts = new TreeSet<String>();
        var sprites = new TreeSet<String>();
        boolean missingModelTextures = false;
        try (var log = Files.newBufferedReader(Path.of(args[2]))) {
            for (String line; (line = log.readLine()) != null;) {
                var font = FONT.matcher(line);
                if (font.find()) fonts.add(font.group(1));
                if (line.startsWith("[")) missingModelTextures = line.contains("Missing textures in model hugosmp:");
                var sprite = SPRITE.matcher(line);
                if (missingModelTextures && sprite.matches()) sprites.add(sprite.group(1));
            }
        }

        Path output = Path.of(args[4]);
        try (var active = new ZipFile(current.toFile()); var prior = new ZipFile(previous.toFile())) {
            fonts.removeIf(path -> !recoverable(active, prior, path));
            sprites.removeIf(path -> !recoverable(active, prior, path));
            var textures = new TreeSet<>(fonts);
            textures.addAll(sprites);
            if (textures.isEmpty() || sprites.isEmpty()) throw new IOException("No matching missing model textures found in the prior pack");

            try (var pack = new ZipOutputStream(Files.newOutputStream(output, java.nio.file.StandardOpenOption.CREATE_NEW))) {
                put(pack, "pack.mcmeta", ("{\"pack\":{\"description\":\"Local HugoSMP cached texture recovery\","
                    + "\"pack_format\":%d,\"min_format\":%d,\"max_format\":%d}}").formatted(format, format, format).getBytes(StandardCharsets.UTF_8));
                var atlas = new StringBuilder("{\"sources\":[");
                for (String sprite : sprites) {
                    if (atlas.charAt(atlas.length() - 1) != '[') atlas.append(',');
                    atlas.append("{\"type\":\"single\",\"resource\":\"hugosmp:").append(sprite)
                        .append("\",\"sprite\":\"hugosmp:").append(sprite).append("\"}");
                }
                put(pack, "assets/minecraft/atlases/blocks.json", atlas.append("]}").toString().getBytes(StandardCharsets.UTF_8));
                for (String texture : textures) {
                    String png = asset(texture);
                    copy(prior, pack, png, 8 * 1024 * 1024);
                    if (prior.getEntry(png + ".mcmeta") != null && active.getEntry(png + ".mcmeta") == null) {
                        copy(prior, pack, png + ".mcmeta", 64 * 1024);
                    }
                }
            }
            System.out.printf("Recovered %d font textures and %d model sprites (%d unique textures)%n",
                fonts.size(), sprites.size(), textures.size());
        }
    }

    private static boolean recoverable(ZipFile active, ZipFile prior, String path) {
        if (path.startsWith("/") || path.contains("..") || path.contains("//")) return false;
        String png = asset(path);
        return active.getEntry(png) == null && prior.getEntry(png) != null;
    }

    private static String asset(String path) {
        return "assets/hugosmp/textures/" + path + ".png";
    }

    private static void verifyDownload(Path path) throws Exception {
        MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
        try (var bytes = new DigestInputStream(Files.newInputStream(path), sha1)) {
            bytes.transferTo(java.io.OutputStream.nullOutputStream());
        }
        if (!HexFormat.of().formatHex(sha1.digest()).equals(path.getFileName().toString())) {
            throw new IOException("The downloaded pack does not match its checksum: " + path.getFileName());
        }
    }

    private static void copy(ZipFile from, ZipOutputStream to, String name, int maximum) throws IOException {
        try (var input = from.getInputStream(from.getEntry(name))) {
            byte[] data = input.readNBytes(maximum + 1);
            if (data.length > maximum) throw new IOException("Texture entry exceeds the size limit: " + name);
            put(to, name, data);
        }
    }

    private static void put(ZipOutputStream pack, String name, byte[] data) throws IOException {
        var entry = new ZipEntry(name);
        entry.setTime(0);
        pack.putNextEntry(entry);
        pack.write(data);
        pack.closeEntry();
    }
}
