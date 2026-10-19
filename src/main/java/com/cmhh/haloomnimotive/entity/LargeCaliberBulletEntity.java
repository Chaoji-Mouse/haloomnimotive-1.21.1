package com.cmhh.haloomnimotive.entity;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.pack.model.ExplosionDef;
import com.cmhh.haloomnimotive.pack.model.WeaponSoundSpec;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import javax.annotation.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import com.cmhh.haloomnimotive.pack.model.WeaponTextureSpec;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

// Ammunition projectile for the S1-4 turret system (haloomnimotive:large_caliber_bullet). The turret
// code spawns it from the barrel via LargeCaliberBulletEntity.shoot(...). Flight follows the pack's
// weapon spec: gravity (no drag in air), optional damage falloff from `decay start` metres to zero at
// `range`, and a hard `life`/`range` timeout on top of dying on impact. The pack's optional `explosion`
// object (ExplosionDef) turns the impact into a blast as well - see detonate(). Sub-classes of Projectile own
// their whole tick - Projectile.tick() only fires game events and tracks when the round left its
// owner. Collision resolution (raycast of the whole per-tick move, so even a multi-block-per-tick
// muzzle velocity can't tunnel) runs identically on every side, while damage is server-authoritative.
//
// Owner safety is vanilla Projectile behaviour: canHitEntity() excludes anything that shares the
// owner's root vehicle until the round has left that vehicle (leftOwner), so a gunner riding the
// firing vehicle can never shoot their own car or its riders - including the muzzle-on-the-hood case.
public class LargeCaliberBulletEntity extends Projectile {
    private static final float DEFAULT_DAMAGE = 8.0f;      // HP per hit (no-falloff fallback)
    private static final int DEFAULT_LIFE_TICKS = 200;     // hard lifetime fallback: 10 s
    private static final double WATER_DRAG = 0.9;          // per-tick velocity retention while submerged
    private static final double GRAVITY = 9.81;            // m/s^2 (bullets drop; vehicle physics uses the same)
    private static final double DT = 1.0 / 20.0;           // seconds per tick

    private float damage = DEFAULT_DAMAGE;                 // point-blank / no-falloff damage
    private double decayStart;                             // metres flown before damage starts falling off (0 = none)
    private double rangeM;                                 // metres flown before the round vanishes (0 = unlimited)
    private double distanceFlown;                          // metres travelled from the muzzle
    private int maxLifeTicks = DEFAULT_LIFE_TICKS;
    private ExplosionDef explosion = ExplosionDef.NONE;    // optional impact blast (pack `explosion` object)
    // The firing weapon's `sound` block, carried by the round so the impact can be scored against the RIGHT
    // gun's audio (see onHitEntity + ImpactSoundDispatcher). EMPTY for a round with no weapon behind it (the
    // /haloomi fire debug command), which is exactly the "this shot has no authored impact audio" case.
    private WeaponSoundSpec weaponSound = WeaponSoundSpec.EMPTY;

    // The round's look, SYNCED to every client (the renderer needs it, and it comes from the firing weapon's
    // pack data, which the client cannot know for a round spawned by someone else). Covers the in-flight
    // texture + size (`texture` block) and the `smoke trail` flag.
    private static final EntityDataAccessor<String> DATA_TEXTURE =
            SynchedEntityData.defineId(LargeCaliberBulletEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Float> DATA_TEXTURE_SIZE =
            SynchedEntityData.defineId(LargeCaliberBulletEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> DATA_SMOKE_TRAIL =
            SynchedEntityData.defineId(LargeCaliberBulletEntity.class, EntityDataSerializers.BOOLEAN);
    // The round's own glow (`flash_texture` / `flash_size`): a rocket motor or tracer bloom drawn around the
    // projectile as it flies - the shot's light, not a muzzle effect.
    private static final EntityDataAccessor<String> DATA_FLASH_TEXTURE =
            SynchedEntityData.defineId(LargeCaliberBulletEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Float> DATA_FLASH_SCALE =
            SynchedEntityData.defineId(LargeCaliberBulletEntity.class, EntityDataSerializers.FLOAT);

    public LargeCaliberBulletEntity(EntityType<? extends LargeCaliberBulletEntity> type, Level level) {
        super(type, level);
    }

    // --- Config (the turret sets these before/after shooting) ---
    public float getDamage() {
        return this.damage;
    }

    public void setDamage(float damage) {
        this.damage = Math.max(0.0f, damage);
    }

    // The round's look, set by the turret from the firing weapon's `texture` block and synced to clients.
    // `texture` null = the built-in round texture; `smokeTrail` draws the trailing smoke while it flies.
    public void setLook(@Nullable ResourceLocation texture, float textureSize, boolean smokeTrail) {
        this.entityData.set(DATA_TEXTURE, texture == null ? "" : texture.toString());
        this.entityData.set(DATA_TEXTURE_SIZE, textureSize > 0.0f ? textureSize
                : WeaponTextureSpec.DEFAULT_TEXTURE_SIZE);
        this.entityData.set(DATA_SMOKE_TRAIL, smokeTrail);
    }

    // The round's glow (`flash_texture`, drawn `flash_size` times the round's own half-size), or null for none.
    public void setGlow(@Nullable ResourceLocation flashTexture, float flashSize) {
        this.entityData.set(DATA_FLASH_TEXTURE, flashTexture == null ? "" : flashTexture.toString());
        this.entityData.set(DATA_FLASH_SCALE, flashSize > 0.0f ? flashSize : WeaponTextureSpec.DEFAULT_FLASH_SIZE);
    }

    @Nullable
    public ResourceLocation getLookFlashTexture() {
        String raw = this.entityData.get(DATA_FLASH_TEXTURE);
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        try {
            return ResourceLocation.parse(raw);
        } catch (Exception e) {
            return null; // malformed id: no glow rather than the missing-texture tile
        }
    }

    public float getLookFlashScale() {
        float v = this.entityData.get(DATA_FLASH_SCALE);
        return v > 0.0f ? v : WeaponTextureSpec.DEFAULT_FLASH_SIZE;
    }

    // The round's texture RL, or null for the built-in one.
    @Nullable
    public ResourceLocation getLookTexture() {
        String raw = this.entityData.get(DATA_TEXTURE);
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        try {
            return ResourceLocation.parse(raw);
        } catch (Exception e) {
            return null; // malformed id: draw the built-in round rather than the missing-texture tile
        }
    }

    public float getLookSize() {
        float v = this.entityData.get(DATA_TEXTURE_SIZE);
        return v > 0.0f ? v : WeaponTextureSpec.DEFAULT_TEXTURE_SIZE;
    }

    public boolean hasSmokeTrail() {
        return this.entityData.get(DATA_SMOKE_TRAIL);
    }

    // Damage falloff + max range (metres): full damage up to `decayStart`, linear down to 0 at `range`.
    public void setBallistics(double decayStart, double rangeM) {
        this.decayStart = Math.max(0.0, decayStart);
        this.rangeM = Math.max(0.0, rangeM);
    }

    public void setMaxLifeTicks(int maxLifeTicks) {
        this.maxLifeTicks = Math.max(1, maxLifeTicks);
    }

    // The blast this round leaves on impact (null -> none). See detonate().
    public void setExplosion(ExplosionDef explosion) {
        this.explosion = explosion == null ? ExplosionDef.NONE : explosion;
    }

    // The firing weapon's audio (null -> none), used ONLY for the entity-impact one-shots (hit / super_hit /
    // kill). Flight never reads it, so this is not synced: both ends only need the ballistics.
    public void setWeaponSound(WeaponSoundSpec sound) {
        this.weaponSound = sound == null ? WeaponSoundSpec.EMPTY : sound;
    }

    // Convenience spawn + fire (no falloff / default lifetime - e.g. the /haloomi fire debug command).
    // Adds a bullet owned by `owner` at `muzzle`, flying along `dir` at `speed` m/s dealing `damage` HP.
    // Caller is the server (level.addFreshEntity).
    public static LargeCaliberBulletEntity shoot(Level level, Entity owner, Vec3 muzzle, Vec3 dir,
            double speed, float damage) {
        return shoot(level, owner, muzzle, dir, speed, damage, 0.0, 0.0, DEFAULT_LIFE_TICKS, ExplosionDef.NONE,
                WeaponSoundSpec.EMPTY, WeaponTextureSpec.EMPTY, false);
    }

    // Full ballistic spawn used by the turret firing system (see VehicleWheelEntity.updateWeapons).
    // `weaponSound` is the firing weapon's audio, carried only for the impact one-shots; `weaponTexture` and
    // `smokeTrail` are the round's look (see WeaponTextureSpec).
    //
    // `dir` is a DIRECTION here and `speed` its magnitude (the weapon's `initial speed`). A round that inherits
    // the launcher's velocity instead calls the `velocity` overload: normalising here would silently discard
    // that inherited speed, which is exactly what let a fast vehicle catch its own shot.
    public static LargeCaliberBulletEntity shoot(Level level, Entity owner, Vec3 muzzle, Vec3 dir,
            double speed, float damage, double decayStart, double rangeM, int lifeTicks,
            ExplosionDef explosion, WeaponSoundSpec weaponSound, WeaponTextureSpec weaponTexture,
            boolean smokeTrail) {
        Vec3 v = dir.normalize();
        if (!Double.isFinite(v.x) || !Double.isFinite(v.y) || !Double.isFinite(v.z)) {
            v = new Vec3(1.0, 0.0, 0.0); // degenerate direction: never let NaN into the motion
        }
        return spawn(level, owner, muzzle, v.scale(Math.max(0.0, speed)), damage, decayStart, rangeM,
                lifeTicks, explosion, weaponSound, weaponTexture, smokeTrail);
    }

    // Spawn with an ALREADY COMPLETE velocity vector (metres per second), for rounds that carry the platform's
    // velocity as well as the muzzle's - see VehicleWheelEntity.fireWeapon.
    public static LargeCaliberBulletEntity shootVelocity(Level level, Entity owner, Vec3 muzzle, Vec3 velocity,
            float damage, double decayStart, double rangeM, int lifeTicks, ExplosionDef explosion,
            WeaponSoundSpec weaponSound, WeaponTextureSpec weaponTexture, boolean smokeTrail) {
        Vec3 v = velocity;
        if (!Double.isFinite(v.x) || !Double.isFinite(v.y) || !Double.isFinite(v.z)) {
            v = new Vec3(1.0, 0.0, 0.0); // degenerate: never let NaN into the motion
        }
        return spawn(level, owner, muzzle, v, damage, decayStart, rangeM, lifeTicks, explosion, weaponSound,
                weaponTexture, smokeTrail);
    }

    // The shared spawn tail: position, the round's look, and the finished velocity.
    private static LargeCaliberBulletEntity spawn(Level level, Entity owner, Vec3 muzzle, Vec3 velocity,
            float damage, double decayStart, double rangeM, int lifeTicks, ExplosionDef explosion,
            WeaponSoundSpec weaponSound, WeaponTextureSpec weaponTexture, boolean smokeTrail) {
        LargeCaliberBulletEntity bullet = new LargeCaliberBulletEntity(HaloOmniMotive.LARGE_CALIBER_BULLET_ENTITY.get(), level);
        bullet.setOwner(owner);
        bullet.setPos(muzzle.x, muzzle.y, muzzle.z);
        // Already a complete velocity: the direction/scaling is done by the callers (see shoot / shootVelocity).
        bullet.setDeltaMovement(velocity);
        bullet.setDamage(damage);
        bullet.setBallistics(decayStart, rangeM);
        bullet.setMaxLifeTicks(lifeTicks);
        bullet.setExplosion(explosion);
        bullet.setWeaponSound(weaponSound);
        // The round's look comes from the same weapon entry (see WeaponTextureSpec). Only a texture that is
        // actually present in the resource pack is synced: a named-but-missing file would otherwise render as
        // the missing-texture tile, so it falls back to the built-in round instead.
        if (weaponTexture != null && weaponTexture.entityTexture() != null
                && !textureExists(weaponTexture.entityTexture())) {
            HaloOmniMotive.LOGGER.warn("Weapon `texture`: {} is not in the resource pack - using the built-in round",
                    weaponTexture.entityTexture());
            weaponTexture = weaponTexture.withoutEntityTexture();
        }
        if (weaponTexture != null) {
            bullet.setLook(weaponTexture.entityTexture(), weaponTexture.textureSize(), smokeTrail);
            // The glow only applies when the flash texture is actually present, for the same reason as above.
            if (weaponTexture.flashTexture() != null) {
                if (textureExists(weaponTexture.flashTexture())) {
                    bullet.setGlow(weaponTexture.flashTexture(), weaponTexture.flashSize());
                } else {
                    HaloOmniMotive.LOGGER.warn("Weapon `texture`: {} is not in the resource pack - no round glow",
                            weaponTexture.flashTexture());
                }
            }
        }
        level.addFreshEntity(bullet);
        return bullet;
    }

    // Whether a round texture is actually present, so a typo in a pack shows the built-in round instead of the
    // purple/black missing-texture tile. Checked once per shot (spawning already walks the level).
    private static boolean textureExists(ResourceLocation rl) {
        try {
            return Minecraft.getInstance() == null
                    || Minecraft.getInstance().getResourceManager().getResource(rl).isPresent();
        } catch (Exception e) {
            return false;
        }
    }

    // The `smoke trail` puffs. Puffs are laid out ALONG the distance the round covered this tick rather than
    // one per tick: a round covers many metres per tick, so a single puff per tick reads as scattered dots with
    // gaps between them, and the faster the round the sparser the trail. One puff per SMOKE_SPACING metres
    // keeps the trail equally dense at every muzzle velocity.
    //
    // Client-side only (see tick()), and the puffs are given a small drift backwards along the flight plus a
    // little jitter, so the trail lags the round slightly instead of looking like a stack of dots.
    private void spawnTrailSmoke() {
        Vec3 v = this.getDeltaMovement();
        double speed = v.length();
        Vec3 back = speed > 1.0e-4 ? v.scale(-0.15 / speed) : Vec3.ZERO;

        // Walk the segment the round travelled this tick, dropping a puff every SMOKE_SPACING metres.
        Vec3 from = new Vec3(this.xo, this.yo, this.zo);
        Vec3 to = this.position();
        double span = from.distanceTo(to);
        int puffs = (int) Math.min(MAX_PUFFS_PER_TICK, Math.max(1, Math.round(span / SMOKE_SPACING)));
        for (int i = 0; i < puffs; i++) {
            // Evenly spaced along the segment, so consecutive ticks line up into a continuous trail.
            double t = (i + 0.5) / puffs;
            double px = from.x + (to.x - from.x) * t;
            double py = from.y + (to.y - from.y) * t;
            double pz = from.z + (to.z - from.z) * t;
            double jitter = 0.06;
            this.level().addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE,
                    px + back.x + (this.random.nextDouble() - 0.5) * jitter,
                    py + back.y + (this.random.nextDouble() - 0.5) * jitter,
                    pz + back.z + (this.random.nextDouble() - 0.5) * jitter,
                    back.x * 0.25, 0.008, back.z * 0.25);
        }
    }

    // Metres between puffs along the trail: smaller = denser. Overridable per weapon later if the pack ever
    // wants it; today every `smoke trail` round uses this.
    private static final double SMOKE_SPACING = 0.6;
    // Safety cap so a very fast round cannot flood the particle list in one tick.
    private static final int MAX_PUFFS_PER_TICK = 48;

    // Flight state (position/velocity/owner) is carried by the spawn packet, so every client mirrors the flight
    // locally. What the spawn packet does NOT carry is the round's LOOK: that comes from the firing weapon's
    // pack data, which only the server has resolved, so it is synced as entity data instead.
    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_TEXTURE, "");
        builder.define(DATA_TEXTURE_SIZE, WeaponTextureSpec.DEFAULT_TEXTURE_SIZE);
        builder.define(DATA_SMOKE_TRAIL, false);
        builder.define(DATA_FLASH_TEXTURE, "");
        builder.define(DATA_FLASH_SCALE, WeaponTextureSpec.DEFAULT_FLASH_SIZE);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("damage", this.damage);
        tag.putDouble("decayStart", this.decayStart);
        tag.putDouble("range", this.rangeM);
        tag.putDouble("distanceFlown", this.distanceFlown);
        tag.putInt("maxLifeTicks", this.maxLifeTicks);
        tag.putFloat("explRadius", this.explosion.radius());
        tag.putFloat("explDamage", this.explosion.damage());
        tag.putFloat("explKnockback", this.explosion.knockback());
        tag.putBoolean("explDestroyBlocks", this.explosion.destroyBlocks());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("damage")) {
            this.damage = tag.getFloat("damage");
        }
        if (tag.contains("decayStart")) {
            this.decayStart = tag.getDouble("decayStart");
        }
        if (tag.contains("range")) {
            this.rangeM = tag.getDouble("range");
        }
        if (tag.contains("distanceFlown")) {
            this.distanceFlown = tag.getDouble("distanceFlown");
        }
        if (tag.contains("maxLifeTicks")) {
            this.maxLifeTicks = Math.max(1, tag.getInt("maxLifeTicks"));
        }
        if (tag.contains("explRadius")) {
            this.explosion = new ExplosionDef(tag.getFloat("explRadius"), tag.getFloat("explDamage"),
                    tag.getFloat("explKnockback"), tag.getBoolean("explDestroyBlocks"));
        }
    }

    // Flight. `initial speed` is m/s, so each tick the round travels vel*DT metres (vel = m/s velocity,
    // DT = seconds/tick) - NOT the whole velocity as one giant per-tick step. The per-tick move is also
    // capped to the remaining effective range, so an airborne round stops at `range` exactly instead of
    // teleporting ~1000 m in a tick. Each tick the (short) move is swept BEFORE travelling (bounded
    // block + entity raycast), so a fast round still cannot pass through a wall or a target. On a hit the
    // vanilla chain routes into onHitEntity/onHitBlock below (which discard us); a deflectable target
    // (shield) instead bounces the round and it keeps flying next tick.
    @Override
    public void tick() {
        super.tick(); // Projectile.tick -> fires shoot game event once, updates leftOwner; Entity.tick -> baseTick()
        // `smoke trail`: the round leaves a short-lived trail behind it. Drawn on the CLIENT only - it is pure
        // presentation, so it is deliberately not synced (the server would send particles to nobody).
        if (this.level().isClientSide && this.hasSmokeTrail()) {
            this.spawnTrailSmoke();
        }
        Vec3 vel = this.getDeltaMovement(); // m/s
        // The round moves by setPos (no physical move/collision), so water is checked directly at its
        // position rather than via the movement collision flag.
        if (this.level().getFluidState(this.blockPosition()).is(FluidTags.WATER)) {
            vel = vel.scale(WATER_DRAG); // submerged: heavy drag, no gravity (the round stops shortly)
        } else {
            vel = vel.add(0.0, -GRAVITY * DT, 0.0); // airborne: ballistic drop
        }
        this.setDeltaMovement(vel);
        if (vel.lengthSqr() < 1.0e-8) {
            this.discard(); // stopped (e.g. water drag bled the speed off): done
            return;
        }

        // Per-tick travel (metres) = vel * DT; clamp to the remaining range so range kills land exactly.
        Vec3 move = vel.scale(DT);
        double remaining = this.rangeM > 0.0 ? this.rangeM - this.distanceFlown : Double.MAX_VALUE;
        double moveLen = Math.sqrt(move.lengthSqr());
        if (moveLen > remaining) {
            move = move.scale(remaining / moveLen);
        }
        if (move.lengthSqr() < 1.0e-10) {
            this.discard(); // already at the range cap
            return;
        }

        Vec3 pos = this.position();
        HitResult hit = sweptHit(pos, pos.add(move));
        if (hit.getType() != HitResult.Type.MISS) {
            this.hitTargetOrDeflectSelf(hit);
            if (this.isRemoved()) {
                return; // impacted: onHit discarded us
            }
            return; // deflected (shield): next tick follows the replaced motion
        }

        this.distanceFlown += move.length(); // metres travelled (drives the damage falloff + range kill)
        this.setPos(pos.x + move.x, pos.y + move.y, pos.z + move.z);
        this.checkInsideBlocks();

        // Ran out of flight before hitting anything: fired into the sky / past its effective range.
        // Evaluated on both sides so the client mirrors the server's removal (same simulation).
        if ((this.maxLifeTicks > 0 && this.tickCount >= this.maxLifeTicks)
                || (this.rangeM > 0.0 && this.distanceFlown >= this.rangeM)) {
            this.discard();
            return;
        }

        if (!this.level().isClientSide && (this.tickCount & 1) == 0) {
            // Faint crit spark tracer (placeholder - the turret pass swaps in a real tracer).
            ((ServerLevel) this.level()).sendParticles(ParticleTypes.CRIT,
                    this.getX(), this.getY(), this.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    // Swept hit test over the (short, range-bounded) [from, to] move: nearest block via level.clip,
    // nearest hittable entity via the vanilla entity search (excludes the owner's vehicle/riders through
    // canHitEntity), and the vehicle OBB hulls (VehicleWheelEntity.obbs) as the precise damage surface.
    // Block wins ties so rounds never pass through walls to hit something behind them.
    private HitResult sweptHit(Vec3 from, Vec3 to) {
        BlockHitResult block = this.level().clip(new ClipContext(from, to,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        boolean blockMiss = block.getType() == HitResult.Type.MISS;
        AABB box = new AABB(from, from).inflate(0.2).expandTowards(to.subtract(from)).inflate(1.0);
        EntityHitResult entity = ProjectileUtil.getEntityHitResult(this.level(), this, from, to, box, this::canHitEntity);

        // Vehicle OBB hits: a straight ray vs every nearby vehicle's authored hulls. The search is
        // wider than the vanilla-box one so hulls that stick out beyond a vehicle's vanilla box are
        // still found (a tank nose ahead of its box, for example).
        List<EntityHitResult> obbHits = new ArrayList<>();
        AABB wide = box.inflate(3.0);
        for (Entity e : this.level().getEntities(this, wide,
                e -> e instanceof VehicleWheelEntity v && v.hasObbs() && this.canHitEntity(e))) {
            Vec3 hit = ((VehicleWheelEntity) e).obbRayClip(from, to);
            if (hit != null) {
                obbHits.add(new EntityHitResult(e, hit));
            }
        }
        // A vanilla hit ON a vehicle with obbs is refined to the exact hull point; when the ray misses
        // every hull it was a graze on the vanilla box outside the authored shape (e.g. above a low
        // roof) - not a hit at all.
        if (entity != null && entity.getEntity() instanceof VehicleWheelEntity vehicle && vehicle.hasObbs()) {
            entity = null;
            for (EntityHitResult obb : obbHits) {
                if (obb.getEntity() == vehicle) {
                    entity = obb;
                    break;
                }
            }
        }

        HitResult best = block;
        double bestDist = blockMiss ? Double.MAX_VALUE : from.distanceToSqr(block.getLocation());
        if (entity != null) {
            double d = from.distanceToSqr(entity.getLocation());
            if (d <= bestDist) {
                best = entity;
                bestDist = d;
            }
        }
        for (EntityHitResult obb : obbHits) {
            double d = from.distanceToSqr(obb.getLocation());
            if (d <= bestDist) {
                best = obb;
                bestDist = d;
            }
        }
        return best;
    }

    // Damage at the current distance: full until `decayStart`, then linear down to 0 at `range`.
    private float effectiveDamage() {
        if (this.decayStart <= 0.0 || this.rangeM <= this.decayStart) {
            return this.damage;
        }
        if (this.distanceFlown <= this.decayStart) {
            return this.damage;
        }
        double t = (this.distanceFlown - this.decayStart) / (this.rangeM - this.decayStart);
        return this.damage * (float) Math.max(0.0, 1.0 - t);
    }

    // The round's impact blast, when the pack gave it one (see ExplosionDef). Routed through the vanilla
    // explosion so particles, the boom and the client-side knockback sync come for free, but with a
    // custom calculator that replaces vanilla's radius-scaled damage curve with the authored FLAT
    // `damage` (the pack asks for a fixed hit, not a big blast that grazes harder than it hits) and its
    // own `knockback` multiplier.
    private void detonate(Vec3 at) {
        if (!this.explosion.active()) {
            return;
        }
        ExplosionDef def = this.explosion;
        DamageSource source = this.damageSources().source(
                HaloOmniMotive.LARGE_CALIBER_BULLET_DAMAGE, this, this.getOwner());
        ExplosionDamageCalculator calculator = new ExplosionDamageCalculator() {
            @Override
            public boolean shouldDamageEntity(Explosion explosion, Entity entity) {
                return !isFriendly(entity);
            }

            @Override
            public float getEntityDamageAmount(Explosion explosion, Entity entity) {
                return def.damage(); // flat: no distance falloff inside the blast
            }

            @Override
            public float getKnockbackMultiplier(Entity entity) {
                return def.knockback();
            }
        };
        // `this` is the explosion's source entity, so the round itself is left out of the entity sweep.
        // `destroy blocks` picks the vanilla BLOCK interaction (terrain carved, drops spawned) over NONE
        // (damage and knockback only, world untouched).
        this.level().explode(this, source, calculator, at.x, at.y, at.z, def.radius(), false,
                def.destroyBlocks() ? Level.ExplosionInteraction.BLOCK : Level.ExplosionInteraction.NONE,
                ParticleTypes.EXPLOSION, ParticleTypes.EXPLOSION_EMITTER, SoundEvents.GENERIC_EXPLODE);
    }

    // Who the blast must not touch: the gunner who fired it and everyone sharing their root vehicle.
    // Mirrors canHitEntity's owner safety (Projectile spares the owner's vehicle while the round is
    // still aboard), so a point-blank round cannot blow up the car and crew that fired it.
    private boolean isFriendly(Entity entity) {
        Entity owner = this.getOwner();
        if (owner == null) {
            return false;
        }
        return entity == owner || entity.getRootVehicle() == owner.getRootVehicle();
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        Entity target = result.getEntity();
        if (!this.level().isClientSide) {
            float hitDamage = this.effectiveDamage(); // distance falloff applied at the impact point
            boolean connected = false;
            if (hitDamage > 0.0f) {
                // Direct = the round itself, causing = the shooter (gunner) - so kill credit and the
                // "was shot by" death message point at the player, and VehicleWheelEntity.hurt's
                // reliability damage reduction sees a Projectile direct entity.
                DamageSource source = this.damageSources().source(
                        HaloOmniMotive.LARGE_CALIBER_BULLET_DAMAGE, this, this.getOwner());
                connected = target.hurt(source, hitDamage);
                if (connected && target instanceof LivingEntity living && !living.isDeadOrDying()) {
                    // Gentle impact knockback away from the shot (magnitude fixed for now).
                    Vec3 dir = this.getDeltaMovement().normalize();
                    living.knockback(0.6, dir.x, dir.z);
                }
            }
            // The crew's impact feedback, scored off what the round actually did. Gated on `hurt()`'s answer
            // rather than on the round landing, so an invulnerable target (a shield deflection, a creative
            // player, an already-dying mob) does not report a hit that never registered - the same rule the
            // damage itself follows. See ImpactSoundDispatcher.
            if (connected) {
                ImpactSoundDispatcher.dispatch(target, hitDamage, this.weaponSound, result.getLocation(),
                        this.getOwner());
            }
            this.detonate(result.getLocation());
            // Incendiary impact: a burst of lava sparks off the target at the hit point.
            ((ServerLevel) this.level()).sendParticles(ParticleTypes.LAVA,
                    result.getLocation().x, result.getLocation().y, result.getLocation().z,
                    8, 0.2, 0.2, 0.2, 0.15);
        }
        this.discard();
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result); // lets hit-block behaviours react (Projectile base hook)
        if (!this.level().isClientSide) {
            this.detonate(result.getLocation());
            // Incendiary impact: a bigger lava-spark burst where the round strikes the block (the
            // block stays intact - armour damage is a later system).
            ((ServerLevel) this.level()).sendParticles(ParticleTypes.LAVA,
                    result.getLocation().x, result.getLocation().y, result.getLocation().z,
                    10, 0.3, 0.3, 0.3, 0.18);
        }
        this.discard();
    }
}



