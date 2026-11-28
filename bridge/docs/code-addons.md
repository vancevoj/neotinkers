# Running Forge 1.20.1 code addons (bridge P3)

Status: experimental, `1.21.1-experimental` branch only.

P2 loads data-only addons. P3 adds addons with Java code: the bridge rewrites their
classes so they run against NeoForge 21.1, Minecraft 1.21.1 and Neo Tinkers, and adds a
small runtime library (the "legacy runtime") that re-creates the Forge 1.20.1 pieces
NeoForge removed.

## 1. Pipeline, per addon jar

| # | Step | Where |
|---|------|-------|
| 1 | Read jar, mods.toml, mixin configs, access transformer, nested jars | `translator/jar` (P1) |
| 2 | SRG to Mojang 1.20.1 names in classes, refmaps and the AT | `translator/remap` (P1) |
| 3 | Legacy rewrite: member rules, override bridges, constructor factories, annotation fixes | `translator/legacy` |
| 4 | Type renames: Forge to NeoForge, Forge to legacy runtime, Minecraft class renames | `translator/legacy` |
| 5 | neoforge.mods.toml (mods, deps, mixins, AT), data JSON rewrite | `translator/meta`, `translator/data` (P2) |
| 6 | Verify every reference against the real 1.21.1 classpath plus the runtime | `translator/verify` (P1) |

Step 6 decides the support level: an addon with unresolved references on code that runs
is switched off with the reason in its report (`.cache/legacybridge/reports/<jar>.txt`).

## 2. The rule file

All rewrite knowledge lives in one readable text file:
`translator/src/main/resources/neotinkers/bridge/legacy-rules.txt`.
Names are Mojang 1.20.1 names (after step 2) with Forge types as the addon has them.

```
# type renames, a trailing / means a package prefix
type  net/minecraftforge/eventbus/api/            net/neoforged/bus/api/
# field or method rename, the descriptor keeps its shape
field net/minecraft/world/entity/ai/attributes/AttributeModifier$Operation ADDITION  ADD_VALUE
method net/minecraft/world/entity/Entity setSecondsOnFire (I)V  ->  static neotinkers/legacy/mc/LegacyEntity setSecondsOnFire
# call or field read replaced by a static helper; the receiver becomes the first argument
static net/minecraft/world/item/ItemStack getTag ()Lnet/minecraft/nbt/CompoundTag;  neotinkers/legacy/mc/LegacyItemStack getTag
# constructor replaced by a static factory (the NEW/DUP pair is removed)
new   net/minecraft/resources/ResourceLocation (Ljava/lang/String;Ljava/lang/String;)V  net/minecraft/resources/ResourceLocation fromNamespaceAndPath
# override bridge: an addon method with the old signature also gets the new one
override net/minecraft/world/item/Item appendHoverText <old desc> <new desc> <converters>
```

Rules match the call owner or any of its supertypes, so `player.hasEffect(effect)` with
owner `ServerPlayer` hits a rule written for `LivingEntity`.

## 3. Legacy runtime

A NeoForge mod (`neotinkers_legacy`, `bridge/runtime`) inside the engine jar. The engine
extracts it into the cache and adds it to the game only when a code addon loads.

| Package | What |
|---------|------|
| `neotinkers.legacy.forge.*` | Forge 1.20.1 API with no NeoForge twin, rebuilt on NeoForge: `FMLJavaModLoadingContext`, `SimpleChannel`/`NetworkEvent`, `TickEvent`, `LazyOptional`, `RegistryObject` helpers |
| `neotinkers.legacy.mc.*` | Static helpers for Minecraft calls that changed (NBT tags over `CUSTOM_DATA`, `Holder` wrapping for effects and attributes, attribute modifier ids from UUIDs) |
| `neotinkers.legacy.tinkers.*` | Shims for the few Tinkers and Mantle API changes |
| `neotinkers.legacy.events.*` | Event pumps: listen to the NeoForge event and post the Forge-shaped legacy event |

Forge packages are relocated to `neotinkers.legacy.forge` instead of being recreated
under `net.minecraftforge`, so the runtime never clashes with other compatibility mods.

## 4. What is out of scope

* Addons that need another Forge 1.20.1 mod (Create, Curios, JEI API...).
* Mixins into Minecraft or Forge code whose bodies changed: the verifier switches those
  addons off. Mixins into Neo Tinkers and Neo Mantle are checked and allowed.
* Capabilities are partly emulated (`LazyOptional` over data attachments); anything the
  verifier cannot resolve switches the addon off.

## 5. Testing

Every addon is only ever run inside a bubblewrap sandbox with no network, on a headless
server or client (`_sync/legacy-addons/p3` harness). Per addon: server boot, client join,
a probe that exercises its content (items, modifiers, a tool built with them), and a short
manual checklist.
