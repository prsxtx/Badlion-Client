import com.google.gson.*;
import org.badlion.client.fonts.ClientFonts;
import java.awt.*;
import java.awt.font.FontRenderContext;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/** Keeps the supplied bitmap byte-for-byte and bakes matching legacy glyphs from supplied fonts. */
class BakeClientFonts {
    static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    static void json(Path file, JsonObject data) throws Exception {
        Files.createDirectories(file.getParent()); Files.writeString(file, JSON.toJson(data) + "\n", StandardCharsets.UTF_8);
    }
    public static void main(String[] args) throws Exception {
        Path input = Path.of(args[0]).toAbsolutePath().normalize(), output = Path.of(args[1]).toAbsolutePath().normalize();
        Path fonts = output.resolve("assets/badlion_client/font"), textures = output.resolve("assets/badlion_client/textures/font");
        Files.createDirectories(textures);
        try (var files = Files.walk(input)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                String relative = input.relativize(file).toString().toLowerCase(Locale.ROOT);
                // The bitmap metrics are source data, not Minecraft font-provider definitions.
                Path destinationRoot = relative.startsWith("badlion-font-") ? output.resolve("META-INF/badlion/font-source") : fonts;
                Path dest = destinationRoot.resolve(relative).normalize();
                if (!dest.startsWith(destinationRoot)) throw new IllegalArgumentException("Invalid font path");
                Files.createDirectories(dest.getParent()); Files.copy(file, dest, StandardCopyOption.REPLACE_EXISTING);
            }
        }
        JsonArray chars = new JsonArray();
        for (int row = 0; row < 16; row++) {
            StringBuilder line = new StringBuilder();
            for (int column = 0; column < 16; column++) { int cp = 32 + row * 16 + column; line.append((char)(cp <= 255 ? cp : 0)); }
            chars.add(line.toString());
        }
        for (var family : ClientFonts.FAMILIES) {
            if (family.id().equals("vanilla")) continue;
            BufferedImage image; JsonObject widths; float em, baseline, size;
            JsonObject definition = new JsonObject(); JsonArray providers = new JsonArray(); JsonObject provider = new JsonObject();
            if (family.id().equals("badlion")) {
                Path original = input.resolve("badlion-font-0.png");
                image = ImageIO.read(original.toFile());
                Files.copy(original, textures.resolve("badlion.png"), StandardCopyOption.REPLACE_EXISTING);
                widths = JsonParser.parseString(Files.readString(input.resolve("badlion-font-data-0.json"))).getAsJsonObject();
                em = 128; baseline = 108; size = 10;
                provider.addProperty("type", "bitmap"); provider.addProperty("file", "badlion_client:font/badlion.png");
                provider.addProperty("height", 10); provider.addProperty("ascent", 8); provider.add("chars", chars);
            } else {
                Font font = Font.createFont(Font.TRUETYPE_FONT, output.resolve(family.regular()).toFile()).deriveFont(96f);
                image = new BufferedImage(2048,2048,BufferedImage.TYPE_INT_ARGB); widths = new JsonObject();
                Graphics2D graphics = image.createGraphics();
                graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                graphics.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
                graphics.setColor(Color.WHITE); graphics.setFont(font); FontRenderContext context = graphics.getFontRenderContext();
                for (int cp=32; cp<=255; cp++) {
                    int index = cp-32; String text = Character.toString(cp);
                    widths.addProperty(Integer.toString(cp), font.getStringBounds(text,context).getWidth());
                    graphics.drawString(text, index%16*128, index/16*128+100);
                }
                graphics.dispose(); ImageIO.write(image,"PNG",textures.resolve(family.id()+".png").toFile());
                em=96; baseline=100; size=9;
                provider.addProperty("type","ttf");
                String nativeFile = family.regular().substring("assets/badlion_client/font/".length());
                if (nativeFile.endsWith(".otf")) nativeFile = "native/" + family.id() + ".ttf";
                provider.addProperty("file", "badlion_client:" + nativeFile);
                provider.addProperty("size", 9); provider.addProperty("oversample", 2); JsonArray shift=new JsonArray(); shift.add(0);shift.add(0);provider.add("shift",shift);
            }
            providers.add(provider); JsonObject fallback=new JsonObject();fallback.addProperty("type","reference");fallback.addProperty("id","minecraft:default");providers.add(fallback);definition.add("providers",providers);
            json(fonts.resolve(family.id()+".json"),definition);
            JsonObject metadata=new JsonObject();metadata.addProperty("cell",128);metadata.addProperty("em",em);metadata.addProperty("baseline",baseline);metadata.addProperty("gameSize",size);metadata.add("widths",widths);
            json(textures.resolve(family.id()+".json"),metadata);
            System.out.println("Prepared "+family.name());
        }
    }
}
