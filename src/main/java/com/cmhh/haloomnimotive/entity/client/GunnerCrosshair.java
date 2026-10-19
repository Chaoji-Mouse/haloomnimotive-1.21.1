package com.cmhh.haloomnimotive.entity.client;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.HaloOmniMotiveClient;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;
import com.cmhh.haloomnimotive.pack.model.PartAppearance;
import com.cmhh.haloomnimotive.pack.model.SeatDef;
import com.cmhh.haloomnimotive.pack.model.WeaponDef;
import com.cmhh.haloomnimotive.pack.model.WeaponTextureSpec;

import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector4f;

import java.util.List;
import java.util.Optional;

// Client-only HUD "projected crosshair" for a turret gunner: each frame it predicts where the fired round
// would stop with a STRAIGHT, RANGE-BOUNDED ray from the muzzle along the current aim, projects that 3D
// point to screen space and draws the weapon part's `crosshair` texture (PartAppearance.crosshair, a
// 16x16 PNG) there. Rounds stop at the first terrain block or hittable entity EXCEPT the player's own
// vehicle and its riders (mirroring the server's canHitEntity); a clean miss projects to the range-cap
// point instead. (The real round is near-hitscan at these muzzle speeds, so per-tick ballistics stepping
// would add < a cm - and raycasting ~1000 blocks per frame in open air caused a visible stutter when the
// aim crossed a block edge into the sky. Hence the single bounded ray.) Wired from a RenderGuiEvent.Post
// handler in HaloOmniMotiveClient.
public final class GunnerCrosshair {
    private static final int CROSSHAIR_SIZE = 16; // crosshair_hmg.png is 16x16
    private static final int CROSSHAIR_HALF = CROSSHAIR_SIZE / 2;

    private static long fovLogMs;

    // The scoped camera asks for the impact point during Camera.setup, then the HUD asks again later in
    // the same frame. The point is camera-orientation independent, so cache it per frame instead of
    // running the bounded block/entity raycast twice.
    private static long impactFrame = Long.MIN_VALUE;
    private static Vec3 impactCache;
    private static boolean impactCacheValid;

    private GunnerCrosshair() {
    }

    // The world point the next round would stop at, from the turret's CURRENT (synced) aim and the same
    // zeroing the real shot uses. Public because the scoped camera looks at this point.
    public static Vec3 impactPoint(Minecraft mc, VehicleWheelEntity vehicle, SeatDef seat,
                                   PartAppearance part, float partialTick) {
        if (mc.level == null || mc.player == null || part.weapons().isEmpty()) {
            return null;
        }
        long frame = mc.getFrameTimeNs();
        if (frame == impactFrame && impactCacheValid) {
            return impactCache;
        }
        impactFrame = frame;
        impactCacheValid = true;
        impactCache = null;

        WeaponDef weapon = part.weapons().get(0); // first spec drives firing (VehicleWheelEntity)
        // Where the barrel ACTUALLY points (the turret slews toward the gunner's request at the part's
        // traverse speed and stops at its limits), which is the direction the round follows - not the
        // request itself. Both this and the sent aim come from the same synced turret state.
        Vec3 dir = SeatCameraAnchor.turretAimDirection(vehicle, partialTick);
        boolean hasMuzzle = part.muzzle() != null && part.muzzle().cameraOffset() != null;
        Vec3 origin;
        if (hasMuzzle) {
            // Muzzle in the TURRET's own frame: turret origin (chassis mount bone pivot) + muzzle rig,
            // matching the frame the muzzle data is authored in (NOT the gunner seat, which sits below).
            origin = SeatCameraAnchor.muzzleWorld(vehicle, seat.turretIndex(), part.muzzle(), partialTick);
            if (origin == null) {
                return null; // mount not resolvable this frame
            }
        } else {
            origin = legacyOrigin(vehicle, seat, dir, partialTick);
        }
        double maxDist = weapon.range() > 0.0 ? weapon.range() : 256.0;
        Vec3 fire = dir;
        if (hasMuzzle) {
            // Zero on the ACTUAL eye (the anchor the fixed centre crosshair is rendered from - the FP
            // turret-view anchor, or the third-person chase anchor), matching the aim the client sends
            // the server, so the marker lands where the real zeroed round does.
            Vec3 eye = actualAimOrigin(mc, vehicle, mc.player, partialTick);
            Vec3 target = surfaceTarget(mc.level, mc.player, eye, dir, maxDist);
            Vec3 d = target.subtract(origin);
            if (d.lengthSqr() >= 1.0e-8) {
                fire = d.normalize();
            }
        }
        // Straight, range-bounded ray from the muzzle = where the (near-hitscan) round stops. The old
        // per-tick ballistics here raycast ~1000 blocks per frame in open air and caused a stutter when
        // the aim crossed a block edge into the sky.
        impactCache = surfaceTarget(mc.level, mc.player, origin, fire, maxDist);
        return impactCache;
    }

    // --- TEMP DIAGNOSTICS (remove once the vehicle-tilt mismatch is settled) ---
    private static long lastMarkLogMs;

    private static double r(double v) {
        return (double) Math.round(v * 1000.0) / 1000.0;
    }

    // Draw the gunner's projected crosshair for the current frame, or draw nothing when the local player
    // is not a gunner of an equipped weapon part that declares a `crosshair` texture. Client/render thread.
    public static void render(GuiGraphics gui, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        if (!(mc.player.getVehicle() instanceof VehicleWheelEntity vehicle)) {
            return;
        }
        if (vehicle.turretIndexOf(mc.player) < 0) {
            return; // driver / plain passenger: no weapon seat
        }
        SeatDef seat = vehicle.seatDefOf(mc.player);
        if (seat == null) {
            return;
        }
        PartAppearance part = SeatCameraAnchor.weaponPartFor(vehicle, seat.turretIndex());
        if (part == null || part.crosshair() == null || part.weapons().isEmpty()) {
            return; // the part gates the crosshair via its `crosshair` field; absent = never drawn
        }
        // Where the (near-hitscan) round actually stops. Shared with the scoped camera, which looks at
        // this exact point so the projected marker sits at the screen centre.
        Vec3 hit = impactPoint(mc, vehicle, seat, part, partialTick);
        if (hit == null) {
            return; // muzzle/mount not resolvable this frame
        }
        // Only for the temporary [mark] diagnostic below.
        Vec3 dir = SeatCameraAnchor.turretAimDirection(vehicle, partialTick);

        int[] scr = project(mc, hit);
        if (scr == null) {
            return; // behind the camera
        }
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();
        if (scr[0] < 0 || scr[0] >= w || scr[1] < 0 || scr[1] >= h) {
            return; // impact outside the viewport: hide rather than clamp (it is not at the edge)
        }
        // TEMP DEBUG: log what the marker projects to, where it thinks the round lands, and the camera's
        // ray vs the aim ray, so the tilt-corrected aim can be verified from the log. Remove with the
        // other diagnostics once confirmed.
        long nowMs = System.currentTimeMillis();
        if (nowMs - lastMarkLogMs > 250L) {
            lastMarkLogMs = nowMs;
            Camera cam = mc.gameRenderer.getMainCamera();
            Vec3 cp = cam.getPosition();
            org.joml.Vector3f cf = cam.getLookVector();
            HaloOmniMotive.LOGGER.info(
                    "[mark] scr=({},{}) hit=({},{},{}) camP=({},{},{}) camF=({},{},{}) "
                            + "aim=({},{},{}) vP={} vR={} tYaw={} bPitch={} fov={}",
                    scr[0], scr[1], r(hit.x), r(hit.y), r(hit.z),
                    r(cp.x), r(cp.y), r(cp.z), r(cf.x), r(cf.y), r(cf.z),
                    r(dir.x), r(dir.y), r(dir.z),
                    r(vehicle.getPitch(partialTick)), r(vehicle.getRoll(partialTick)),
                    r(vehicle.getTurretYaw(partialTick)), r(vehicle.getBarrelPitch(partialTick)),
                    HaloOmniMotiveClient.currentFrameFov);
        }

        int x = scr[0] - CROSSHAIR_HALF;
        int y = scr[1] - CROSSHAIR_HALF;
        // The blit's position_tex shader does not manage blend state and RenderGuiEvent.Post runs with
        // blending off - enable alpha blending around the blit only, so a transparent crosshair PNG
        // renders correctly and blending does not leak to other Post subscribers.
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        // Overheat readout on the reticle itself: the gun's heat (synced 0..1 toward the weapon's `heat`
        // cap) fades the texture white -> red, fully red at the cap. The tint is a shader-colour multiply
        // (blits can only darken), so green/blue are driven to 0 as heat rises; reset to white below.
        float heat = Mth.clamp(vehicle.turretHeatFraction(), 0.0f, 1.0f);
        RenderSystem.setShaderColor(1.0f, 1.0f - heat, 1.0f - heat, 1.0f);
        gui.blit(part.crosshair(), x, y, 0, 0.0f, 0.0f, CROSSHAIR_SIZE, CROSSHAIR_SIZE,
                CROSSHAIR_SIZE, CROSSHAIR_SIZE);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f); // never leak a tint into other Post handlers
        RenderSystem.disableBlend();
    }

    // Legacy spawn fallback for weapon parts WITHOUT a `muzzle` rig: the gunner seat point nudged along
    // the aim (matches VehicleWheelEntity.fireWeapon's no-muzzle branch). Only used when there is no
    // muzzle data - with a muzzle rig the muzzle is anchored to the turret origin (SeatCameraAnchor.
    // muzzleWorld), not the seat.
    private static Vec3 legacyOrigin(VehicleWheelEntity vehicle, SeatDef seat, Vec3 dir, float partialTick) {
        Vec3 seatPos = new Vec3(seat.x(), seat.y(), seat.z());
        return SeatCameraAnchor.toWorldInterp(vehicle, seatPos.add(0.0, 0.3, 0.0), partialTick)
                .add(dir.scale(0.8));
    }

    // Closest hittable entity along [from, to], or null. The candidate box covers the whole swept move
    // (like the server's getEntityHitResult search box); each candidate is tested by its AABB inflated by
    // the projectile's 0.3 pick margin, taking the nearest entry. Excludes the shooter's own vehicle and
    // every rider of it for the whole flight (the user's chosen semantics for the crosshair).
    private static Vec3 sweepEntities(Level level, Entity shooter, Vec3 from, Vec3 to, Vec3 vel) {
        AABB search = new AABB(from, from).inflate(0.1).expandTowards(vel).inflate(1.0);
        List<Entity> candidates = level.getEntities((Entity) null, search,
                e -> e.canBeHitByProjectile() && !shooter.isPassengerOfSameVehicle(e));
        double bestDistSq = Double.MAX_VALUE;
        Vec3 best = null;
        for (Entity e : candidates) {
            // Vehicles with authored OBBs are aimed at their hull (the surface rounds actually hit,
            // see LargeCaliberBulletEntity.sweptHit) instead of their vanilla box.
            Optional<Vec3> entry;
            if (e instanceof VehicleWheelEntity vehicle && vehicle.hasObbs()) {
                Vec3 hit = vehicle.obbRayClip(from, to);
                entry = hit == null ? Optional.empty() : Optional.of(hit);
            } else {
                entry = e.getBoundingBox().inflate(0.3).clip(from, to);
            }
            if (entry.isPresent()) {
                double d = entry.get().distanceToSqr(from);
                if (d < bestDistSq) {
                    bestDistSq = d;
                    best = entry.get();
                }
            }
        }
        return best;
    }

    // The direction the frame is LOOKED ALONG - the ray the fixed centre crosshair represents, i.e. what
    // the gunner is REQUESTING the turret to point at. It is the CAMERA's forward, NOT the entity's raw
    // look vector: the mod tilts the rider's view with the chassis (first person:
    // HaloOmniMotiveClient.onComputeCameraAngles; third person: CameraMixin), and the raw look carries
    // none of that tilt. Aiming off the raw look therefore dropped every round a whole tilt-angle
    // below/left of the centre crosshair as soon as the vehicle pitched or rolled. The turret traverses
    // toward this direction (TurretTraverse speeds/limits), so the round follows the barrel and only lands
    // under the crosshair once the gun has caught up. The ray ORIGIN stays the seat anchor
    // (actualAimOrigin): third person puts the camera behind the anchor but on this same line, so the aim
    // line is identical either way, and the anchor cannot end up buried in terrain behind the vehicle.
    public static Vec3 aimDirection(Minecraft mc) {
        // While scoped the camera is slaved to the IMPACT point, so the camera look is no longer the
        // player's request. Use the raw look captured before the scope offset - that is the direction
        // the turret should traverse toward, and the direction the wandering centre marker shows.
        if (HaloOmniMotiveClient.isGunnerZoomActive()) {
            Vec3 raw = HaloOmniMotiveClient.scopeRawAimDirection();
            if (raw != null && raw.lengthSqr() > 1.0e-8) {
                return raw.normalize();
            }
        }
        org.joml.Vector3f look = mc.gameRenderer.getMainCamera().getLookVector();
        Vec3 dir = new Vec3(look.x(), look.y(), look.z());
        if (dir.lengthSqr() < 1.0e-8) {
            dir = mc.player != null ? mc.player.getViewVector(1.0f) : new Vec3(1.0, 0.0, 0.0);
        }
        if (!Double.isFinite(dir.x) || !Double.isFinite(dir.y) || !Double.isFinite(dir.z)) {
            return new Vec3(1.0, 0.0, 0.0); // degenerate camera: never let NaN reach the sim
        }
        return dir.normalize();
    }

    // The gunner's ACTUAL aim origin for the fixed centre crosshair: the rendered eye in first person
    // (the turret-view anchor the camera sits at) or the third-person chase anchor (the point the
    // centre-crosshair ray runs through), falling back to the rider's own eye when the seat has no turret
    // view. Both the projected crosshair and the aim the client sends the server use this, so firing is
    // zeroed on the crosshair per camera mode.
    public static Vec3 actualAimOrigin(Minecraft mc, VehicleWheelEntity vehicle, Entity rider, float partialTick) {
        Vec3 origin = mc.options.getCameraType().isFirstPerson()
                ? SeatCameraAnchor.firstPersonWorld(vehicle, rider, partialTick)
                : SeatCameraAnchor.thirdPersonWorld(vehicle, rider, partialTick);
        return origin != null ? origin : rider.getEyePosition();
    }

    // Screen position of the raw (pre-scope) aim direction. While scoped the camera looks at the impact
    // point instead, so this is where the ORIGINAL centre crosshair is drawn: a wandering marker showing
    // what the player is actually asking the turret to traverse toward. Null when scoped but the raw aim
    // is behind the camera / the seat is unresolved.
    public static int[] scopeMarkerScreen(Minecraft mc) {
        Vec3 raw = HaloOmniMotiveClient.scopeRawAimDirection();
        if (raw == null || mc.player == null || mc.level == null
                || !(mc.player.getVehicle() instanceof VehicleWheelEntity)) {
            return null;
        }
        // Project from the ACTUAL camera position (after Camera.setup, unlike the camera event), so the
        // marker's screen position is exactly where that world direction lands this frame.
        Vec3 camPos = mc.gameRenderer.getMainCamera().getPosition();
        return project(mc, camPos.add(raw.scale(32.0)));
    }

    // The first surface (nearest hittable block or entity, excluding the shooter's own vehicle) along the
    // ray origin->`look` up to `maxDist`, or the far point when the ray meets nothing. Mirrors the server
    // aim selection (VehicleWheelEntity.zeroedFire) so both sides pick the same point under the crosshair.
    public static Vec3 surfaceTarget(Level level, Entity shooter, Vec3 origin, Vec3 look, double maxDist) {
        Vec3 far = origin.add(look.scale(maxDist));
        BlockHitResult blockHit = level.clip(new ClipContext(origin, far,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
        if (blockHit.getType() != HitResult.Type.MISS) {
            // A block stops the ray: only entities closer than it can win (server order - no wall-through).
            Vec3 loc = blockHit.getLocation();
            Vec3 entityHit = sweepEntities(level, shooter, origin, loc, loc.subtract(origin));
            return entityHit != null ? entityHit : loc;
        }
        Vec3 entityHit = sweepEntities(level, shooter, origin, far, far.subtract(origin));
        return entityHit != null ? entityHit : far;
    }

    // World -> GUI-scaled screen pixels using the RENDERED camera (its position + rotation already carry
    // the mod's chase-cam anchor and roll/pitch/kick), or null when the point is behind the camera.
    //
    // ⚠️ THE FIELD OF VIEW IS RECOVERED FROM THE PROJECTION MATRIX ITSELF, never from a separately tracked
    // value. A tracked FOV had to agree with whatever the renderer actually used, and it did not: with the
    // game's FOV option at its default 70 the marker lined up, but at 120 it sat OUTSIDE the impact and at 30
    // INSIDE it - the classic signature of projecting with a scale that is not the one on screen (the tracked
    // value went through the mod's own zoom maths and vanilla's own field-of-view hook separately, so the two
    // could disagree). Reading the FOV back out of the matrix removes the possibility of disagreement.
    //
    // For a perspective matrix built by Matrix4f.perspective(fovY, aspect, near, far), m11 = 1/tan(fovY/2)
    // (verified for 30/70/90/110/120 degrees). So:
    //     halfV = atan(1 / m11)                       -> fovY = 2 * halfV
    //     halfH = atan(tan(halfV) * aspect)            (aspect from the window, as perspective() was fed)
    private static int[] project(Minecraft mc, Vec3 world) {
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 camPos = camera.getPosition();
        Vector4f rel = new Vector4f((float) (world.x - camPos.x), (float) (world.y - camPos.y),
                (float) (world.z - camPos.z), 1.0f);
        // camera.rotation() maps camera->world, so world->camera is its conjugate (camera looks down -Z).
        rel.rotate(new Quaternionf(camera.rotation()).conjugate());
        if (rel.z() >= 0.0f) {
            return null; // behind the camera
        }
        // Use the REAL projection the world was rendered with (captured at AFTER_WEATHER), not one rebuilt
        // from the FOV option: dynamic FOV and other mods' ComputeFov changes make those disagree, which
        // shifts an off-centre world point on screen (and would make the wandering scope marker lie about
        // where the raw aim is).
        Matrix4f proj = HaloOmniMotiveClient.worldProjection;
        double halfV = Math.atan(1.0 / proj.m11());
        // TEMP DIAGNOSTIC: the tracked FOV versus the game's own FOV option, plus the frame's projection
        // element. If these disagree, the reticle is projecting at a different scale than the world was drawn
        // with - which is the only way a world point can land on the wrong pixel (the NDC -> pixel step itself
        // is exact, so the field of view fed into the matrix is the thing that decides this).
        long now = System.currentTimeMillis();
        if (now - fovLogMs > 500L) {
            fovLogMs = now;
            HaloOmniMotive.LOGGER.info("[fov] tracked={} option={} recoveredFromMatrix={} m11={}",
                    HaloOmniMotiveClient.currentFrameFov,
                    mc.options.fov().get(),
                    String.format("%.3f", Math.toDegrees(halfV) * 2.0),
                    String.format("%.6f", proj.m11()));
        }
        proj.transform(rel);
        if (rel.w() == 0.0f) {
            return null;
        }
        float ndcX = rel.x() / rel.w();
        float ndcY = rel.y() / rel.w();
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();
        double sx = (ndcX * 0.5 + 0.5) * w;
        double sy = (1.0 - (ndcY * 0.5 + 0.5)) * h; // GUI y grows downward; NDC y grows upward
        return new int[]{(int) sx, (int) sy};
    }
}


