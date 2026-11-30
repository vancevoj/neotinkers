package neotinkers.legacy.mc.client;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;

import java.util.Map;

/**
 * 1.20.1 vertex formats on 1.21.1's: formats were built from a name to element map with explicit padding elements;
 * 1.21.1 builds them with a builder and pads by size. Elements are records with registered ids.
 */
public final class LegacyVertexFormats {
    /** 1.20.1 {@code DefaultVertexFormat.ELEMENT_PADDING} (one unsigned byte): only ever used inside a legacy format map */
    public static final VertexFormatElement PADDING = new VertexFormatElement(VertexFormatElement.MAX_COUNT - 1, 0,
            VertexFormatElement.Type.UBYTE, VertexFormatElement.Usage.GENERIC, 1);

    private LegacyVertexFormats() {
    }

    /** 1.20.1 {@code new VertexFormat(ImmutableMap<String, VertexFormatElement>)} */
    public static VertexFormat format(ImmutableMap<String, VertexFormatElement> elements) {
        VertexFormat.Builder builder = VertexFormat.builder();
        for (Map.Entry<String, VertexFormatElement> e : elements.entrySet()) {
            if (e.getValue() == PADDING) {
                builder.padding(PADDING.byteSize());
            } else {
                builder.add(e.getKey(), e.getValue());
            }
        }
        return builder.build();
    }

    /** 1.20.1 {@code VertexFormat.getElements()} */
    public static ImmutableList<VertexFormatElement> elements(VertexFormat format) {
        return ImmutableList.copyOf(format.getElements());
    }

    /** 1.20.1 {@code VertexFormat.getOffset(index)}: the offset of the element at that position */
    public static int offset(VertexFormat format, int index) {
        return format.getOffset(format.getElements().get(index));
    }

    /**
     * 1.20.1 {@code new VertexFormatElement(index, type, usage, count)}: 1.21.1 registers elements under an id. Legacy
     * elements take free ids from the top: an addon may make one while the vanilla elements are still being registered
     * (Sakura Tinker builds its element inside the vertex usage enum's static init), and the lowest free id would then be
     * one a vanilla element is about to claim.
     */
    public static VertexFormatElement element(int index, VertexFormatElement.Type type, VertexFormatElement.Usage usage, int count) {
        // the top id stays out: it is PADDING's, which is never registered
        for (int id = VertexFormatElement.MAX_COUNT - 2; id >= 0; id--) {
            if (VertexFormatElement.byId(id) == null) {
                return VertexFormatElement.register(id, index, type, usage, count);
            }
        }
        throw new IllegalStateException("VertexFormatElement count limit exceeded");
    }

    /**
     * 1.20.1 {@code VertexFormatElement.Usage.SetupState}: also got the element's index. Addon code that makes its own
     * usages (by extending the enum with a mixin) builds these; {@link #setupState} hands them to 1.21.1's usage.
     */
    @FunctionalInterface
    public interface SetupState {
        void setupBufferState(int count, int glType, int stride, long offset, int index, int stateIndex);
    }

    /** 1.20.1 {@code VertexFormatElement.Usage.ClearState}; 1.21.1 formats disable their attribute arrays themselves */
    @FunctionalInterface
    public interface ClearState {
        void clearBufferState(int index, int stateIndex);
    }

    /**
     * A 1.20.1 usage setup as 1.21.1's: 1.21.1 enables the attribute array before calling it and passes no element index
     * (only element index 0 of a non-UV usage was allowed, so it is 0 here).
     */
    public static VertexFormatElement.Usage.SetupState setupState(Object legacy) {
        SetupState setup = (SetupState) legacy;
        return (count, glType, stride, offset, stateIndex) -> setup.setupBufferState(count, glType, stride, offset, 0, stateIndex);
    }
}
