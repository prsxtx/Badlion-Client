package org.badlion.titans.geometry;

import org.badlion.titans.cosmetics.PremiumLook;
import java.util.*;

/** Adin world effects sampled from locally rendered players. Positions stay in this renderer. */
public final class PremiumWorldEffects {
    public record Player(UUID owner,Vec3 point,boolean grounded,PremiumLook appearance) {}
    private record Mark(UUID owner,Vec3 point,String kind,int color,long at) {}
    private final ArrayDeque<Mark> marks=new ArrayDeque<>();
    private final Map<UUID,Vec3> last=new HashMap<>();
    private final Map<UUID,Long> appeared=new HashMap<>();
    public void reset(){marks.clear();last.clear();appeared.clear();}
    public void tick(List<Player> players,long now) {
        while(!marks.isEmpty()&&now-marks.getFirst().at()>5_000_000_000L)marks.removeFirst();
        var active=new HashSet<UUID>();
        for(var player:players) {
            var id=player.owner();var p=player.appearance();active.add(id);appeared.putIfAbsent(id,now);
            var old=last.putIfAbsent(id,player.point());if(old==null)continue;
            if(old.subtract(player.point()).length()>.3) {
                last.put(id,player.point());
                if(!p.trail().equals("none"))marks.addLast(new Mark(id,player.point().add(0,.65,0),"trail_"+p.trail(),p.primary(),now));
                if(!p.footprints().equals("none")&&player.grounded())marks.addLast(new Mark(id,player.point().add(0,.015,0),"foot_"+p.footprints(),p.secondary(),now));
            }
        }
        last.keySet().retainAll(active);appeared.keySet().retainAll(active);
        while(marks.size()>768)marks.removeFirst();
    }
    public void render(WorldBuffer b,List<Player> players,long now) {
        double t=now/1e9;var visible=new HashSet<UUID>();for(var p:players)visible.add(p.owner());
        for(var m:marks) {
            if(!visible.contains(m.owner()))continue;
            double age=(now-m.at())/1e9;if(age>=5)continue;
            int color=((int)(Math.max(0,1-age/5)*180)<<24)|m.color();var pos=m.point();
            if(m.kind().startsWith("foot_")) {
                double r=m.kind().equals("foot_paws")?.035:.07;
                for(int side:new int[]{-1,1}) {
                    var c=pos.add(side*.09,0,0);square(b,c,r,color);
                    if(m.kind().equals("foot_paws"))for(int i=0;i<3;i++)square(b,c.add((i-1)*.035,0,.06),.015,color);
                }
            } else {
                var c=pos.add(Math.sin(t*2+pos.x)*.08,age*.11,Math.cos(t*2+pos.z)*.08);
                spark(b,c,m.kind().equals("trail_blossoms")?.05:.025,color,m.kind().equals("trail_stars"));
            }
        }
        for(var player:players) {
            var p=player.appearance();var center=player.point().add(0,.04,0);int color=0xC0000000|p.primary();
            if(!p.aura().equals("none")) {
                circle(b,center,p.aura().equals("halo")?.6:.42,color,p.aura().equals("runes")?12:32,t*.4);
                if(p.aura().equals("orbit"))for(int i=0;i<3;i++) {
                    double a=t*1.5+i*Math.PI*2/3;
                    spark(b,center.add(Math.cos(a)*.7,.7+Math.sin(a*2)*.3,Math.sin(a)*.7),.04,0xE0000000|p.secondary(),true);
                }
            }
            double age=(now-appeared.getOrDefault(player.owner(),now))/1e9;
            if(!p.welcome().equals("none")&&age<1.5) {
                double r=age*.9;circle(b,center,r,((int)((1-age/1.5)*220)<<24)|p.secondary(),32,0);
                if(!p.welcome().equals("ripple"))for(int i=0;i<8;i++) {
                    double a=i*Math.PI/4;spark(b,center.add(Math.cos(a)*r,age*.4,Math.sin(a)*r),.04,color,true);
                }
            }
        }
    }
    private static void square(WorldBuffer b,Vec3 p,double r,int c){b.cosmeticQuad(p.add(-r,0,-r),p.add(-r,0,r),p.add(r,0,r),p.add(r,0,-r),c);}
    private static void spark(WorldBuffer b,Vec3 p,double r,int c,boolean star){b.cosmeticLine(p.add(-r,0,0),p.add(r,0,0),c,1.5f);b.cosmeticLine(p.add(0,-r,0),p.add(0,r,0),c,1.5f);if(star){b.cosmeticLine(p.add(0,0,-r),p.add(0,0,r),c,1.5f);b.cosmeticLine(p.add(-r*.7,-r*.7,0),p.add(r*.7,r*.7,0),c,1);}}
    private static void circle(WorldBuffer b,Vec3 c,double r,int color,int segments,double rotation){for(int i=0;i<segments;i++){double a=i*Math.PI*2/segments+rotation,d=(i+.8)*Math.PI*2/segments+rotation;b.cosmeticLine(c.add(Math.cos(a)*r,0,Math.sin(a)*r),c.add(Math.cos(d)*r,0,Math.sin(d)*r),color,1.4f);}}
}
