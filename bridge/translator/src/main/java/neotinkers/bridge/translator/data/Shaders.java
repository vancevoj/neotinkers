package neotinkers.bridge.translator.data;

import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * GLSL of 1.20.1 core shaders against 1.21.1's shader includes. 1.21.1's {@code fog.glsl} computes the fog distance from
 * a position already in view space, {@code fog_distance(pos, shape)}; 1.20.1's took the model view matrix first and
 * applied it. Calls with three arguments go to a copy of the 1.20.1 function, added after the fog include, so the
 * shader computes exactly what it did on 1.20.1.
 */
final class Shaders {
    static final String LEGACY_FOG = "neotinkers_fog_distance_1201";
    private static final Pattern FOG_INCLUDE = Pattern.compile("(?m)^\\s*#moj_import\\s*<(minecraft:)?fog\\.glsl>\\s*$");
    private static final String LEGACY_FOG_FUNCTION = "\n// Neo Tinkers' addon bridge: 1.20.1's fog_distance (the model view matrix is applied here)\n"
            + "float " + LEGACY_FOG + "(mat4 modelViewMat, vec3 pos, int shape) {\n"
            + "    if (shape == 0) {\n"
            + "        return length((modelViewMat * vec4(pos, 1.0)).xyz);\n"
            + "    } else {\n"
            + "        float distXZ = length((modelViewMat * vec4(pos.x, 0.0, pos.z, 1.0)).xyz);\n"
            + "        float distY = length((modelViewMat * vec4(0.0, pos.y, 0.0, 1.0)).xyz);\n"
            + "        return max(distXZ, distY);\n"
            + "    }\n"
            + "}\n";

    private Shaders() {
    }

    /** The shader adapted, or the same array when nothing needed to change. */
    static byte[] translate(byte[] bytes) {
        String src = new String(bytes, StandardCharsets.UTF_8);
        String out = legacyFog(src);
        return out.equals(src) ? bytes : out.getBytes(StandardCharsets.UTF_8);
    }

    static String legacyFog(String src) {
        Matcher include = FOG_INCLUDE.matcher(src);
        if (!include.find()) {
            return src;
        }
        StringBuilder b = new StringBuilder();
        int i = 0;
        boolean any = false;
        while (true) {
            int at = src.indexOf("fog_distance(", i);
            if (at < 0) {
                break;
            }
            boolean word = at == 0 || !(Character.isLetterOrDigit(src.charAt(at - 1)) || src.charAt(at - 1) == '_');
            int open = at + "fog_distance".length();
            int args = word ? topLevelArgs(src, open) : -1;
            b.append(src, i, at);
            if (args == 3) {
                b.append(LEGACY_FOG);
                any = true;
            } else {
                b.append("fog_distance");
            }
            i = open;
        }
        b.append(src.substring(i));
        if (!any) {
            return src;
        }
        String out = b.toString();
        Matcher m = FOG_INCLUDE.matcher(out);
        m.find();
        return out.substring(0, m.end()) + "\n" + LEGACY_FOG_FUNCTION + out.substring(m.end());
    }

    /** Number of arguments of the call whose opening parenthesis is at {@code open}, or -1 when it is not closed. */
    private static int topLevelArgs(String s, int open) {
        int depth = 0;
        int commas = 0;
        boolean empty = true;
        for (int k = open; k < s.length(); k++) {
            char c = s.charAt(k);
            if (c == '(') {
                depth++;
            } else if (c == ')') {
                depth--;
                if (depth == 0) {
                    return empty ? 0 : commas + 1;
                }
            } else if (c == ',' && depth == 1) {
                commas++;
            } else if (!Character.isWhitespace(c) && depth >= 1) {
                empty = false;
            }
        }
        return -1;
    }
}
