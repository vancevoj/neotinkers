package neotinkers.legacy.forge.eventbus.api;

/**
 * Forge's {@code Event.Result}. NeoForge 21 dropped the generic event result in favour of event specific enums; see
 * {@link neotinkers.legacy.forge.eventbus.LegacyEvents} for how results are read from and written to events.
 */
public enum EventResult {
    DENY, DEFAULT, ALLOW
}
