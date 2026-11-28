package neotinkers.legacy.forge.network;

import net.neoforged.fml.LogicalSide;

/** Forge's {@code NetworkDirection}: which way a message travels. Only the play directions are used by the runtime. */
public enum NetworkDirection {
    PLAY_TO_SERVER(LogicalSide.CLIENT, LogicalSide.SERVER),
    PLAY_TO_CLIENT(LogicalSide.SERVER, LogicalSide.CLIENT),
    LOGIN_TO_SERVER(LogicalSide.CLIENT, LogicalSide.SERVER),
    LOGIN_TO_CLIENT(LogicalSide.SERVER, LogicalSide.CLIENT);

    private final LogicalSide origin;
    private final LogicalSide reception;

    NetworkDirection(LogicalSide origin, LogicalSide reception) {
        this.origin = origin;
        this.reception = reception;
    }

    public LogicalSide getOriginationSide() {
        return origin;
    }

    public LogicalSide getReceptionSide() {
        return reception;
    }

    public NetworkDirection reply() {
        return switch (this) {
            case PLAY_TO_SERVER -> PLAY_TO_CLIENT;
            case PLAY_TO_CLIENT -> PLAY_TO_SERVER;
            case LOGIN_TO_SERVER -> LOGIN_TO_CLIENT;
            case LOGIN_TO_CLIENT -> LOGIN_TO_SERVER;
        };
    }
}
