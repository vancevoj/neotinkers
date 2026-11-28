package neotinkers.legacy.forge.common.util;

/** Forge's {@code NonNullPredicate}: a predicate on non null values. */
@FunctionalInterface
public interface NonNullPredicate<T> {
    boolean test(T t);
}
