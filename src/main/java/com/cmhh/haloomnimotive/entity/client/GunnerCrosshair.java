package com.cmhh.haloomnimotive.entity.client;

import com.cmhh.haloomnimotive.pack.model.CrosshairDef;

import net.minecraft.resources.ResourceLocation;

import java.util.Map;

import java.util.HashMap;

import java.io.InputStream;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.HaloOmniMotiveClient;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;
import com.cmhh.haloomnimotive.pack.model.SeatDef;
import com.cmhh.haloomnimotive.pack.model.WeaponDef;
import com.cmhh.haloomnimotive.pack.model.WeaponEntry;
import com.cmhh.haloomnimotive.pack.model.WeaponMount;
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

// Client-only HUD "projected crosshair" for a turret gunner: each frame it REPLAYS the next round from the
// muzzle along the turret's current (zeroed) aim - inherited platform velocity, gravity, range and lifetime
// - and draws the weapon part's `crosshair` texture (PartAppearance.crosshair, a 16x16 PNG) at that actual
// impact point. This is the projection feature: the marker follows the real shot. The server zeroes the
// turret to the fixed centre target (Ballistics.aimDirection), so once the barrel has settled the marker
// lands on the centre; while it is still slewing, or the path is blocked, it visibly shows the real impact.
// Rounds stop at the first terrain block or hittable entity EXCEPT the player's own vehicle and its riders
// (mirroring the server's canHitEntity); a clean miss projects to the range-cap point. Wired from a
// RenderGuiEvent.Post handler in HaloOmniMotiveClient.
public final class GunnerCrosshair {
    private static final int CROSSHAIR_SIZE = 16; // crosshair_hmg.png is 16x16
    private static final int CROSSHAIR_HALF = CROSSHAIR_SIZE / 2;

    // The scoped camera asks for the impact point during Camera.setup, then the HUD asks again later in
    // the same frame. The point is camera-orientation independent, so cache it per frame instead of
    // running the bounded block/entity raycast twice.
    private static long impactFrame = Long.MIN_VALUE;
    private static Vec3 impactCache;
    private static boolean impactCacheValid;

    private GunnerCrosshair() {
    }

    // The actual ballistic impact of the next round, replayed from the muzzle along the turret's CURRENT
    // (zeroed) aim with the launcher's inherited velocity, gravity, the range cap and the weapon lifetime.
    // This is the PROJECTED-crosshair feature: the marker follows the real round. The server zeroes the
    // turret to the fixed centre target (Ballistics.aimDirection), so once the turret has settled this
    // point is the centre target; while it is still slewing - or when the path is blocked - the marker
    // visibly shows where the round would actually stop instead of lying on the centre.
    public static Vec3 impactPoint(Minecraft mc, VehicleWheelEntity vehicle, SeatDef seat,
                                   WeaponMount mount, float partialTick) {
        if (mc.level == null || mc.player == null || mount == null || mount.weapons().isEmpty()) {
            return null;
        }
        long frame = mc.getFrameTimeNs();
        if (frame == impactFrame && impactCacheValid) {
            return impactCache;
        }
        impactFrame = frame;
        impactCacheValid = true;
        impactCache = null;

        WeaponDef weapon = mount.entry(vehicle.selectedWeaponIndex(mount.slotIndex(), mount.weapons().size()))
                .weapon();
        double maxDist = weapon.range() > 0.0 ? weapon.range() : 256.0;
        Vec3 dir = SeatCameraAnchor.turretAimDirection(vehicle, mount.slotIndex(), partialTick);
        WeaponEntry entry = mount.entry(vehicle.selectedWeaponIndex(mount.slotIndex(), mount.weapons().size()));
        boolean hasMuzzle = entry.muzzle() != null && entry.muzzle().cameraOffset() != null;
        Vec3 origin;
        if (hasMuzzle) {
            // The server fires from the muzzle carried by the LAST AIM PACKET it received, so use that same
            // point (a newer per-frame muzzle would be up to 1.4 m ahead at 100 km/h and make a correct hit
            // look like a miss at close range).
            Vec3 sent = HaloOmniMotiveClient.lastSentAimMuzzle();
            origin = sent != null ? sent
                    : SeatCameraAnchor.muzzleWorld(vehicle, seat.turretIndex(), entry.muzzle(), partialTick);
            if (origin == null) {
                return null;
            }
        } else {
            origin = legacyOrigin(vehicle, seat, dir, partialTick);
            if (mc.player != null) {
                dir = mc.player.getLookAngle();
            }
        }
        Vec3 initialVelocity = dir.scale(Math.max(0.0, weapon.initialSpeed()))
                .add(vehicle.getDeltaMovement().scale(20.0));
        impactCache = ballisticImpact(mc.level, mc.player, origin, initialVelocity,
                maxDist, Math.max(1, weapon.lifeTicks()));
        return impactCache;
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
        WeaponMount mount = SeatCameraAnchor.weaponMountFor(vehicle, seat.turretIndex());
        if (mount == null || mount.weapons().isEmpty()) {
            return; // the mount/weapon gates the crosshair via its `crosshair` field; absent = never drawn
        }
        WeaponEntry entry = mount.entry(vehicle.selectedWeaponIndex(mount.slotIndex(), mount.weapons().size()));
        CrosshairDef def = entry.crosshairDef();
        boolean spread = def != null && def.hasOuter();
        if (!spread && entry.crosshair() == null) {
            return; // this weapon declares no reticle at all
        }
        // Where the (near-hitscan) round would stop. Shared with the scoped camera, which looks at this exact
        // point so the reticle keeps marking the real impact.
        Vec3 hit = impactPoint(mc, vehicle, seat, mount, partialTick);
        if (hit == null) {
            return; // muzzle/mount not resolvable this frame
        }
        int[] scr = project(mc, hit);
        if (scr == null) {
            return; // behind the camera: nothing to spread toward
        }
        // Keep the reticle reading heat: white -> red as the gun approaches its heat cap.
        float heat = Mth.clamp(vehicle.turretHeatFraction(mount.slotIndex()), 0.0f, 1.0f);
        // The blit's position_tex shader does not manage blend state and RenderGuiEvent.Post runs with
        // blending off - enable alpha blending around the blits only.
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0f, 1.0f - heat, 1.0f - heat, 1.0f);
        if (spread) {
            // SPREAD reticle: centred on the SCREEN CENTRE, each `outer` piece pushed outward by the predicted
            // impact's offset. Its key words decide which way it is pushed ("left"/"right" sideways,
            // "top"/"bottom" vertically), so the ring opens up exactly as far as the shot deviates and its
            // outer edge sits where the old projected marker used to be drawn. No clamping: a far-away impact
            // opens the ring past the screen edge.
            int cx = mc.getWindow().getGuiScaledWidth() / 2;
            int cy = mc.getWindow().getGuiScaledHeight() / 2;
            // ONE uniform spread radius for every piece: the distance from the screen centre to the predicted
            // impact. The pieces therefore always sit on a CIRCLE of that radius (plus their own base offset), so
            // the reticle opens as a ring instead of stretching into a rectangle.
            double radius = Math.hypot(scr[0] - cx, scr[1] - cy);
            for (Map.Entry<String, ResourceLocation> piece : def.outer().entrySet()) {
                String key = piece.getKey();
                int sx = key.contains("left") ? -1 : key.contains("right") ? 1 : 0;
                int sy = key.contains("top") ? -1 : key.contains("bottom") ? 1 : 0;
                int[] size = textureSize(mc, piece.getValue());
                // The piece's own offset inside the intact reticle (half its size along the axes it is on) is its
                // base: at zero spread the authored pieces reassemble exactly, and the spread then scales that
                // whole offset outward by (base + radius) / base.
                double baseX = sx * size[0] / 2.0;
                double baseY = sy * size[1] / 2.0;
                double base = Math.hypot(baseX, baseY);
                if (base < 1.0e-4) {
                    drawCentred(mc, gui, piece.getValue(), cx, cy); // no direction in its key: stays centred
                    continue;
                }
                double scale = (base + radius) / base;
                int px = cx + (int) Math.round(baseX * scale);
                int py = cy + (int) Math.round(baseY * scale);
                drawCentred(mc, gui, piece.getValue(), px, py);
            }
        } else {
            int x = scr[0] - CROSSHAIR_HALF;
            int y = scr[1] - CROSSHAIR_HALF;
            if (x < 0 || y < 0 || x + CROSSHAIR_SIZE > mc.getWindow().getGuiScaledWidth()
                    || y + CROSSHAIR_SIZE > mc.getWindow().getGuiScaledHeight()) {
                RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
                RenderSystem.disableBlend();
                return; // legacy single texture: hidden rather than clamped, it is not at the edge
            }
            gui.blit(entry.crosshair(), x, y, 0, 0.0f, 0.0f, CROSSHAIR_SIZE, CROSSHAIR_SIZE,
                    CROSSHAIR_SIZE, CROSSHAIR_SIZE);
        }
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f); // never leak a tint into other Post handlers
        RenderSystem.disableBlend();
    }

    // Native pixel size of a HUD texture, read once from the PNG header (the reticle pieces are 8x8 / 8x16
    // crops, so one fixed size would distort them).
    private static final Map<ResourceLocation, int[]> TEXTURE_SIZES = new HashMap<>();

    private static int[] textureSize(Minecraft mc, ResourceLocation texture) {
        int[] cached = TEXTURE_SIZES.get(texture);
        if (cached != null) {
            return cached;
        }
        int[] size = {CROSSHAIR_SIZE, CROSSHAIR_SIZE};
        try (InputStream stream = mc.getResourceManager().open(texture)) {
            byte[] header = stream.readNBytes(24);
            if (header.length == 24 && header[12] == 'I' && header[13] == 'H' && header[14] == 'D'
                    && header[15] == 'R') {
                size[0] = ((header[16] & 0xFF) << 24) | ((header[17] & 0xFF) << 16) | ((header[18] & 0xFF) << 8)
                        | (header[19] & 0xFF);
                size[1] = ((header[20] & 0xFF) << 24) | ((header[21] & 0xFF) << 16) | ((header[22] & 0xFF) << 8)
                        | (header[23] & 0xFF);
                if (size[0] <= 0 || size[0] > 512) {
                    size[0] = CROSSHAIR_SIZE;
                }
                if (size[1] <= 0 || size[1] > 512) {
                    size[1] = CROSSHAIR_SIZE;
                }
            }
        } catch (Exception ignored) {
            // unreadable: keep the classic 16x16 size, the texture manager will still draw something
        }
        TEXTURE_SIZES.put(texture, size);
        return size;
    }

    // Blit `texture` centred on a GUI point at its native size.
    private static void drawCentred(Minecraft mc, GuiGraphics gui, ResourceLocation texture, int px, int py) {
        int[] size = textureSize(mc, texture);
        gui.blit(texture, px - size[0] / 2, py - size[1] / 2, 0, 0.0f, 0.0f, size[0], size[1], size[0], size[1]);
    }

    // Replay LargeCaliberBulletEntity's airborne flight from the muzzle: 20 Hz, gravity 9.81, no air drag,
    // the weapon's range cap and lifetime, and the same block/entity hit test as surfaceTarget. This is
    // the projected-crosshair feature; the server's turret zeroing makes this land on the centre target
    // once the barrel has settled.
    private static Vec3 ballisticImpact(Level level, Entity shooter, Vec3 origin, Vec3 initialVelocity,
                                        double maxDist, int maxTicks) {
        final double dt = 1.0 / 20.0;
        final double gravity = 9.81;
        double speed = Math.max(1.0, initialVelocity.length());
        int reachableSteps = (int) Math.ceil(maxDist / (speed * dt)) + 2;
        int steps = Math.min(Math.max(1, maxTicks), Math.max(1, reachableSteps));
        Vec3 pos = origin;
        Vec3 vel = initialVelocity;
        double traveled = 0.0;
        for (int i = 0; i < steps; i++) {
            vel = vel.add(0.0, -gravity * dt, 0.0);
            Vec3 move = vel.scale(dt);
            double len = move.length();
            if (len < 1.0e-9) {
                break;
            }
            double remaining = maxDist - traveled;
            if (remaining <= 1.0e-6) {
                break;
            }
            if (len > remaining) {
                move = move.scale(remaining / len);
                len = remaining;
            }
            Vec3 dir = move.scale(1.0 / len);
            Vec3 hit = surfaceTarget(level, shooter, pos, dir, len);
            // surfaceTarget returns exactly pos + dir*len when nothing was hit; a point strictly inside
            // the segment is a real block/entity impact.
            if (hit.distanceToSqr(pos) < len * len - 1.0e-4) {
                return hit;
            }
            pos = pos.add(move);
            traveled += len;
            if (traveled >= maxDist - 1.0e-6) {
                return pos;
            }
        }
        return pos;
    }

    // Legacy spawn fallback for weapon parts WITHOUT a `muzzle` rig: the gunner seat point nudged along
    // the aim (matches VehicleWheelEntity.fireWeapon's no-muzzle branch).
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
        // While scoped the camera stays on the fixed centre ray, so the camera look already IS the
        // request. The raw capture is kept as the authoritative value anyway: it is taken before any
        // camera-side scope handling and is the same direction the centre dot is drawn along.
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

    // Screen position of the raw (pre-scope) aim direction. Scoped, the camera stays on that same fixed
    // ray, so this projects to screen centre; the method is kept as the single "where is the fixed
    // crosshair this frame" helper (and still works if the scope camera binding is reintroduced).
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


