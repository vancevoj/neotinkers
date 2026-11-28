package neotinkers.legacy.forge.common.util;

/** Forge's {@code NonNullConsumer}: a consumer of non null values. */
@FunctionalInterface
public interface NonNullConsumer<T> {
    void accept(T t);
}
