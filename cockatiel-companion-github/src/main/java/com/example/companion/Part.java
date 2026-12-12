package com.example.companion;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;

/** A tiny box-model part: pivot, rotation, boxes and child parts. Units are pixels (16 per block). */
public class Part {
    private static final int LIGHT = 15728880;  // full bright
    private static final int OVERLAY = 655360;  // "no overlay" (no red hurt flash)

    public float px, py, pz;       // pivot
    public float pitch, yaw, roll; // rotation in radians
    private final List<float[]> boxes = new ArrayList<>(); // x,y,z,dx,dy,dz,u,v
    private final List<Part> kids = new ArrayList<>();

    public Part(float px, float py, float pz) { this.px = px; this.py = py; this.pz = pz; }

    public Part box(float x, float y, float z, float dx, float dy, float dz, float u, float v) {
        boxes.add(new float[]{x, y, z, dx, dy, dz, u, v});
        return this;
    }

    public Part child(Part p) { kids.add(p); return p; }

    public void render(PoseStack s, VertexConsumer vc) {
        s.pushPose();
        s.translate(px / 16f, py / 16f, pz / 16f);
        if (pitch != 0 || yaw != 0 || roll != 0) {
            s.mulPose(new Quaternionf().rotationZYX(roll, yaw, pitch));
        }
        PoseStack.Pose pose = s.last();
        for (float[] b : boxes) emit(vc, pose, b);
        for (Part k : kids) k.render(s, vc);
        s.popPose();
    }

    // Texture layout per box (64x64): top (u+d,v) | bottom (u+d+w,v) over
    // right (u,v+d) | front (u+d,v+d) | left (u+d+w,v+d) | back (u+2d+w,v+d). Front faces -z.
    private static void emit(VertexConsumer vc, PoseStack.Pose p, float[] b) {
        float x0 = b[0], y0 = b[1], z0 = b[2];
        float w = b[3], h = b[4], d = b[5];
        float x1 = x0 + w, y1 = y0 + h, z1 = z0 + d;
        float u = b[6], v = b[7];
        float vF = v + d;

        // front (-z)
        float uF = u + d;
        q(vc, p, 0, 0, -1,
            x0, y0, z0, uF, vF,   x1, y0, z0, uF + w, vF,
            x1, y1, z0, uF + w, vF + h,   x0, y1, z0, uF, vF + h);
        // back (+z)
        float uB = u + 2 * d + w;
        q(vc, p, 0, 0, 1,
            x1, y0, z1, uB, vF,   x0, y0, z1, uB + w, vF,
            x0, y1, z1, uB + w, vF + h,   x1, y1, z1, uB, vF + h);
        // right (-x)
        q(vc, p, -1, 0, 0,
            x0, y0, z0, u + d, vF,   x0, y0, z1, u, vF,
            x0, y1, z1, u, vF + h,   x0, y1, z0, u + d, vF + h);
        // left (+x)
        float uL = u + d + w;
        q(vc, p, 1, 0, 0,
            x1, y0, z0, uL, vF,   x1, y0, z1, uL + d, vF,
            x1, y1, z1, uL + d, vF + h,   x1, y1, z0, uL, vF + h);
        // top (-y)
        float uT = u + d;
        q(vc, p, 0, -1, 0,
            x0, y0, z0, uT, v + d,   x1, y0, z0, uT + w, v + d,
            x1, y0, z1, uT + w, v,   x0, y0, z1, uT, v);
        // bottom (+y)
        float uD = u + d + w;
        q(vc, p, 0, 1, 0,
            x0, y1, z0, uD, v + d,   x1, y1, z0, uD + w, v + d,
            x1, y1, z1, uD + w, v,   x0, y1, z1, uD, v);
    }

    private static void q(VertexConsumer vc, PoseStack.Pose p, float nx, float ny, float nz,
                          float ax, float ay, float az, float au, float av,
                          float bx, float by, float bz, float bu, float bv,
                          float cx, float cy, float cz, float cu, float cv,
                          float dx, float dy, float dz, float du, float dv) {
        vtx(vc, p, ax, ay, az, au, av, nx, ny, nz);
        vtx(vc, p, bx, by, bz, bu, bv, nx, ny, nz);
        vtx(vc, p, cx, cy, cz, cu, cv, nx, ny, nz);
        vtx(vc, p, dx, dy, dz, du, dv, nx, ny, nz);
    }

    private static void vtx(VertexConsumer vc, PoseStack.Pose p, float x, float y, float z,
                            float u, float v, float nx, float ny, float nz) {
        vc.addVertex(p, x / 16f, y / 16f, z / 16f)
            .setColor(0xFFFFFFFF)
            .setUv(u / 64f, v / 64f)
            .setOverlay(OVERLAY)
            .setLight(LIGHT)
            .setNormal(p, nx, ny, nz);
    }
}
