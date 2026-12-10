package neotinkers.legacy.compat.l2;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import neotinkers.legacy.LegacyRuntime;

import java.lang.reflect.Method;

/**
 * Golem types of 1.20.1 addons (Tinkers Golem's slime golem). Modular Golems 3 decides what a golem may wear through an
 * equip event its own golem types answer; golems of other types got nothing, while Modular Golems 2 let them wear what they
 * accept. They get the slot the item is made for when they can equip it there, the dog armor of 1.20.1 addons goes on
 * dog golems' bodies.
 */
public final class LegacyGolems {
    private static Method getEntity;
    private static Method getStack;
    private static Method setSlot;

    private LegacyGolems() {
    }

    @SuppressWarnings("unchecked")
    public static void init() {
        try {
            Class<? extends Event> event = (Class<? extends Event>) Class.forName("dev.xkmc.modulargolems.events.event.GolemEquipItemEvent", true,
                    LegacyGolems.class.getClassLoader());
            getEntity = event.getMethod("getEntity");
            getStack = event.getMethod("getStack");
            setSlot = event.getMethod("setSlot", int.class, EquipmentSlot[].class);
            NeoForge.EVENT_BUS.addListener(EventPriority.LOW, false, (Class<Event>) event, LegacyGolems::onEquip);
            NeoForge.EVENT_BUS.addListener(LegacyGolems::onInteract);
            NeoForge.EVENT_BUS.addListener(LegacyGolems::onDamaged);
        } catch (ReflectiveOperationException | LinkageError e) {
            LegacyRuntime.LOG.warn("Modular Golems equip event not found; golems of 1.20.1 addons keep Modular Golems 3's rules", e);
        }
    }

    private static final String DOG = "dev.xkmc.modulargolems.content.entity.dog.DogGolemEntity";
    private static final String METAL = "dev.xkmc.modulargolems.content.entity.metalgolem.MetalGolemEntity";
    /** Extended Tinker's modifier that lets metal golems wield Tinkers' tools */
    private static final net.minecraft.resources.ResourceLocation GOLEM_WEAPON = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("extended_tinker", "golem_weapon");

    private static void onEquip(Event event) {
        try {
            LivingEntity golem = (LivingEntity) getEntity.invoke(event);
            ItemStack stack = (ItemStack) getStack.invoke(event);
            String type = golem.getClass().getName();
            if (type.equals(DOG) && (stack.getItem() instanceof DogGolemArmorItem || isLegacyEquipmentFor(stack, golem))) {
                // Modular Golems 2 dog armor went on the chest; dog golems wear armor on the body now
                setSlot.invoke(event, 1, new EquipmentSlot[] {EquipmentSlot.BODY});
                return;
            }
            if (type.equals(METAL) && isGolemWeapon(stack)) {
                setSlot.invoke(event, 1, new EquipmentSlot[] {EquipmentSlot.MAINHAND});
                return;
            }
            if (type.startsWith("dev.xkmc.modulargolems.")) {
                return; // Modular Golems' own types follow its rules
            }
            EquipmentSlot slot = golem.getEquipmentSlotForItem(stack);
            if (stack.canEquip(slot, golem)) {
                setSlot.invoke(event, 1, new EquipmentSlot[] {slot});
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            LegacyRuntime.LOG.debug("Golem equip check failed", e);
        }
    }

    /**
     * Right click on a golem with what Modular Golems 2 let players hand over that way and Modular Golems 3 no longer takes:
     * dog armor of 1.20.1 addons (its body slot), and Extended Tinker's golem weapons for metal golems (its mixin into the
     * metal golem's interaction, a method Modular Golems 3 moved up to every golem).
     */
    private static void onInteract(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof LivingEntity golem)) {
            return;
        }
        String type = golem.getClass().getName();
        ItemStack stack = event.getItemStack();
        EquipmentSlot slot;
        try {
            if (type.equals(DOG) && isLegacyDogArmor(stack)) {
                slot = EquipmentSlot.BODY;
            } else if (type.equals(METAL) && isGolemWeapon(stack)) {
                slot = EquipmentSlot.MAINHAND;
            } else {
                return;
            }
            if (!golem.getItemBySlot(slot).isEmpty() || !canModify(golem, event.getEntity())) {
                return;
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            return;
        }
        if (!golem.level().isClientSide()) {
            golem.setItemSlot(slot, stack.split(1));
        }
        event.setCancellationResult(net.minecraft.world.InteractionResult.sidedSuccess(golem.level().isClientSide()));
        event.setCanceled(true);
    }

    private static boolean canModify(LivingEntity golem, net.minecraft.world.entity.player.Player player) {
        try {
            return (Boolean) golem.getClass().getMethod("canModify", net.minecraft.world.entity.player.Player.class).invoke(golem, player);
        } catch (ReflectiveOperationException e) {
            return true;
        }
    }

    /**
     * Dog armor of 1.20.1 addons wears down as Modular Golems 2 had it (Extended Tinker damaged it from the dog's armor hook,
     * which only looks at the armor slots): a quarter of the damage the dog took, at least 1, unless fire meets fireproof armor.
     */
    private static void onDamaged(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post event) {
        LivingEntity golem = event.getEntity();
        if (golem.level().isClientSide() || !golem.getClass().getName().equals(DOG) || event.getNewDamage() <= 0) {
            return;
        }
        ItemStack stack = golem.getItemBySlot(EquipmentSlot.BODY);
        try {
            if (!isLegacyDogArmor(stack) || !(stack.getItem() instanceof slimeknights.tconstruct.library.tools.item.IModifiable)) {
                return;
            }
        } catch (ReflectiveOperationException e) {
            return;
        }
        if (event.getSource().is(net.minecraft.tags.DamageTypeTags.IS_FIRE) && stack.has(net.minecraft.core.component.DataComponents.FIRE_RESISTANT)) {
            return;
        }
        slimeknights.tconstruct.library.tools.nbt.ToolStack tool = slimeknights.tconstruct.library.tools.nbt.ToolStack.from(stack);
        slimeknights.tconstruct.library.tools.helper.ToolDamageUtil.damage(tool, Math.max(1, (int) (event.getNewDamage() / 4)), golem, stack);
        tool.updateStack(stack);
    }

    /** Dog armor of a 1.20.1 addon: Tinkers Golem's (the runtime's dog armor item) or Extended Tinker's (golem equipment for dog golems) */
    public static boolean isLegacyDogArmor(ItemStack stack) throws ReflectiveOperationException {
        return stack.getItem() instanceof DogGolemArmorItem || isLegacyEquipmentFor(stack, "modulargolems:dog_golem");
    }

    /**
     * For the item's attribute modifiers: dog armor of a 1.20.1 addon, which Modular Golems 2 put on the chest; its chest
     * modifiers count for the body slot that dog golems wear armor on now.
     */
    public static boolean isLegacyDogArmor(net.minecraft.world.item.Item item) {
        Boolean known = DOG_ARMOR.get(item);
        if (known != null) {
            return known;
        }
        if (!net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(DOG_TYPE)) {
            return false; // asked before Modular Golems registered its golems: not decided yet
        }
        boolean dog;
        try {
            dog = isLegacyEquipmentFor(new ItemStack(item), DOG_TYPE.toString());
        } catch (ReflectiveOperationException | RuntimeException e) {
            dog = false;
        }
        DOG_ARMOR.put(item, dog);
        return dog;
    }

    private static final net.minecraft.resources.ResourceLocation DOG_TYPE = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("modulargolems", "dog_golem");

    private static final java.util.Map<net.minecraft.world.item.Item, Boolean> DOG_ARMOR = new java.util.concurrent.ConcurrentHashMap<>();

    private static boolean isLegacyEquipmentFor(ItemStack stack, String entityType) throws ReflectiveOperationException {
        net.minecraft.world.entity.EntityType<?> type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.get(net.minecraft.resources.ResourceLocation.parse(entityType));
        Object item = stack.getItem();
        if (item.getClass().getName().startsWith("dev.xkmc.")) {
            return false;
        }
        for (Class<?> c = item.getClass(); c != null; c = c.getSuperclass()) {
            for (Class<?> i : c.getInterfaces()) {
                if (i.getName().equals("dev.xkmc.modulargolems.content.item.equipments.IGolemEquipmentItem")) {
                    return (Boolean) i.getMethod("isFor", net.minecraft.world.entity.EntityType.class).invoke(item, type);
                }
            }
        }
        return false;
    }

    /** Golem equipment of a 1.20.1 addon made for this golem's type (Extended Tinker's dog armor) */
    private static boolean isLegacyEquipmentFor(ItemStack stack, LivingEntity golem) throws ReflectiveOperationException {
        Object item = stack.getItem();
        if (item.getClass().getName().startsWith("dev.xkmc.")) {
            return false;
        }
        for (Class<?> c = item.getClass(); c != null; c = c.getSuperclass()) {
            for (Class<?> i : c.getInterfaces()) {
                if (i.getName().equals("dev.xkmc.modulargolems.content.item.equipments.IGolemEquipmentItem")) {
                    return (Boolean) i.getMethod("isFor", net.minecraft.world.entity.EntityType.class).invoke(item, golem.getType());
                }
            }
        }
        return false;
    }

    /** A Tinkers' tool with Extended Tinker's golem weapon modifier, which metal golems wield (Extended Tinker's equipment menu rule) */
    private static boolean isGolemWeapon(ItemStack stack) {
        if (!(stack.getItem() instanceof slimeknights.tconstruct.library.tools.item.IModifiable)) {
            return false;
        }
        return slimeknights.tconstruct.library.tools.nbt.ToolStack.from(stack).getModifierLevel(new slimeknights.tconstruct.library.modifiers.ModifierId(GOLEM_WEAPON)) > 0;
    }
}
