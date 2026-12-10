package yesman.epicfight.api.event.subscription;
/** Compile stub of Epic Fight 21.17 (never packaged) */
public interface DefaultEventSubscription<T extends yesman.epicfight.api.event.Event> {
    void fire(T event);
}
