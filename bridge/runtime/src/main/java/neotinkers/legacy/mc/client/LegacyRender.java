package neotinkers.legacy.mc.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.MultiBufferSource;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Quaternionf;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The 1.20.1 immediate mode drawing API on top of 1.21.1.
 * <p>
 * In 1.20.1 a {@link Tesselator} owned one {@link BufferBuilder} that was started with {@code begin(mode, format)} and
 * drawn with {@code tesselator.end()}. In 1.21.1 {@code tesselator.begin(mode, format)} returns a new builder each time
 * and the caller builds and uploads the mesh. Legacy code holds on to the builder from {@code getBuilder()} before it
 * knows the format, so that builder is a stand-in: {@code begin} copies the state of a real builder into it, after which
 * every vertex call on it writes into the tesselator's buffer as usual.
 */
public final class LegacyRender {
    private static final Map<Tesselator, BufferBuilder> BUILDERS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<BufferBuilder, Object> OWNERS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<BufferBuilder, ByteBufferBuilder> BUFFERS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final List<Field> FIELDS = new ArrayList<>();
    private static ModelViewPoseStack modelView;

    static {
        for (Field f : BufferBuilder.class.getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers())) {
                f.setAccessible(true);
                FIELDS.add(f);
            }
        }
    }

    private LegacyRender() {
    }

    /** {@code tesselator.getBuilder()}: the tesselator's stand-in builder. */
    public static BufferBuilder getBuilder(Tesselator tesselator) {
        return BUILDERS.computeIfAbsent(tesselator, t -> {
            BufferBuilder b = blank();
            OWNERS.put(b, t);
            return b;
        });
    }

    /** {@code new BufferBuilder(capacity)}: a stand-in builder with its own buffer. */
    public static BufferBuilder newBuilder(int capacity) {
        BufferBuilder b = blank();
        ByteBufferBuilder buffer = new ByteBufferBuilder(Math.max(capacity, 256));
        BUFFERS.put(b, buffer);
        OWNERS.put(b, buffer);
        return b;
    }

    /** {@code builder.begin(mode, format)}. */
    public static void begin(BufferBuilder builder, VertexFormat.Mode mode, VertexFormat format) {
        Object owner = OWNERS.get(builder);
        BufferBuilder real;
        if (owner instanceof Tesselator t) {
            real = t.begin(mode, format);
        } else {
            ByteBufferBuilder buffer = owner instanceof ByteBufferBuilder b ? b : bufferOf(builder);
            real = new BufferBuilder(buffer, mode, format);
        }
        copy(real, builder);
    }

    /** {@code builder.building()}. */
    public static boolean building(BufferBuilder builder) {
        try {
            for (Field f : FIELDS) {
                if (f.getName().equals("building")) {
                    return f.getBoolean(builder);
                }
            }
        } catch (IllegalAccessException ignored) {
        }
        return false;
    }

    /** {@code builder.end()}: the mesh (the old RenderedBuffer), or null when nothing was drawn. */
    public static MeshData end(BufferBuilder builder) {
        return building(builder) ? builder.build() : null;
    }

    /** {@code tesselator.end()}: builds and draws what was added since {@code begin}. */
    public static void end(Tesselator tesselator) {
        BufferBuilder b = BUILDERS.get(tesselator);
        if (b != null) {
            drawWithShader(end(b));
        }
    }

    /** {@code BufferUploader.drawWithShader(buffer)}: an empty draw was a no-op. */
    public static void drawWithShader(MeshData mesh) {
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }

    /** {@code BufferUploader.draw(buffer)}. */
    public static void draw(MeshData mesh) {
        if (mesh != null) {
            BufferUploader.draw(mesh);
        }
    }

    /** {@code MultiBufferSource.immediate(builder)}: a buffer source over a buffer of the builder's own. */
    public static MultiBufferSource.BufferSource immediate(BufferBuilder builder) {
        return MultiBufferSource.immediate(bufferOf(builder));
    }

    /** {@code RenderSystem.getModelViewStack()} was a PoseStack; operations on it now go to the matrix stack. */
    public static PoseStack getModelViewStack() {
        if (modelView == null) {
            modelView = new ModelViewPoseStack();
        }
        return modelView;
    }

    private static ByteBufferBuilder bufferOf(BufferBuilder builder) {
        return BUFFERS.computeIfAbsent(builder, b -> new ByteBufferBuilder(1536));
    }

    private static BufferBuilder blank() {
        // the fields are filled by begin(); until then the builder is not building, like a fresh 1.20.1 builder
        BufferBuilder b = new BufferBuilder(new ByteBufferBuilder(256), VertexFormat.Mode.QUADS, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION);
        try {
            for (Field f : FIELDS) {
                if (f.getName().equals("building")) {
                    f.setBoolean(b, false);
                }
            }
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
        return b;
    }

    private static void copy(BufferBuilder from, BufferBuilder to) {
        try {
            for (Field f : FIELDS) {
                f.set(to, f.get(from));
            }
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("cannot start a legacy buffer builder", e);
        }
    }

    /** A pose stack whose operations also apply to the 1.21.1 model view matrix stack. */
    private static final class ModelViewPoseStack extends PoseStack {
        private Matrix4fStack stack() {
            return RenderSystem.getModelViewStack();
        }

        @Override
        public void pushPose() {
            super.pushPose();
            stack().pushMatrix();
        }

        @Override
        public void popPose() {
            super.popPose();
            stack().popMatrix();
        }

        @Override
        public void translate(double x, double y, double z) {
            translate((float) x, (float) y, (float) z);
        }

        @Override
        public void translate(float x, float y, float z) {
            super.translate(x, y, z);
            stack().translate(x, y, z);
        }

        @Override
        public void scale(float x, float y, float z) {
            super.scale(x, y, z);
            stack().scale(x, y, z);
        }

        @Override
        public void mulPose(Quaternionf rotation) {
            super.mulPose(rotation);
            stack().rotate(rotation);
        }

        @Override
        public void rotateAround(Quaternionf rotation, float x, float y, float z) {
            super.rotateAround(rotation, x, y, z);
            stack().rotateAround(rotation, x, y, z);
        }

        @Override
        public void mulPose(Matrix4f matrix) {
            super.mulPose(matrix);
            stack().mul(matrix);
        }

        @Override
        public void setIdentity() {
            super.setIdentity();
            stack().identity();
        }
    }
}
