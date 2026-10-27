package com.cmhh.haloomnimotive.pack.model;

import java.util.List;

import net.minecraft.resources.ResourceLocation;

/**
 * First-person gunner sight housing / scope overlay (`view.first-person offset.screen cover`).
 *
 * <p>The pack may author a plain texture id or an object:
 * <pre>
 * "screen cover": {
 *   "default texture": [
 *     "default_vehicle:textures/hud/m808_screen.png",
 *     "default_vehicle:textures/hud/tv_screen.png"
 *   ],
 *   "zoom texture": "",
 *   "stretch": true,
 *   "zoom stretch": false
 * }
 * </pre>
 *
 * <ul>
 *   <li>{@code default texture} - drawn in normal first person. A string or a LIST of strings; layers are
 *       composited in list order, with <b>index 0 on top</b> (the list is drawn last-to-first).</li>
 *   <li>{@code zoom texture} - optional replacement layers while the gunner is zoomed (RMB); empty/absent
 *       keeps the default layers. Same string-or-list and index-0-on-top rule.</li>
 *   <li>{@code stretch} - stretch every default layer over the whole screen; false = draw each at its
 *       PNG's native pixel size, centred.</li>
 *   <li>{@code zoom stretch} - the same choice for the zoom layers.</li>
 * </ul>
 * The PNG alpha is honoured: transparent areas show the layers below/the world, opaque borders are the
 * sight housing. Drawn before the HUD reticles so the crosshair/centre dot stay on top.
 */
public record ScreenCover(
        List<ResourceLocation> defaultTextures,
        List<ResourceLocation> zoomTextures,
        boolean stretch,
        boolean zoomStretch) {

    public ScreenCover {
        defaultTextures = List.copyOf(defaultTextures);
        zoomTextures = List.copyOf(zoomTextures);
    }

    public boolean isEmpty() {
        return this.defaultTextures.isEmpty() && this.zoomTextures.isEmpty();
    }
}
