package neotinkers.legacy.forge.common.capabilities;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;

/**
 * Forge's {@code CapabilityToken}: an anonymous subclass names the capability type through its type argument
 * ({@code new CapabilityToken<IMyData>(){}}). Forge filled in {@link #getType()} with a transformer; here it is read
 * from the generic superclass, falling back to the token class name if that signature cannot be read.
 */
public abstract class CapabilityToken<T> {
    protected final String getType() {
        try {
            Type superType = getClass().getGenericSuperclass();
            if (superType instanceof ParameterizedType p) {
                Type arg = p.getActualTypeArguments()[0];
                if (arg instanceof Class<?> c) {
                    return c.getName();
                }
                if (arg instanceof ParameterizedType pa && pa.getRawType() instanceof Class<?> raw) {
                    return raw.getName();
                }
            }
        } catch (RuntimeException | LinkageError ignored) {
            // unreadable generic signature: the token class identifies the capability
        }
        return getClass().getName();
    }

    @Override
    public String toString() {
        return "CapabilityToken[" + getType() + "]";
    }
}
