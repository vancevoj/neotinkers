package neotinkers.bridge.translator.data;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShadersTest {
    @Test
    void legacyFogCallsGetThe1201Function() {
        String src = "#version 150\n#moj_import <fog.glsl>\nvoid main() {\n    vertexDistance = fog_distance(ModelViewMat, Position, FogShape);\n}\n";
        String out = Shaders.legacyFog(src);
        assertTrue(out.contains("vertexDistance = " + Shaders.LEGACY_FOG + "(ModelViewMat, Position, FogShape);"), out);
        assertTrue(out.indexOf("float " + Shaders.LEGACY_FOG + "(mat4") > out.indexOf("#moj_import <fog.glsl>"), out);
    }

    @Test
    void newFogCallsStay() {
        String src = "#moj_import <minecraft:fog.glsl>\nfloat d = fog_distance(pos, FogShape);\nfloat e = linear_fog(c, d, a, b, col);\n";
        assertEquals(src, Shaders.legacyFog(src));
    }

    @Test
    void nestedArgumentsCount() {
        String src = "#moj_import <fog.glsl>\nfloat d = fog_distance(M, vec3(a, b, c), FogShape);\n";
        assertTrue(Shaders.legacyFog(src).contains(Shaders.LEGACY_FOG + "(M, vec3(a, b, c), FogShape)"));
    }
}
