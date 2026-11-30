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

/**
 * Mistral AI (La Plateforme). Mit dem kostenlosen „Experiment“-Plan nutzbar.
 *
 * Etikett: zuerst über die Conversations-API mit eingebauter Websuche (web_search).
 * Ist die Websuche im Plan nicht freigeschaltet, wird automatisch auf die normale
 * Chat-API ohne Websuche ausgewichen – dann stammen die Weindaten aus dem Wissen des Modells.
 */
class MistralClient(private val settings: Settings) : WineAi {

    override val name = "Mistral"

    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    override val isConfigured: Boolean get() = settings.mistralApiKey.isNotBlank()

    private class HttpFail(val code: Int, val msg: String) : Exception(msg)

    private fun post(path: String, body: JSONObject): JSONObject {
        if (!isConfigured) throw AiException("Kein Mistral-API-Schlüssel hinterlegt (Einstellungen).")
        val req = Request.Builder()
            .url("https://api.mistral.ai/v1/$path")
            .header("Authorization", "Bearer " + settings.mistralApiKey)
            .header("Accept", "application/json")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
        http.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val msg = runCatching {
                    val o = JSONObject(text)
                    o.optString("message").ifBlank { o.optJSONObject("error")?.optString("message").orEmpty() }.ifBlank { o.optString("detail") }
                }.getOrNull()?.ifBlank { null } ?: text.take(300)
                throw HttpFail(resp.code, msg)
            }
            return JSONObject(text)
        }
    }

    private fun imageDataUrl(jpeg: ByteArray) = "data:image/jpeg;base64," + Base64.encodeToString(jpeg, Base64.NO_WRAP)

    /** Chat-Completions (ohne Websuche). Liefert den Antworttext. */
    private fun chat(system: String, userContent: Any, json: Boolean): String {
        val body = JSONObject()
            .put("model", settings.mistralModel)
            .put("temperature", 0.2)
            .put("messages", JSONArray()
                .put(JSONObject().put("role", "system").put("content", system))
                .put(JSONObject().put("role", "user").put("content", userContent)))
        if (json) body.put("response_format", JSONObject().put("type", "json_object"))
        val resp = try { post("chat/completions", body) } catch (e: HttpFail) { throw WinePrompts.httpError(e.code, e.msg) }
        val content = resp.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.opt("content")
        return when (content) {
            is String -> content
            is JSONArray -> (0 until content.length()).joinToString("") { content.optJSONObject(it)?.optString("text").orEmpty() }
            else -> ""
        }
    }

    /** Conversations-API mit Websuche. Liefert Text + Quellen-URLs. */
    private fun conversationWithSearch(system: String, userContent: JSONArray): Pair<String, List<String>> {
        val body = JSONObject()
            .put("model", settings.mistralModel)
            .put("instructions", system)
            .put("inputs", JSONArray().put(JSONObject().put("role", "user").put("content", userContent)))
            .put("tools", JSONArray().put(JSONObject().put("type", "web_search")))
            .put("store", false)
        val resp = post("conversations", body)
        val texts = StringBuilder()
        val urls = LinkedHashSet<String>()
        val outputs = resp.optJSONArray("outputs") ?: JSONArray()
        for (i in 0 until outputs.length()) {
            val o = outputs.optJSONObject(i) ?: continue
            if (o.optString("type") != "message.output") continue
            when (val c = o.opt("content")) {
                is String -> texts.append(c)
                is JSONArray -> for (k in 0 until c.length()) {
                    val chunk = c.optJSONObject(k) ?: continue
                    when (chunk.optString("type")) {
                        "text" -> texts.append(chunk.optString("text"))
                        "tool_reference" -> chunk.optString("url").takeIf { it.startsWith("http") }?.let(urls::add)
                    }
                }
            }
        }
        return texts.toString() to urls.toList()
    }

    override suspend fun analyzeLabel(jpeg: ByteArray, extraHint: String): LabelResult = withContext(Dispatchers.IO) {
        val image = imageDataUrl(jpeg)

        // 1. Versuch: mit Websuche
        try {
            val content = JSONArray()
                .put(JSONObject().put("type", "text").put("text", WinePrompts.labelPrompt(true, extraHint)))
                .put(JSONObject().put("type", "image_url").put("image_url", image))
            val (text, urls) = conversationWithSearch(WinePrompts.labelSystem, content)
            if (text.contains('{')) return@withContext WinePrompts.parseLabel(WinePrompts.extractJson(text), urls, webSearched = true)
        } catch (e: HttpFail) {
            if (e.code == 401) throw WinePrompts.httpError(401, e.msg)
            // 403/400/404/429 usw.: Websuche im Plan nicht verfügbar → ohne Websuche weiter
        } catch (_: AiException) {
            // Antwort nicht auswertbar → ohne Websuche nochmals
        }

        // 2. Fallback: Bild + Modellwissen
        val content = JSONArray()
            .put(JSONObject().put("type", "text").put("text", WinePrompts.labelPrompt(false, extraHint)))
            .put(JSONObject().put("type", "image_url").put("image_url", image))
        val text = chat(WinePrompts.labelSystem, content, json = true)
        WinePrompts.parseLabel(WinePrompts.extractJson(text), emptyList(), webSearched = false)
    }

    override suspend fun extractFromPages(known: Wine, pages: List<WebPage>): LabelResult = withContext(Dispatchers.IO) {
        val text = chat(WinePrompts.labelSystem, WinePrompts.pagesPrompt(known, pages), json = true)
        WinePrompts.parseLabel(WinePrompts.extractJson(text), pages.map { it.url }.take(2), webSearched = true)
    }

    override suspend fun recommend(dish: String, profile: DishProfile, filter: WineFilter, candidates: List<Recommendation>): AiRecommendation =
        withContext(Dispatchers.IO) {
            val text = chat(WinePrompts.recommendSystem, WinePrompts.recommendPrompt(dish, profile, filter, candidates), json = true)
            WinePrompts.parseRecommend(WinePrompts.extractJson(text), candidates)
        }

    override suspend fun test(): String = withContext(Dispatchers.IO) {
        chat("Antworte mit einem Wort.", "Sag 'Prost'.", json = false).trim()
    }
}
