import fs from 'node:fs';
import path from 'node:path';
const source=process.argv[2]??'C:/Users/TX/Desktop/adin-0.1/src/client/java/dev/koifih/client/render/cosmetic/EmotePoses.java';
const original=fs.readFileSync(source,'utf8');
const cases=[...original.matchAll(/case "([^"]+)"->\{([^}]+)\}/g)];
if(cases.length!==21)throw Error('Review changed reference emote clips before porting: '+cases.length);
const body=cases.map(([,id,code])=>{
 const channels=[...code.matchAll(/m\.(\w+)\.(xRot|yRot|zRot)\s*([+-]?=)/g)];
 const marks=channels.map(([,bone,axis,operator])=>`m.mark("${bone}","${axis}",${operator!=='='});`).join('');
 return `            case "${id}" -> {${marks}${code}}`;
}).join('\n');
const output=`package org.badlion.titans.geometry;
// Adapted from Titans EmotePoses (CC0). Only the original visual clips are ported.
import java.util.*;

public final class EmoteClips {
    public static final List<String> IDS=List.of("wave","dance","cheer","bow","clap","stretch","heart_hands","dab","air_guitar","robot","tai_chi","victory","shrug","shiver","conductor","star_pose","duo_left","duo_right");
    public record Rotation(String bone,String axis,float value,boolean relative){}
    private static final class Part {float xRot,yRot,zRot;float value(String axis){return switch(axis){case "xRot"->xRot;case "yRot"->yRot;default->zRot;};}}
    private static final class Pose {
        final Part head=new Part(),body=new Part(),rightArm=new Part(),leftArm=new Part(),rightLeg=new Part(),leftLeg=new Part();
        final Map<String,Boolean> channels=new LinkedHashMap<>();
        void mark(String bone,String axis,boolean relative){channels.put(bone+"/"+axis,relative);}
        Part part(String bone){return switch(bone){case "head"->head;case "body"->body;case "rightArm"->rightArm;case "leftArm"->leftArm;case "rightLeg"->rightLeg;case "leftLeg"->leftLeg;default->throw new IllegalArgumentException("Emote bone");};}
    }
    private EmoteClips(){}
    public static List<Rotation> sample(String id,int ageMillis){
        if(id==null||ageMillis<0||ageMillis>=6000)return List.of();
        Pose m=new Pose();float t=ageMillis/1000f;
        float blend=Math.min(1,Math.min(t/.3f,(6-t)/.4f));if(blend<=0)return List.of();
        float wave=(float)Math.sin(t*9),slow=(float)Math.sin(t*4);
        switch(id){
${body}
        }
        List<Rotation> out=new ArrayList<>();for(var channel:m.channels.entrySet()){String[] names=channel.getKey().split("/");float value=m.part(names[0]).value(names[1]);if(!Float.isFinite(value)||Math.abs(value)>4)throw new IllegalStateException("Emote rotation budget");out.add(new Rotation(names[0],names[1],value,channel.getValue()));}return List.copyOf(out);
    }
}
`;
fs.writeFileSync(path.resolve(import.meta.dirname,'../../oneclient-unified/runtime/src/main/java/org/badlion/titans/geometry/EmoteClips.java'),output);
