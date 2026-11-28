package neotinkers.legacy.forge.common.util;

import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Forge's {@code LazyOptional}: a capability value that is computed on first use and can be invalidated by its owner,
 * notifying listeners. Same contract as Forge: the supplier must not return null, an invalidated optional is empty.
 */
public final class LazyOptional<T> {
    private static final LazyOptional<Void> EMPTY = new LazyOptional<>(null);

    @Nullable
    private final NonNullSupplier<T> supplier;
    private final Object lock = new Object();
    @Nullable
    private volatile T resolved;
    private volatile boolean valid = true;
    private final Set<NonNullConsumer<LazyOptional<T>>> listeners = new HashSet<>();

    private LazyOptional(@Nullable NonNullSupplier<T> supplier) {
        this.supplier = supplier;
    }

    /** An optional that computes its value from the supplier; a null supplier gives the empty optional. */
    public static <T> LazyOptional<T> of(@Nullable NonNullSupplier<T> supplier) {
        return supplier == null ? empty() : new LazyOptional<>(supplier);
    }

    @SuppressWarnings("unchecked")
    public static <T> LazyOptional<T> empty() {
        return (LazyOptional<T>) EMPTY;
    }

    /** Runtime helper: an optional of an already computed value, empty for null. */
    public static <T> LazyOptional<T> ofNullable(@Nullable T value) {
        return value == null ? empty() : new LazyOptional<>(() -> value);
    }

    @SuppressWarnings("unchecked")
    public <X> LazyOptional<X> cast() {
        return (LazyOptional<X>) this;
    }

    @Nullable
    private T value() {
        if (!valid || supplier == null) {
            return null;
        }
        if (resolved == null) {
            synchronized (lock) {
                if (resolved == null) {
                    resolved = Objects.requireNonNull(supplier.get(), "LazyOptional supplier must not return null");
                }
            }
        }
        return resolved;
    }

    public boolean isPresent() {
        return supplier != null && valid;
    }

    public void ifPresent(NonNullConsumer<? super T> consumer) {
        T value = value();
        if (value != null) {
            consumer.accept(value);
        }
    }

    public <U> LazyOptional<U> lazyMap(NonNullFunction<? super T, ? extends U> mapper) {
        return isPresent() ? of(() -> mapper.apply(Objects.requireNonNull(value()))) : empty();
    }

    public <U> Optional<U> map(NonNullFunction<? super T, ? extends U> mapper) {
        T value = value();
        return value == null ? Optional.empty() : Optional.of(mapper.apply(value));
    }

    public Optional<T> filter(NonNullPredicate<? super T> predicate) {
        T value = value();
        return value != null && predicate.test(value) ? Optional.of(value) : Optional.empty();
    }

    public Optional<T> resolve() {
        return Optional.ofNullable(value());
    }

    public T orElse(T other) {
        T value = value();
        return value != null ? value : other;
    }

    public T orElseGet(NonNullSupplier<? extends T> other) {
        T value = value();
        return value != null ? value : other.get();
    }

    public <X extends Throwable> T orElseThrow(NonNullSupplier<? extends X> exceptionSupplier) throws X {
        T value = value();
        if (value == null) {
            throw exceptionSupplier.get();
        }
        return value;
    }

    public T orElseThrow() {
        T value = value();
        if (value == null) {
            throw new NoSuchElementException("No value present");
        }
        return value;
    }

    /** Called once when the optional is invalidated; called at once if it already is. */
    public void addListener(NonNullConsumer<LazyOptional<T>> listener) {
        if (isPresent()) {
            synchronized (lock) {
                listeners.add(listener);
            }
        } else {
            listener.accept(this);
        }
    }

    public void removeListener(NonNullConsumer<LazyOptional<T>> listener) {
        synchronized (lock) {
            listeners.remove(listener);
        }
    }

    public void invalidate() {
        if (this.valid && this != EMPTY) {
            Set<NonNullConsumer<LazyOptional<T>>> toNotify;
            synchronized (lock) {
                this.valid = false;
                toNotify = new HashSet<>(listeners);
                listeners.clear();
            }
            toNotify.forEach(l -> l.accept(this));
        }
    }
}
