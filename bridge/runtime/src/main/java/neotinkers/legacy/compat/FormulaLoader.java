package neotinkers.legacy.compat;

import java.util.Arrays;

/** Formula Loader (ooformula) changes between its 1.20.1 and 1.21.1 versions; reached reflectively (it is optional). */
public final class FormulaLoader {
    private FormulaLoader() {
    }

    /**
     * {@code IFormula.getUsedInputs()}, new in Formula Loader 3: which inputs the formula reads. A 1.20.1 formula does not
     * say, so every input counts as used.
     */
    public static boolean[] usedInputs(Object formula) {
        int size;
        try {
            size = (int) formula.getClass().getMethod("expectInputSize").invoke(formula);
        } catch (ReflectiveOperationException e) {
            size = 0;
        }
        boolean[] used = new boolean[Math.max(0, size)];
        Arrays.fill(used, true);
        return used;
    }
}
