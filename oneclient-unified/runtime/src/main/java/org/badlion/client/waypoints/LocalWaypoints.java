package org.badlion.client.waypoints;

import com.google.gson.*;
import java.util.*;

/** Local account/server/dimension namespace. No coordinates are sent to a service. */
public final class LocalWaypoints {
    public record Point(String id, String scope, String dimension, String label, int x, int y, int z, boolean visible) {}
    private final LinkedHashMap<String, Point> points;
    private LocalWaypoints(LinkedHashMap<String, Point> values) { points = values; }
    public static LocalWaypoints empty() { return new LocalWaypoints(new LinkedHashMap<>()); }
    public static boolean validScope(String scope) { return scope != null && scope.matches("[a-f0-9-]{36}:[a-f0-9]{64}"); }
    private static Point checked(Point value) {
        if (!value.id.matches("[a-f0-9-]{36}") || !validScope(value.scope) || !value.dimension.matches("[a-z0-9_.-]+:[a-z0-9_./-]{1,128}")
            || value.label.isBlank() || value.label.length() > 32 || value.label.codePoints().anyMatch(c -> Character.isISOControl(c) || c == 167)
            || Math.abs((long)value.x) > 30_000_000L || Math.abs((long)value.z) > 30_000_000L || value.y < -2048 || value.y > 2048)
            throw new IllegalArgumentException("Invalid waypoint name, scope or coordinates");
        UUID.fromString(value.id); UUID.fromString(value.scope.substring(0,36));
        return value;
    }
    public static LocalWaypoints parse(String text) {
        if (text == null || text.isBlank() || text.equals("{}")) return empty();
        if (text.length() > 512_000) throw new IllegalArgumentException("Waypoint file exceeds its limit");
        JsonObject root = new JsonParser().parse(text).getAsJsonObject();
        if (root.get("format").getAsInt() != 1) throw new IllegalArgumentException("Unknown waypoint format");
        JsonArray values = root.getAsJsonArray("points");
        if (values.size() > 512) throw new IllegalArgumentException("Waypoint limit reached");
        var result = new LinkedHashMap<String,Point>(); var scopes = new HashMap<String,Integer>();
        for (JsonElement element : values) {
            JsonObject v=element.getAsJsonObject();
            Point point=checked(new Point(v.get("id").getAsString(),v.get("scope").getAsString(),v.get("dimension").getAsString(),v.get("label").getAsString(),
                v.get("x").getAsBigDecimal().intValueExact(),v.get("y").getAsBigDecimal().intValueExact(),v.get("z").getAsBigDecimal().intValueExact(),bool(v.get("visible"))));
            if (result.putIfAbsent(point.id,point)!=null || scopes.merge(point.scope,1,Integer::sum)>32) throw new IllegalArgumentException("Duplicate waypoint or server limit reached");
        }
        return new LocalWaypoints(result);
    }
    private static boolean bool(JsonElement value) {
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) throw new IllegalArgumentException("Invalid waypoint visibility");
        return value.getAsBoolean();
    }
    public List<Point> points(String scope) { return points.values().stream().filter(p -> p.scope.equals(scope)).toList(); }
    public LocalWaypoints add(String scope,String dimension,String label,int x,int y,int z) {
        if (points.size()>=512 || points(scope).size()>=32) throw new IllegalArgumentException("Waypoint limit: 32 per server, 512 total");
        var values=new LinkedHashMap<>(points);Point point=checked(new Point(UUID.randomUUID().toString(),scope,dimension,label.strip(),x,y,z,true));values.put(point.id,point);return new LocalWaypoints(values);
    }
    public LocalWaypoints remove(String scope,String id) {
        var values=new LinkedHashMap<>(points);Point point=values.get(id);
        if (point!=null && point.scope.equals(scope)) values.remove(id);return new LocalWaypoints(values);
    }
    public LocalWaypoints visible(String scope,String id,boolean visible) {
        var values=new LinkedHashMap<>(points);Point point=values.get(id);
        if (point!=null && point.scope.equals(scope)) values.put(id,new Point(point.id,point.scope,point.dimension,point.label,point.x,point.y,point.z,visible));return new LocalWaypoints(values);
    }
    public String serialize() {
        JsonArray values=new JsonArray();
        for(Point p:points.values()) {JsonObject v=new JsonObject();v.addProperty("id",p.id);v.addProperty("scope",p.scope);v.addProperty("dimension",p.dimension);v.addProperty("label",p.label);v.addProperty("x",p.x);v.addProperty("y",p.y);v.addProperty("z",p.z);v.addProperty("visible",p.visible);values.add(v);}
        JsonObject root=new JsonObject();root.addProperty("format",1);root.add("points",values);return root.toString();
    }
}
