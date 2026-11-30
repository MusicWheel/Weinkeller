package ch.reinhard.weinkeller.ai

import android.util.Base64
import ch.reinhard.weinkeller.data.Settings
import ch.reinhard.weinkeller.model.Wine
import ch.reinhard.weinkeller.pairing.DishProfile
import ch.reinhard.weinkeller.pairing.Recommendation
import ch.reinhard.weinkeller.pairing.WineFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Optionaler, kostenpflichtiger Anbieter: Claude API (Anthropic) mit eingebauter Websuche. */
class ClaudeClient(private val settings: Settings) : WineAi {

    override val name = "Claude"

    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    override val isConfigured: Boolean get() = settings.claudeApiKey.isNotBlank()

    private fun post(body: JSONObject): JSONObject {
        if (!isConfigured) throw AiException("Kein Claude-API-Schlüssel hinterlegt (Einstellungen).")
        val req = Request.Builder()
            .url("https://api.anthropic.com/v1/messages")
            .header("x-api-key", settings.claudeApiKey)
            .header("anthropic-version", "2023-06-01")
            .header("content-type", "application/json")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
        http.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val msg = runCatching { JSONObject(text).getJSONObject("error").getString("message") }.getOrDefault(text.take(300))
                throw WinePrompts.httpError(resp.code, msg)
            }
            return JSONObject(text)
        }
    }

    /** Schickt eine Anfrage; setzt sie bei stop_reason "pause_turn" (lange Websuche) fort. */
    private fun converse(system: String, userContent: JSONArray, tools: JSONArray?, maxTokens: Int): Pair<String, List<String>> {
        val messages = JSONArray().put(JSONObject().put("role", "user").put("content", userContent))
        val texts = StringBuilder()
        val urls = LinkedHashSet<String>()
        repeat(4) {
            val body = JSONObject()
                .put("model", settings.claudeModel)
                .put("max_tokens", maxTokens)
                .put("system", system)
                .put("messages", messages)
            if (tools != null) body.put("tools", tools)
            val resp = post(body)
            val content = resp.optJSONArray("content") ?: JSONArray()
            for (i in 0 until content.length()) {
                val block = content.getJSONObject(i)
                if (block.optString("type") == "text") {
                    texts.append(block.optString("text"))
                    block.optJSONArray("citations")?.let { c ->
                        for (k in 0 until c.length()) c.getJSONObject(k).optString("url").takeIf { it.isNotBlank() }?.let(urls::add)
                    }
                }
            }
            if (resp.optString("stop_reason") != "pause_turn") return texts.toString() to urls.toList()
            messages.put(JSONObject().put("role", "assistant").put("content", content))
        }
        return texts.toString() to urls.toList()
    }

    private fun text(t: String) = JSONArray().put(JSONObject().put("type", "text").put("text", t))

    override suspend fun analyzeLabel(jpeg: ByteArray, extraHint: String): LabelResult = withContext(Dispatchers.IO) {
        val content = JSONArray()
            .put(JSONObject().put("type", "image").put("source", JSONObject()
                .put("type", "base64").put("media_type", "image/jpeg")
                .put("data", Base64.encodeToString(jpeg, Base64.NO_WRAP))))
            .put(JSONObject().put("type", "text").put("text", WinePrompts.labelPrompt(true, extraHint)))
        val tools = JSONArray().put(JSONObject().put("type", "web_search_20250305").put("name", "web_search").put("max_uses", 5))
        val (t, urls) = converse(WinePrompts.labelSystem, content, tools, 4000)
        WinePrompts.parseLabel(WinePrompts.extractJson(t), urls, webSearched = true)
    }

    override suspend fun extractFromPages(known: Wine, pages: List<WebPage>): LabelResult = withContext(Dispatchers.IO) {
        val (t, _) = converse(WinePrompts.labelSystem, text(WinePrompts.pagesPrompt(known, pages)), null, 4000)
        WinePrompts.parseLabel(WinePrompts.extractJson(t), pages.map { it.url }.take(2), webSearched = true)
    }

    override suspend fun recommend(dish: String, profile: DishProfile, filter: WineFilter, candidates: List<Recommendation>): AiRecommendation =
        withContext(Dispatchers.IO) {
            val (t, _) = converse(WinePrompts.recommendSystem, text(WinePrompts.recommendPrompt(dish, profile, filter, candidates)), null, 1500)
            WinePrompts.parseRecommend(WinePrompts.extractJson(t), candidates)
        }

    override suspend fun test(): String = withContext(Dispatchers.IO) {
        converse("Antworte mit einem Wort.", text("Sag 'Prost'."), null, 20).first.trim()
    }
}
