package org.darkoro.zerosmod.dbcvfx;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.Locale;

/**
 * Where a charge ball sits relative to its caster ({@code "chargeAnchor"} of a {@code charge.*} kind in
 * {@code dbc_vfx.json}); the attack released from that charge starts there too (the back end of a beam, the first
 * ticks of a projectile). Pure data and math, safe on both sides.
 * <p>
 * DBC itself draws the charge at fixed offsets from the caster's feet (about 1.6 blocks ahead and 0.8 of the hitbox
 * height for most types, above the head for large blasts), with the raw (not interpolated) look and without the body
 * size DBC renders the caster with, so a large ball swallows the hands and a bigger body walks into it. The anchor
 * replaces that point:
 * <ul>
 *   <li>{@code front} (default): {@code distance} blocks along the interpolated look, at {@code height} (0.7) of the
 *       rendered body, plus {@code clearance} (0.75) times the ball radius so a growing ball stays at the hands
 *       instead of swallowing them; it follows the look wherever it points. A big ball is pushed further, so its
 *       centre is at least {@code view} (2) times its radius from the caster and the camera never ends up inside it
 *       (servers with very large ki attacks);</li>
 *   <li>{@code right_hand} / {@code left_hand}: the palm of the arm pose DBC's casting animation uses for the attack
 *       type, plus {@code distance} and the clearance along the look;</li>
 *   <li>{@code center}: the body centre ({@code height} 0.5);</li>
 *   <li>{@code dbc}: DBC's own point (nothing is moved).</li>
 * </ul>
 * Distances and offsets are in blocks for a normal-sized body and scale with the body; {@code offset} is
 * {@code [right, up, forward]} turned with the body yaw.
 * <p>
 * World conventions are Minecraft's: yaw 0 faces +Z, look = {@code (-sin yaw cos pitch, -sin pitch, cos yaw cos pitch)}.
 */
public final class DbcCastAnchor {

    /** Anchor points. */
    public enum Point {
        FRONT, RIGHT_HAND, LEFT_HAND, CENTER, DBC;

        public static Point parse(String name) {
            if (name == null) return null;
            String n = name.trim().toLowerCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
            switch (n) {
                case "front": return FRONT;
                case "right_hand": case "righthand": case "right": return RIGHT_HAND;
                case "left_hand": case "lefthand": case "left": return LEFT_HAND;
                case "center": case "centre": return CENTER;
                case "dbc": case "original": case "none": return DBC;
                default: return null;
            }
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** Default distance along the look (blocks for a normal body). */
        public double defaultDistance() {
            return this == FRONT ? 1.0 : 0.0;
        }

        /** Default height as a fraction of the body height. */
        public double defaultHeight() {
            return this == CENTER ? 0.5 : 0.7;
        }
    }

    /** Height of a normal player hitbox: body scales are relative to it. */
    public static final double NORMAL_HEIGHT = 1.8;
    /** Vertical scale vanilla renders a player model with; JBRA's own scale is measured against it. */
    public static final float VANILLA_MODEL_SCALE = 0.9375f;

    /** Default {@link #view}: a big ball's centre stays two radii from the caster (it covers about 60 degrees). */
    public static final double DEFAULT_VIEW = 2.0;
    /** Eye height of a player as a fraction of the body height (1.62 / 1.8). */
    public static final double EYE_HEIGHT = 0.9;

    /** Front of the caster at 0.7 of the body, one block (plus 3/4 of the ball radius) ahead. */
    public static final DbcCastAnchor DEFAULT = new DbcCastAnchor(Point.FRONT, 1.0, 0.7, 0, 0, 0, 0.75);
    /** DBC's own point. */
    public static final DbcCastAnchor ORIGINAL = new DbcCastAnchor(Point.DBC, 0, 0.7, 0, 0, 0, 0);

    public final Point point;
    public final double distance;
    public final double height;
    public final double offRight, offUp, offForward;
    public final double clearance;
    /** Minimum distance of a ball's centre along the look, in ball radii (0 = off). */
    public final double view;

    public DbcCastAnchor(Point point, double distance, double height, double offRight, double offUp, double offForward,
                         double clearance) {
        this(point, distance, height, offRight, offUp, offForward, clearance, DEFAULT_VIEW);
    }

    public DbcCastAnchor(Point point, double distance, double height, double offRight, double offUp, double offForward,
                         double clearance, double view) {
        this.point = point;
        this.distance = distance;
        this.height = height;
        this.offRight = offRight;
        this.offUp = offUp;
        this.offForward = offForward;
        this.clearance = clearance;
        this.view = view;
    }

    /** True when the anchor moves anything (not {@link Point#DBC}). */
    public boolean moves() {
        return point != Point.DBC;
    }

    /** Default anchor of a charge type: front, except the shield and the ki explosion that surround the body. */
    public static DbcCastAnchor defaultFor(DbcKind kind) {
        return kind == DbcKind.CHARGE_SHIELD || kind == DbcKind.CHARGE_EXPLOSION ? ORIGINAL : DEFAULT;
    }

    @Override
    public String toString() {
        return point.key() + "(d=" + distance + ", h=" + height + ", off=[" + offRight + ", " + offUp + ", "
            + offForward + "], clearance=" + clearance + ", view=" + view + ")";
    }

    // ------------------------------------------------------------------
    // Parsing
    // ------------------------------------------------------------------

    /**
     * Parses {@code "chargeAnchor"}: a string (point name) or an object {@code {point, distance, height, offset,
     * clearance, view}}. Never throws: problems are reported and {@code def} (or its fields) is used.
     */
    public static DbcCastAnchor parse(JsonElement el, DbcCastAnchor def, List<String> problems, String path) {
        if (el == null || el.isJsonNull()) return def;
        if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isString()) {
            Point p = Point.parse(el.getAsString());
            if (p == null) {
                problems.add(path + ": unknown point '" + el.getAsString() + "' (front, right_hand, left_hand, center or dbc)");
                return def;
            }
            return new DbcCastAnchor(p, p.defaultDistance(), p.defaultHeight(), 0, 0, 0, def.clearance, def.view);
        }
        if (!el.isJsonObject()) {
            problems.add(path + ": expected an object or a point name");
            return def;
        }
        JsonObject o = el.getAsJsonObject();
        Point point = def.point;
        boolean pointGiven = false;
        if (o.has("point")) {
            JsonElement pe = o.get("point");
            Point p = pe.isJsonPrimitive() ? Point.parse(pe.getAsString()) : null;
            if (p == null) {
                problems.add(path + ".point: unknown point " + pe + " (front, right_hand, left_hand, center or dbc)");
            } else {
                point = p;
                pointGiven = point != def.point;
            }
        }
        double distance = number(o, "distance", pointGiven ? point.defaultDistance() : def.distance, problems, path);
        double height = number(o, "height", pointGiven ? point.defaultHeight() : def.height, problems, path);
        double clearance = Math.max(0, number(o, "clearance", def.clearance, problems, path));
        double view = Math.max(0, number(o, "view", def.view, problems, path));
        double r = pointGiven ? 0 : def.offRight, u = pointGiven ? 0 : def.offUp, f = pointGiven ? 0 : def.offForward;
        if (o.has("offset")) {
            JsonElement oe = o.get("offset");
            JsonArray a = oe.isJsonArray() ? oe.getAsJsonArray() : null;
            if (a == null || a.size() != 3 || !isNumber(a.get(0)) || !isNumber(a.get(1)) || !isNumber(a.get(2))) {
                problems.add(path + ".offset: expected [right, up, forward] (three numbers)");
            } else {
                r = clamp(a.get(0).getAsDouble(), -16, 16);
                u = clamp(a.get(1).getAsDouble(), -16, 16);
                f = clamp(a.get(2).getAsDouble(), -16, 16);
            }
        }
        return new DbcCastAnchor(point, clamp(distance, -16, 16), clamp(height, -4, 4), r, u, f, Math.min(4, clearance),
            Math.min(8, view));
    }

    private static boolean isNumber(JsonElement e) {
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) return false;
        double d = e.getAsDouble();
        return !Double.isNaN(d) && !Double.isInfinite(d);
    }

    private static double number(JsonObject o, String key, double def, List<String> problems, String path) {
        JsonElement e = o.get(key);
        if (e == null) return def;
        if (isNumber(e)) return e.getAsDouble();
        problems.add(path + "." + key + ": expected a number");
        return def;
    }

    private static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : v > hi ? hi : v;
    }

    // ------------------------------------------------------------------
    // Math
    // ------------------------------------------------------------------

    /** Caster state for {@link #locate}: interpolated by the caller for the frame being drawn. */
    public static final class Caster {
        /** Feet position (players: {@code posY - yOffset}, so the local player has no 1.62 block error). */
        public double feetX, feetY, feetZ;
        /** Look yaw and pitch (degrees). */
        public float yaw, pitch;
        /** Body yaw ({@code renderYawOffset}) and head yaw ({@code rotationYawHead}), degrees. */
        public float bodyYaw, headYaw;
        /** Rendered body height (blocks) and body scale (1 = normal player). */
        public double height = NORMAL_HEIGHT, scale = 1;
        /** DBC casting animation id ({@code ExtendedPlayer.getAnimKiShoot()} = attack type + 1; 0 = none). */
        public int animKiShoot;

        public Caster set(double feetX, double feetY, double feetZ, float yaw, float pitch, float bodyYaw,
                          float headYaw, double height, double scale, int animKiShoot) {
            this.feetX = feetX;
            this.feetY = feetY;
            this.feetZ = feetZ;
            this.yaw = yaw;
            this.pitch = pitch;
            this.bodyYaw = bodyYaw;
            this.headYaw = headYaw;
            this.height = height;
            this.scale = scale;
            this.animKiShoot = animKiShoot;
            return this;
        }
    }

    /**
     * World position of the anchor.
     *
     * @param c          the caster
     * @param ballRadius radius of the ball drawn at the anchor (blocks; 0 for none), for the clearance
     * @param out        receives {x, y, z}; for {@link Point#DBC} the caster's chest (callers keep DBC's point)
     */
    public void locate(Caster c, double ballRadius, double[] out) {
        double s = c.scale > 0 ? c.scale : 1;
        double yr = Math.toRadians(c.yaw), pr = Math.toRadians(c.pitch);
        double lx = -Math.sin(yr) * Math.cos(pr), ly = -Math.sin(pr), lz = Math.cos(yr) * Math.cos(pr);
        double x, y, z;
        double push = push(ballRadius, s);
        switch (point) {
            case RIGHT_HAND:
            case LEFT_HAND:
                palm(c, point == Point.RIGHT_HAND, out);
                x = out[0] + lx * (distance * s + push);
                y = out[1] + ly * (distance * s + push);
                z = out[2] + lz * (distance * s + push);
                break;
            case CENTER:
                x = c.feetX;
                y = c.feetY + c.height * height;
                z = c.feetZ;
                break;
            case FRONT: {
                // Straight along the look, wherever it points (looking down, into the ground)
                double d = distance * s + push;
                x = c.feetX + lx * d;
                y = c.feetY + c.height * height + ly * d;
                z = c.feetZ + lz * d;
                break;
            }
            default:
                x = c.feetX;
                y = c.feetY + c.height * 0.7;
                z = c.feetZ;
                break;
        }
        // Offsets: right, up, forward of the body (scaled with it)
        double br = Math.toRadians(c.bodyYaw);
        double rx = -Math.cos(br), rz = -Math.sin(br);
        double fx = -Math.sin(br), fz = Math.cos(br);
        out[0] = x + (rx * offRight + fx * offForward) * s;
        out[1] = y + offUp * s;
        out[2] = z + (rz * offRight + fz * offForward) * s;
    }

    /**
     * How far a ball of {@code ballRadius} is pushed along the look beyond {@link #distance}: {@link #clearance} radii,
     * or more for a big ball, so its centre is {@link #view} radii from the caster.
     */
    public double push(double ballRadius, double bodyScale) {
        double r = Math.max(0, ballRadius);
        return Math.max(clearance * r, view * r - distance * bodyScale);
    }

    /** The part of {@link #push} that only big balls get (0 for a ball the clearance already keeps clear). */
    public double viewPush(double ballRadius, double bodyScale) {
        return Math.max(0, push(ballRadius, bodyScale) - clearance * Math.max(0, ballRadius));
    }

    /**
     * Lowest centre height of a ball held over the head (the large blast) so the caster's eyes stay out of it: its
     * bottom a little above eye level. Small balls are already higher; only a big one is lifted.
     */
    public static double overHeadMinY(double feetY, double bodyHeight, double bodyScale, double ballRadius) {
        return feetY + bodyHeight * EYE_HEIGHT + Math.max(0, ballRadius) + 0.35 * bodyScale;
    }

    /**
     * Arm angles (radians: X, Y, Z as {@code ModelRenderer.rotateAngle*}) of JRMCore's casting animation
     * ({@code ModelBipedBody.setRotationAngles}, {@code KiAttack} = attack type + 1), without the idle sway.
     *
     * @param headYaw   head yaw relative to the body (radians)
     * @param headPitch head pitch (radians)
     */
    public static void armAngles(int animKiShoot, boolean right, float headYaw, float headPitch, double[] out) {
        double x = 0, y = 0, z = right ? 0.1 : -0.1; // hanging arms
        switch (animKiShoot) {
            case 1: // wave
            case 8: // shield
            case 9: // explosion: both arms forward, hands together
                x = -Math.PI / 2 + clamp(headPitch, -0.5, 0.5);
                y = right ? Math.max(headYaw, -0.2) - 0.6 : Math.min(headYaw, 0.2) + 0.6;
                z = right ? 0.075 : -0.075;
                break;
            case 2: // blast
            case 4: // laser
            case 5: // spiral
            case 7: // barrage: the right arm points
                if (right) {
                    x = -Math.PI / 2 + headPitch;
                    y = Math.max(headYaw, -0.2) - 0.2;
                    z = 0.075;
                }
                break;
            case 3: // disk: the right arm raised
                if (right) {
                    x = -3.0;
                    z = -0.225;
                }
                break;
            case 6: // large blast: both arms raised
                x = -3.0;
                z = right ? -0.225 : 0.225;
                break;
            default:
                break;
        }
        out[0] = x;
        out[1] = y;
        out[2] = z;
    }

    private static final double[] ANG = new double[3];

    /**
     * Palm of an arm in the casting pose, in world space: the biped arm (shoulder pivot {@code (-+5, 2, 0)}, palm at
     * {@code (-+1, 10, 0)} in arm space, model units of 1/16 block) turned Z-Y-X like {@code ModelRenderer}, then
     * placed like {@code RendererLivingEntity}: flipped, scaled with the body, lifted 1.5 blocks, turned by the body
     * yaw. Only call from the client thread (shared scratch array).
     */
    public static void palm(Caster c, boolean right, double[] out) {
        armAngles(c.animKiShoot, right, (float) Math.toRadians(wrap(c.headYaw - c.bodyYaw)),
            (float) Math.toRadians(c.pitch), ANG);
        // Arm space -> model space: v' = Rz * Ry * Rx * v
        double hx = right ? -1 : 1, hy = 10, hz = 0;
        double cx = Math.cos(ANG[0]), sx = Math.sin(ANG[0]);
        double y1 = hy * cx - hz * sx, z1 = hy * sx + hz * cx;
        double x1 = hx;
        double cy = Math.cos(ANG[1]), sy = Math.sin(ANG[1]);
        double x2 = x1 * cy + z1 * sy, z2 = -x1 * sy + z1 * cy;
        double y2 = y1;
        double cz = Math.cos(ANG[2]), sz = Math.sin(ANG[2]);
        double x3 = x2 * cz - y2 * sz, y3 = x2 * sz + y2 * cz;
        double mx = ((right ? -5 : 5) + x3) / 16.0, my = (2 + y3) / 16.0, mz = z2 / 16.0;
        modelToWorld(c, mx, my, mz, out);
    }

    /** A point of the biped model (blocks, model axes: +Y down, -Z forward) to world space. */
    public static void modelToWorld(Caster c, double mx, double my, double mz, double[] out) {
        double s = c.scale > 0 ? c.scale : 1;
        double b = Math.toRadians(c.bodyYaw);
        double cb = Math.cos(b), sb = Math.sin(b);
        double bx = mx * s, bz = mz * s;
        out[0] = c.feetX + bx * cb + bz * sb;
        out[1] = c.feetY + s * (1.5078125 - my);
        out[2] = c.feetZ + bx * sb - bz * cb;
    }

    /** Wraps an angle to [-180, 180). */
    public static float wrap(float deg) {
        float d = deg % 360f;
        if (d >= 180f) d -= 360f;
        if (d < -180f) d += 360f;
        return d;
    }

    /** Linear interpolation of an angle by the shortest way (degrees). */
    public static float lerpAngle(float prev, float now, float t) {
        return prev + wrap(now - prev) * t;
    }

    /**
     * Visual offset of a projectile that has just left the anchor: the full gap {@code anchor - start} at age 0,
     * easing to nothing after {@code blendTicks} (smoothstep).
     */
    public static double blendWeight(float age, float blendTicks) {
        if (blendTicks <= 0 || age >= blendTicks) return 0;
        if (age <= 0) return 1;
        double t = age / blendTicks;
        return 1 - t * t * (3 - 2 * t);
    }

    /**
     * How much of the gap between DBC's start point and the frozen release point an attack's visual start keeps: all
     * of it while the two are close (the anchor sits by the hands, DBC's point a little ahead of the body), fading to
     * none for a gap that could only come from a release point that does not belong to this attack.
     */
    public static double followWeight(double gap, double near, double far) {
        if (gap <= near) return 1;
        if (gap >= far) return 0;
        double t = (gap - near) / (far - near);
        return 1 - t * t * (3 - 2 * t);
    }

    /**
     * Where an attack was released: the caster's anchor (world position) when the attack is first seen, frozen for the
     * rest of its life. The anchor follows the caster only while it charges; once the attack is fired its start stays
     * where it left the hands, wherever the caster goes. An attack first seen when it is no longer fresh (it came into
     * view, or its caster was unknown until then) is never frozen and keeps DBC's own start.
     */
    public static final class ReleasePoint {
        private boolean decided;
        private boolean frozen;
        private double x, y, z;

        /** True once it is known whether the attack has a release point. */
        public boolean decided() {
            return decided;
        }

        /** True when the release point is frozen ({@link #x()} ... are valid). */
        public boolean frozen() {
            return frozen;
        }

        public double x() {
            return x;
        }

        public double y() {
            return y;
        }

        public double z() {
            return z;
        }

        /**
         * Offers the caster's anchor at the attack's {@code age} (ticks); only the first offer of a fresh attack is
         * kept, later ones are ignored. Call {@link #expire} instead when the anchor is not known.
         *
         * @param maxAge    attacks older than this when first seen are not frozen
         * @return whether the point is frozen
         */
        public boolean offer(float age, double ax, double ay, double az, float maxAge) {
            if (decided) return frozen;
            decided = true;
            if (age > maxAge || Double.isNaN(ax + ay + az)) return false;
            frozen = true;
            x = ax;
            y = ay;
            z = az;
            return true;
        }

        /** The anchor is unknown at {@code age}: once the attack is older than {@code maxAge} it is never frozen. */
        public void expire(float age, float maxAge) {
            if (!decided && age > maxAge) decided = true;
        }

        /**
         * Moves the back end of a beam ({@code geo[3..8]}: tail and origin of
         * {@link DbcPoseMath#kiGeometry}) onto the release point, by {@link #followWeight} of its gap to DBC's origin,
         * and turns the forward direction ({@code geo[9..11]}) to the head. Nothing happens unless frozen.
         */
        public void applyToBeam(double[] geo, double near, double far) {
            if (!frozen) return;
            double gap = Math.sqrt(sq(x - geo[6]) + sq(y - geo[7]) + sq(z - geo[8]));
            double w = followWeight(gap, near, far);
            if (w <= 0) return;
            for (int i = 3; i < 9; i += 3) {
                geo[i] += (x - geo[i]) * w;
                geo[i + 1] += (y - geo[i + 1]) * w;
                geo[i + 2] += (z - geo[i + 2]) * w;
            }
            double fx = geo[0] - geo[3], fy = geo[1] - geo[4], fz = geo[2] - geo[5];
            double l = Math.sqrt(fx * fx + fy * fy + fz * fz);
            if (l > 1e-6) {
                geo[9] = fx / l;
                geo[10] = fy / l;
                geo[11] = fz / l;
            }
        }

        /**
         * Offset {@code out} that makes a fresh projectile leave from the release point: the gap to DBC's start
         * point {@code (sx, sy, sz)} eased to nothing over {@code blendTicks} ({@link #blendWeight}).
         *
         * @return false when there is nothing to add (not frozen, gap too large, blend over)
         */
        public boolean projectileOffset(float age, float blendTicks, double sx, double sy, double sz, double maxGap,
                                        double[] out) {
            if (!frozen) return false;
            double w = blendWeight(age, blendTicks);
            double gx = x - sx, gy = y - sy, gz = z - sz;
            if (w <= 0 || gx * gx + gy * gy + gz * gz > maxGap * maxGap) return false;
            out[0] = gx * w;
            out[1] = gy * w;
            out[2] = gz * w;
            return true;
        }

        private static double sq(double v) {
            return v * v;
        }
    }
}
