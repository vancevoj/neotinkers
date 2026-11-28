package neotinkers.legacy.forge.event.entity;

/**
 * Forge's {@code ProjectileImpactEvent.ImpactResult}: how an arrow continues after an impact. NeoForge's impact event
 * is only cancellable, so the runtime answers {@link #DEFAULT} or, for a cancelled impact, null (see
 * {@code LegacyEventHooks#onProjectileImpactResultNullable}).
 */
public enum ImpactResult {
    DEFAULT, SKIP_ENTITY, STOP_AT_CURRENT, STOP_AT_CURRENT_NO_DAMAGE
}
