package yesman.epicfight.api.event;
/** Compile stub of Epic Fight 21.17 (never packaged) */
public interface CancelableEvent {
    default boolean isCanceled() { return false; }
    default void cancel() {}
}
