// Compile only stub of the L2 Core 3 (1.21.1, xkmc, LGPL) Registrate wrapper; never packaged.
package dev.xkmc.l2core.init.reg.registrate;

public class L2Registrate {
    public record RegistryInstance<E>(net.minecraft.core.Registry<E> reg, net.minecraft.resources.ResourceKey<net.minecraft.core.Registry<E>> key)
            implements java.util.function.Supplier<net.minecraft.core.Registry<E>> {
        @Override
        public net.minecraft.core.Registry<E> get() {
            return reg;
        }
    }
}
