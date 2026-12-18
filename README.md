![Neo Tinkers'](.github/images/banner.png)

[![Join the Neo Tinkers' Discord!](https://img.shields.io/badge/Join_the_Neo_Tinkers%27_Discord!-5865F2?style=for-the-badge&logo=discord&logoColor=white)](https://discord.gg/PTPBSCHBfZ)

# Neo Tinkers'

**Neo Tinkers'** is a faithful 1:1 **Minecraft NeoForge** version of **Tinkers' Construct 3**. It is an actively maintained project that always follows the latest Tinkers' Construct 3 release and keeps it up-to-date with the latest Minecraft versions!

Full content credit for the mod goes to SlimeKnights. I take no credit for any of the original work. This project is in no way endorsed by or affiliated with SlimeKnights.

**Requires [Neo Mantle](https://github.com/vancevoj/neomantle)**: the port of Mantle, a dependency mod. Install it alongside this one.

## 1.21.1 Experimental

Fundamentally new technology for Neo Tinkers', such as a compatibility layer that runs older Forge 1.20.1 Tinkers' Construct addons. This is the least stable version of Neo Tinkers': make backups of your worlds routinely while you use it.

If an addon breaks, Neo Tinkers' keeps working:

- An addon that crashes the game is switched off on the next start; Neo Tinkers' and your other addons start without it. The warning screen says which one and why. It is tried again when the addon, Neo Tinkers' or NeoForge is updated (or delete `.cache/legacybridge/quarantine.toml`).
- A world that has blocks or items from an addon that is not loaded is backed up to `backups/neotinkers-bridge/` before it opens.
- An addon that cannot load is left out with a warning instead of stopping the game.
- `-Dneotinkers.bridge=false` (or `enabled = false` in `config/neotinkers-bridge.toml`) starts plain Neo Tinkers' without any 1.20.1 addon.

### Tested 1.20.1 addons

Drop the original Forge 1.20.1 jar into `mods` next to Neo Tinkers'. These were tested on a server and a client with this build:

| Addon | Version tested | Notes |
|---|---|---|
| Casual Tinkering | 1.6.1 | needs [JSON Things](https://github.com/gigaherz/JsonThings) for 1.21.1 (0.13.7 or newer) |
| Construct's Casting | 2.2.5 | needs Iron's Spells 'n Spellbooks for 1.21.1 (3.16.4) with Curios and GeckoLib; its wands, staves and spellbooks cast, an imbued tool takes a spell at the Arcane Anvil, its spellbooks inscribe at the Inscription Table, its Freeze and Invert spells and its slime school work, ringbearer adds ring slots; Iron's Spells for 1.21.1 replaced arcane debris with mithril ore, so its arcane salvage melting takes mithril ore; Minecraft warns once about experimental settings when a world gets Iron's Spells' dimension, as without Neo Tinkers' |
| Dream Tinker | 2.2.9.1 | needs EsotericismTinker, so like it only in singleplayer (a dedicated server does not start, as on Forge); its parts for Malum, Eidolon, Goety, Ars Nouveau and Curios need those mods |
| Engineers' Materials | 1.1.1 | needs Create for 1.21.1 (6.0.10 or newer) |
| Epic Fight Tinker Compat | 20.2.10 | needs Epic Fight for 1.21.1 (21.17.3.1); Tinkers tools get Epic Fight weapon styles, movesets and innate skills, and its moveset modifiers and Arrow Tempest work; works together with Epic Tinkers Armor Fix; its extra jump for Phantom Ascent and its held item hint for other Epic Fight addons are off, Epic Fight for 1.21.1 changed them; its moveset modifiers for other Epic Fight addons need those addons, as on Forge |
| Epic Tinkers Armor Fix | 20.0.0 | needs Epic Fight for 1.21.1 |
| EsotericismTinker | 1.6 | singleplayer only: a dedicated server with it does not start, as on Forge (its network code loads a client class) |
| EtSTLib | 3.0.0-beta.20 | library for Tinkers' Advanced and Sakura Tinker; its Mekanism, Applied Energistics and Redstone Arsenal parts need those mods |
| Extended Tinker | 2.3.0 | its golem and dog armor need Modular Golems for 1.21.1 (3.2.2, with L2 Library 3.0.11) and go on its golems and dogs; with Ice and Fire: Community Edition (the Ice and Fire for 1.21.1) its Tinkers dragon armor goes on tamed dragons, is drawn by its material and wears down when the dragon is hurt, its dragon armor cores come from the dragon forge and its Tinkers horse armor fits hippocampi; recipes for the mods that are not installed fail, as on Forge |
| Fix TConstruct Pickaxe | 0.1.1 | |
| Long Time No Sword | 1.2.1 | |
| Maid's Construct | 1.0.1 | needs Touhou Little Maid for 1.21.1 |
| MantleJS | 0.1-alpha.3 | singleplayer only: a dedicated server with it does not start, as on Forge (it builds its books, which are client classes, whenever server data loads); needs KubeJS 2101.7.2 or newer, Rhino and Architectury for 1.21.1 |
| Metallic Tinkering | 1.5.0 | needs JSON Things for 1.21.1 (0.13.7 or newer) |
| Random Tinkers Tweaks | 0.0.4 | |
| Sakura Tinker | 1.3.9.2 | needs EtSTLib and Curios for 1.21.1; its halo items, shaders and own render effects draw as on Forge; its parts for Iron's Spells, Goety, Botania, Twilight Forest and other mods need those mods (their recipes fail without them, as on Forge); its slaughter item has no texture or name, as on Forge; a dedicated server with it does not exit by itself after stopping (its timer), as on Forge |
| Shogun's Construct | 0.5.0 | needs JSON Things for 1.21.1 (0.13.7 or newer); the rogue bow and the cloth material look are broken, as on Forge |
| Stupendous Smeltery Accelerator | 1.0.1 | |
| TCIntegrations | 2.0.26.0 | its Ice and Fire part stays off next to Ice and Fire: Community Edition (the Ice and Fire for 1.21.1), as on Forge |
| TCompat | 1.2.2 | rose gold stays hidden without Embers, as on Forge |
| TConJEI | 1.6.1 | needs JEI for 1.21.1 |
| TConstruct Armor Extension | 1.4.7 | needs Formula Loader for 1.21.1 (3.0.6 or newer); its built-in Cataclysm materials pack logs missing tag errors without L_Ender's Cataclysm, as on Forge (`load_materials` in its config turns it off) |
| The Joy of Tinkering | 1.0.0 | |
| Tinker Transplant | 2.0.1 | one salvage recipe is broken, as on Forge |
| Tinkers' Ad Astra | 1.0.4 | needs Ad Astra for 1.21.1 |
| Tinkers' Advanced | 3.0.0-beta.5 | needs EtSTLib; also sold as Tinkers' Advanced-Core (the same mod and file) |
| Tinkers' Advanced-Materials | 3.0.0-beta.3 | needs Tinkers' Advanced and EtSTLib; its Mekanism, Thermal and Industrial Foregoing fluids register only with those mods, so their recipes and bucket models fail without them, as on Forge |
| Tinkers' Analyzer | 0.1 alpha 1 | |
| Tinkers' Aquaculture | 1.0.0 | needs Aquaculture 2 and JSON Things for 1.21.1 |
| Tinker and Better Combat | 0.14 | |
| Tinkers' Battle Spades | 1.3.5 | needs JSON Things for 1.21.1 (0.13.7 or newer) |
| Tinkers' Bounce Pad | 1.5.0 | |
| Tinkers' Compatibility | 2.1.0 | works with Curios, L_Ender's Cataclysm, Quark and Ice and Fire: Community Edition (the Ice and Fire for 1.21.1) too; with Malum installed it is skipped, Malum's 1.21.1 version changed too much. Its myrmex chitin materials need Ice and Fire's myrmex, which Community Edition removed. Its parts for other mods need those mods, and some of its recipes for mods that are not installed fail, as on Forge. Uses the same mod id as TCompat, so only one of the two can be installed, as on Forge |
| Tinkers' Create Diving Modifiers | 0.0.1 | needs Create for 1.21.1 |
| Tinkers' Delight (Cxxxxxlt) | 2.0.3 | needs Farmer's Delight for 1.21.1; Create adds its filling recipes; three recipes name items the addon never adds, as on Forge |
| Tinkers' Delight (NoCube) | 1.2.0 | Farmer's Delight for 1.21.1 adds its cooking and cutting recipes |
| Tinkers' Devotion | 1.4.1 | its Tinkers tool trades and its tinker_material recipe ingredient (for data packs) work |
| Tinkers' Enchanting | 0.2 | |
| Tinker's Fuels EMI Support | 1.0.0 | needs EMI for 1.21.1 |
| Tinkers' Gears | 0.4.1 | needs Create for 1.21.1 |
| Tinkers Golem | 1.0.2 | needs Modular Golems for 1.21.1 (3.2.2) and L2 Library 3.0.11 (beta); its golem parts cast at Tinkers' casting blocks, its metal golem armor is built at the Tinker's Anvil, its slime golems assemble and fight; Extended Tinker's golem and dog armor work on the same golems; slime golem names show a raw text key and its own dog golem armor has no recipe, as on Forge |
| Tinkers Innovation | 1.20.1-3.0.0 | its L2 Complements, L2 Hostility and Ice and Fire parts need those mods (for Ice and Fire, Ice and Fire: Community Edition); one material redirects to rose gold, which TCompat turns off without Embers, as on Forge |
| Tinkers' Jewelry | 1.1.0 | needs Apothic Attributes and Curios for 1.21.1; its rings are worn in Curios ring slots and their gems apply (flight, mining speed, armor pierce, fortune and silk touch in loot...); its hematite gem needs Tinkers' Things, as on Forge |
| Tinkers' Katanas | 1.6.0 | needs JSON Things for 1.21.1 (0.13.7 or newer) |
| Tinker's Kitchen | 1.0.0 | needs Farmer's Delight for 1.21.1; three soup recipes name items the addon never adds, as on Forge |
| Tinkers' Levelling Addon | 1.5.0 | tools level once they have the Improvable ability |
| Tinkers Mossy Modifier | 1.0.0 | |
| Tinker's Newlife | 1.0.1.29 | singleplayer only: a dedicated server with it does not start, as on Forge (its network code loads a client class); needs GeckoLib and Curios for 1.21.1; a world with it warns once about experimental settings because it adds two dimensions, as on Forge; its Ice and Fire fluids need Ice and Fire, and two of its material recipes fail, as on Forge (they name fluid blocks, which have no item) |
| Tinkers Oreganized | 1.2.0 | needs Oreganized for 1.21.1; its Modular Golems molten lead tweak is missing (Oreganized moved that block) |
| Tinkers' Planner (Reborn) | 1.8.0 | replaces [Neo Planner](https://github.com/vancevoj/neoplanner), which is no longer supported |
| Tinkers' Platinum & Tungsten | 1.1.0 | |
| Tinkers' Ponder | 1.2 | client only; needs Create for 1.21.1 (it brings Ponder) |
| Tinkers' Rapier | 1.0.1 | |
| Tinkers Reforged | 2.20.0.7 | needs JEI for 1.21.1 |
| Tinkers Reposession | 1.1 | |
| Tinkers' Spellbooks | 1.0.0 | needs Iron's Spells 'n Spellbooks for 1.21.1 (3.16.4) with Curios and GeckoLib; its spellbooks and staves inscribe at the Inscription Table, imbue at the Arcane Anvil, cast, and go on lecterns; Iron's Spells for 1.21.1 replaced arcane salvage with mithril, so its Archmage Insight recipe takes a mithril ingot; Minecraft warns once about experimental settings when a world gets Iron's Spells' dimension, as without Neo Tinkers' |
| Tinkers' Things | 1.3.4 | needs JSON Things for 1.21.1 (0.13.7 or newer) |
| Tinkers' Thinking | 0.2.4 | |
| Tinker's Tool Leveling | 1.3.0 | |
| Tinkers' Tools | 1.3.0 | needs JSON Things for 1.21.1 (0.13.7 or newer) |
| Tinkers' Unexplored | 1.0.0 | needs Regions Unexplored for 1.21.1; its mauve wood uses Regions Unexplored's wisteria wood (mauve was renamed); its blackstone cluster recipe is missing (Regions Unexplored 1.21.1 removed the blackstone cluster) |
| Tinkers' Useful Items | 1.3.0b | needs JSON Things (0.13.7 or newer) and JSON More (1.2.7b) for 1.21.1; Qikas TconLib, bundled inside it, runs with it |
| Tinkers' Weaponry | 0.0.6 | |
| Tinkers' Wood | 1.0.0 | |
| TinkerSurvival | 5.0.0.7 | needs Survivalist Essentials for 1.21.1; its modpack book uses Patchouli |

## Download

Get **both** Neo Tinkers' and Neo Mantle for the same Minecraft version.

- **GitHub:** [Neo Tinkers' releases](https://github.com/vancevoj/neotinkers/releases/) and [Neo Mantle releases](https://github.com/vancevoj/neomantle/releases/)
- **CurseForge:** [Neo Tinkers'](https://www.curseforge.com/minecraft/mc-mods/neotinkers) and [Neo Mantle](https://www.curseforge.com/minecraft/mc-mods/neomantle)

## License

Neo Tinkers' is a port of [Tinkers' Construct](https://github.com/SlimeKnights/TinkersConstruct) by SlimeKnights and is released under the same MIT License as the original. See [LICENSE](LICENSE) for the full text.

Copyright (c) 2022 SlimeKnights\
Copyright (c) 2026 vancevoj / Neo Tinkers'
