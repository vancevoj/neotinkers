package neotinkers.legacy.forge.common.util;

import java.util.function.Supplier;

/**
 * Forge's {@code net.minecraftforge.common.util.Lazy}, an interface. NeoForge's {@code Lazy} is a final class, so the
 * interface calls of translated addons could not link against it.
 */
public interface Lazy<T> extends Supplier<T> {
    static <T> Lazy<T> of(Supplier<T> supplier) {
        return new Fast<>(supplier);
    }

    static <T> Lazy<T> concurrentOf(Supplier<T> supplier) {
        return new Concurrent<>(supplier);
    }

    /** Not thread safe, like Forge's. */
    final class Fast<T> implements Lazy<T> {
        private Supplier<T> supplier;
        private T instance;

        private Fast(Supplier<T> supplier) {
            this.supplier = supplier;
        }

        @Override
        public T get() {
            if (supplier != null) {
                instance = supplier.get();
                supplier = null;
            }
            return instance;
        }
    }

    /** Computes the value once even when called from several threads. */
    final class Concurrent<T> implements Lazy<T> {
        private volatile Supplier<T> supplier;
        private volatile T instance;

        private Concurrent(Supplier<T> supplier) {
            this.supplier = supplier;
        }

        @Override
        public T get() {
            if (supplier != null) {
                synchronized (this) {
                    Supplier<T> s = supplier;
                    if (s != null) {
                        instance = s.get();
                        supplier = null;
                    }
                }
            }
            return instance;
        }
    }
}
