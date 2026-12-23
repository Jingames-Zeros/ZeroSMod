package org.darkoro.zerosmod.dbcvfx;

/**
 * Geometry of DBC attacks as DBC draws them, in the VFX engine's conventions (pure math, no Minecraft classes).
 * <p>
 * VFX rotation: {@code glRotatef(yaw, Y)} then {@code glRotatef(pitch, X)}, local +Z forward. For a direction d:
 * {@code yaw = atan2(dx, dz)}, {@code pitch = -atan2(dy, sqrt(dx*dx + dz*dz))}.
 */
public final class DbcPoseMath {

    private DbcPoseMath() {}

    /** VFX yaw of a direction (degrees). */
    public static float yawOf(double dx, double dz) {
        return (float) Math.toDegrees(Math.atan2(dx, dz));
    }

    /** VFX pitch of a direction (degrees). */
    public static float pitchOf(double dx, double dy, double dz) {
        return (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
    }

    /** Unit vector of the VFX local +Z axis for a yaw/pitch (inverse of {@link #yawOf}/{@link #pitchOf}). */
    public static void forward(float yawDeg, float pitchDeg, double[] out) {
        double y = Math.toRadians(yawDeg);
        double p = Math.toRadians(pitchDeg);
        out[0] = Math.cos(p) * Math.sin(y);
        out[1] = -Math.sin(p);
        out[2] = Math.cos(p) * Math.cos(y);
    }

    /** How DBC's 2D renderer places the drawing of a ki attack kind. */
    public enum Shape {
        /** Wave, laser, spiral: a cap at each end of a beam along the attack's rotation. */
        BEAM,
        /** Blast, large blast, barrage, shield, explosion: one camera-facing ball. */
        BALL,
        /** Kienzan: a stack of quads. */
        DISK
    }

    /**
     * Forward and up axes of DBC's attack frame ({@code glRotate}: Y by {@code yaw - 180}, X by {@code pitch}, X by
     * 180, then X by 90 in {@code render_2d}), from the attack's rotation in the arrow convention
     * ({@code yaw = atan2(mx, mz)}, {@code pitch = atan2(my, horizontal)}). Local +Y of the 2D drawing is
     * {@code fwd}, local +Z is {@code up}; the 3D models use the same forward axis.
     */
    public static void attackAxes(float yawDeg, float pitchDeg, double[] fwd, double[] up) {
        double y = Math.toRadians(yawDeg);
        double p = Math.toRadians(pitchDeg);
        double sy = Math.sin(y), cy = Math.cos(y), sp = Math.sin(p), cp = Math.cos(p);
        fwd[0] = cp * sy;
        fwd[1] = sp;
        fwd[2] = cp * cy;
        up[0] = -sp * sy;
        up[1] = cp;
        up[2] = -sp * cy;
    }

    /**
     * Where DBC draws a ki attack this frame, with the same math as {@code RenderEnergyAttackKi.render_2d/render_3d}.
     * <p>
     * 2D: the drawing is centred on {@code o = r - (pos - start) * 0.5 * ws^2} (with the entity's <em>current</em>
     * position, not the interpolated one) and laid out along the attack's interpolated rotation, not along
     * {@code pos - start}: a ball sits at {@code o + fwd * (dist/2) + up * 0.25}, a beam's front cap at
     * {@code o + fwd * (dist/2 + 1)} and its back cap at {@code o - fwd * (dist/2 + 1)}. When the rotation and the
     * start-to-position direction differ (rotation sent with a byte of precision, spread, redirected starts), the
     * drawing is not at the entity position, so effects must use this point to stay on it.
     * <br>3D: the ball (beam front) is at {@code r}, a beam body reaches {@code dist} back along the rotation.
     *
     * @param r     interpolated render position (renderer argument + camera position)
     * @param pos   current entity position (used by DBC for the centring offset)
     * @param start beam start ({@code strtX/Y/Z} after any redirect)
     * @param dist  {@code entity.dist} as DBC updated it this frame
     * @param ws    {@code entity.waveScale}
     * @param yaw   interpolated rotation yaw, pitch: interpolated rotation pitch (arrow convention)
     * @param scale the renderer's scale argument (only for the disk stack height)
     * @param out   receives {headX, headY, headZ, tailX, tailY, tailZ, originX, originY, originZ, fwdX, fwdY, fwdZ};
     *              for balls and disks head, tail and origin are the same point
     */
    public static void kiGeometry(boolean is3d, Shape shape, double[] r, double[] pos, double[] start, double dist,
                                  float ws, float yaw, float pitch, float scale, double[] out) {
        double yr = Math.toRadians(yaw), pr = Math.toRadians(pitch);
        double syw = Math.sin(yr), cyw = Math.cos(yr), sp = Math.sin(pr), cp = Math.cos(pr);
        double f0 = cp * syw, f1 = sp, f2 = cp * cyw;
        double u0 = -sp * syw, u1 = cp, u2 = -sp * cyw;
        double hx, hy, hz, tx, ty, tz, ox, oy, oz;
        if (is3d) {
            hx = r[0];
            hy = r[1];
            hz = r[2];
            if (shape == Shape.BEAM) {
                tx = hx - f0 * dist;
                ty = hy - f1 * dist;
                tz = hz - f2 * dist;
            } else {
                tx = hx;
                ty = hy;
                tz = hz;
            }
            ox = tx;
            oy = ty;
            oz = tz;
        } else {
            double k = 0.5 * ws * ws;
            double cx = r[0] - (pos[0] - start[0]) * k;
            double cy = r[1] - (pos[1] - start[1]) * k;
            double cz = r[2] - (pos[2] - start[2]) * k;
            double half = dist * 0.5;
            if (shape == Shape.BEAM) {
                double cap = half + 1.0;
                hx = cx + f0 * cap;
                hy = cy + f1 * cap;
                hz = cz + f2 * cap;
                tx = cx - f0 * half;
                ty = cy - f1 * half;
                tz = cz - f2 * half;
                ox = cx - f0 * cap;
                oy = cy - f1 * cap;
                oz = cz - f2 * cap;
            } else {
                // rendermode 2 and the disk stack: translate (0, dist/2 + 1, 0), (0, -1, 0) and (0, 0, 0.25 [+ j * 0.01])
                double lift = shape == Shape.DISK ? 0.25 + 0.025 * Math.max(0f, scale) : 0.25;
                hx = cx + f0 * half + u0 * lift;
                hy = cy + f1 * half + u1 * lift;
                hz = cz + f2 * half + u2 * lift;
                tx = hx;
                ty = hy;
                tz = hz;
                ox = hx;
                oy = hy;
                oz = hz;
            }
        }
        out[0] = hx;
        out[1] = hy;
        out[2] = hz;
        out[3] = tx;
        out[4] = ty;
        out[5] = tz;
        out[6] = ox;
        out[7] = oy;
        out[8] = oz;
        out[9] = f0;
        out[10] = f1;
        out[11] = f2;
    }

    /**
     * Half size of the quad DBC draws for a 2D charge ball: {@code render_scale * scale * 0.5}, times 0.5 for blast,
     * laser and spiral and 0.25 for barrage ({@code RenderEnergyAttackKiCharge.setVisuals}).
     *
     * @param type        charge type 0..8 (same table as ki attacks)
     * @param scale       the renderer's scale argument (grows with the charge)
     * @param renderScale {@code EntityEng.render_scale} (ramps from 0 to 2 when the ball appears)
     */
    public static float chargeSize2d(int type, float scale, float renderScale) {
        float s = renderScale * scale * 0.5f;
        if (type == 1 || type == 3 || type == 4) s *= 0.5f;
        else if (type == 6) s *= 0.25f;
        return s;
    }

    /**
     * Scale DBC gives the 3D charge model ({@code RenderEnergyAttackKiCharge.render_3d}); 0 when DBC draws nothing
     * (barrage). The ball model is about 0.625 of that in radius.
     */
    public static float chargeSize3d(int type, float scale, float userHeight, boolean bigParticle) {
        switch (type) {
            case 0: return scale / 2f;
            case 1: return Math.min(scale / 2f, 0.5f);
            case 2: return scale;
            case 3:
            case 4: return scale / 4f;
            case 5: return bigParticle ? scale * 6f : scale;
            case 7:
            case 8: return (scale + 0.5f) * 4f * userHeight / 2f;
            default: return 0f;
        }
    }

    /**
     * Local offset {x, y, z} of the 3D charge model before DBC's 180 degree roll (see {@link #chargeOffset}), and
     * whether it turns with the player's yaw and pitch (index 3: 0 none, 1 yaw only, 2 yaw and pitch).
     */
    public static void chargeLocal3d(int type, float size3d, float userWidth, float userHeight, double[] out) {
        double u = -userHeight * 0.8;
        out[0] = 0;
        out[1] = u;
        out[2] = 0;
        out[3] = 0;
        switch (type) {
            case 0:
                out[2] = userWidth + 1.0;
                out[3] = 2;
                break;
            case 1:
            case 3:
            case 4:
                out[0] = 0.2;
                out[2] = userWidth + 1.0;
                out[3] = 2;
                break;
            case 2:
                out[0] = userWidth / 1.2;
                out[1] = u - userHeight * 0.7;
                out[3] = 1;
                break;
            case 5:
                out[1] = u - userHeight - size3d;
                break;
            case 7:
            case 8:
                out[1] = u + userHeight / 4.0;
                break;
            default:
                break;
        }
    }

    /**
     * Normalises {@code (dx, dy, dz)} into {@code out}.
     * @return false (and {@code out} untouched) when the vector is too short to have a direction
     */
    public static boolean normalize(double dx, double dy, double dz, double[] out) {
        double l = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (l < 1.0e-4) return false;
        out[0] = dx / l;
        out[1] = dy / l;
        out[2] = dz / l;
        return true;
    }

    /**
     * World offset of the charge ball from the charging player's feet, from the local offsets DBC passes to
     * {@code RenderEnergyAttackKiCharge.render_2d} ({@code x} side, {@code y} height, {@code z} forward).
     * DBC flips X and Y (180 degree roll) and, for most types, turns the offset by the player's yaw and pitch.
     *
     * @param rotate true for the types DBC turns with the player's look (all but large blast, shield, explosion)
     * @param out    receives the world offset {x, y, z}
     */
    public static void chargeOffset(double x, double y, double z, boolean rotate, float yawDeg, float pitchDeg,
                                    double[] out) {
        double qx, qy, qz;
        if (rotate) {
            double t = Math.toRadians(yawDeg);
            double p = Math.toRadians(pitchDeg);
            // R_Y(yaw) * R_X(-pitch) * (x, 0, z)
            double vx = x;
            double vy = z * Math.sin(p);
            double vz = z * Math.cos(p);
            qx = vx * Math.cos(t) + vz * Math.sin(t);
            qy = y + vy;
            qz = -vx * Math.sin(t) + vz * Math.cos(t);
        } else {
            qx = x;
            qy = y;
            qz = z;
        }
        out[0] = -qx;
        out[1] = -qy;
        out[2] = qz;
    }

    /** Charge progress 0..1 (DBC grows the ball to full size over 100 ticks). */
    public static float chargeProgress(float ageTicks) {
        return Math.max(0f, Math.min(1f, ageTicks / 100f));
    }

    /** Palette lookup with a bound check (npcdbc writes nearest-palette indices; never index out of range). */
    public static int palette(int[] palette, int index) {
        if (palette == null || palette.length == 0) return 0xFFFFFF;
        return palette[index >= 0 && index < palette.length ? index : 0];
    }
}
