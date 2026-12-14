// SPDX-License-Identifier: MPL-2.0
package io.github.skinsatchel.core;

/**
 * Rotation of one preview: a resting angle (front, or the auto spin) plus whatever the player dragged on top.
 * After release the dragged part eases back to zero.
 */
public final class Turntable {
    public static final float FRONT_PITCH = -5;
    private float spin, dragYaw, dragPitch;
    private boolean held, released;

    /** The auto spin angle at this moment. Every preview reads the same clock, so they stay in step. */
    public static float clock(boolean clockwise, int speed, long nanos) {
        double degrees = (nanos / 1e9 * speed * 45) % 360;
        return wrap((float) (clockwise ? degrees : -degrees));
    }

    public float yaw() { return wrap(spin + dragYaw); }
    public float pitch() { return FRONT_PITCH + dragPitch; }
    public boolean held() { return held; }

    public void press(Settings.Rotation mode) {
        held = mode.drags();
    }

    public void drag(double dx, double dy) {
        if (!held) return;
        dragYaw = wrap(dragYaw + (float) dx * 2.5f);
        dragPitch = Math.max(-45, Math.min(55, dragPitch - (float) dy * 2.5f));
    }

    public void release() {
        released |= held;
        held = false;
    }

    /** @param shared the value of {@link #clock} for this frame */
    public void step(Settings.Rotation mode, float shared, float seconds) {
        if (!mode.drags()) release();
        if (held) return; // stands still under the mouse while the others keep spinning
        if (mode.spins()) {
            // After a drag, turn the gap to the shared angle into an offset, then ease that away.
            if (released) dragYaw = wrap(dragYaw + spin - shared);
            spin = shared;
        } else {
            spin = ease(spin, seconds);
        }
        released = false;
        dragYaw = ease(dragYaw, seconds);
        dragPitch = ease(dragPitch, seconds);
    }

    /** Smoothly toward zero, at the same pace whatever the frame rate. */
    public static float ease(float value, float seconds) {
        float next = value * (float) Math.exp(-9 * seconds);
        return Math.abs(next) < 0.01f ? 0 : next;
    }

    /** Same angle in the range -180 to 180, so the return takes the short way. */
    static float wrap(float degrees) {
        float d = degrees % 360;
        return d > 180 ? d - 360 : d < -180 ? d + 360 : d;
    }
}
