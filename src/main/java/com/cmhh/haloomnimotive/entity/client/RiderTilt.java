package com.cmhh.haloomnimotive.entity.client;

import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import dev.kosmx.playerAnim.core.util.Vec3f;
import com.cmhh.haloomnimotive.pack.model.PlayerAnimationDef;
import com.cmhh.haloomnimotive.pack.model.SeatDef;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import org.joml.Quaternionf;
import org.joml.Matrix4f;
import net.minecraft.util.Mth;

/**
 * Tilts a vehicle crew member WITH the hull, on top of whatever seat animation is playing.
 *
 * <p>PlayerAnimator applies the {@code body} channel's rotation to the WHOLE player pose stack
 * ({@code PlayerRendererMixin.applyBodyTransforms}), and {@code AnimationStack} chains layers: each layer
 * receives the value the layers below produced as its default. This layer is registered at a HIGHER priority
 * than {@link RiderAnimations}' clip layer, so it adds the hull's attitude to the pose instead of replacing it.
 *
 * <p>Only {@code body} ROTATION is touched, so the seat clips (which use {@code torso}/limb channels) keep
 * working. Radians, same sign convention as the hull model: {@code X(pitch) * Z(roll)}. First person is left
 * alone - the hull tilt would twist the first-person arms.
 */
public final class RiderTilt implements IAnimation {

    private static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath("haloomnimotive", "rider_tilt");

    private final AbstractClientPlayer player;
    private float partialTick;

    private RiderTilt(AbstractClientPlayer player) {
        this.player = player;
    }

    /** Register the layer. Call once from the client setup, next to {@link RiderAnimations#register()}. */
    public static void register() {
        // 1500 > RiderAnimations' 1000: the stack runs higher priorities later, so this composes ON TOP of the
        // seat clip instead of being overwritten by it.
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(ID, 1500, RiderTilt::new);
    }

    @Override
    public boolean isActive() {
        return this.player.getVehicle() instanceof VehicleWheelEntity;
    }

    @Override
    public void setupAnim(float partialTick) {
        this.partialTick = partialTick;
    }

    /**
     * How far the rendered HEAD may turn away from the (locked) body, in degrees. 120 = 240 degrees total: the head
     * can swing 120 to one side and 120 to the other.
     */
    private static final float HEAD_LOCK_DEG = 120.0f;

    // `lock body` also limits the rendered HEAD: with the torso pinned to the hull, a head that follows the view
    // all the way round reads as the lock doing nothing.
    //
    // `def` is the pose the head currently has - AnimationApplier.updatePart passes `part.xRot/yRot/zRot` in as the
    // default - so it already carries the vanilla "look minus body" yaw (or a clip's own head value). Only that
    // yaw is clamped; the pitch and roll pass through. Written back into the PART only, never into the entity, so
    // the player's view/aim (`yRot`/`xRot`, the camera and the turret request) is untouched.
    private Vec3f headTransform(Vec3f def) {
        if (!(this.player.getVehicle() instanceof VehicleWheelEntity vehicle)) {
            return def;
        }
        SeatDef seat = vehicle.seatOf(this.player);
        PlayerAnimationDef animation = seat == null ? null : seat.animation();
        if (animation == null || !animation.lockBody()) {
            return def;
        }
        float yawDegrees = Mth.wrapDegrees(def.getY() * (180.0f / (float) Math.PI));
        float clamped = Mth.clamp(yawDegrees, -HEAD_LOCK_DEG, HEAD_LOCK_DEG);
        if (clamped == yawDegrees) {
            return def;
        }
        return new Vec3f(def.getX(), clamped * Mth.DEG_TO_RAD, def.getZ());
    }

    @Override
    public Vec3f get3DTransform(String part, TransformType type, float delta, Vec3f def) {
        if (type != TransformType.ROTATION || FirstPersonMode.isFirstPersonPass()) {
            return def;
        }
        if ("head".equals(part)) {
            return this.headTransform(def);
        }
        if (!"body".equals(part)) {
            return def;
        }
        if (!(this.player.getVehicle() instanceof VehicleWheelEntity vehicle)) {
            return def;
        }
        // The rider's ATTITUDE follows the hull: Y(180 - yaw) * X(pitch) * Z(roll) is the hull's transform
        // (VehicleWheelRenderer, bounce included via getPitch/getRoll), and the player model already carries its
        // own Y(180 - bodyYaw), so only the attitude part is added here. Do NOT add a yaw term to "match the hull
        // exactly" - that rotates every rider onto the vehicle's heading and looks like `lock body` being active
        // on every seat.
        //
        // It can NOT be fed as plain X/Z angles either: PlayerAnimator applies the `body` channel as
        // Z(z) * Y(y) * X(x) (Z first, X last), the OPPOSITE order from the hull's X * Z. With one axis at zero
        // both agree, but a rollover has pitch and roll large at the same time and the two orders are different
        // orientations - that is what made the flip look mirrored. So the wanted orientation is built as a
        // quaternion and decomposed into the Z-Y-X Euler the library expects (formulas checked numerically
        // against JOML: worst axis error 0.03 degrees over 600 random attitudes).
        // getPitch/getRoll are exactly what the hull MODEL renders with (interpolated fit + landing bounce).
        float pitch = vehicle.getPitch(this.partialTick);
        float roll = vehicle.getRoll(this.partialTick);
        if (pitch == 0.0f && roll == 0.0f) {
            return def;
        }
        Quaternionf wanted = new Quaternionf()
                .rotateX(pitch * Mth.DEG_TO_RAD)
                .rotateZ(roll * Mth.DEG_TO_RAD);
        Matrix4f m = wanted.get(new Matrix4f());
        float z = (float) Math.atan2(m.get(0, 1), m.get(0, 0));
        float y = (float) Math.asin(-Mth.clamp(m.get(0, 2), -1.0f, 1.0f));
        float x = (float) Math.atan2(m.get(1, 2), m.get(2, 2));
        return def.add(new Vec3f(x, y, z));
    }
}
