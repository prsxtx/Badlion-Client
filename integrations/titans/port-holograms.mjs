import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
const root=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'../..');
const source=path.resolve(root,'../adin-0.1/src/client/java/dev/koifih/client/cosmetic/HologramText.java');
let text=fs.readFileSync(source,'utf8');
text=text.replace('package dev.koifih.client.cosmetic;','package org.badlion.titans.cosmetics;')
 .replace(/import net\.minecraft\.[^;]+;\s*/g,'')
 .replace(/    public static boolean eligible\(ClientRank rank\)[^\n]+\n/,'');
const start=text.indexOf('    public static Component component('),end=text.indexOf('    private static int mix(',start);
if(start<0||end<start)throw Error('Reference markup renderer changed');
text=text.slice(0,start)+`    public record Glyph(String text,int color,boolean bold,boolean italic,boolean underline,boolean strike) {
        public String legacyText(){return (bold?"§l":"")+(italic?"§o":"")+(underline?"§n":"")+(strike?"§m":"")+text;}
        public Glyph color(int value){return new Glyph(text,value,bold,italic,underline,strike);}
    }
    private static final int[] LEGACY={0x000000,0x0000aa,0x00aa00,0x00aaaa,0xaa0000,0xaa00aa,0xffaa00,0xaaaaaa,0x555555,0x5555ff,0x55ff55,0x55ffff,0xff5555,0xff55ff,0xffff55,0xffffff};
    public static List<Glyph> glyphs(String raw){
        var parsed=parse(raw);var out=new ArrayList<Glyph>();Glyph style=new Glyph("",0xffffff,false,false,false,false),before=style;
        int[] colors=null;int position=0,length=0;
        for(int i=0;i<parsed.tokens().size();i++){
            var token=parsed.tokens().get(i);
            switch(token.kind()){
                case START -> {
                    before=style;String tag=token.value();colors=Arrays.stream(tag.substring(10,tag.length()-1).split(":"))
                        .mapToInt(c->Integer.parseInt(c.substring(1),16)).toArray();position=0;length=0;
                    for(int j=i+1;j<parsed.tokens().size()&&parsed.tokens().get(j).kind()!=Kind.END;j++)if(parsed.tokens().get(j).kind()==Kind.TEXT)length++;
                }
                case END -> {colors=null;style=before;}
                case HEX -> style=style.color(Integer.parseInt(token.value(),16));
                case FORMAT -> {
                    char code=token.value().charAt(0);int color="0123456789abcdef".indexOf(code);
                    if(code=='r'||color>=0)style=new Glyph("",color<0?0xffffff:LEGACY[color],false,false,false,false);
                    else style=new Glyph("",style.color(),style.bold()||code=='l',style.italic()||code=='o',style.underline()||code=='n',style.strike()||code=='m');
                }
                case TEXT -> {
                    int color=style.color();
                    if(colors!=null){double fraction=position++*(colors.length-1)/(double)Math.max(1,length-1);int stop=Math.min(colors.length-2,(int)fraction);color=mix(colors[stop],colors[stop+1],fraction-stop);}
                    out.add(new Glyph(token.value(),color,style.bold(),style.italic(),style.underline(),style.strike()));
                }
            }
        }
        return List.copyOf(out);
    }
    public static List<Glyph> effect(String raw,String effect,int primary,int secondary,double seconds){
        var original=glyphs(raw);if(hasInlineColors(raw)||effect==null||effect.equals("none"))return original;
        var out=new ArrayList<Glyph>();
        for(int i=0;i<original.size();i++){
            double fraction=i/(double)Math.max(1,original.size()-1),gradient=fraction+Math.sin(seconds)*Math.sin(fraction*Math.PI)*.18;
            double offset=effect.equals("pulse")?0:fraction;
            int color=effect.equals("gradient")?mix(primary,secondary,gradient):effect.equals("rainbow")?
                java.awt.Color.HSBtoRGB((float)((seconds*.1+offset)%1),.65f,1)&0xffffff:mix(primary,secondary,.5+.5*Math.sin(seconds*2+offset*6.28));
            out.add(original.get(i).color(color));
        }
        return List.copyOf(out);
    }
`+text.slice(end);
fs.writeFileSync(path.join(root,'oneclient-unified/runtime/src/main/java/org/badlion/titans/cosmetics/HologramText.java'),
 '// Adapted from Titans, CC0-1.0; original restricted markup and gradient rules.\n'+text);
