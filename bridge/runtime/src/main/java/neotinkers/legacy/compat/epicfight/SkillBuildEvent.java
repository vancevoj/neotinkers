package neotinkers.legacy.compat.epicfight;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import yesman.epicfight.registry.EpicFightRegistries;
import yesman.epicfight.skill.Skill;
import yesman.epicfight.skill.SkillBuilder;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/**
 * Epic Fight 20.x's {@code SkillBuildEvent} (mod bus), posted while 21.17's skill registry registers. Skills an addon builds
 * here are registered in that registry under the addon's namespace.
 */
public class SkillBuildEvent extends Event implements IModBusEvent {
    private final RegisterEvent registration;
    private final Set<String> namespaces = new LinkedHashSet<>();
    private final List<Skill> skills = new ArrayList<>();

    public SkillBuildEvent(RegisterEvent registration) {
        this.registration = registration;
    }

    public ModRegistryWorker createRegistryWorker(String namespace) {
        namespaces.add(namespace);
        return new ModRegistryWorker(namespace);
    }

    public Set<String> getNamespaces() {
        return namespaces;
    }

    public List<Skill> getAllSkills() {
        return skills;
    }

    public class ModRegistryWorker {
        private final String namespace;

        ModRegistryWorker(String namespace) {
            this.namespace = namespace;
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        public <S extends Skill, B extends SkillBuilder> S build(String name, Function<B, S> constructor, B builder) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(namespace, name);
            EpicFightSkills.bind(builder, (Function) constructor);
            S skill = (S) builder.build(id);
            registration.register(EpicFightRegistries.Keys.SKILL, id, () -> skill);
            skills.add(skill);
            return skill;
        }
    }
}
