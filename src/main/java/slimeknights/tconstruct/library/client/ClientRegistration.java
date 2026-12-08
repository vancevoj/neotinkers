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

import javax.annotation.Nullable;
import java.util.Objects;

/**
 * Since 26.4 NeoForge replaced the client registration events (menu screens, entity renderers, particle providers, model loaders,
 * item model types, tint sources, sprite sources, item model properties...) with client registries. Client registries fire
 * {@link RegisterEvent} after all common registries, so common objects such as menu and entity types are available.
 * <p>
 * These adapters keep the method names of the old events, so a handler only changes its parameter. {@link RegisterEvent}
 * fires once per registry, including the common registries before their objects exist, so the factories return null unless
 * the event is for a matching registry, and handlers return early on null.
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

  /** Creates an adapter registering by ID in the given client registry, or null if the event is for another registry */
  @Nullable
  public static <T> ById<T> byId(RegisterEvent event, ResourceKey<? extends Registry<T>> key) {
    return event.getRegistryKey().equals(key) ? new ById<>(event, key) : null;
  }

  /** Creates an adapter for menu screens, or null if the event is for another registry */
  @Nullable
  public static Screens screens(RegisterEvent event) {
    return event.getRegistryKey().equals(ClientRegistries.MENU_SCREEN) ? new Screens(event) : null;
  }

  /** Creates an adapter for entity and block entity renderers, or null if the event is for another registry */
  @Nullable
  public static Renderers renderers(RegisterEvent event) {
    ResourceKey<? extends Registry<?>> key = event.getRegistryKey();
    return key.equals(ClientRegistries.ENTITY_RENDERER) || key.equals(ClientRegistries.BLOCK_ENTITY_RENDERER) ? new Renderers(event) : null;
  }

  /** Creates an adapter for particle providers, or null if the event is for another registry */
  @Nullable
  public static Particles particles(RegisterEvent event) {
    return event.getRegistryKey().equals(ClientRegistries.PARTICLE_PROVIDER) ? new Particles(event) : null;
  }

  /** Replaces {@code RegisterMenuScreensEvent} */
  public record Screens(RegisterEvent event) {
    /** Registers the screen for the menu type, under the ID of the menu type */
    public <M extends AbstractContainerMenu, U extends Screen & MenuAccess<M>> void register(MenuType<? extends M> type, MenuScreens.ScreenConstructor<M,U> constructor) {
      // registries need a distinct value per entry, while one constructor is often shared by several menus
      MenuScreens.ScreenConstructor<M,U> unique = constructor::create;
      event.register(ClientRegistries.MENU_SCREEN, Objects.requireNonNull(BuiltInRegistries.MENU.getKey(type)), () -> unique);
    }
  }

  /** Replaces {@code EntityRenderersEvent.RegisterRenderers} */
  public record Renderers(RegisterEvent event) {
    /** Registers the renderer for the entity type, under the ID of the entity type */
    public <E extends Entity> void registerEntityRenderer(EntityType<? extends E> type, EntityRendererProvider<E> provider) {
      // registries need a distinct value per entry, while one provider is often shared by several entity types
      EntityRendererProvider<E> unique = provider::create;
      event.register(ClientRegistries.ENTITY_RENDERER, BuiltInRegistries.ENTITY_TYPE.getKey(type), () -> unique);
    }

    /** Registers the renderer for the block entity type, under the ID of the block entity type */
    public <B extends BlockEntity, S extends BlockEntityRenderState> void registerBlockEntityRenderer(BlockEntityType<? extends B> type, BlockEntityRendererProvider<B,S> provider) {
      // registries need a distinct value per entry, while one provider is often shared by several block entity types
      BlockEntityRendererProvider<B,S> unique = provider::create;
      event.register(ClientRegistries.BLOCK_ENTITY_RENDERER, Objects.requireNonNull(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type)), () -> unique);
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
      // registries need a distinct value per entry, while one provider is often shared by several particle types
      ParticleProvider<T> unique = provider::createParticle;
      event.register(ClientRegistries.PARTICLE_PROVIDER, Objects.requireNonNull(BuiltInRegistries.PARTICLE_TYPE.getKey(type)), () -> unique);
    }
  }
}
