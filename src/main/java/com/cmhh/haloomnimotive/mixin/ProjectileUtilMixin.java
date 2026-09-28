package com.cmhh.haloomnimotive.mixin;

import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Routes the vanilla interaction/hit pick through the vehicle OBB hulls. `ProjectileUtil
// .getEntityHitResult` is the single choke point of every entity ray test that matters here:
//   - GameRenderer.pick (crosshair targeting -> right-click interact, left-click attack),
//   - vanilla projectiles (arrows/tridents/fishing bobbers -> precise hull hits).
// Vanilla clips each entity's AABB, so only the vehicle's 2x2.2 core box was clickable/hittable;
// the authored hull (bumpers, turret, nose) was transparent. The injected tail competes the nearest
// OBB hit against the vanilla result over the same segment (never beyond it), refines a vanilla hit
// ON an obb-vehicle to the exact hull point, and drops such hits when they landed outside every hull
// (e.g. the top of the vanilla box above a low roof). Without OBB data or without a vehicle nearby
// the vanilla result is returned untouched.
@Mixin(ProjectileUtil.class)
public abstract class ProjectileUtilMixin {

    // Nearest OBB hit along [start, end] among nearby obb-vehicles. The search box is widened so
    // hulls that stick out beyond the vanilla box are still candidates; `capSqr` is the caller's
    // distance cap (Double.MAX_VALUE = none). Entities sharing the shooter's root vehicle are
    // skipped - the driver's eye sits inside their own body hull, and without this their crosshair
    // would lock onto it at distance 0.
    @Unique
    private static EntityHitResult haloomnimotive$nearestObbHit(Level level, Entity shooter, Vec3 startVec,
                                                                Vec3 endVec, AABB searchBox,
                                                                Predicate<Entity> filter, double capSqr) {
        EntityHitResult best = null;
        double bestDist = Double.MAX_VALUE;
        for (Entity e : level.getEntities(shooter, searchBox.inflate(3.0),
                en -> en instanceof VehicleWheelEntity v && v.hasObbs()
                        && en.getRootVehicle() != shooter.getRootVehicle()
                        && filter.test(en))) {
            Vec3 hit = ((VehicleWheelEntity) e).obbRayClip(startVec, endVec);
            if (hit == null) {
                continue;
            }
            double dist = startVec.distanceToSqr(hit);
            if (dist < bestDist && dist < capSqr) {
                bestDist = dist;
                best = new EntityHitResult(e, hit);
            }
        }
        return best;
    }

    // Competes an OBB hit against the vanilla result; null-safe both ways. Nearest wins, so a hull
    // point closer than a vanilla AABB hit takes over, and vanilla results on non-vehicular entities
    // are never displaced by a farther hull.
    @Unique
    private static EntityHitResult haloomnimotive$preferObbHit(EntityHitResult vanilla, EntityHitResult obb,
                                                               Vec3 startVec) {
        if (vanilla == null) {
            return obb;
        }
        if (obb == null) {
            return vanilla;
        }
        return startVec.distanceToSqr(obb.getLocation()) <= startVec.distanceToSqr(vanilla.getLocation())
                ? obb : vanilla;
    }

    @Inject(method = "getEntityHitResult(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;"
            + "Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;D)"
            + "Lnet/minecraft/world/phys/EntityHitResult;",
            at = @At("RETURN"), cancellable = true)
    private static void haloomnimotive$pickObbs(Entity shooter, Vec3 startVec, Vec3 endVec, AABB boundingBox,
                                                Predicate<Entity> filter, double distance,
                                                CallbackInfoReturnable<EntityHitResult> cir) {
        EntityHitResult vanilla = cir.getReturnValue();
        if (vanilla != null && vanilla.getEntity() instanceof VehicleWheelEntity v && v.hasObbs()) {
            // Refine the coarse AABB hit to the exact hull point, or drop it as a phantom when the
            // ray misses every hull.
            Vec3 hit = v.obbRayClip(startVec, endVec);
            vanilla = hit == null ? null : new EntityHitResult(v, hit);
        }
        EntityHitResult obb = haloomnimotive$nearestObbHit(shooter.level(), shooter, startVec, endVec,
                boundingBox, filter, distance);
        if (vanilla == null && obb == null) {
            return;
        }
        cir.setReturnValue(haloomnimotive$preferObbHit(vanilla, obb, startVec));
    }

    @Inject(method = "getEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;"
            + "Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;"
            + "Ljava/util/function/Predicate;F)Lnet/minecraft/world/phys/EntityHitResult;",
            at = @At("RETURN"), cancellable = true)
    private static void haloomnimotive$projectileObbs(Level level, Entity projectile, Vec3 startVec, Vec3 endVec,
                                                    AABB boundingBox, Predicate<Entity> filter, float inflation,
                                                    CallbackInfoReturnable<EntityHitResult> cir) {
        EntityHitResult vanilla = cir.getReturnValue();
        if (vanilla != null && vanilla.getEntity() instanceof VehicleWheelEntity v && v.hasObbs()) {
            Vec3 hit = v.obbRayClip(startVec, endVec);
            vanilla = hit == null ? null : new EntityHitResult(v, hit);
        }
        EntityHitResult obb = haloomnimotive$nearestObbHit(level, projectile, startVec, endVec,
                boundingBox, filter, Double.MAX_VALUE);
        if (vanilla == null && obb == null) {
            return;
        }
        cir.setReturnValue(haloomnimotive$preferObbHit(vanilla, obb, startVec));
    }
}
