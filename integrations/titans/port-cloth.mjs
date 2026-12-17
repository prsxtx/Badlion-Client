import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
const root=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'../..');
const source=path.resolve(root,'../adin-0.1/src/client/java/dev/koifih/client/render/cape/ClothSimulation.java');
let text=fs.readFileSync(source,'utf8').replace('package dev.koifih.client.render.cape;','package org.badlion.titans.geometry;')
 .replace('import net.minecraft.util.Mth;','')
 .replaceAll('Math.clamp(', 'Numbers.clamp(').replaceAll('Mth.sin(', '(float)Math.sin(').replaceAll('Mth.cos(', '(float)Math.cos(');
text=text.replace('public record Motion(float forward, float lateral, float vertical, float spin, boolean crouching) {}',
 `public record Motion(float forward,float lateral,float vertical,float spin,boolean crouching){
        public Motion { if(!Float.isFinite(forward)||!Float.isFinite(lateral)||!Float.isFinite(vertical)||!Float.isFinite(spin))throw new IllegalArgumentException("Nonfinite cloth motion"); }
    }`);
text=text.replace('public void advance(Motion motion, float frameSeconds) {','public void advance(Motion motion, float frameSeconds) {\n        java.util.Objects.requireNonNull(motion);if(!Float.isFinite(frameSeconds))throw new IllegalArgumentException("Nonfinite cloth time");');
const closing=text.lastIndexOf('}');
text=text.slice(0,closing)+`    /** Original 8×12 cloth grid and atlas face; back faces keep it visible from either side. */
    public MeshBuffer geometry(String texture,boolean crouching){
        MeshBuffer buffer=new MeshBuffer();
        for(int row=0;row+1<ROWS;row++)for(int column=0;column+1<COLS;column++){
            int a=index(row,column),b=index(row+1,column),c=index(row+1,column+1),d=index(row,column+1);
            float u0=CapeLayout.FACE_U1-column/(float)(COLS-1)*CapeLayout.FACE_U_SIZE;
            float u1=CapeLayout.FACE_U1-(column+1)/(float)(COLS-1)*CapeLayout.FACE_U_SIZE;
            float v0=CapeLayout.FACE_V0+row/(float)(ROWS-1)*CapeLayout.FACE_V_SIZE;
            float v1=CapeLayout.FACE_V0+(row+1)/(float)(ROWS-1)*CapeLayout.FACE_V_SIZE;
            MeshBuffer.Vertex av=vertex(a,u0,v0,crouching),bv=vertex(b,u0,v1,crouching),cv=vertex(c,u1,v1,crouching),dv=vertex(d,u1,v0,crouching);
            buffer.face(texture,av,bv,cv,dv,-1);buffer.face(texture,dv,cv,bv,av,-1);
        }
        return buffer;
    }
    private MeshBuffer.Vertex vertex(int index,float u,float v,boolean crouching){
        return new MeshBuffer.Vertex(new Vec3(posX[index],posY[index],Math.max(posZ[index],minimumBackZ(posY[index],crouching))),u,v);
    }
`+text.slice(closing);
fs.writeFileSync(path.join(root,'oneclient-unified/runtime/src/main/java/org/badlion/titans/geometry/ClothSimulation.java'),
 '// Adapted from Titans (CC0-1.0). Original fixed-step constraints, drag, gravity and collision.\n'+text);
