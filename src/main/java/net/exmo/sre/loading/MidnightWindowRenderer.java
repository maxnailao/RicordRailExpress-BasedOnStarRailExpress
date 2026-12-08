package net.exmo.sre.loading;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import io.wifi.starrailexpress.SREClientConfig;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.system.MemoryStack;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.lwjgl.opengl.GL32C.*;

public final class MidnightWindowRenderer {
    public static final int STORM = 0;
    public static final int CABIN = 1;
    public static final int SUBSCREEN = 2;
    private static final String SHADERS = "/assets/starrailexpress/shaders/cinema/";
    private static int program, vao;
    private static int resolution, time, speed, mouse, mode, hover, performance, distance;
    private static boolean unavailable;

    private MidnightWindowRenderer() { }

    static boolean motionEnabled() {
        return !SREClientConfig.instance().ultraPerfMode && SREClientConfig.menuAnimationsEnabled();
    }

    static void render(GuiGraphics graphics, int view, float seconds, float travel, float rate) {
        render(graphics, view, seconds, travel, rate, 0, 0, 0.5F, 0.5F, 0);
    }

    static void render(GuiGraphics graphics, int view, float seconds, float travel, float rate,
                       float mouseX, float mouseY, float hoverX, float hoverY, float intensity) {
        RenderSystem.assertOnRenderThread();
        if (!unavailable && program == 0) {
            try {
                initialize();
            } catch (IOException | RuntimeException | LinkageError error) {
                unavailable = true;
                LogUtils.getLogger().warn("Midnight window shader unavailable", error);
            }
        }
        if (unavailable) {
            graphics.fillGradient(0, 0, graphics.guiWidth(), graphics.guiHeight(),
                    0xFF060B14, view == SUBSCREEN ? 0xFF101622 : 0xFF284464);
            return;
        }

        graphics.flush();
        int previousProgram = glGetInteger(GL_CURRENT_PROGRAM);
        int previousVao = glGetInteger(GL_VERTEX_ARRAY_BINDING);
        boolean blend = glIsEnabled(GL_BLEND);
        boolean depth = glIsEnabled(GL_DEPTH_TEST);
        boolean cull = glIsEnabled(GL_CULL_FACE);
        boolean moving = motionEnabled();
        // This pass uses no VBO or texture and never changes the blend function or depth mask.
        // Temporarily change the raw GL enables so Minecraft's cached state stays coherent.
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var viewport = stack.mallocInt(4);
            glGetIntegerv(GL_VIEWPORT, viewport);
            glDisable(GL_BLEND);
            glDisable(GL_DEPTH_TEST);
            glDisable(GL_CULL_FACE);
            glUseProgram(program);
            glBindVertexArray(vao);
            glUniform2f(resolution, Math.max(1, viewport.get(2)), Math.max(1, viewport.get(3)));
            glUniform1f(time, moving ? seconds : 0);
            glUniform1f(distance, moving ? travel : 0);
            glUniform1f(speed, moving ? rate : 0);
            glUniform2f(mouse, moving ? mouseX : 0, moving ? mouseY : 0);
            glUniform1i(mode, view);
            glUniform3f(hover, hoverX, 1 - hoverY, intensity);
            glUniform1f(performance, moving ? 0 : 1);
            glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
        } finally {
            glBindVertexArray(previousVao);
            glUseProgram(previousProgram);
            if (cull) glEnable(GL_CULL_FACE);
            if (depth) glEnable(GL_DEPTH_TEST);
            if (blend) glEnable(GL_BLEND);
        }
    }

    private static void initialize() throws IOException {
        int vertex = 0, fragment = 0, candidate = 0;
        try {
            vertex = compile(GL_VERTEX_SHADER, "midnight.vsh");
            fragment = compile(GL_FRAGMENT_SHADER, "midnight.fsh");
            candidate = glCreateProgram();
            glAttachShader(candidate, vertex);
            glAttachShader(candidate, fragment);
            glBindFragDataLocation(candidate, 0, "fragColor");
            glLinkProgram(candidate);
            if (glGetProgrami(candidate, GL_LINK_STATUS) == GL_FALSE) {
                throw new IllegalStateException(glGetProgramInfoLog(candidate));
            }
            resolution = glGetUniformLocation(candidate, "uResolution");
            time = glGetUniformLocation(candidate, "uTime");
            distance = glGetUniformLocation(candidate, "uDistance");
            speed = glGetUniformLocation(candidate, "uSpeed");
            mouse = glGetUniformLocation(candidate, "uMouse");
            mode = glGetUniformLocation(candidate, "uMode");
            hover = glGetUniformLocation(candidate, "uHoverSpot");
            performance = glGetUniformLocation(candidate, "uPerfMode");
            vao = glGenVertexArrays();
            if (vao == 0) throw new IllegalStateException("Could not create midnight window VAO");
            glDetachShader(candidate, vertex);
            glDetachShader(candidate, fragment);
            program = candidate;
        } finally {
            if (candidate != 0 && program != candidate) glDeleteProgram(candidate);
            if (vertex != 0) glDeleteShader(vertex);
            if (fragment != 0) glDeleteShader(fragment);
        }
    }

    private static int compile(int type, String file) throws IOException {
        String source;
        try (var stream = MidnightWindowRenderer.class.getResourceAsStream(SHADERS + file)) {
            if (stream == null) throw new IOException("Missing " + file);
            source = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
        int shader = glCreateShader(type);
        glShaderSource(shader, source);
        glCompileShader(shader);
        if (glGetShaderi(shader, GL_COMPILE_STATUS) == GL_FALSE) {
            String log = glGetShaderInfoLog(shader);
            glDeleteShader(shader);
            throw new IllegalStateException(file + ": " + log);
        }
        return shader;
    }
}
