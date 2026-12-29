package local.bakecraft.step2;

import org.robovm.apple.coregraphics.CGRect;
import org.robovm.apple.foundation.NSAutoreleasePool;
import org.robovm.apple.uikit.*;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.common.collect.ImmutableList;
import com.google.common.hash.Hashing;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import org.apache.commons.lang3.StringUtils;
import joptsimple.OptionParser;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.datafixers.DataFixerBuilder;
import com.mojang.datafixers.schemas.Schema;

import java.io.File;
import java.io.FileWriter;
import java.nio.charset.StandardCharsets;

public class Main extends UIApplicationDelegateAdapter {
    private UIWindow window;

    static String runLibs() {
        StringBuilder sb = new StringBuilder();
        // Gson 2.8.0 (vanilla 1.16.5)
        JsonObject o = new JsonObject();
        o.addProperty("version", "1.16.5");
        o.addProperty("chunks", 2000);
        String json = new Gson().toJson(o);
        sb.append("gson ").append(json).append('\n');
        // Guava 21.0
        ImmutableList<String> list = ImmutableList.of("stone", "dirt", "grass_block");
        int h = Hashing.murmur3_32().hashString(json, StandardCharsets.UTF_8).asInt();
        sb.append("guava list=").append(list.size()).append(" hash=").append(h).append('\n');
        // fastutil 8.2.1: chunk-position map like the game uses
        Long2IntOpenHashMap map = new Long2IntOpenHashMap();
        long t0 = System.nanoTime();
        for (int i = 0; i < 100000; i++) map.put((long) i * 2654435761L, i);
        long sum = 0;
        for (int i = 0; i < 100000; i++) sum += map.get((long) i * 2654435761L);
        double ms = (System.nanoTime() - t0) / 1e6;
        sb.append("fastutil entries=").append(map.size()).append(" sum=").append(sum)
          .append(" ms=").append(String.format("%.1f", ms)).append('\n');
        // commons-lang3 3.5
        sb.append("lang3 ").append(StringUtils.capitalize("bakecraft")).append('\n');
        // jopt-simple 5.0.3 (game arg parsing)
        OptionParser p = new OptionParser();
        p.accepts("username").withRequiredArg();
        p.accepts("version").withRequiredArg();
        sb.append("jopt user=").append(p.parse("--username", "Brandon", "--version", "1.16.5")
            .valueOf("username")).append('\n');
        // Netty 4.1.25 buffer (networking layer, no sockets)
        ByteBuf buf = Unpooled.buffer();
        buf.writeInt(0xBACE);
        buf.writeBytes("ping".getBytes(StandardCharsets.UTF_8));
        sb.append("netty bytes=").append(buf.readableBytes())
          .append(" first=").append(Integer.toHexString(buf.readInt())).append('\n');
        buf.release();
        // Brigadier 1.0.17 (command system)
        CommandDispatcher<Object> d = new CommandDispatcher<Object>();
        d.register(LiteralArgumentBuilder.<Object>literal("gamemode")
            .executes(ctx -> 42));
        int r;
        try { r = d.execute("gamemode", new Object()); }
        catch (Exception e) { r = -1; }
        sb.append("brigadier result=").append(r).append('\n');
        // DataFixerUpper 4.0.26 (world-save upgrading)
        DataFixerBuilder b = new DataFixerBuilder(2586);
        b.addSchema(2586, Schema::new);
        Object fixer = b.build(java.util.concurrent.Executors.newSingleThreadExecutor()).fixer();
        sb.append("dfu built=").append(fixer != null).append('\n');
        return sb.toString();
    }

    @Override
    public boolean didFinishLaunching(UIApplication app, UIApplicationLaunchOptions opts) {
        String text;
        try {
            text = "BakeCraft Step 2\nVanilla 1.16.5 libraries, AOT\nNo JVM, no JIT\n" + runLibs();
        } catch (Throwable t) {
            text = "BakeCraft Step 2 FAILED\n" + t;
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
        label.setTextAlignment(NSTextAlignment.Center);
        label.setNumberOfLines(0);
        label.setFont(UIFont.getFont("Menlo", 13));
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
