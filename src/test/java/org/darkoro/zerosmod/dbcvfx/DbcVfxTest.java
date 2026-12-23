package org.darkoro.zerosmod.dbcvfx;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.darkoro.zerosmod.dbcvfx.DbcVfxConfig.Anchor;
import org.darkoro.zerosmod.dbcvfx.DbcVfxConfig.KindRule;
import org.darkoro.zerosmod.dbcvfx.DbcVfxConfig.Mode;
import org.darkoro.zerosmod.dbcvfx.DbcVfxConfig.ModeBlock;
import org.darkoro.zerosmod.dbcvfx.DbcVfxConfig.Orient;
import org.darkoro.zerosmod.vfx.client.VFXSettings;
import org.darkoro.zerosmod.vfx.client.vfx.VFXBlueprint;
import org.darkoro.zerosmod.vfx.client.vfx.VFXClientBlueprintCompiler;
import org.darkoro.zerosmod.vfx.client.vfx.VFXComponent;
import org.darkoro.zerosmod.vfx.client.vfx.VFXTint;
import org.darkoro.zerosmod.vfx.schematic.VFXEffectSources;
import org.darkoro.zerosmod.vfx.schematic.VFXSchematicRegistry;

/**
 * DBC visuals: mapping parsing and merging, client lowering, the safety filter (no camera shake or entity-moving
 * components), the bundled effects, the pose math and the sync packet. No Minecraft runtime needed.
 */
public final class DbcVfxTest {

    private static final List<String> passed = new ArrayList<>();

    public static void main(String[] args) {
        int n = runAll();
        System.out.println("=== " + n + " DBC VFX tests passed ===");
    }

    public static int runAll() {
        passed.clear();
        run("bundledMappingParsesCleanly", DbcVfxTest::bundledMappingParsesCleanly);
        run("inheritCopiesThenOverrides", DbcVfxTest::inheritCopiesThenOverrides);
        run("wildcardAndSpecificKeys", DbcVfxTest::wildcardAndSpecificKeys);
        run("destroyerBlocksOverrideEffects", DbcVfxTest::destroyerBlocksOverrideEffects);
        run("invalidEntriesAreReportedAndSafe", DbcVfxTest::invalidEntriesAreReportedAndSafe);
        run("inheritanceLoopIsReported", DbcVfxTest::inheritanceLoopIsReported);
        run("brokenJsonDisablesEverything", DbcVfxTest::brokenJsonDisablesEverything);
        run("replaceWithoutEffectsFallsBack", DbcVfxTest::replaceWithoutEffectsFallsBack);
        run("clientCanOnlyLower", DbcVfxTest::clientCanOnlyLower);
        run("clientKindModesParse", DbcVfxTest::clientKindModesParse);
        run("clientCapsTakeTheMinimum", DbcVfxTest::clientCapsTakeTheMinimum);
        run("safetyFilterStripsShakeAndEntityMovers", DbcVfxTest::safetyFilterStripsShakeAndEntityMovers);
        run("bundledDbcEffectsAreSafeAndCompile", DbcVfxTest::bundledDbcEffectsAreSafeAndCompile);
        run("poseMathMatchesDbc", DbcVfxTest::poseMathMatchesDbc);
        run("chargeOffsetFollowsTheLook", DbcVfxTest::chargeOffsetFollowsTheLook);
        run("kindTables", DbcVfxTest::kindTables);
        run("syncPacketRoundTrip", DbcVfxTest::syncPacketRoundTrip);
        run("uneditedOldDefaultsAreRecognised", DbcVfxTest::uneditedOldDefaultsAreRecognised);
        run("frontAnchorIsAheadAtChestHeight", DbcVfxTest::frontAnchorIsAheadAtChestHeight);
        run("frontAnchorScalesAndClearsTheBall", DbcVfxTest::frontAnchorScalesAndClearsTheBall);
        run("anchorOffsetsTurnWithTheBody", DbcVfxTest::anchorOffsetsTurnWithTheBody);
        run("handAnchorsFollowTheCastingPose", DbcVfxTest::handAnchorsFollowTheCastingPose);
        run("chargeAnchorConfig", DbcVfxTest::chargeAnchorConfig);
        run("releaseBlendAndBeamFollow", DbcVfxTest::releaseBlendAndBeamFollow);
        run("releasePointStaysWhenTheCasterMoves", DbcVfxTest::releasePointStaysWhenTheCasterMoves);
        run("terrainContactOnFlatGround", DbcVfxTest::terrainContactOnFlatGround);
        run("terrainContactFollowsSteps", DbcVfxTest::terrainContactFollowsSteps);
        run("terrainImpactsAreThrottled", DbcVfxTest::terrainImpactsAreThrottled);
        run("terrainEntriesParse", DbcVfxTest::terrainEntriesParse);
        run("shieldAndDomeMatchDbcSize", DbcVfxTest::shieldAndDomeMatchDbcSize);
        run("kiShieldComponentsSetEveryParameter", DbcVfxTest::kiShieldComponentsSetEveryParameter);
        run("kiNovaComponentsSetEveryParameter", DbcVfxTest::kiNovaComponentsSetEveryParameter);
        run("kiPillarAndArcsSetEveryParameter", DbcVfxTest::kiPillarAndArcsSetEveryParameter);
        run("explosionWavesPulseOverTheLife", DbcVfxTest::explosionWavesPulseOverTheLife);
        run("videoSettingsTogglePersistsAndUpdatesOptions", DbcVfxTest::videoSettingsTogglePersistsAndUpdatesOptions);
        run("outdatedServerMappingIsUpgradedOnTheClient", DbcVfxTest::outdatedServerMappingIsUpgradedOnTheClient);
        run("overlayOfEarlierBuildsReadsAsReplace", DbcVfxTest::overlayOfEarlierBuildsReadsAsReplace);
        return passed.size();
    }

    private interface Body {
        void run() throws Exception;
    }

    private static void run(String name, Body body) {
        try {
            body.run();
        } catch (Throwable t) {
            throw new AssertionError("[FAIL] " + name + ": " + t, t);
        }
        passed.add(name);
        System.out.println("[PASS] " + name);
    }

    static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    static void near(double expected, double actual, double eps, String message) {
        if (Math.abs(expected - actual) > eps) {
            throw new AssertionError(message + " (expected " + expected + ", found " + actual + ")");
        }
    }

    // ------------------------------------------------------------------

    private static DbcCastAnchor.Caster caster(float yaw, float pitch, double height, double scale) {
        return new DbcCastAnchor.Caster().set(10, 64, -5, yaw, pitch, yaw, yaw, height, scale, 0);
    }

    /** CustomNPC+-style front anchor: one block along the (interpolated) look, at 0.7 of the body. */
    static void frontAnchorIsAheadAtChestHeight() {
        double[] out = new double[3];
        DbcCastAnchor.DEFAULT.locate(caster(0f, 0f, 1.8, 1), 0, out);
        near(10, out[0], 1e-9, "x");
        near(64 + 1.26, out[1], 1e-9, "0.7 of 1.8 above the feet");
        near(-4, out[2], 1e-9, "one block ahead (yaw 0 faces +Z)");
        DbcCastAnchor.DEFAULT.locate(caster(90f, 0f, 1.8, 1), 0, out);
        near(9, out[0], 1e-9, "yaw 90 faces -X");
        near(-5, out[2], 1e-9, "z");
        DbcCastAnchor.DEFAULT.locate(caster(0f, 90f, 1.8, 1), 0, out);
        near(64 + 0.26, out[1], 1e-9, "looking down moves it down");
        DbcCastAnchor.DEFAULT.locate(caster(0f, -30f, 1.8, 1), 0, out);
        near(64 + 1.26 + 0.5, out[1], 1e-9, "looking up moves it up");
        near(-5 + Math.cos(Math.toRadians(30)), out[2], 1e-9, "and less forward");
        // The local player (posY at the eyes, yOffset 1.62) and remote players (posY at the feet) both give their feet
        DbcCastAnchor.Caster local = caster(0f, 0f, 1.8, 1);
        double eyePosY = 64 + 1.62, yOffset = 1.62;
        local.feetY = eyePosY - yOffset;
        double[] local2 = new double[3];
        DbcCastAnchor.DEFAULT.locate(local, 0, local2);
        near(64 + 1.26, local2[1], 1e-9, "no 1.62 block error for the local player");
        check(!DbcCastAnchor.ORIGINAL.moves() && DbcCastAnchor.DEFAULT.moves(), "dbc keeps DBC's point");
    }

    /** Bigger bodies push the anchor out and up; a big ball is pushed out by its radius and kept above the feet. */
    static void frontAnchorScalesAndClearsTheBall() {
        double[] out = new double[3];
        DbcCastAnchor.DEFAULT.locate(caster(0f, 0f, 1.8 * 2, 2), 0, out);
        near(-3, out[2], 1e-9, "two blocks ahead for a double-size body");
        near(64 + 2.52, out[1], 1e-9, "0.7 of the rendered body height");
        DbcCastAnchor.DEFAULT.locate(caster(0f, 0f, 1.8, 1), 0.75, out);
        near(-5 + 1 + 0.75 * 0.75, out[2], 1e-9, "pushed out by 3/4 of the ball radius");
        DbcCastAnchor.DEFAULT.locate(caster(0f, 0f, 1.8, 1), 3, out);
        near(64 + 1.26, out[1], 1e-9, "a large ball stays on the look line (no lift off the ground)");
        near(-5 + 2 * 3, out[2], 1e-9, "and is pushed out to two radii, so the camera stays outside it");
        check(DbcCastAnchor.DEFAULT.viewPush(0.75, 1) == 0, "a normal ball gets no view push");
        near(2 * 3 - 1 - 0.75 * 3, DbcCastAnchor.DEFAULT.viewPush(3, 1), 1e-9, "view push of a big ball");
        for (float pitch : new float[] {30f, 60f, 90f}) {
            // Looking down, the ball follows the look (into the ground), never back into the caster's face
            DbcCastAnchor.DEFAULT.locate(caster(0f, pitch, 1.8, 1), 3, out);
            double pr = Math.toRadians(pitch);
            near(64 + 1.26 - Math.sin(pr) * 6, out[1], 1e-9, "pitch " + pitch + ": height on the look line");
            near(-5 + Math.cos(pr) * 6, out[2], 1e-9, "pitch " + pitch + ": ahead on the look line");
            double ex = out[0] - 10, ey = out[1] - (64 + 1.62), ez = out[2] + 5;
            check(Math.sqrt(ex * ex + ey * ey + ez * ez) > 3, "pitch " + pitch + ": eyes outside the ball");
        }
        DbcCastAnchor noView = new DbcCastAnchor(DbcCastAnchor.Point.FRONT, 1, 0.7, 0, 0, 0, 0.75, 0);
        noView.locate(caster(0f, 0f, 1.8, 1), 3, out);
        near(-5 + 1 + 0.75 * 3, out[2], 1e-9, "view 0: clearance only");
        check(DbcCastAnchor.overHeadMinY(64, 1.8, 1, 0.3) < 64 + 2.5, "a small large blast is not lifted");
        near(64 + 1.62 + 4 + 0.35, DbcCastAnchor.overHeadMinY(64, 1.8, 1, 4), 1e-9, "a big one clears the eyes");
        DbcCastAnchor center = new DbcCastAnchor(DbcCastAnchor.Point.CENTER, 0, 0.5, 0, 0, 0, 1);
        center.locate(caster(45f, 30f, 1.8, 1), 2, out);
        near(10, out[0], 1e-9, "center ignores the look");
        near(64.9, out[1], 1e-9, "half the body");
    }

    static void anchorOffsetsTurnWithTheBody() {
        double[] out = new double[3];
        DbcCastAnchor right = new DbcCastAnchor(DbcCastAnchor.Point.FRONT, 1, 0.7, 1, 0.5, 0, 0);
        right.locate(caster(0f, 0f, 1.8, 1), 0, out);
        near(9, out[0], 1e-9, "facing +Z, right is -X");
        near(64 + 1.76, out[1], 1e-9, "up");
        DbcCastAnchor.Caster c = caster(0f, 0f, 1.8, 2);
        c.bodyYaw = 90f;
        right.locate(c, 0, out);
        near(10, out[0], 1e-9, "body facing -X: right is -Z (x unchanged)");
        near(-5 + 2 - 2, out[2], 1e-9, "offset scaled with the body and turned by the body yaw");
    }

    /** Hand anchors come from JRMCore's casting pose: Kamehameha hands together ahead, blast arm right, disk raised. */
    static void handAnchorsFollowTheCastingPose() {
        double[] r = new double[3], l = new double[3];
        DbcCastAnchor.Caster c = new DbcCastAnchor.Caster().set(0, 64, 0, 0f, 0f, 0f, 0f, 1.8, 1, 1); // wave
        DbcCastAnchor.palm(c, true, r);
        DbcCastAnchor.palm(c, false, l);
        check(Math.abs(r[0] - l[0]) < 0.1 && Math.abs(r[2] - l[2]) < 0.05, "wave: hands together");
        check(r[2] > 0.4 && r[2] < 0.8, "wave: hands ahead of the chest: " + r[2]);
        check(r[1] > 64 + 1.2 && r[1] < 64 + 1.5, "wave: at shoulder height: " + r[1]);
        c.animKiShoot = 2; // blast: the right arm points
        DbcCastAnchor.palm(c, true, r);
        DbcCastAnchor.palm(c, false, l);
        check(r[0] < -0.15 && r[2] > 0.5, "blast: right hand ahead on the right: " + r[0] + ", " + r[2]);
        check(l[2] < 0.2 && l[1] < 64 + 1.0, "blast: left arm hangs");
        c.pitch = 40f;
        double[] down = new double[3];
        DbcCastAnchor.palm(c, true, down);
        check(down[1] < r[1] - 0.2, "the pointing arm follows the pitch");
        c.pitch = 0f;
        c.animKiShoot = 3; // disk: the right arm raised
        DbcCastAnchor.palm(c, true, r);
        check(r[1] > 64 + 1.9, "disk: hand above the head: " + r[1]);
        c.bodyYaw = 90f;
        c.yaw = 90f;
        c.headYaw = 90f;
        c.animKiShoot = 2;
        DbcCastAnchor.palm(c, true, r);
        check(r[0] < -0.5 && r[2] < -0.15, "turned body: hand ahead (-X) on the right (-Z): " + r[0] + ", " + r[2]);
        // The anchor adds distance and clearance along the look
        DbcCastAnchor hand = new DbcCastAnchor(DbcCastAnchor.Point.RIGHT_HAND, 0.25, 0.7, 0, 0, 0, 1, 0);
        double[] a = new double[3];
        hand.locate(c, 0.5, a);
        near(r[0] - 0.75, a[0], 1e-9, "palm plus 0.75 along the look");
    }

    static void chargeAnchorConfig() {
        DbcVfxConfig c = DbcVfxConfig.builtin();
        DbcCastAnchor wave = c.rule(DbcKind.CHARGE_WAVE).chargeAnchor;
        check(wave.point == DbcCastAnchor.Point.FRONT && wave.distance == 1.0 && wave.height == 0.7
            && wave.clearance == 0.75, "bundled: front " + wave);
        // DBC holds the large blast over the head: the bundled mapping keeps it there
        check(!c.rule(DbcKind.CHARGE_LARGE_BLAST).chargeAnchor.moves(), "large blast stays over the head");
        check(c.rule(DbcKind.CHARGE_LARGE_BLAST).mode == Mode.REPLACE, "large blast keeps the inherited mode");
        check(!c.rule(DbcKind.CHARGE_SHIELD).chargeAnchor.moves() && !c.rule(DbcKind.CHARGE_EXPLOSION).chargeAnchor.moves(),
            "shield and burst stay around the body");
        // DBC holds the Kienzan over the raised hand: the charge is the disk itself, where DBC draws it
        check(!c.rule(DbcKind.CHARGE_DISK).chargeAnchor.moves()
            && c.rule(DbcKind.CHARGE_DISK).block(Mode.REPLACE, false).effects.get(0).effect.equals("zs_dbc:charge_disk")
            && c.rule(DbcKind.CHARGE_DISK).block(Mode.REPLACE, false).effects.get(0).orient == Orient.NONE,
            "the disk charge is a flat disk at DBC's point");
        check(c.rule(DbcKind.CHARGE_SHIELD).mode == Mode.REPLACE, "shield charge replaces DBC's blinding disc by default");
        check(c.rule(DbcKind.CHARGE_EXPLOSION).mode == Mode.REPLACE, "explosion charge replaces DBC's disc by default");

        DbcVfxConfig custom = DbcVfxConfig.parse("{\"kinds\":{"
            + "\"charge.*\":{\"mode\":\"replace\",\"chargeAnchor\":\"left_hand\",\"replace\":{\"effects\":[{\"effect\":\"a\"}]}},"
            + "\"charge.wave\":{\"inherit\":\"charge.*\",\"chargeAnchor\":{\"point\":\"front\",\"distance\":1.5,"
            + "\"offset\":[0.2,-0.1,0.3]}},"
            + "\"charge.disk\":{\"inherit\":\"charge.*\",\"chargeAnchor\":{\"point\":\"elbow\",\"height\":\"x\","
            + "\"offset\":[1,2]}},"
            + "\"ki.wave\":{\"mode\":\"off\",\"chargeAnchor\":\"front\"}}}");
        DbcCastAnchor w = custom.rule(DbcKind.CHARGE_WAVE).chargeAnchor;
        check(w.point == DbcCastAnchor.Point.FRONT && w.distance == 1.5 && w.height == 0.7, "object form " + w);
        check(w.offRight == 0.2 && w.offUp == -0.1 && w.offForward == 0.3, "offset [right, up, forward]");
        check(custom.rule(DbcKind.CHARGE_BLAST).chargeAnchor.point == DbcCastAnchor.Point.LEFT_HAND, "string form");
        check(custom.rule(DbcKind.CHARGE_BLAST).chargeAnchor.distance == 0.0, "hand: no default distance");
        check(custom.rule(DbcKind.CHARGE_SHIELD).chargeAnchor.point == DbcCastAnchor.Point.LEFT_HAND,
            "a wildcard applies to the shield too when the file says so");
        DbcCastAnchor d = custom.rule(DbcKind.CHARGE_DISK).chargeAnchor;
        String all = custom.problems().toString();
        check(all.contains("elbow") && all.contains("height") && all.contains("offset"), "mistakes reported: " + all);
        check(d.height == 0.7 && d.offRight == 0, "and fall back: " + d);
        check(all.contains("ki.wave.chargeAnchor"), "an anchor on a ki kind is reported: " + all);
        check(DbcCastAnchor.Point.parse(" Right-Hand ") == DbcCastAnchor.Point.RIGHT_HAND
            && DbcCastAnchor.Point.parse("centre") == DbcCastAnchor.Point.CENTER, "point names");
        check(DbcVfxConfig.parse("{}").rule(DbcKind.CHARGE_WAVE).chargeAnchor == DbcCastAnchor.DEFAULT,
            "no key: front by default");
    }

    static void releaseBlendAndBeamFollow() {
        near(1, DbcCastAnchor.blendWeight(0f, 4f), 1e-9, "leaves from the anchor");
        near(0.5, DbcCastAnchor.blendWeight(2f, 4f), 1e-9, "half way");
        near(0, DbcCastAnchor.blendWeight(4f, 4f), 1e-9, "on its real flight line after the blend");
        double prev = 2;
        for (float t = 0; t <= 4f; t += 0.25f) {
            double w = DbcCastAnchor.blendWeight(t, 4f);
            check(w <= prev, "monotonic");
            prev = w;
        }
        near(1, DbcCastAnchor.followWeight(1.0, 3, 6), 1e-9, "a release point near DBC's start is kept");
        near(0, DbcCastAnchor.followWeight(7.0, 3, 6), 1e-9, "a far one is let go");
        near(0.5, DbcCastAnchor.followWeight(4.5, 3, 6), 1e-9, "smoothly");
        near(-170f, DbcCastAnchor.wrap(DbcCastAnchor.lerpAngle(170f, -170f, 1f)), 1e-4, "angles");
        near(180f, DbcCastAnchor.lerpAngle(170f, -170f, 0.5f), 1e-4, "interpolate the short way (not through 0)");
    }

    /**
     * The anchor follows the caster only while it charges: the start of a fired beam (and the blend of a fresh
     * projectile) is the anchor at release, frozen in the world, whatever the caster does afterwards.
     */
    static void releasePointStaysWhenTheCasterMoves() {
        // A 2D beam fired along +X from DBC's start (10, 65, 10); the caster's anchor at release is 1.2 blocks behind
        double[] start = {10, 65, 10};
        double ax = 8.8, ay = 64.9, az = 10.1;
        DbcCastAnchor.ReleasePoint rp = new DbcCastAnchor.ReleasePoint();
        check(!rp.decided() && !rp.frozen(), "nothing before the first pose");
        check(rp.offer(0.4f, ax, ay, az, 3f), "a fresh attack freezes the anchor");
        double[] geo = new double[12];
        for (int tick = 0; tick <= 40; tick++) {
            // The caster walks sideways (+Z) 0.4 blocks per tick and the binding keeps offering its live anchor
            double side = 0.4 * tick;
            check(rp.offer(0.4f + tick, ax, ay, az + side, 3f), "stays frozen");
            double dist = Math.min(30, 2 + tick);
            double[] pos = {start[0] + dist, start[1], start[2]};
            DbcPoseMath.kiGeometry(false, DbcPoseMath.Shape.BEAM, pos, pos, start, dist, 1f, 90f, 0f, 1.5f, geo);
            rp.applyToBeam(geo, 3, 6);
            near(ax, geo[3], 1e-9, "tail x at tick " + tick);
            near(ay, geo[4], 1e-9, "tail y at tick " + tick);
            near(az, geo[5], 1e-9, "tail z stays where it was fired at tick " + tick + " (caster " + side + " blocks away)");
            near(az, geo[8], 1e-9, "origin z stays at tick " + tick);
            double l = Math.sqrt(geo[9] * geo[9] + geo[10] * geo[10] + geo[11] * geo[11]);
            near(1, l, 1e-9, "forward stays a unit vector");
            check(geo[9] > 0.99, "and points from the release point to the head");
        }

        // A projectile blends from the frozen point, not from where the caster is now
        double[] off = new double[3];
        check(rp.projectileOffset(0f, 4f, start[0], start[1], start[2], 6.0, off), "blend at release");
        near(ax - start[0], off[0], 1e-9, "from the release point");
        near(az - start[2], off[2], 1e-9, "from the release point (z)");
        check(rp.projectileOffset(2f, 4f, start[0], start[1], start[2], 6.0, off), "half way");
        near((az - start[2]) * 0.5, off[2], 1e-9, "eased");
        check(!rp.projectileOffset(4f, 4f, start[0], start[1], start[2], 6.0, off), "on its own line after the blend");

        // First seen late (came into view, caster unknown until then): DBC's own start is kept
        DbcCastAnchor.ReleasePoint late = new DbcCastAnchor.ReleasePoint();
        check(!late.offer(12f, ax, ay, az, 3f) && late.decided(), "an old attack is not frozen");
        check(!late.offer(13f, ax, ay, az, 3f), "and never later");
        double[] pos = {start[0] + 8, start[1], start[2]};
        DbcPoseMath.kiGeometry(false, DbcPoseMath.Shape.BEAM, pos, pos, start, 8, 1f, 90f, 0f, 1.5f, geo);
        double tail = geo[3];
        late.applyToBeam(geo, 3, 6);
        near(tail, geo[3], 1e-12, "unchanged geometry");
        DbcCastAnchor.ReleasePoint unknown = new DbcCastAnchor.ReleasePoint();
        unknown.expire(1f, 3f);
        check(!unknown.decided(), "caster unknown on the first frame: decided later");
        check(unknown.offer(2f, ax, ay, az, 3f), "and frozen once it is known while still fresh");
        DbcCastAnchor.ReleasePoint never = new DbcCastAnchor.ReleasePoint();
        never.expire(4f, 3f);
        check(never.decided() && !never.offer(4.5f, ax, ay, az, 3f), "caster unknown until it is old: never frozen");
    }

    /** A server file written by an earlier build and never edited is replaced by the new default; edits are kept. */
    static void uneditedOldDefaultsAreRecognised() throws Exception {
        String old = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(
            "src/main/resources/assets/zerosmod/dbcvfx/previous/dbc_vfx_1.json")), java.nio.charset.StandardCharsets.UTF_8);
        check(DbcVfxConfig.isUnmodifiedPreviousDefault(old), "previous default recognised");
        String compact = new com.google.gson.JsonParser().parse(old).toString();
        check(DbcVfxConfig.isUnmodifiedPreviousDefault(compact), "formatting does not matter");
        check(!DbcVfxConfig.isUnmodifiedPreviousDefault(old.replace("\"maxAttacks\": 32", "\"maxAttacks\": 20")),
            "an edited file is kept");
        check(!DbcVfxConfig.isUnmodifiedPreviousDefault(DbcVfxConfig.readDefaultText()), "the current default is not old");
        check(!DbcVfxConfig.isUnmodifiedPreviousDefault("{ broken"), "broken JSON is kept");
        String older = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(
            "src/main/resources/assets/zerosmod/dbcvfx/previous/dbc_vfx_2.json")), java.nio.charset.StandardCharsets.UTF_8);
        check(DbcVfxConfig.isUnmodifiedPreviousDefault(older), "the default before the charge anchor is upgraded");
        // Every earlier bundled default is upgraded, including the ones with the front anchor for the large blast
        for (int i = 0; i <= 14; i++) {
            String prev = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(
                "src/main/resources/assets/zerosmod/dbcvfx/previous/dbc_vfx_" + i + ".json")), java.nio.charset.StandardCharsets.UTF_8);
            check(DbcVfxConfig.isUnmodifiedPreviousDefault(prev), "previous default " + i + " is upgraded");
            DbcVfxConfig parsed = DbcVfxConfig.parse(prev);
            check(parsed.problems().isEmpty(), "previous default " + i + " still parses cleanly: " + parsed.problems());
        }
        check(!DbcVfxConfig.isUnmodifiedPreviousDefault(DbcVfxConfig.readDefaultText()), "the current default is not old");
        DbcVfxConfig now = DbcVfxConfig.builtin();
        check(now.rule(DbcKind.KI_SPIRAL).block(Mode.REPLACE, false).effects.get(0).effect.equals("zs_dbc:spiral_body"),
            "the spiral has its own look");
        check(now.rule(DbcKind.KI_LASER).block(Mode.REPLACE, true).effects.get(0).effect.equals("zs_dbc:beam_body")
            && now.rule(DbcKind.KI_SPIRAL).block(Mode.REPLACE, true).effects.get(0).effect.equals("zs_dbc:spiral_body"),
            "destroyer lasers and spirals keep their own look (not the inherited wave)");
    }

    static void bundledMappingParsesCleanly() {
        DbcVfxConfig c = DbcVfxConfig.builtin();
        check(c.problems().isEmpty(), "bundled mapping has no problems: " + c.problems());
        check(c.enabled && c.maxAttacks == 32 && c.maxDistance == 96f, "header");
        for (DbcKind k : DbcKind.values()) {
            KindRule r = c.rule(k);
            boolean defaultOff = k.family == DbcKind.Family.JUTSU || k == DbcKind.EXPL_JUTSU || k == DbcKind.EXPL_HAND;
            // Every other kind is drawn by the effects instead of DBC (there is no overlay mode)
            Mode expected = defaultOff ? Mode.OFF : Mode.REPLACE;
            check(r.mode == expected, k.key + " default mode: " + r.mode);
            check(r.usableMode(r.mode, false) == expected && r.usableMode(r.mode, true) == expected,
                k.key + " has replace effects, destroyer ones too");
        }
        // Every referenced effect ships in the jar
        Set<String> ids = new HashSet<>();
        for (VFXEffectSources.Source s : VFXEffectSources.builtin()) ids.add(s.effectId());
        for (String ref : c.referencedEffects()) check(ids.contains(ref), "effect " + ref + " is bundled");
        // and no bundled DBC effect is left unused
        for (String id : ids) {
            if (id.startsWith("zs_dbc:") && !id.startsWith("zs_dbc:lib_")) {
                check(c.referencedEffects().contains(id), id + " is used by the mapping");
            }
        }
        check(!DbcVfxConfig.readDefaultText().contains("overlay") && !DbcVfxConfig.readDefaultText().contains("glowCapture"),
            "the bundled mapping has no overlay blocks");
    }

    static void inheritCopiesThenOverrides() {
        DbcVfxConfig c = DbcVfxConfig.builtin();
        KindRule wave = c.rule(DbcKind.KI_WAVE);
        KindRule laser = c.rule(DbcKind.KI_LASER);
        near(0.5, laser.size2d, 1e-6, "laser keeps its own size");
        near(1.0, wave.size2d, 1e-6, "wave size");
        check(laser.block(Mode.REPLACE, false).suppressOriginalParticles == wave.block(Mode.REPLACE, false).suppressOriginalParticles
            && !laser.block(Mode.REPLACE, false).effects.get(0).effect.equals(wave.block(Mode.REPLACE, false).effects.get(0).effect),
            "laser inherits the wave and overrides its effects");
        KindRule jutsu = c.rule(DbcKind.JUTSU_WAVE);
        check(jutsu.mode == Mode.OFF && jutsu.block(Mode.REPLACE, false) != null, "jutsu inherits effects but stays off");
    }

    static void wildcardAndSpecificKeys() {
        DbcVfxConfig c = DbcVfxConfig.parse("{\"kinds\":{"
            + "\"charge.*\":{\"mode\":\"replace\",\"replace\":{\"effects\":[{\"effect\":\"a\"}]}},"
            + "\"charge.large_blast\":{\"mode\":\"off\",\"replace\":{\"effects\":[{\"effect\":\"b\"}]}}}}");
        check(c.problems().isEmpty(), "clean: " + c.problems());
        check(c.rule(DbcKind.CHARGE_WAVE).mode == Mode.REPLACE, "wildcard applies");
        check(c.rule(DbcKind.CHARGE_WAVE).block(Mode.REPLACE, false).effects.get(0).anchor == Anchor.OWNER,
            "charge effects default to the owner anchor");
        check(c.rule(DbcKind.CHARGE_LARGE_BLAST).mode == Mode.OFF, "specific key wins");
        check(c.rule(DbcKind.KI_WAVE).mode == Mode.OFF, "kinds without a key are off");
    }

    static void destroyerBlocksOverrideEffects() {
        DbcVfxConfig c = DbcVfxConfig.parse("{\"kinds\":{\"ki.blast\":{\"mode\":\"replace\","
            + "\"replace\":{\"suppressOriginalParticles\":true,\"effects\":[{\"effect\":\"x\",\"anchor\":\"head\"}]},"
            + "\"destroyer\":{\"replace\":{\"effects\":[{\"effect\":\"y\",\"tint\":\"accent\",\"orient\":\"yaw\"}]}}}}}");
        ModeBlock normal = c.rule(DbcKind.KI_BLAST).block(Mode.REPLACE, false);
        ModeBlock hakai = c.rule(DbcKind.KI_BLAST).block(Mode.REPLACE, true);
        check(normal.effects.get(0).effect.equals("x"), "normal block");
        check(hakai.effects.get(0).effect.equals("y"), "destroyer block replaces the effects");
        check(hakai.suppressOriginalParticles, "and inherits the switches it leaves out");
        check(hakai.effects.get(0).tint == VFXTint.ACCENT && hakai.effects.get(0).orient == Orient.YAW, "tint and orient");
        check(normal.effects.get(0).tint == VFXTint.PRIMARY && normal.effects.get(0).orient == Orient.FLIGHT, "defaults");
    }

    static void invalidEntriesAreReportedAndSafe() {
        DbcVfxConfig c = DbcVfxConfig.parse("{\"maxAttacks\":\"many\",\"kinds\":{"
            + "\"ki.wave\":{\"mode\":\"explode\",\"replace\":{\"effects\":[{\"effect\":\"a\",\"anchor\":\"elbow\"},{\"anchor\":\"head\"}]}},"
            + "\"ki.blast\":{\"mode\":\"replace\",\"replace\":{\"effects\":[{\"effect\":\"b\",\"tint\":\"pink\"}]}},"
            + "\"ki.nonsense\":{}}}");
        String all = c.problems().toString();
        check(all.contains("maxAttacks") && all.contains("explode") && all.contains("elbow")
            && all.contains("missing \"effect\"") && all.contains("pink") && all.contains("ki.nonsense"), "all reported: " + all);
        check(c.maxAttacks == 32, "bad number keeps the default");
        check(c.rule(DbcKind.KI_WAVE).mode == Mode.OFF, "unknown mode is off (DBC drawing)");
        check(c.rule(DbcKind.KI_WAVE).block(Mode.REPLACE, false).effects.isEmpty(), "broken effect refs skipped");
        check(c.rule(DbcKind.KI_BLAST).block(Mode.REPLACE, false).effects.get(0).tint == VFXTint.PRIMARY, "bad tint: primary");
    }

    static void inheritanceLoopIsReported() {
        DbcVfxConfig c = DbcVfxConfig.parse("{\"kinds\":{"
            + "\"ki.wave\":{\"inherit\":\"ki.laser\",\"mode\":\"replace\"},"
            + "\"ki.laser\":{\"inherit\":\"ki.wave\"},"
            + "\"ki.blast\":{\"inherit\":\"ki.blast\"},"
            + "\"ki.disk\":{\"inherit\":\"ki.nowhere\"}}}");
        String all = c.problems().toString();
        check(all.contains("loop"), "loop reported: " + all);
        check(all.contains("itself") && all.contains("ki.nowhere"), "self and missing inherit reported: " + all);
        check(c.rule(DbcKind.KI_LASER).usableMode(Mode.REPLACE, false) == Mode.OFF, "nothing usable from a loop");
    }

    static void brokenJsonDisablesEverything() {
        DbcVfxConfig c = DbcVfxConfig.parse("{ not json");
        check(!c.enabled && !c.problems().isEmpty(), "disabled with a problem");
        check(new DbcVfxClientOptions().effectiveMode(c, DbcKind.KI_WAVE, false) == Mode.OFF, "everything off");
        check(!DbcVfxConfig.parse("[1,2]").enabled, "non-object root");
    }

    static void replaceWithoutEffectsFallsBack() {
        DbcVfxConfig c = DbcVfxConfig.parse("{\"kinds\":{"
            + "\"ki.wave\":{\"mode\":\"replace\",\"overlay\":{\"effects\":[{\"effect\":\"a\"}]}},"
            + "\"ki.blast\":{\"mode\":\"replace\",\"replace\":{\"effects\":[]}}}}");
        check(c.problems().toString().contains("without replace effects"), "reported");
        DbcVfxClientOptions o = new DbcVfxClientOptions();
        check(o.effectiveMode(c, DbcKind.KI_WAVE, false) == Mode.OFF, "replace without effects: DBC draws it");
        check(o.effectiveMode(c, DbcKind.KI_BLAST, false) == Mode.OFF, "an empty replace block too");
    }

    /**
     * The overlay mode (DBC's drawing with effects on top) was removed: mappings and client files of earlier builds
     * that still ask for it get the replacement, never DBC's drawing under the effects.
     */
    static void overlayOfEarlierBuildsReadsAsReplace() {
        check(Mode.parse("overlay") == Mode.REPLACE && Mode.parse(" Overlay ") == Mode.REPLACE, "overlay is replace");
        check(Mode.values().length == 2, "only off and replace exist");
        DbcVfxConfig c = DbcVfxConfig.parse("{\"glowCapture\":{\"enabled\":true,\"intensity\":1.6},\"kinds\":{"
            + "\"ki.blast\":{\"mode\":\"overlay\",\"overlay\":{\"glowCapture\":true,\"effects\":[{\"effect\":\"o\"}]},"
            + "\"replace\":{\"effects\":[{\"effect\":\"r\"}]}},"
            + "\"ki.disk\":{\"overlay\":{\"effects\":[{\"effect\":\"o\"}]}},"
            + "\"ki.wave\":{\"replace\":{\"effects\":[{\"effect\":\"r\"}]}}}}");
        check(c.problems().isEmpty(), "old keys are not problems: " + c.problems());
        DbcVfxClientOptions o = new DbcVfxClientOptions();
        check(o.effectiveMode(c, DbcKind.KI_BLAST, false) == Mode.REPLACE
            && c.rule(DbcKind.KI_BLAST).block(Mode.REPLACE, false).effects.get(0).effect.equals("r"),
            "an old overlay kind is replaced by its replace effects");
        check(o.effectiveMode(c, DbcKind.KI_DISK, false) == Mode.OFF, "one with only overlay effects is drawn by DBC");
        check(o.effectiveMode(c, DbcKind.KI_WAVE, false) == Mode.REPLACE, "no mode with a replace block: replace");
        check(!c.referencedEffects().contains("o"), "overlay effects are not used (nor sent to clients)");
        // Client files: dbcModeCeiling = overlay and per-kind overlay entries no longer lower anything
        check(DbcVfxClientOptions.Ceiling.parse("overlay", DbcVfxClientOptions.Ceiling.OFF) == DbcVfxClientOptions.Ceiling.SERVER,
            "an overlay ceiling is VFX Replace");
        o.parseKindModes("ki.*:overlay");
        check(o.effectiveMode(c, DbcKind.KI_BLAST, false) == Mode.REPLACE, "a per-kind overlay entry is replace");
    }

    static void clientCanOnlyLower() {
        DbcVfxConfig c = DbcVfxConfig.parse(replaceAll());
        DbcVfxClientOptions o = new DbcVfxClientOptions();
        check(o.effectiveMode(c, DbcKind.KI_WAVE, false) == Mode.REPLACE, "server replace kept");
        o.modeCeiling = DbcVfxClientOptions.Ceiling.OFF;
        check(o.effectiveMode(c, DbcKind.KI_WAVE, false) == Mode.OFF, "ceiling off");
        o.modeCeiling = DbcVfxClientOptions.Ceiling.SERVER;
        o.enabled = false;
        check(o.effectiveMode(c, DbcKind.KI_WAVE, false) == Mode.OFF, "client disabled");
        o.enabled = true;

        // The client can never raise a mode
        DbcVfxConfig waveOff = DbcVfxConfig.parse(replaceAll().replace("{\"ki.wave\":{\"mode\":\"replace\",",
            "{\"ki.wave\":{\"mode\":\"off\","));
        o.kindCeilings.put(DbcKind.KI_WAVE, Mode.REPLACE);
        check(o.effectiveMode(waveOff, DbcKind.KI_WAVE, false) == Mode.OFF, "per-kind replace cannot raise off");
        DbcVfxConfig serverOff = DbcVfxConfig.parse(replaceAll().replace("\"enabled\":true", "\"enabled\":false"));
        check(o.effectiveMode(serverOff, DbcKind.KI_WAVE, false) == Mode.OFF, "server disabled stays off");

        DbcVfxConfig.ModeBlock rb = c.rule(DbcKind.KI_WAVE).block(Mode.REPLACE, false);
        check(o.suppressOriginalParticles(Mode.REPLACE, rb), "server asks, client allows");
        check(!o.suppressOriginalParticles(Mode.OFF, rb), "never while DBC draws it");
        o.suppressOriginalParticles = false;
        check(!o.suppressOriginalParticles(Mode.REPLACE, rb), "client refuses");
    }

    private static String replaceAll() {
        return "{\"enabled\":true,\"kinds\":{\"ki.wave\":{\"mode\":\"replace\","
            + "\"replace\":{\"suppressOriginalParticles\":true,\"effects\":[{\"effect\":\"b\"}]}},"
            + "\"ki.blast\":{\"mode\":\"replace\",\"inherit\":\"ki.wave\"}}}";
    }

    static void clientKindModesParse() {
        DbcVfxConfig c = DbcVfxConfig.parse(replaceAll());
        DbcVfxClientOptions o = new DbcVfxClientOptions().parseKindModes("ki.wave:replace, ki.*:off ; bogus:replace, ki.disk:nope");
        check(o.kindCeilings.get(DbcKind.KI_WAVE) == Mode.REPLACE, "specific entry");
        check(o.kindCeilings.get(DbcKind.KI_BLAST) == Mode.OFF, "wildcard entry");
        check(!o.kindCeilings.containsKey(DbcKind.CHARGE_WAVE), "other families untouched");
        check(o.effectiveMode(c, DbcKind.KI_WAVE, false) == Mode.REPLACE, "wave kept");
        check(o.effectiveMode(c, DbcKind.KI_BLAST, false) == Mode.OFF, "blast lowered to off");
        check(o.kindCeilings.get(DbcKind.KI_DISK) == Mode.OFF, "an invalid entry does not override the wildcard");
    }

    static void clientCapsTakeTheMinimum() {
        DbcVfxConfig c = DbcVfxConfig.parse("{\"maxAttacks\":10,\"maxDistance\":200,\"kinds\":{}}");
        DbcVfxClientOptions o = new DbcVfxClientOptions();
        o.maxAttacks = 40;
        o.maxDistance = 64;
        check(o.maxAttacks(c) == 10, "server cap wins when lower");
        near(64, o.maxDistance(c), 0, "client distance wins when lower");
        check(DbcVfxClientOptions.Ceiling.parse("OFF", null) == DbcVfxClientOptions.Ceiling.OFF, "ceiling parse");
        check(DbcVfxClientOptions.Ceiling.parse("weird", DbcVfxClientOptions.Ceiling.SERVER) == DbcVfxClientOptions.Ceiling.SERVER, "default");
    }

    static void safetyFilterStripsShakeAndEntityMovers() {
        String effect = "{\"id\":\"evil\",\"components\":["
            + "{\"type\":\"mesh\"},{\"type\":\"camera_shake\",\"intensity\":5},{\"type\":\"impact_frame\"},"
            + "{\"type\":\"speed_lines\"},{\"type\":\"zanzoken\"},{\"type\":\"gravitational_pull\",\"radius\":20},"
            + "{\"type\":\"light\"},{\"type\":\"point_light\"},{\"type\":\"lightning\"},{\"type\":\"particle\"},"
            + "{\"type\":\"velocity_particle\"},{\"type\":\"floating_debris\"},{\"type\":\"my_mod_thing\"},{\"no\":\"type\"},"
            + "{\"type\":\"EMITTER\"},{\"type\":\"trail\"},{\"type\":\"post\"},{\"type\":\"distortion\"},{\"type\":\"shockwave\"}]}";
        List<String> removed = new ArrayList<>();
        String safe = DbcVfxSafety.filter(effect, removed);
        JsonObject o = new JsonParser().parse(safe).getAsJsonObject();
        Set<String> types = new HashSet<>();
        for (JsonElement e : o.getAsJsonArray("components")) types.add(e.getAsJsonObject().get("type").getAsString().toLowerCase());
        check(types.equals(new HashSet<>(java.util.Arrays.asList("mesh", "emitter", "trail", "post", "distortion", "shockwave"))),
            "only drawing components remain: " + types);
        check(removed.size() == 13, "13 removed: " + removed);
        check(DbcVfxSafety.filter("{\"id\":\"ok\",\"components\":[{\"type\":\"mesh\"}]}", null)
            .equals("{\"id\":\"ok\",\"components\":[{\"type\":\"mesh\"}]}"), "clean effects are returned unchanged");

        // The filtered effect compiles to drawing-only components
        VFXBlueprint bp = VFXClientBlueprintCompiler.compile(safe);
        for (VFXComponent c : bp.getComponents()) {
            String n = c.getClass().getSimpleName();
            check(!n.contains("Shake") && !n.contains("Impact") && !n.contains("Pull") && !n.contains("Zanzoken")
                && !n.contains("SpeedLines") && !c.isStateful(), "no unsafe component compiled: " + n);
        }
    }

    static void bundledDbcEffectsAreSafeAndCompile() {
        VFXSettings.Quality saved = VFXSettings.quality;
        VFXSettings.quality = VFXSettings.Quality.ULTRA;
        try {
            VFXSchematicRegistry resolver = new VFXSchematicRegistry();
            resolver.load(VFXEffectSources.builtin());
            int count = 0;
            for (java.util.Map.Entry<String, String> e : resolver.jsonById().entrySet()) {
                if (!e.getKey().startsWith("zs_dbc:")) continue;
                count++;
                List<String> removed = new ArrayList<>();
                DbcVfxSafety.filter(e.getValue(), removed);
                check(removed.isEmpty(), e.getKey() + " needs no filtering: " + removed);
                check(!e.getValue().contains("camera_shake") && !e.getValue().contains("impact_frame"), e.getKey() + " has no shake");
                org.darkoro.zerosmod.vfx.client.vfx.VFXDiagnostics.clear();
                VFXBlueprint bp = VFXClientBlueprintCompiler.compile(e.getValue());
                check(org.darkoro.zerosmod.vfx.client.vfx.VFXDiagnostics.getIssues().isEmpty(),
                    e.getKey() + " compiles cleanly: " + org.darkoro.zerosmod.vfx.client.vfx.VFXDiagnostics.getIssues());
                check(!bp.getComponents().isEmpty(), e.getKey() + " has components");
                for (VFXComponent c : bp.getComponents()) check(!c.isStateful(), e.getKey() + ": no stateful component");
            }
            check(count >= 20, "the zs_dbc effects are bundled (" + count + ")");

            // LOW never draws more than ULTRA (CPU budget)
            for (java.util.Map.Entry<String, String> e : resolver.jsonById().entrySet()) {
                if (!e.getKey().startsWith("zs_dbc:")) continue;
                VFXSettings.quality = VFXSettings.Quality.ULTRA;
                int ultra = VFXClientBlueprintCompiler.compile(e.getValue()).getComponents().size();
                VFXSettings.quality = VFXSettings.Quality.LOW;
                int low = VFXClientBlueprintCompiler.compile(e.getValue()).getComponents().size();
                check(low <= ultra, e.getKey() + " at LOW: " + low + " components, ULTRA " + ultra);
            }
        } finally {
            VFXSettings.quality = saved;
        }
    }

    static void poseMathMatchesDbc() {
        // VFX yaw/pitch of a direction and back
        double[] f = new double[3];
        float yaw = DbcPoseMath.yawOf(1, 1);
        float pitch = DbcPoseMath.pitchOf(1, -1, 1);
        near(45, yaw, 1e-4, "yaw of +X+Z");
        near(35.264, pitch, 1e-3, "downward direction has positive VFX pitch");
        DbcPoseMath.forward(yaw, pitch, f);
        double l = Math.sqrt(3);
        near(1 / l, f[0], 1e-6, "forward x");
        near(-1 / l, f[1], 1e-6, "forward y");
        near(1 / l, f[2], 1e-6, "forward z");

        // DBC's frame: rotation (0, 0) flies along +Z with +Y up; a positive pitch flies upwards
        double[] fwd = new double[3], up = new double[3];
        DbcPoseMath.attackAxes(0f, 0f, fwd, up);
        near(1, fwd[2], 1e-9, "yaw 0 is +Z");
        near(1, up[1], 1e-9, "up is +Y when level");
        DbcPoseMath.attackAxes(90f, 30f, fwd, up);
        near(Math.cos(Math.toRadians(30)), fwd[0], 1e-9, "yaw 90 is +X");
        near(0.5, fwd[1], 1e-9, "pitch 30 climbs");
        near(0, fwd[0] * up[0] + fwd[1] * up[1] + fwd[2] * up[2], 1e-9, "axes are perpendicular");

        double[] geo = new double[12];
        double[] start = {0, 0, 0};
        double[] pos = {0, 0, 10};
        // 2D beam, rotation along start->pos: back cap one block behind the start, front cap one block past the head
        DbcPoseMath.kiGeometry(false, DbcPoseMath.Shape.BEAM, pos, pos, start, 10, 1f, 0f, 0f, 1f, geo);
        near(11, geo[2], 1e-9, "front cap");
        near(0, geo[5], 1e-9, "beam body starts at the start");
        near(-1, geo[8], 1e-9, "back cap");
        // Retracting (ws = 0.5, length 4): DBC centres the beam at pos - (pos - start) * 0.5 * ws^2
        DbcPoseMath.kiGeometry(false, DbcPoseMath.Shape.BEAM, pos, pos, start, 4, 0.5f, 0f, 0f, 1f, geo);
        near(10 - 1.25 + 3, geo[2], 1e-9, "retracting front cap");
        near(10 - 1.25 - 2, geo[5], 1e-9, "retracting body start");
        // 3D: ball at the attack, body behind it along the rotation
        DbcPoseMath.kiGeometry(true, DbcPoseMath.Shape.BEAM, pos, pos, start, 4, 0.5f, 0f, 0f, 1f, geo);
        near(10, geo[2], 1e-9, "3D head");
        near(6, geo[5], 1e-9, "3D tail");
        // 2D ball, rotation along start->pos: on the entity, 0.25 above it (local up)
        DbcPoseMath.kiGeometry(false, DbcPoseMath.Shape.BALL, pos, pos, start, 10, 1f, 0f, 0f, 1f, geo);
        near(10, geo[2], 1e-9, "ball on the entity");
        near(0.25, geo[1], 1e-9, "ball lifted along up");
        // 2D ball whose rotation is 2 degrees off the flight line (byte-precision rotation): DBC draws it off the
        // entity, d/2 * (fwd - dir) away, and the effects must follow that
        double[] far = {0, 0, 40};
        DbcPoseMath.kiGeometry(false, DbcPoseMath.Shape.BALL, far, far, start, 40, 1f, 2f, 0f, 1f, geo);
        near(20 * Math.sin(Math.toRadians(2)), geo[0], 1e-9, "sideways offset from the rotation");
        near(20 + 20 * Math.cos(Math.toRadians(2)), geo[2], 1e-9, "along the flight line");
        // The interpolated render position moves the drawing, the centring uses the current position
        double[] r = {0, 0, 39};
        DbcPoseMath.kiGeometry(false, DbcPoseMath.Shape.BALL, r, far, start, 40, 1f, 0f, 0f, 1f, geo);
        near(39, geo[2], 1e-9, "follows the interpolated position");

        // Charge ball sizes: 2D quad half size and 3D model scale
        near(2 * 3 * 0.5 * 0.5, DbcPoseMath.chargeSize2d(1, 3f, 2f), 1e-6, "2D blast charge");
        near(2 * 3 * 0.5 * 0.25, DbcPoseMath.chargeSize2d(6, 3f, 2f), 1e-6, "2D barrage charge");
        near(0, DbcPoseMath.chargeSize2d(0, 3f, 0f), 1e-6, "2D charge before it appears");
        near(0.5, DbcPoseMath.chargeSize3d(1, 3f, 1.8f, false), 1e-6, "3D blast charge is capped");
        near(18, DbcPoseMath.chargeSize3d(5, 3f, 1.8f, true), 1e-6, "3D large blast with big particles");
        near(0, DbcPoseMath.chargeSize3d(6, 3f, 1.8f, false), 1e-6, "no 3D barrage charge");
        double[] local = new double[4];
        DbcPoseMath.chargeLocal3d(5, 2f, 0.6f, 1.8f, local);
        near(-1.8 * 0.8 - 1.8 - 2, local[1], 1e-6, "3D large blast above the head");
        near(0, local[3], 1e-9, "large blast does not turn");
        DbcPoseMath.chargeLocal3d(1, 0.5f, 0.6f, 1.8f, local);
        near(1.6, local[2], 1e-6, "3D blast in front");
        near(2, local[3], 1e-9, "turns with yaw and pitch");
        double[] dir = new double[3];
        check(!DbcPoseMath.normalize(0, 0, 0, dir), "no direction for a zero vector");

        // Palette bound check
        int[] pal = {0x111111, 0x222222};
        check(DbcPoseMath.palette(pal, 1) == 0x222222 && DbcPoseMath.palette(pal, 7) == 0x111111
            && DbcPoseMath.palette(pal, -3) == 0x111111, "out-of-range palette index falls back to 0");
        near(0.5, DbcPoseMath.chargeProgress(50), 1e-6, "charge progress");
        near(1.0, DbcPoseMath.chargeProgress(500), 1e-6, "charge progress clamps");
    }

    static void chargeOffsetFollowsTheLook() {
        // DBC passes y = -0.8 * height and z = forward distance; the result must be 0.8h up and along the look
        double[] out = new double[3];
        float yaw = 30f, pitch = 20f;
        DbcPoseMath.chargeOffset(0, -0.8 * 1.8, 3, true, yaw, pitch, out);
        double ty = Math.toRadians(yaw), tp = Math.toRadians(pitch);
        double lookX = -Math.sin(ty) * Math.cos(tp), lookY = -Math.sin(tp), lookZ = Math.cos(ty) * Math.cos(tp);
        near(lookX * 3, out[0], 1e-9, "x along the look");
        near(0.8 * 1.8 + lookY * 3, out[1], 1e-9, "y: chest height plus the look");
        near(lookZ * 3, out[2], 1e-9, "z along the look");
        // Positive x is the player's right side
        DbcPoseMath.chargeOffset(1, 0, 0, true, 0f, 0f, out);
        near(-1, out[0], 1e-9, "facing +Z, the right hand is -X");
        // Types without rotation: large blast above the head
        DbcPoseMath.chargeOffset(0, -1.8 - 1 - 0.5, 0, false, 90f, 45f, out);
        near(3.3, out[1], 1e-9, "large blast above the head");
    }

    static void kindTables() {
        check(DbcKind.ki(0) == DbcKind.KI_WAVE && DbcKind.ki(8) == DbcKind.KI_EXPLOSION && DbcKind.ki(9) == null, "ki types");
        check(DbcKind.charge(5) == DbcKind.CHARGE_LARGE_BLAST, "charge types");
        check(DbcKind.jutsu(2) == DbcKind.JUTSU_DISK && DbcKind.jutsu(3) == null, "jutsu types");
        check(DbcKind.explosion(1) == DbcKind.EXPL_KI_BLOCK && DbcKind.explosion(2) == DbcKind.EXPL_KI
            && DbcKind.explosion(4) == DbcKind.EXPL_HAND && DbcKind.explosion(10) == DbcKind.EXPL_DESTROYER
            && DbcKind.explosion(7) == null, "explosion types");
        check(DbcKind.byKey(" KI.Laser ") == DbcKind.KI_LASER, "key lookup ignores case and spaces");
        check(DbcKind.KI_WAVE.beam && DbcKind.KI_LASER.beam && DbcKind.KI_SPIRAL.beam && !DbcKind.KI_BLAST.beam, "beams");
    }

    static void syncPacketRoundTrip() {
        String json = DbcVfxConfig.readDefaultText();
        SyncDbcVfxConfigPacket out = new SyncDbcVfxConfigPacket(json);
        ByteBuf buf = Unpooled.buffer();
        out.toBytes(buf);
        check(buf.readableBytes() < json.length() / 2, "compressed (" + buf.readableBytes() + " of " + json.length() + ")");
        SyncDbcVfxConfigPacket in = new SyncDbcVfxConfigPacket();
        in.fromBytes(buf);
        check(json.equals(in.getJson()), "same mapping after the trip");

        ByteBuf bad = Unpooled.buffer();
        bad.writeInt(Integer.MAX_VALUE);
        bad.writeBytes(new byte[]{1, 2, 3});
        SyncDbcVfxConfigPacket broken = new SyncDbcVfxConfigPacket();
        broken.fromBytes(bad);
        check(broken.getJson() == null, "a corrupted length is rejected");
        ByteBuf notGzip = Unpooled.buffer();
        notGzip.writeInt(3);
        notGzip.writeBytes(new byte[]{1, 2, 3});
        SyncDbcVfxConfigPacket garbage = new SyncDbcVfxConfigPacket();
        garbage.fromBytes(notGzip);
        check(garbage.getJson() == null, "non-gzip data is rejected");
    }

    /** Flat ground: everything at or below block y = 63 is solid (surface at 64). */
    private static final DbcTerrainContact.Terrain FLAT = (x, y, z) -> y <= 63;

    static void terrainContactOnFlatGround() {
        double[] g = new double[5];
        // Centre 1 block above the ground (a player's explosion technique), radius 8.4 (DBC's 2D drawing, height 1.8)
        check(DbcTerrainContact.ground(FLAT, 10.5, 65.0, -3.5, 8.4, g), "touches the ground");
        near(64.0, g[1], 1e-9, "ground point on the surface");
        near(10.5, g[0], 1e-9, "below the centre (x)");
        near(-3.5, g[2], 1e-9, "below the centre (z)");
        near(1.0, g[4], 1e-9, "one block deep");
        near(Math.sqrt(8.4 * 8.4 - 1.0), g[3], 1e-9, "disc radius");
        check(!DbcTerrainContact.ground(FLAT, 0.5, 64.0 + 8.5, 0.5, 8.4, g), "flying higher than the radius: no contact");
        check(!DbcTerrainContact.ground(FLAT, 0.5, 70.0, 0.5, 0, g), "no radius: no contact");
        check(!DbcTerrainContact.ground((x, y, z) -> false, 0.5, 70.0, 0.5, 8.4, g), "nothing below: no contact");

        check(DbcTerrainContact.ground(FLAT, 0.5, 65.0, 0.5, 8.4, g), "ground again");
        double[] e = new double[3];
        for (double a = 0; a < 6.28; a += 0.7) {
            check(DbcTerrainContact.edge(FLAT, 0.5, 65.0, 0.5, 8.4, a, g[3], e), "edge in every direction " + a);
            near(64.0, e[1], 1e-9, "edge on the ground");
            double rho = Math.sqrt((e[0] - 0.5) * (e[0] - 0.5) + (e[2] - 0.5) * (e[2] - 0.5));
            near(Math.sqrt(8.4 * 8.4 - 1.0), rho, 1e-9, "edge at the dome's footprint");
            near(Math.atan2(Math.sin(a), Math.cos(a)), Math.atan2(e[2] - 0.5, e[0] - 0.5), 1e-9, "in the asked direction");
        }
    }

    static void terrainContactFollowsSteps() {
        // A 2-block step up beyond x >= 5 (surface 66 there, 64 elsewhere)
        DbcTerrainContact.Terrain step = (x, y, z) -> y <= (x >= 5 ? 65 : 63);
        double[] g = new double[5];
        check(DbcTerrainContact.ground(step, 0.5, 65.0, 0.5, 8.4, g), "ground below");
        double[] e = new double[3];
        check(DbcTerrainContact.edge(step, 0.5, 65.0, 0.5, 8.4, 0.0, g[3], e), "edge towards the step");
        near(65.0, e[1], 1e-9, "edge on the step, capped at the centre height");
        check(e[0] >= 5.0 && e[0] <= 0.5 + 8.4 + 1e-9, "edge on the step, within the radius: " + e[0]);
        check(DbcTerrainContact.edge(step, 0.5, 65.0, 0.5, 8.4, Math.PI, g[3], e), "edge away from the step");
        near(64.0, e[1], 1e-9, "edge on the low ground");
        // A drop: no terrain within reach in that direction
        DbcTerrainContact.Terrain cliff = (x, y, z) -> x < 3 && y <= 63;
        check(!DbcTerrainContact.edge(cliff, 0.5, 65.0, 0.5, 8.4, 0.0, g[3], e), "over a cliff: no edge impact");
    }

    static void terrainImpactsAreThrottled() {
        // Every 4 ticks, one at a time, at most 6 playing
        int spawned = 0;
        for (int t = 0; t < 12; t++) spawned += DbcTerrainContact.due(t, 4, 1, 0, 6);
        check(spawned == 3, "ticks 0, 4 and 8: " + spawned);
        check(DbcTerrainContact.due(0, 1, 2, 5, 6) == 1, "capped by the playing ones");
        check(DbcTerrainContact.due(0, 1, 2, 6, 6) == 0, "none over the cap");
        check(DbcTerrainContact.due(-1, 1, 1, 0, 6) == 0 && DbcTerrainContact.due(3, 0, 1, 0, 6) == 0, "bad input");
        near(1.0, DbcTerrainContact.power(0, 1f, 0.35f, 0, 6), 1e-6, "the first hits hardest");
        near(0.35, DbcTerrainContact.power(1, 1f, 0.35f, 0, 6), 1e-6, "repeats are softer");
        near(0.175, DbcTerrainContact.power(5, 1f, 0.35f, 6, 6), 1e-6, "halved when the cap is full");
        check(DbcTerrainContact.power(0, 3f, 3f, 0, 0) == 1f, "power stays within 0..1");
        // Edge directions spread around the circle: 12 impacts fall in at least 10 of 12 sectors
        boolean[] sector = new boolean[12];
        for (int n = 0; n < 12; n++) {
            double a = DbcTerrainContact.edgeAngle(0.3f, n);
            check(a >= 0 && a < 2 * Math.PI, "angle in range");
            sector[(int) (a / (2 * Math.PI) * 12)] = true;
        }
        int filled = 0;
        for (boolean b : sector) if (b) filled++;
        check(filled >= 10, "spread evenly (" + filled + " sectors)");
        // The repeats are softer than the first, and several impacts at once only come once per wave
        KindRule rule = DbcVfxConfig.builtin().rule(DbcKind.KI_EXPLOSION);
        for (DbcVfxConfig.TerrainRef ref : rule.block(Mode.REPLACE, false).terrain) {
            check(ref.power < ref.firstPower && ref.power <= 0.7f, ref + ": repeats are softer");
            check(ref.perTick == 1 || ref.every >= 10, ref + ": several at once only once per wave");
            check(ref.maxAlive <= 24, ref + ": capped");
        }

        // Entries on the attack's own clock fire on the same ages as the waves, whenever the contact began
        check(DbcTerrainContact.clockTick(-1, 37, 5) == 5, "contact clock by default");
        check(DbcTerrainContact.clockTick(0, 37, 5) == 37, "age clock");
        int waves = 0, bursts = 0;
        for (int age = 0; age < 60; age++) {
            waves += DbcTerrainContact.due(DbcTerrainContact.clockTick(0, age, age - 3), 10, 1, 0, 3);
            if (DbcTerrainContact.due(DbcTerrainContact.clockTick(4, age, age - 3), 10, 6, 0, 24) > 0) {
                check(age % 10 == 4, "burst when a wave reaches the edge (age " + age + ")");
                bursts++;
            }
        }
        check(waves == 6 && bursts == 6, "one ground pulse and one edge burst per wave over 60 ticks: " + waves + ", " + bursts);
    }

    static void terrainEntriesParse() {
        DbcVfxConfig c = DbcVfxConfig.builtin();
        check(c.rule(DbcKind.KI_SHIELD).mode == Mode.REPLACE && c.rule(DbcKind.KI_EXPLOSION).mode == Mode.REPLACE,
            "the shield and the explosion technique replace DBC's drawing by default");
        ModeBlock b0 = c.rule(DbcKind.KI_EXPLOSION).block(Mode.REPLACE, false);
        check(b0.terrain.size() == 3, "centre and edge impacts");
        check(b0.terrain.get(0).at == DbcVfxConfig.ContactPoint.CENTER
            && b0.terrain.get(1).at == DbcVfxConfig.ContactPoint.EDGE, "contact points");
        check(b0.terrain.get(0).effect.equals("zs_dbc:explosion_pulse")
            && b0.terrain.get(1).effect.equals("zs_dbc:explosion_edge"), "effects");
        check(b0.terrain.get(0).phase == 0 && b0.terrain.get(0).every == 10, "ground pulse with every wave");
        check(b0.terrain.get(1).phase == 4 && b0.terrain.get(1).every == 10, "edge burst when a wave reaches the edge");
        check(b0.terrain.get(2).phase == -1 && b0.terrain.get(2).every == 2, "and a soft impact every other tick");
        ModeBlock d = c.rule(DbcKind.KI_EXPLOSION).block(Mode.REPLACE, true);
        boolean accent = d.terrain.size() == 3;
        for (DbcVfxConfig.TerrainRef ref : d.terrain) accent &= ref.tint == VFXTint.ACCENT;
        check(accent, "destroyer attacks keep them, in the destroyer colour");
        check(d.effects.get(0).tint == VFXTint.ACCENT
            && c.rule(DbcKind.KI_SHIELD).block(Mode.REPLACE, true).effects.get(0).tint == VFXTint.ACCENT,
            "destroyer dome and shield in the destroyer colour");
        check(c.referencedEffects().contains("zs_dbc:explosion_edge")
            && c.referencedEffects().contains("zs_dbc:explosion_pulse"), "terrain effects are referenced");

        DbcVfxConfig custom = DbcVfxConfig.parse("{'kinds':{"
            + "'ki.explosion':{'mode':'replace','replace':{'terrain':["
            + "{'effect':'a','at':'edge','every':0,'perTick':3,'maxAlive':4,'power':2,'tint':'accent','phase':-2},"
            + "{'effect':'b','at':'sideways'},{'at':'center'},7]}},"
            + "'ki.wave':{'mode':'replace','replace':{'effects':[{'effect':'w'}],'terrain':[{'effect':'c'}]}}}}");
        ModeBlock b = custom.rule(DbcKind.KI_EXPLOSION).block(Mode.REPLACE, false);
        check(b.terrain.size() == 1, "only the valid entry is kept: " + b.terrain);
        DbcVfxConfig.TerrainRef r = b.terrain.get(0);
        check(r.every == 1 && r.perTick == 3 && r.maxAlive == 4 && r.power == 1f && r.firstPower == 1f
            && r.tint == VFXTint.ACCENT && r.phase == -1, "values clamped, first power defaults to power");
        check(custom.rule(DbcKind.KI_EXPLOSION).usableMode(Mode.REPLACE, false) == Mode.OFF,
            "terrain impacts alone never hide DBC's drawing");
        check(custom.rule(DbcKind.KI_WAVE).block(Mode.REPLACE, false).terrain.isEmpty(), "beams have no terrain impacts");
        String problems = custom.problems().toString();
        check(problems.contains("sideways") && problems.contains("missing") && problems.contains("expected an object")
            && problems.contains("only ki.explosion and ki.shield") && problems.contains("phase"),
            "problems reported: " + problems);
    }

    static void shieldAndDomeMatchDbcSize() {
        // DBC's real shield blocking and explosion damage hitbox is an AABB cube of side entity.getSize()
        // (half-width 0.50 * size on cardinal faces, 0.707 * size on 2D corners). Both kinds use 0.55 in 2D and 3D
        // so the replacement dome aligns with the real gameplay range.
        DbcVfxConfig c = DbcVfxConfig.builtin();
        for (DbcKind k : new DbcKind[]{DbcKind.KI_SHIELD, DbcKind.KI_EXPLOSION}) {
            near(0.55, c.rule(k).size2d, 1e-6, k + " 2D hitbox-aligned radius");
            near(0.55, c.rule(k).size3d, 1e-6, k + " 3D hitbox-aligned radius");
        }
    }

    static void kiShieldComponentsSetEveryParameter() {
        // The ki_shield program is shared by every component that uses it: a parameter left out would keep the value
        // of the component drawn before it
        String[] params = {"side", "rim", "body", "flow", "flowSpeed", "contact", "matchDisc"};
        VFXSchematicRegistry resolver = new VFXSchematicRegistry();
        resolver.load(VFXEffectSources.builtin());
        int found = 0;
        for (java.util.Map.Entry<String, String> e : resolver.jsonById().entrySet()) {
            JsonObject root = new JsonParser().parse(e.getValue()).getAsJsonObject();
            if (!root.has("components")) continue;
            for (JsonElement comp : root.getAsJsonArray("components")) {
                JsonObject o = comp.getAsJsonObject();
                JsonObject mat = o.has("material") ? o.getAsJsonObject("material") : null;
                String shader = o.has("shader") ? o.get("shader").getAsString()
                    : mat != null && mat.has("shader") ? mat.get("shader").getAsString() : "";
                if (!shader.equals("ki_shield")) continue;
                found++;
                JsonObject p = mat != null && mat.has("params") ? mat.getAsJsonObject("params") : new JsonObject();
                for (String name : params) check(p.has(name), e.getKey() + "/" + o.get("id") + " sets " + name);
                check(mat != null && "PREMULTIPLIED".equals(mat.get("blend").getAsString()),
                    e.getKey() + ": premultiplied (dark ki shows)");
            }
        }
        check(found >= 4, "the shield effects use ki_shield (" + found + ")");
    }

    static void kiNovaComponentsSetEveryParameter() {
        // Same rule for the explosion technique's waves (ki_nova): every component sets every parameter
        String[] params = {"side", "density", "rim", "heat", "dissolve", "flowSpeed", "contact", "inner", "seed"};
        VFXSchematicRegistry resolver = new VFXSchematicRegistry();
        resolver.load(VFXEffectSources.builtin());
        int found = 0;
        for (java.util.Map.Entry<String, String> e : resolver.jsonById().entrySet()) {
            JsonObject root = new JsonParser().parse(e.getValue()).getAsJsonObject();
            if (!root.has("components")) continue;
            for (JsonElement comp : root.getAsJsonArray("components")) {
                JsonObject o = comp.getAsJsonObject();
                JsonObject mat = o.has("material") ? o.getAsJsonObject("material") : null;
                String shader = o.has("shader") ? o.get("shader").getAsString()
                    : mat != null && mat.has("shader") ? mat.get("shader").getAsString() : "";
                if (!shader.equals("ki_nova")) continue;
                found++;
                JsonObject p = mat != null && mat.has("params") ? mat.getAsJsonObject("params") : new JsonObject();
                for (String name : params) check(p.has(name), e.getKey() + "/" + o.get("id") + " sets " + name);
                check(mat != null && "PREMULTIPLIED".equals(mat.get("blend").getAsString()),
                    e.getKey() + ": premultiplied (dark ki shows)");
            }
        }
        check(found >= 2, "the explosion technique surge waves use ki_nova (" + found + ")");
    }

    static void kiPillarAndArcsSetEveryParameter() {
        String[] solarParams = {"side", "density", "displace", "spin", "swirlX", "swirlY", "rim", "heat", "dissolve",
            "centerClear", "coronaOnly", "inner", "seed"};
        String[] orbitParams = {"depthHalf", "isCylinder", "style", "arcs", "spin", "width", "darkEdge", "dissolve",
            "inner", "seed"};
        String[] arcParams = {"count", "thick", "amount", "inner", "seed"};
        VFXSchematicRegistry resolver = new VFXSchematicRegistry();
        resolver.load(VFXEffectSources.builtin());
        int solars = 0, orbits = 0, arcs = 0;
        for (java.util.Map.Entry<String, String> e : resolver.jsonById().entrySet()) {
            JsonObject root = new JsonParser().parse(e.getValue()).getAsJsonObject();
            if (!root.has("components")) continue;
            for (JsonElement comp : root.getAsJsonArray("components")) {
                JsonObject o = comp.getAsJsonObject();
                JsonObject mat = o.has("material") ? o.getAsJsonObject("material") : null;
                String shader = o.has("shader") ? o.get("shader").getAsString()
                    : mat != null && mat.has("shader") ? mat.get("shader").getAsString() : "";
                if (shader.equals("ki_solar_dome")) {
                    solars++;
                    JsonObject p = mat != null && mat.has("params") ? mat.getAsJsonObject("params") : new JsonObject();
                    for (String name : solarParams) check(p.has(name), e.getKey() + "/" + o.get("id") + " sets " + name);
                    check(mat != null && "PREMULTIPLIED".equals(mat.get("blend").getAsString()),
                        e.getKey() + ": premultiplied (dark ki shows)");
                } else if (shader.equals("ki_orbit_flame")) {
                    orbits++;
                    JsonObject p = mat != null && mat.has("params") ? mat.getAsJsonObject("params") : new JsonObject();
                    for (String name : orbitParams) check(p.has(name), e.getKey() + "/" + o.get("id") + " sets " + name);
                    check(mat != null && "PREMULTIPLIED".equals(mat.get("blend").getAsString()),
                        e.getKey() + ": premultiplied (detached flames stand out over bright spheres)");
                } else if (shader.equals("ki_sphere_arcs")) {
                    arcs++;
                    JsonObject p = mat != null && mat.has("params") ? mat.getAsJsonObject("params") : new JsonObject();
                    for (String name : arcParams) check(p.has(name), e.getKey() + "/" + o.get("id") + " sets " + name);
                    check(mat != null && "ADDITIVE".equals(mat.get("blend").getAsString()),
                        e.getKey() + ": additive arcs");
                }
            }
        }
        check(solars >= 5, "explosion dome, corona and charge use ki_solar_dome (" + solars + ")");
        check(orbits >= 10, "explosion dome and charges use detached ki_orbit_flame ribbons (" + orbits + ")");
        check(arcs >= 3, "explosion dome and charges use ki_sphere_arcs (" + arcs + ")");
        DbcVfxConfig c = DbcVfxConfig.builtin();
        check(c.rule(DbcKind.CHARGE_EXPLOSION).block(Mode.REPLACE, false).effects.get(0).effect.equals("zs_dbc:charge_explosion"),
            "charge.explosion replace effect");
        check(c.rule(DbcKind.CHARGE_EXPLOSION).block(Mode.REPLACE, true).effects.get(0).tint == VFXTint.ACCENT,
            "destroyer charge.explosion uses accent tint");
        check(c.rule(DbcKind.CHARGE_SHIELD).block(Mode.REPLACE, false).effects.get(0).effect.equals("zs_dbc:charge_shield"),
            "charge.shield replace effect");
        check(c.rule(DbcKind.CHARGE_SHIELD).block(Mode.REPLACE, true).effects.get(0).tint == VFXTint.ACCENT,
            "destroyer charge.shield uses accent tint");
        // Verify smooth fadeOutTicks on wave, explosion, shield and their charge blueprints + wave shaders
        String[] waveBeamParams = {"len", "dissolve", "speed", "core", "darkEdge", "flameCoat", "seed"};
        String[] waveFlareParams = {"displace", "speed", "core", "petals", "dissolve", "isDome", "seed"};
        int wBeams = 0, wFlares = 0;
        for (String wid : new String[]{"zs_dbc:wave_body", "zs_dbc:wave_head", "zs_dbc:wave_muzzle"}) {
            JsonObject root = new JsonParser().parse(resolver.jsonById().get(wid)).getAsJsonObject();
            for (JsonElement comp : root.getAsJsonArray("components")) {
                JsonObject o = comp.getAsJsonObject();
                JsonObject mat = o.has("material") ? o.getAsJsonObject("material") : null;
                String shader = o.has("shader") ? o.get("shader").getAsString() : "";
                if (shader.equals("ki_wave_beam")) {
                    wBeams++;
                    JsonObject p = mat.getAsJsonObject("params");
                    for (String name : waveBeamParams) check(p.has(name), wid + "/" + o.get("id") + " sets " + name);
                } else if (shader.equals("ki_wave_flare")) {
                    wFlares++;
                    JsonObject p = mat.getAsJsonObject("params");
                    for (String name : waveFlareParams) check(p.has(name), wid + "/" + o.get("id") + " sets " + name);
                }
            }
        }
        check(wBeams >= 2 && wFlares >= 5, "wave uses ki_wave_beam and ki_wave_flare");
        VFXBlueprint burstBp = VFXClientBlueprintCompiler.compile(resolver.jsonById().get("zs_dbc:aura_burst"));
        VFXBlueprint chargeBp = VFXClientBlueprintCompiler.compile(resolver.jsonById().get("zs_dbc:charge_explosion"));
        VFXBlueprint shieldBp = VFXClientBlueprintCompiler.compile(resolver.jsonById().get("zs_dbc:shield"));
        VFXBlueprint shieldChargeBp = VFXClientBlueprintCompiler.compile(resolver.jsonById().get("zs_dbc:charge_shield"));
        VFXBlueprint waveBodyBp = VFXClientBlueprintCompiler.compile(resolver.jsonById().get("zs_dbc:wave_body"));
        VFXBlueprint waveHeadBp = VFXClientBlueprintCompiler.compile(resolver.jsonById().get("zs_dbc:wave_head"));
        VFXBlueprint waveMuzzleBp = VFXClientBlueprintCompiler.compile(resolver.jsonById().get("zs_dbc:wave_muzzle"));
        check(burstBp.getFadeOutTicks() >= 10 && chargeBp.getFadeOutTicks() >= 8
            && shieldBp.getFadeOutTicks() >= 8 && shieldChargeBp.getFadeOutTicks() >= 8
            && waveBodyBp.getFadeOutTicks() >= 14 && waveHeadBp.getFadeOutTicks() >= 14
            && waveMuzzleBp.getFadeOutTicks() >= 14,
            "wave, explosion, shield and their charges have smooth fade-out tails");
    }

    /**
     * Boiling 3D solar explosion technique, evaluated with the effect's own expressions: erupts in 4 ticks with
     * detached orbiting flames and concentric surge waves, then smoothly dissolves out at the end of life (and when
     * fade ramps 1..0 on early stop).
     */
    static void explosionWavesPulseOverTheLife() {
        VFXSchematicRegistry resolver = new VFXSchematicRegistry();
        resolver.load(VFXEffectSources.builtin());
        JsonObject root = new JsonParser().parse(resolver.jsonById().get("zs_dbc:aura_burst")).getAsJsonObject();
        java.util.Map<String, JsonObject> comps = new java.util.HashMap<>();
        for (JsonElement c : root.getAsJsonArray("components")) {
            comps.put(c.getAsJsonObject().get("id").getAsString(), c.getAsJsonObject());
        }
        JsonObject dome = comps.get("dome_near"), wave = comps.get("wave_near");
        JsonObject slash = comps.get("flame_slash_front"), corona = comps.get("corona");
        check(dome != null && wave != null && slash != null && corona != null,
            "dome, surge wave, detached flame slash and outer corona components");
        for (float life : new float[]{60f, 45f}) {
            for (float age = 0f; age < life + 3f; age += 0.25f) {
                float sD = eval(dome.get("scale"), age, life), dD = eval(param(dome, "dissolve"), age, life);
                float aD = eval(dome.get("alpha"), age, life);
                float sW = eval(wave.get("scale"), age, life), dW = eval(param(wave, "dissolve"), age, life);
                float aW = eval(wave.get("alpha"), age, life);
                float dS = eval(param(slash, "dissolve"), age, life), aS = eval(slash.get("alpha"), age, life);
                float aC = eval(corona.get("alpha"), age, life);
                float t = age % 10f;
                boolean domeShows = aD > 0.01f && dD < 0.999f;
                boolean waveShows = aW > 0.01f && dW < 0.999f;
                String at = " (age " + age + ", life " + life + ")";
                if (age < life - 0.01f) {
                    check(domeShows, "sustained boiling dome is always visible" + at);
                    if (age >= 4f) check(sD >= 0.97f && sD <= 1.03f, "dome stays near full radius: " + sD + at);
                    if (age < 3.5f) check(sD < 0.999f && sD > 0.20f, "dome erupts smoothly: " + sD + at);
                    if (age < life - 15f) near(0, dD, 1e-6, "dome stays solid until final dissolve" + at);
                    if (t < 3.5f && age - t < life - 4f) check(waveShows && sW < 1.05f, "surge wave swells" + at);
                    if (t >= 4f && t < 4.5f && age - t < life - 4f) near(1.05, sW, 1e-3, "wave reaches rim at t=4" + at);
                    if (age >= 3f && age < life - 15f) check(aS > 0.5f && aC > 0.5f && dS < 0.01f, "orbit flames and corona active" + at);
                } else {
                    check(!domeShows && !waveShows && aS <= 0.001f && aC <= 0.001f,
                        "nothing after DBC's explosion ends" + at);
                }
            }
        }
    }

    /** A server on an earlier build sends its unedited default: the client keeps its own (edited ones are kept). */
    static void outdatedServerMappingIsUpgradedOnTheClient() throws Exception {
        for (int i = 0; i <= 14; i++) {
            String old = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(
                "src/main/resources/assets/zerosmod/dbcvfx/previous/dbc_vfx_" + i + ".json")),
                java.nio.charset.StandardCharsets.UTF_8);
            DbcVfxConfig c = DbcVfxConfig.fromServer(old);
            check(c.rule(DbcKind.KI_WAVE).mode == DbcVfxConfig.builtin().rule(DbcKind.KI_WAVE).mode
                && c.rule(DbcKind.KI_WAVE).mode == Mode.REPLACE, "default " + i + " of an older server: the client's own");
        }
        String edited = DbcVfxConfig.readDefaultText().replace("\"maxAttacks\": 32", "\"maxAttacks\": 20");
        check(DbcVfxConfig.fromServer(edited).maxAttacks == 20,
            "an edited server mapping is kept");
        String old8 = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(
            "src/main/resources/assets/zerosmod/dbcvfx/previous/dbc_vfx_8.json")), java.nio.charset.StandardCharsets.UTF_8);
        String editedOld = old8.replace("\"maxAttacks\": 32", "\"maxAttacks\": 20");
        DbcVfxConfig kept = DbcVfxConfig.fromServer(editedOld);
        check(kept.maxAttacks == 20 && kept.rule(DbcKind.KI_LASER).mode == Mode.REPLACE,
            "an edited old mapping stays the server's choice, its overlay kinds replaced");
    }

    /** Video Settings toggle updates live DbcVfxClientOptions immediately and persists cleanly to vfx_client.cfg. */
    static void videoSettingsTogglePersistsAndUpdatesOptions() throws Exception {
        java.io.File tmp = java.io.File.createTempFile("zerosmod-vfx-toggle", ".cfg");
        tmp.delete();
        try {
            org.darkoro.zerosmod.config.ClientVFXConfig.load(tmp);
            DbcVfxConfig builtin = DbcVfxConfig.builtin();
            check(org.darkoro.zerosmod.config.ClientVFXConfig.isDbcVfxReplaceEnabled(), "defaults to VFX Replace");
            check(DbcVfxClientOptions.current().effectiveMode(builtin, DbcKind.KI_WAVE, false) == Mode.REPLACE,
                "wave starts in replace mode");

            int v0 = DbcVfxClientOptions.version();
            boolean afterOff = org.darkoro.zerosmod.config.ClientVFXConfig.toggleDbcVfxReplace();
            check(!afterOff && !org.darkoro.zerosmod.config.ClientVFXConfig.isDbcVfxReplaceEnabled(),
                "toggle switches to DBC Ki Attacks");
            check(DbcVfxClientOptions.version() > v0, "options version increments for live client re-evaluation");
            check(DbcVfxClientOptions.current().effectiveMode(builtin, DbcKind.KI_WAVE, false) == Mode.OFF,
                "wave falls back to vanilla DBC");

            // Reload from disk and verify persistence + preserved comments/other settings
            org.darkoro.zerosmod.config.ClientVFXConfig.reload();
            check(!org.darkoro.zerosmod.config.ClientVFXConfig.isDbcVfxReplaceEnabled(), "DBC choice persists on reload");
            String textOff = new String(java.nio.file.Files.readAllBytes(tmp.toPath()), java.nio.charset.StandardCharsets.UTF_8);
            check(textOff.contains("# ZeroSMod visual effects") && textOff.contains("bloomIntensity = 2.0")
                && textOff.contains("dbcEnabled = false"), "comments and unrelated settings are preserved");

            // Simulate user having dbcModeCeiling = off in cfg, then toggling back to VFX Replace in Video Settings
            java.nio.file.Files.write(tmp.toPath(), textOff.replace("dbcModeCeiling = server", "dbcModeCeiling = off")
                .getBytes(java.nio.charset.StandardCharsets.UTF_8));
            org.darkoro.zerosmod.config.ClientVFXConfig.reload();
            boolean afterOn = org.darkoro.zerosmod.config.ClientVFXConfig.toggleDbcVfxReplace();
            check(afterOn && org.darkoro.zerosmod.config.ClientVFXConfig.isDbcVfxReplaceEnabled(),
                "toggle restores VFX Replace");
            check(DbcVfxClientOptions.current().modeCeiling == DbcVfxClientOptions.Ceiling.SERVER,
                "modeCeiling promoted to server");
            check(DbcVfxClientOptions.current().effectiveMode(builtin, DbcKind.KI_WAVE, false) == Mode.REPLACE,
                "wave returns to replace mode");
            org.darkoro.zerosmod.config.ClientVFXConfig.reload();
            check(org.darkoro.zerosmod.config.ClientVFXConfig.isDbcVfxReplaceEnabled()
                && DbcVfxClientOptions.current().modeCeiling == DbcVfxClientOptions.Ceiling.SERVER,
                "VFX Replace choice persists across reload");

            check(!textOff.contains("dbcGlowCapture") && !textOff.contains("overlay"), "new files list no overlay settings");

            // A file of an earlier build: dbcModeCeiling = overlay (the removed mode) and dbcGlowCapture are VFX Replace
            String textOn = new String(java.nio.file.Files.readAllBytes(tmp.toPath()), java.nio.charset.StandardCharsets.UTF_8);
            java.nio.file.Files.write(tmp.toPath(), (textOn.replace("dbcModeCeiling = server", "dbcModeCeiling = overlay")
                + "\ndbcGlowCapture = true\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            org.darkoro.zerosmod.config.ClientVFXConfig.reload();
            check(org.darkoro.zerosmod.config.ClientVFXConfig.isDbcVfxReplaceEnabled()
                && DbcVfxClientOptions.current().effectiveMode(builtin, DbcKind.KI_BLAST, false) == Mode.REPLACE,
                "an old overlay ceiling is VFX Replace");
        } finally {
            tmp.delete();
            DbcVfxClientOptions.install(new DbcVfxClientOptions());
        }
    }

    private static JsonElement param(JsonObject comp, String name) {
        return comp.getAsJsonObject("material").getAsJsonObject("params").get(name);
    }

    private static float eval(JsonElement value, float age, float life) {
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) return value.getAsFloat();
        org.darkoro.zerosmod.vfx.client.vfx.Expression e =
            org.darkoro.zerosmod.vfx.client.vfx.Expression.compile(value.getAsString());
        float[] vars = new float[org.darkoro.zerosmod.vfx.client.vfx.VFXParams.count()];
        vars[org.darkoro.zerosmod.vfx.client.vfx.VFXParams.AGE] = age;
        vars[org.darkoro.zerosmod.vfx.client.vfx.VFXParams.LIFE] = life;
        vars[org.darkoro.zerosmod.vfx.client.vfx.VFXParams.VIS] = 1f;
        vars[org.darkoro.zerosmod.vfx.client.vfx.VFXParams.SEED] = 0.3f;
        vars[org.darkoro.zerosmod.vfx.client.vfx.VFXParams.FADE] = 1f;
        float[] prev = org.darkoro.zerosmod.vfx.client.vfx.VFXParams.swap(vars);
        try {
            return e.eval(0f);
        } finally {
            org.darkoro.zerosmod.vfx.client.vfx.VFXParams.swap(prev);
        }
    }
}
