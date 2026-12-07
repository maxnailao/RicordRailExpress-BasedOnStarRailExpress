package net.exmo.sre.loading;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.logging.LogUtils;
import io.wifi.starrailexpress.SRE;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.system.MemoryStack;

import java.io.InputStream;
import java.nio.FloatBuffer;
import java.util.Random;

import static org.lwjgl.opengl.GL33C.*;

public final class TrainVoxelScene {
    public enum Pose { COVER, MENU, SUBSCREEN }

    private static final TrainVoxelScene SHARED = new TrainVoxelScene();
    private static final float CELL_LENGTH = 18;
    private static final int ATLAS_SIZE = 128;
    private static final int STRIDE = 8;
    private static final String VERTEX = """
            #version 150
            in vec3 position;
            in vec2 uv;
            in vec3 surface;
            uniform mat4 projectionView;
            uniform mat4 model;
            out vec3 world;
            out vec2 texCoord;
            out vec3 material;
            void main() {
                vec4 point = model * vec4(position, 1.0);
                world = point.xyz;
                texCoord = uv;
                material = surface;
                gl_Position = projectionView * point;
            }
            """;
    private static final String FRAGMENT = """
            #version 150
            uniform sampler2D blocks;
            uniform vec3 camera;
            uniform float clock;
            uniform int interior;
            in vec3 world;
            in vec2 texCoord;
            in vec3 material;
            out vec4 color;
            void main() {
                vec4 texel = texture(blocks, texCoord);
                if (texel.a < 0.15) discard;
                bool cabin = interior != 0 && abs(world.x) < 1.65 && world.y >= -0.1;
                float segment = floor((-world.z + 2.35) / 4.0);
                vec3 lamp = vec3(0.21 + 0.13 * sin(clock * 2.0 + segment), 2.68, -segment * 4.0 - 0.35);
                vec3 offset = cabin ? world - lamp : vec3(abs(world.x) - 1.42, world.y - 1.6, mod(world.z + 1.0, 3.0) - 1.5);
                float power = 1.0 / (1.0 + dot(offset, offset) * 1.22);
                vec3 ambient = cabin ? vec3(0.38, 0.32, 0.29) : vec3(0.44, 0.51, 0.63);
                vec3 warm = vec3(1.0, 0.63, 0.29) * power * (cabin ? 0.99 : 0.40);
                float ahead = -9.3 - world.z;
                float beam = (interior == 0 && ahead > 0.0) ?
                    (1.0 - smoothstep(0.13 + ahead * 0.113, 0.29 + ahead * 0.15,
                       length(vec2(world.x, (world.y - 1.88 + ahead * 0.042) * 1.4)))) * exp(-ahead * 0.14) : 0.0;
                warm += beam * vec3(1.0, 0.78, 0.45);
                vec3 lit = texel.rgb * (ambient + warm) * material.x;
                vec3 emission = texel.rgb * vec3(1.0, 0.75, 0.43);
                if (material.y > 1.5) emission = texel.rgb * mix(vec3(0.64, 0.77, 0.91), vec3(1.0, 0.83, 0.57), beam);
                lit = mix(lit, emission, min(1.0, material.y));
                float distanceToEye = length(world - camera);
                float fog = 1.0 - exp(-distanceToEye * (cabin ? 0.031 : 0.055));
                vec3 midnight = mix(vec3(7, 11, 20), vec3(16, 25, 40), clamp((world.y + 7.0) / 14.0, 0.0, 1.0)) / 255.0;
                color = vec4(mix(lit, midnight, fog), texel.a * material.z);
            }
            """;

    private final LoadingFx.FrameClock clock = new LoadingFx.FrameClock();
    private final LoadingFx.Spring cameraX = new LoadingFx.Spring(0, 39, 13);
    private final LoadingFx.Spring cameraZ = new LoadingFx.Spring(0.75F, 39, 13);
    private final LoadingFx.Spring yaw = new LoadingFx.Spring(0, 39, 13);
    private final LoadingFx.Spring pitch = new LoadingFx.Spring(0, 39, 13);
    private final Matrix4f view = new Matrix4f();
    private final Matrix4f projection = new Matrix4f();
    private final Matrix4f projectionView = new Matrix4f();
    private final Matrix4f model = new Matrix4f();
    private final Geometry weather = new Geometry();
    private final Snow[] flakes = createSnow();
    private DynamicTexture atlas;
    private int program, matrixUniform, modelUniform, clockUniform, cameraUniform, interiorUniform;
    private Mesh corridor, glass, lamp, train, beam, scenery, station, particles;
    private boolean failed;

    public static TrainVoxelScene shared() {
        return SHARED;
    }

    public void renderExterior(GuiGraphics graphics) {
        render(graphics, null, 0, 0);
    }

    public void renderInterior(GuiGraphics graphics, Pose pose, float mouseX, float mouseY) {
        render(graphics, pose, mouseX, mouseY);
    }

    public void renderSubScreenBackdrop(GuiGraphics graphics) {
        renderInterior(graphics, Pose.SUBSCREEN, 0, 0);
        graphics.fillGradient(0, 0, graphics.guiWidth(), graphics.guiHeight(), 0x94101520, 0xB1070B14);
    }

    private void render(GuiGraphics graphics, Pose pose, float mouseX, float mouseY) {
        int width = graphics.guiWidth(), height = graphics.guiHeight();
        graphics.fillGradient(0, 0, width, height, 0xFF070B14, 0xFF101928);
        graphics.flush();
        if (failed || width <= 0 || height <= 0) return;

        float dt = clock.tick();
        float time = clock.elapsed();
        float bob = (float) Math.sin(time * 7.8F) * 0.019F + (float) Math.sin(time * 3.1F) * 0.018F;
        boolean inside = pose != null;
        float aspect = (float) width / height;
        float eyeX, eyeY, eyeZ;
        if (inside) {
            float mouseWeight = pose == Pose.COVER ? 1 : 0.32F;
            eyeX = cameraX.step(switch (pose) { case COVER -> 0; case MENU -> 0.39F; case SUBSCREEN -> 0.11F; }, dt);
            eyeZ = cameraZ.step(switch (pose) { case COVER -> 0.75F; case MENU -> 1.55F; case SUBSCREEN -> 2.18F; }, dt);
            eyeY = 1.61F + bob;
            float heading = yaw.step((pose == Pose.MENU ? -0.26F : 0) + mouseX * mouseWeight * 0.075F, dt);
            float elevation = pitch.step(mouseY * mouseWeight * -0.05F, dt);
            view.setLookAt(eyeX, eyeY, eyeZ, eyeX + heading, eyeY + elevation, eyeZ - 1, bob * 0.18F, 1, 0);
        } else {
            eyeX = 7.0F + (float) Math.sin(time * 0.23F) * 0.55F;
            eyeY = 3.55F + bob * 4;
            eyeZ = -14.6F + (float) Math.cos(time * 0.33F) * 0.42F;
            view.setLookAt(eyeX, eyeY, eyeZ, 0, 1.34F, 0.5F, bob * 0.33F, 1, 0);
        }
        projection.setPerspective((float) Math.toRadians(inside ? 55 : 48), aspect, 0.07F, 180);
        projection.mul(view, projectionView);
        Matrix4f oldProjection = RenderSystem.getProjectionMatrix();
        VertexSorting oldSorting = RenderSystem.getVertexSorting();
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix().set(view);
        try (GlState state = new GlState()) {
            RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
            RenderSystem.applyModelViewMatrix();
            if (program == 0) initialize();
            glEnable(GL_DEPTH_TEST);
            glDepthMask(true);
            glDepthFunc(GL_LEQUAL);
            glClear(GL_DEPTH_BUFFER_BIT);
            glDisable(GL_CULL_FACE);
            glDisable(GL_BLEND);
            glUseProgram(program);
            glBindTexture(GL_TEXTURE_2D, atlas.getId());
            glUniform3f(cameraUniform, eyeX, eyeY, eyeZ);
            glUniform1f(clockUniform, time);
            glUniform1i(interiorUniform, inside ? 1 : 0);
            matrix(matrixUniform, projectionView);

            draw(inside ? corridor : train, model.identity());
            float travel = (time * 19.0F) % CELL_LENGTH;
            for (int segment = -4; segment <= 4; segment++) {
                draw(scenery, model.translation(0, inside ? -0.23F : 0, segment * CELL_LENGTH + travel));
            }
            float stationTravel = (time * 19.0F) % (CELL_LENGTH * 7);
            draw(station, model.translation(0, 0, stationTravel - CELL_LENGTH * 4));
            if (inside) {
                for (int index = 0; index < 9; index++) {
                    float swing = (float) Math.sin(time * 2.0F + index) * 0.12F;
                    draw(lamp, model.translation(0.21F, 2.93F, -index * 4 - 0.35F).rotateZ(swing));
                }
            }
            buildWeather(time, inside);
            particles.upload(weather, GL_STREAM_DRAW);
            draw(particles, model.identity());

            glEnable(GL_BLEND);
            glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
            glBlendEquationSeparate(GL_FUNC_ADD, GL_FUNC_ADD);
            glDepthMask(false);
            draw(inside ? glass : beam, model.identity());
            glDepthMask(true);
            glClear(GL_DEPTH_BUFFER_BIT);
        } catch (RuntimeException | LinkageError error) {
            failed = true;
            LogUtils.getLogger().error("Unable to render the train scene", error);
        } finally {
            stack.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProjection, oldSorting);
        }
    }

    private void initialize() {
        int vertex = compile(GL_VERTEX_SHADER, VERTEX);
        int fragment = 0;
        try {
            fragment = compile(GL_FRAGMENT_SHADER, FRAGMENT);
            program = glCreateProgram();
            glAttachShader(program, vertex);
            glAttachShader(program, fragment);
            glBindAttribLocation(program, 0, "position");
            glBindAttribLocation(program, 1, "uv");
            glBindAttribLocation(program, 2, "surface");
            glLinkProgram(program);
            if (glGetProgrami(program, GL_LINK_STATUS) == GL_FALSE) throw new IllegalStateException(glGetProgramInfoLog(program));
        } finally {
            glDeleteShader(vertex);
            if (fragment != 0) glDeleteShader(fragment);
        }
        glUseProgram(program);
        glUniform1i(glGetUniformLocation(program, "blocks"), 0);
        matrixUniform = glGetUniformLocation(program, "projectionView");
        modelUniform = glGetUniformLocation(program, "model");
        cameraUniform = glGetUniformLocation(program, "camera");
        clockUniform = glGetUniformLocation(program, "clock");
        interiorUniform = glGetUniformLocation(program, "interior");
        int alignment = glGetInteger(GL_UNPACK_ALIGNMENT), rowLength = glGetInteger(GL_UNPACK_ROW_LENGTH);
        int skipPixels = glGetInteger(GL_UNPACK_SKIP_PIXELS), skipRows = glGetInteger(GL_UNPACK_SKIP_ROWS);
        try {
            atlas = createAtlas();
        } finally {
            glPixelStorei(GL_UNPACK_ALIGNMENT, alignment);
            glPixelStorei(GL_UNPACK_ROW_LENGTH, rowLength);
            glPixelStorei(GL_UNPACK_SKIP_PIXELS, skipPixels);
            glPixelStorei(GL_UNPACK_SKIP_ROWS, skipRows);
        }
        buildMeshes();
        particles = new Mesh();
    }

    private static int compile(int type, String source) {
        int shader = glCreateShader(type);
        glShaderSource(shader, source);
        glCompileShader(shader);
        if (glGetShaderi(shader, GL_COMPILE_STATUS) == GL_TRUE) return shader;
        String error = glGetShaderInfoLog(shader);
        glDeleteShader(shader);
        throw new IllegalStateException(error);
    }

    private static void matrix(int uniform, Matrix4f value) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            glUniformMatrix4fv(uniform, false, value.get(stack.mallocFloat(16)));
        }
    }

    private void draw(Mesh mesh, Matrix4f transform) {
        matrix(modelUniform, transform);
        glBindVertexArray(mesh.vao);
        glDrawArrays(GL_TRIANGLES, 0, mesh.count);
    }

    private static DynamicTexture createAtlas() {
        NativeImage pixels = new NativeImage(ATLAS_SIZE, ATLAS_SIZE, true);
        for (Block block : Block.values()) {
            try (InputStream stream = Minecraft.class.getResourceAsStream("/assets/minecraft/textures/block/" + block.path + ".png");
                 NativeImage source = stream == null ? null : NativeImage.read(stream)) {
                copyTile(pixels, block, source != null && source.getWidth() >= 16 && source.getHeight() >= 16 ? source : null);
            } catch (Exception error) {
                copyTile(pixels, block, null);
            }
        }
        DynamicTexture texture = new DynamicTexture(pixels);
        texture.setFilter(false, false);
        Minecraft.getInstance().getTextureManager().register(SRE.id("train_voxel_blocks"), texture);
        return texture;
    }

    private static void copyTile(NativeImage atlas, Block block, NativeImage source) {
        for (int row = 0; row < 16; row++) {
            for (int column = 0; column < 16; column++) {
                int color = block.placeholder - (((row ^ column) & 1) * 0x050505);
                int pixel = source == null ? (color & 0xFF00FF00) | ((color & 255) << 16) | ((color >> 16) & 255)
                        : source.getPixelRGBA(column, row);
                atlas.setPixelRGBA(block.column() * 16 + column, block.row() * 16 + row, pixel);
            }
        }
    }

    private enum Block {
        OAK("dark_oak_planks", 0xFF342721), LOG("stripped_dark_oak_log", 0xFF433028),
        SPRUCE("spruce_planks", 0xFF4C3830), BRICK("deepslate_bricks", 0xFF333640),
        TILE("deepslate_tiles", 0xFF32333A), POLISHED("polished_deepslate", 0xFF49474D),
        CHISELED("chiseled_deepslate", 0xFF39363D), WOOL("red_wool", 0xFF651B20),
        GOLD("gold_block", 0xFF9B7630), LANTERN("lantern", 0xFF98704A),
        BARS("iron_bars", 0xFF5A5450), GLASS("black_stained_glass", 0xFF201E27),
        SNOW("snow", 0xFF768391), TRUNK("spruce_log", 0xFF342B25),
        LEAVES("spruce_leaves", 0xFF243832), GLOW("ochre_froglight_side", 0xFFA17D46), RAIL("rail", 0xFF38343C);

        final String path;
        final int placeholder;

        Block(String path, int placeholder) { this.path = path; this.placeholder = placeholder; }
        int column() { return ordinal() % (ATLAS_SIZE / 16); }
        int row() { return ordinal() / (ATLAS_SIZE / 16); }
    }

    private static final class GlState implements AutoCloseable {
        private final int program = glGetInteger(GL_CURRENT_PROGRAM);
        private final int vao = glGetInteger(GL_VERTEX_ARRAY_BINDING);
        private final int buffer = glGetInteger(GL_ARRAY_BUFFER_BINDING);
        private final int activeTexture = glGetInteger(GL_ACTIVE_TEXTURE);
        private final boolean depth = glIsEnabled(GL_DEPTH_TEST);
        private final boolean depthWrite = glGetBoolean(GL_DEPTH_WRITEMASK);
        private final int depthFunction = glGetInteger(GL_DEPTH_FUNC);
        private final double clearDepth = glGetDouble(GL_DEPTH_CLEAR_VALUE);
        private final boolean cull = glIsEnabled(GL_CULL_FACE);
        private final boolean blend = glIsEnabled(GL_BLEND);
        private final int src = glGetInteger(GL_BLEND_SRC_RGB), dst = glGetInteger(GL_BLEND_DST_RGB);
        private final int srcAlpha = glGetInteger(GL_BLEND_SRC_ALPHA), dstAlpha = glGetInteger(GL_BLEND_DST_ALPHA);
        private final int equation = glGetInteger(GL_BLEND_EQUATION_RGB), alphaEquation = glGetInteger(GL_BLEND_EQUATION_ALPHA);
        private final int texture;

        GlState() {
            GlStateManager._activeTexture(GL_TEXTURE0);
            texture = glGetInteger(GL_TEXTURE_BINDING_2D);
            glClearDepth(1);
        }

        @Override
        public void close() {
            glUseProgram(program);
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, buffer);
            GlStateManager._bindTexture(texture);
            glBindTexture(GL_TEXTURE_2D, texture);
            GlStateManager._activeTexture(activeTexture);
            glDepthMask(depthWrite);
            glDepthFunc(depthFunction);
            glClearDepth(clearDepth);
            glBlendFuncSeparate(src, dst, srcAlpha, dstAlpha);
            glBlendEquationSeparate(equation, alphaEquation);
            restore(GL_DEPTH_TEST, depth);
            restore(GL_CULL_FACE, cull);
            restore(GL_BLEND, blend);
        }

        private static void restore(int capability, boolean enabled) {
            if (enabled) glEnable(capability); else glDisable(capability);
        }
    }

    private static final class Mesh {
        final int vao = glGenVertexArrays();
        final int buffer = glGenBuffers();
        int count;

        Mesh() {
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, buffer);
            for (int attribute = 0; attribute < 3; attribute++) {
                glEnableVertexAttribArray(attribute);
            }
            glVertexAttribPointer(0, 3, GL_FLOAT, false, STRIDE * Float.BYTES, 0L);
            glVertexAttribPointer(1, 2, GL_FLOAT, false, STRIDE * Float.BYTES, 3L * Float.BYTES);
            glVertexAttribPointer(2, 3, GL_FLOAT, false, STRIDE * Float.BYTES, 5L * Float.BYTES);
        }

        void upload(Geometry geometry, int usage) {
            count = geometry.vertices.position() / STRIDE;
            glBindBuffer(GL_ARRAY_BUFFER, buffer);
            glBufferData(GL_ARRAY_BUFFER, geometry.vertices.flip(), usage);
        }
    }

    private static final class Geometry {
        private FloatBuffer vertices = BufferUtils.createFloatBuffer(4096);

        void box(Block block, float x, float y, float z, float w, float h, float d) {
            box(block, x, y, z, w, h, d, 0, 1, 1);
        }

        void box(Block block, float x, float y, float z, float w, float h, float d,
                 float emission, float alpha, float shade) {
            face(block, x, y+h, z+d, w,0,0, 0,-h,0, shade*0.82F, emission, alpha);
            face(block, x+w, y+h, z, -w,0,0, 0,-h,0, shade*0.66F, emission, alpha);
            face(block, x, y+h, z, 0,0,d, 0,-h,0, shade*0.58F, emission, alpha);
            face(block, x+w, y+h, z+d, 0,0,-d, 0,-h,0, shade*0.74F, emission, alpha);
            face(block, x, y+h, z, w,0,0, 0,0,d, shade, emission, alpha);
            face(block, x, y, z+d, w,0,0, 0,0,-d, shade*0.55F, emission, alpha);
        }

        void face(Block block, float x, float y, float z, float ux, float uy, float uz,
                  float vx, float vy, float vz, float shade, float emission, float alpha) {
            int columns = Math.max(1, (int) Math.ceil(Math.max(Math.abs(ux), Math.max(Math.abs(uy), Math.abs(uz)))));
            int rows = Math.max(1, (int) Math.ceil(Math.max(Math.abs(vx), Math.max(Math.abs(vy), Math.abs(vz)))));
            for (int column = 0; column < columns; column++) {
                for (int row = 0; row < rows; row++) {
                    quad(block, x + ux * column / columns + vx * row / rows,
                            y + uy * column / columns + vy * row / rows,
                            z + uz * column / columns + vz * row / rows,
                            ux / columns, uy / columns, uz / columns,
                            vx / rows, vy / rows, vz / rows, shade, emission, alpha);
                }
            }
        }

        private void quad(Block block, float x, float y, float z, float ux, float uy, float uz,
                          float vx, float vy, float vz, float shade, float emission, float alpha) {
            float u = block.column() * 16F / ATLAS_SIZE, v = block.row() * 16F / ATLAS_SIZE;
            float inset = 0.02F / ATLAS_SIZE, span = 16F / ATLAS_SIZE - inset;
            if (vertices.remaining() < 6 * STRIDE) {
                FloatBuffer bigger = BufferUtils.createFloatBuffer(vertices.capacity() * 2);
                bigger.put(vertices.flip());
                vertices = bigger;
            }
            vertex(x,y,z,u+inset,v+inset,shade,emission,alpha);
            vertex(x+ux,y+uy,z+uz,u+span,v+inset,shade,emission,alpha);
            vertex(x+ux+vx,y+uy+vy,z+uz+vz,u+span,v+span,shade,emission,alpha);
            vertex(x,y,z,u+inset,v+inset,shade,emission,alpha);
            vertex(x+ux+vx,y+uy+vy,z+uz+vz,u+span,v+span,shade,emission,alpha);
            vertex(x+vx,y+vy,z+vz,u+inset,v+span,shade,emission,alpha);
        }

        private void vertex(float x, float y, float z, float u, float v, float shade, float emission, float alpha) {
            vertices.put(x).put(y).put(z).put(u).put(v).put(shade).put(emission).put(alpha);
        }

        Mesh bake() {
            Mesh mesh = new Mesh();
            mesh.upload(this, GL_STATIC_DRAW);
            return mesh;
        }
    }

    private void buildMeshes() {
        Geometry interior = new Geometry();
        Geometry windows = new Geometry();
        for (int index = -1; index < 9; index++) {
            float start = -index * 4 - 3.7F;
            corridorBay(interior, windows, start);
        }
        interior.box(Block.OAK, -1.55F, 0, -36.1F, 3.1F, 3.1F, 0.26F);
        interior.box(Block.SPRUCE, -0.56F, 0.04F, -35.83F, 1.12F, 2.4F, 0.06F);
        interior.box(Block.GOLD, 0.31F, 1.32F, -35.76F, 0.10F, 0.08F, 0.05F);
        corridor = interior.bake();
        glass = windows.bake();

        Geometry fixture = new Geometry();
        fixture.box(Block.BARS, -0.046F, -0.18F, -0.046F, 0.092F, 0.18F, 0.092F);
        fixture.box(Block.LANTERN, -0.18F, -0.55F, -0.18F, 0.36F, 0.38F, 0.36F, 0.88F, 1, 1);
        fixture.box(Block.POLISHED, -0.185F, -0.55F, -0.185F, 0.37F, 0.055F, 0.37F);
        fixture.box(Block.GLOW, -0.117F, -0.49F, -0.117F, 0.234F, 0.20F, 0.234F, 1, 1, 1);
        lamp = fixture.bake();

        Geometry consist = new Geometry();
        locomotive(consist);
        for (int car = 0; car < 5; car++) passengerCar(consist, -2.8F + car * 7.4F, car);
        train = consist.bake();

        Geometry headlight = new Geometry();
        for (int band = 0; band < 6; band++) {
            float start = band * 2.2F;
            float radius = 0.19F + start * 0.132F;
            float farRadius = radius + 0.29F;
            float depth = -9.27F - start;
            float opacity = 0.15F * (1 - band / 6F);
            headlight.face(Block.GLOW, -radius, 1.88F, depth, radius * 2, 0, 0,
                    -0.29F, -0.09F, -2.2F, 1, 1, opacity);
            headlight.face(Block.GLOW, radius, 1.88F, depth, 0, farRadius * 0.65F, 0,
                    0.29F, -0.09F, -2.2F, 1, 1, opacity * 0.49F);
            headlight.face(Block.GLOW, -radius, 1.88F, depth, 0, farRadius * 0.65F, 0,
                    -0.29F, -0.09F, -2.2F, 1, 1, opacity * 0.49F);
        }
        beam = headlight.bake();
        scenery = landscape().bake();
        station = stationPlatform().bake();
    }

    private static void corridorBay(Geometry room, Geometry panes, float start) {
        for (int block = 0; block < 4; block++) {
            float z = start + block;
            for (int side = -1; side < 2; side++) {
                room.box(Block.OAK, side - 0.5F, -0.19F, z, 1, 0.19F, 1);
                room.box(Block.OAK, side - 0.5F, 3.04F, z, 1, 0.15F, 1);
            }
            room.box(Block.WOOL, -0.62F, 0, z, 1.24F, 0.022F, 1, 0, 1, 0.67F);
            room.box(Block.GOLD, -0.64F, 0, z, 0.042F, 0.025F, 1, 0, 1, 0.54F);
            room.box(Block.GOLD, 0.60F, 0, z, 0.042F, 0.025F, 1, 0, 1, 0.54F);
            room.box(Block.LOG, -1.58F, 0, z, 0.16F, 0.27F, 1);
            room.box(Block.OAK, -1.60F, 0.27F, z, 0.12F, 2.77F, 1);
            room.box(Block.LOG, 1.43F, 0, z, 0.17F, 0.28F, 1);
            room.box(Block.OAK, 1.49F, 0.28F, z, 0.12F, 0.75F, 1);
            room.box(Block.OAK, 1.49F, 2.46F, z, 0.12F, 0.58F, 1);
        }
        float door = start + 0.88F;
        room.box(Block.LOG, -1.48F, 0, door - 0.12F, 0.10F, 2.52F, 0.12F);
        room.box(Block.LOG, -1.48F, 0, door + 1.05F, 0.10F, 2.52F, 0.12F);
        room.box(Block.LOG, -1.48F, 2.39F, door, 0.10F, 0.13F, 1.05F);
        room.box(Block.SPRUCE, -1.48F, 0.035F, door, 0.049F, 2.34F, 1.05F, 0, 1, 0.70F);
        for (int panel = 0; panel < 2; panel++) {
            room.box(Block.OAK, -1.43F, 0.22F + panel * 0.98F, door + 0.13F, 0.017F, 0.72F, 0.79F);
        }
        room.box(Block.GOLD, -1.41F, 1.12F, door + 0.10F, 0.076F, 0.075F, 0.15F);
        room.box(Block.GOLD, -1.41F, 1.95F, door + 0.36F, 0.030F, 0.12F, 0.30F, 0, 1, 0.71F);
        for (int separator = 0; separator < 2; separator++) {
            float z = start + separator * 2;
            room.box(Block.LOG, 1.42F, 1.03F, z, 0.19F, 1.43F, 0.24F);
            room.box(Block.LOG, 1.43F, 1.03F, z + 0.24F, 0.18F, 0.11F, 1.76F);
            room.box(Block.LOG, 1.43F, 2.34F, z + 0.24F, 0.18F, 0.12F, 1.76F);
            room.box(Block.LOG, 1.46F, 1.14F, z + 1.09F, 0.13F, 1.20F, 0.065F);
            panes.quad(Block.GLASS, 1.55F, 2.34F, z + 0.24F, 0,0,1.76F,
                    0,-1.20F,0, 0.80F, 0.21F, 0.32F);
        }
        room.box(Block.LOG, -1.45F, 2.84F, start, 2.9F, 0.20F, 0.23F);
        room.box(Block.LOG, -1.49F, 2.63F, start, 0.35F, 0.24F, 0.23F);
        room.box(Block.LOG, 1.14F, 2.63F, start, 0.35F, 0.24F, 0.23F);
        room.box(Block.LOG, -1.49F, 0.03F, start, 0.17F, 2.76F, 0.29F);
    }

    private static void chassis(Geometry mesh, float start, float length) {
        mesh.box(Block.POLISHED, -1.42F, 0.28F, start, 2.84F, 0.42F, length);
        mesh.box(Block.CHISELED, -0.31F, 0.27F, start + length, 0.62F, 0.25F, 0.66F);
        for (float axle : new float[]{start + 0.72F, start + length - 1.29F}) {
            for (float side : new float[]{-1.26F, 0.98F}) {
                mesh.box(Block.TILE, side, 0.09F, axle, 0.28F, 0.57F, 0.64F);
                mesh.box(Block.CHISELED, side - 0.02F, 0.25F, axle + 0.17F, 0.32F, 0.24F, 0.28F);
            }
        }
    }

    private static void locomotive(Geometry mesh) {
        float start = -9.22F;
        chassis(mesh, start, 5.82F);
        mesh.box(Block.POLISHED, -1.26F, 0.66F, start, 2.52F, 0.38F, 3.63F);
        mesh.box(Block.TILE, -1.03F, 1.04F, start + 0.20F, 2.06F, 0.89F, 3.62F);
        mesh.box(Block.POLISHED, -0.78F, 1.93F, start + 0.13F, 1.56F, 0.28F, 3.70F);
        mesh.box(Block.CHISELED, -0.76F, 1.11F, start - 0.02F, 1.52F, 0.72F, 0.26F);
        mesh.box(Block.GOLD, -0.30F, 1.76F, start - 0.075F, 0.60F, 0.52F, 0.25F);
        mesh.box(Block.GLOW, -0.226F, 1.83F, start - 0.092F, 0.452F, 0.37F, 0.06F, 1, 1, 1);
        mesh.box(Block.BARS, -1.14F, 0.25F, start - 0.14F, 2.28F, 0.40F, 0.32F);
        mesh.box(Block.CHISELED, -0.26F, 2.21F, start + 1.42F, 0.52F, 0.82F, 0.55F);
        mesh.box(Block.TILE, -0.34F, 2.91F, start + 1.36F, 0.68F, 0.18F, 0.67F);
        mesh.box(Block.OAK, -1.27F, 0.71F, -5.92F, 2.54F, 1.94F, 2.28F);
        mesh.box(Block.GLOW, 1.274F, 1.47F, -5.57F, 0.022F, 0.57F, 0.94F, 0.82F, 1, 1);
        mesh.box(Block.BRICK, -1.44F, 2.64F, -6.09F, 2.88F, 0.21F, 2.62F);
        mesh.box(Block.GOLD, -1.30F, 1.06F, -5.92F, 2.60F, 0.063F, 2.28F);
    }

    private static void passengerCar(Geometry mesh, float start, int car) {
        chassis(mesh, start, 6.75F);
        mesh.box(Block.TILE, -1.31F, 0.69F, start, 2.62F, 0.51F, 6.75F);
        mesh.box(Block.GOLD, -1.34F, 1.14F, start, 2.68F, 0.065F, 6.75F, 0, 1, 0.78F);
        mesh.box(Block.OAK, -1.30F, 1.20F, start, 2.60F, 1.28F, 6.75F);
        mesh.box(Block.BRICK, -1.44F, 2.49F, start - 0.07F, 2.88F, 0.18F, 6.89F);
        mesh.box(Block.POLISHED, -1.19F, 2.67F, start, 2.38F, 0.16F, 6.75F);
        mesh.box(Block.TILE, -0.85F, 2.83F, start + 0.06F, 1.70F, 0.09F, 6.63F);
        for (int slot = 0; slot < 5; slot++) {
            float z = start + 0.49F + slot * 1.18F;
            float glow = (car + slot * 3) % 7 == 5 ? 0.18F : 0.52F + (4 - car) * 0.083F;
            for (float side : new float[]{-1.359F, 1.297F}) {
                mesh.box(Block.LOG, side, 1.31F, z, 0.063F, 0.88F, 0.97F);
                float face = side > 0 ? side + 0.067F : side - 0.020F;
                mesh.box(Block.GLOW, face, 1.41F, z + 0.10F, 0.017F, 0.67F, 0.77F, glow, 1, 1);
                mesh.box(Block.LOG, face - 0.008F, 1.40F, z + 0.47F, 0.042F, 0.69F, 0.052F);
            }
        }
    }

    private static Geometry landscape() {
        Geometry world = new Geometry();
        for (int index = 0; index < 18; index++) {
            world.box(Block.BRICK, -2.16F, -0.69F, index, 4.32F, 0.62F, 1);
            world.box(Block.TILE, -2.34F, -0.23F, index, 0.20F, 0.21F, 1);
            world.box(Block.TILE, 2.14F, -0.23F, index, 0.20F, 0.21F, 1);
            world.box(Block.LOG, -1.23F, -0.085F, index + 0.26F, 2.46F, 0.085F, 0.22F);
            world.quad(Block.RAIL, -1.17F, 0.006F, index, 2.34F,0,0, 0,0,1, 0.70F, 0, 1);
            world.box(Block.POLISHED, -1.12F, -0.026F, index, 0.105F, 0.085F, 1);
            world.box(Block.POLISHED, 1.015F, -0.026F, index, 0.105F, 0.085F, 1);
        }
        world.box(Block.BRICK, -1.69F, -9, 7, 3.38F, 8.45F, 1.42F);
        world.box(Block.CHISELED, -1.90F, -1.76F, 6.77F, 3.80F, 0.43F, 1.88F);
        world.box(Block.BRICK, 2.4F, -8, 11.8F, 0.66F, 5.95F, 0.73F);
        world.box(Block.POLISHED, 2.61F, -2, 12.02F, 0.22F, 6.25F, 0.22F);
        world.box(Block.LOG, 2.19F, 3.87F, 12.02F, 1.20F, 0.16F, 0.22F);
        world.box(Block.POLISHED, 3.28F, 3.64F, 12.01F, 0.21F, 0.24F, 0.23F);
        world.box(Block.POLISHED, 3.12F, 4.04F, 0, 0.042F, 0.042F, 18);
        world.box(Block.SNOW, -18, -9.4F, 0, 16, 0.20F, 18, 0, 1, 0.48F);
        world.box(Block.SNOW, 2, -9.4F, 0, 16, 0.20F, 18, 0, 1, 0.48F);
        for (int index = 0; index < 15; index++) {
            float z = index * 1.17F;
            float x = index % 2 == 0 ? 5.2F + index % 5 * 2.6F : -4.5F - index % 5 * 2.65F;
            float base = -6.7F - index % 4 * 0.63F;
            float tall = index % 4 == 0 ? 7.4F + index % 3 * 0.57F : 3.6F + index % 6 * 0.57F;
            world.box(Block.BRICK, x - 1.64F, -9.19F, z - 0.72F, 3.28F, base + 8.93F, 2.02F);
            world.box(Block.SNOW, x - 1.8F, base - 0.27F, z - 0.86F, 3.6F, 0.27F, 2.30F);
            world.box(Block.TRUNK, x - 0.16F, base, z - 0.18F, 0.32F, tall, 0.36F);
            for (int branch = 0; branch < 5; branch++) {
                float radius = (0.81F - branch * 0.132F) * tall / 4;
                float level = base + tall * (0.29F + branch * 0.146F);
                world.box(Block.LEAVES, x - radius, level, z - radius, radius * 2, tall * 0.17F, radius * 2, 0, 1, 0.65F);
                world.box(Block.SNOW, x - radius * 0.86F, level + tall * 0.17F, z - radius * 0.79F,
                        radius * 1.72F, 0.10F, radius * 1.58F, 0, 1, 0.62F);
            }
        }
        return world;
    }

    private static Geometry stationPlatform() {
        Geometry platform = new Geometry();
        platform.box(Block.BRICK, 8.3F, -2.65F, 0, 3.5F, 0.70F, 12);
        platform.box(Block.POLISHED, 8.3F, -1.95F, 0, 3.5F, 0.16F, 12);
        platform.box(Block.LOG, 9.0F, 1.65F, 0, 3.1F, 0.21F, 12);
        for (int index = 0; index < 3; index++) {
            float z = 1 + 5 * index;
            platform.box(Block.TRUNK, 9.14F, -1.79F, z, 0.30F, 3.44F, 0.30F);
            platform.box(Block.GLOW, 8.8F, 1.15F, z, 0.30F, 0.39F, 0.34F, 0.93F, 1, 1);
        }
        return platform;
    }

    private record Snow(float x, float y, float z, float size, float speed) { }

    private static Snow[] createSnow() {
        Random random = new Random(1701);
        Snow[] result = new Snow[440];
        for (int index = 0; index < result.length; index++) {
            result[index] = new Snow(random.nextFloat(), random.nextFloat(), random.nextFloat(),
                    0.018F + random.nextFloat() * 0.049F, 0.6F + random.nextFloat() * 0.7F);
        }
        return result;
    }

    private static float wrap(float value) { return value - Mth.floor(value); }

    private void buildWeather(float time, boolean inside) {
        weather.vertices.clear();
        for (Snow flake : flakes) {
            float x = (inside ? 1.76F : -9.0F) + wrap(flake.x + time * 0.32F * flake.speed) * (inside ? 17 : 26);
            float y = -3 + wrap(flake.y - time * 0.53F * flake.speed) * 12;
            float z = -49 + wrap(flake.z + time * 0.57F * flake.speed) * 66;
            weather.box(Block.SNOW, x, y, z, flake.size, flake.size * 1.25F, flake.size, 2, 1, 1);
        }
        for (int index = 0; index < 45; index++) {
            Snow flake = flakes[index];
            float x = (inside ? 1.67F : 3.3F) + wrap(flake.x + time * 0.45F) * 6;
            float y = -0.8F + wrap(flake.y - time * 0.57F) * 6;
            float z = (inside ? -15 : -19) + wrap(flake.z + time * 0.86F) * 17;
            weather.box(Block.SNOW, x, y, z, flake.size, flake.size * 1.25F, flake.size, 2, 1, 1);
        }
        if (!inside) {
            for (int index = 0; index < 30; index++) {
                Snow seed = flakes[index];
                float age = wrap(seed.x + time * (0.55F + seed.speed * 0.25F));
                float x = (seed.y - 0.5F) * age * 1.7F;
                float z = -7.55F + age * 7.4F;
                float y = 3.06F + age * 2.1F;
                float size = 0.16F + age * 0.44F;
                weather.box(Block.POLISHED, x, y, z, size, size * 0.8F, size, 0, 1, 0.57F);
                if (age < 0.65F) weather.box(Block.GLOW, x + 0.33F, y, z - 0.35F, 0.033F, 0.04F, 0.033F, 0.9F, 1, 1);
            }
        }
    }
}
