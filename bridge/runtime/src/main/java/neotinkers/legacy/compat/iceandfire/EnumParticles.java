package neotinkers.legacy.compat.iceandfire;

/**
 * Ice and Fire's {@code com.github.alexthe666.iceandfire.enums.EnumParticles}, in the same order, each with the id of
 * Community Edition's matching particle. The dragon breath particles take options Community Edition builds from the
 * dragon, and Community Edition has no dread portal or siren appearance particle, so those spawn nothing; Ice and Fire
 * never drew snowflakes from here either.
 */
public enum EnumParticles {
    DragonFire(null),
    DragonIce(null),
    Dread_Torch("dread_torch"),
    Dread_Portal(null),
    Blood("blood"),
    If_Pixie("pixie_dust"),
    Siren_Appearance(null),
    Ghost_Appearance("ghost_appearance"),
    Siren_Music("siren_music"),
    Serpent_Bubble("serpent_bubble"),
    Snowflake(null),
    Hydra("hydra_breath");

    /** Community Edition's particle id path, or null for none */
    final String path;

    EnumParticles(String path) {
        this.path = path;
    }
}
