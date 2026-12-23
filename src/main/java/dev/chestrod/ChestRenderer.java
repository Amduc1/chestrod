package dev.chestrod;

import com.google.gson.*;
import net.minecraft.client.render.*;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Рисует BBS-модель и проигрывает её анимации. JSON читается один раз. */
public class ChestRenderer extends EntityRenderer<ChestEntity> {
    private static final Identifier TEXTURE = ChestRod.id("textures/entity/chest.png");
    private static final String[] FACES = {"front", "back", "right", "left", "top", "bottom"};
    // 4 угла каждой грани (TL, BL, BR, TR): 0 = min, 1 = max
    private static final int[][][] CORNERS = {
            {{1,1,0},{1,0,0},{0,0,0},{0,1,0}}, {{0,1,1},{0,0,1},{1,0,1},{1,1,1}},
            {{1,1,1},{1,0,1},{1,0,0},{1,1,0}}, {{0,1,0},{0,0,0},{0,0,1},{0,1,1}},
            {{0,1,0},{0,1,1},{1,1,1},{1,1,0}}, {{0,0,1},{0,0,0},{1,0,0},{1,0,1}}};
    private static final float[][] NORMALS = {{0,0,-1},{0,0,1},{1,0,0},{-1,0,0},{0,1,0},{0,-1,0}};

    private record Cube(float[] pivot, float[] min, float[] max, float[] rot, float[][] uv) {}
    private record Group(String name, String parent, float[] origin, List<Cube> cubes) {}

    private final List<Group> groups = new ArrayList<>();
    private final JsonObject animations;

    public ChestRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        shadowRadius = 0.9f;
        JsonObject root = JsonParser.parseReader(new InputStreamReader(Objects.requireNonNull(
                ChestRenderer.class.getResourceAsStream("/assets/chestrod/chest_model.json")), StandardCharsets.UTF_8)).getAsJsonObject();
        animations = root.getAsJsonObject("animations");
        for (var e : root.getAsJsonObject("model").getAsJsonObject("groups").entrySet()) {
            JsonObject g = e.getValue().getAsJsonObject();
            List<Cube> cubes = new ArrayList<>();
            if (g.has("cubes")) for (JsonElement el : g.getAsJsonArray("cubes")) {
                JsonObject c = el.getAsJsonObject();
                float[] min = vec(c, "from"), size = vec(c, "size");
                float[][] uv = new float[6][];
                for (int f = 0; f < 6; f++) {
                    var a = c.getAsJsonObject("uvs").getAsJsonArray(FACES[f]);
                    if (a != null) uv[f] = new float[]{a.get(0).getAsFloat() / 128, a.get(1).getAsFloat() / 128, a.get(2).getAsFloat() / 128, a.get(3).getAsFloat() / 128};
                }
                cubes.add(new Cube(vec(c, "origin"), min, new float[]{min[0] + size[0], min[1] + size[1], min[2] + size[2]}, vec(c, "rotate"), uv));
            }
            groups.add(new Group(e.getKey(), g.has("parent") ? g.get("parent").getAsString() : null, vec(g, "origin"), cubes));
        }
    }

    private static float[] vec(JsonObject o, String key) {
        if (!o.has(key)) return new float[3];
        JsonArray a = o.getAsJsonArray(key);
        return new float[]{a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()};
    }

    private static float[] sample(JsonObject group, String channel, float time, float def) {
        if (group == null || !group.has(channel)) return new float[]{def, def, def};
        JsonArray keys = group.getAsJsonArray(channel);
        JsonArray a = keys.get(0).getAsJsonArray(), b = a;
        for (JsonElement k : keys) {
            b = k.getAsJsonArray();
            if (b.get(0).getAsFloat() >= time) break;
            a = b;
        }
        float t0 = a.get(0).getAsFloat(), t1 = b.get(0).getAsFloat();
        float t = t1 > t0 ? Math.min(1, Math.max(0, (time - t0) / (t1 - t0))) : 1;
        float[] out = new float[3];
        for (int i = 0; i < 3; i++) out[i] = a.get(i + 2).getAsFloat() + (b.get(i + 2).getAsFloat() - a.get(i + 2).getAsFloat()) * t;
        return out;
    }

    private static void rotate(MatrixStack m, float[] pivot, float x, float y, float z) {
        m.translate(pivot[0], pivot[1], pivot[2]);
        m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(z));
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(y));
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(x));
        m.translate(-pivot[0], -pivot[1], -pivot[2]);
    }

    private void apply(MatrixStack m, Group g, String anim, float time) {
        for (Group p : groups) if (p.name.equals(g.parent)) apply(m, p, anim, time);
        JsonObject a = animations.getAsJsonObject(anim).getAsJsonObject("groups").getAsJsonObject(g.name);
        float[] r = sample(a, "rotate", time, 0), s = sample(a, "scale", time, 1), t = sample(a, "translate", time, 0);
        // перелёт считает сервер, поэтому смещение root из анимации не нужно
        if (!g.name.equals("root")) m.translate(-t[0], t[1], t[2]);
        rotate(m, g.origin, -r[0], -r[1], r[2]);
        m.translate(g.origin[0], g.origin[1], g.origin[2]);
        m.scale(s[0], s[1], s[2]);
        m.translate(-g.origin[0], -g.origin[1], -g.origin[2]);
    }

    @Override
    public void render(ChestEntity e, float yaw, float delta, MatrixStack m, VertexConsumerProvider consumers, int light) {
        float since = (e.age - e.stateStart + delta) / 20f;
        String anim;
        float time;
        if (e.state() == ChestEntity.FLYING) { anim = "fished"; time = (e.age + delta) / 20f; }
        else if (e.state() == ChestEntity.OPEN) {
            if (since < 1.3f) { anim = "open"; time = since; }
            else { anim = "open_idle"; time = (since - 1.3f) % 2.4f; }
        } else if (e.wasOpened && since < 0.9f) { anim = "close"; time = since; }
        else { anim = "idle"; time = since % 4f; }

        VertexConsumer out = consumers.getBuffer(RenderLayer.getEntityCutoutNoCull(TEXTURE));
        m.push();
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-e.getYaw()));
        m.scale(1 / 16f, 1 / 16f, 1 / 16f);
        for (Group g : groups) {
            if (g.cubes.isEmpty()) continue;
            m.push();
            apply(m, g, anim, time);
            for (Cube c : g.cubes) {
                m.push();
                rotate(m, c.pivot, c.rot[0], c.rot[1], c.rot[2]);
                Matrix4f pos = m.peek().getPositionMatrix();
                Matrix3f normal = m.peek().getNormalMatrix();
                for (int f = 0; f < 6; f++) {
                    float[] uv = c.uv[f];
                    if (uv == null) continue;
                    for (int v = 0; v < 4; v++) {
                        int[] k = CORNERS[f][v];
                        out.vertex(pos, k[0] == 0 ? c.min[0] : c.max[0], k[1] == 0 ? c.min[1] : c.max[1], k[2] == 0 ? c.min[2] : c.max[2])
                                .color(255, 255, 255, 255)
                                .texture(uv[v < 2 ? 0 : 2], uv[v == 0 || v == 3 ? 1 : 3])
                                .overlay(OverlayTexture.DEFAULT_UV).light(light)
                                .normal(normal, NORMALS[f][0], NORMALS[f][1], NORMALS[f][2]).next();
                    }
                }
                m.pop();
            }
            m.pop();
        }
        m.pop();
        super.render(e, yaw, delta, m, consumers, light);
    }

    @Override public Identifier getTexture(ChestEntity entity) { return TEXTURE; }
}
