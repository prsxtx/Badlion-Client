package org.badlion.client.waypoints;
import java.util.*;

public final class LocalWaypointsTest {
    private static void check(boolean value){if(!value)throw new AssertionError();}
    private static void rejected(Runnable action){try{action.run();}catch(IllegalArgumentException error){return;}throw new AssertionError("Invalid waypoint accepted");}
    public static void main(String[] args){
        String scope=UUID.randomUUID()+":"+"a".repeat(64),other=UUID.randomUUID()+":"+"a".repeat(64);
        var original=LocalWaypoints.empty();var saved=original.add(scope,"minecraft:overworld","Home",-100,64,200).add(other,"minecraft:the_nether","Other account",10,70,-20);
        check(original.points(scope).isEmpty());var copy=LocalWaypoints.parse(saved.serialize());
        check(copy.points(scope).size()==1&&copy.points(other).size()==1);var point=copy.points(scope).get(0);
        check(copy.remove(other,point.id()).points(scope).size()==1);
        check(copy.visible(other,point.id(),false).points(scope).get(0).visible());
        check(!copy.visible(scope,point.id(),false).points(scope).get(0).visible());
        check(copy.remove(scope,point.id()).points(other).size()==1);
        rejected(()->copy.add(scope,"minecraft:overworld","Bad\nname",0,64,0));
        rejected(()->copy.add(scope,"minecraft:overworld","Bad§cname",0,64,0));
        rejected(()->copy.add(scope,"minecraft:overworld","Outside",Integer.MIN_VALUE,64,0));
        rejected(()->copy.add("../account","minecraft:overworld","Scope",0,64,0));
        var full=LocalWaypoints.empty();for(int i=0;i<32;i++)full=full.add(scope,"minecraft:overworld","Point "+i,i,64,i);
        var maximum=full;rejected(()->maximum.add(scope,"minecraft:overworld","Overflow",0,64,0));
        rejected(()->LocalWaypoints.parse(copy.serialize().replace("\"visible\":true","\"visible\":\"true\"")));
        check(LocalWaypoints.parse(copy.serialize()).serialize().equals(copy.serialize()));
        System.out.println("LOCAL_WAYPOINTS_PASS isolation, limits, serialization, invalid data");
    }
}
