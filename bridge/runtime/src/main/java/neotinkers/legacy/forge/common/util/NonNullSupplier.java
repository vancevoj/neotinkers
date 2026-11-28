package neotinkers.legacy.forge.common.util;

/** Forge's {@code NonNullSupplier}: a supplier that never returns null. */
@FunctionalInterface
public interface NonNullSupplier<T> {
    T get();
}
