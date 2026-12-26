package com.mfqm.morefunquicksandmod.gameplay;

import java.util.List;

/** Pure adhesion physics: no Minecraft objects or global configuration. */
public final class AdhesiveRules {
    public static final int MAX_BONDS = 64;
    public static final double MAX_TOTAL_FORCE = .045;
    public static final double HARD_MAX_TOTAL_FORCE = .25;
    private static final Profile GLUE = new Profile(2.5, .032, .2);
    private static final Profile BOARD = new Profile(1.1, .04, .12);
    private static final Profile DENSE_WEB = new Profile(2.2, .034, .18);
    private static final Profile TAR = new Profile(1.2, .028, .2);
    private static final Profile HONEY = new Profile(1.8, .018, .2);
    private static final Profile SLIME = new Profile(1.8, .022, .2);

    /** Distances are blocks; stiffness adds velocity per tick for each block of extension. */
    public record Profile(double maxDistance, double stiffness, double restLength, double verticalDistance) {
        public Profile(double maxDistance,double stiffness,double restLength){this(maxDistance,stiffness,restLength,maxDistance);}
    }

    public record Point(double x, double y, double z) {
        public static final Point ZERO = new Point(0, 0, 0);
        public double length() { return Math.hypot(Math.hypot(x, y), z); }
        public boolean isFinite() { return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z); }
    }

    /** Strength is clamped to one; zero strength or an invalidated anchor releases the connection. */
    public record Bond(Point anchor, Point foot, Profile profile, double strength, boolean valid) {
        public Bond(Point anchor, Point foot, Profile profile, double strength) {
            this(anchor, foot, profile, strength, true);
        }
    }

    public record Result(Point force, int activeBonds, int brokenBonds) {}

    /** Explicit bare material IDs: dry sand and water-like liquid mire never form adhesive strands. */
    public static Profile profileFor(String id) {
        if (id == null) return null;
        return switch (id) {
            case "glue" -> GLUE;
            case "sticky_board" -> BOARD;
            case "dense_web" -> DENSE_WEB;
            case "tar" -> TAR;
            case "honey" -> HONEY;
            case "sinking_slime", "mucus" -> SLIME;
            default -> null;
        };
    }
    public static Result evaluate(List<Bond> bonds) { return evaluate(bonds, MAX_TOTAL_FORCE); }

    /** Single-connection lifecycle check without allocating an aggregation buffer. */
    public static boolean isActive(Bond bond) { return forceFor(bond) != null; }

    /**
     * Keeps up to 64 valid connections in list order. The controller replaces oldest contacts before adding.
     * The caller owns anchor existence, lifetime and dimension checks and supplies them through Bond.valid.
     * The force points from feet toward anchors; summation precedes the norm cap so opposite pulls cancel.
     * A configured ceiling may reduce the hard limit but cannot increase it. Evaluation never mutates bonds.
     */
    public static Result evaluate(List<Bond> bonds, double maxTotalForce) {
        return evaluate(bonds, maxTotalForce, 1.0);
    }

    /**
     * Evaluates active bonds with an optional viscosity multiplier that may raise the force ceiling
     * up to {@link #HARD_MAX_TOTAL_FORCE} while preserving the unscaled safety ceiling at 1.0x.
     */
    public static Result evaluate(List<Bond> bonds, double maxTotalForce, double viscosityMultiplier) {
        if (!Double.isFinite(maxTotalForce) || maxTotalForce < 0) {
            throw new IllegalArgumentException("Force ceiling must be finite and nonnegative");
        }
        if (!Double.isFinite(viscosityMultiplier) || viscosityMultiplier < 0) {
            throw new IllegalArgumentException("Viscosity multiplier must be finite and nonnegative");
        }
        if (bonds == null || bonds.isEmpty()) return new Result(Point.ZERO, 0, 0);
        int active = 0;
        int broken = 0;
        Point[] forces = new Point[MAX_BONDS];
        double largestComponent = 0;
        for (Bond bond : bonds) {
            Point force = forceFor(bond);
            if (force == null || active == MAX_BONDS) {
                broken++;
                continue;
            }
            forces[active++] = force;
            largestComponent = Math.max(largestComponent,
                    Math.max(Math.abs(force.x()), Math.max(Math.abs(force.y()), Math.abs(force.z()))));
        }
        // Preserve the original pair's feel: density is visual, never an extra source of drag.
        double scale = Math.max(0.1, viscosityMultiplier);
        double ceiling = Math.min(HARD_MAX_TOTAL_FORCE, Math.min(MAX_TOTAL_FORCE, maxTotalForce) * scale);
        return new Result(cappedSum(forces, active, largestComponent, ceiling,active>2?2./active:1), active, broken);
    }

    private static Point cappedSum(Point[] forces, int count, double largestComponent, double ceiling,double weight) {
        if (largestComponent == 0 || ceiling == 0) return Point.ZERO;
        // Scale before adding: even 64 enormous finite forces cannot overflow into NaN velocity.
        double x = 0, y = 0, z = 0;
        for (int i = 0; i < count; i++) {
            x += forces[i].x() * weight / largestComponent;
            y += forces[i].y() * weight / largestComponent;
            z += forces[i].z() * weight / largestComponent;
        }
        double length = Math.hypot(Math.hypot(x, y), z);
        if (length == 0) return Point.ZERO;
        if (length > ceiling / largestComponent) {
            return new Point(x / length * ceiling, y / length * ceiling, z / length * ceiling);
        }
        return new Point(x * largestComponent, y * largestComponent, z * largestComponent);
    }

    private static Point forceFor(Bond bond) {
        if (bond == null || !bond.valid() || bond.anchor() == null || bond.foot() == null
                || !bond.anchor().isFinite() || !bond.foot().isFinite()
                || !Double.isFinite(bond.strength()) || bond.strength() <= 0 || !valid(bond.profile())) return null;
        double dx = bond.anchor().x() - bond.foot().x();
        double dy = bond.anchor().y() - bond.foot().y();
        double dz = bond.anchor().z() - bond.foot().z();
        Point offset = new Point(dx, dy, dz);
        double distance = offset.length();
        if (!offset.isFinite() || !Double.isFinite(distance) || Math.hypot(dx,dz)>bond.profile().maxDistance()
                || Math.abs(dy)>bond.profile().verticalDistance()) return null;
        if (distance == 0) return Point.ZERO;
        double stretch = Math.max(0, distance - bond.profile().restLength());
        double magnitude = bond.profile().stiffness() * Math.min(1, bond.strength()) * stretch;
        if (!Double.isFinite(magnitude)) return null;
        return new Point(dx / distance * magnitude, dy / distance * magnitude, dz / distance * magnitude);
    }

    private static boolean valid(Profile profile) {
        return profile != null && Double.isFinite(profile.maxDistance()) && profile.maxDistance() > 0
                && Double.isFinite(profile.verticalDistance()) && profile.verticalDistance()>0
                && Double.isFinite(profile.stiffness()) && profile.stiffness() >= 0
                && Double.isFinite(profile.restLength()) && profile.restLength() >= 0
                && profile.restLength() <= profile.maxDistance();
    }
    private AdhesiveRules() {}
}
