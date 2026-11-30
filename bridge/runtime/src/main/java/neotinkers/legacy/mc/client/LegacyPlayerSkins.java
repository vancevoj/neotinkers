package neotinkers.legacy.mc.client;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.SkinManager;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;

import java.util.UUID;

/** 1.20.1 player skin, debug screen and model registration calls that changed shape in 1.21.1 (client only). */
public final class LegacyPlayerSkins {
    private LegacyPlayerSkins() {
    }

    public static ResourceLocation getSkinTextureLocation(AbstractClientPlayer player) {
        return player.getSkin().texture();
    }

    public static String getModelName(AbstractClientPlayer player) {
        return player.getSkin().model().id();
    }

    /**
     * A legacy player that overrode getSkinTextureLocation and getModelName (a mannequin): its skin is those two, with no
     * cape or elytra of its own, as Forge drew it.
     */
    public static PlayerSkin skinOf(AbstractClientPlayer player) {
        ResourceLocation texture = DefaultPlayerSkin.getDefaultTexture();
        String model = "default";
        try {
            texture = (ResourceLocation) player.getClass().getMethod("getSkinTextureLocation").invoke(player);
        } catch (ReflectiveOperationException | RuntimeException e) {
            // keeps the default texture
        }
        try {
            model = (String) player.getClass().getMethod("getModelName").invoke(player);
        } catch (ReflectiveOperationException | RuntimeException e) {
            // keeps the default model
        }
        return new PlayerSkin(texture, null, null, null, PlayerSkin.Model.byName(model), false);
    }

    public static ResourceLocation getDefaultSkin() {
        return DefaultPlayerSkin.getDefaultTexture();
    }

    public static ResourceLocation getDefaultSkin(UUID uuid) {
        return DefaultPlayerSkin.get(uuid).texture();
    }

    public static ResourceLocation getInsecureSkinLocation(SkinManager manager, GameProfile profile) {
        return manager.getInsecureSkin(profile).texture();
    }

    public static boolean renderDebug(Options options) {
        return Minecraft.getInstance().getDebugOverlay().showDebugScreen();
    }

    /** Additional models are registered as standalone models in 1.21.1 */
    public static void registerAdditional(ModelEvent.RegisterAdditional event, ResourceLocation model) {
        event.register(ModelResourceLocation.standalone(model));
    }

    /** Player renderers by skin model name ("default" or "slim") */
    @SuppressWarnings("unchecked")
    public static <R extends LivingEntityRenderer<?, ?>> R getSkin(EntityRenderersEvent.AddLayers event, String model) {
        return (R) event.getSkin(PlayerSkin.Model.byName(model));
    }

    @SuppressWarnings("unchecked")
    public static <R extends LivingEntityRenderer<?, ?>> R getRenderer(EntityRenderersEvent.AddLayers event, EntityType<?> type) {
        return (R) event.getRenderer(type);
    }

    /** Forge's getPlayerSkin(name), returning the renderer as an EntityRenderer */
    public static net.minecraft.client.renderer.entity.EntityRenderer<?> getPlayerSkin(EntityRenderersEvent.AddLayers event, String model) {
        return event.getSkin(PlayerSkin.Model.byName(model));
    }

    /** The player's own skin, as 1.20.1 AbstractClientPlayer read it (its player info, else the default for its id) */
    private static PlayerSkin ownSkin(AbstractClientPlayer player) {
        net.minecraft.client.multiplayer.ClientPacketListener connection = Minecraft.getInstance().getConnection();
        net.minecraft.client.multiplayer.PlayerInfo info = connection == null ? null : connection.getPlayerInfo(player.getUUID());
        return info == null ? DefaultPlayerSkin.get(player.getUUID()) : info.getSkin();
    }

    /** super.getSkinTextureLocation() from a legacy override: the player's own skin, never the override */
    public static ResourceLocation ownSkinTextureLocation(AbstractClientPlayer player) {
        return ownSkin(player).texture();
    }

    /** super.getModelName() from a legacy override */
    public static String ownModelName(AbstractClientPlayer player) {
        return ownSkin(player).model().id();
    }

    /** The frame's partial tick, for 1.20.1 renderNameTag calls that had none */
    public static float partialTick() {
        return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
    }

    /** 1.20.1 beacon beams took the color as float red, green, blue */
    public static void renderBeaconBeam(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers, ResourceLocation texture,
                                        float partialTick, float textureScale, long gameTime, int yOffset, int height, float[] color, float beamRadius, float glowRadius) {
        int argb = net.minecraft.util.FastColor.ARGB32.colorFromFloat(1.0F, color[0], color[1], color[2]);
        net.minecraft.client.renderer.blockentity.BeaconRenderer.renderBeaconBeam(pose, buffers, texture, partialTick, textureScale, gameTime, yOffset, height, argb, beamRadius, glowRadius);
    }

    /** Forge listed the player renderer skins by model name ("default", "slim") */
    public static java.util.Set<String> getSkins(EntityRenderersEvent.AddLayers event) {
        java.util.Set<String> out = new java.util.LinkedHashSet<>();
        for (PlayerSkin.Model model : event.getSkins()) {
            out.add(model.id());
        }
        return out;
    }

    /**
     * The baked models by location, for 1.20.1 code: model locations were resource locations there, so additional
     * models (registered by plain id, standalone in 1.21.1) were looked up and stored by plain id. A plain id key reads
     * and writes the standalone model; model locations work as they are.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static java.util.Map legacyModels(java.util.Map models) {
        return new java.util.AbstractMap() {
            private Object key(Object k) {
                return k instanceof ResourceLocation rl ? ModelResourceLocation.standalone(rl) : k;
            }

            @Override
            public Object get(Object k) {
                return models.get(key(k));
            }

            @Override
            public boolean containsKey(Object k) {
                return models.containsKey(key(k));
            }

            @Override
            public Object put(Object k, Object v) {
                return models.put(key(k), v);
            }

            @Override
            public Object remove(Object k) {
                return models.remove(key(k));
            }

            @Override
            public java.util.Set entrySet() {
                return models.entrySet();
            }

            @Override
            public int size() {
                return models.size();
            }
        };
    }

    public static java.util.Map<?, ?> legacyModels(ModelEvent.ModifyBakingResult event) {
        return legacyModels(event.getModels());
    }

    public static java.util.Map<?, ?> legacyModels(ModelEvent.BakingCompleted event) {
        return legacyModels(event.getModels());
    }
}
