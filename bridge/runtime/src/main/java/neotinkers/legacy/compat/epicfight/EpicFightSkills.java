package neotinkers.legacy.compat.epicfight;

import io.netty.buffer.Unpooled;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModLoader;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.RegisterEvent;
import yesman.epicfight.api.event.EntityEventListener;
import yesman.epicfight.api.event.types.player.SkillCastEvent;
import yesman.epicfight.registry.EpicFightRegistries;
import yesman.epicfight.skill.Skill;
import yesman.epicfight.skill.SkillBuilder;
import yesman.epicfight.skill.SkillContainer;
import yesman.epicfight.skill.SkillDataKey;
import yesman.epicfight.skill.SkillDataManager;
import yesman.epicfight.skill.passive.PassiveSkill;
import yesman.epicfight.skill.weaponinnate.WeaponInnateSkill;
import yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Epic Fight skills of 1.20.1 addons on 21.17.
 * <ul>
 *   <li>Skills were built in a Forge {@code SkillBuildEvent} with builders that got their constructor last; 21.17 registers
 *       them in its skill registry with builders that take the constructor first. {@link SkillBuildEvent} is posted when the
 *       skill registry registers, the builders made by {@link #weaponInnateBuilder()} and {@link #passiveBuilder()} learn
 *       their constructor from {@link SkillBuildEvent.ModRegistryWorker#build}.</li>
 *   <li>{@code onInitiate(SkillContainer)} became {@code onInitiate(SkillContainer, EntityEventListener)}: the listener is kept
 *       while the old method runs so its super call reaches the new one.</li>
 *   <li>Skill data keys are registry holders; server execution arguments are a tag instead of a buffer.</li>
 * </ul>
 */
public final class EpicFightSkills {
    /** Builder to the constructor the addon handed to ModRegistryWorker.build */
    private static final Map<Object, Function<Object, ? extends Skill>> CONSTRUCTORS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<SkillDataKey<?>, DeferredHolder<SkillDataKey<?>, SkillDataKey<?>>> KEY_HOLDERS = new ConcurrentHashMap<>();
    private static final ThreadLocal<EntityEventListener> LISTENER = new ThreadLocal<>();

    private EpicFightSkills() {
    }

    static void init(IEventBus modBus) {
        // after Epic Fight registered its own skills, before the registry freezes
        modBus.addListener(EventPriority.LOWEST, RegisterEvent.class, event -> {
            if (event.getRegistryKey().equals(EpicFightRegistries.Keys.SKILL)) {
                ModLoader.postEvent(new SkillBuildEvent(event));
            }
        });
    }

    /* Builders */

    /** {@code WeaponInnateSkill.createWeaponInnateBuilder()} of 1.20.1 */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static SkillBuilder<?> weaponInnateBuilder() {
        return (SkillBuilder<?>) WeaponInnateSkill.createWeaponInnateBuilder((Function) (Function<Object, Skill>) EpicFightSkills::construct);
    }

    /** {@code PassiveSkill.createPassiveBuilder()} of 1.20.1 */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static SkillBuilder<?> passiveBuilder() {
        return PassiveSkill.createPassiveBuilder((Function) (Function<Object, Skill>) EpicFightSkills::construct);
    }

    /** The builder of a 1.20.1 weapon innate skill constructor: made by {@link #weaponInnateBuilder()}, so the 21.17 type */
    public static WeaponInnateSkill.Builder<?> weaponInnate(SkillBuilder<?> builder) {
        return (WeaponInnateSkill.Builder<?>) builder;
    }

    /**
     * {@code skill.newProperty()} on a built weapon innate skill: 21.17 keeps the method but builds the property list
     * immutable, so the first call swaps in a mutable copy (1.20.1 addons add their attack properties after building).
     */
    @SuppressWarnings("unchecked")
    public static WeaponInnateSkill newProperty(WeaponInnateSkill skill) {
        try {
            java.lang.reflect.Field field = WeaponInnateSkill.class.getDeclaredField("properties");
            field.setAccessible(true);
            Object list = field.get(skill);
            if (!(list instanceof java.util.ArrayList<?>)) {
                field.set(skill, new java.util.ArrayList<>((java.util.List<Object>) list));
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw new IllegalStateException("Epic Fight weapon innate skill properties cannot be extended: " + skill, e);
        }
        return skill.newProperty();
    }

    static void bind(Object builder, Function<Object, ? extends Skill> constructor) {
        CONSTRUCTORS.put(builder, constructor);
    }

    private static Skill construct(Object builder) {
        Function<Object, ? extends Skill> constructor = CONSTRUCTORS.get(builder);
        if (constructor == null) {
            throw new IllegalStateException("Epic Fight skill builder built before an addon gave it a constructor: " + builder);
        }
        return constructor.apply(builder);
    }

    /* onInitiate and executeOnServer */

    public static void stashListener(EntityEventListener listener) {
        LISTENER.set(listener);
    }

    public static EntityEventListener stashedListener() {
        return LISTENER.get();
    }

    /** Skill arguments as a 1.20.1 buffer: the 21.17 tag rides along for {@link #argumentTag} */
    public static FriendlyByteBuf argumentBuffer(CompoundTag tag) {
        return new TagBuffer(tag == null ? new CompoundTag() : tag);
    }

    public static CompoundTag argumentTag(FriendlyByteBuf buffer) {
        return buffer instanceof TagBuffer tags ? tags.tag : new CompoundTag();
    }

    /** {@code new SkillCastEvent(executor, container, buffer)} of 1.20.1 */
    public static SkillCastEvent skillCastEvent(PlayerPatch<?> executor, SkillContainer container, FriendlyByteBuf arguments) {
        return new SkillCastEvent(executor, container, argumentTag(arguments));
    }

    private static final class TagBuffer extends FriendlyByteBuf {
        private final CompoundTag tag;

        TagBuffer(CompoundTag tag) {
            super(Unpooled.buffer());
            this.tag = tag;
        }
    }

    /* Skill data: keys are registry holders on 21.17 */

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static DeferredHolder holder(SkillDataKey<?> key) {
        return KEY_HOLDERS.computeIfAbsent(key, k -> {
            ResourceLocation id = EpicFightRegistries.SKILL_DATA_KEY.getKey(k);
            if (id == null) {
                throw new IllegalArgumentException("Epic Fight skill data key is not registered: " + k);
            }
            return DeferredHolder.create(EpicFightRegistries.Keys.SKILL_DATA_KEY, id);
        });
    }

    @SuppressWarnings("unchecked")
    public static Object getDataValue(SkillDataManager manager, SkillDataKey<?> key) {
        return manager.getDataValue(holder(key));
    }

    @SuppressWarnings("unchecked")
    public static void setData(SkillDataManager manager, SkillDataKey<?> key, Object value) {
        manager.setData(holder(key), value);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void setDataF(SkillDataManager manager, SkillDataKey<?> key, Function function) {
        manager.setDataF(holder(key), function);
    }

    @SuppressWarnings("unchecked")
    public static void setDataSync(SkillDataManager manager, SkillDataKey<?> key, Object value) {
        manager.setDataSync(holder(key), value);
    }
}
