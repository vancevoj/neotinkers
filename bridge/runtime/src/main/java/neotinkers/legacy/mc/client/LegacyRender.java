package neotinkers.legacy.mc.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.lwjgl.system.MemoryUtil;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Quaternionf;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SequencedMap;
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
    /** buffers handed to the super constructor of a legacy BufferBuilder subclass, before its first begin */
    private static final Map<ByteBufferBuilder, Boolean> SUBCLASS_BUFFERS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<BufferBuilder, Boolean> BEGUN = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<BufferBuilder, VertexSorting> SORTING = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<BufferBuilder, ElementCursor> CURSORS = Collections.synchronizedMap(new WeakHashMap<>());
    private static Field bufferField;
    private static Field formatField;
    private static Field elementsToFillField;
    private static Method beginElement;
    private static ModelViewPoseStack modelView;

    static {
        for (Field f : BufferBuilder.class.getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers())) {
                f.setAccessible(true);
                FIELDS.add(f);
                switch (f.getName()) {
                    case "buffer" -> bufferField = f;
                    case "format" -> formatField = f;
                    case "elementsToFill" -> elementsToFillField = f;
                    default -> {
                    }
                }
            }
        }
        try {
            beginElement = BufferBuilder.class.getDeclaredMethod("beginElement", VertexFormatElement.class);
            beginElement.setAccessible(true);
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException("BufferBuilder has no beginElement", e);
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
            ByteBufferBuilder buffer = bufferOf(builder);
            real = new BufferBuilder(buffer, mode, format);
        }
        copy(real, builder);
        BEGUN.put(builder, Boolean.TRUE);
        SORTING.remove(builder);
        CURSORS.remove(builder);
    }

    /** {@code builder.building()}. */
    public static boolean building(BufferBuilder builder) {
        if (!BEGUN.containsKey(builder) && SUBCLASS_BUFFERS.containsKey(get(bufferField, builder))) {
            // a legacy subclass that was never begun: a fresh 1.20.1 builder was not building
            return false;
        }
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
        if (!building(builder)) {
            return null;
        }
        MeshData mesh = builder.build();
        VertexSorting sorting = SORTING.remove(builder);
        if (mesh != null && sorting != null) {
            // 1.20.1 sorted the quads of a builder given a sorting when it ended; 1.21.1 sorts the mesh
            mesh.sortQuads((ByteBufferBuilder) get(bufferField, builder), sorting);
        }
        return mesh;
    }

    /** {@code builder.setQuadSorting(sorting)}: applied when the builder ends */
    public static void setQuadSorting(BufferBuilder builder, VertexSorting sorting) {
        SORTING.put(builder, sorting);
    }

    /**
     * {@code super(capacity)} of a legacy BufferBuilder subclass: 1.21.1 builders are made per draw over a byte buffer.
     * The subclass gets a buffer of the asked capacity that {@code begin} then draws into, like any stand-in builder.
     */
    public static ByteBufferBuilder subclassBuffer(int capacity) {
        ByteBufferBuilder buffer = new ByteBufferBuilder(Math.max(capacity, 256));
        SUBCLASS_BUFFERS.put(buffer, Boolean.TRUE);
        return buffer;
    }

    /** the mode a legacy subclass is constructed with until its first {@code begin} */
    public static VertexFormat.Mode subclassMode(ByteBufferBuilder buffer) {
        return VertexFormat.Mode.QUADS;
    }

    /** the format a legacy subclass is constructed with until its first {@code begin} */
    public static VertexFormat subclassFormat(VertexFormat.Mode mode) {
        return com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION;
    }

    /** 1.20.1 {@code DefaultedVertexConsumer.defaultColorSet}: 1.21.1 builders have no default color (see LegacyClient) */
    public static boolean defaultColorSet(BufferBuilder builder) {
        return false;
    }

    /**
     * 1.20.1 {@code BufferVertexConsumer.currentElement()}: the element the next element write goes to. 1.21.1 builders
     * keep the elements a vertex still needs; the current one is the first of those in the format's order.
     */
    public static VertexFormatElement currentElement(BufferBuilder builder) {
        ElementCursor cursor = CURSORS.get(builder);
        if (cursor != null && cursor.element != null) {
            return cursor.element;
        }
        VertexFormat format = (VertexFormat) get(formatField, builder);
        int toFill = (Integer) get(elementsToFillField, builder);
        for (VertexFormatElement e : format.getElements()) {
            if ((toFill & e.mask()) != 0) {
                return e;
            }
        }
        return format.getElements().get(format.getElements().size() - 1);
    }

    /** 1.20.1 {@code BufferVertexConsumer.putFloat(offset, value)}: a float at a byte offset into the current element */
    public static void putFloat(BufferBuilder builder, int offset, float value) {
        long pointer = cursor(builder).pointer;
        if (pointer != -1L) {
            MemoryUtil.memPutFloat(pointer + offset, value);
        }
    }

    /** 1.20.1 {@code BufferVertexConsumer.putShort(offset, value)} */
    public static void putShort(BufferBuilder builder, int offset, short value) {
        long pointer = cursor(builder).pointer;
        if (pointer != -1L) {
            MemoryUtil.memPutShort(pointer + offset, value);
        }
    }

    /** 1.20.1 {@code BufferVertexConsumer.putByte(offset, value)} */
    public static void putByte(BufferBuilder builder, int offset, byte value) {
        long pointer = cursor(builder).pointer;
        if (pointer != -1L) {
            MemoryUtil.memPutByte(pointer + offset, value);
        }
    }

    /** 1.20.1 {@code BufferVertexConsumer.nextElement()}: the current element is done (marked written if nothing was put) */
    public static void nextElement(BufferBuilder builder) {
        cursor(builder);
        CURSORS.remove(builder);
    }

    /** the current element of a builder, started (claimed in the vertex) on first use */
    private static ElementCursor cursor(BufferBuilder builder) {
        ElementCursor cursor = CURSORS.get(builder);
        if (cursor == null) {
            VertexFormatElement element = currentElement(builder);
            long pointer;
            try {
                pointer = (Long) beginElement.invoke(builder, element);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("cannot write a legacy vertex element", e);
            }
            cursor = new ElementCursor(element, pointer);
            CURSORS.put(builder, cursor);
        }
        return cursor;
    }

    private record ElementCursor(VertexFormatElement element, long pointer) {
    }

    /** {@code new MultiBufferSource.BufferSource(builder, fixed)} of a subclass: the fixed builders' buffers, in order */
    public static SequencedMap<RenderType, ByteBufferBuilder> fixedBuffers(Map<RenderType, BufferBuilder> builders) {
        SequencedMap<RenderType, ByteBufferBuilder> out = new LinkedHashMap<>();
        builders.forEach((type, builder) -> out.put(type, bufferOf(builder)));
        return out;
    }

    /** the byte buffer a legacy builder draws into, for 1.21.1 APIs that take buffers */
    public static ByteBufferBuilder bufferOf(BufferBuilder builder) {
        Object owner = OWNERS.get(builder);
        if (owner instanceof ByteBufferBuilder b) {
            return b;
        }
        Object own = get(bufferField, builder);
        if (own instanceof ByteBufferBuilder b && SUBCLASS_BUFFERS.containsKey(b)) {
            return b;
        }
        return BUFFERS.computeIfAbsent(builder, k -> new ByteBufferBuilder(1536));
    }

    /** {@code renderLevel}'s 1.20.1 pose stack: 1.21.1 puts the camera rotation in the model view matrix instead */
    public static PoseStack levelPoseStack() {
        return new PoseStack();
    }

    /** {@code renderLevel}'s 1.20.1 partial tick */
    public static float levelPartialTick(DeltaTracker tracker) {
        return tracker.getGameTimeDeltaPartialTick(false);
    }

    /** {@code renderLevel}'s 1.20.1 frame end time (only passed on to the chunk compile budget) */
    public static long levelFinishNanos(DeltaTracker tracker) {
        return Util.getNanos();
    }

    private static Object get(Field f, Object o) {
        try {
            return f.get(o);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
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
