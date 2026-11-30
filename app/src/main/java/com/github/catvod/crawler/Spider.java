package com.github.catvod.crawler;

import android.content.Context;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * TVBox / CatVodSpider 的 Spider 基类。
 *
 * 远程 spider jar 里的 csp_XXX 类都继承这个类，方法签名必须与官方完全一致，
 * 否则反射调用会抛 NoSuchMethodError。这里只保留协议方法，不做任何实现。
 */
public abstract class Spider {

    /** 部分第三方包在静态块/构造器里直接用这个字段，宿主必须先赋值。 */
    public static Context context;

    public void init(Context context) {
    }

    public void init(Context context, String extend) {
        init(context);
    }

    public String homeContent(boolean filter) {
        return "";
    }

    public String homeVideoContent() {
        return "";
    }

    public String categoryContent(String tid, String pg, boolean filter, HashMap<String, String> extend) {
        return "";
    }

    public String detailContent(List<String> ids) {
        return "";
    }

    public String searchContent(String key, boolean quick) {
        return "";
    }

    public String searchContent(String key, boolean quick, String pg) {
        return "";
    }

    public String playerContent(String flag, String id, List<String> vipFlags) {
        return "";
    }

    public boolean manualVideoCheck() {
        return false;
    }

    public boolean isVideoFormat(String url) {
        return false;
    }

    public Object[] proxyLocal(Map<String, String> params) {
        return null;
    }

    public void destroy() {
    }
}
