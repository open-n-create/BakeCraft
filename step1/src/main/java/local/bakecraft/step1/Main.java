package local.bakecraft.step1;

import org.robovm.apple.coregraphics.CGRect;
import org.robovm.apple.foundation.Foundation;
import org.robovm.apple.foundation.NSAutoreleasePool;
import org.robovm.apple.uikit.NSTextAlignment;
import org.robovm.apple.uikit.UIApplication;
import org.robovm.apple.uikit.UIApplicationDelegateAdapter;
import org.robovm.apple.uikit.UIApplicationLaunchOptions;
import org.robovm.apple.uikit.UIColor;
import org.robovm.apple.uikit.UILabel;
import org.robovm.apple.uikit.UIScreen;
import org.robovm.apple.uikit.UIViewController;
import org.robovm.apple.uikit.UIWindow;

import java.io.File;
import java.io.FileWriter;

public class Main extends UIApplicationDelegateAdapter {
    private UIWindow window;

    @Override
    public boolean didFinishLaunching(UIApplication application, UIApplicationLaunchOptions launchOptions) {
        long start = System.nanoTime();
        long sum = 0;
        for (int i = 0; i < 2000000; i++) {
            sum += (long) i * 31L;
        }
        double ms = (System.nanoTime() - start) / 1000000.0;
        String text = "BakeCraft Step 1\nJava AOT via MobiVM\nNo JVM, no JIT\nsum=" + sum + "\nloopMs=" + ms;

        try {
            File docs = new File(Foundation.NSHomeDirectory(), "Documents");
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
        UILabel label = new UILabel(bounds);
        label.setText(text);
        label.setTextColor(UIColor.green());
        label.setTextAlignment(NSTextAlignment.Center);
        label.setNumberOfLines(0);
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
