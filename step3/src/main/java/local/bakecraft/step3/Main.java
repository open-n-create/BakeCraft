package local.bakecraft.step3;

import org.robovm.apple.coregraphics.CGRect;
import org.robovm.apple.foundation.NSAutoreleasePool;
import org.robovm.apple.uikit.*;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2IntFunction;
import it.unimi.dsi.fastutil.longs.Long2IntFunctions;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;

import org.apache.commons.io.FilenameUtils;
import org.apache.commons.io.IOUtils;
import org.apache.commons.codec.binary.Base64;
import org.apache.commons.codec.binary.Hex;
import org.apache.commons.codec.digest.DigestUtils;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipArchiveInputStream;
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream;

import org.apache.http.HttpVersion;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.client.utils.URIBuilder;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.message.BasicHttpResponse;
import org.apache.http.util.EntityUtils;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.config.Configurator;

import com.ibm.icu.text.NumberFormat;
import com.ibm.icu.text.Transliterator;
import com.ibm.icu.util.ULocale;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.util.UUIDTypeAdapter;
import com.mojang.patchy.LegacyXMLLayout;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileWriter;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.UUID;
import java.util.function.LongToIntFunction;

/**
 * BakeCraft Step 3: fastutil (the Step 2 link-failure library, now with
 * build-time lambda desugaring) plus the remaining pure-Java vanilla
 * 1.16.5 libraries. No game code, no assets, no network.
 * Each library runs in an isolated section: one failure prints its stack
 * trace and the rest still run.
 */
public class Main extends UIApplicationDelegateAdapter {
    private UIWindow window;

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
                int n = Math.min(frames.length, 14);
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

    private interface Section { String run() throws Exception; }

    private static void section(StringBuilder sb, String name, Section s) {
        try {
            sb.append(s.run());
            if (sb.length() == 0 || sb.charAt(sb.length() - 1) != '\n') sb.append('\n');
        } catch (Throwable t) {
            sb.append("FAIL ").append(name).append('\n').append(trace(t));
        }
    }

    static String runLibs() {
        // commons-logging discovery picks Jdk14Logger, whose
        // java.util.logging backend NPEs on MobiVM (XR screenshot).
        // SimpleLog is self-contained. Set before any LogFactory use.
        System.setProperty("org.apache.commons.logging.Log",
            "org.apache.commons.logging.impl.SimpleLog");
        System.setProperty("org.apache.commons.logging.simplelog.defaultlog", "info");
        System.setProperty("log4j2.disable.jmx", "true");
        System.setProperty("log4j.shutdownHookEnabled", "false");
        // MobiVM's JSSE provider is registered by class name and gets
        // tree-shaken, so SSLContext.getInstance("TLS") throws and
        // httpclient builder init dies (XR screenshot). Placeholder
        // provider: context creation works, real TLS sockets still
        // fail loudly until iOS SecureTransport is wired up.
        try {
            java.security.Security.insertProviderAt(
                new bakecraft.shim.BakeTlsProvider(), 1);
        } catch (Throwable ignored) {
            // tls section below reports the real state either way.
        }
        final StringBuilder sb = new StringBuilder();
        final int n = 100000;

        // ---- fastutil: the Step 2 blocker -------------------------------
        section(sb, "fastutil-map", new Section() { public String run() {
            Long2IntOpenHashMap map = new Long2IntOpenHashMap();
            map.defaultReturnValue(-1);
            long t0 = System.nanoTime();
            for (int i = 0; i < n; i++) map.put((long) i * 2654435761L, i);
            long sum = 0;
            for (int i = 0; i < n; i++) sum += map.get((long) i * 2654435761L);
            double ms = (System.nanoTime() - t0) / 1e6;
            return "fastutil map entries=" + map.size() + " sum=" + sum
                 + " missing=" + map.get(123456789L)
                 + " ms=" + String.format("%.1f", ms) + "\n";
        }});
        section(sb, "hashmap-baseline", new Section() { public String run() {
            HashMap<Long, Integer> map = new HashMap<Long, Integer>();
            long t0 = System.nanoTime();
            for (int i = 0; i < n; i++) map.put((long) i * 2654435761L, i);
            long sum = 0;
            for (int i = 0; i < n; i++) {
                Integer v = map.get((long) i * 2654435761L);
                if (v != null) sum += v.intValue();
            }
            double ms = (System.nanoTime() - t0) / 1e6;
            return "hashmap  map entries=" + map.size() + " sum=" + sum
                 + " ms=" + String.format("%.1f", ms) + "\n";
        }});
        section(sb, "fastutil-collections", new Section() { public String run() {
            IntArrayList list = new IntArrayList();
            for (int i = 0; i < 1000; i++) list.add(i);
            long listSum = 0;
            for (int i = 0; i < list.size(); i++) listSum += list.getInt(i);
            Object2IntOpenHashMap<String> blocks = new Object2IntOpenHashMap<String>();
            blocks.defaultReturnValue(-1);
            blocks.put("stone", 1);
            blocks.put("grass_block", 9);
            LongOpenHashSet chunks = new LongOpenHashSet();
            for (int i = 0; i < 10000; i++) chunks.add((long) i * 31L);
            return "fastutil list sum=" + listSum
                 + " obj2int stone=" + blocks.getInt("stone")
                 + " dirt=" + blocks.getInt("dirt")
                 + " set=" + chunks.size() + "/" + chunks.contains(31L * 9999) + "\n";
        }});
        // Directly touches Long2IntFunctions, whose generated $$Lambda
        // class broke the Step 2 link. Lambdas are desugared at build
        // time now (see build.gradle), so this is the patch proof.
        section(sb, "fastutil-functions", new Section() { public String run() {
            Long2IntFunction single = Long2IntFunctions.singleton(7L, 42);
            Long2IntFunction empty = Long2IntFunctions.EMPTY_FUNCTION;
            // primitive() is where fastutil's own lambda lives - the one
            // whose generated $$Lambda class broke the Step 2 link.
            Long2IntFunction prim = Long2IntFunctions.primitive(
                new java.util.function.Function<Long, Integer>() {
                    public Integer apply(Long k) {
                        return Integer.valueOf((int) (k.longValue() + 1));
                    }
                });
            Long2IntOpenHashMap map = new Long2IntOpenHashMap();
            int computed = map.computeIfAbsent(99L, new LongToIntFunction() {
                public int applyAsInt(long key) { return (int) (key * 2); }
            });
            return "fastutil fn single=" + single.get(7L) + "/" + single.get(8L)
                 + " empty=" + empty.get(1L)
                 + " primitive=" + prim.get(41L)
                 + " computeIfAbsent=" + computed + "/" + map.get(99L) + "\n";
        }});

        // ---- commons-io / codec / compress ------------------------------
        section(sb, "commons-io", new Section() { public String run() throws Exception {
            String text = IOUtils.toString(
                new ByteArrayInputStream("bakecraft".getBytes(StandardCharsets.UTF_8)),
                "UTF-8");
            return "commons-io text=" + text
                 + " ext=" + FilenameUtils.getExtension("level.dat")
                 + " base=" + FilenameUtils.getBaseName("saves/world/level.dat") + "\n";
        }});
        section(sb, "commons-codec", new Section() { public String run() {
            byte[] data = "bakecraft".getBytes(StandardCharsets.UTF_8);
            return "commons-codec sha256=" + DigestUtils.sha256Hex(data)
                 + " sha1=" + DigestUtils.sha1Hex(data).substring(0, 16)
                 + " md5=" + DigestUtils.md5Hex(data)
                 + " b64=" + Base64.encodeBase64String(data)
                 + " hex=" + Hex.encodeHexString(new byte[] {0x1a, 0x2b}) + "\n";
        }});
        section(sb, "commons-compress", new Section() { public String run() throws Exception {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            ZipArchiveOutputStream zos = new ZipArchiveOutputStream(bos);
            byte[] payload = "chunk-data-0123456789".getBytes(StandardCharsets.UTF_8);
            ZipArchiveEntry entry = new ZipArchiveEntry("region/r.0.0.mca");
            entry.setSize(payload.length);
            zos.putArchiveEntry(entry);
            zos.write(payload);
            zos.closeArchiveEntry();
            zos.finish();
            zos.close();
            ZipArchiveInputStream zis = new ZipArchiveInputStream(
                new ByteArrayInputStream(bos.toByteArray()));
            ZipArchiveEntry read = zis.getNextZipEntry();
            String roundtrip = IOUtils.toString(zis, "UTF-8");
            zis.close();
            return "commons-compress zip=" + bos.size() + "B entry=" + read.getName()
                 + " roundtrip=" + roundtrip + "\n";
        }});

        section(sb, "tls-provider", new Section() { public String run() throws Exception {
            javax.net.ssl.SSLContext ctx =
                javax.net.ssl.SSLContext.getInstance("TLS");
            ctx.init(null, null, null);
            return "tls context=" + ctx.getProtocol()
                 + " provider=" + ctx.getProvider().getName()
                 + " socketFactory=" + (ctx.getSocketFactory() != null) + "\n";
        }});

        // ---- httpclient (request building only, no network) -------------
        section(sb, "httpclient", new Section() { public String run() throws Exception {
            java.net.URI uri = new URIBuilder()
                .setScheme("https").setHost("sessionserver.mojang.com")
                .setPath("/session/minecraft/hasJoined")
                .addParameter("username", "Brandon")
                .build();
            HttpGet get = new HttpGet(uri);
            get.setHeader("User-Agent", "BakeCraft");
            HttpPost post = new HttpPost("https://authserver.mojang.com/authenticate");
            post.setEntity(new StringEntity("{\"agent\":\"Minecraft\"}",
                StandardCharsets.UTF_8));
            BasicHttpResponse response =
                new BasicHttpResponse(HttpVersion.HTTP_1_1, 200, "OK");
            response.setEntity(new StringEntity("{\"id\":\"abc\"}", StandardCharsets.UTF_8));
            String body = EntityUtils.toString(response.getEntity(), "UTF-8");
            CloseableHttpClient client = HttpClients.custom()
                .setUserAgent("BakeCraft").build();
            client.close();
            return "httpclient get=" + get.getMethod() + " " + get.getURI().getHost()
                 + get.getURI().getPath()
                 + " post=" + post.getMethod()
                 + " resp=" + response.getStatusLine().getStatusCode() + " " + body + "\n";
        }});

        // ---- logging: commons-logging, log4j api + core -----------------
        section(sb, "commons-logging", new Section() { public String run() {
            Log log = LogFactory.getLog("BakeCraftStep3");
            log.info("commons-logging hello from BakeCraft Step 3");
            return "commons-logging impl=" + log.getClass().getName()
                 + " info=" + log.isInfoEnabled() + "\n";
        }});
        section(sb, "log4j-api", new Section() { public String run() {
            System.setProperty("log4j2.disable.jmx", "true");
            System.setProperty("log4j.shutdownHookEnabled", "false");
            Logger log = LogManager.getLogger("BakeCraftStep3");
            log.info("log4j hello {}", Integer.valueOf(42));
            return "log4j-api impl=" + log.getClass().getName()
                 + " level=" + log.getLevel() + " info=" + log.isInfoEnabled() + "\n";
        }});
        section(sb, "log4j-core", new Section() { public String run() {
            LoggerContext ctx = (LoggerContext) LogManager.getContext(false);
            Configurator.setLevel("BakeCraftStep3", Level.DEBUG);
            Logger log = LogManager.getLogger("BakeCraftStep3");
            log.debug("log4j-core debug line");
            return "log4j-core ctx=" + ctx.getName()
                 + " config=" + ctx.getConfiguration().getName()
                 + " level=" + log.getLevel() + "\n";
        }});

        // ---- icu4j -------------------------------------------------------
        section(sb, "icu-locale", new Section() { public String run() {
            ULocale locale = new ULocale("en_CA");
            NumberFormat fmt = NumberFormat.getCurrencyInstance(locale);
            return "icu locale=" + locale.getDisplayName(ULocale.ENGLISH)
                 + " currency=" + fmt.format(1234.5) + "\n";
        }});
        section(sb, "icu-translit", new Section() { public String run() {
            Transliterator t = Transliterator.getInstance("Any-Latin; Latin-ASCII");
            return "icu translit cafe=" + t.transliterate("café")
                 + " naive=" + t.transliterate("naïve") + "\n";
        }});

        // ---- authlib -----------------------------------------------------
        section(sb, "authlib-profile", new Section() { public String run() {
            UUID id = UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5");
            GameProfile profile = new GameProfile(id, "Brandon");
            profile.getProperties().put("textures",
                new Property("textures", "dGV4dHVyZQ=="));
            return "authlib profile=" + profile.getName()
                 + " id=" + profile.getId()
                 + " props=" + profile.getProperties().size()
                 + " complete=" + profile.isComplete() + "\n";
        }});
        section(sb, "authlib-uuid", new Section() { public String run() {
            UUID id = UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5");
            String flat = UUIDTypeAdapter.fromUUID(id);
            UUID back = UUIDTypeAdapter.fromString(flat);
            return "authlib uuid flat=" + flat + " roundtrip=" + id.equals(back) + "\n";
        }});

        // ---- patchy ------------------------------------------------------
        // BlockedServers is deliberately not touched: its static init
        // fetches the blocked-servers list over the network.
        section(sb, "patchy", new Section() { public String run() {
            LegacyXMLLayout layout = LegacyXMLLayout.createLayout(
                false, false, false, false, null, Charset.forName("UTF-8"));
            String jndi = new org.apache.logging.log4j.core.lookup.JndiLookup()
                .lookup(null, "ldap://example.invalid/x");
            return "patchy layout=" + layout.getClass().getSimpleName()
                 + " contentType=" + layout.getContentType()
                 + " jndiLookup=" + jndi + "\n";
        }});

        return sb.toString();
    }

    @Override
    public boolean didFinishLaunching(UIApplication app, UIApplicationLaunchOptions opts) {
        String text;
        try {
            text = "BakeCraft Step 3\nfastutil + remaining 1.16.5 libraries, AOT\n"
                 + "No JVM, no JIT, no network\n" + runLibs();
        } catch (Throwable t) {
            text = "BakeCraft Step 3 FAILED\n" + trace(t);
        }
        try {
            File docs = new File(System.getProperty("user.home"), "Documents");
            docs.mkdirs();
            FileWriter w = new FileWriter(new File(docs, "result.txt"));
            w.write(text + "\n");
            w.close();
        } catch (Exception e) {
            text += "\nresult.txt failed: " + e;
        }

        CGRect bounds = UIScreen.getMainScreen().getBounds();
        window = new UIWindow(bounds);
        UIViewController vc = new UIViewController();
        vc.getView().setBackgroundColor(UIColor.black());
        UITextView view = new UITextView(bounds);
        view.setText(text);
        view.setTextColor(UIColor.green());
        view.setBackgroundColor(UIColor.black());
        view.setFont(UIFont.getFont("Menlo", 9));
        view.setEditable(false);
        vc.getView().addSubview(view);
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
