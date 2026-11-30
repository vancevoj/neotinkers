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

    /** 1.20.1 {@code new VertexFormatElement(index, type, usage, count)}: 1.21.1 registers elements under an id */
    public static VertexFormatElement element(int index, VertexFormatElement.Type type, VertexFormatElement.Usage usage, int count) {
        return VertexFormatElement.register(VertexFormatElement.findNextId(), index, type, usage, count);
    }
}
