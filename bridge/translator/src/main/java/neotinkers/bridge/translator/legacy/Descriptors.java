package neotinkers.bridge.translator.legacy;

import org.objectweb.asm.Type;

/** Small descriptor helpers for the legacy rewrite. */
final class Descriptors {
    private Descriptors() {
    }

    static int argCount(String methodDesc) {
        return Type.getArgumentTypes(methodDesc).length;
    }

    /** Descriptor of a static helper standing in for an instance method: the receiver becomes the first argument. */
    static String withReceiver(String owner, String methodDesc) {
        return "(L" + owner + ";" + methodDesc.substring(1);
    }

    /** Static helper descriptor for a field access. */
    static String fieldGetter(String owner, String fieldDesc, boolean isStatic) {
        return isStatic ? "()" + fieldDesc : "(L" + owner + ";)" + fieldDesc;
    }

    static String fieldSetter(String owner, String fieldDesc, boolean isStatic) {
        return isStatic ? "(" + fieldDesc + ")V" : "(L" + owner + ";" + fieldDesc + ")V";
    }

    /** Factory descriptor for a constructor: same arguments, returns the constructed type. */
    static String factory(String owner, String ctorDesc) {
        return ctorDesc.substring(0, ctorDesc.indexOf(')') + 1) + "L" + owner + ";";
    }
}
