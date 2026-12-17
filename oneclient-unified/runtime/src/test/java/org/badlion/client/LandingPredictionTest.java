package org.badlion.client;

import org.badlion.titans.geometry.Vec3;

public final class LandingPredictionTest {
    public static void main(String[] args) {
        LandingPrediction.Trace floor = (from, to) -> {
            if (from.y < 1 || to.y > 1) return null;
            double t = (from.y - 1) / (from.y - to.y);
            return new LandingPrediction.Collision(from.add(to.subtract(from).scale(t)), true);
        };
        var falling = LandingPrediction.predict(new Vec3(0, 6, 0), new Vec3(.1, -.2, 0), 40, floor);
        if (falling.landing() == null || Math.abs(falling.landing().y - 1) > 1e-8)
            throw new AssertionError("Prediction missed the floor");
        if (falling.path().size() > 41 || falling.landing().x <= 0)
            throw new AssertionError("Bounded prediction must include horizontal motion");
        var blocked = LandingPrediction.predict(new Vec3(0, 6, 0), new Vec3(.1, -.2, 0), 40,
            (from, to) -> new LandingPrediction.Collision(to, false));
        if (blocked.landing() != null) throw new AssertionError("A wall is not a landing surface");
        var empty = LandingPrediction.predict(new Vec3(0, 6, 0), new Vec3(0, -.2, 0), Integer.MAX_VALUE,
            (from, to) -> null);
        if (empty.path().size() != 41 || empty.landing() != null)
            throw new AssertionError("Empty space must stop at the prediction budget");
        var edge = LandingPrediction.predict(new Vec3(.2, 2, .2), new Vec3(0, -.5, 0), 20,
            (from, to) -> from.x < 0 && from.z < 0 ? floor.cast(from, to) : null);
        if (edge.landing() == null) throw new AssertionError("Footprint corners must detect narrow ledges");
        expectApproach(12, LandingPrediction.Approach.JUMP);
        expectApproach(13, LandingPrediction.Approach.WALK);
        expectApproach(14, LandingPrediction.Approach.BOTH);
        expectApproach(20, LandingPrediction.Approach.NEITHER);
        System.out.println("Landing floor, walls, ledges, work budget and all four cobweb approach results verified");
    }

    private static void expectApproach(int drop, LandingPrediction.Approach expected) {
        double height = drop + 1;
        Vec3 start = new Vec3(.5, height, .5);
        Vec3 target = new Vec3(2.5, 1, .5);
        LandingPrediction.Trace trace = (from, to) -> {
            var ledge = surface(from, to, height, 0, 1);
            return ledge != null ? ledge : surface(from, to, 1, -100, 100);
        };
        var result = LandingPrediction.cobweb(start, target, .215, false, .42, 1.62, 4.5, trace);
        if (result.approach() != expected) {
            throw new AssertionError("Expected " + expected + " at " + drop + " blocks, got " + result.approach());
        }
        var outOfReach = LandingPrediction.cobweb(start, target, .215, false, .42, 1.62, .25, trace);
        if (outOfReach.approach() != LandingPrediction.Approach.NEITHER) {
            throw new AssertionError("An unreachable placement must never be marked as possible");
        }
    }

    private static LandingPrediction.Collision surface(Vec3 from, Vec3 to, double y, double left, double right) {
        if (from.y < y || to.y > y || from.y == to.y) return null;
        Vec3 hit = from.add(to.subtract(from).scale((from.y - y) / (from.y - to.y)));
        return hit.x >= left && hit.x < right ? new LandingPrediction.Collision(hit, true) : null;
    }
}
