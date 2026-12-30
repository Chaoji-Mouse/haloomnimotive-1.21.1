package com.cmhh.haloomnimotive.entity.client;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.HaloOmniMotiveClient;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;
import com.cmhh.haloomnimotive.pack.model.BaseVehicleData;
import com.cmhh.haloomnimotive.pack.model.LightBloomDef;
import com.cmhh.haloomnimotive.pack.model.ResolvedVehicle;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector4f;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Chassis `light_bloom` glows, drawn on SCREEN as additive texture blits.
//
// Why screen space: a lamp is a brightness cue, not a world quad. A world-space billboard is dimmed by fog
// and lighting and disappears at range, and it z-fights / pokes through the body. Here each lamp bone is
// projected through the frame's camera and its texture is blitted at that pixel, exactly like the rocket's
// `flash_texture` (BulletGlowLayer). The result is crisp at any distance, unaffected by world light, and the
// draw happens in the HUD pass so the car body can never clip it.
//
// The glow is not "always at full size": it is a lamp, so its size is driven by the data's angular cone and
// by distance. For every entry:
//
//   size = textureNativeHeight * entry.size * SCREEN_SCALE
//          * (1 - distance / entry.distance)          // 1 at the lamp, 0 at max range
//          * yawFactor * pitchFactor                  // 1 on the lamp's line direction, 0 at the range edge
//
// The angle is measured from the entry's LAMP ASSEMBLY (the average of its bones) to the CAMERA, expressed in
// the vehicle's frame, against the entry's `line direction` / `line pitch`. That is what makes a headlight
// (line 0 = forward) visible from in front and invisible from behind, and a tail light (line 180 = rear) the
// other way round. Using the assembly's centre (not each bone) keeps all lamps of a group coherent: the outer
// lamps of a close car do not fall outside a narrow cone and switch off individually. Because the angle range
// is per-axis, the glow also fades toward the corners rather than switching on/off at a circle.
//
// The lamp positions come from the BASE model's bones. GeckoLib renders model pivots at 1/16 block, so the
// rest-pose pivot chain is converted with that same scale (not the chassis `model scale`, which is the
// physics/OBB convention). The vehicle's render yaw plus visual pitch/roll are applied so the glow stays on
// the lamp while the body leans.
public final class VehicleLightBloomRenderer {
    private VehicleLightBloomRenderer() {
    }

    // Only vehicles near the camera are considered; the data's own `distance` is the real per-lamp gate.
    private static final double CULL_RANGE = 128.0;
    // The line-of-sight clip stops this far short of the lamp, so the block the lamp is sitting against
    // does not register as an occluder.
    private static final double OCCLUSION_EPS = 0.15;

    // How large a texture-native pixel is on screen. `size` in the data is a multiplier of this, so the m12
    // 32x16 bloom drawn at `size: 1` has a 32x64 px maximum footprint (height 16 * 2, width 2x that).
    // Screen-space glows need to be readable from a distance, so they are deliberately not 1:1 texture
    // pixels; lower this to make every lamp smaller, or raise the per-entry `size`.
    private static final double SCREEN_SCALE = 2.0;
    private static final int MAX_PIXELS = 512;

    // Lateral-G threshold for the `turning left/right` conditions. The sign matches getDisplayLatG
    // (- = left, + = right), and the value is small enough to catch a normal turn without flickering at rest.
    private static final double TURN_LAT_G = 0.08;

    // Baked-model bone pivot chains are immutable; cache the vehicle-local position per (model, bone).
    private static final Map<String, Vec3> BONE_LOCAL = new HashMap<>();
    // PNG dimensions, so a pack can use any bloom resolution and still get its full texture sampled.
    private static final Map<ResourceLocation, int[]> TEXTURE_SIZES = new HashMap<>();

    public static void render(GuiGraphics gui, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 camPos = camera.getPosition();
        Quaternionf invRot = new Quaternionf(camera.rotation()).conjugate();
        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();
        // The REAL world-pass projection captured at AFTER_WEATHER (see HaloOmniMotiveClient.worldProjection):
        // recomputing it from the FOV option misses vanilla dynamic FOV and other mods' changes, which
        // shifts an off-centre overlay away from the model.
        Matrix4f projection = HaloOmniMotiveClient.worldProjection;

        AABB around = new AABB(camPos, camPos).inflate(CULL_RANGE);
        List<VehicleWheelEntity> vehicles = mc.level.getEntitiesOfClass(VehicleWheelEntity.class, around);
        if (vehicles.isEmpty()) {
            return;
        }

        RenderSystem.enableBlend();
        // Additive: a lamp brightens what is behind it. Plain alpha over a bright sky reads as nothing.
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

        boolean any = false;
        for (VehicleWheelEntity vehicle : vehicles) {
            ResolvedVehicle resolved = vehicle.getResolvedVehicle();
            if (resolved == null) {
                continue;
            }
            BaseVehicleData base = resolved.base();
            List<LightBloomDef> blooms = base.lightBlooms();
            if (blooms.isEmpty()) {
                continue;
            }
            for (LightBloomDef bloom : blooms) {
                if (bloom.condition() != null && !matches(vehicle, bloom.condition())) {
                    continue;
                }
                // Resolve the group's lamp positions once. The group anchor is their average: the data
                // describes one lamp assembly (headlights, one tail-light bar), so distance and the
                // visibility cone belong to the ASSEMBLY. Using each bone's own position would make the
                // outer lamps of a close car fall outside a narrow cone and switch off individually.
                Vec3 sum = Vec3.ZERO;
                List<Vec3> lights = new ArrayList<>();
                for (String boneName : bloom.bones()) {
                    Vec3 local = boneLocal(base, boneName);
                    if (local == null) {
                        continue;
                    }
                    sum = sum.add(local);
                    lights.add(lightWorld(vehicle, local, partialTick));
                }
                if (lights.isEmpty()) {
                    continue;
                }
                Vec3 groupLocal = sum.scale(1.0 / lights.size());
                Vec3 groupWorld = lightWorld(vehicle, groupLocal, partialTick);
                double distance = camPos.distanceTo(groupWorld);
                if (distance > bloom.distance() || distance < 1.0e-4) {
                    continue;
                }
                double distanceFactor = Mth.clamp(1.0 - distance / bloom.distance(), 0.0, 1.0);
                double angleFactor = angleFactor(vehicle, groupWorld, camPos, bloom, partialTick);
                if (distanceFactor <= 0.0 || angleFactor <= 0.0) {
                    continue;
                }

                int[] texture = textureSize(mc, bloom.texture());
                int height = (int) Math.round(texture[1] * bloom.size() * SCREEN_SCALE
                        * distanceFactor * angleFactor);
                if (height < 1) {
                    continue;
                }
                int width = (int) Math.round((double) height * texture[0] / texture[1]);
                if (width < 1) {
                    continue;
                }
                if (width > MAX_PIXELS || height > MAX_PIXELS) {
                    double downscale = MAX_PIXELS / (double) Math.max(width, height);
                    width = Math.max(1, (int) Math.round(width * downscale));
                    height = Math.max(1, (int) Math.round(height * downscale));
                }

                for (Vec3 light : lights) {
                    Vector4f rel = new Vector4f((float) (light.x - camPos.x),
                            (float) (light.y - camPos.y), (float) (light.z - camPos.z), 1.0f);
                    rel.rotate(invRot);
                    if (rel.z() >= 0.0f) {
                        continue; // behind the camera
                    }
                    projection.transform(rel);
                    if (rel.w() == 0.0f) {
                        continue;
                    }
                    double sx = ((rel.x() / rel.w()) * 0.5 + 0.5) * screenW;
                    double sy = (1.0 - ((rel.y() / rel.w()) * 0.5 + 0.5)) * screenH;
                    if (!Double.isFinite(sx) || !Double.isFinite(sy)) {
                        continue;
                    }
                    if (sx < -width || sy < -height || sx > screenW + width || sy > screenH + height) {
                        continue; // off screen
                    }
                    // The HUD pass is on top of the world, so without a line-of-sight test the glow would
                    // shine through walls. Only blocks are tested - the car's own hull is an entity and must
                    // not occlude its own lamps.
                    if (isOccluded(mc, camPos, light)) {
                        continue;
                    }

                    int x = (int) Math.round(sx) - width / 2;
                    int y = (int) Math.round(sy) - height / 2;
                    // SCALED blit: the destination size (width/height) is separate from the SOURCE region
                    // (uWidth/vHeight). Passing the destination size as the source region - which the
                    // 10-arg overload does - makes UVs go past 1.0 and TILES the glow (a 32x16 texture
                    // drawn at 64x32 becomes a 2x2 grid of copies). The 11-arg overload keeps the source
                    // at the full native image and stretches it to the destination.
                    gui.blit(bloom.texture(), x, y, width, height, 0.0f, 0.0f,
                            texture[0], texture[1], texture[0], texture[1]);
                    any = true;
                }
            }
        }

        if (any) {
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        }
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    // Whether the entry's condition currently holds. The states are OR-ed (the m12 headlight entry lists all
    // of them, which would be impossible as an AND); the caller handles a null condition as "always".
    private static boolean matches(VehicleWheelEntity vehicle, LightBloomDef.Condition condition) {
        // No key, no light: every lamp (head, tail, brake, reverse, indicator) is dead until the vehicle is
        // ignited - that is the whole point of the ignition being a state rather than "someone is sitting in it".
        if (!vehicle.isEngineRunning()) {
            return false;
        }
        if (condition.driving()) {
            return true;
        }
        if (condition.braking() && vehicle.isBraking()) {
            return true;
        }
        if (condition.reversing() && vehicle.isReversing()) {
            return true;
        }
        double latG = vehicle.getDisplayLatG();
        if (condition.turningLeft() && latG < -TURN_LAT_G) {
            return true;
        }
        if (condition.turningRight() && latG > TURN_LAT_G) {
            return true;
        }
        return false;
    }

    // 0..1 multiplier from the angle between the lamp's line direction and the direction from the lamp to
    // the camera. 1 on the line, 0 at the data's yaw/pitch range edge; the two axes multiply so corners fade.
    private static double angleFactor(VehicleWheelEntity vehicle, Vec3 light, Vec3 camPos,
                                      LightBloomDef bloom, float partialTick) {
        float yaw = Mth.rotLerp(partialTick, vehicle.yRotO, vehicle.getYRot());
        // World -> vehicle-local direction: invert the render transform used for the lamp positions
        // (Ry(-yaw) * Rx(-pitch) * Rz(-roll)), so the authored line direction is compared in the SAME
        // (car-body) frame the lights are bolted to - a pitching/rolling car's beam tilts with it.
        Vec3 toCam = camPos.subtract(light).yRot((float) Math.toRadians(yaw));
        toCam = rotX(toCam, vehicle.getPitch(partialTick));
        toCam = rotZ(toCam, vehicle.getRoll(partialTick));
        double horizontal = Math.hypot(toCam.x, toCam.z);
        double camYaw = Math.toDegrees(Math.atan2(toCam.x, toCam.z)); // 0 = vehicle forward (+Z)
        double camPitch = Math.toDegrees(Math.atan2(toCam.y, horizontal)); // + = camera above the lamp
        double yawError = Math.abs(Mth.wrapDegrees(camYaw - bloom.lineDirection()));
        double pitchError = Math.abs(Mth.wrapDegrees(camPitch - bloom.linePitch()));
        // The authored fields are HALF-angles: the glow fades to zero at that deviation from the line
        // direction (the full cone is twice the value). This is wide enough for the default chase camera
        // to still see the tail lights from above/behind.
        double yawFactor = 1.0 - yawError / bloom.yawAngleRange();
        double pitchFactor = 1.0 - pitchError / bloom.pitchAngleRange();
        return Mth.clamp(yawFactor, 0.0, 1.0) * Mth.clamp(pitchFactor, 0.0, 1.0);
    }

    // Vehicle-local rest-pose position of a base-model bone. GeckoLib keeps the pivot in ABSOLUTE model
    // space (Blockbench publishes absolute pivots), so the bone's own pivot is its rest position - do not
    // sum the ancestors. The same conversion is used by SeatCameraAnchor.mountLocal: 1/16 block per model
    // unit, with model x/z mirrored to the vehicle frame by the renderer's 180-degree yaw pose.
    private static Vec3 boneLocal(BaseVehicleData base, String boneName) {
        String key = base.model() + "|" + boneName;
        Vec3 cached = BONE_LOCAL.get(key);
        if (cached != null) {
            return cached;
        }
        BakedGeoModel baked = GeckoLibCache.getBakedModels().get(base.model());
        if (baked == null) {
            return null;
        }
        GeoBone bone = baked.getBone(boneName).orElse(null);
        if (bone == null) {
            return null;
        }
        Vec3 local = new Vec3(-bone.getPivotX() / 16.0, bone.getPivotY() / 16.0, -bone.getPivotZ() / 16.0);
        BONE_LOCAL.put(key, local);
        return local;
    }

    // Vehicle-local -> world with the frame's interpolated vehicle pose and visual pitch/roll. The renderer
    // applies YP(180-yaw) * XP(pitch) * ZP(roll); moving the mirror into the local vector leaves
    // Rx(-pitch) * Rz(-roll) in the vehicle frame (the 180-degree yaw flips both X and Z, hence the signs).
    private static Vec3 lightWorld(VehicleWheelEntity vehicle, Vec3 local, float partialTick) {
        Vec3 p = rotZ(local, -vehicle.getRoll(partialTick));
        p = rotX(p, -vehicle.getPitch(partialTick));
        float yaw = Mth.rotLerp(partialTick, vehicle.yRotO, vehicle.getYRot());
        p = p.yRot((float) Math.toRadians(-yaw));
        // Match LevelRenderer.renderEntity exactly: it interpolates xOld/yOld/zOld (the render-interpolation
        // fields), not xo/yo/zo (those are also touched by absMoveTo / teleports and can disagree for a
        // tick). Using the wrong pair leaves the glow one tick behind the model after a teleport/seat move.
        double x = Mth.lerp(partialTick, vehicle.xOld, vehicle.getX());
        double y = Mth.lerp(partialTick, vehicle.yOld, vehicle.getY()) + vehicle.suspensionOffsetYAt(partialTick);
        double z = Mth.lerp(partialTick, vehicle.zOld, vehicle.getZ());
        return p.add(x, y, z);
    }

    // Rotation about X by `deg` (right-handed; same convention as SeatCameraAnchor's helper).
    private static Vec3 rotX(Vec3 v, double deg) {
        double r = Math.toRadians(deg);
        double c = Math.cos(r);
        double s = Math.sin(r);
        return new Vec3(v.x, v.y * c - v.z * s, v.y * s + v.z * c);
    }

    // Rotation about Z by `deg` (right-handed).
    private static Vec3 rotZ(Vec3 v, double deg) {
        double r = Math.toRadians(deg);
        double c = Math.cos(r);
        double s = Math.sin(r);
        return new Vec3(v.x * c - v.y * s, v.x * s + v.y * c, v.z);
    }

    // Whether a solid block sits between the camera and the lamp. Block COLLIDER shapes only, so a lamp on
    // the far side of a glass pane or a non-solid block still shows, and entities never occlude a lamp.
    private static boolean isOccluded(Minecraft mc, Vec3 camPos, Vec3 light) {
        Vec3 to = light;
        double len = camPos.distanceTo(to);
        if (len < 1.0e-3) {
            return false;
        }
        Vec3 dir = to.subtract(camPos).scale(1.0 / len);
        Vec3 end = camPos.add(dir.scale(Math.max(0.0, len - OCCLUSION_EPS)));
        BlockHitResult hit = mc.level.clip(new ClipContext(camPos, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
        return hit.getType() != HitResult.Type.MISS;
    }

    // PNG dimensions of a pack bloom texture, cached. The texture manager call makes sure the resource is
    // registered/loaded for this frame; the resource read is only for the native size, so a pack can ship
    // 32x16, 64x32 or any other aspect and still have its whole image sampled.
    private static int[] textureSize(Minecraft mc, ResourceLocation texture) {
        int[] cached = TEXTURE_SIZES.get(texture);
        if (cached != null) {
            return cached;
        }
        int width = 32;
        int height = 16;
        mc.getTextureManager().getTexture(texture);
        var resource = mc.getResourceManager().getResource(texture);
        if (resource.isPresent()) {
            try (InputStream in = resource.get().open(); NativeImage image = NativeImage.read(in)) {
                width = Math.max(1, image.getWidth());
                height = Math.max(1, image.getHeight());
            } catch (IOException e) {
                HaloOmniMotive.LOGGER.warn("Cannot read light_bloom texture {}: {}", texture, e.getMessage());
            }
        }
        int[] size = {width, height};
        TEXTURE_SIZES.put(texture, size);
        return size;
    }
}
