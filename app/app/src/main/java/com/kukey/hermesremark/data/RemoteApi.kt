package com.kukey.hermesremark.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

data class MemoPage(val items: List<Memo>, val maxRev: Long, val hasMore: Boolean)

/**
 * HTTP 客户端。
 *
 * 服务器地址由用户在设置页填（可以是任意 IP / 域名），所以这里**不做主机名校验**：
 * 信任链由 `res/xml/network_security_config.xml` 里固定的私有 CA 保证（包内 pin），
 * 拿不到那把 CA 私钥就签不出能被接受的证书，主机名再匹配也没有额外意义。
 * 对应地，服务器证书的 SAN 不需要写入具体 IP，仓库里也就没有 IP 可泄露。
 */
private fun pinnedClient(): OkHttpClient = OkHttpClient.Builder()
    .hostnameVerifier { _, _ -> true }
    .build()

class RemoteApi(
    private val tokens: Tokens,
    private val client: OkHttpClient = pinnedClient(),
) {
    suspend fun health(baseUrl: String): Boolean = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("${baseUrl.trimEnd('/')}/api/health").build()
        client.newCall(request).execute().use { response ->
            response.isSuccessful && response.body?.string()?.let { JSONObject(it).optBoolean("ok") } == true
        }
    }
    suspend fun memos(since: Long): MemoPage = withContext(Dispatchers.IO) {
        val request = authorized("${tokens.baseUrl}/api/memos?since_rev=$since&limit=500").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            val data = JSONObject(response.body!!.string()).getJSONObject("data")
            val array = data.getJSONArray("items")
            MemoPage((0 until array.length()).map { parseMemo(array.getJSONObject(it)) }, data.getLong("max_rev"), data.getBoolean("has_more"))
        }
    }
    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        val request = authorized("${tokens.baseUrl}/api/memos/$id").delete().build()
        client.newCall(request).execute().use { if (!it.isSuccessful) error("HTTP ${it.code}") }
    }
    private fun authorized(url: String) = Request.Builder().url(url).header("Authorization", "Bearer ${tokens.token}")
    private fun parseMemo(o: JSONObject) = Memo(
        o.getString("id"), o.getString("type"), o.getString("title"), o.getString("body"),
        o.optLongOrNull("due_at"), o.getBoolean("done"), o.getBoolean("pinned"),
        o.getLong("created_at"), o.getLong("updated_at"), o.optLongOrNull("deleted_at"), o.getLong("rev")
    )
    private fun JSONObject.optLongOrNull(key: String) = if (isNull(key)) null else getLong(key)
}
