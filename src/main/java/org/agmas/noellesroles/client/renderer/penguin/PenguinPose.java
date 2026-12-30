package org.agmas.noellesroles.client.renderer.penguin;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import static java.lang.Math.*;

final class PenguinPose {
    private static final float DEG = (float) (PI / 180);

    static final class Part {
        final PenguinMesh mesh;
        final Matrix4f matrix = new Matrix4f();
        final float[] positions;
        final float[] normals;
        private final float lightBias;
        private final float contrast;

        Part(String name, boolean dynamic) {
            mesh = PenguinMesh.part(name);
            lightBias = switch (name) {
                case "Face" -> .605f;
                case "Head" -> .55f;
                case "Body" -> .53f;
                default -> .48f;
            };
            contrast = name.equals("Face") ? .055f : .17f;
            positions = dynamic ? mesh.positions.clone() : mesh.positions;
            normals = dynamic ? mesh.normals.clone() : mesh.normals;
        }

        // 保留实体光照和昼夜明暗，只压缩上下两面的明暗差，避免卡通脸和浅色腹底变黑。
        void shade(Vector3f normal) {
            float y = lightBias + contrast * normal.y;
            float horizontal = normal.x * normal.x + normal.z * normal.z;
            if (horizontal < 1e-8f) {
                normal.set(0, y, (float) sqrt(1 - y * y));
            } else {
                float scale = (float) sqrt((1 - y * y) / horizontal);
                normal.set(normal.x * scale, y, normal.z * scale);
            }
        }

        void reset() {
            System.arraycopy(mesh.positions, 0, positions, 0, positions.length);
            System.arraycopy(mesh.normals, 0, normals, 0, normals.length);
        }

        void morph(String name, float weight) {
            if (weight == 0) return;
            var shape = mesh.shape(name);
            for (int i = 0; i < positions.length; i++) {
                positions[i] += weight * shape.positions()[i];
                normals[i] += weight * shape.normals()[i];
            }
        }
    }

    final Part body = new Part("Body", true);
    final Part head = new Part("Head", false);
    final Part face = new Part("Face", false);
    final Part[] wings = {new Part("Wing.L", true), new Part("Wing.R", true)};
    final Part[] feet = {new Part("Foot.L", false), new Part("Foot.R", false)};
    final Part[] parts = {body, head, wings[0], wings[1], feet[0], feet[1], face};

    // 复用模型内置的躺姿，单独缓存，不随存活玩家的动作变化。
    static PenguinPose resting() {
        var pose = new PenguinPose();
        pose.body.morph("Rest", 1);
        for (Part wing : pose.wings) wing.morph("Rest", 1);
        pose.head.matrix.translate(-.180f, .327f, -.240f)
                .rotateZ(27.11f * DEG).rotateY(17.2f * DEG).rotateX(-4.37f * DEG)
                .translate(0, -.803f, 0);
        pose.face.matrix.set(pose.head.matrix);
        pose.feet[0].matrix.translate(.294f, .047f, .210f)
                .rotateZ(-60 * DEG).rotateY(10.1f * DEG).rotateX(-58.2f * DEG)
                .scale(.675f, .66f, .64f).translate(-.076f, -.078f, -.013f);
        pose.feet[1].matrix.translate(-.183f, .032f, .230f)
                .rotateZ(23.5f * DEG).rotateY(28 * DEG).rotateX(-72 * DEG)
                .scale(1.008f, .85f, .55f).translate(.076f, -.078f, -.013f);
        return pose;
    }

    /*
     * 动图 113 帧，7.54 秒。列依次为帧号、伸腿、头部左右及高度偏移（千分之一身高）、
     * 转头、低头、歪头（度）、左鳍、右鳍。正伸腿是角色左脚，正 X 为角色左侧。
     * 鳍姿从 -2 到 2 为平伸、下垂、后收、抱胸、抬起。
     */
    private static final float[][] DANCE = {
            {  0,  1,   -58,-123, 52,   4,-11, -2, 2},
            {  2, .57f, -10, -52, 36,  -7,-17,  1, 1},
            {  4,-.10f,  12,  -9,  8, -15,-12,  0,-.4f},
            {  6,-.42f,  49, -38, -8,  -5,-17, -1, 0},
            {  8,-1,     36,-139,-18,  -3,-17, -2, 0},
            { 10,-.76f,  25, -93,-16,  -3,-20, -2, 0},
            { 12,-.35f,  11, -67, -2,  -5,-15, -2,-.8f},
            { 14, .34f, -13, -36, 22,   1,-16,  0,-2},
            { 16,  1,   -37,-121, 25,   6,-20,  0,-1},
            { 18, .41f, -19, -12, 52,  -3, -6,  0, 1},
            { 20,-.29f,   1,  -6, 57, -10,  4,  1, 1},
            { 22,-1,     12,-118, 17,  -6,  7, -1, 0},
            { 24,-.25f,   5, -28, 14,   2, -8, -1,-1},
            { 26, .85f, -25, -87, 30,  -2,-18,  0, 0},
            { 28, .90f, -37, -74, 28,   3,-14,  0, 1},
            { 30,  0,   -26,  -4, 22,   3, -8,  1, 1},
            { 32,-.84f,  19, -99, 13,  -6,  4,  0, 0},
            { 34,-.85f,  16,-112,  8,  -1,  9, -1, 0},
            { 36, .18f,  -2, -18,  8,   1,-12, -1,-2},
            { 38, .97f, -28,-106, 28,   3,-16,  0, 0},
            { 40, .69f, -38, -58, 27,  -3,-16,  0,.83f},
            { 42,  0,    -6,  -8, 14,   1, -3,  1, 1},
            { 44, -1,    29,-120,  2,   3,  9,  0, 0},
            { 46,-.21f,  -5, -11,  6,   1, -3, -1,-1},
            { 48, .58f, -16, -64, 15,   2, -8, -2,-1},
            { 50,  1,   -36,-120, 14,   5,-11,  0,-1},
            { 52, .24f, -16, -12, 12,   4, -6,  0, 1},
            { 54,-.82f,  15, -97,  0,  -6,  9,  0, 0},
            { 56,-.40f,  23, -79,  3,  -5,  6, -1, 0},
            { 58, .24f,   6,  -5, 12,   2, -4, -1, 0},
            { 60,  1,   -25,-125, 11,   3, -6,  0,-1},
            { 62, .61f, -27, -54, 14,  -3, -6, -2,-1},
            { 64,  0,    -5,  -3, 12,  -5,  2,  0, 1},
            { 66,-.95f,  22,-129,  1,  -1, 16,  0, 0},
            { 68,-.16f,  11, -25, 14,   4, -1, -1, 0},
            { 70, .78f, -30, -71, 33,   1,-11, -2,-1},
            { 72,  1,   -48,-119, 53,   3,-10,  0,-1},
            { 74, .15f, -14,  -9, 53, -11,  4,  0, 1},
            { 76,-.85f,  19,-105, 43, -15, 15,  0, 0},
            { 78,-.49f,  25, -94, 33, -13, 19, -1, 0},
            { 80, .24f,   3, -18, 23,   3, -5, -1, 0},
            { 82,  1,   -53,-126, 51,   4,-10,  0,-1},
            { 84, .56f, -26, -46, 55,   3, -4,  0,-1},
            { 86,-.16f,  -1,  -5, 45, -10,  9,  0, 1},
            { 88,-.96f,  17,-136, 26, -12, 27,  0, 0},
            { 90,-.17f,  15, -18, 25,   0, -2, -1,-.6f},
            { 92, .81f, -35, -92, 53,   2, -8,  0,-1},
            { 94,  1,   -50,-103, 56,  -3, -3,  0,-1},
            { 96, .11f, -19,  -7, 54,  -7,  3,  0, 1},
            { 98,-.85f,  24,-110, 43, -15, 17,  0, 0},
            {100,-.49f,  28, -76, 33, -12, 18, -1, 0},
            {102, .21f,   7, -12, 20,   3, -3, -1, 0},
            {104,  1,   -47,-131, 48,   4, -8,  0,-1},
            {106, .42f, -27, -34, 56,   0, -4,  0,-1},
            {108,-.16f,  -5, -15, 41, -10,  8,  0, 1},
            {110,-.95f,  16,-141,  4, -11, 17, -1, 0},
            {112,-.14f,  14, -18, 11,   5, -1, -1, 0},
            {113,  1,   -58,-123, 52,   4,-11, -2, 2}
    };
    private static final String[] WING_POSES = {"Open", "Drop", "Tuck", "Fold", "High"};
    private static final float NECK = .653f;
    private final float[] dance = new float[9];
    private final Vector3f joint = new Vector3f();

    private static float smooth(float v) {
        v = max(0, min(1, v));
        return v * v * (3 - 2 * v);
    }

    private void sampleDance(float seconds) {
        float frame = seconds % 7.54f * (113 / 7.54f);
        int k = 1;
        while (k < DANCE.length - 1 && frame > DANCE[k][0]) k++;
        float[] a = DANCE[k - 1], b = DANCE[k];
        float t = (frame - a[0]) / (b[0] - a[0]);
        // 用线性插值保留节拍，转向时缓入缓出，脚蹼不会超出关键帧范围。
        t = .42f * t + .58f * smooth(t);
        for (int i = 1; i < dance.length; i++) dance[i] = a[i] + (b[i] - a[i]) * t;
    }

    void animate(float time, float walking, float stride, float look, float pitch, float danceTime, float kick) {
        float flight = smooth(kick);
        float dancing = danceTime < 0 ? 0 : smooth(danceTime / .16f) * (1 - flight);
        float ordinary = 1 - dancing - flight;
        float step = (float) sin(walking) * stride * ordinary;
        float breath = .003f * (float) sin(time * 3.3) * ordinary;
        if (dancing > 0) sampleDance(danceTime);

        float reach = dance[1];
        float stretch = abs(reach);
        float lift = .032f * abs(step) + breath;
        float dx = .028f * step + .001f * dance[2] * dancing;
        float dy = lift - .012f * ordinary + .001f * dance[3] * dancing;
        float dz = stride * .041f * ordinary;
        float yaw = look * ordinary + dance[4] * dancing;
        float nod = pitch * ordinary + dance[5] * dancing;
        float roll = -3 * step + dance[6] * dancing;

        head.matrix.identity().translate(dx + .243f * flight, .803f + dy + .087f * flight, dz - .248f * flight)
                .rotateZ((roll - 19.5f * flight) * DEG).rotateY((yaw + 3.8f * flight) * DEG)
                .rotateX((nod + .45f * flight) * DEG).translate(0, -.803f, 0);
        face.matrix.set(head.matrix);

        body.reset();
        body.morph("Flight", flight);
        body.morph("Bounce", dancing * (1 - stretch));
        body.morph("Reach.L", dancing * max(reach, 0));
        body.morph("Reach.R", dancing * max(-reach, 0));
        body.morph("Step.L", max(0, step));
        body.morph("Step.R", max(0, -step));
        // 头、颈、肩共用同一颈根；腰部以下不跟随视线，支撑脚保持落地。
        joint.set(0, -.15f, 0).rotateX(nod * DEG).rotateY(yaw * DEG).rotateZ(roll * DEG);
        joint.add(dx, .15f + dy, dz);
        bendSpine();

        for (int i = 0; i < 2; i++) {
            int side = i == 0 ? 1 : -1;
            flipper(i, side, dancing, flight, step);
            foot(i, side, dancing, flight, max(side * reach, 0), max(side * step, 0));
        }
    }

    private void bendSpine() {
        float[] base = body.mesh.positions;
        float[] p = body.positions;
        float[] n = body.normals;
        for (int i = 0; i < p.length; i += 3) {
            float t = (base[i + 1] - .266f) / (NECK - .266f);
            if (t <= 0) continue;
            float weight = smooth(t);
            p[i] += joint.x * weight;
            p[i + 1] += joint.y * weight;
            p[i + 2] += joint.z * weight;
            if (t < 1) {
                float slope = 6 * t * (1 - t) / (NECK - .266f);
                n[i + 1] = (n[i + 1] - slope * (n[i] * joint.x + n[i + 2] * joint.z)) / (1 + slope * joint.y);
            }
        }
    }

    private void flipper(int i, int side, float dancing, float flight, float step) {
        Part wing = wings[i];
        wing.reset();
        // 远端鳍绕肘翻转，经过一段外摆，避免鳍尖在飞踢起落时对折。
        if (i == 0 && flight > 0) {
            float bank = flight * (1 - dancing - flight);
            wing.morph("Flight", flight - bank);
            wing.morph("Bank", 2 * bank);
        } else {
            wing.morph("Flight", flight);
        }
        if (dancing > 0) {
            float action = dance[7 + i] + 2;
            int a = min(3, (int) action);
            float t = action - a;
            wing.morph(WING_POSES[a], dancing * (1 - t));
            wing.morph(WING_POSES[a + 1], dancing * t);
        }
        wing.matrix.identity().translate(joint.x * .93f, joint.y * .89f, joint.z * .91f)
                .translate(side * .105f, .61f, 0)
                .rotateX(DEG * side * step * 38).rotateZ(DEG * side * abs(step) * 11)
                .translate(-side * .105f, -.61f, 0);
    }

    private void foot(int i, int side, float dancing, float flight, float lift, float step) {
        float extension = lift * dancing;
        var matrix = feet[i].matrix;
        float stance = 1 - dancing - flight;
        float toeAngle = side * 11 * stance * DEG;
        if (flight > 0) {
            if (i == 1) {
                // 抬脚时先越过腹部曲面，再落到飞踢的最终位置。
                float arc = .172f * flight * flight * (1 - flight);
                matrix.identity().translate(-.076f + .003f * flight, .078f + .311f * flight, .013f + .287f * flight + arc)
                        .rotateZ(-48 * DEG * flight).rotateY(-20 * DEG * flight).rotateX(-88 * DEG * flight).rotateY(toeAngle)
                        .scale(1 - .01f * flight, 1 + .037f * flight, 1 - .113f * flight);
            } else {
                matrix.identity().translate(.076f - .099f * flight, .078f + .095f * flight + .056f * flight * (1 - flight)
                                - .021f * flight * flight * flight, .013f + .081f * flight)
                        .rotateZ(11.2f * DEG * flight).rotateY(78.5f * DEG * flight).rotateX(76.5f * DEG * flight).rotateY(toeAngle)
                        .scale(1 - .16f * flight, 1 - .33f * flight, 1 - .135f * flight);
            }
        } else {
            float ankleX = .076f + .035f * dancing + .233f * extension + .014f * step;
            float ankleY = .078f - .0187f * dancing + .172f * extension + .046f * step;
            float ankleZ = .013f + .026f * dancing + .082f * extension + .085f * step;
            matrix.identity().translate(side * ankleX, ankleY, ankleZ)
                    .rotateZ(-DEG * side * extension * 22).rotateY(DEG * side * extension * 58)
                    .rotateX(-DEG * (extension * 74 + step * 24)).rotateY(toeAngle)
                    .scale(1 - .24f * dancing - .10f * extension);
        }
        matrix.translate(-side * (.076f - .003f * stance), -.078f, -.013f);
    }

    // 取静止状态下鳍尖附近的一圈顶点，跟随当前形变后的实际位置。
    void grip(int hand, Vector3f point) {
        Part wing = wings[hand];
        point.zero();
        int count = 0;
        for (int j = 0; j < wing.positions.length; j += 3) {
            float height = wing.mesh.positions[j + 1];
            if (height < .222f || height > .261f) continue;
            point.add(wing.positions[j], wing.positions[j + 1], wing.positions[j + 2]);
            count++;
        }
        wing.matrix.transformPosition(point.div(count));
    }
}
