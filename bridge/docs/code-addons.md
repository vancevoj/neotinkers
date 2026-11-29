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
* `@Shadow` members follow the rename rules, with their uses inside the mixin.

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
| `neotinkers.legacy.tinkers.*` | The few Tinkers and Mantle API changes (entity modifier data capability, tool capability provider, Mantle registers) |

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
