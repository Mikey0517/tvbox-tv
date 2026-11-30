package com.github.catvod.utils;

import org.json.JSONArray;
import org.json.JSONObject;

/** spider jar 常用的 JSON 便捷方法。 */
public class Json {

    public static JSONObject parse(String json) {
        try {
            return new JSONObject(json);
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    public static JSONArray parseArray(String json) {
        try {
            return new JSONArray(json);
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    public static String getString(JSONObject obj, String key) {
        return obj == null ? "" : obj.optString(key);
    }

    public static int getInt(JSONObject obj, String key) {
        return obj == null ? 0 : obj.optInt(key);
    }

    public static boolean getBoolean(JSONObject obj, String key) {
        return obj != null && obj.optBoolean(key);
    }
}
