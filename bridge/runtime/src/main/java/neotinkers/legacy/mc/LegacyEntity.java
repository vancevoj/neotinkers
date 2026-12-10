package neotinkers.legacy.mc;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.IdMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.EffectCures;

import java.io.File;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Entity calls that changed in 1.21.1. */
public final class LegacyEntity {
    private static final ThreadLocal<SynchedEntityData.Builder> DATA_BUILDER = new ThreadLocal<>();
    /** Knockback is enchantment driven in 1.21.1; legacy code that sets it keeps reading back its own value. */
    private static final Map<AbstractArrow, Integer> KNOCKBACK = new WeakHashMap<>();
    /** Forge's per arrow ignoredEntities set, kept apart from the vanilla piercing set. */
    private static final Map<AbstractArrow, IntOpenHashSet> IGNORED = new WeakHashMap<>();
    private static final java.lang.invoke.MethodHandle SET_PICKUP;

    static {
        java.lang.invoke.MethodHandle h;
        try {
            h = java.lang.invoke.MethodHandles.privateLookupIn(AbstractArrow.class, java.lang.invoke.MethodHandles.lookup())
                    .findVirtual(AbstractArrow.class, "setPickupItemStack", java.lang.invoke.MethodType.methodType(void.class, ItemStack.class));
        } catch (ReflectiveOperationException e) {
            h = null;
        }
        SET_PICKUP = h;
    }

    private LegacyEntity() {
    }

    public static void setSecondsOnFire(Entity entity, int seconds) {
        entity.igniteForSeconds(seconds);
    }

    /**
     * 1.21.1 hands {@code defineSynchedData} a builder; the bridge stashes it here before calling the legacy
     * no-argument method, whose {@code entityData.define(...)} calls then land in {@link #define}.
     */
    public static void pushDataBuilder(SynchedEntityData.Builder builder) {
        DATA_BUILDER.set(builder);
    }

    public static SynchedEntityData.Builder dataBuilder() {
        return DATA_BUILDER.get();
    }

    /** {@code entityData.define(key, value)}: the entity data does not exist yet in 1.21.1 (its field is still null). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void define(SynchedEntityData data, EntityDataAccessor key, Object value) {
        SynchedEntityData.Builder builder = DATA_BUILDER.get();
        if (builder == null) {
            throw new IllegalStateException("legacy entity data defined outside defineSynchedData: " + key);
        }
        builder.define(key, value);
    }

    public static void startAutoSpinAttack(Player player, int ticks) {
        player.startAutoSpinAttack(ticks, 8.0F, ItemStack.EMPTY);
    }

    /** Whether an arrow came from a crossbow is derived from its weapon in 1.21.1. */
    public static void setShotFromCrossbow(AbstractArrow arrow, boolean fromCrossbow) {
    }

    public static void setKnockback(AbstractArrow arrow, int knockback) {
        synchronized (KNOCKBACK) {
            KNOCKBACK.put(arrow, knockback);
        }
    }

    public static int getKnockback(AbstractArrow arrow) {
        synchronized (KNOCKBACK) {
            return KNOCKBACK.getOrDefault(arrow, 0);
        }
    }

    public static void gameEvent(Entity entity, GameEvent event, Entity source) {
        entity.gameEvent(BuiltInRegistries.GAME_EVENT.wrapAsHolder(event), source);
    }

    public static void gameEvent(Entity entity, GameEvent event) {
        entity.gameEvent(BuiltInRegistries.GAME_EVENT.wrapAsHolder(event));
    }

    /** The break animation and sound; 1.21.1 takes the broken item, which legacy callers have already used up. */
    public static void broadcastBreakEvent(LivingEntity entity, EquipmentSlot slot) {
        entity.onEquippedItemBroken(entity.getItemBySlot(slot).getItem(), slot);
    }

    public static void broadcastBreakEvent(LivingEntity entity, InteractionHand hand) {
        broadcastBreakEvent(entity, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
    }

    public static int getExperienceReward(LivingEntity entity) {
        return entity.level() instanceof ServerLevel level ? entity.getExperienceReward(level, null) : 0;
    }

    private static java.lang.reflect.Method pierceSetter;

    /** {@code arrow.setPierceLevel(level)}: private in 1.21.1 (piercing comes from enchantment effects). */
    public static void setPierceLevel(AbstractArrow arrow, byte level) {
        try {
            if (pierceSetter == null) {
                java.lang.reflect.Method m = AbstractArrow.class.getDeclaredMethod("setPierceLevel", byte.class);
                m.setAccessible(true);
                pierceSetter = m;
            }
            pierceSetter.invoke(arrow, level);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot set the pierce level of " + arrow, e);
        }
    }

    /** {@code entity.handleInsidePortal(pos)}: 1.21.1 portals tell the entity which portal it is in. */
    public static void handleInsidePortal(Entity entity, net.minecraft.core.BlockPos pos) {
        entity.setAsInsidePortal((net.minecraft.world.level.block.Portal) net.minecraft.world.level.block.Blocks.NETHER_PORTAL, pos);
    }

    /** {@code TheEndGatewayBlockEntity.canEntityTeleport(entity)} as in 1.20.1. */
    public static boolean canEntityTeleport(Entity entity) {
        return net.minecraft.world.entity.EntitySelector.NO_SPECTATORS.test(entity) && !entity.getRootVehicle().isOnPortalCooldown();
    }

    /** {@code TheEndGatewayBlockEntity.teleportEntity(...)}: the gateway now teleports through the portal logic. */
    public static void teleportEntity(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
                                      net.minecraft.world.level.block.state.BlockState state, Entity entity,
                                      net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity gateway) {
        if (!level.isClientSide) {
            entity.setAsInsidePortal((net.minecraft.world.level.block.Portal) net.minecraft.world.level.block.Blocks.END_GATEWAY, pos);
        }
    }

    public static boolean canChangeDimensions(Entity entity) {
        return entity.canChangeDimensions(entity.level(), entity.level());
    }

    public static IntOpenHashSet ignoredEntities(AbstractArrow arrow) {
        synchronized (IGNORED) {
            return IGNORED.computeIfAbsent(arrow, a -> new IntOpenHashSet());
        }
    }

    public static void setIgnoredEntities(AbstractArrow arrow, IntOpenHashSet set) {
        synchronized (IGNORED) {
            if (set == null) {
                IGNORED.remove(arrow);
            } else {
                IGNORED.put(arrow, set);
            }
        }
    }

    public static ItemStack tridentItem(ThrownTrident trident) {
        return trident.getPickupItemStackOrigin();
    }

    public static void setTridentItem(ThrownTrident trident, ItemStack stack) {
        if (SET_PICKUP == null) {
            return;
        }
        try {
            SET_PICKUP.invoke((AbstractArrow) trident, stack);
        } catch (Throwable t) {
            throw new IllegalStateException("could not set the trident item", t);
        }
    }

    /** 1.20.1 isIndirect: the attacker is not the entity that hit (a projectile hit) */
    public static boolean isIndirect(DamageSource source) {
        return !source.isDirect();
    }

    public static MobType getMobType(LivingEntity entity) {
        return MobType.of(entity);
    }

    /** 1.20.1 armor formula, without the 1.21.1 enchantment hooks that need the entity */
    public static float getDamageAfterAbsorb(float damage, float armor, float toughness) {
        float f = 2.0F + toughness / 4.0F;
        float f1 = Mth.clamp(armor - damage / f, armor * 0.2F, 20.0F);
        return damage * (1.0F - f1 / 25.0F);
    }

    public static boolean isCurativeItem(MobEffectInstance instance, ItemStack stack) {
        if (stack.is(Items.MILK_BUCKET)) {
            return instance.getCures().contains(EffectCures.MILK);
        }
        if (stack.is(Items.HONEY_BOTTLE)) {
            return instance.getCures().contains(EffectCures.HONEY);
        }
        return false;
    }

    public static boolean hasFrostWalker(LivingEntity entity) {
        return EnchantmentHelper.getEnchantmentLevel(
                entity.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.FROST_WALKER), entity) > 0;
    }

    public static boolean isCorrectToolForDrops(BlockState state, Player player) {
        return !state.requiresCorrectToolForDrops() || player.getMainHandItem().isCorrectToolForDrops(state);
    }

    /** 1.20.1 returned the experience to drop, or -1 when the break was cancelled */
    public static int onBlockBreakEvent(Level level, GameType gameType, ServerPlayer player, BlockPos pos) {
        return CommonHooks.fireBlockBreak(level, gameType, player, pos, level.getBlockState(pos)).isCanceled() ? -1 : 0;
    }

    public static boolean isValidResourceLocation(String id) {
        return ResourceLocation.tryParse(id) != null;
    }

    /* arrows: 1.21.1 constructors take the pickup and weapon stacks, the default pickup item is abstract */

    /** The pickup stack for 1.20.1 arrow constructors: pickups go through the arrow's own getPickupItem(), as on 1.20.1 */
    public static ItemStack noPickup() {
        return ItemStack.EMPTY;
    }

    /** No weapon is known for 1.20.1 arrow constructors */
    public static ItemStack noWeapon() {
        return null;
    }

    private static java.lang.reflect.Method pickupItem;

    /** getDefaultPickupItem for 1.20.1 arrows: their getPickupItem(), or nothing while they are still being built */
    public static ItemStack defaultPickup(AbstractArrow arrow) {
        try {
            if (pickupItem == null) {
                java.lang.reflect.Method m = AbstractArrow.class.getDeclaredMethod("getPickupItem");
                m.setAccessible(true);
                pickupItem = m;
            }
            Object stack = pickupItem.invoke(arrow);
            return stack instanceof ItemStack s ? s : ItemStack.EMPTY;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return ItemStack.EMPTY;
        }
    }

    /** 1.20.1 ArrowItem.isInfinite: infinity on the bow and a plain arrow */
    public static boolean isInfinite(ArrowItem arrow, ItemStack ammo, ItemStack bow, Player player) {
        return arrow.getClass() == ArrowItem.class && LegacyEnchantments.getItemEnchantmentLevel(
                LegacyEnchantments.resolve(Enchantments.INFINITY), bow) > 0;
    }

    /** NeoForge entities spawn through their own packet; the client factory is not needed */
    public static <T extends Entity> EntityType.Builder<T> setCustomClientFactory(EntityType.Builder<T> builder, java.util.function.BiFunction<?, ?, ?> factory) {
        return builder;
    }

    public static boolean hasAttribute(AttributeMap map, Attribute attribute) {
        return map.hasAttribute(LegacyAttributes.holder(attribute));
    }

    public static int getKnockbackBonus(LivingEntity entity) {
        return LegacyEnchantments.getEnchantmentLevel(LegacyEnchantments.resolve(Enchantments.KNOCKBACK), entity);
    }

    public static float getSneakingSpeedBonus(LivingEntity entity) {
        return LegacyEnchantments.getEnchantmentLevel(LegacyEnchantments.resolve(Enchantments.SWIFT_SNEAK), entity) * 0.15F;
    }

    public static File getServerDirectory(MinecraftServer server) {
        return server.getServerDirectory().toFile();
    }

    public static void setCurativeItems(MobEffectInstance instance, List<ItemStack> items) {
        instance.getCures().clear();
        for (ItemStack stack : items) {
            if (stack.is(Items.MILK_BUCKET)) {
                instance.getCures().add(EffectCures.MILK);
            } else if (stack.is(Items.HONEY_BOTTLE)) {
                instance.getCures().add(EffectCures.HONEY);
            }
        }
    }

    public static Object readById(FriendlyByteBuf buf, IdMap<?> map) {
        int id = buf.readVarInt();
        return id == -1 ? null : map.byId(id);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void writeId(FriendlyByteBuf buf, IdMap map, Object value) {
        buf.writeVarInt(value == null ? -1 : map.getId(value));
    }

    /** 1.21.1 takes the recipe holder; found by the recipe's id */
    public static void triggerRecipeCrafted(Player player, Recipe<?> recipe, List<ItemStack> items) {
        ResourceLocation id = LegacyRecipes.getId(recipe);
        if (id != null) {
            player.level().getRecipeManager().byKey(id).ifPresent(holder -> player.triggerRecipeCrafted(holder, items));
        }
    }

    public static boolean hasAttribute(net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent event, EntityType<? extends LivingEntity> type, Attribute attribute) {
        return event.has(type, LegacyAttributes.holder(attribute));
    }

    /** Forge's {@code ForgeHooks.onLivingHurt}: posts LivingHurtEvent, the amount (zero when cancelled) */
    public static float onLivingHurt(LivingEntity entity, DamageSource source, float amount) {
        neotinkers.legacy.forge.event.entity.living.LivingHurtEvent event =
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new neotinkers.legacy.forge.event.entity.living.LivingHurtEvent(entity, source, amount));
        return event.isCanceled() ? 0 : event.getAmount();
    }

    public static int getBurnTime(ItemStack stack, net.minecraft.world.item.crafting.RecipeType<?> type) {
        return stack.getBurnTime(type);
    }

    /** Forge's {@code ForgeHooks.dropXpForBlock} */
    public static void dropXpForBlock(BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos, ItemStack tool) {
        int xp = state.getExpDrop(level, pos, level.getBlockEntity(pos), null, tool);
        if (xp > 0) {
            state.getBlock().popExperience(level, pos, xp);
        }
    }

    /** Forge's {@code ForgeHooks.getCriticalHit}: the event when the hit is critical, else null */
    public static net.neoforged.neoforge.event.entity.player.CriticalHitEvent getCriticalHit(Player player, Entity target, boolean vanillaCritical, float damageModifier) {
        net.neoforged.neoforge.event.entity.player.CriticalHitEvent event = CommonHooks.fireCriticalHit(player, target, vanillaCritical, damageModifier);
        return event.isCriticalHit() ? event : null;
    }

    private static java.lang.reflect.Field explosionSource;

    public static DamageSource getDamageSource(net.minecraft.world.level.Explosion explosion) {
        try {
            if (explosionSource == null) {
                java.lang.reflect.Field f = net.minecraft.world.level.Explosion.class.getDeclaredField("damageSource");
                f.setAccessible(true);
                explosionSource = f;
            }
            return (DamageSource) explosionSource.get(explosion);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** 1.20.1 {@code Inventory.hurtArmor}: damage the armor in the given slots (a quarter of the damage, at least 1) */
    public static void hurtArmor(net.minecraft.world.entity.player.Inventory inventory, DamageSource source, float damage, int[] slots) {
        if (damage <= 0.0F) {
            return;
        }
        int amount = (int) Math.max(1.0F, damage / 4.0F);
        for (int i : slots) {
            ItemStack stack = inventory.armor.get(i);
            if ((!source.is(net.minecraft.tags.DamageTypeTags.IS_FIRE) || !stack.has(net.minecraft.core.component.DataComponents.FIRE_RESISTANT))
                    && stack.getItem() instanceof net.minecraft.world.item.ArmorItem) {
                net.minecraft.world.entity.EquipmentSlot slot = switch (i) {
                    case 0 -> net.minecraft.world.entity.EquipmentSlot.FEET;
                    case 1 -> net.minecraft.world.entity.EquipmentSlot.LEGS;
                    case 2 -> net.minecraft.world.entity.EquipmentSlot.CHEST;
                    default -> net.minecraft.world.entity.EquipmentSlot.HEAD;
                };
                stack.hurtAndBreak(amount, inventory.player, slot);
            }
        }
    }

    /** 1.20.1 {@code GameEvent.is(tag)}: game events are registry holders now */
    public static boolean gameEventIs(GameEvent event, net.minecraft.tags.TagKey<GameEvent> tag) {
        return BuiltInRegistries.GAME_EVENT.wrapAsHolder(event).is(tag);
    }

    /** The game event of a holder, for 1.20.1 listeners that took the event itself */
    public static GameEvent gameEventValue(net.minecraft.core.Holder<GameEvent> holder) {
        return holder.value();
    }

    public static net.minecraft.core.Holder<GameEvent> gameEventHolder(GameEvent event) {
        return BuiltInRegistries.GAME_EVENT.wrapAsHolder(event);
    }

    /** Forge's {@code Entity.serializeNBT()}: the entity's save data with its type id */
    public static net.minecraft.nbt.CompoundTag serializeNBT(Entity entity) {
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        String id = entity.getEncodeId();
        if (id != null) {
            tag.putString("id", id);
        }
        return entity.saveWithoutId(tag);
    }

    /** Forge's {@code Entity.deserializeNBT(tag)} */
    public static void deserializeNBT(Entity entity, net.minecraft.nbt.CompoundTag tag) {
        entity.load(tag);
    }

    /**
     * 1.20.1 {@code Player.disableShield(becauseOfAxe)}: a chance of 25% plus 5% per efficiency level, plus 75% for axes;
     * 1.21.1 always disables it.
     */
    public static void disableShield(Player player, boolean becauseOfAxe) {
        int efficiency = net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantmentLevel(
                player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.EFFICIENCY), player);
        float chance = 0.25F + efficiency * 0.05F;
        if (becauseOfAxe) {
            chance += 0.75F;
        }
        if (player.getRandom().nextFloat() < chance) {
            player.disableShield();
        }
    }

    /** {@code Mob.finalizeSpawn(level, difficulty, reason, data, tag)}: the entity tag argument is gone. */
    public static net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.entity.Mob mob, net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty, net.minecraft.world.entity.MobSpawnType reason,
            net.minecraft.world.entity.SpawnGroupData data, net.minecraft.nbt.CompoundTag tag) {
        return mob.finalizeSpawn(level, difficulty, reason, data);
    }

    /** {@code ItemEntity.setThrower(uuid)}: 1.21.1 takes the entity; the uuid is set as 1.20.1 did. */
    public static void setThrower(net.minecraft.world.entity.item.ItemEntity item, java.util.UUID thrower) {
        try {
            java.lang.reflect.Field f = net.minecraft.world.entity.item.ItemEntity.class.getDeclaredField("thrower");
            f.setAccessible(true);
            f.set(item, thrower);
            java.lang.reflect.Field c = net.minecraft.world.entity.item.ItemEntity.class.getDeclaredField("cachedThrower");
            c.setAccessible(true);
            c.set(item, null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot set the thrower of " + item, e);
        }
    }

    /** Forge's {@code reviveCaps}/{@code invalidateCaps}: capabilities are attachments now, nothing to do. */
    public static void reviveCaps(net.minecraft.world.entity.Entity entity) {
    }

    public static void invalidateCaps(net.minecraft.world.entity.Entity entity) {
    }

    /** {@code Entity.getMyRidingOffset()}: 1.20.1's value, -0.35 for players and 0 otherwise (1.21.1 uses attachment points). */
    public static double getMyRidingOffset(net.minecraft.world.entity.Entity entity) {
        return entity instanceof net.minecraft.world.entity.player.Player ? -0.35 : 0.0;
    }

    /** {@code LivingEntity.getTeam()} returned a Team. */
    public static net.minecraft.world.scores.Team getTeam(net.minecraft.world.entity.Entity entity) {
        return entity.getTeam();
    }

    /** {@code Entity.changeDimension(level)}: the End goes through the End portal's destination, other levels keep the position. */
    public static net.minecraft.world.entity.Entity changeDimension(net.minecraft.world.entity.Entity entity, net.minecraft.server.level.ServerLevel level) {
        net.minecraft.world.level.portal.DimensionTransition t = null;
        if (level.dimension() == net.minecraft.world.level.Level.END || entity.level().dimension() == net.minecraft.world.level.Level.END) {
            t = ((net.minecraft.world.level.block.EndPortalBlock) net.minecraft.world.level.block.Blocks.END_PORTAL)
                    .getPortalDestination((net.minecraft.server.level.ServerLevel) entity.level(), entity, entity.blockPosition());
        }
        if (t == null || t.newLevel() != level) {
            t = new net.minecraft.world.level.portal.DimensionTransition(level, entity.position(), entity.getDeltaMovement(), entity.getYRot(),
                    entity.getXRot(), net.minecraft.world.level.portal.DimensionTransition.DO_NOTHING);
        }
        return entity.changeDimension(t);
    }

    private static java.lang.reflect.Method spawnPlacementRegister;

    /** {@code SpawnPlacements.register}: private in 1.21.1 (NeoForge has an event for it); called the way 1.20.1 addons did. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void registerSpawnPlacement(net.minecraft.world.entity.EntityType type, net.minecraft.world.entity.SpawnPlacementType placement,
                                              net.minecraft.world.level.levelgen.Heightmap.Types heightmap,
                                              net.minecraft.world.entity.SpawnPlacements.SpawnPredicate predicate) {
        try {
            if (spawnPlacementRegister == null) {
                java.lang.reflect.Method m = net.minecraft.world.entity.SpawnPlacements.class.getDeclaredMethod("register",
                        net.minecraft.world.entity.EntityType.class, net.minecraft.world.entity.SpawnPlacementType.class,
                        net.minecraft.world.level.levelgen.Heightmap.Types.class, net.minecraft.world.entity.SpawnPlacements.SpawnPredicate.class);
                m.setAccessible(true);
                spawnPlacementRegister = m;
            }
            spawnPlacementRegister.invoke(null, type, placement, heightmap, predicate);
        } catch (java.lang.reflect.InvocationTargetException e) {
            // Forge threw too when a type was registered twice
            throw e.getCause() instanceof RuntimeException r ? r : new IllegalStateException(e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot register the spawn placement of " + type, e);
        }
    }

    /** {@code new MerchantOffer(cost, cost2, result, uses, xp, multiplier)}: the costs are ItemCosts now. */
    public static net.minecraft.world.item.trading.MerchantOffer merchantOffer(net.minecraft.world.item.ItemStack cost,
            net.minecraft.world.item.ItemStack cost2, net.minecraft.world.item.ItemStack result, int maxUses, int xp, float multiplier) {
        return new net.minecraft.world.item.trading.MerchantOffer(itemCost(cost), cost2.isEmpty() ? java.util.Optional.empty() : java.util.Optional.of(itemCost(cost2)),
                result, maxUses, xp, multiplier);
    }

    /** 1.20.1 {@code MerchantOffer.createTag()}: the offer as NBT, written with 1.21.1's offer codec */
    public static net.minecraft.nbt.CompoundTag merchantOfferTag(net.minecraft.world.item.trading.MerchantOffer offer) {
        net.minecraft.nbt.Tag tag = net.minecraft.world.item.trading.MerchantOffer.CODEC
                .encodeStart(LegacyContext.registries().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE), offer).getOrThrow();
        return tag instanceof net.minecraft.nbt.CompoundTag c ? c : new net.minecraft.nbt.CompoundTag();
    }

    /** 1.20.1 {@code new MerchantOffer(CompoundTag)}: read with 1.21.1's offer codec */
    public static net.minecraft.world.item.trading.MerchantOffer merchantOffer(net.minecraft.nbt.CompoundTag tag) {
        return net.minecraft.world.item.trading.MerchantOffer.CODEC
                .parse(LegacyContext.registries().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE), tag).getOrThrow();
    }

    private static net.minecraft.world.item.trading.ItemCost itemCost(net.minecraft.world.item.ItemStack stack) {
        return new net.minecraft.world.item.trading.ItemCost(stack.getItemHolder(), stack.getCount(), net.minecraft.core.component.DataComponentPredicate.EMPTY);
    }

    private static final net.minecraft.world.entity.EquipmentSlot[] LEGACY_SLOTS = {net.minecraft.world.entity.EquipmentSlot.MAINHAND,
            net.minecraft.world.entity.EquipmentSlot.OFFHAND, net.minecraft.world.entity.EquipmentSlot.FEET, net.minecraft.world.entity.EquipmentSlot.LEGS,
            net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.HEAD};

    /** 1.20.1 {@code EquipmentSlot.values()}: the six slots it had (1.21.1 added BODY, for animal armor), in their order */
    public static net.minecraft.world.entity.EquipmentSlot[] equipmentSlots() {
        return LEGACY_SLOTS.clone();
    }

    /** {@code Level.createFireworks(x, y, z, dx, dy, dz, fireworksTag)}: 1.21.1 takes the explosions. */
    public static void createFireworks(net.minecraft.world.level.Level level, double x, double y, double z, double dx, double dy, double dz,
                                       net.minecraft.nbt.CompoundTag tag) {
        java.util.List<net.minecraft.world.item.component.FireworkExplosion> explosions = new java.util.ArrayList<>();
        if (tag != null) {
            net.minecraft.nbt.ListTag list = tag.getList("Explosions", net.minecraft.nbt.Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                explosions.add(LegacyItems.fireworkExplosion(list.getCompound(i)));
            }
        }
        level.createFireworks(x, y, z, dx, dy, dz, explosions);
    }

    // --- LivingEntity.getDimensions is final in 1.21.1 (unfinal rule) ---
    private static final ThreadLocal<Object> DIMENSIONS_BYPASS = new ThreadLocal<>();

    /** The legacy override's dimensions, or null to run the game's own method. */
    public static net.minecraft.world.entity.EntityDimensions legacyDimensions(net.minecraft.world.entity.LivingEntity entity, net.minecraft.world.entity.Pose pose) {
        if (DIMENSIONS_BYPASS.get() == entity) {
            DIMENSIONS_BYPASS.remove();
            return null;
        }
        net.minecraft.world.entity.EntityDimensions dimensions = entity instanceof LegacyEntityDimensions legacy ? legacy.neotinkers$getDimensions(pose) : null;
        if (entity instanceof LegacyEyeHeight eye) {
            if (dimensions == null) {
                dimensions = getDimensions(entity, pose);
            }
            dimensions = dimensions.withEyeHeight(eye.neotinkers$getStandingEyeHeight(pose, dimensions));
        }
        return dimensions;
    }

    /** {@code super.getDimensions(pose)} from a legacy override: the game's method, without handing back to the override. */
    public static net.minecraft.world.entity.EntityDimensions getDimensions(net.minecraft.world.entity.LivingEntity entity, net.minecraft.world.entity.Pose pose) {
        DIMENSIONS_BYPASS.set(entity);
        try {
            return entity.getDimensions(pose);
        } finally {
            DIMENSIONS_BYPASS.remove();
        }
    }

    // --- death loot takes the server level in 1.21.1 ---
    public static net.minecraft.server.level.ServerLevel serverLevel(Object entity) {
        return entity instanceof Entity e && e.level() instanceof net.minecraft.server.level.ServerLevel level ? level : null;
    }

    /** The looting level 1.20.1 passed to dropCustomDeathLoot: the killer's looting. */
    public static int lootingLevel(net.minecraft.world.damagesource.DamageSource source) {
        if (source != null && source.getEntity() instanceof net.minecraft.world.entity.LivingEntity living) {
            return living.level().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                    .getHolder(net.minecraft.world.item.enchantment.Enchantments.LOOTING)
                    .map(h -> net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantmentLevel(h, living)).orElse(0);
        }
        return 0;
    }

    // --- loot tables are keys in 1.21.1 ---
    public static net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable> lootTableKey(net.minecraft.resources.ResourceLocation id) {
        return id == null ? null : net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, id);
    }

    public static net.minecraft.resources.ResourceLocation lootTableId(net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable> key) {
        return key == null ? null : key.location();
    }

    public static net.minecraft.resources.ResourceLocation getLootTable(net.minecraft.world.entity.LivingEntity entity) {
        return lootTableId(entity.getLootTable());
    }

    // --- saved data: 1.20.1 load function and constructor ---
    public static <T extends net.minecraft.world.level.saveddata.SavedData> T computeIfAbsent(net.minecraft.world.level.storage.DimensionDataStorage storage,
            java.util.function.Function<net.minecraft.nbt.CompoundTag, T> load, java.util.function.Supplier<T> create, String name) {
        return storage.computeIfAbsent(new net.minecraft.world.level.saveddata.SavedData.Factory<>(create, (tag, provider) -> load.apply(tag), null), name);
    }

    /** 1.20.1 average tick time in milliseconds */
    public static float averageTickTime(net.minecraft.server.MinecraftServer server) {
        return server.getAverageTickTimeNanos() / 1_000_000.0F;
    }

    /** 1.20.1 setTame(tame) applied the taming side effects (health, attributes) */
    public static void setTame(net.minecraft.world.entity.TamableAnimal animal, boolean tame) {
        animal.setTame(tame, true);
    }

    // --- dimension change: a DimensionTransition in 1.21.1, a level and a teleporter on Forge ---
    public static net.minecraft.server.level.ServerLevel transitionLevel(net.minecraft.world.level.portal.DimensionTransition transition) {
        return transition.newLevel();
    }

    public static neotinkers.legacy.forge.common.util.ITeleporter teleporterOf(net.minecraft.world.level.portal.DimensionTransition transition) {
        return new neotinkers.legacy.forge.common.util.ITeleporter.Of(transition);
    }

    /** super.changeDimension(level, teleporter): the transition the teleporter stands for */
    public static net.minecraft.world.level.portal.DimensionTransition transitionOf(neotinkers.legacy.forge.common.util.ITeleporter teleporter) {
        net.minecraft.world.level.portal.DimensionTransition transition = teleporter == null ? null : teleporter.neotinkers$transition();
        if (transition == null) {
            throw new IllegalStateException("a teleporter made by an addon cannot move an entity in 1.21.1: " + teleporter);
        }
        return transition;
    }

    public static net.minecraft.world.level.Level level(Object entity) {
        return ((Entity) entity).level();
    }

    // --- passenger position: 1.20.1 riding offset plus the rider's own offset, 1.21.1 attachment points ---
    private static final ThreadLocal<Entity> PASSENGER = new ThreadLocal<>();

    public static void stashPassenger(Entity passenger) {
        PASSENGER.set(passenger);
    }

    /**
     * The attachment point that puts the rider where 1.20.1 put it: vehicle y + riding offset + the rider's 1.20.1 riding
     * offset (players -0.35, other entities 0), and 1.21.1 subtracts the rider's vehicle attachment again.
     */
    public static net.minecraft.world.phys.Vec3 passengerAttachment(double ridingOffset) {
        Entity passenger = PASSENGER.get();
        PASSENGER.remove();
        double y = ridingOffset;
        if (passenger != null) {
            y += passenger instanceof net.minecraft.world.entity.player.Player ? -0.35 : 0.0;
            Entity vehicle = passenger.getVehicle();
            if (vehicle != null) {
                y += passenger.getVehicleAttachmentPoint(vehicle).y;
            }
        }
        return new net.minecraft.world.phys.Vec3(0.0, y, 0.0);
    }

    public static double ridingOffsetOf(net.minecraft.world.phys.Vec3 attachment) {
        return attachment.y;
    }

    /** Entity teams are player teams in 1.21.1: a 1.20.1 getTeam override's result, as 1.21.1 returns it */
    public static net.minecraft.world.scores.PlayerTeam playerTeam(net.minecraft.world.scores.Team team) {
        return team instanceof net.minecraft.world.scores.PlayerTeam p ? p : null;
    }

    /** 1.21.1's getTeam result as 1.20.1's return type */
    public static net.minecraft.world.scores.Team team(net.minecraft.world.scores.PlayerTeam team) {
        return team;
    }

    /** 1.20.1 {@code EntityDimensions.height}: a record component in 1.21.1 */
    public static float dimensionsHeight(net.minecraft.world.entity.EntityDimensions dimensions) {
        return dimensions.height();
    }

    /** 1.20.1 {@code EntityDimensions.width} */
    public static float dimensionsWidth(net.minecraft.world.entity.EntityDimensions dimensions) {
        return dimensions.width();
    }

    /** 1.20.1 {@code getStandingEyeHeight(pose, dimensions)}: 1.21.1 dimensions carry the eye height of their pose */
    /** {@code super.getStandingEyeHeight(pose, dimensions)} from a 1.20.1 override: the eye height the dimensions carry */
    public static float superStandingEyeHeight(net.minecraft.world.entity.Entity entity, net.minecraft.world.entity.Pose pose,
                                               net.minecraft.world.entity.EntityDimensions dimensions) {
        return dimensions.eyeHeight();
    }

    /**
     * {@code super.doEnchantDamageEffects(attacker, target)} from a 1.20.1 override: nothing, the enchantment effects follow in
     * {@code EnchantmentHelper.doPostAttackEffects}, which runs the override ({@link LegacyEnchantDamageEffects}).
     */
    public static void superDoEnchantDamageEffects(net.minecraft.world.entity.Entity self, net.minecraft.world.entity.LivingEntity attacker,
                                                   net.minecraft.world.entity.Entity target) {
    }

    /** {@code entity.doEnchantDamageEffects(attacker, target)} called directly: the override, then the enchantment effects */
    public static void doEnchantDamageEffects(net.minecraft.world.entity.Entity self, net.minecraft.world.entity.LivingEntity attacker,
                                              net.minecraft.world.entity.Entity target) {
        if (attacker.level() instanceof net.minecraft.server.level.ServerLevel level) {
            net.minecraft.world.item.enchantment.EnchantmentHelper.doPostAttackEffects(level, target, attacker.damageSources().mobAttack(attacker));
        }
    }

    public static float standingEyeHeight(net.minecraft.world.entity.Entity entity, net.minecraft.world.entity.Pose pose,
                                          net.minecraft.world.entity.EntityDimensions dimensions) {
        return dimensions.eyeHeight();
    }

    private static java.lang.reflect.Method dropAllDeathLoot;

    /** 1.20.1 {@code dropAllDeathLoot(source)} called on an entity: 1.21.1 takes the server level (nothing drops on clients) */
    public static void dropAllDeathLoot(net.minecraft.world.entity.LivingEntity entity, net.minecraft.world.damagesource.DamageSource source) {
        if (!(entity.level() instanceof net.minecraft.server.level.ServerLevel level)) {
            return;
        }
        try {
            if (dropAllDeathLoot == null) {
                java.lang.reflect.Method m = net.minecraft.world.entity.LivingEntity.class.getDeclaredMethod("dropAllDeathLoot",
                        net.minecraft.server.level.ServerLevel.class, net.minecraft.world.damagesource.DamageSource.class);
                m.setAccessible(true);
                dropAllDeathLoot = m;
            }
            dropAllDeathLoot.invoke(entity, level, source);
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw e.getCause() instanceof RuntimeException r ? r : new IllegalStateException(e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("LivingEntity has no dropAllDeathLoot(ServerLevel, DamageSource)", e);
        }
    }

    /** a 1.20.1 float gravity as 1.21.1's double */
    public static double toDouble(float value) {
        return value;
    }

    /** 1.20.1 projectile gravity was a float */
    public static float toFloat(double value) {
        return (float) value;
    }
}
