package hi.sierra.greedy_meshing.client;

import hi.sierra.greedy_meshing.GreedyConfig;
import hi.sierra.greedy_meshing.GreedyMeshing;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * {@code /greedybench [rounds | cancel | report | copy]}:
 *
 * <p>Rebuilds all loaded chunk sections across multiple rounds, collects per-section build latency
 * percentiles (avg/p50/p95/p99/max), wall-clock rebuild duration, quad/vertex reduction, and settled
 * FPS, then writes both Markdown and JSON reports to {@code <gameDir>/greedy_meshing_bench/} and
 * prints a chat summary with a one-click copy button.</p>
 */
public final class GreedyBench {
    private static final Logger LOGGER = LoggerFactory.getLogger("greedy_meshing");
    /** Ticks with fewer than BURST_THRESHOLD_PER_TICK new sections means the rebuild burst has settled (2 seconds). */
    private static final int QUIET_TICKS = 40;
    /** Background world ticks (leaves, water, daylight) can rebuild 1-3 stray sections/tick indefinitely. */
    private static final long BURST_THRESHOLD_PER_TICK = 4;
    private static final int TIMEOUT_TICKS = 20 * 90;
    private static final double MOVE_WARN_DIST_SQ = 4.0;
    private static final DateTimeFormatter FILE_TS = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final DateTimeFormatter HUMAN_TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static boolean active;
    private static int totalRounds;
    private static int round;
    private static final List<RoundResult> RESULTS = new ArrayList<>();

    private static long lastCount;
    private static int quietTicks;
    private static int elapsedTicks;
    private static long roundStartNanos;
    private static long lastProgressNanos;

    private static double startX;
    private static double startY;
    private static double startZ;
    private static boolean playerMoved;

    private static int fpsSum;
    private static int fpsSamples;
    private static int fpsMin;

    private static String lastMarkdownReport;
    private static Path lastMarkdownPath;

    private GreedyBench() {
    }

    public static void start(Minecraft mc, int rounds) {
        if (mc.level == null || mc.player == null) {
            return;
        }
        if (active) {
            say(mc, "Greedy bench is already running (round " + round + "/" + totalRounds
                    + "). Use /greedybench cancel to stop it.");
            return;
        }
        totalRounds = Math.max(1, Math.min(50, rounds));
        round = 0;
        RESULTS.clear();
        startX = mc.player.getX();
        startY = mc.player.getY();
        startZ = mc.player.getZ();
        playerMoved = false;
        GreedyPerformanceStats.setBenchSamplingEnabled(true);
        say(mc, String.format(Locale.ROOT,
                "Greedy bench: starting %d round(s)%s on %s, stand still...",
                totalRounds,
                totalRounds >= 2 ? " (round 1 = warmup)" : "",
                GreedyRuntimeState.backendName()));
        beginRound(mc);
    }

    public static void cancel(Minecraft mc) {
        if (!active) {
            say(mc, "Greedy bench: no benchmark is currently running.");
            return;
        }
        active = false;
        GreedyPerformanceStats.setBenchSamplingEnabled(false);
        say(mc, "Greedy bench cancelled.");
    }

    public static void copyLastReport(Minecraft mc) {
        if (lastMarkdownReport == null) {
            say(mc, "Greedy bench: no report available yet. Run /greedybench first.");
            return;
        }
        mc.keyboardHandler.setClipboard(lastMarkdownReport);
        say(mc, "Greedy bench: Markdown report copied to clipboard.");
    }

    public static void printLastReport(Minecraft mc) {
        if (lastMarkdownReport == null) {
            say(mc, "Greedy bench: no report available yet. Run /greedybench first.");
            return;
        }
        printCopyPrompt(mc);
    }

    private static void beginRound(Minecraft mc) {
        round++;
        GreedyPerformanceStats.reset();
        active = true;
        lastCount = 0;
        quietTicks = 0;
        elapsedTicks = 0;
        fpsSum = 0;
        fpsSamples = 0;
        fpsMin = Integer.MAX_VALUE;
        roundStartNanos = System.nanoTime();
        lastProgressNanos = roundStartNanos;
        //? if >=26.2 {
        /*if (mc.levelExtractor != null) {
            mc.levelExtractor.allChanged();
        }
        *///?} else {
        if (mc.levelRenderer != null) {
            mc.levelRenderer.allChanged();
        }
        //?}
    }

    public static void tick(Minecraft mc) {
        if (!active) {
            return;
        }
        if (mc.player == null || mc.level == null) {
            active = false;
            GreedyPerformanceStats.setBenchSamplingEnabled(false);
            return;
        }
        if (!playerMoved) {
            double dx = mc.player.getX() - startX;
            double dy = mc.player.getY() - startY;
            double dz = mc.player.getZ() - startZ;
            if (dx * dx + dy * dy + dz * dz > MOVE_WARN_DIST_SQ) {
                playerMoved = true;
                say(mc, "Greedy bench: movement detected; results may include newly loaded chunks.");
            }
        }

        elapsedTicks++;
        long count = GreedyPerformanceStats.buildCount();
        long delta = count - lastCount;
        lastCount = count;
        if (count > 0 && delta < BURST_THRESHOLD_PER_TICK) {
            quietTicks++;
            int fps = mc.getFps();
            if (fps > 0) {
                fpsSum += fps;
                fpsSamples++;
                if (fps < fpsMin) {
                    fpsMin = fps;
                }
            }
        } else {
            if (delta >= BURST_THRESHOLD_PER_TICK) {
                lastProgressNanos = System.nanoTime();
            }
            quietTicks = 0;
            fpsSum = 0;
            fpsSamples = 0;
            fpsMin = Integer.MAX_VALUE;
        }

        boolean timedOut = elapsedTicks >= TIMEOUT_TICKS;
        if (quietTicks < QUIET_TICKS && !timedOut) {
            return;
        }

        active = false;
        long[] samples = GreedyPerformanceStats.copySortedBuildSamplesNanos();
        GreedyPerformanceStats.Snapshot snap = GreedyPerformanceStats.snapshot();
        double avgMs = GreedyPerformanceStats.buildAverageMillis();
        double p50Ms = percentileMs(samples, 0.50);
        double p95Ms = percentileMs(samples, 0.95);
        double p99Ms = percentileMs(samples, 0.99);
        double maxMs = GreedyPerformanceStats.buildMaxNanos() / 1_000_000.0;
        double wallMs = Math.max(0.0, (lastProgressNanos - roundStartNanos) / 1_000_000.0);
        double avgFps = fpsSamples > 0 ? (double) fpsSum / fpsSamples : 0.0;
        int minFps = fpsSamples > 0 ? fpsMin : 0;

        RoundResult res = new RoundResult(
                round,
                count,
                avgMs,
                p50Ms,
                p95Ms,
                p99Ms,
                maxMs,
                wallMs,
                snap.emittedQuads(),
                snap.vanillaEquivalentQuads(),
                snap.liveSavedVertices(),
                snap.liveApproxBytesSaved(),
                avgFps,
                minFps,
                timedOut
        );
        RESULTS.add(res);

        String tag = (totalRounds >= 2 && round == 1) ? " [warmup]" : "";
        say(mc, String.format(Locale.ROOT,
                "Round %d/%d%s: avg %.3f ms (p50 %.3f, p95 %.3f, max %.2f) | %d sections in %.0f ms | -%.1f%% quads | %.0f FPS%s",
                round, totalRounds, tag,
                res.avgMs, res.p50Ms, res.p95Ms, res.maxMs,
                res.sections, res.wallMs, res.quadReductionPct(), res.avgFps,
                timedOut ? " (timed out)" : ""));

        if (round < totalRounds) {
            beginRound(mc);
        } else {
            GreedyPerformanceStats.setBenchSamplingEnabled(false);
            summarizeAndExport(mc);
        }
    }

    private static void summarizeAndExport(Minecraft mc) {
        // Skip round 1 (JIT warmup) when we have >= 2 rounds.
        int startIdx = RESULTS.size() >= 2 ? 1 : 0;
        int n = RESULTS.size() - startIdx;
        double[] avgs = new double[n];
        double[] p50s = new double[n];
        double[] p95s = new double[n];
        double[] p99s = new double[n];
        double[] walls = new double[n];
        double[] fpsArr = new double[n];
        for (int i = 0; i < n; i++) {
            RoundResult r = RESULTS.get(startIdx + i);
            avgs[i] = r.avgMs;
            p50s[i] = r.p50Ms;
            p95s[i] = r.p95Ms;
            p99s[i] = r.p99Ms;
            walls[i] = r.wallMs;
            fpsArr[i] = r.avgFps;
        }

        double medAvg = median(avgs);
        double meanAvg = mean(avgs);
        double stdAvg = stddev(avgs, meanAvg);
        double minAvg = min(avgs);
        double maxAvg = max(avgs);
        double medP50 = median(p50s);
        double medP95 = median(p95s);
        double medP99 = median(p99s);
        double medWall = median(walls);
        double medFps = median(fpsArr);
        RoundResult last = RESULTS.get(RESULTS.size() - 1);

        say(mc, String.format(Locale.ROOT,
                "Greedy bench done (%s): median %.3f ms (mean %.3f ± %.3f, min %.3f, max %.3f) | p95 %.3f ms, p99 %.3f ms | wall %.0f ms | -%.1f%% quads | %.0f FPS",
                startIdx == 1 ? (n + " measured, excl. warmup") : (n + " round"),
                medAvg, meanAvg, stdAvg, minAvg, maxAvg, medP95, medP99, medWall, last.quadReductionPct(), medFps));

        LocalDateTime now = LocalDateTime.now();
        String md = buildMarkdownReport(mc, now, startIdx, medAvg, meanAvg, stdAvg, minAvg, maxAvg, medP50, medP95, medP99, medWall, medFps, last);
        String json = buildJsonReport(mc, now, startIdx, medAvg, meanAvg, stdAvg, minAvg, maxAvg, medP50, medP95, medP99, medWall, medFps, last);
        lastMarkdownReport = md;
        lastMarkdownPath = writeReports(mc, now, md, json);
        printCopyPrompt(mc);
    }

    private static void printCopyPrompt(Minecraft mc) {
        if (mc.player == null) {
            return;
        }
        //? if >=1.21.5 {
        /*Style copyStyle = Style.EMPTY
                .withColor(ChatFormatting.GREEN)
                .withUnderlined(true)
                .withClickEvent(new ClickEvent.CopyToClipboard(lastMarkdownReport))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal("Click to copy Markdown benchmark report")));
        *///?} else {
        Style copyStyle = Style.EMPTY
                .withColor(ChatFormatting.GREEN)
                .withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, lastMarkdownReport))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("Click to copy Markdown benchmark report")));
        //?}
        Component msg = Component.literal("Greedy bench report: ")
                .append(Component.literal("[Copy Markdown]").setStyle(copyStyle))
                .append(Component.literal(lastMarkdownPath != null
                        ? " (saved to " + lastMarkdownPath.getFileName() + ", or run /greedybench copy)"
                        : " (run /greedybench copy)"));
        //? if UNOBFUSCATED {
        /*mc.player.sendSystemMessage(msg);
        *///?} else {
        mc.player.displayClientMessage(msg, false);
        //?}
    }

    private static Path writeReports(Minecraft mc, LocalDateTime now, String md, String json) {
        try {
            Path dir = mc.gameDirectory.toPath().resolve("greedy_meshing_bench");
            Files.createDirectories(dir);
            String stamp = FILE_TS.format(now);
            Path mdPath = dir.resolve("bench-" + stamp + ".md");
            Path jsonPath = dir.resolve("bench-" + stamp + ".json");
            Files.writeString(mdPath, md, StandardCharsets.UTF_8);
            Files.writeString(jsonPath, json, StandardCharsets.UTF_8);
            return mdPath;
        } catch (IOException e) {
            LOGGER.warn("Greedy Meshing: failed to write benchmark report files", e);
            return null;
        }
    }

    private static String buildMarkdownReport(
            Minecraft mc, LocalDateTime now, int startIdx,
            double medAvg, double meanAvg, double stdAvg, double minAvg, double maxAvg,
            double medP50, double medP95, double medP99, double medWall, double medFps,
            RoundResult last
    ) {
        StringBuilder sb = new StringBuilder(1024);
        sb.append("### Greedy Meshing Benchmark Report\n\n");
        sb.append("- **Timestamp:** ").append(HUMAN_TS.format(now)).append('\n');
        sb.append("- **Mod Version:** ").append(modVersion(GreedyMeshing.MOD_ID)).append('\n');
        sb.append("- **Minecraft:** ").append(modVersion("minecraft"))
                .append(" | **Backend:** ").append(GreedyRuntimeState.backendName())
                .append(" | **Render Distance:** ").append(mc.options.getEffectiveRenderDistance()).append('\n');
        sb.append("- **System:** ").append(System.getProperty("os.name"))
                .append(" | Java ").append(Runtime.version())
                .append(" | ").append(Runtime.getRuntime().availableProcessors()).append(" cores\n");
        sb.append("- **Config:** enabled=").append(GreedyConfig.enabled())
                .append(", aggressive=").append(GreedyConfig.aggressiveGreedy())
                .append(", minDist=").append(GreedyConfig.minMeshDistance())
                .append(", crackFix=").append(GreedyConfig.gpuCrackFix())
                .append(", water=").append(GreedyConfig.greedyWater())
                .append(", oriented=").append(GreedyConfig.mergeOrientedBlocks())
                .append(", mergeCtm=").append(GreedyConfig.mergeCtmBlocks())
                .append(", smoothLight=").append(GreedyRuntimeState.isSmoothLightingEnabled()).append('\n');
        if (playerMoved) {
            sb.append("- **Warning:** Player moved during benchmark.\n");
        }
        sb.append('\n');
        sb.append("**Summary** (").append(startIdx == 1 ? (RESULTS.size() - 1) + " measured rounds, excl. warmup" : RESULTS.size() + " round").append(")\n\n");
        sb.append("| Metric | Value |\n");
        sb.append("|--------|-------|\n");
        sb.append(String.format(Locale.ROOT, "| Per-section avg (median / mean ± σ) | %.3f ms / %.3f ± %.3f ms (min %.3f, max %.3f) |\n",
                medAvg, meanAvg, stdAvg, minAvg, maxAvg));
        sb.append(String.format(Locale.ROOT, "| Per-section percentiles (p50 / p95 / p99) | %.3f ms / %.3f ms / %.3f ms |\n",
                medP50, medP95, medP99));
        sb.append(String.format(Locale.ROOT, "| Rebuild wall time (median) | %.0f ms (%d sections) |\n",
                medWall, last.sections));
        sb.append(String.format(Locale.ROOT, "| Quad reduction | %d -> %d (-%.1f%%) |\n",
                last.vanillaEquivalentQuads, last.emittedQuads, last.quadReductionPct()));
        sb.append(String.format(Locale.ROOT, "| Saved geometry (loaded) | -%d verts (~%.1f MiB est.) |\n",
                last.savedVertices, last.savedBytesEst / (double) (1L << 20)));
        sb.append(String.format(Locale.ROOT, "| Settled FPS (median) | %.0f FPS |\n\n", medFps));

        sb.append("| Round | Sections | Avg (ms) | p50 (ms) | p95 (ms) | p99 (ms) | Max (ms) | Wall (ms) | Quads Saved | FPS |\n");
        sb.append("|------:|---------:|---------:|---------:|---------:|---------:|---------:|----------:|------------:|----:|\n");
        for (RoundResult r : RESULTS) {
            String rLabel = (RESULTS.size() >= 2 && r.round == 1) ? r.round + " (warmup)" : Integer.toString(r.round);
            sb.append(String.format(Locale.ROOT,
                    "| %s | %d | %.3f | %.3f | %.3f | %.3f | %.2f | %.0f | %.1f%% | %.0f |\n",
                    rLabel, r.sections, r.avgMs, r.p50Ms, r.p95Ms, r.p99Ms, r.maxMs, r.wallMs, r.quadReductionPct(), r.avgFps));
        }
        return sb.toString();
    }

    private static String buildJsonReport(
            Minecraft mc, LocalDateTime now, int startIdx,
            double medAvg, double meanAvg, double stdAvg, double minAvg, double maxAvg,
            double medP50, double medP95, double medP99, double medWall, double medFps,
            RoundResult last
    ) {
        StringBuilder sb = new StringBuilder(1024);
        sb.append("{\n");
        sb.append("  \"timestamp\": \"").append(HUMAN_TS.format(now)).append("\",\n");
        sb.append("  \"modVersion\": \"").append(escapeJson(modVersion(GreedyMeshing.MOD_ID))).append("\",\n");
        sb.append("  \"minecraftVersion\": \"").append(escapeJson(modVersion("minecraft"))).append("\",\n");
        sb.append("  \"backend\": \"").append(escapeJson(GreedyRuntimeState.backendName())).append("\",\n");
        sb.append("  \"renderDistance\": ").append(mc.options.getEffectiveRenderDistance()).append(",\n");
        sb.append("  \"os\": \"").append(escapeJson(System.getProperty("os.name"))).append("\",\n");
        sb.append("  \"java\": \"").append(escapeJson(Runtime.version().toString())).append("\",\n");
        sb.append("  \"cpuCores\": ").append(Runtime.getRuntime().availableProcessors()).append(",\n");
        sb.append("  \"playerMoved\": ").append(playerMoved).append(",\n");
        sb.append("  \"config\": {\n");
        sb.append("    \"enabled\": ").append(GreedyConfig.enabled()).append(",\n");
        sb.append("    \"aggressiveGreedy\": ").append(GreedyConfig.aggressiveGreedy()).append(",\n");
        sb.append("    \"minMeshDistance\": ").append(GreedyConfig.minMeshDistance()).append(",\n");
        sb.append("    \"gpuCrackFix\": ").append(GreedyConfig.gpuCrackFix()).append(",\n");
        sb.append("    \"greedyWater\": ").append(GreedyConfig.greedyWater()).append(",\n");
        sb.append("    \"mergeOrientedBlocks\": ").append(GreedyConfig.mergeOrientedBlocks()).append(",\n");
        sb.append("    \"mergeCtmBlocks\": ").append(GreedyConfig.mergeCtmBlocks()).append(",\n");
        sb.append("    \"smoothLighting\": ").append(GreedyRuntimeState.isSmoothLightingEnabled()).append("\n");
        sb.append("  },\n");
        sb.append("  \"summary\": {\n");
        sb.append("    \"warmupExcluded\": ").append(startIdx == 1).append(",\n");
        sb.append(String.format(Locale.ROOT, "    \"medianAvgMs\": %.4f,\n", medAvg));
        sb.append(String.format(Locale.ROOT, "    \"meanAvgMs\": %.4f,\n", meanAvg));
        sb.append(String.format(Locale.ROOT, "    \"stddevAvgMs\": %.4f,\n", stdAvg));
        sb.append(String.format(Locale.ROOT, "    \"minAvgMs\": %.4f,\n", minAvg));
        sb.append(String.format(Locale.ROOT, "    \"maxAvgMs\": %.4f,\n", maxAvg));
        sb.append(String.format(Locale.ROOT, "    \"medianP50Ms\": %.4f,\n", medP50));
        sb.append(String.format(Locale.ROOT, "    \"medianP95Ms\": %.4f,\n", medP95));
        sb.append(String.format(Locale.ROOT, "    \"medianP99Ms\": %.4f,\n", medP99));
        sb.append(String.format(Locale.ROOT, "    \"medianWallMs\": %.2f,\n", medWall));
        sb.append(String.format(Locale.ROOT, "    \"medianFps\": %.2f,\n", medFps));
        sb.append("    \"emittedQuads\": ").append(last.emittedQuads).append(",\n");
        sb.append("    \"vanillaEquivalentQuads\": ").append(last.vanillaEquivalentQuads).append(",\n");
        sb.append(String.format(Locale.ROOT, "    \"quadReductionPct\": %.2f,\n", last.quadReductionPct()));
        sb.append("    \"savedVertices\": ").append(last.savedVertices).append(",\n");
        sb.append("    \"savedBytesEst\": ").append(last.savedBytesEst).append("\n");
        sb.append("  },\n");
        sb.append("  \"rounds\": [\n");
        for (int i = 0; i < RESULTS.size(); i++) {
            RoundResult r = RESULTS.get(i);
            sb.append(String.format(Locale.ROOT,
                    "    {\"round\": %d, \"sections\": %d, \"avgMs\": %.4f, \"p50Ms\": %.4f, \"p95Ms\": %.4f, \"p99Ms\": %.4f, \"maxMs\": %.4f, \"wallMs\": %.2f, \"emittedQuads\": %d, \"vanillaEquivalentQuads\": %d, \"avgFps\": %.2f, \"minFps\": %d, \"timedOut\": %s}%s\n",
                    r.round, r.sections, r.avgMs, r.p50Ms, r.p95Ms, r.p99Ms, r.maxMs, r.wallMs,
                    r.emittedQuads, r.vanillaEquivalentQuads, r.avgFps, r.minFps, r.timedOut,
                    i + 1 < RESULTS.size() ? "," : ""));
        }
        sb.append("  ]\n");
        sb.append("}\n");
        return sb.toString();
    }

    private static String modVersion(String modId) {
        return FabricLoader.getInstance()
                .getModContainer(modId)
                .map(c -> c.getMetadata().getVersion().getFriendlyString())
                .orElse("unknown");
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static double percentileMs(long[] sortedNanos, double p) {
        if (sortedNanos.length == 0) return 0.0;
        int idx = Math.min(sortedNanos.length - 1, Math.max(0, (int) Math.ceil(p * sortedNanos.length) - 1));
        return sortedNanos[idx] / 1_000_000.0;
    }

    private static double median(double[] values) {
        if (values.length == 0) return 0.0;
        double[] copy = Arrays.copyOf(values, values.length);
        Arrays.sort(copy);
        int mid = copy.length / 2;
        return copy.length % 2 == 1 ? copy[mid] : (copy[mid - 1] + copy[mid]) * 0.5;
    }

    private static double mean(double[] values) {
        if (values.length == 0) return 0.0;
        double sum = 0.0;
        for (double v : values) sum += v;
        return sum / values.length;
    }

    private static double stddev(double[] values, double mean) {
        if (values.length <= 1) return 0.0;
        double sq = 0.0;
        for (double v : values) {
            double d = v - mean;
            sq += d * d;
        }
        return Math.sqrt(sq / (values.length - 1));
    }

    private static double min(double[] values) {
        if (values.length == 0) return 0.0;
        double m = values[0];
        for (double v : values) if (v < m) m = v;
        return m;
    }

    private static double max(double[] values) {
        if (values.length == 0) return 0.0;
        double m = values[0];
        for (double v : values) if (v > m) m = v;
        return m;
    }

    private static void say(Minecraft mc, String text) {
        if (mc.player == null) {
            return;
        }
        //? if UNOBFUSCATED {
        /*mc.player.sendSystemMessage(Component.literal(text));
        *///?} else {
        mc.player.displayClientMessage(Component.literal(text), false);
        //?}
    }

    private record RoundResult(
            int round,
            long sections,
            double avgMs,
            double p50Ms,
            double p95Ms,
            double p99Ms,
            double maxMs,
            double wallMs,
            long emittedQuads,
            long vanillaEquivalentQuads,
            long savedVertices,
            long savedBytesEst,
            double avgFps,
            int minFps,
            boolean timedOut
    ) {
        double quadReductionPct() {
            if (vanillaEquivalentQuads <= 0) return 0.0;
            return Math.max(0.0, (vanillaEquivalentQuads - emittedQuads) * 100.0 / vanillaEquivalentQuads);
        }
    }
}
