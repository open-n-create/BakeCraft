package local.bakecraft.step2;

import org.robovm.apple.coregraphics.CGRect;
import org.robovm.apple.foundation.NSAutoreleasePool;
import org.robovm.apple.uikit.*;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.common.collect.ImmutableList;
import com.google.common.hash.Hashing;
import org.apache.commons.lang3.StringUtils;
import joptsimple.OptionParser;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.datafixers.DSL;
import com.mojang.datafixers.DataFixerBuilder;
import com.mojang.datafixers.schemas.Schema;
import com.mojang.datafixers.types.templates.TypeTemplate;

import java.io.File;
import java.io.FileWriter;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class Main extends UIApplicationDelegateAdapter {
    private UIWindow window;

    // Full stack trace + cause chain, capped so it fits the phone screen.
    static String trace(Throwable t) {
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
                int n = Math.min(frames.length, 18);
                for (int i = 0; i < n; i++) {
                    sb.append("  at ").append(frames[i].getClassName())
                      .append('.').append(frames[i].getMethodName())
                      .append('(').append(frames[i].getFileName())
                      .append(':').append(frames[i].getLineNumber()).append(")\n");
                }
                if (frames.length > n) sb.append("  ... ").append(frames.length - n).append(" more\n");
            }
            t = t.getCause();
            depth++;
        }
        return sb.toString();
    }

    private interface Section { String run() throws Exception; }

    // Each library runs isolated: one failure shows its stack trace and
    // the rest still run, instead of one bare exception hiding everything.
    private static void section(StringBuilder sb, String name, Section s) {
        try {
            sb.append(s.run());
            if (sb.length() == 0 || sb.charAt(sb.length() - 1) != '\n') sb.append('\n');
        } catch (Throwable t) {
            sb.append("FAIL ").append(name).append('\n').append(trace(t));
        }
    }

    static String runLibs() {
        final StringBuilder sb = new StringBuilder();
        final String[] jsonHolder = new String[1];

        section(sb, "gson", new Section() { public String run() {
            JsonObject o = new JsonObject();
            o.addProperty("version", "1.16.5");
            o.addProperty("chunks", 2000);
            jsonHolder[0] = new Gson().toJson(o);
            return "gson " + jsonHolder[0] + "\n";
        }});
        section(sb, "guava", new Section() { public String run() {
            ImmutableList<String> list = ImmutableList.of("stone", "dirt", "grass_block");
            String json = jsonHolder[0] == null ? "{}" : jsonHolder[0];
            int h = Hashing.murmur3_32().hashString(json, StandardCharsets.UTF_8).asInt();
            return "guava list=" + list.size() + " hash=" + h + "\n";
        }});
        section(sb, "hashmap", new Section() { public String run() {
            java.util.HashMap<Long,Integer> map = new java.util.HashMap<Long,Integer>();
            long t0 = System.nanoTime();
            for (int i = 0; i < 100000; i++) map.put((long) i * 2654435761L, i);
            long sum = 0;
            for (int i = 0; i < 100000; i++) {
                Integer v = map.get((long) i * 2654435761L);
                if (v != null) sum += v.intValue();
            }
            double ms = (System.nanoTime() - t0) / 1e6;
            return "hashmap(fastutil-blocked) entries=" + map.size() + " sum=" + sum
                 + " ms=" + String.format("%.1f", ms) + "\n";
        }});
        section(sb, "lang3", new Section() { public String run() {
            return "lang3 " + StringUtils.capitalize("bakecraft") + "\n";
        }});
        section(sb, "jopt", new Section() { public String run() {
            OptionParser p = new OptionParser();
            p.accepts("username").withRequiredArg();
            p.accepts("version").withRequiredArg();
            return "jopt user=" + p.parse("--username", "Brandon", "--version", "1.16.5")
                .valueOf("username") + "\n";
        }});
        section(sb, "netty", new Section() { public String run() {
            ByteBuf buf = Unpooled.buffer();
            try {
                buf.writeInt(0xBACE);
                buf.writeBytes("ping".getBytes(StandardCharsets.UTF_8));
                return "netty bytes=" + buf.readableBytes()
                     + " first=" + Integer.toHexString(buf.readInt()) + "\n";
            } finally {
                buf.release();
            }
        }});
        // No lambdas/method-refs in our own code: anonymous classes remove
        // LambdaMetafactory from the suspect list for the bare NPE.
        section(sb, "brigadier", new Section() { public String run() throws Exception {
            CommandDispatcher<Object> d = new CommandDispatcher<Object>();
            d.register(LiteralArgumentBuilder.<Object>literal("gamemode")
                .executes(new Command<Object>() {
                    public int run(CommandContext<Object> ctx) { return 42; }
                }));
            int r = d.execute("gamemode", new Object());
            return "brigadier result=" + r + "\n";
        }});
        section(sb, "dfu", new Section() { public String run() {
            DataFixerBuilder b = new DataFixerBuilder(2586);
            // DFU 4.0.26: addSchema(int, BiFunction<Integer, Schema, Schema>)
            // Base Schema.registerTypes/registerEntities/registerBlockEntities
            // just delegate to parent, so a first schema (parent == null)
            // NPEs in the constructor (XR screenshots: registerEntities:123,
            // then registerTypes:119). Vanilla's first schema subclass
            // overrides all three; do the same.
            // buildTypes() then reduces the recursive-type templates with
            // Stream.reduce(...).get() (Schema.java:50), so a first schema
            // with NO recursive type dies on empty Optional (XR screenshot
            // 12:29). Vanilla's first schema registers recursive ENTITY /
            // BLOCK_ENTITY types; register one recursive remainder type.
            final Schema[] schemaHolder = new Schema[1];
            b.addSchema(2586, new BiFunction<Integer, Schema, Schema>() {
                public Schema apply(Integer versionKey, Schema parent) {
                    Schema schema = new Schema(versionKey.intValue(), parent) {
                        // DFU 4.0.26: registerTypes(Schema, Map, Map) void
                        @Override public void registerTypes(Schema schema,
                                Map entities, Map blockEntities) {
                            schema.registerType(true, new DSL.TypeReference() {
                                public String typeName() { return "bakecraft_entity"; }
                            }, new Supplier<TypeTemplate>() {
                                public TypeTemplate get() { return DSL.remainder(); }
                            });
                        }
                        @Override public Map registerEntities(Schema schema) {
                            return new HashMap();
                        }
                        @Override public Map registerBlockEntities(Schema schema) {
                            return new HashMap();
                        }
                    };
                    schemaHolder[0] = schema;
                    return schema;
                }
            });
            // Direct executor: no thread pool / ForkJoinPool in the path.
            Object fixer = b.build(new Executor() {
                public void execute(Runnable r) { r.run(); }
            });
            return "dfu built=" + (fixer != null)
                 + " types=" + schemaHolder[0].types() + "\n";
        }});

        // Java 8 shim, split so a failure names the exact piece.
        final Predicate<String> longName = new Predicate<String>() {
            public boolean test(String s) { return s.length() > 3; }
        };
        final Function<String, Integer> len = new Function<String, Integer>() {
            public Integer apply(String s) { return Integer.valueOf(s.length()); }
        };
        final List<?>[] filteredHolder = new List<?>[1];

        section(sb, "shim-optional", new Section() { public String run() {
            Optional<String> opt = Optional.of("ruby").filter(longName)
                .map(new Function<String, String>() {
                    public String apply(String s) { return s + "!"; }
                });
            return "shim pred=" + longName.test("stone")
                 + " opt=" + opt.orElse("none") + "\n";
        }});
        section(sb, "shim-stream-collect", new Section() { public String run() {
            List<String> filtered = Stream.of("stone", "dirt", "grass_block")
                .filter(longName).collect(Collectors.toList());
            filteredHolder[0] = filtered;
            return "shim stream=" + filtered + "\n";
        }});
        section(sb, "shim-map-defaults", new Section() { public String run() {
            Map<String, Integer> counts = new HashMap<String, Integer>();
            counts.put("stone", Integer.valueOf(3));
            Integer dirtDefault = counts.getOrDefault("dirt", Integer.valueOf(7));
            Integer computed = counts.computeIfAbsent("dirt",
                new Function<String, Integer>() {
                    public Integer apply(String k) { return Integer.valueOf(k.length()); }
                });
            return "shim map default=" + dirtDefault + " computed=" + computed
                 + " stored=" + counts.get("dirt") + "\n";
        }});
        section(sb, "shim-stream-sum-join", new Section() { public String run() {
            @SuppressWarnings("unchecked")
            List<String> filtered = (List<String>) filteredHolder[0];
            if (filtered == null) return "shim sum/join skipped (no stream result)\n";
            int totalLen = filtered.stream()
                .mapToInt(new ToIntFunction<String>() {
                    public int applyAsInt(String s) { return len.apply(s).intValue(); }
                }).sum();
            return "shim len=" + totalLen + " joined=" + String.join(",", filtered) + "\n";
        }});
        return sb.toString();
    }

    @Override
    public boolean didFinishLaunching(UIApplication app, UIApplicationLaunchOptions opts) {
        String text;
        try {
            text = "BakeCraft Step 2\nVanilla 1.16.5 libraries, AOT\nNo JVM, no JIT\n" + runLibs();
        } catch (Throwable t) {
            text = "BakeCraft Step 2 FAILED\n" + trace(t);
        }
        try {
            File docs = new File(System.getProperty("user.home"), "Documents");
            docs.mkdirs();
            FileWriter w = new FileWriter(new File(docs, "result.txt"));
            w.write(text + "\n"); w.close();
        } catch (Exception e) { text += "\nresult.txt failed: " + e; }

        CGRect bounds = UIScreen.getMainScreen().getBounds();
        window = new UIWindow(bounds);
        UIViewController vc = new UIViewController();
        vc.getView().setBackgroundColor(UIColor.black());
        UILabel label = new UILabel(bounds);
        label.setText(text);
        label.setTextColor(UIColor.green());
        label.setTextAlignment(NSTextAlignment.Left);
        label.setNumberOfLines(0);
        label.setFont(UIFont.getFont("Menlo", 9));
        vc.getView().addSubview(label);
        window.setRootViewController(vc);
        window.makeKeyAndVisible();
        return true;
    }

    public static void main(String[] args) {
        NSAutoreleasePool pool = new NSAutoreleasePool();
        UIApplication.main(args, null, Main.class);
        pool.close();
    }
}
