package com.cmhh.haloomnimotive.menu.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;

import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;

import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

// Shared base for GeckoLib model previews rendered inside a GUI viewport rectangle.
// Camera controls: scroll wheel = zoom, left-drag = pan, right-drag = orbit. Output is clipped to the
// viewport (scissor) so the model can extend past it without showing. Subclasses only supply the model
// source through the four hooks; all camera / bounding-box / mouse handling lives here.
public abstract class GuiViewport {
    protected static final float MIN_ZOOM = 2.0f;
    protected static final float MAX_ZOOM = 200.0f;
    protected static final float ZOOM_STEP = 1.15f;
    protected static final float ROTATE_SPEED = 0.8f;

    // Camera state. zoom < 0 means "auto-fit on first render".
    protected float zoom = -1.0f;
    protected float panX;
    protected float panY;
    protected float rotY = DEFAULT_ROTY;
    protected float rotX = DEFAULT_ROTX;

    // Screen-pixel upward offset for the model's default position (the visible area is higher than
    // the full-canvas center because the info/chassis/parts panels hug the edges).
    private static final float CENTER_Y_OFFSET = 40.0f;

    // The camera stays at or above the horizontal - negative pitch looks down from above (depression,
    // the natural view), positive pitch would be under the vehicle looking up, which is not allowed.
    private static final float MIN_PITCH = -89.0f;
    private static final float MAX_PITCH = 0.0f;
    private static final float ANIM_SMOOTH = 0.12f; // per-frame exponential factor for orbit tweens

    // Default view: the vehicle's front-left, seen from above (rotX negative = above the horizontal).
    private static final float DEFAULT_ROTY = 215.0f;
    private static final float DEFAULT_ROTX = -15.0f;

    private boolean animating;
    private float targetRotY, targetRotX, targetPanX, targetPanY;

    // Model bounding box in blocks (GeckoLib baked vertices are already in block units, /16'd).
    protected float bboxMinX, bboxMinY, bboxMinZ;
    protected float bboxMaxX, bboxMaxY, bboxMaxZ;
    protected boolean bboxReady;
    protected boolean dragging;
    protected int dragButton;

    // --- Subclass hooks ---

    /** Whether a model can be rendered right now (resources baked, animatable present). */
    protected abstract boolean canRender();

    /** The baked model to display. */
    protected abstract BakedGeoModel bakedModel();

    /** Hook run just before the model is drawn (e.g. apply the chassis default appearance). */
    protected void beforeRender(PoseStack pose, BakedGeoModel baked, MultiBufferSource.BufferSource bufferSource, float partialTick) {
    }

    /** Draw the model with the camera transform already applied. */
    protected abstract void renderModel(PoseStack pose, MultiBufferSource.BufferSource bufferSource, float partialTick);

    /** Re-fit the camera to a new model (zoom reset, bbox recomputed on next render). */
    protected void resetCamera() {
        this.bboxReady = false;
        this.zoom = -1.0f;
        this.panX = 0.0f;
        this.panY = 0.0f;
        this.animating = false;
    }

    /**
     * Smoothly orbit the camera so the given model-space point (an attachment bone) faces the camera,
     * keeping the rotation center at the bbox center - the model stays in place, only the view
     * rotates (tweened toward the target every rendered frame).
     */
    public void orbitToBone(Vector3f modelPos) {
        if (modelPos == null) {
            return;
        }
        if (!this.bboxReady) {
            if (!canRender()) {
                return; // resources not baked yet - the orbit applies on the next switch
            }
            computeBounds(bakedModel());
        }
        float cx = (this.bboxMinX + this.bboxMaxX) / 2.0f;
        float cy = (this.bboxMinY + this.bboxMaxY) / 2.0f;
        float cz = (this.bboxMinZ + this.bboxMaxZ) / 2.0f;
        float dx = modelPos.x() - cx;
        float dy = modelPos.y() - cy;
        float dz = modelPos.z() - cz;
        float r = (float) Math.sqrt(dx * dx + dz * dz);
        // Rotations so the bone's offset from the center points at the camera (screen offset ~0).
        this.targetRotY = (float) Math.toDegrees(Math.atan2(dx, dz));
        // The render's Y-negation flips the pitch sense, so a bone above the center needs -dy; the
        // camera is clamped to never go below the horizontal.
        this.targetRotX = clampPitch((float) Math.toDegrees(Math.atan2(-dy, r)));
        this.targetPanX = 0.0f;
        this.targetPanY = 0.0f;
        this.animating = true;
    }

    /** Smoothly rotate back to the default view (front-left from above), used for tags without a bone. */
    public void orbitToDefault() {
        this.targetRotY = DEFAULT_ROTY;
        this.targetRotX = clampPitch(DEFAULT_ROTX);
        this.targetPanX = 0.0f;
        this.targetPanY = 0.0f;
        this.animating = true;
    }

    private static float clampPitch(float pitch) {
        return Math.max(MIN_PITCH, Math.min(MAX_PITCH, pitch));
    }

    // Steps the camera toward the orbit target once per rendered frame (exponential smoothing).
    private void tickAnimation() {
        if (!this.animating) {
            return;
        }
        this.rotY = Mth.rotLerp(ANIM_SMOOTH, this.rotY, this.targetRotY);
        this.rotX = Mth.rotLerp(ANIM_SMOOTH, this.rotX, this.targetRotX);
        this.panX += (this.targetPanX - this.panX) * ANIM_SMOOTH;
        this.panY += (this.targetPanY - this.panY) * ANIM_SMOOTH;
        if (Math.abs(Mth.wrapDegrees(this.rotY - this.targetRotY)) < 0.1f
                && Math.abs(this.rotX - this.targetRotX) < 0.1f
                && Math.abs(this.panX - this.targetPanX) < 0.5f
                && Math.abs(this.panY - this.targetPanY) < 0.5f) {
            this.rotY = this.targetRotY;
            this.rotX = this.targetRotX;
            this.panX = this.targetPanX;
            this.panY = this.targetPanY;
            this.animating = false;
        }
    }

    /**
     * Renders the model into {@code viewport = (vx0, vy0, vx1, vy1)} in absolute screen pixels
     * (x2/y2 exclusive). Clipped to the viewport; anything outside is hidden.
     */
    public final void render(GuiGraphics guiGraphics, int vx0, int vy0, int vx1, int vy1, float partialTick) {
        if (!canRender())
            return; // resources not baked yet - skip this frame

        BakedGeoModel baked = bakedModel();
        if (baked.topLevelBones().isEmpty())
            return;

        if (!this.bboxReady)
            computeBounds(baked);
        if (this.zoom < 0.0f)
            fitZoom(vx0, vy0, vx1, vy1);

        tickAnimation(); // step the orbit tween (if any) toward its target

        float centerX = (vx0 + vx1) / 2.0f + this.panX;
        float centerY = (vy0 + vy1) / 2.0f + this.panY - CENTER_Y_OFFSET;

        MultiBufferSource.BufferSource bufferSource = Minecraft.getInstance().renderBuffers().bufferSource();
        PoseStack pose = guiGraphics.pose();
        pose.pushPose();
        guiGraphics.enableScissor(vx0, vy0, vx1, vy1);

        // GUI projection maps screen Y downward, so the model's Y-up axis is negated to show it
        // upright (same trick vanilla's inventory entity uses). z=50 puts the model inside the
        // visible depth range of the GUI projection.
        pose.translate(centerX, centerY, 50.0f);
        pose.scale(this.zoom, -this.zoom, this.zoom);
        // The Y-negation flips the sense of the orbit rotations, so apply them negated to keep
        // right-drag-rotates-right natural.
        pose.mulPose(Axis.XP.rotationDegrees(-this.rotX));
        pose.mulPose(Axis.YP.rotationDegrees(-this.rotY));
        pose.translate(-(this.bboxMinX + this.bboxMaxX) / 2.0f,
                -(this.bboxMinY + this.bboxMaxY) / 2.0f,
                -(this.bboxMinZ + this.bboxMaxZ) / 2.0f);

        // The model renders with depth test on so its own faces sort correctly (no far-over-near
        // "near-small-far-large" artifacts). The GUI's orthographic projection maps larger z to a
        // NEARER depth, so the model at z=50 would otherwise sit in front of the panels/buttons/text;
        // clearing the depth buffer right after lets everything drawn on top pass regardless.
        RenderSystem.enableDepthTest();
        beforeRender(pose, baked, bufferSource, partialTick);
        renderModel(pose, bufferSource, partialTick);
        bufferSource.endBatch(); // submit now so the scissor clip applies
        RenderSystem.clearDepth(1.0);
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, false);

        guiGraphics.disableScissor();
        pose.popPose();
    }

    public boolean mouseScrolled(int vx0, int vy0, int vx1, int vy1, double mouseX, double mouseY, double scrollY) {
        if (scrollY == 0.0 || !inside(mouseX, mouseY, vx0, vy0, vx1, vy1))
            return false;

        float next = this.zoom * (float) Math.pow(ZOOM_STEP, scrollY);
        this.zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, next));
        return true;
    }

    public boolean mouseClicked(int vx0, int vy0, int vx1, int vy1, double mouseX, double mouseY, int button) {
        if (!inside(mouseX, mouseY, vx0, vy0, vx1, vy1))
            return false;

        this.dragging = true;
        this.dragButton = button;
        return true;
    }

    public boolean mouseDragged(int vx0, int vy0, int vx1, int vy1, int button, double dragX, double dragY) {
        if (!this.dragging || button != this.dragButton)
            return false;

        if (button == 0) {
            this.panX += (float) dragX;
            this.panY += (float) dragY;
        } else if (button == 1) {
            // Mouse left -> model clockwise; the Y-negation in render flips the orbit sense, so both
            // axes are negated here to keep the drag direction natural. Pitch never goes below the
            // horizontal (no looking up from under the vehicle). A manual drag cancels the orbit tween.
            this.animating = false;
            this.rotY -= (float) (dragX * ROTATE_SPEED);
            this.rotX = clampPitch(this.rotX - (float) (dragY * ROTATE_SPEED));
        }
        return true;
    }

    public void mouseReleased() {
        this.dragging = false;
    }

    protected static boolean inside(double x, double y, int x0, int y0, int x1, int y1) {
        return x >= x0 && x < x1 && y >= y0 && y < y1;
    }

    // Approximate AABB from baked cube vertices (already in block units). Bone rotations are ignored,
    // good enough for initial centering/zoom.
    private void computeBounds(BakedGeoModel baked) {
        this.bboxMinX = this.bboxMinY = this.bboxMinZ = Float.MAX_VALUE;
        this.bboxMaxX = this.bboxMaxY = this.bboxMaxZ = -Float.MAX_VALUE;
        for (GeoBone bone : baked.topLevelBones())
            collectCubes(bone);

        if (this.bboxMinX > this.bboxMaxX)
            this.bboxMinX = this.bboxMinY = this.bboxMinZ = this.bboxMaxX = this.bboxMaxY = this.bboxMaxZ = 0.0f;

        this.bboxReady = true;
    }

    private void collectCubes(GeoBone bone) {
        for (GeoCube cube : bone.getCubes()) {
            for (GeoQuad quad : cube.quads()) {
                if (quad == null)
                    continue;
                for (GeoVertex vertex : quad.vertices()) {
                    Vector3f pos = vertex.position();
                    this.bboxMinX = Math.min(this.bboxMinX, pos.x());
                    this.bboxMinY = Math.min(this.bboxMinY, pos.y());
                    this.bboxMinZ = Math.min(this.bboxMinZ, pos.z());
                    this.bboxMaxX = Math.max(this.bboxMaxX, pos.x());
                    this.bboxMaxY = Math.max(this.bboxMaxY, pos.y());
                    this.bboxMaxZ = Math.max(this.bboxMaxZ, pos.z());
                }
            }
        }
        for (GeoBone child : bone.getChildBones())
            collectCubes(child);
    }

    private void fitZoom(int vx0, int vy0, int vx1, int vy1) {
        float bw = Math.max(1.0f, this.bboxMaxX - this.bboxMinX);
        float bh = Math.max(1.0f, this.bboxMaxY - this.bboxMinY);
        // < 1.0 leaves margin around the model so it reads as a background rather than filling the GUI.
        this.zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, Math.min((vx1 - vx0) / bw, (vy1 - vy0) / bh) * 0.45f));
    }
}
