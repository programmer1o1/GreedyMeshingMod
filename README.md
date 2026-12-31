# Greedy Meshing

A client-side Fabric mod that optimizes chunk rendering by merging adjacent identical block faces into larger quads using greedy meshing. This reduces the number of quads the GPU needs to render, improving frame rates in areas with large flat surfaces of the same block.

## How It Works

Instead of rendering each block face as a separate quad, Greedy Meshing scans each chunk section and merges eligible faces into larger combined quads. Only opaque, full-cube blocks with no block entities are eligible. Custom GLSL shaders reconstruct per-block UVs at render time so textures tile correctly across merged faces.

## Features

- Automatic merging of identical opaque block faces
- Custom terrain shaders for correct texture tiling
- **Aggressive Greedy (Absolute)** option. It merges across ambient-occlusion
  boundaries for even fewer quads, at the cost of slightly coarser lighting
- Sodium compatible
- VulkanMod compatible (1.21-1.21.5, 1.21.9-1.21.11, 26.1-26.1.2. 1.21.6-1.21.8 not available, VulkanMod was never released for those)
- Works with Minecraft's own Vulkan rendering backend (26.2 and newer), with or without Sodium
- F3 debug overlay showing quad reduction stats
- Debug wireframe overlay (configurable via Mod Menu)
- Split-screen comparison mode (greedy vs vanilla)

> **Note:** This mod is experimental. Some mods that modify chunk rendering or terrain shaders may be incompatible. If you experience visual glitches or crashes, try disabling Greedy Meshing in the config (`config/greedy_meshing.json` or via Mod Menu) to confirm it's the cause.
>
> **Shader packs** (Iris/OptiFine) are not fully supported. When a shader pack is active, the mod falls back to face-culling-only mode (no quad merging) since shader packs replace the terrain shaders that greedy meshing relies on.
>
> **Lighting** on large merged faces (especially on superflat) may look slightly different from vanilla. Merged quads have fewer vertices for the GPU to interpolate light between, so torch light and shadows can appear less smooth across large flat surfaces. This is an inherent tradeoff of greedy meshing.

## Supported Versions

| Minecraft | Loader | Status |
|-----------|--------|--------|
| 1.21 - 1.21.11 | Fabric | Supported |
| 26.1 - 26.4.1 | Fabric | Supported |
| Any | NeoForge (via Sinytra Connector) | Not officially supported |

Built with [Stonecutter](https://github.com/stonecutter-versioning/stonecutter) for multi-version support.

> **NeoForge via Sinytra Connector:** this is a Fabric-only mod. Running it under Connector may work, but Connector's Fabric-on-NeoForge translation is known to be inconsistent with mixins that target another mod's internals (such as this mod's Sodium integration), so behavior there isn't guaranteed. Sodium's own resource-pack scanner warning about replaced terrain shaders is expected and harmless on any loader: the actual Sodium UV fix is applied via a mixin into Sodium's in-memory shader source, not through the replaced vanilla shader files.

## Dependencies

- **Required:** [Fabric API](https://modrinth.com/mod/fabric-api)
- **Optional:** [Cloth Config](https://modrinth.com/mod/cloth-config) + [Mod Menu](https://modrinth.com/mod/modmenu) (for in-game config screen), [Sodium](https://modrinth.com/mod/sodium) (compatible), [VulkanMod](https://modrinth.com/mod/vulkanmod) (compatible, see Features above for exact version coverage)

## Installation

1. Install [Fabric Loader](https://fabricmc.net/)
2. Download the jar for your Minecraft version from [Modrinth](https://modrinth.com/mod/greedy-meshing) or [GitHub Releases](https://github.com/programmer1o1/GreedyMeshingMod/releases)
3. Place the jar in your `mods/` folder along with Fabric API and Cloth Config

## Configuration

Open the config screen via Mod Menu, or edit `config/greedy_meshing.json`:

- **Enabled** - Toggle greedy meshing on/off
- **Aggressive Greedy (Absolute)** - Merge across ambient-occlusion boundaries for the largest possible quads (off by default)
- **Merge CTM Blocks** - Also merge blocks covered by a resource pack's connected/random-texture rules (e.g. overlay packs), losing their per-block effect (off by default; already applied beyond Min Merge Distance when that is set)
- **Min Merge Distance** - Render sections within this many chunks of the player per-block instead of merged (0 = always merge)
- **Debug Wireframe** - Show merged quad outlines
- **Debug Comparison** - Split-screen greedy vs vanilla view
- **Mesh Opacity** - Wireframe overlay opacity

## Benchmarking

Run `/greedybench [rounds]` in-game (defaults to 5 rounds: 1 warmup + 4 measured) to measure per-section greedy build latency (`avg`, `p50`, `p95`, `p99`, `max`), wall-clock rebuild time, quad/vertex reduction, estimated VRAM saved, and settled FPS.

- `/greedybench cancel` - Stop an active benchmark
- `/greedybench copy` - Copy the last Markdown report to the clipboard
- `/greedybench report` - Reprint the copy prompt for the last report

Reports are automatically saved as both Markdown and JSON under `<gameDir>/greedy_meshing_bench/`.

### Sample Benchmark Results (Minecraft 26.3, RD 16, macOS 10-core)

Build time is the per-section average for each round, then the median across the measured rounds.

| Scene | Backend | Mode | Build Time / Section | Quad Reduction | Saved Verts (est.) | Settled FPS |
|---|---|---|---:|---:|---:|---:|
| Test gallery (~924 sections) | Sodium (GL) | Default | 0.085 ms *(previous build: 0.207 to 0.242 ms)* | -96.1% (478k → 18.7k) | -1.84M (~56.1 MiB) | 193 FPS |
| Test gallery (~922 sections) | Sodium (Vulkan) | Default | 0.078 and 0.362 ms (two runs) | -95.9% (478k → 19.5k) | -1.83M (~55.9 MiB) | 119 and 212 FPS |
| Test gallery (~922 sections) | Sodium (Vulkan) | Aggressive | 0.116 ms | -97.7% (478k → 10.9k) | -1.87M (~57.0 MiB) | 196 FPS |
| Test gallery (~338 sections) | Vanilla (Vulkan) | Default | 0.305 ms *(0.6.3: 0.518 ms)* | -91.0% (178k → 16.0k) | -646k (~19.7 MiB) | 297 FPS |
| Survival world (~2,630 sections) | Sodium (GL) | Default | 0.246 ms | -20.9% (914k → 723k) | -744k (~22.7 MiB) | 79 FPS |
| Survival world (~2,680 sections) | Sodium (GL) | Aggressive | 0.287 ms | -51.3% (933k → 455k) | -1.85M (~56.3 MiB) | 65 FPS |
| Survival world (~2,620 sections) | Sodium (Vulkan) | Default | 1.665 ms | -20.9% (911k → 721k) | -738k (~22.5 MiB) | 101 FPS |
| Survival world (~2,605 sections) | Sodium (Vulkan) | Aggressive | 0.911 ms | -51.3% (905k → 441k) | -1.83M (~55.9 MiB) | 99 FPS |

How to read these numbers:

- They come from development builds on one machine. Timings vary a lot between runs, so treat small differences as noise. The Vanilla row and the two survival Sodium (GL) rows are the middle result of three completed runs each.
- Build time covers only the greedy meshing step, not the whole chunk build.
- Quad reduction counts only faces the mod can merge, not all terrain.
- Saved memory assumes the vanilla vertex size. Sodium's vertices are smaller, so its real saving is lower.
- The FPS column was recorded with the mod enabled, so it does not show a gain by itself. See the comparison below.

#### FPS with the mod on and off

Sodium (Vulkan), default mode, switching the mod on and off three times at one spot. Each figure is the average of 4 to 5 readings.

| Scene | Mod on | Mod off | Result |
|---|---|---|---|
| Superflat test world (-95.5% quads) | 347, 307, 278 FPS | 286, 251, 234 FPS | About 15% faster with the mod |
| Survival birch forest (-20.6% quads) | 185, 139, 122 FPS | 168, 116, 124 FPS | No measurable difference |

FPS fell during both tests, probably from heat, so the 15% compares each reading with the ones just before and after it.

Both tests used RGSS texture filtering. Merged faces skip RGSS, which is cheaper per pixel, so part of the 15% may come from that rather than from having fewer quads.

## Building from Source

```bash
git clone https://github.com/programmer1o1/GreedyMeshingMod.git
cd GreedyMeshingMod
./gradlew build
```

Jars are output to `versions/<version>/build/libs/`.

## License

[MIT](LICENSE)
