package com.github.catvod.net;

import com.example.tvbox.spider.HostBridge;

import java.util.Map;

/** spider jar 常用的网络门面，转发到宿主实现。 */
public class OkHttp {

    public static String string(String url) {
        return HostBridge.httpString(url, null);
    }

    public static String string(String url, Map<String, String> headers) {
        return HostBridge.httpString(url, headers);
    }

    public static String string(String url, Map<String, String> headers, Map<String, String> params) {
        return HostBridge.httpString(url, headers);
    }

    public static String post(String url, String body, String contentType) {
        return HostBridge.httpPost(url, body, contentType);
    }
}
