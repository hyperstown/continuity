import android.app.UiAutomation;
import android.graphics.Point;
import android.os.Build;
import android.os.SystemClock;
import android.view.Display;
import android.view.accessibility.AccessibilityNodeInfo;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;
import java.util.concurrent.TimeoutException;

/**
 * Runs on the test device and lists the views on the screen each time it reads a line, in the format of "uiautomator dump".
 * That command takes two seconds each time: it starts anew and then waits until nothing has changed for a second.
 *
 * <p>An answer is the number of its bytes on a line, then the bytes. There are none while something on the screen moves.
 */
public final class ScreenReader {

    /** How long nothing may change before the views are read, and after that. Apps report a change up to 100 ms late. */
    private static final long QUIET_MILLIS = 280;
    private static final long REPORT_MILLIS = 120;
    private static final long PATIENCE_MILLIS = 5000;

    /** When something on the screen has changed the last time. */
    private static volatile long changed;

    public static void main(String[] arguments) throws Exception {
        // The classes behind the command. They are on the device, but not in the SDK.
        Class<?> wrapperClass = Class.forName("com.android.uiautomator.core.UiAutomationShellWrapper");
        Object wrapper = wrapperClass.getConstructor().newInstance();
        wrapperClass.getMethod("connect").invoke(wrapper);
        wrapperClass.getMethod("setCompressedLayoutHierarchy", boolean.class).invoke(wrapper, false);
        UiAutomation automation = (UiAutomation) wrapperClass.getMethod("getUiAutomation").invoke(wrapper);
        automation.setOnAccessibilityEventListener(event -> changed = event.getEventTime());

        File file = File.createTempFile("continuity-ui", ".xml", new File("/data/local/tmp"));
        PrintStream out = new PrintStream(System.out, false, "UTF-8");
        BufferedReader requests = new BufferedReader(new InputStreamReader(System.in));
        try {
            while (requests.readLine() != null) {
                byte[] views = read(automation, file);
                out.println(views.length);
                out.write(views, 0, views.length);
                out.flush();
            }
        } finally {
            file.delete();
            wrapperClass.getMethod("disconnect").invoke(wrapper);
            System.exit(0);
        }
    }

    private static byte[] read(UiAutomation automation, File file) throws Exception {
        try {
            automation.waitForIdle(QUIET_MILLIS, PATIENCE_MILLIS);
        } catch (TimeoutException e) {
            return new byte[0];
        }
        long start = SystemClock.uptimeMillis();
        AccessibilityNodeInfo root = automation.getRootInActiveWindow();
        if (root == null) {
            return new byte[0];
        }
        Object displays = Class.forName("android.hardware.display.DisplayManagerGlobal").getMethod("getInstance").invoke(null);
        Display display = (Display) displays.getClass().getMethod("getRealDisplay", int.class).invoke(displays, Display.DEFAULT_DISPLAY);
        Point size = new Point();
        if (Build.VERSION.SDK_INT < 30) {
            display.getSize(size);
        } else {
            display.getRealSize(size);
        }
        Method dump = Class.forName("com.android.uiautomator.core.AccessibilityNodeInfoDumper")
                .getMethod("dumpWindowToFile", AccessibilityNodeInfo.class, File.class, int.class, int.class, int.class);
        dump.invoke(null, root, file, display.getRotation(), size.x, size.y);
        // The views are read one after the other. Of a list that appears meanwhile, the first rows would be missing.
        Thread.sleep(REPORT_MILLIS);
        if (changed >= start) {
            return new byte[0];
        }
        try (Scanner content = new Scanner(file, "UTF-8").useDelimiter("\\A")) {
            return content.hasNext() ? content.next().getBytes(StandardCharsets.UTF_8) : new byte[0];
        }
    }
}
