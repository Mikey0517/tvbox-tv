package com.github.catvod.crawler;

/** spider jar 里普遍会调用的日志类。 */
public class SpiderDebug {

    public static void log(String msg) {
        android.util.Log.d("Spider", msg == null ? "" : msg);
    }

    public static void log(String tag, String msg) {
        android.util.Log.d("Spider-" + (tag == null ? "" : tag), msg == null ? "" : msg);
    }

    public static void log(Throwable throwable) {
        android.util.Log.e("Spider", throwable == null ? "" : throwable.getMessage(), throwable);
    }
}
