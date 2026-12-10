package yesman.epicfight.api.event;
/** Compile stub of Epic Fight 21.17 (never packaged) */
public class EntityEventListener {
    public <T extends LivingEntityPatchEvent> void registerEvent(EventHook<T> hook, yesman.epicfight.api.event.subscription.DefaultEventSubscription<T> subscription, IdentifierProvider owner, int priority) {}
    public void removeListenersBelongTo(IdentifierProvider owner) {}
}
