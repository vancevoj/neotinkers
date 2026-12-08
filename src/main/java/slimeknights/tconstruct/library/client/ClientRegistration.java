package slimeknights.tconstruct.library.client;

import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleResources;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.Objects;

/**
 * Since 26.4 NeoForge replaced the client registration events (menu screens, entity renderers, particle providers, model loaders,
 * item model types, tint sources, sprite sources, item model properties...) with client registries. Client registries fire
 * {@link RegisterEvent} after all common registries, so common objects such as menu and entity types are available.
 * <p>
 * These adapters keep the method names of the old events, so a handler only changes its parameter. Each call only registers
 * when the event is for the matching registry, so one {@link RegisterEvent} listener can use any of them.
 */
public final class ClientRegistration {
  private ClientRegistration() {}

  /** Registers entries by ID in one client registry, replaces the events that took an ID and a codec or loader */
  public record ById<T>(RegisterEvent event, ResourceKey<? extends Registry<T>> key) {
    /** Registers the given value under the ID */
    public void register(Identifier id, T value) {
      event.register(key, id, () -> value);
    }

    /** Same as {@link #register(Identifier, Object)}, named like the old block state model event */
    public void registerModel(Identifier id, T value) {
      register(id, value);
    }
  }

  /** Creates an adapter registering by ID in the given client registry */
  public static <T> ById<T> byId(RegisterEvent event, ResourceKey<? extends Registry<T>> key) {
    return new ById<>(event, key);
  }

  /** Replaces {@code RegisterMenuScreensEvent} */
  public record Screens(RegisterEvent event) {
    /** Registers the screen for the menu type, under the ID of the menu type */
    public <M extends AbstractContainerMenu, U extends Screen & MenuAccess<M>> void register(MenuType<? extends M> type, MenuScreens.ScreenConstructor<M,U> constructor) {
      event.register(ClientRegistries.MENU_SCREEN, Objects.requireNonNull(BuiltInRegistries.MENU.getKey(type)), () -> constructor);
    }
  }

  /** Replaces {@code EntityRenderersEvent.RegisterRenderers} */
  public record Renderers(RegisterEvent event) {
    /** Registers the renderer for the entity type, under the ID of the entity type */
    public <E extends Entity> void registerEntityRenderer(EntityType<? extends E> type, EntityRendererProvider<E> provider) {
      event.register(ClientRegistries.ENTITY_RENDERER, BuiltInRegistries.ENTITY_TYPE.getKey(type), () -> provider);
    }

    /** Registers the renderer for the block entity type, under the ID of the block entity type */
    public <B extends BlockEntity, S extends BlockEntityRenderState> void registerBlockEntityRenderer(BlockEntityType<? extends B> type, BlockEntityRendererProvider<B,S> provider) {
      event.register(ClientRegistries.BLOCK_ENTITY_RENDERER, Objects.requireNonNull(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type)), () -> provider);
    }
  }

  /** Replaces {@code RegisterParticleProvidersEvent} */
  public record Particles(RegisterEvent event) {
    /** Registers a particle provider using a sprite set from the particle JSON */
    public <T extends ParticleOptions> void registerSpriteSet(ParticleType<T> type, ParticleResources.SpriteParticleRegistration<T> registration) {
      event.register(ClientRegistries.PARTICLE_PROVIDER, Objects.requireNonNull(BuiltInRegistries.PARTICLE_TYPE.getKey(type)), () -> ParticleResources.instantiateSpriteParticleRegistration(type, registration));
    }

    /** Registers a particle provider without sprites */
    public <T extends ParticleOptions> void registerSpecial(ParticleType<T> type, ParticleProvider<T> provider) {
      event.register(ClientRegistries.PARTICLE_PROVIDER, Objects.requireNonNull(BuiltInRegistries.PARTICLE_TYPE.getKey(type)), () -> provider);
    }
  }
}
