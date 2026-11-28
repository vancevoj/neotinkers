package neotinkers.legacy.forge.common.util;

/** Forge's {@code NonNullFunction}: a function between non null values. */
@FunctionalInterface
public interface NonNullFunction<T, R> {
    R apply(T t);
}
