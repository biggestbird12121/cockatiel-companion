package com.example.companion;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.Random;
import java.util.function.IntSupplier;

/**
 * Draws the 3D parrot in the world, client-side only (no entity is registered, so servers and other
 * players never see it). 26.x rendering: geometry is handed to the SubmitNodeCollector during
 * LevelRenderEvents.COLLECT_SUBMITS and replayed by the game when it draws.
 */
public class CompanionRenderer {
    private static final Identifier TEX = Identifier.fromNamespaceAndPath("companion", "textures/entity/companion.png");
    private static final Identifier TEX_BLINK = Identifier.fromNamespaceAndPath("companion", "textures/entity/companion_blink.png");

    /** 0 idle, 1 listening, 2 thinking, 3 speaking (set by CompanionClient). */
    public static IntSupplier mode = () -> 0;

    /** Snapshot of every animated value for one frame (the draw happens later than the update). */
    private record Anim(float wingL, float wingR, float bodyPitch, float bodyRoll,
                        float headPitch, float headYaw, float headRoll, float beak,
                        float crest, float tailPitch, float tailYaw, float feet, boolean blink) {}

    // model
    private static Part root, body, head, beakLower, crest1, crest2, crest3, wingL, wingR, tail, footL, footR;
    private static final float[] CREST_BASE = {-0.3f, -0.65f, -1.0f};

    // smoothed animation state
    private static float wingSpread = 0.12f, bodyPitch, headYaw, headRoll, crest = 0.1f, feet = 0.8f;
    private static Vec3 pos;
    private static float yaw;
    private static long last;
    private static int lastMode;
    private static float flapPhase;
    private static double flourishUntil, shakeUntil, nextShake = 6, nextBlink = 3, blinkUntil, nextLook = 2, lookUntil, lookYaw, lookRoll;
    private static final Random RNG = new Random();

    public static void init() {
        root = new Part(0, 0, 0);
        body = root.child(new Part(0, 0, 0).box(-4, -9, -3, 8, 9, 6, 0, 0));
        head = body.child(new Part(0, -9, -1).box(-3, -6, -3, 6, 6, 6, 28, 0));
        head.child(new Part(0, -2, -3).box(-1, -1, -3, 2, 2, 3, 0, 32));
        beakLower = head.child(new Part(0, -1, -3).box(-1, 0, -2, 2, 1, 2, 12, 32));
        crest1 = head.child(new Part(-0.5f, -6, -1).box(0, -4, 0, 1, 4, 1, 22, 32));
        crest2 = head.child(new Part(-0.5f, -6, 0).box(0, -4, 0, 1, 4, 1, 22, 32));
        crest3 = head.child(new Part(-0.5f, -6, 1).box(0, -4, 0, 1, 4, 1, 22, 32));
        wingL = body.child(new Part(4, -8, 0).box(0, 0, -3, 2, 9, 6, 0, 16));
        wingR = body.child(new Part(-4, -8, 0).box(-2, 0, -3, 2, 9, 6, 16, 16));
        tail = body.child(new Part(0, -2, 3).box(-2, 0, 0, 4, 2, 10, 32, 16));
        footL = body.child(new Part(1.5f, 0, -1).box(0, 0, 0, 1, 2, 1, 30, 32));
        footR = body.child(new Part(-2.5f, 0, -1).box(0, 0, 0, 1, 2, 1, 30, 32));

        LevelRenderEvents.COLLECT_SUBMITS.register(ctx ->
            submit(ctx.submitNodeCollector(), ctx.levelState().cameraRenderState.pos));
    }

    private static void submit(SubmitNodeCollector collector, Vec3 cam) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        Config cfg = Config.get();
        if (p == null || mc.level == null || !cfg.showCompanion) return;

        long now = System.nanoTime();
        float dt = last == 0 ? 0.016f : Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        double t = now / 1e9;

        // ---- where he hovers: ahead, to the right, a bit below eye level
        float pyaw = (float) Math.toRadians(p.getYRot());
        double fx = -Math.sin(pyaw), fz = Math.cos(pyaw);
        double rx = -Math.cos(pyaw), rz = -Math.sin(pyaw);
        Vec3 base = p.position();
        Vec3 target = new Vec3(
            base.x + fx * cfg.companionForward + rx * cfg.companionRight,
            base.y + cfg.companionUp,
            base.z + fz * cfg.companionForward + rz * cfg.companionRight);
        if (pos == null || pos.distanceTo(target) > 24) pos = target;
        float follow = 1f - (float) Math.exp(-6 * dt);
        pos = pos.add(target.subtract(pos).scale(follow));
        float speed = (float) pos.distanceTo(target);

        float diff = ((p.getYRot() - yaw + 540f) % 360f) - 180f;
        yaw += diff * follow;

        Anim a = animate(t, dt, speed, mode.getAsInt());

        // ---- draw
        PoseStack ps = new PoseStack();
        ps.translate(pos.x - cam.x, pos.y - cam.y + bobY(t, speed), pos.z - cam.z);
        ps.mulPose(new Quaternionf().rotationY((float) Math.toRadians(180f - yaw)));
        ps.scale(-1f, -1f, 1f);
        float s = cfg.companionSize;
        ps.scale(s, s, s);

        Identifier tex = a.blink() ? TEX_BLINK : TEX;
        collector.submitCustomGeometry(ps, RenderTypes.entityCutoutNoCull(tex), (pose, buffer) -> {
            PoseStack inner = new PoseStack();
            inner.last().set(pose);
            apply(a);
            root.render(inner, buffer);
        });
    }

    private static float bobY(double t, float speed) {
        return (float) (Math.sin(t * 2.2) * 0.05 + Math.sin(t * 16) * 0.02 * Math.min(1f, speed * 3f));
    }

    private static Anim animate(double t, float dt, float speed, int m) {
        float k = 1f - (float) Math.exp(-9 * dt);
        boolean flying = speed > 0.25f;

        // entering "speaking" triggers a happy flourish
        if (m == 3 && lastMode != 3) flourishUntil = t + 1.1;
        lastMode = m;
        boolean flourish = t < flourishUntil;

        // random idle behaviours
        if (m == 0 && !flying) {
            if (t > nextShake) { shakeUntil = t + 0.7; nextShake = t + 8 + RNG.nextDouble() * 8; }
            if (t > nextLook) {
                lookUntil = t + 1.2 + RNG.nextDouble();
                lookYaw = (RNG.nextDouble() - 0.5) * 1.3;
                lookRoll = (RNG.nextDouble() - 0.5) * 0.4;
                nextLook = t + 3 + RNG.nextDouble() * 4;
            }
        }
        if (t > nextBlink) { blinkUntil = t + 0.12; nextBlink = t + 2.5 + RNG.nextDouble() * 3; }
        boolean shaking = t < shakeUntil;
        boolean looking = t < lookUntil && m == 0;

        // targets
        float tSpread = 0.12f, tBodyPitch = 0, tHeadYaw = 0, tHeadRoll = 0, tCrest = 0.1f, tFeet = 0.8f;
        float headPitch = (float) Math.sin(t * 2.5) * 0.02f;   // breathing
        float beak = 0, bodyRoll = 0, tailYaw = (float) Math.sin(t * 1.3) * 0.12f, tailPitch = -0.6f + (float) Math.sin(t * 2) * 0.05f;

        if (looking) { tHeadYaw = (float) lookYaw; tHeadRoll = (float) lookRoll; }
        if (m == 1) { tHeadRoll = 0.4f; headPitch -= 0.1f; tCrest = 0.8f; tSpread = 0.3f; }          // listening
        if (m == 2) {                                                                              // thinking
            tHeadYaw = (float) Math.sin(t * 2.5) * 0.5f;
            tHeadRoll = (float) Math.sin(t * 1.7) * 0.15f;
            tCrest = 0.5f + 0.4f * (float) Math.sin(t * 4);
        }
        if (m == 3) {                                                                              // speaking
            beak = Math.max(0f, (float) (Math.sin(t * 15) * Math.sin(t * 6.3 + 1))) * 0.8f;
            headPitch += (float) Math.sin(t * 7) * 0.1f;
            tCrest = 0.5f + 0.3f * (float) Math.sin(t * 9);
        }
        if (flying) {
            tSpread = 0.55f; tBodyPitch = Math.min(0.5f, speed * 1.2f);
            tCrest = -0.4f; tFeet = 1.5f; tailPitch = -0.25f;
        }
        float flapFreq = flying ? 18f : flourish ? 24f : shaking ? 30f : 0f;
        float flapAmp = flying ? 0.7f : flourish ? 0.45f : shaking ? 0.2f : 0.035f;
        if (flapFreq == 0f) flapFreq = 2.5f;
        flapPhase += dt * flapFreq;
        float flap = (float) Math.sin(flapPhase) * flapAmp;
        if (flourish) { tCrest = 1f; tSpread = 0.25f; }
        if (shaking) { bodyRoll = (float) Math.sin(t * 45) * 0.1f; tCrest = 0.9f; }

        // smooth
        wingSpread += (tSpread - wingSpread) * k;
        bodyPitch += (tBodyPitch - bodyPitch) * k;
        headYaw += (tHeadYaw - headYaw) * k;
        headRoll += (tHeadRoll - headRoll) * k;
        crest += (tCrest - crest) * k;
        feet += (tFeet - feet) * k;

        return new Anim(-(wingSpread + flap), wingSpread + flap, bodyPitch, bodyRoll,
            headPitch, headYaw, headRoll, beak, crest, tailPitch, tailYaw, feet, t < blinkUntil);
    }

    private static void apply(Anim a) {
        wingL.roll = a.wingL();
        wingR.roll = a.wingR();
        body.pitch = a.bodyPitch();
        body.roll = a.bodyRoll();
        head.pitch = a.headPitch();
        head.yaw = a.headYaw();
        head.roll = a.headRoll();
        beakLower.pitch = a.beak();
        crest1.pitch = CREST_BASE[0] * (1f - a.crest());
        crest2.pitch = CREST_BASE[1] * (1f - a.crest());
        crest3.pitch = CREST_BASE[2] * (1f - a.crest());
        tail.pitch = a.tailPitch();
        tail.yaw = a.tailYaw();
        footL.pitch = a.feet();
        footR.pitch = a.feet();
    }
}
