package neotinkers.legacy.mc;

/**
 * The arguments of the 1.21.1 call a translated mixin redirects, kept while the addon's 1.20.1 handler runs: when the
 * handler makes the redirected call after all, the bridge makes the 1.21.1 call with them.
 */
public final class LegacyRedirects {
    private static final ThreadLocal<Object[]> ARGS = new ThreadLocal<>();

    private LegacyRedirects() {
    }

    /** Keeps the call's arguments; returns the ones kept before (a redirect inside a redirect), for {@link #restore} */
    public static Object swap(Object[] args) {
        Object[] prev = ARGS.get();
        ARGS.set(args);
        return prev;
    }

    public static void restore(Object prev) {
        ARGS.set((Object[]) prev);
    }

    public static Object arg(int index) {
        Object[] args = ARGS.get();
        if (args == null) {
            throw new IllegalStateException("a redirected call was made outside its redirect");
        }
        return args[index];
    }

    /**
     * The original operation a translated WrapOperation handler gets: it takes the old call's arguments and makes the
     * 1.21.1 call, with the arguments the handler passes where they map one to one ({@code map} lists, for each new
     * argument, the old argument's position or -1) and the wrapped call's own for the rest.
     */
    @SuppressWarnings("unchecked")
    public static Object operation(Object original, Object[] newArgs, String map) {
        com.llamalad7.mixinextras.injector.wrapoperation.Operation<Object> op = (com.llamalad7.mixinextras.injector.wrapoperation.Operation<Object>) original;
        int[] passed = map.isEmpty() ? new int[0] : java.util.Arrays.stream(map.split(",")).mapToInt(Integer::parseInt).toArray();
        return (com.llamalad7.mixinextras.injector.wrapoperation.Operation<Object>) oldArgs -> {
            Object[] args = new Object[passed.length];
            for (int j = 0; j < passed.length; j++) {
                args[j] = passed[j] >= 0 ? oldArgs[passed[j]] : newArgs[j];
            }
            return op.call(args);
        };
    }
}
