package com.example.tvbox.data

import org.json.JSONObject

/**
 * 解析 TVBox 的 filter 结构（配置里的 site.filter，或 spider homeContent 返回的 filters）：
 *
 * { "1": [ {"key":"area","name":"地区","value":[{"n":"大陆","v":"大陆"}]},
 *          {"key":"year","name":"年代","value":["2024","2023"]} ] }
 *
 * key 是分类 typeId；value 既可以是 {n,v} 对象，也可以是纯字符串。
 */
fun parseFilterJson(root: JSONObject?): Map<String, List<FilterGroup>> {
    if (root == null) return emptyMap()
    val out = LinkedHashMap<String, List<FilterGroup>>()
    for (tid in root.keys()) {
        val array = root.optJSONArray(tid) ?: continue
        val groups = ArrayList<FilterGroup>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val key = obj.optString("key")
            if (key.isBlank()) continue
            val values = ArrayList<FilterValue>()
            val valueArray = obj.optJSONArray("value")
            if (valueArray != null) {
                for (j in 0 until valueArray.length()) {
                    when (val raw = valueArray.opt(j)) {
                        is JSONObject -> {
                            val v = raw.optString("v")
                            val n = raw.optString("n").ifBlank { v }
                            if (v.isNotBlank()) values.add(FilterValue(n, v))
                        }
                        is String -> if (raw.isNotBlank()) values.add(FilterValue(raw, raw))
                    }
                }
            }
            if (values.isNotEmpty()) {
                groups.add(FilterGroup(key = key, name = obj.optString("name").ifBlank { key }, values = values))
            }
        }
        if (groups.isNotEmpty()) out[tid] = groups
    }
    return out
}
