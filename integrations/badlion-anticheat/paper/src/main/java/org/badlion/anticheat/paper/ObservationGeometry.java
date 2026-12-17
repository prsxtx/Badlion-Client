package org.badlion.anticheat.paper;

/** Geometry for snapshots from a Paper event. No protocol or client input is inferred here. */
final class ObservationGeometry {
    private ObservationGeometry() {}

    record Point(double x, double y, double z) {
        boolean finite() {
            return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z);
        }

    }

    record Box(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        double distance(Point point) {
            double dx = Math.max(minX - point.x, Math.max(0, point.x - maxX));
            double dy = Math.max(minY - point.y, Math.max(0, point.y - maxY));
            double dz = Math.max(minZ - point.z, Math.max(0, point.z - maxZ));
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }

        /** Returns the angular distance outside a sphere enclosing the expanded target box. */
        double angularMiss(Point eye, Point direction, double padding) {
            if (!eye.finite() || !direction.finite() || padding < 0 || !Double.isFinite(padding)) return Double.NaN;
            double x = (minX + maxX) * .5 - eye.x;
            double y = (minY + maxY) * .5 - eye.y;
            double z = (minZ + maxZ) * .5 - eye.z;
            double halfX = (maxX - minX) * .5 + padding;
            double halfY = (maxY - minY) * .5 + padding;
            double halfZ = (maxZ - minZ) * .5 + padding;
            double radius = Math.sqrt(halfX * halfX + halfY * halfY + halfZ * halfZ);
            double distance = Math.sqrt(x * x + y * y + z * z);
            double length = Math.sqrt(direction.x * direction.x + direction.y * direction.y + direction.z * direction.z);
            if (!Double.isFinite(distance) || !Double.isFinite(length) || length < 1e-6) return Double.NaN;
            if (distance <= radius) return 0;
            double dot = (x * direction.x + y * direction.y + z * direction.z) / (distance * length);
            return Math.max(0, Math.toDegrees(Math.acos(Math.clamp(dot, -1.0, 1.0)) - Math.asin(radius / distance)));
        }
    }
}
