# Running Forge 1.20.1 code addons (bridge P3)

Status: experimental, `1.21.1-experimental` branch only.

P2 loads data-only addons. P3 adds addons with Java code: the bridge rewrites their
classes so they run against NeoForge 21.1, Minecraft 1.21.1 and Neo Tinkers', and adds a
small runtime library (the "legacy runtime") that re-creates the Forge 1.20.1 pieces
NeoForge removed.

TL;DR for addon authors and pack makers:

* Drop the 1.20.1 Forge jar into `mods/` next to the Neo Tinkers' player jar. The bridge
  translates it on first start and caches the result.
* `config/neotinkers-bridge.toml`: `code_addons = "strict"` (default: only addons that
  translate completely load), `"lenient"` (load anyway, broken mixins are left out),
  `"off"`.
* Why an addon did not load: `.cache/legacybridge/reports/<jar>.txt`.
* An addon that crashes the game is switched off on the next start, and worlds that would lose addon content are
  backed up first (section 7; `crash_guard` and `backup_worlds` in the same config file).
* To see what the bridge would do without starting the game: the scanner (section 6).

## 1. Pipeline, per addon jar

| # | Step | Where |
|---|------|-------|
| 1 | Read jar, mods.toml, mixin configs, access transformer, nested jars | `translator/jar` (P1) |
| 2 | SRG to Mojang 1.20.1 names in classes, refmaps and the AT | `translator/remap` (P1) |
| 3 | Find data generation code (`DatagenDetector`) | `translator/verify` |
| 4 | Mixin rewrite: selectors, injection targets, handlers, shadows (`LegacyMixins`) | `translator/legacy` |
| 5 | Legacy rewrite: member rules, override bridges, constructor factories, annotation fixes, data generation stubs (`LegacyRewriter`) | `translator/legacy` |
| 6 | Type renames: Forge to NeoForge, Forge to legacy runtime, Minecraft class renames | `translator/legacy` |
| 7 | neoforge.mods.toml (mods, deps, mixins, AT), data JSON rewrite | `translator/meta`, `translator/data` (P2) |
| 8 | Verify every reference, then every mixin, against the real 1.21.1 classpath plus the runtime | `legacy/FinalVerifier`, `verify/MixinChecker` |

Step 8 decides the support level: an addon with unresolved references on code that runs
is switched off with the reason in its report. Issues are scoped first, so only real
problems count:

| Scope | Meaning | Blocks loading |
|-------|---------|----------------|
| RUNTIME | code that runs in game | yes (strict) |
| DATAGEN | only data generation reaches it | no, and the code is stubbed (step 5) |
| OPTIONAL_MOD | integration with a mod that is not installed | no |
| CLIENT_ONLY | client classes seen from a dedicated server (incl. LWJGL) | no |
| NEEDS_MOD | a block or item extends a class of a missing mod | yes, with "needs X" as reason |
| MIXIN | Mixin would refuse the mixin (target method, field or injection point gone) | yes; lenient mode removes just that mixin |

The verifier also flags members that exist but are private in 1.21.1, unless the addon's
own access transformer opens them.

## 2. The rule files

All rewrite knowledge lives in two readable text files under
`translator/src/main/resources/neotinkers/bridge/`: `legacy-rules-forge.txt` (Forge to
NeoForge and the runtime) and `legacy-rules.txt` (Minecraft, Tinkers, Mantle). Names are
Mojang 1.20.1 names (after step 2) with Forge types as the addon has them.

```
# type renames, a trailing / means a package prefix
type   net/minecraftforge/eventbus/api/            net/neoforged/bus/api/
# field or method rename (new name, optional new descriptor)
field  net/minecraft/world/item/enchantment/Enchantments MOB_LOOTING * -> LOOTING
method net/minecraft/world/food/FoodProperties$Builder alwaysEat ()L...; -> alwaysEdible
# call or field read replaced by a static helper; the receiver becomes the first argument
method net/minecraft/world/entity/Entity setSecondsOnFire (I)V -> static neotinkers/legacy/mc/LegacyEntity setSecondsOnFire
#   "super": super calls may use the helper too; "super other": super calls use another helper
method ...BlockEntity getCapability (...)L...; -> static ...LegacyCapabilities getCapability super superGetCapability
# constructor replaced by a static factory (the NEW/DUP pair is removed)
new    net/minecraft/resources/ResourceLocation (Ljava/lang/String;Ljava/lang/String;)V -> static net/minecraft/resources/ResourceLocation fromNamespaceAndPath
# override bridge: an addon method with the old signature also gets the new one
override net/minecraftforge/common/extensions/IForgeItem canApplyAtEnchantingTable (...)Z -> isPrimaryItemFor (...)Z args $0,$1:neotinkers/legacy/mc/LegacyEnchantments.value
# registry constants that became Holders or ResourceKeys
unwrap  net/minecraft/world/effect/MobEffects Lnet/minecraft/world/effect/MobEffect;
resolve net/minecraft/world/item/enchantment/Enchantments Lnet/minecraft/world/item/enchantment/Enchantment; -> neotinkers/legacy/mc/LegacyEnchantments resolve
# an override that is fine to lose, a hook NeoForge never calls
dropped net/minecraft/world/item/Item canBeDepleted ()Z
unused  initCapabilities
# mixin injections into a method that no longer exists are removed (feature lost, addon loads)
dropinject slimeknights/tconstruct/tools/logic/ModifiableArrowDispenserBehavior getProjectile
```

Rules match the call owner or any of its supertypes, so `player.hasEffect(effect)` with
owner `ServerPlayer` hits a rule written for `LivingEntity`. Calls to methods the addon
declares itself are never rewritten.

## 3. What the rewrite does besides rules

| Situation in 1.20.1 code | What the bridge does |
|---|---|
| `@Mod` constructor taking `FMLJavaModLoadingContext` | demoted to private, a NeoForge style constructor is added |
| `@Mod.EventBusSubscriber` class with no static listener | annotation removed (NeoForge refuses it) |
| listener for an event class that does not exist (missing mod, bundled Forge library) | method removed (registering it would fail) |
| `bus.register(obj)` with static or non public listeners | registered the way Forge did, method by method |
| data generation code (providers, recipe builders, datagen packages) | instance methods stubbed with a throw; static members kept, addons keep registries there |
| jar in jar Forge libraries (MixinExtras for Forge, Registrate...) | dropped; their classes count as missing |
| refmaps and access transformer | types renamed; refmap selectors follow the member rules |

### Mixins

`LegacyMixins` rewrites every class carrying `@Mixin`:

* method selectors and `@At` INVOKE/FIELD targets follow the rename rules, in the refmap
  and in annotation strings; text types (`Lnet/minecraftforge/...;`) get the type renames;
* an `@Inject` into a hook whose signature changed (an `override` rule exists) is
  retargeted to the new hook. A handler that captured the old arguments gets a bridge
  handler that converts them (the `args` of the override rule);
* an `@Inject` that only takes the callback info is retargeted to the one method with the
  same name and return type when the old signature is gone (a Tinkers class that now
  overrides the stack aware variant);
* an `@Overwrite` of a changed hook keeps the old method and gets a bridge with the new
  signature (an `@Overwrite` itself only when the target declares the new hook);
* `@Shadow` members follow the rename rules, with their uses inside the mixin; an abstract
  shadow of a method the target no longer has at all is dropped when nothing in the mixin
  calls it;
* text targets (`@Mixin(targets = "...")`, for private classes) get the type renames;
* interfaces a mixin repeats from its target (so it compiles) that no longer exist anywhere
  are dropped; the target keeps the interfaces it has (Extended Tinker's dragon mixin next
  to Ice and Fire: Community Edition).

After translation every mixin is checked like Mixin will check it. A mixin that would
still fail is a runtime issue, so the game never crashes on it.

## 4. Legacy runtime

A NeoForge mod (`neotinkers_legacy`, `bridge/runtime`) inside the engine jar. The engine
extracts it into the cache and adds it to the game only when a code addon loads.

| Package | What |
|---------|------|
| `neotinkers.legacy.forge.*` | Forge 1.20.1 API with no NeoForge twin: `FMLJavaModLoadingContext`, configs, `DistExecutor`, `IForgeRegistry`/`ForgeRegistries` views, `TierSortingRegistry`, capabilities and `LazyOptional` over data attachments, `SimpleChannel`/`NetworkEvent`/`PacketDistributor`, `TickEvent` and other events (posted by pumps in `forge.event.pump`), HUD overlays, shearables, spawn eggs, menu factories |
| `neotinkers.legacy.mantle.*` | Mantle 1.20.1 networking: `NetworkWrapper`, `ISimplePacket`, `IThreadsafePacket` |
| `neotinkers.legacy.mc.*` | Minecraft calls that changed: item NBT over `custom_data`, Holder wrapping, attribute ids from UUIDs, enchantments (vanilla definitions before a world loads), banner pattern hash names, portals, tooltips, recipes |
| `neotinkers.legacy.mc.client.*` | 1.20.1 immediate mode drawing (`Tesselator.getBuilder`, `begin`/`end`, `RenderedBuffer`), the PoseStack model view stack, spare arm poses for `ArmPose.create` (enum extensions, 8 one handed and 8 two handed), menu screens, Mantle book adapters |
| `neotinkers.legacy.tinkers.*` | The few Tinkers and Mantle API changes (entity modifier data capability, tool capability provider, Mantle registers), and raw tool data under a data component id: on 1.20.1 a raw data hook wrote into the item NBT other mods read, in Neo Tinkers' 1.21.1 it stays in `tconstruct:tool_data`, so such keys are kept in step with that component both ways (Tinkers' Spellbooks' `irons_spellbooks:spell_container`) |

Forge packages are relocated to `neotinkers.legacy.forge` instead of being recreated
under `net.minecraftforge`, so the runtime never clashes with other compatibility mods.

## 5. What is out of scope

* Addons that need another Forge 1.20.1 mod (Farmer's Delight 1.20.1 classes, Create,
  Curios...): reported as "needs X". With the 1.21.1 version of that mod installed the
  addon is checked again against it.
* Mixins into Minecraft code whose bodies changed beyond renames: switched off (strict) or
  left out (lenient).
* Behaviour that 1.21.1 moved to data (enchantment effects, item components) is emulated
  where an addon reads it, not where it writes it.

## 6. Testing and the scanner

The scanner runs the exact pipeline the engine runs in game, without starting it:

```
java -cp bridge/check/build/libs/check.jar neotinkers.bridge.check.LegacyScanMain \
  --target-dir <dir with minecraft-1.21.1-neoforge, NeoTinkers, NeoMantle jars> \
  --target <legacy runtime jar> --mappings-seed <dir> --cache <dir> --out scan.txt ADDON.jar...
```

It prints per addon the classes rewritten, the runtime issues and a ranking of the symbols
missing across all scanned addons (what to write a rule or helper for next).

Every addon is only ever run inside a bubblewrap sandbox with no network, on a headless
server or client (`_sync/legacy-addons/p3` harness: `tools/cycle.sh` rebuilds, scans and
boots a server with the target addons; `tools/run_p3_client.py` joins a world under Xvfb
and takes screenshots).

## 7. Fallbacks: what keeps Neo Tinkers' safe

Neo Tinkers' itself is the same jar as the release, nested unchanged in the player jar and added first, before the
bridge looks at anything. Every bridge step below it fails toward "Neo Tinkers' without that addon":

| What goes wrong | What happens |
|---|---|
| The engine fails as a whole (bug, missing library, out of memory) | shell catch-all: Neo Tinkers' loads, no legacy addon, one warning naming every claimed jar |
| One jar cannot be read or translated (any exception or error, including stack overflows and linkage errors) | only that addon is skipped, with the reason in its report; the others go on |
| NeoForge cannot read a translated jar, or it shares a Java package or module name with something already in the game, or it needs an addon that was left out, or it declares itself incompatible with an installed mod | the jar is read with `readModFile` and checked before `addModFile`, so it is left out with a warning instead of an error that stops the game; addons that need it are left out too |
| An addon crashes the game: while loading (NeoForge's loading errors) or while playing (a crash report) | crash guard: the next start switches it off (`quarantine.toml`) and says why; see below |
| A world has content from an addon that is not loaded now | world guard: the world is zipped to `backups/neotinkers-bridge/` before it can open |
| The player wants plain Neo Tinkers' | `-Dneotinkers.bridge=false` for one launch, or `enabled = false` |

**Crash guard** (`engine/CrashGuard`). Every launch that loads addons writes `guard.toml`: the start time and, per addon,
its cache key, mod ids and translated jar. A shutdown hook writes NeoForge's loading errors to `guard-errors.txt` at exit
(a client startup failure leaves no crash report). The next start reads that and every crash report written since the
journal's start, and blames an addon only on evidence: NeoForge names its mod or jar, one of its classes is in the
failing stack (deepest cause first, topmost addon frame first), or its mixin is named in a message ("from mod X",
"x.mixins.json:SomeMixin"). A crash without addon code switches nothing off. Entries are keyed by the cache key (addon
jar hash, Minecraft, NeoForge, Neo Tinkers', Neo Mantle, bridge build, code mode), so any update tries the addon again.
Addons that need a switched off addon are switched off with it (normal dependency resolution). A watchdog halt runs no
shutdown hook, but its crash report is still read on the next start. `crash_guard = false` turns it off.

**World guard** (`engine/WorldGuard`). NeoForge writes the mod list of the last save into level.dat
(`fml.LoadingModList`). Before any world can open, every world (client: `saves/*`, server: `level-name`) that lists a
bridged addon id (claimed now, loaded last launch, or quarantined) which is not loaded now is zipped, without
`session.lock`. `backups.toml` remembers the level.dat state that was backed up, so a world is backed up once per
change. This also catches 1.20.1 worlds brought over with addons that cannot run yet. `backup_worlds = false` turns
it off.

Known limits: a client that freezes without crashing leaves no evidence; a data addon whose world generation data
fails to load stops the world from opening the way any broken data pack does (vanilla offers its safe mode); a
server that switches an addon off still has clients with it installed, so remove it there too.

The guard gate: `p3/tools/run_guard.py` (several server launches in one game dir) and `p3/tools/guard_client.py`
(client launches driven with xdotool), with the deliberately broken test addons in `p3/guardtest/` (constructor throws,
server tick throws, split package with Neo Tinkers', invalid mod id).


## 8. Slime Knights' Mantle next to Neo Mantle (#40)

Neo Mantle and Slime Knights' official Mantle are both the mod `mantle`, in the package `slimeknights.mantle`, with
their content in the `mantle` namespace. NeoForge keeps only the one with the higher version (Neo Mantle), so a native
1.21.1 mod built against official Mantle, such as Ceramics, crashed with a missing Mantle class. Neo Tinkers' only
ever uses Neo Mantle.

When the mods folder has both Mantles, the shell (`shell/OfficialMantle`, candidate phase, before the legacy addon scan)
moves official Mantle out of the way:

- **Which jars**: the official Mantle jar (mod id `mantle`, not Neo Mantle: Neo Mantle's display name is "Neo Mantle"
  and its version carries the fork number `-vNN`), and every native mod whose `neoforge.mods.toml` names `mantle` as a
  dependency, does not require `tconstruct` (Tinkers addons belong to Neo Mantle), and accepts the installed official
  version (a mod built for Neo Mantle asks for a Neo Mantle version). Legacy 1.20.1 addons are never touched.
- **What changes** (`shell/MantleRelocator`, pure): the package becomes `slimeknights.mantle_official` and the mod id
  and namespace `mantle_official`. Class files are rewritten in the constant pool only, so class names, descriptors,
  annotations (`@Mod`, `@EventBusSubscriber`) and string constants (`"mantle"`, `"mantle:x"`, `"mantle/fluid_texture"`)
  move together and the rest of each class stays byte for byte. Resources follow: `assets/mantle` and `data/mantle`,
  the `mantle/` loader folders in every namespace (`assets/ceramics/mantle/model/...`), `mantle:` IDs in JSON, and the
  dependency in `neoforge.mods.toml`. Lang files keep every key and get a `.mantle_official.` copy of each `.mantle.`
  key, for names made from registry IDs. Signature files are dropped.
- **How it loads**: the rewritten jars are cached in `.cache/legacybridge/official-mantle/<hash>/` (key: jar SHA-256
  and the relocator version), added as normal mod files, and the originals are marked located so ModsFolderLocator
  skips them. Both Mantles then load side by side with separate classes, registries, payloads, configs
  (`mantle_official-*.toml`), commands and data folders, so neither reads the other's files.
- **Fallbacks**: if official Mantle cannot be rewritten nothing is taken over and NeoForge behaves as before, with a
  warning. A mod that cannot be rewritten is left out with a warning instead of loading against Neo Mantle, where it
  would crash. Without Neo Mantle in the mods folder nothing happens. `official_mantle = false` in
  `config/neotinkers-bridge.toml` turns it off; it does not depend on `enabled`, because official Mantle is not a
  legacy addon.

Limits: worlds made with official Mantle before keep its content under `mantle:` and lose it (the IDs are now
`mantle_official:`); a mod that uses official Mantle without declaring the dependency, or that bundles it as
jar-in-jar, is not detected.

Tests: `OfficialMantleTest` (add `-PofficialMantleJars=DIR` to also rewrite real jars and check every class), and the
#40 runs: sandboxed server and client with Neo Tinkers', Neo Mantle v1.28, Mantle 1.12.35 and Ceramics 1.9.0.
