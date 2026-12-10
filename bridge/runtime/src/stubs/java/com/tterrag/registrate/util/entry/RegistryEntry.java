// Compile only stub of the Registrate (MC 1.21, tterrag, MPL) registry entry; never packaged, the real one ships in L2 Library.
package com.tterrag.registrate.util.entry;

public class RegistryEntry<R, T extends R> implements java.util.function.Supplier<T> {
    @Override
    public T get() {
        throw new AbstractMethodError();
    }
}
