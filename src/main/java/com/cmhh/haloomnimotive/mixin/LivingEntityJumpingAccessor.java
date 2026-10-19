package com.cmhh.haloomnimotive.mixin;

import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// Read access to LivingEntity.jumping, which is protected. The vehicle handbrake (SPACE) rides on
// the vanilla jump flag: LocalPlayer copies input.jumping into it every tick, and the server's
// ServerPlayer receives the same flag through ServerboundPlayerInputPacket -> setPlayerInput. That
// makes it the one driving input that is already synced with no packet of our own, so the driver's
// prediction and the server's simulation see the handbrake on the same tick.
//
// A mixin accessor rather than reflection: this is read once per physics tick for the driven
// vehicle, and a generated getter is both faster and type-safe.
@Mixin(LivingEntity.class)
public interface LivingEntityJumpingAccessor {
    @Accessor("jumping")
    boolean hmIsJumping();
}
