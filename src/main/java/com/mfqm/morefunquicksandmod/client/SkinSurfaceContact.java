package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.client.CoatingVoxels.Quad;
import com.mfqm.morefunquicksandmod.client.CoatingVoxels.Vec;
import java.util.Arrays;
import java.util.List;

/** Surface queries in a single coordinate system, never random points inside a volume. */
public final class SkinSurfaceContact {
    private static final int Y_BUCKETS = 16;

    public record Hit(Vec point, Vec normal) {}

    /** Precomputed spatial index over a leg/part mesh; eliminates per-strand vector churn and O(M) scans. */
    public static final class Index {
        private final int count;
        private final double[] ax, ay, az;
        private final double[] nx, ny, nz;
        private final double[] minX, minY, minZ, maxX, maxY, maxZ;
        private final double[] u1x, u1y, u1z, v1x, v1y, v1z, uu1, uv1, vv1, invDen1;
        private final double[] u2x, u2y, u2z, v2x, v2y, v2z, uu2, uv2, vv2, invDen2;
        private final double globalMinX, globalMinY, globalMinZ, globalMaxX, globalMaxY, globalMaxZ;
        private final double invBucketHeight;
        private final int[][] yBuckets;

        private Index(List<Quad> surfaces) {
            int n = surfaces == null ? 0 : surfaces.size();
            this.count = n;
            this.ax = new double[n]; this.ay = new double[n]; this.az = new double[n];
            this.nx = new double[n]; this.ny = new double[n]; this.nz = new double[n];
            this.minX = new double[n]; this.minY = new double[n]; this.minZ = new double[n];
            this.maxX = new double[n]; this.maxY = new double[n]; this.maxZ = new double[n];
            this.u1x = new double[n]; this.u1y = new double[n]; this.u1z = new double[n];
            this.v1x = new double[n]; this.v1y = new double[n]; this.v1z = new double[n];
            this.uu1 = new double[n]; this.uv1 = new double[n]; this.vv1 = new double[n]; this.invDen1 = new double[n];
            this.u2x = new double[n]; this.u2y = new double[n]; this.u2z = new double[n];
            this.v2x = new double[n]; this.v2y = new double[n]; this.v2z = new double[n];
            this.uu2 = new double[n]; this.uv2 = new double[n]; this.vv2 = new double[n]; this.invDen2 = new double[n];

            double gMinX = Double.POSITIVE_INFINITY, gMinY = Double.POSITIVE_INFINITY, gMinZ = Double.POSITIVE_INFINITY;
            double gMaxX = Double.NEGATIVE_INFINITY, gMaxY = Double.NEGATIVE_INFINITY, gMaxZ = Double.NEGATIVE_INFINITY;

            for (int i = 0; i < n; i++) {
                Quad q = surfaces.get(i);
                Vec a = q.a(), b = q.b(), c = q.c(), d = q.d();
                Vec norm = q.normal();
                ax[i] = a.x(); ay[i] = a.y(); az[i] = a.z();
                nx[i] = norm.x(); ny[i] = norm.y(); nz[i] = norm.z();

                double qMinX = Math.min(Math.min(a.x(), b.x()), Math.min(c.x(), d.x()));
                double qMinY = Math.min(Math.min(a.y(), b.y()), Math.min(c.y(), d.y()));
                double qMinZ = Math.min(Math.min(a.z(), b.z()), Math.min(c.z(), d.z()));
                double qMaxX = Math.max(Math.max(a.x(), b.x()), Math.max(c.x(), d.x()));
                double qMaxY = Math.max(Math.max(a.y(), b.y()), Math.max(c.y(), d.y()));
                double qMaxZ = Math.max(Math.max(a.z(), b.z()), Math.max(c.z(), d.z()));
                minX[i] = qMinX; minY[i] = qMinY; minZ[i] = qMinZ;
                maxX[i] = qMaxX; maxY[i] = qMaxY; maxZ[i] = qMaxZ;
                if (qMinX < gMinX) gMinX = qMinX; if (qMaxX > gMaxX) gMaxX = qMaxX;
                if (qMinY < gMinY) gMinY = qMinY; if (qMaxY > gMaxY) gMaxY = qMaxY;
                if (qMinZ < gMinZ) gMinZ = qMinZ; if (qMaxZ > gMaxZ) gMaxZ = qMaxZ;

                double ux1 = b.x() - a.x(), uy1 = b.y() - a.y(), uz1 = b.z() - a.z();
                double vx1 = c.x() - a.x(), vy1 = c.y() - a.y(), vz1 = c.z() - a.z();
                u1x[i] = ux1; u1y[i] = uy1; u1z[i] = uz1;
                v1x[i] = vx1; v1y[i] = vy1; v1z[i] = vz1;
                double dUU1 = ux1 * ux1 + uy1 * uy1 + uz1 * uz1;
                double dUV1 = ux1 * vx1 + uy1 * vy1 + uz1 * vz1;
                double dVV1 = vx1 * vx1 + vy1 * vy1 + vz1 * vz1;
                double den1 = dUU1 * dVV1 - dUV1 * dUV1;
                uu1[i] = dUU1; uv1[i] = dUV1; vv1[i] = dVV1;
                invDen1[i] = den1 >= 1e-16 ? 1.0 / den1 : 0.0;

                double ux2 = c.x() - a.x(), uy2 = c.y() - a.y(), uz2 = c.z() - a.z();
                double vx2 = d.x() - a.x(), vy2 = d.y() - a.y(), vz2 = d.z() - a.z();
                u2x[i] = ux2; u2y[i] = uy2; u2z[i] = uz2;
                v2x[i] = vx2; v2y[i] = vy2; v2z[i] = vz2;
                double dUU2 = ux2 * ux2 + uy2 * uy2 + uz2 * uz2;
                double dUV2 = ux2 * vx2 + uy2 * vy2 + uz2 * vz2;
                double dVV2 = vx2 * vx2 + vy2 * vy2 + vz2 * vz2;
                double den2 = dUU2 * dVV2 - dUV2 * dUV2;
                uu2[i] = dUU2; uv2[i] = dUV2; vv2[i] = dVV2;
                invDen2[i] = den2 >= 1e-16 ? 1.0 / den2 : 0.0;
            }

            if (n == 0) {
                this.globalMinX = 0; this.globalMinY = 0; this.globalMinZ = 0;
                this.globalMaxX = 0; this.globalMaxY = 0; this.globalMaxZ = 0;
                this.invBucketHeight = 0;
                this.yBuckets = new int[0][];
                return;
            }

            this.globalMinX = gMinX; this.globalMinY = gMinY; this.globalMinZ = gMinZ;
            this.globalMaxX = gMaxX; this.globalMaxY = gMaxY; this.globalMaxZ = gMaxZ;
            double spanY = gMaxY - gMinY;
            this.invBucketHeight = spanY > 1e-9 ? Y_BUCKETS / spanY : 0.0;

            int[] counts = new int[Y_BUCKETS];
            for (int i = 0; i < n; i++) {
                int lo = bucketFor(minY[i] - 1e-6);
                int hi = bucketFor(maxY[i] + 1e-6);
                for (int b = lo; b <= hi; b++) counts[b]++;
            }
            int[][] buckets = new int[Y_BUCKETS][];
            for (int b = 0; b < Y_BUCKETS; b++) buckets[b] = new int[counts[b]];
            Arrays.fill(counts, 0);
            for (int i = 0; i < n; i++) {
                int lo = bucketFor(minY[i] - 1e-6);
                int hi = bucketFor(maxY[i] + 1e-6);
                for (int b = lo; b <= hi; b++) buckets[b][counts[b]++] = i;
            }
            this.yBuckets = buckets;
        }

        private int bucketFor(double y) {
            if (invBucketHeight == 0.0) return 0;
            int idx = (int) ((y - globalMinY) * invBucketHeight);
            return idx < 0 ? 0 : (idx >= Y_BUCKETS ? Y_BUCKETS - 1 : idx);
        }

        public boolean isEmpty() {
            return count == 0;
        }
    }

    public static Index index(List<Quad> surfaces) {
        return new Index(surfaces);
    }

    public static Hit project(Vec origin, Vec direction, List<Quad> surfaces) {
        if (!Double.isFinite(direction.length()) || direction.length() < 1e-8) return null;
        Vec ray = direction.unit();
        Hit result = null;
        double farthest = 0;
        for (var q : surfaces) {
            double facing = q.normal().dot(ray);
            if (facing < 1e-7) continue;
            double distance = ((q.a().x() - origin.x()) * q.normal().x()
                    + (q.a().y() - origin.y()) * q.normal().y()
                    + (q.a().z() - origin.z()) * q.normal().z()) / facing;
            if (distance < 0 || distance < farthest) continue;
            double px = origin.x() + ray.x() * distance, py = origin.y() + ray.y() * distance, pz = origin.z() + ray.z() * distance;
            if (inside(px, py, pz, q.a(), q.b(), q.c()) || inside(px, py, pz, q.a(), q.c(), q.d())) {
                farthest = distance;
                result = new Hit(new Vec(px, py, pz), q.normal().unit());
            }
        }
        return result;
    }

    /** Fast equivalent projection backed by precomputed face data and Y-bucket spatial culling. */
    public static Hit project(Vec origin, Vec direction, Index index) {
        if (index == null || index.isEmpty()) return null;
        double dirLen = direction.length();
        if (!Double.isFinite(dirLen) || dirLen < 1e-8) return null;
        double rx = direction.x() / dirLen, ry = direction.y() / dirLen, rz = direction.z() / dirLen;
        double ox = origin.x(), oy = origin.y(), oz = origin.z();

        double tMin = 0.0, tMax = Double.POSITIVE_INFINITY;
        double[] mins = {index.globalMinX - 1e-5, index.globalMinY - 1e-5, index.globalMinZ - 1e-5};
        double[] maxs = {index.globalMaxX + 1e-5, index.globalMaxY + 1e-5, index.globalMaxZ + 1e-5};
        double[] orig = {ox, oy, oz};
        double[] rdir = {rx, ry, rz};
        for (int axis = 0; axis < 3; axis++) {
            double d = rdir[axis];
            if (Math.abs(d) < 1e-12) {
                if (orig[axis] < mins[axis] || orig[axis] > maxs[axis]) return null;
            } else {
                double t1 = (mins[axis] - orig[axis]) / d;
                double t2 = (maxs[axis] - orig[axis]) / d;
                if (t1 > t2) { double tmp = t1; t1 = t2; t2 = tmp; }
                if (t1 > tMin) tMin = t1;
                if (t2 < tMax) tMax = t2;
                if (tMin > tMax) return null;
            }
        }
        if (tMax < 0.0) return null;

        double y0 = oy + ry * tMin, y1 = oy + ry * tMax;
        int b0 = index.bucketFor(Math.min(y0, y1) - 1e-5);
        int b1 = index.bucketFor(Math.max(y0, y1) + 1e-5);

        int bestIdx = -1;
        double farthest = 0.0;
        double bestPx = 0.0, bestPy = 0.0, bestPz = 0.0;

        for (int b = b0; b <= b1; b++) {
            int[] bucket = index.yBuckets[b];
            for (int k = 0; k < bucket.length; k++) {
                int i = bucket[k];
                double facing = index.nx[i] * rx + index.ny[i] * ry + index.nz[i] * rz;
                if (facing < 1e-7) continue;
                double distance = ((index.ax[i] - ox) * index.nx[i]
                        + (index.ay[i] - oy) * index.ny[i]
                        + (index.az[i] - oz) * index.nz[i]) / facing;
                if (distance < 0.0 || distance < farthest) continue;
                double px = ox + rx * distance, py = oy + ry * distance, pz = oz + rz * distance;
                if (px < index.minX[i] - 1e-5 || px > index.maxX[i] + 1e-5
                        || py < index.minY[i] - 1e-5 || py > index.maxY[i] + 1e-5
                        || pz < index.minZ[i] - 1e-5 || pz > index.maxZ[i] + 1e-5) {
                    continue;
                }
                double wx = px - index.ax[i], wy = py - index.ay[i], wz = pz - index.az[i];
                if (insidePrecomputed(wx, wy, wz, index.u1x[i], index.u1y[i], index.u1z[i],
                        index.v1x[i], index.v1y[i], index.v1z[i],
                        index.uu1[i], index.uv1[i], index.vv1[i], index.invDen1[i])
                        || insidePrecomputed(wx, wy, wz, index.u2x[i], index.u2y[i], index.u2z[i],
                        index.v2x[i], index.v2y[i], index.v2z[i],
                        index.uu2[i], index.uv2[i], index.vv2[i], index.invDen2[i])) {
                    farthest = distance;
                    bestIdx = i;
                    bestPx = px;
                    bestPy = py;
                    bestPz = pz;
                }
            }
        }
        if (bestIdx < 0) return null;
        return new Hit(new Vec(bestPx, bestPy, bestPz),
                new Vec(index.nx[bestIdx], index.ny[bestIdx], index.nz[bestIdx]).unit());
    }

    private static boolean insidePrecomputed(double wx, double wy, double wz,
                                             double ux, double uy, double uz,
                                             double vx, double vy, double vz,
                                             double uu, double uv, double vv, double invDenom) {
        if (invDenom == 0.0) return false;
        double wu = wx * ux + wy * uy + wz * uz;
        double wv = wx * vx + wy * vy + wz * vz;
        double x = (wu * vv - wv * uv) * invDenom;
        double y = (wv * uu - wu * uv) * invDenom;
        return x >= -1e-6 && y >= -1e-6 && x + y <= 1.0 + 1e-6;
    }

    private static boolean inside(double px, double py, double pz, Vec a, Vec b, Vec c) {
        // Thousands of strand rays share these surfaces; avoid temporary vectors per triangle.
        double ux = b.x() - a.x(), uy = b.y() - a.y(), uz = b.z() - a.z();
        double vx = c.x() - a.x(), vy = c.y() - a.y(), vz = c.z() - a.z();
        double wx = px - a.x(), wy = py - a.y(), wz = pz - a.z();
        double uu = ux * ux + uy * uy + uz * uz, uv = ux * vx + uy * vy + uz * vz, vv = vx * vx + vy * vy + vz * vz;
        double wu = wx * ux + wy * uy + wz * uz, wv = wx * vx + wy * vy + wz * vz;
        double denominator = uu * vv - uv * uv;
        if (denominator < 1e-16) return false;
        double x = (wu * vv - wv * uv) / denominator, y = (wv * uu - wu * uv) / denominator;
        return x >= -1e-6 && y >= -1e-6 && x + y <= 1 + 1e-6;
    }

    public static Quad lift(Quad q, double distance) {
        Vec offset = q.normal().scale(distance);
        return new Quad(q.a().add(offset), q.b().add(offset), q.c().add(offset), q.d().add(offset), q.normal(), q.color());
    }

    /** Project a near-body vertex out of the selected attachment face, preserving its tangent coordinates. */
    public static Vec outside(Vec point, Hit skin) {
        double intrusion = point.subtract(skin.point()).dot(skin.normal());
        return intrusion >= 0 ? point : point.subtract(skin.normal().scale(intrusion));
    }

    private SkinSurfaceContact() {}
}
