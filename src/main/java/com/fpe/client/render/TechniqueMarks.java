package com.fpe.client.render;

import org.joml.Matrix4f;

import com.fpe.entity.CombatTechniques;
import com.fpe.entity.FpeEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;

/** Client-only tells in the actor's horizontal plane. No timed entities survive an interruption. */
final class TechniqueMarks {
    private static final int GOLD = 0xffbd59, IVORY = 0xfff0d7, PURPLE = 0xac7dff, JADE = 0x68ffbb;
    private TechniqueMarks() {}

    static void draw(FpeEntity e, float pt, PoseStack ps, MultiBufferSource buf) {
        String id = e.currentAbilityId();
        float t = e.animTime + pt;
        int contact;
        float duration;
        switch (id) {
            case CombatTechniques.RIM -> { contact = 20; duration = 12; }
            case CombatTechniques.BEATS -> { contact = t < 14 ? 11 : t < 26 ? 23 : 35; duration = 6; }
            case CombatTechniques.DRAFT -> { contact = 27; duration = 19; }
            case CombatTechniques.CROSS -> { contact = 21; duration = 13; }
            default -> { return; }
        }
        if (t < contact-duration || t >= contact+4) return;
        float charge = Mth.clamp(1 + (t-contact)/duration,0,1);
        float power = (.22f + .66f*charge) * Mth.clamp(1 - (t-contact)/4,0,1);
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(pt, e.yRotO, e.getYRot())));
        ps.translate(0,.058,0);
        VertexConsumer c = buf.getBuffer(RenderType.lightning());
        Matrix4f mat = ps.last().pose();
        switch (id) {
            case CombatTechniques.RIM -> {
                float inner = CombatTechniques.HUB, outer = CombatTechniques.RIM_RADIUS, half = CombatTechniques.RIM_HALF;
                sector(mat,c,inner,outer,0,half,GOLD,power*.135f);
                sector(mat,c,inner,inner+.052f,0,half,GOLD,power);
                sector(mat,c,outer-.063f,outer,0,half,IVORY,power);
                float sweep = Mth.lerp(charge,-half+4,half-4);
                sector(mat,c,outer-.4f,outer,sweep,4,GOLD,power*.82f);
            }
            case CombatTechniques.BEATS -> {
                float yaw = CombatTechniques.beatYaw(contact), half = CombatTechniques.beatHalf(contact);
                float r = CombatTechniques.BEAT_REACH;
                sector(mat,c,.48f,r,yaw,half,GOLD,power*.28f);
                sector(mat,c,r-.089f,r,yaw,half,IVORY,power);
                for (int side=-1; side<=1; side+=2)
                    sector(mat,c,.48f,r,yaw+side*(half-.6f),.6f,IVORY,power*.81f);
            }
            case CombatTechniques.DRAFT -> {
                if (t < 19) {
                    float near = (t-8)/11;
                    sector(mat,c,5.84f-4*near,6-4*near,0,68,JADE,power);
                } else {
                    sector(mat,c,.64f,3.2f,0,102,JADE,power*.18f);
                    sector(mat,c,3.1f,3.2f,0,102,JADE,power);
                }
            }
            case CombatTechniques.CROSS -> {
                float rise = Mth.clamp(t-contact+1,0,1);
                for (int side=-1; side<=1; side+=2) {
                    int ink = side<0 ? PURPLE : GOLD;
                    // Keep the bright core above the translucent lane to avoid coplanar depth flicker.
                    diagonal(mat,c,side,CombatTechniques.CROSS_WIDTH,0,ink,power*.18f);
                    diagonal(mat,c,side,.057f,.018f,ink,power);
                    diagonal(mat,c,side,.022f,.025f,IVORY,power*.74f);
                    // Thin twin cuts rise from the announced lanes at impact.
                    if (rise > 0) {
                        diagonal(mat,c,side,.19f,rise,ink,power*.62f);
                        diagonal(mat,c,side,.046f,rise+.015f,IVORY,power);
                    }
                }
            }
        }
        ps.popPose();
    }

    private static void sector(Matrix4f m, VertexConsumer c, float inner, float outer,
                               float centre, float half, int rgb, float alpha) {
        int steps = Math.max(1,Mth.ceil(half/3f));
        float start = (centre-half)*Mth.DEG_TO_RAD;
        float x=-Mth.sin(start), z=Mth.cos(start);
        for (int i=1; i<=steps; i++) {
            float a = start + (2*half*Mth.DEG_TO_RAD)*i/steps;
            float u=-Mth.sin(a), v=Mth.cos(a);
            float y = outer-inner < .5f ? .016f : 0;
            stripe(m,c,y,x*inner,z*inner,x*outer,z*outer,u*outer,v*outer,u*inner,v*inner,rgb,alpha);
            x=u; z=v;
        }
    }

    private static void diagonal(Matrix4f m, VertexConsumer c, int side, float w, float y, int rgb, float alpha) {
        float a=CombatTechniques.CROSS_FROM, b=CombatTechniques.CROSS_TO;
        float x=(float)CombatTechniques.lane(a)*side, u=(float)CombatTechniques.lane(b)*side;
        stripe(m,c,y,x-w,a,x+w,a,u+w,b,u-w,b,rgb,alpha);
    }

    private static void stripe(Matrix4f m, VertexConsumer c, float y, float ax, float az, float bx, float bz,
                               float cx, float cz, float dx, float dz, int rgb, float opacity) {
        int r=rgb>>16, g=rgb>>8 & 255, b=rgb & 255, a=(int)(opacity*255);
        c.vertex(m,ax,y,az).color(r,g,b,a).endVertex();
        c.vertex(m,bx,y,bz).color(r,g,b,a).endVertex();
        c.vertex(m,cx,y,cz).color(r,g,b,a).endVertex();
        c.vertex(m,dx,y,dz).color(r,g,b,a).endVertex();
        c.vertex(m,dx,y,dz).color(r,g,b,a).endVertex();
        c.vertex(m,cx,y,cz).color(r,g,b,a).endVertex();
        c.vertex(m,bx,y,bz).color(r,g,b,a).endVertex();
        c.vertex(m,ax,y,az).color(r,g,b,a).endVertex();
    }
}
