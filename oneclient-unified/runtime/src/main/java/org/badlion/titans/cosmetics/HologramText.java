// Adapted from Titans, CC0-1.0; original restricted markup and gradient rules.
package org.badlion.titans.cosmetics;

import java.util.*;

/** Restricted nameplate markup, shared with the service validator. No arbitrary MiniMessage tags. */
public final class HologramText {
    public static final int MAX_RAW_LENGTH=1024;
    private static final String CODES="0123456789abcdefrlomn";
    private enum Kind { TEXT, FORMAT, HEX, START, END }
    private record Token(Kind kind,String value){}
    private record Parsed(String normalized,List<Token> tokens){}
    private HologramText(){}
    private static IllegalArgumentException invalid(String message){return new IllegalArgumentException(message);}
    private static Parsed parse(String raw){
        if(raw==null)return new Parsed(null,List.of());
        if(raw.length()>MAX_RAW_LENGTH)throw invalid("Maximum 1024 characters including formatting");
        raw=java.text.Normalizer.normalize(raw,java.text.Normalizer.Form.NFC).strip();
        var tokens=new ArrayList<Token>();var normalized=new StringBuilder();var visible=new StringBuilder();boolean gradient=false;
        for(int i=0;i<raw.length();){
            if(raw.regionMatches(true,i,"<gradient",0,9)){
                int end=raw.indexOf('>',i);if(end<0)throw invalid("Unclosed gradient tag");
                String tag=raw.substring(i,end+1).toLowerCase(Locale.ROOT);
                if(gradient||!tag.matches("<gradient:(#[0-9a-f]{6}:){1,7}#[0-9a-f]{6}>"))throw invalid("Use 2 to 8 #RRGGBB gradient colors; no nesting");
                tokens.add(new Token(Kind.START,tag));normalized.append(tag);gradient=true;i=end+1;continue;
            }
            if(raw.regionMatches(true,i,"</gradient",0,10)){
                if(!gradient||!raw.regionMatches(true,i,"</gradient>",0,11))throw invalid("Unmatched gradient closing tag");
                tokens.add(new Token(Kind.END,"</gradient>"));normalized.append("</gradient>");gradient=false;i+=11;continue;
            }
            int cp=raw.codePointAt(i);i+=Character.charCount(cp);
            if((cp=='&'||cp=='§')&&i<raw.length()){
                char code=Character.toLowerCase(raw.charAt(i));
                if(code=='#'){
                    if(i+7>raw.length()||!raw.substring(i+1,i+7).matches("[0-9a-fA-F]{6}"))throw invalid("Use &#RRGGBB for HEX colors");
                    String hex=raw.substring(i+1,i+7).toLowerCase(Locale.ROOT);tokens.add(new Token(Kind.HEX,hex));normalized.append("&#").append(hex);i+=7;continue;
                }
                if(CODES.indexOf(code)>=0){tokens.add(new Token(Kind.FORMAT,String.valueOf(code)));normalized.append('&').append(code);i++;continue;}
                if(cp=='§'||code=='k')throw invalid("Unsupported formatting code");
            }
            int type=Character.getType(cp);if(Character.isISOControl(cp)||type==Character.FORMAT||type==Character.PRIVATE_USE||type==Character.SURROGATE||type==Character.LINE_SEPARATOR||type==Character.PARAGRAPH_SEPARATOR)throw invalid("Invalid hologram character");
            String text=new String(Character.toChars(cp));tokens.add(new Token(Kind.TEXT,text));visible.append(text);normalized.append(text);
        }
        if(gradient)throw invalid("Unclosed gradient tag");
        if(visible.toString().isBlank())return new Parsed(null,List.of());
        if(visible.codePointCount(0,visible.length())>32)throw invalid("Maximum 32 visible characters");
        return new Parsed(normalized.toString(),List.copyOf(tokens));
    }
    public static String clean(String raw){return parse(raw).normalized();}
    public static boolean hasInlineColors(String raw){return parse(raw).tokens().stream().anyMatch(t->t.kind()==Kind.HEX||t.kind()==Kind.START);}
    public record Glyph(String text,int color,boolean bold,boolean italic,boolean underline,boolean strike) {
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
    private static int mix(int a,int b,double t){int result=0;for(int shift:new int[]{16,8,0})result|=(int)Math.round((a>>shift&255)*(1-t)+(b>>shift&255)*t)<<shift;return result;}
}
