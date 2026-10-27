package com.cmhh.haloomnimotive.pack.model;

import net.minecraft.resources.ResourceLocation;

// One weapon's visual spec (the `texture` object of a weapon entry, e.g.
// <pack>/data/attachments/turret/xm250grn.json):
//
//   "texture": {
//     "entity_texture": "default_vehicle:textures/weapon/shell.png",
//     "texture_size": 1,
//     "flash_texture": "default_vehicle:textures/weapon/flash.png",
//     "flash_size": 0.5,
//     "hud texture": "default_vehicle:textures/hud/m808_ap.png"
//   }
//
//   entityTexture - the round's texture while it is in flight. Null = the mod's built-in round texture.
//   textureSize   - the round's drawn half-size in blocks.
//   flashTexture  - the muzzle flash, drawn as a glow on SCREEN at the barrel tip when the weapon fires.
//                   Null = no glow.
//   flashSize     - the flash's half-size, in the same screen units as the reticle's sprite scale.
//   hudTexture    - the weapon's HUD plate (current weapon + the 0.3x next-weapon preview). Null = no
//                   texture HUD for this weapon.
//
// A texture that is named but missing from the resource pack is reported once and falls back to the built-in
// round texture, so a pack with a typo shows the normal round instead of the purple/black missing-texture tile.
public record WeaponTextureSpec(
        ResourceLocation entityTexture,
        float textureSize,
        ResourceLocation flashTexture,
        float flashSize,
        ResourceLocation hudTexture) {

    // The round's built-in texture (haloomnimotive:textures/entity/bullet.png).
    public static final ResourceLocation DEFAULT_ENTITY_TEXTURE =
            ResourceLocation.fromNamespaceAndPath("haloomnimotive", "textures/entity/bullet.png");

    // What the renderer used before this field existed, so a pack that omits `texture_size` is unchanged.
    public static final float DEFAULT_TEXTURE_SIZE = 0.25f;
    public static final float DEFAULT_FLASH_SIZE = 0.5f;

    // No `texture` block at all.
    public static final WeaponTextureSpec EMPTY =
            new WeaponTextureSpec(null, DEFAULT_TEXTURE_SIZE, null, DEFAULT_FLASH_SIZE, null);

    // The round texture to draw, never null.
    public ResourceLocation entityTextureOr() {
        return this.entityTexture != null ? this.entityTexture : DEFAULT_ENTITY_TEXTURE;
    }

    public boolean hasFlash() {
        return this.flashTexture != null;
    }

    // A spec with the round texture/size replaced (used when the named texture is missing from the pack).
    public WeaponTextureSpec withoutEntityTexture() {
        return new WeaponTextureSpec(null, this.textureSize, this.flashTexture, this.flashSize, this.hudTexture);
    }
}
