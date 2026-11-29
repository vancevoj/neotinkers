# Addon support roadmap (1.21.1 experimental)

Goal: every Forge 1.20.1 Tinkers' Construct addon whose own code can be translated runs on Neo Tinkers' 1.21.1,
and every addon that cannot run says exactly why (usually: it needs another mod, for Minecraft 1.21.1).

## TL;DR

| Group (78 downloaded addons, scan of v1.35-exp.2) | Count | What it takes |
|---|---|---|
| Tested working | 24 | keep them working: regression run every build |
| Scan clean, not tested | 12 | install the 1.21.1 version of the mod they need, test (wave A) |
| 1 to 5 issues | 13 | a few rules or runtime helpers each (wave B) |
| 6 to 30 issues | 18 | the shared rules of wave C, then per addon fixes (wave D) |
| Over 30 issues | 12 | big content addons and their libraries, one at a time (wave E) |

Biggest downloads still missing: Tinkers' Delight (330k, needs Farmer's Delight), EtSTLib + Tinkers' Advanced (315k + 290k),
Tinkers' Things (281k, JSON Things), TConJEI (254k), Construct's Casting (234k, Iron's Spells), Tinkers' Compatibility (195k), TiCEX (131k).

## Progress
| Step | Result |
|---|---|
| Wave A (v1.35-exp.3) | 10 of 12 run; AutoFish for Tic and Tinkers' Useful Items need mods with no 1.21.1 version |
| Wave B (v1.35-exp.3) | 5 of 13 run (TConJEI, Bounce Pad, Tinkers' Delight by NoCube, Tinker's Kitchen, Tinkers' Ponder); the rest need mods with no usable 1.21.1 version and say so |
| C2 (v1.35-exp.3) | addon data loads after Neo Tinkers', replacements win as on Forge |
| Wave C (v1.35-exp.4) | about 150 shared 1.20.1 APIs (recipe API, conditions, loot, damage events, fluids, arrows, particles, Tinkers hooks, Create and Farmer's Delight, custom registries, vibrations, worldgen types); full scan 1515 -> 573 problems, 47 of 76 addons clean |
| Wave E start (v1.35-exp.4) | EtSTLib, Tinkers' Advanced, Tinkers' Advanced-Materials run: dependency-ordered translation, Forge-style subscribers, `samret` lambdas |
| Wave D start (v1.35-exp.4) | Tinkers Innovation and Tinkers' Compatibility run; Tinkers' Devotion needs a runtime datapack translator (it writes 1.20.1 recipes at run time) and custom ingredients |
| v1.35-exp.5 | Tinker's Planner Reborn opens without closing the game: `unfinal` rule (overrides of methods 1.21.1 made final, AbstractWidget.render) and `supercall` rule (legacy super.render reaching Screen.render skips the 1.21.1 blur); the scan reports OVERRIDES_FINAL (Sakura Tinker shader uniforms and Tinker's Newlife getDimensions still open) |
| Wave D/E continued (v1.35-exp.5) | EsotericismTinker, Dream Tinker, TConstruct Armor Extension, Maid's Construct and TinkerSurvival run (about 60 more APIs, `supercall`, runtime access transformer, mixin overload choice, legacy equipment slots); skip list per Vance: only official stable dependency versions; big dependency mappings wait for his decision (Iron's Spells, Epic Fight, Create recipes, KubeJS, GTCEu, Modular Golems/L2); big vanilla ones noted (ArmorMaterial for Extended Tinker, rendering for Sakura Tinker) |
| v37-exp.1 (first build on v37) | Extended Tinker runs: 1.20.1 `ArmorMaterial` (interface) and `ArmorMaterials` become a runtime interface with helpers that also answer for 1.21.1 records and Tinkers' armor materials; `HorseArmorItem` is an `AnimalArmorItem`; mixin shadows of now inherited or removed members are dropped |
| Tested | 52 addons (exp.6 adds Extended Tinker); was 51 (exp.5 adds EsotericismTinker, Dream Tinker, TConstruct Armor Extension, Maid's Construct, TinkerSurvival); was 46 (Tinkers' Delight by Cxxxxxlt, Tinkers' Compatibility, Tinkers' Gears, Tinkers Innovation and the Tinkers' Advanced family new in exp.4) |

Found on the way and fixed for every addon: missing members of other installed mods are skipped instead of crashing,
field type changes in other mods (RegistryObject to DeferredBlock) are bridged, recipe lists hand out recipes again,
members NeoForge's access transformer opens count as public, client only addons skip on servers, duplicate creative tab
entries of addons are kept once (runtime mixin), new rule kinds `implements` (interface swap) and `implement` (methods
1.21.1 made abstract) and `samret` (lambdas of functional interfaces whose return type changed), helpers can take other
mods' objects reflectively, legacy addons see the translated classes of legacy addons they depend on.

Next: mappings for other mods whose own API changed (Epic Fight, Iron's Spells, Create's recipe API), then wave D/E.

## 1. Waves

### Wave A: clean addons that need another mod (12)
Test each with the Minecraft 1.21.1 NeoForge version of the mod it needs. Nothing to translate; the work is finding the right
dependency version and checking the addon's data against it.

| Addon | Needs (1.21.1 version) |
|---|---|
| Tinkers' Things, Metallic Tinkering, Shogun's Construct | JSON Things |
| Tinkers' Useful Items | JSON Things, JSON More |
| Tinkers' Aquaculture | Aquaculture 2, JSON Things |
| Tinkers' Unexplored | Regions Unexplored |
| Tinkers' Create Diving Modifiers | Create |
| Tinker's Fuels EMI Support | EMI |
| Tinkers' Ad Astra | Ad Astra |
| Tinkers Oreganized | Oreganized |
| AutoFish for Tic | AutoFish |
| Epic Tinkers Armor Fix | Epic Fight |

### Wave B: 1 to 5 issues (13)
TConJEI (JEI), Tinkers' Ponder (Ponder), Tinker's Vein Miner (Vein Mining), TinkerSurvival, Tinkers' Bounce Pad,
Tinkers' Delight (construct-delight), Tinker's Kitchen (Farmer's Delight), Tinkers' Jewelry (Curios, Apothic Attributes),
Thermal Construct (Thermal), Engineers' Materials (Create), JATiCA (JAOPCA), MantleJS (KubeJS), Blood Smeltery (Blood Magic).
Each gets the rules or runtime helpers its remaining references need, then the wave A test.

### Wave C: shared rules (unlock wave D)
The most common missing pieces across all addons, each worth one rule or helper:

| Missing in 1.21.1 | Used by | Plan |
|---|---|---|
| Forge damage events (`LivingAttackEvent`, `LivingDamageEvent` getters/setters) | 8 | map to NeoForge `LivingIncomingDamageEvent` and `LivingDamageEvent.Pre/Post` |
| `ForgeFlowingFluid` and its `Properties`, `Flowing` | 8 | NeoForge `BaseFlowingFluid` |
| 1.20.1 recipe API (`Recipe.matches(Container)`, `getResultItem`, serializer `fromJson/toNetwork`) | 8 | legacy recipe and serializer adapters (codec and stream codec from the old methods) |
| `Ingredient.fromJson/toJson/fromNetwork/toNetwork` | 6 | codec based helpers |
| `ItemStack.getUseDuration()`, `getAttributeModifiers(slot)`, `hasCustomHoverName()` | 6 to 7 | helpers over data components |
| `MobType` and `LivingEntity.getMobType()` | 5 | entity type tags (undead, arthropod, illager, water) |
| `SwordItem`, `AbstractArrow`, `BucketItem` constructors | 5 to 6 | factories with the 1.21.1 constructor |
| `ParticleOptions.Deserializer`, `ParticleType(boolean, Deserializer)` | 4 to 5 | codec particle types |
| Loot data API (`LootDataManager`, `getLootData`, `KILLER_ENTITY`) | 4 to 6 | 1.21.1 loot registries and renamed params |
| Forge SPI (`IModFileInfo`, `IModFile`, `getModFileById`) | 5 | FML 4 equivalents |
| `TierSortingRegistry.registerTier`, conditions (`OrCondition`, `CraftingHelper.register`) | 5 | runtime registry and codec conditions |
| `IEntityAdditionalSpawnData`, `PlayMessages.SpawnEntity` | 4 to 5 | NeoForge `IEntityWithComplexSpawn` |
| Tinkers: `EnchantmentModifierHook.getEnchantmentLevel`, tool capability providers, `EntityModifierCapability.CAPABILITY` | 4 to 7 | Neo Tinkers' API shims |

### Wave D: 6 to 30 issues (18)
After wave C most drop to a handful: Tinkers' Delight (Farmer's Delight), Construct's Casting (Iron's Spells), MaidsConstruct (Touhou Little Maid),
Tinkers' Advanced-Core, Tinkers' Gears (Create), Tinkers Innovation, Armor Extension, Mythic Tinkers (Alex's Caves), Tinkers' Devotion,
Rack It Up, Gregic Tinkering and Greg's Modern Construct (GregTech CEu), Epic Fight Tinker Compat, Mystical Agradditions, Iotic Spellbooks,
Manaita Tinkers. Order: downloads first, then how many references are left.

### Wave E: big content addons (12)
EtSTLib and the Tinkers' Advanced family, Tinkers' Compatibility, TiCEX, Dreamtinker and Esotericism Tinker, Sakura Tinker,
Extended Tinker, Forbidden Tinkers, Tinkers' Golem, Tinkers NewLife, Sweet Magic Tinker. Libraries first (EtSTLib unlocks three).
These mix into Minecraft internals; each gets addon specific patch rules where a generic rule is not enough.

## 2. Addons that need another mod
An addon that needs another mod works when the Minecraft 1.21.1 version of that mod is installed and still offers what the
addon uses. The bridge checks the addon against the installed mod; when it is missing, the player sees which mod and version to
install. For popular dependencies whose API changed (JEI, Curios, Create, Farmer's Delight, Patchouli), mapping rules like the
Minecraft ones are added as addons need them.

## 3. Making sure it works (bug fix assurance)

1. **Never crash the game.** Every reference and every mixin is checked against the real game before an addon loads; an addon
   that would fail is skipped with its reason (strict) or loads without the broken part (lenient).
2. **Test levels.** An addon is listed as tested only after all of: scan clean (T1), dedicated server start with it (T2), client
   joins a world and its items exist and render (T3), its main feature works in a scripted smoke test (T4). Addons with a big
   feature set also get a hands on check (T5).
3. **Regression run every build.** All tested addons together on a sandboxed server and a headless client; the run fails on any
   new error that is not addon data also broken on Forge (those are listed per addon in the README).
4. **Golden scan.** The full scan result of every downloaded addon is kept; a build whose scan gets worse for any addon is not released.
5. **Unit tests per rule.** Every new rule or helper gets a translator test on a small synthetic class.
6. **Player reports.** Bug reports for experimental builds name the addon and version; every fix adds that case to the regression run.
7. **Parity with Forge.** Addons do exactly what they did on Forge, including replacing Tinkers recipes or data.

## 4. Releases
An experimental build (`v37-exp.N`, named after the release it is built on, CurseForge Alpha) after each wave or every few addons, with the README's tested list
updated in the same commit. Wave progress is on the local status page.

## 5. Later
26.3 bridge (the same pipeline with 1.20.1 to 26.3 rules), and a port kit that turns a translated addon into a native NeoForge
1.21.1 project its author can take over.
