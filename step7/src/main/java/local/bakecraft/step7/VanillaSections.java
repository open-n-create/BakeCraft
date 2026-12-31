package local.bakecraft.step7;

import com.mojang.bridge.game.GameVersion;

import net.minecraft.SharedConstants;
import net.minecraft.core.Registry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.Mth;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

/**
 * BakeCraft Step 6 sections: real vanilla 1.16.5 classes, remapped from
 * Mojang's official client jar + official mappings at build time (the jar
 * is never committed; see build.gradle fetchVanilla/remapVanilla), then
 * lambda-desugared + Java 8 shim-remapped with the Step 3 pipeline and
 * AOT-compiled by MobiVM. This is NOT the title screen: no window, no
 * Blaze3D, no assets. It proves vanilla game code itself links and runs
 * AOT, up through Bootstrap registry population - the same bootstrap the
 * real client runs before it ever opens a window.
 *
 * Each section is isolated: a failure prints its stack trace and the rest
 * still run. Pure Java (no RoboVM imports) so the identical sections also
 * run on a desktop JVM in CI (runVanillaDesktop) as a pre-flight.
 */
public final class VanillaSections {
    public interface Progress { void line(String s); }

    private interface Section { String run() throws Exception; }

    private VanillaSections() {}

    /**
     * Round 18: XR directBiomes=79 but holder biome=0. The
     * RegistryAccess.BUILTIN holder is a snapshot copy taken at
     * first touch of RegistryAccess, which on XR happens before
     * the registration clinits run (pools=126 because
     * BuiltinRegistries clinit bootstraps Pools itself; biomes/
     * features/surface/carvers register only when their own
     * clinits run). Touching clinits later fills the direct
     * BuiltinRegistries but never the snapshot. Other menus
     * (Options/Accessibility/Multiplayer) never read dynamic
     * registries; SelectWorld does (MultiNoiseBiomeSource
     * preset -> getOrThrow nether_wastes), so only it died.
     * Fix: copy every missing entry from the direct registries
     * into the holder's registries in place (same holder object
     * every caller already holds), preserving direct IDs.
     * Idempotent; safe to call again at probe time.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static String syncBuiltinHolder() {
        return syncBuiltinHolder(
                net.minecraft.core.RegistryAccess.builtin());
    }

    private static boolean syncingHolder;

    // Round 40: Brandon idea - fix Experimental Settings at
    // source. Holder registries copied/synced by us carry
    // experimental lifecycle, so CreateWorldScreen shows
    // ConfirmScreen Proceed. Vanilla builtin registries are
    // stable; mark synced registries stable, Create goes
    // straight to vanilla loading, no Proceed tap.
    private static void markStable(Object registry) {
        Class c = registry.getClass();
        while (c != null) {
            java.lang.reflect.Field[] fields =
                    c.getDeclaredFields();
            for (int i = 0; i < fields.length; i++) {
                if (fields[i].getType().getName().equals(
                        "com.mojang.serialization.Lifecycle")) {
                    try {
                        fields[i].setAccessible(true);
                        fields[i].set(registry,
                            com.mojang.serialization.Lifecycle
                                    .stable());
                    } catch (Throwable ignored) {}
                }
            }
            c = c.getSuperclass();
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static String syncBuiltinHolder(
            net.minecraft.core.RegistryAccess.RegistryHolder
                    holder) {
        // Round 20: RewriteVisitor patches RegistryAccess.builtin(),
        // RegistryHolder.copy() and RegistryAccess.load() to sync
        // the holder they return/fill, so EVERY holder vanilla
        // creates (SelectWorld/CreateWorld copy+load included) is
        // filled from the direct registries, not just the one
        // holder our probe happened to hold. Guard against
        // reentry: syncing touches BuiltinRegistries clinits,
        // which may call builtin() again.
        if (syncingHolder || holder == null) return "reentrant";
        syncingHolder = true;
        try {
            return syncBuiltinHolderInner(holder);
        } finally {
            syncingHolder = false;
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static String syncBuiltinHolderInner(
            net.minecraft.core.RegistryAccess.RegistryHolder
                    holder) {
        // Mark every registry in holder stable (dimension,
        // level stem, etc. aggregate into lifecycle check).
        try {
            Class hc = holder.getClass();
            while (hc != null) {
                java.lang.reflect.Field[] hf =
                        hc.getDeclaredFields();
                for (int i = 0; i < hf.length; i++) {
                    try {
                        hf[i].setAccessible(true);
                        Object v = hf[i].get(holder);
                        if (v instanceof java.util.Map) {
                            for (Object rv :
                                    ((java.util.Map) v)
                                            .values())
                                markStable(rv);
                        }
                    } catch (Throwable ignored) {}
                }
                hc = hc.getSuperclass();
            }
        } catch (Throwable ignored) {}
        Object[][] pairs = {
            {"biome", Registry.BIOME_REGISTRY,
                net.minecraft.data.BuiltinRegistries.BIOME},
            {"configured_surface_builder",
                Registry.CONFIGURED_SURFACE_BUILDER_REGISTRY,
                net.minecraft.data.BuiltinRegistries
                        .CONFIGURED_SURFACE_BUILDER},
            {"configured_carver",
                Registry.CONFIGURED_CARVER_REGISTRY,
                net.minecraft.data.BuiltinRegistries
                        .CONFIGURED_CARVER},
            {"configured_feature",
                Registry.CONFIGURED_FEATURE_REGISTRY,
                net.minecraft.data.BuiltinRegistries
                        .CONFIGURED_FEATURE},
            {"configured_structure_feature",
                Registry.CONFIGURED_STRUCTURE_FEATURE_REGISTRY,
                net.minecraft.data.BuiltinRegistries
                        .CONFIGURED_STRUCTURE_FEATURE},
            {"processor_list", Registry.PROCESSOR_LIST_REGISTRY,
                net.minecraft.data.BuiltinRegistries.PROCESSOR_LIST},
            {"template_pool", Registry.TEMPLATE_POOL_REGISTRY,
                net.minecraft.data.BuiltinRegistries.TEMPLATE_POOL},
            {"noise", Registry.NOISE_GENERATOR_SETTINGS_REGISTRY,
                net.minecraft.data.BuiltinRegistries
                        .NOISE_GENERATOR_SETTINGS}
        };
        StringBuilder sb = new StringBuilder();
        for (Object[] pair : pairs) {
            String name = (String) pair[0];
            net.minecraft.resources.ResourceKey key =
                    (net.minecraft.resources.ResourceKey) pair[1];
            Registry source = (Registry) pair[2];
            net.minecraft.core.WritableRegistry target =
                    holder.registryOrThrow(key);
            // Also fill the meta-registry entry holder copies are
            // made from, if it is a different object (round 19 XR:
            // sync +79 then probe biome=0, feature persisted).
            java.util.List targets = new java.util.ArrayList();
            targets.add(target);
            try {
                Object meta = net.minecraft.data.BuiltinRegistries
                        .REGISTRY.get(key);
                if (meta != null && meta != target && meta != source)
                    targets.add(meta);
            } catch (Throwable ignored) {}
            int added = 0;
            int failed = 0;
            for (Object targetObj : targets) {
              net.minecraft.core.WritableRegistry tgt =
                      (net.minecraft.core.WritableRegistry) targetObj;
              for (Object e : source.entrySet()) {
                java.util.Map.Entry entry =
                        (java.util.Map.Entry) e;
                net.minecraft.resources.ResourceKey entryKey =
                        (net.minecraft.resources.ResourceKey)
                                entry.getKey();
                if (tgt.get(entryKey) != null) continue;
                int id = source.getId(entry.getValue());
                try {
                    tgt.registerMapping(id, entryKey,
                            entry.getValue(),
                            com.mojang.serialization.Lifecycle
                                    .stable());
                    added++;
                } catch (Throwable t1) {
                    try {
                        tgt.register(entryKey, entry.getValue(),
                                com.mojang.serialization.Lifecycle
                                        .stable());
                        added++;
                    } catch (Throwable t2) {
                        failed++;
                    }
                }
              }
            }
            markStable(target);
            markStable(source);
            for (Object tObj : targets) markStable(tObj);
            if (sb.length() > 0) sb.append(' ');
            sb.append(name).append('=')
              .append(target.entrySet().size())
              .append('/').append(source.entrySet().size())
              .append("(+").append(added);
            if (failed > 0) sb.append(",fail=").append(failed);
            sb.append(",same=").append(target == source)
              .append(')');
        }
        return sb.toString();
    }

    public static int holderBiomeCount() {
        return net.minecraft.core.RegistryAccess.builtin()
                .registryOrThrow(Registry.BIOME_REGISTRY)
                .entrySet().size();
    }

    public static String trace(Throwable t) {
        StringBuilder sb = new StringBuilder();
        int depth = 0;
        while (t != null && depth < 4) {
            if (depth > 0) sb.append("caused by: ");
            sb.append(t.getClass().getName());
            if (t.getMessage() != null) sb.append(": ").append(t.getMessage());
            sb.append('\n');
            StackTraceElement[] frames = t.getStackTrace();
            if (frames == null || frames.length == 0) {
                sb.append("  (no stack frames)\n");
            } else {
                int n = Math.min(frames.length, 16);
                for (int i = 0; i < n; i++) {
                    sb.append("  at ").append(frames[i].getClassName())
                      .append('.').append(frames[i].getMethodName())
                      .append('(').append(frames[i].getFileName())
                      .append(':').append(frames[i].getLineNumber()).append(")\n");
                }
                if (frames.length > n) {
                    sb.append("  ... ").append(frames.length - n).append(" more\n");
                }
            }
            t = t.getCause();
            depth++;
        }
        return sb.toString();
    }

    private static void section(Progress out, String name, Section s) {
        out.line(">> " + name + " ...\n");
        long t0 = System.nanoTime();
        try {
            String r = s.run();
            double ms = (System.nanoTime() - t0) / 1e6;
            out.line(r + "  [" + name + " " + String.format("%.0f", ms) + "ms]\n");
        } catch (Throwable t) {
            out.line("FAIL " + name + "\n" + trace(t));
        }
    }

    public static void runAll(final Progress out) {
        // Same runtime props Step 3 proved on the XR: log4j without JMX /
        // shutdown hook, commons-logging pinned to SimpleLog, placeholder
        // TLS provider so SSLContext creation does not die tree-shaken.
        System.setProperty("org.apache.commons.logging.Log",
            "org.apache.commons.logging.impl.SimpleLog");
        System.setProperty("log4j2.disable.jmx", "true");
        System.setProperty("log4j.shutdownHookEnabled", "false");
        try {
            java.security.Security.insertProviderAt(
                new bakecraft.shim.BakeTlsProvider(), 1);
            // RSA KeyFactory/Signature providers are tree-shaken the
            // same way; without this, authlib's yggdrasil key load
            // fails and Minecraft.<init> stops at the session
            // service (Step 7 round 5 XR log).
            java.security.Security.insertProviderAt(
                new bakecraft.shim.BakeRsaProvider(), 1);
        } catch (Throwable ignored) {
        }

        section(out, "vanilla-version", new Section() { public String run() {
            GameVersion v = SharedConstants.getCurrentVersion();
            return "vanilla version id=" + v.getId() + " name=" + v.getName()
                 + " protocol=" + v.getProtocolVersion()
                 + " worldVersion=" + v.getWorldVersion()
                 + " pack=" + v.getPackVersion() + " stable=" + v.isStable()
                 + " ide=" + SharedConstants.IS_RUNNING_IN_IDE;
        }});

        // RoboVM has no java.time (XR: Duration missing in
        // SharedConstants.<clinit> killed bootstrap). This section
        // exercises the bakecraft.shim.time surface vanilla references;
        // the remapper rewrites these java.time calls onto the shim,
        // so desktop pre-flight tests the shim, not the JDK.
        section(out, "vanilla-time-shim", new Section() { public String run() {
            java.time.Duration tick = java.time.Duration.ofMillis(50);
            java.time.Instant now = java.time.Instant.now();
            java.time.LocalDate today = java.time.LocalDate.now();
            java.time.format.DateTimeFormatter fmt =
                new java.time.format.DateTimeFormatterBuilder()
                    .appendValue(java.time.temporal.ChronoField.YEAR, 4, 10,
                                 java.time.format.SignStyle.EXCEEDS_PAD)
                    .appendLiteral('-')
                    .appendValue(java.time.temporal.ChronoField.MONTH_OF_YEAR, 2)
                    .appendLiteral('-')
                    .appendValue(java.time.temporal.ChronoField.DAY_OF_MONTH, 2)
                    .appendLiteral('_')
                    .appendValue(java.time.temporal.ChronoField.HOUR_OF_DAY, 2)
                    .appendLiteral('-')
                    .appendValue(java.time.temporal.ChronoField.MINUTE_OF_HOUR, 2)
                    .appendLiteral('-')
                    .appendValue(java.time.temporal.ChronoField.SECOND_OF_MINUTE, 2)
                    .toFormatter();
            long buildMs = java.time.ZonedDateTime
                .parse("2021-01-14T16:05:32+00:00").toInstant().toEpochMilli();
            return "vanilla time tickNanos=" + tick.toNanos()
                 + " secMillis=" + java.time.Duration.ofSeconds(2).toMillis()
                 + " nowMs>0=" + (now.toEpochMilli() > 0)
                 + " plusAfter=" + now.plusSeconds(60).isAfter(now)
                 + " today=" + today.getYear() + "-"
                 + today.get(java.time.temporal.ChronoField.MONTH_OF_YEAR) + "-"
                 + today.get(java.time.temporal.ChronoField.DAY_OF_MONTH)
                 + " stamp=" + java.time.LocalDateTime.now().format(fmt)
                 + " buildMs=" + buildMs;
        }});

        section(out, "vanilla-math", new Section() { public String run() {
            Vec3 a = new Vec3(3, 4, 0);
            Vec3 b = a.add(0, 0, 12);
            ResourceLocation id = new ResourceLocation("minecraft:stone");
            return "vanilla math Mth.sin(1.57)=" + Mth.sin(1.5708f)
                 + " clamp=" + Mth.clamp(15, 0, 10) + " floor=" + Mth.floor(-1.5)
                 + " vecLen=" + a.length() + " dist=" + a.distanceTo(b)
                 + " id=" + id.getNamespace() + ":" + id.getPath()
                 + " tryParseBad=" + ResourceLocation.tryParse("Not Valid!");
        }});

        section(out, "vanilla-nbt", new Section() { public String run() throws Exception {
            CompoundTag tag = new CompoundTag();
            tag.putString("id", "minecraft:diamond");
            tag.putInt("Count", 3);
            ListTag lore = new ListTag();
            lore.add(StringTag.valueOf("BakeCraft"));
            lore.add(StringTag.valueOf("Step7"));
            tag.put("lore", lore);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            NbtIo.writeCompressed(tag, bos);
            CompoundTag back = NbtIo.readCompressed(
                new ByteArrayInputStream(bos.toByteArray()));
            return "vanilla nbt bytes=" + bos.size()
                 + " id=" + back.getString("id") + " count=" + back.getInt("Count")
                 + " lore=" + back.getList("lore", 8).size()
                 + "/" + back.getList("lore", 8).getString(1);
        }});

        section(out, "vanilla-chat", new Section() { public String run() {
            TextComponent text = new TextComponent("BakeCraft Step 6");
            String json = Component.Serializer.toJson(text);
            Component back = Component.Serializer.fromJson(json);
            return "vanilla chat json=" + json + " back=" + back.getString();
        }});

        // The big one: the real client bootstrap. Registers every block,
        // item, entity type, sound, effect, enchantment, potion, fluid,
        // particle, block entity, menu, attribute... exactly as
        // net.minecraft.client.main.Main does before opening a window.
        section(out, "vanilla-bootstrap", new Section() { public String run() {
            // Round 17: XR biome=0 despite probe-time touches.
            // RegistryAccess.BUILTIN is a static snapshot holder;
            // if builtin() ran before registration clinits, the
            // snapshot copies empty and later touches never update
            // it. Client jar has NO data/minecraft/worldgen JSON
            // (verified: 0 entries), so datapack load cannot fill
            // biomes either. Touch every registration clinit
            // BEFORE Bootstrap/Minecraft, via method calls that
            // cannot be field-inlined away.
            Object[] touched = {
                net.minecraft.data.worldgen.Pools.bootstrap(),
                net.minecraft.data.worldgen.biome.Biomes.byId(1),
                net.minecraft.data.worldgen.biome.Biomes.PLAINS,
                net.minecraft.data.worldgen.Features.END_SPIKE,
                net.minecraft.data.worldgen.Carvers.CAVE,
                net.minecraft.data.worldgen.SurfaceBuilders.BADLANDS,
                net.minecraft.data.worldgen.StructureFeatures
                        .PILLAGER_OUTPOST,
                net.minecraft.data.worldgen.ProcessorLists.EMPTY,
                net.minecraft.world.level.dimension.DimensionType
                        .OVERWORLD_LOCATION,
                net.minecraft.world.level.levelgen
                        .NoiseGeneratorSettings.OVERWORLD
            };
            int directBiomes = net.minecraft.data.BuiltinRegistries
                    .BIOME.entrySet().size();
            // Round 18: fill the BUILTIN snapshot in place; on
            // XR it was taken before these clinits ran.
            String holderSync = syncBuiltinHolder();
            Bootstrap.bootStrap();
            return "vanilla bootstrap done"
                 + " blocks=" + Registry.BLOCK.keySet().size()
                 + " items=" + Registry.ITEM.keySet().size()
                 + " entities=" + Registry.ENTITY_TYPE.keySet().size()
                 + " sounds=" + Registry.SOUND_EVENT.keySet().size()
                 + " effects=" + Registry.MOB_EFFECT.keySet().size()
                 + " enchantments=" + Registry.ENCHANTMENT.keySet().size()
                 + " potions=" + Registry.POTION.keySet().size()
                 + " fluids=" + Registry.FLUID.keySet().size()
                 + " particles=" + Registry.PARTICLE_TYPE.keySet().size()
                 + " blockEntities=" + Registry.BLOCK_ENTITY_TYPE.keySet().size()
                 + " menus=" + Registry.MENU.keySet().size()
                 + " attributes=" + Registry.ATTRIBUTE.keySet().size()
                 + " touched=" + touched.length
                 + " directBiomes=" + directBiomes
                 + " holderSync=[" + holderSync + "]";
        }});

        section(out, "vanilla-registry-lookup", new Section() { public String run() {
            Block stone = Registry.BLOCK.get(new ResourceLocation("minecraft:stone"));
            return "vanilla lookup stone=" + stone.getDescriptionId()
                 + " sameAsBlocks.STONE=" + (stone == Blocks.STONE)
                 + " key=" + Registry.BLOCK.getKey(stone)
                 + " diamond=" + Registry.ITEM.get(
                       new ResourceLocation("minecraft:diamond")).getDescriptionId()
                 + " sameAsItems.DIAMOND=" + (Registry.ITEM.get(
                       new ResourceLocation("minecraft:diamond")) == Items.DIAMOND)
                 + " creeper=" + Registry.ENTITY_TYPE.get(
                       new ResourceLocation("minecraft:creeper")).getDescriptionId()
                 + " sameAsEntityType.CREEPER=" + (Registry.ENTITY_TYPE.get(
                       new ResourceLocation("minecraft:creeper")) == EntityType.CREEPER);
        }});

        section(out, "vanilla-blockstate", new Section() { public String run() {
            BlockState log = Blocks.OAK_LOG.defaultBlockState();
            BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
            return "vanilla blockstate oak_log axis="
                 + log.getValue(BlockStateProperties.AXIS)
                 + " props=" + log.getProperties().size()
                 + " grass=" + grass.getBlock().getDescriptionId()
                 + " air=" + grass.isAir()
                 + " material=" + grass.getMaterial().getClass().getSimpleName();
        }});

        section(out, "vanilla-itemstack", new Section() { public String run() {
            ItemStack stack = new ItemStack(Items.DIAMOND, 3);
            CompoundTag saved = stack.save(new CompoundTag());
            ItemStack back = ItemStack.of(saved);
            return "vanilla itemstack count=" + stack.getCount()
                 + " hover=" + stack.getHoverName().getString()
                 + " saved=" + saved
                 + " roundtrip=" + back.getCount() + "/"
                 + (back.getItem() == Items.DIAMOND);
        }});

        section(out, "vanilla-datafixer", new Section() { public String run() {
            Object fixer = DataFixers.getDataFixer();
            int worldVersion = SharedConstants.getCurrentVersion().getWorldVersion();
            return "vanilla datafixer impl=" + fixer.getClass().getName()
                 + " worldVersion=" + worldVersion;
        }});

        section(out, "vanilla-bootstrap-validate", new Section() { public String run() {
            Bootstrap.validate();
            return "vanilla bootstrap validate ok";
        }});
    }
}
