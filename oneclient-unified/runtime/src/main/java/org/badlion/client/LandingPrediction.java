package org.badlion.client;

import org.badlion.titans.geometry.Vec3;
import java.util.ArrayList;
import java.util.List;

/** Bounded visual prediction using the collision ray supplied by each Minecraft adapter. */
public final class LandingPrediction {
    public record Collision(Vec3 point, boolean top) {}
    public record Result(List<Vec3> path, Vec3 landing) {}
    @FunctionalInterface public interface Trace { Collision cast(Vec3 from, Vec3 to); }
    public enum Approach { WALK, JUMP, BOTH, NEITHER }
    public record CobwebResult(boolean walk, boolean jump) {
        public Approach approach() {
            if (walk) return jump ? Approach.BOTH : Approach.WALK;
            return jump ? Approach.JUMP : Approach.NEITHER;
        }
    }
    private static final double HALF_WIDTH = .29;
    private static final double EPSILON = .001;
    private static final int MAX_APPROACH_TICKS = 100;
    private static final double[] SIDES = {-HALF_WIDTH, 0, HALF_WIDTH};
    private LandingPrediction() {}

    /** Estimates whether each route enters the web on a tick before touching the ground. */
    public static CobwebResult cobweb(Vec3 start, Vec3 target, double groundSpeed, boolean sprinting,
                                       double jumpVelocity, double eyeHeight, double reach, Trace trace) {
        Vec3 toward = new Vec3(target.x - start.x, 0, target.z - start.z).normalize();
        if (target.y >= start.y - EPSILON || toward == Vec3.ZERO) return new CobwebResult(false, false);
        return new CobwebResult(
            reachesWeb(start, target, toward, groundSpeed, sprinting, 0, eyeHeight, reach, trace),
            reachesWeb(start, target, toward, groundSpeed, sprinting, jumpVelocity, eyeHeight, reach, trace));
    }

    private static boolean reachesWeb(Vec3 start, Vec3 target, Vec3 toward, double groundSpeed, boolean sprinting,
                                      double jump, double eyeHeight, double reach, Trace trace) {
        Vec3 feet = start;
        double horizontal = jump > 0 && sprinting ? groundSpeed + .2 : groundSpeed;
        double vertical = jump;
        boolean onGround = jump == 0;
        boolean canPlace = false;
        Vec3 surface = target.add(0, -EPSILON, 0);
        for (int tick = 0; tick < MAX_APPROACH_TICKS; tick++) {
            Vec3 eye = feet.add(0, eyeHeight, 0);
            if (!canPlace && eye.subtract(surface).length() <= reach) {
                Collision hit = trace.cast(eye, surface);
                canPlace = hit != null && hit.top() && hit.point().subtract(target).length() < .02;
            }
            double remaining = (target.x - feet.x) * toward.x + (target.z - feet.z) * toward.z;
            double step = Math.min(horizontal, Math.max(0, remaining));
            Vec3 next = feet.add(toward.x * step, vertical, toward.z * step);
            if (step > 0) {
                Vec3 nextHorizontal = new Vec3(next.x, feet.y, next.z);
                for (double side : SIDES) {
                    Vec3 offset = new Vec3(toward.x * HALF_WIDTH - toward.z * side, .1,
                        toward.z * HALF_WIDTH + toward.x * side);
                    if (trace.cast(feet.add(offset), nextHorizontal.add(offset)) != null ||
                        trace.cast(feet.add(offset.x, eyeHeight, offset.z), nextHorizontal.add(offset.x, eyeHeight, offset.z)) != null) return false;
                }
            }
            double nextY = next.y;
            if (onGround || vertical < 0) {
                Collision support = footprint(next, feet.y + EPSILON, nextY - (onGround ? .04 : 0), trace);
                if (support != null) {
                    if (!onGround || remaining <= EPSILON) return false;
                    nextY = support.point().y;
                } else onGround = false;
            } else if (vertical > 0) {
                Vec3 head = feet.add(0, eyeHeight + .15, 0);
                if (trace.cast(head, head.add(0, vertical, 0)) != null) return false;
            }
            feet = new Vec3(next.x, nextY, next.z);
            if (vertical < 0 && canPlace && feet.y > target.y + EPSILON && feet.y < target.y + 1 - EPSILON &&
                Math.abs(feet.x - target.x) < .5 + HALF_WIDTH && Math.abs(feet.z - target.z) < .5 + HALF_WIDTH) return true;
            if (feet.y <= target.y + EPSILON) return false;
            vertical = onGround ? 0 : (vertical - .08) * .98;
            horizontal = onGround ? groundSpeed : horizontal * .91 + (sprinting ? .026 : .02);
        }
        return false;
    }

    private static Collision footprint(Vec3 feet, double fromY, double toY, Trace trace) {
        Collision highest = null;
        for (int corner = 0; corner < 5; corner++) {
            double x = feet.x + cornerX(corner);
            double z = feet.z + cornerZ(corner);
            Collision hit = trace.cast(new Vec3(x, fromY, z), new Vec3(x, toY, z));
            if (hit != null && hit.top() && (highest == null || hit.point().y > highest.point().y)) highest = hit;
        }
        return highest;
    }

    private static double cornerX(int corner) { return corner == 0 ? 0 : corner <= 2 ? -HALF_WIDTH : HALF_WIDTH; }
    private static double cornerZ(int corner) { return corner == 0 ? 0 : corner % 2 == 0 ? -HALF_WIDTH : HALF_WIDTH; }

    public static Result predict(Vec3 position, Vec3 velocity, int ticks, Trace trace) {
        var path = new ArrayList<Vec3>();
        path.add(position);
        Vec3 current = position;
        for (int i = 0; i < Math.max(1, Math.min(ticks, 40)); i++) {
            Vec3 next = current.add(velocity);
            Collision nearest = null;
            double nearestDistance = Double.POSITIVE_INFINITY;
            for (int corner = 0; corner < 5; corner++) {
                Vec3 offset = new Vec3(cornerX(corner), EPSILON, cornerZ(corner));
                Collision hit = trace.cast(current.add(offset), next.add(offset));
                if (hit == null) continue;
                double distance = hit.point().subtract(current.add(offset)).length();
                if (distance < nearestDistance) { nearest = hit; nearestDistance = distance; }
            }
            if (nearest != null) {
                path.add(nearest.point());
                return new Result(List.copyOf(path), nearest.top() ? nearest.point() : null);
            }
            path.add(next);
            current = next;
            velocity = new Vec3(velocity.x * .91, (velocity.y - .08) * .98, velocity.z * .91);
        }
        return new Result(List.copyOf(path), null);
    }
}
