package org.badlion.titans;

import org.badlion.titans.cosmetics.*;
import com.google.gson.*;
import java.io.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.badlion.titans.geometry.CosmeticThumbnails;
import org.badlion.titans.geometry.AppearanceGeometry;
import org.badlion.titans.geometry.ArtCatalog;
import org.badlion.titans.geometry.PremiumAttachments;
import org.badlion.titans.geometry.PremiumWorldEffects;
import org.badlion.titans.geometry.SprayArt;
import org.badlion.titans.geometry.SpraySurface;
import org.badlion.titans.geometry.Vec3;
import org.badlion.titans.geometry.WorldBuffer;

/** Checks original data against packaged assets, independently of Minecraft mappings or OpenGL. */
public final class TitansAssetsTest {
    public static void main(String[] args) throws Exception {
        Set<String> frames=new HashSet<>(),models=new HashSet<>();int entries=0,triangles=0;
        try(var input=TitansAssetsTest.class.getResourceAsStream("/META-INF/badlion/titans/hologram-markup.json")){
            var cases=new JsonParser().parse(new InputStreamReader(Objects.requireNonNull(input),java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            for(var value:cases.getAsJsonArray("valid")){
                var item=value.getAsJsonObject();String raw=item.get("raw").getAsString();var glyphs=HologramText.glyphs(raw);
                require(HologramText.clean(raw).equals(item.get("normalized").getAsString()),"Canonical hologram formatting");
                require(glyphs.stream().map(HologramText.Glyph::text).reduce("",String::concat).equals(item.get("visible").getAsString()),"Hologram visible text");
                require(glyphs.get(0).color()==item.get("first").getAsInt()&&glyphs.get(glyphs.size()-1).color()==item.get("last").getAsInt(),"Gradient endpoint colors");
            }
            for(var raw:cases.getAsJsonArray("invalid")){
                boolean rejected=false;try{HologramText.clean(raw.getAsString());}catch(IllegalArgumentException expected){rejected=true;}
                require(rejected,"Invalid hologram accepted");
            }
            require(HologramText.effect("&#123456Text","rainbow",0,0,1).equals(HologramText.glyphs("&#123456Text")),"Inline colors override animated palette");
        }
        for(String kind:List.of("hat","sword","bow","wings","spray","cape","shield","companion","emote")) {
            List<CosmeticCatalog.Entry> group=CosmeticCatalog.entries(kind);
            require(!group.isEmpty(),"Missing catalog "+kind);
            for(var entry:group) {
                entries++;require(CosmeticCatalog.get(kind,entry.id())==entry,"Unstable cosmetic ID");
                frames.addAll(entry.frames());
                if(entry.model()!=null&&entry.model().contains(":"))models.add(entry.model());
                if(entry.kind().equals("item")&&entry.data().has("parts"))for(var part:entry.data().getAsJsonArray("parts"))models.add(part.getAsJsonObject().get("model").getAsString());
                if(entry.data().has("textures"))for(var texture:entry.data().getAsJsonObject("textures").entrySet())frames.add(texture.getValue().getAsString());
                if(!entry.frames().isEmpty())require(entry.frame(-.1)!=null&&entry.frame(1e12)!=null,"Animation bounds");
            }
        }
        for(String frame:frames)try(var input=TitansAssetsTest.class.getResourceAsStream(CosmeticCatalog.resource(frame))) {
            require(input!=null,"Missing frame "+frame);var data=new DataInputStream(input);
            require(data.readLong()==0x89504e470d0a1a0aL,"Not a PNG "+frame);
            require(data.readInt()==13&&data.readInt()==0x49484452,"Invalid PNG header "+frame);
            int width=data.readInt(),height=data.readInt();require(width>0&&height>0&&width<=8192&&height<=8192,"Texture budget "+frame);
        }
        for(String model:models){var mesh=ObjMesh.get(model);require(mesh.vertices().size()%4==0,"Quad conversion "+model);triangles+=mesh.triangles();}
        for (String file : List.of("hat_cap.obj", "hat_cowboy.obj", "hat_sombrero.obj", "hat_tophat_tall.obj")) {
            String model = "adin:models/wardrobe/hats/" + file;
            HatPlacement bare = HatPlacement.of(model, true, false);
            HatPlacement armor = HatPlacement.of(model, true, true);
            require(bare.equals(new HatPlacement(1,1,1,0,0)), "Preserve Adin's authored hat coordinates: " + file);
            require(armor.equals(new HatPlacement(1.25f,1.125f,1.25f,-1f/32f,0)), "Adin helmet clearance: " + file);
        }
        require(HatPlacement.of("hat_crown.obj", true, false).y() == 0, "Authored crown height");
        require(HatPlacement.of("hat_glasses.obj", true, false).z() == 0, "Preserve authored face attachment");
        require(HatPlacement.of("hat_bunnytail.obj", false, false).y() == 0, "Body attachment height");
        int thumbnails = 0;
        for (String kind : List.of("cape", "shield", "hat", "wings", "companion", "sword", "bow", "emote", "spray")) {
            for (var entry : CosmeticCatalog.entries(kind)) {
                if (kind.equals("hat") && entry.model() == null) continue;
                byte[] bytes = CosmeticThumbnails.png(kind, entry.id());
                require(bytes != null, "Missing cosmetic preview " + kind + ":" + entry.id());
                var preview = ImageIO.read(new ByteArrayInputStream(bytes));
                require(preview != null && preview.getWidth() <= 128 && preview.getHeight() <= 128,
                    "Invalid cosmetic preview dimensions " + entry.id());
                long visible = Arrays.stream(preview.getRGB(0, 0, preview.getWidth(), preview.getHeight(),
                    null, 0, preview.getWidth())).filter(pixel -> (pixel >>> 24) >= 20).count();
                require(visible > 60, "Blank cosmetic preview " + kind + ":" + entry.id());
                thumbnails++;
            }
        }
        int itemStates=0;
        for(String kind:List.of("sword","bow"))for(var item:CosmeticCatalog.entries(kind)){
            int animationFrames=org.badlion.titans.geometry.ItemGeometry.frames(item);
            for(int frame=0;frame<animationFrames;frame++)for(int pull=0;pull<(kind.equals("bow")?4:1);pull++){
                var mesh=org.badlion.titans.geometry.ItemGeometry.mesh(kind,item.id(),"diamond",pull,frame,0xffffff,true);
                require(!mesh.faces().isEmpty(),"Missing item geometry "+item.id()+" pull="+pull+" frame="+frame);
                for(var face:mesh.faces())for(var vertex:List.of(face.a(),face.b(),face.c(),face.d())){
                    var point=vertex.position();require(point.x>=.06999&&point.x<=.93001&&point.y>=.06999&&point.y<=.93001&&point.z>=.06999&&point.z<=.93001,"Item GUI geometry exceeds canonical display bounds "+item.id());
                }
                itemStates++;
            }
        }
        Selection original=Selection.parse("{\"rank\":\"admin\",\"accessToken\":\"secret\",\"wardrobe\":{\"hat\":\"headwear_1\",\"hatColor\":16711680},\"cape\":\"invalid\"}");
        require(!original.json().has("rank")&&!original.json().has("accessToken"),"Authority leaked into a look");
        require(original.id("cape")==null&&original.wardrobeId("hat").equals("headwear_1"),"Selection IDs");
        JsonObject copy=original.json();copy.addProperty("shieldSize",150);require(original.number("shieldSize")==81,"Mutable selection or incorrect Adin reference size");
        var shieldLook = Selection.parse("{\"shield\":\"iron_revenant\",\"shieldSize\":100}");
        require(shieldLook.size("shield") == 100, "Explicit shield sizes are preserved");
        require(shieldLook.withSize("shield", Selection.defaultSize("shield")).size("shield") == 81,
                "Reset reaches the exact Adin reference size even for a stored 100% shield");
        require(Selection.parse(original.toString()).equals(original),"Selection round trip");
        var alternativeHat = CosmeticCatalog.entries("hat").stream().filter(hat -> !hat.id().equals("headwear_1")).findFirst().orElseThrow();
        var sized = original.withSize("hat", 125).withId("hat", alternativeHat.id()).withSize("hat", 80);
        require(Selection.parse(sized.toString()).size("hat") == 80, "Persist a size for the second hat");
        require(sized.withId("hat", "headwear_1").size("hat") == 125, "Switching hats restores their individual sizes");
        var positioned = original.withHatPosition("x", 2).withHatPosition("y", 4).withHatPosition("z", -1)
                .withId("hat", alternativeHat.id()).withHatPosition("y", -3);
        require(Selection.parse(positioned.toString()).hatPosition("y") == -3, "Persist the second hat's position");
        var firstHat = positioned.withId("hat", "headwear_1");
        require(firstHat.hatPosition("x") == 2 && firstHat.hatPosition("y") == 4 && firstHat.hatPosition("z") == -1, "Restore each hat's own position");
        require(firstHat.resetHatPosition().hatPosition("y") == 0
                && firstHat.resetHatPosition().withId("hat", alternativeHat.id()).hatPosition("y") == -3, "Reset only the selected hat");
        require(LookLibrary.importLook(LookLibrary.exportLook(positioned)).equals(positioned), "Hat positions survive outfit export");
        for (boolean left : List.of(false, true)) {
            var shield = AppearanceGeometry.shield("solar_lion", left, Selection.DEFAULT_SHIELD_SIZE);
            var vertices = shield.faces().stream().flatMap(face -> List.of(face.a(), face.b(), face.c(), face.d()).stream()).toList();
            double minX = vertices.stream().mapToDouble(vertex -> vertex.position().x).min().orElseThrow();
            double maxX = vertices.stream().mapToDouble(vertex -> vertex.position().x).max().orElseThrow();
            double centerX = (minX + maxX) / 2;
            require(Math.abs(centerX) < .35, "Shield grip stays beside its arm instead of floating a block away");
        }
        var library=new LookLibrary();library.save("My look",original);require(new LookLibrary(library.toString()).outfits().get(0).look().equals(original),"Outfit persistence");
        require(LookLibrary.importLook(LookLibrary.exportLook(original)).equals(original),"Look import/export");
        UUID identity=UUID.fromString("00000000-0000-0000-0000-000000000001");
        JsonObject authority=new JsonParser().parse("{\"uuid\":\""+identity+"\",\"name\":\"TestUser\",\"now\":1000,\"rank\":\"insider\",\"rankExpiresAt\":null,\"validForSeconds\":30,\"premium\":{\"eligible\":true,\"expiresAt\":null}}").getAsJsonObject();
        ServerAccount account=ServerAccount.verified(authority,identity,"TestUser");
        JsonObject dashboard=new JsonParser().parse("{\"now\":1000,\"eligible\":true,\"petStage\":2,\"owned\":[\"royal\"],\"loans\":[{\"to\":\""+identity+"\",\"item\":\"astral\",\"accepted\":true,\"expiresAt\":1100},{\"to\":\""+identity+"\",\"item\":\"verdant\",\"accepted\":false,\"expiresAt\":5000}],\"beta\":false}").getAsJsonObject();
        ServerPremium permissions=ServerPremium.verified(dashboard,account);
        require(permissions.confirmed()&&permissions.owns("royal")&&permissions.owns("astral")&&!permissions.owns("verdant")&&!permissions.owns("eclipse"),"Only server-owned or accepted loans are active");
        Selection privileged=Selection.parse("{\"premium\":{\"edition\":\"eclipse\",\"charm\":\"comet\"}}");
        JsonObject sanitized=permissions.apply(privileged).json().getAsJsonObject("premium");
        require(sanitized.get("edition").getAsString().equals("none")&&sanitized.get("charm").getAsString().equals("none"),"Imported looks cannot grant premium ownership");
        require(!privileged.withoutPremium().hasPremium()&&privileged.hasPremium(),"Authority removal preserves the saved look");
        var appearance = Selection.parse("{\"premium\":{\"edition\":\"royal\",\"charm\":\"comet\",\"material\":\"crystal\",\"trail\":\"stars\",\"footprints\":\"paws\",\"aura\":\"orbit\",\"welcome\":\"ripple\"}}");
        var rendered = PremiumLook.of(appearance,2);
        var attachments = PremiumAttachments.geometry(appearance,rendered,1.25,true,true,false);
        require(attachments.stream().anyMatch(piece -> piece.fullbright() && !piece.mesh().faces().isEmpty()),"Comet has emissive pieces");
        require(attachments.stream().flatMap(piece -> piece.mesh().faces().stream()).allMatch(face -> face.color() >>> 24 == 160),"Crystal geometry must retain the original transparency");
        var effects = new PremiumWorldEffects();
        var at = new PremiumWorldEffects.Player(identity,new Vec3(0,64,0),true,rendered);
        effects.tick(List.of(at),1_000_000_000L);
        var moved = new PremiumWorldEffects.Player(identity,new Vec3(.5,64,0),true,rendered);
        effects.tick(List.of(moved),1_100_000_000L);
        var active = new WorldBuffer();effects.render(active,List.of(moved),1_200_000_000L);
        require(active.quads().size()==8&&!active.lines().isEmpty(),"Pawprints, trail and aura are emitted in the world");
        var expired = new WorldBuffer();effects.render(expired,List.of(moved),7_000_000_000L);
        require(expired.quads().isEmpty()&&!expired.lines().isEmpty(),"Footprints expire while the aura remains");
        var slab = SpraySurface.fit(20,64,-10,1,new Vec3(20.4,64.5,-9.5),List.of(new SpraySurface.Box(0,0,0,1,.5,1)));
        require(slab!=null&&slab.cy()==.5&&slab.size()==.95,"Spray follows the top of a half slab");
        require(slab.equals(SpraySurface.parse(slab.json("spray_0",identity.toString()))),"Spray coordinates survive the service exchange");
        var decal = new WorldBuffer();var design = ArtCatalog.spray("spray_0");
        slab.render(decal,design,design.thumbnail(),0x99ffffff);
        require(decal.textured().get(0).a().position().y>64.5&&decal.textured().get(0).a().position().y<64.51,"Decal stays slightly above the fitted face");
        var animated = ArtCatalog.spray("premium_royal");
        var first = SprayArt.frame(animated,0);var later = SprayArt.frame(animated,.7);
        require(!Arrays.equals(first.getRGB(0,0,128,128,null,0,128),later.getRGB(0,0,128,128,null,0,128)),"Premium spray changes with time");
        for(String invalid:List.of("{\"premium\":{\"primary\":{}}}","{\"premium\":{\"primary\":1.5}}","{\"premium\":{\"hologramEffect\":\"unknown\"}}")){
            boolean rejected=false;try{Selection.parse(invalid);}catch(RuntimeException expected){rejected=true;}require(rejected,"Malformed imported appearance must be rejected before rendering/UI");
        }
        dashboard.addProperty("eligible",false);require(permissions.confirmed(),"Caller cannot mutate verified dashboard");
        Thread.sleep(150);require(!permissions.owns("astral")&&permissions.owns("royal"),"Loans expire against service time");
        var nanos=new java.util.concurrent.atomic.AtomicLong();var clock=new org.badlion.titans.geometry.AnimationClock(nanos::get);
        nanos.set(1_000_000_000L);require(clock.seconds()==1,"Preview runs on elapsed time");
        clock.pause();nanos.set(20_000_000_000L);require(clock.seconds()==1,"Pause freezes every preview frame");
        clock.step(.05);require(clock.seconds()==1.05&&!clock.playing(),"Single animation step stays paused");
        clock.resume();nanos.set(21_000_000_000L);require(Math.abs(clock.seconds()-2.05)<.0001,"Resume preserves preview time");
        clock.seek(-10);require(clock.seconds()==0,"Timeline cannot go negative");
        var cloth=new org.badlion.titans.geometry.ClothSimulation();
        for(int tick=0;tick<1800;tick++){
            boolean crouching=tick>=600&&tick<1200;
            cloth.advance(new org.badlion.titans.geometry.ClothSimulation.Motion((float)Math.sin(tick*.02)*8,(float)Math.cos(tick*.03)*8,(float)Math.sin(tick*.01)*3,180,crouching),1f/90);
            if(tick%90==0){
                var mesh=cloth.geometry(org.badlion.titans.geometry.MeshBuffer.WHITE,crouching);
                require(mesh.faces().size()==154,"Original 8×12 cloth face budget");
                var compact=cloth.geometry(org.badlion.titans.geometry.MeshBuffer.WHITE,crouching,true);
                require(compact.faces().size()==48,"Compact cape keeps a two-sided 4×6 face grid");
                var compactStart=compact.faces().get(0).a(); var fullStart=mesh.faces().get(0).a();
                var compactEnd=compact.faces().get(46).c(); var fullEnd=mesh.faces().get(152).c();
                require(compactStart.position().subtract(fullStart.position()).length()==0 && compactStart.u()==fullStart.u() && compactStart.v()==fullStart.v() &&
                    compactEnd.position().subtract(fullEnd.position()).length()==0 && compactEnd.u()==fullEnd.u() && compactEnd.v()==fullEnd.v(),
                    "Compact cape preserves its corners and atlas coordinates");
                for(var face:mesh.faces())for(var vertex:List.of(face.a(),face.b(),face.c(),face.d())){
                    var point=vertex.position();require(point.length()<3,"Cloth remains bounded under movement/crouch/spin");
                    require(vertex.u()>=0&&vertex.u()<=1&&vertex.v()>=0&&vertex.v()<=1,"Cloth atlas UV");
                }
            }
        }
        var beforePause=cloth.geometry(org.badlion.titans.geometry.MeshBuffer.WHITE,false).faces().get(0).b().position();
        cloth.advance(new org.badlion.titans.geometry.ClothSimulation.Motion(8,8,8,720,false),0);
        var afterPause=cloth.geometry(org.badlion.titans.geometry.MeshBuffer.WHITE,false).faces().get(0).b().position();
        require(beforePause.subtract(afterPause).length()==0,"Paused studio cloth must not advance");
        for(String emote:org.badlion.titans.geometry.EmoteClips.IDS){
            require(CosmeticCatalog.contains("emote",emote),"Shared emote ID "+emote);
            require(org.badlion.titans.geometry.EmoteClips.sample(emote,0).isEmpty()&&org.badlion.titans.geometry.EmoteClips.sample(emote,6000).isEmpty(),"Bounded emote lifetime");
            for(int age=50;age<6000;age+=50)require(!org.badlion.titans.geometry.EmoteClips.sample(emote,age).isEmpty(),"Missing emote pose "+emote);
        }
        Selection style=original.withStyleNumber("petHeight",-20).withStyleNumber("petSize",150).withLeftShoulder(false).withPetAnimations(false);
        require(style.styleNumber("petHeight",0)==-20&&!style.leftShoulder()&&!style.petAnimations(),"Pet controls");
        Selection linked=style.withLinkedColor(0x123456);
        require(linked.wardrobeNumber("hatColor")==0x123456&&linked.styleNumber("petColor",0)==0x123456&&linked.styleNumber("petHeight",0)==-20,"Shared palette preserves other pet settings");
        int petFrames=0;Set<String> proceduralTextures=new HashSet<>();
        for(var pet:CosmeticCatalog.entries("companion"))for(boolean sleeping:new boolean[]{false,true})for(boolean running:new boolean[]{false,true}) {
            var buffer=org.badlion.titans.geometry.AppearanceGeometry.pet(pet.id(),.73,-1,sleeping,running,true);
            require(!buffer.faces().isEmpty(),"Missing pet geometry "+pet.id());petFrames++;
            for(var face:buffer.faces())proceduralTextures.add(face.texture());
        }
        int wingFrames=0;
        for(var wing:CosmeticCatalog.entries("wings"))for(double time:new double[]{0,.73,4.5}) {
            var buffer=org.badlion.titans.geometry.AppearanceGeometry.wings(wing.id(),time);
            require(!buffer.faces().isEmpty(),"Missing wing geometry "+wing.id());wingFrames++;
            for(var face:buffer.faces())proceduralTextures.add(face.texture());
        }
        for(String texture:proceduralTextures)try(var input=TitansAssetsTest.class.getResourceAsStream(CosmeticCatalog.resource(texture))){require(input!=null,"Missing procedural texture "+texture);}
        int capeFrames=0,shieldFrames=0;
        try(var capes=new org.badlion.titans.geometry.CapeFrames()){
            for(var cape:CosmeticCatalog.entries("cape")){
                require(org.badlion.titans.geometry.CapeFrames.supported(cape.id()),"Missing cape provider "+cape.id());
                for(double time:new double[]{.15,2.75}){
                    long deadline=System.nanoTime()+5_000_000_000L;org.badlion.titans.geometry.CapeFrames.Frame frame;
                    do{frame=capes.request(cape.id(),time,10,0xffffff);if(frame==null)Thread.sleep(2);}while(frame==null&&System.nanoTime()<deadline&&capes.broken().isEmpty());
                    require(frame!=null,"Cannot decode cape "+cape.id()+" "+capes.broken());
                    require(frame.image().getWidth()==1024&&frame.image().getHeight()==512,"Canonical cape atlas");capeFrames++;
                }
            }
            require(capes.cached()<=64&&capes.pending()<=16,"Cape cache budget");
            for(var shield:CosmeticCatalog.entries("shield")){
                require(org.badlion.titans.geometry.CapeFrames.supportedShield(shield.id()),"Missing shield provider "+shield.id());
                String model=org.badlion.titans.geometry.CapeFrames.shieldModel(shield.id());
                require(!org.badlion.titans.geometry.ShieldMesh.get(model).geometry("adin:textures/wardrobe/white.png").faces().isEmpty(),"Missing shield mesh "+model);
                long deadline=System.nanoTime()+5_000_000_000L;org.badlion.titans.geometry.CapeFrames.Frame frame;
                do{frame=capes.requestShield(shield.id(),.73,10,0x82c7ff);if(frame==null)Thread.sleep(2);}while(frame==null&&System.nanoTime()<deadline&&capes.broken().isEmpty());
                require(frame!=null,"Cannot decode shield "+shield.id()+" "+capes.broken());shieldFrames++;
                require(capes.cached()<=64&&capes.pending()<=16,"Shared frame cache budget");
            }
        }
        var compact=new java.awt.image.BufferedImage(22,23,java.awt.image.BufferedImage.TYPE_INT_ARGB);
        for(int x=0;x<22;x++)for(int y=0;y<23;y++)compact.setRGB(x,y,0xffff0000);
        var atlas=org.badlion.titans.geometry.CapeFrames.normalize(compact);
        require(atlas.getRGB(16,16)==0xffff0000&&atlas.getRGB(351,367)==0xffff0000&&atlas.getRGB(352,16)==0,"Compact atlas must be padded, not stretched across a face");
        try (var framesForWorld = new org.badlion.titans.geometry.CapeFrames()) {
            String capeId = "collection/imported_1250";
            long deadline = System.nanoTime() + 5_000_000_000L;
            org.badlion.titans.geometry.CapeFrames.Frame frame;
            do {
                frame = framesForWorld.request(capeId, 0, 10, 0xffffff, true);
                if (frame == null) Thread.sleep(2);
            } while (frame == null && System.nanoTime() < deadline);
            require(frame != null && frame.image().getWidth() == 512 && frame.image().getHeight() == 256,
                "World cape uploads must use the smaller atlas with the same UV proportions");
            require(framesForWorld.request(capeId, 0, 5, 0xffffff, true) == frame,
                "Changing animation rate must reuse a bundled frame that was already decoded");
        }
        Selection locked=Selection.empty().withId("cape","collection/titans_new_year");
        if(locked.id("cape")!=null&&CosmeticCatalog.seasonalTheme(locked.id("cape"))!=null)require(locked.withoutLocked(Set.of()).id("cape")==null,"Seasonal authority");
        System.out.println("Verified "+entries+" catalog entries, "+thumbnails+" visible thumbnails, "+frames.size()+" PNG frames, "+models.size()+" models, "+triangles+" triangles, "+itemStates+" item states, "+petFrames+" pet poses, "+wingFrames+" wing frames, "+capeFrames+" canonical cape frames, "+shieldFrames+" shield designs; selection authority/outfit/import round trip passed");
    }
    private static void require(boolean value,String message){if(!value)throw new AssertionError(message);}
}
