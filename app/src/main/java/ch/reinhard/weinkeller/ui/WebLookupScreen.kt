package ch.reinhard.weinkeller.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddTask
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ch.reinhard.weinkeller.WineViewModel
import org.json.JSONTokener
import java.net.URLEncoder

private val engines = listOf(
    "Google" to "https://www.google.com/search?hl=de&q=",
    "DuckDuckGo" to "https://duckduckgo.com/?kl=ch-de&q=",
    "Vivino" to "https://www.vivino.com/search/wines?q=",
    "Wine-Searcher" to "https://www.wine-searcher.com/find/",
)

private fun searchUrl(engine: Int, query: String): String {
    val base = engines[engine].second
    val q = query.trim()
    return base + if (base.contains("wine-searcher")) q.replace(' ', '+') else URLEncoder.encode(q, "UTF-8")
}

/** Liest Titel + sichtbaren Text der aktuellen Seite. */
private const val READ_PAGE_JS =
    "(function(){var b=document.body;return (document.title||'')+'\\n'+(b?b.innerText:'');})()"

/**
 * Websuche im Browser des Geräts (Android-WebView = Chrome-Engine).
 * Der Benutzer öffnet passende Seiten und übernimmt sie; danach wertet die KI den Text aus.
 */
@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebLookupScreen(vm: WineViewModel, onBack: () -> Unit) {
    val d by vm.draft.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val focus = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf((d.wine.searchQuery.ifBlank { "Wein" }) + " Wein") }
    var engine by rememberSaveable { mutableIntStateOf(0) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var url by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var canGoBack by remember { mutableStateOf(false) }

    fun search() {
        focus.clearFocus()
        webView?.loadUrl(searchUrl(engine, query))
    }

    BackHandler(enabled = canGoBack) { webView?.goBack() }
    DisposableEffect(Unit) { onDispose { webView?.destroy(); webView = null } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title.ifBlank { "Im Web suchen" }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") } },
                actions = {
                    IconButton(onClick = {
                        if (url.startsWith("http")) ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }) { Icon(Icons.Default.OpenInBrowser, "In Chrome öffnen") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BurgundDark, titleContentColor = Color.White,
                    navigationIconContentColor = Color.White, actionIconContentColor = Color.White)
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp, shadowElevation = 6.dp) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (d.webPages.isEmpty()) "Öffne eine Seite zu diesem Wein (Weingut, Händler, Vivino …) und tippe auf „Seite übernehmen“."
                        else "Übernommen: " + d.webPages.joinToString(" · ") { Uri.parse(it.url).host?.removePrefix("www.") ?: it.title },
                        style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val wv = webView ?: return@OutlinedButton
                                val pageUrl = wv.url ?: url
                                val pageTitle = wv.title ?: title
                                wv.evaluateJavascript(READ_PAGE_JS) { raw ->
                                    val text = runCatching { JSONTokener(raw).nextValue() as? String }.getOrNull().orEmpty()
                                    vm.addWebPage(pageUrl, pageTitle, text)
                                }
                            },
                            enabled = !loading && url.startsWith("http"),
                            modifier = Modifier.weight(1f)
                        ) { Icon(Icons.Default.AddTask, null); Spacer(Modifier.width(4.dp)); Text("Seite übernehmen") }
                        Button(
                            onClick = { vm.enrichFromWeb(); onBack() },
                            enabled = d.webPages.isNotEmpty() && vm.aiConfigured,
                            modifier = Modifier.weight(1f)
                        ) { Icon(Icons.Default.AutoAwesome, null); Spacer(Modifier.width(4.dp)); Text("Auswerten") }
                    }
                    if (!vm.aiConfigured) Text("Zum Auswerten wird ein KI-Schlüssel benötigt. Lesen und von Hand übertragen geht auch ohne.",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, null) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { search() }),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)
            )
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                engines.forEachIndexed { i, (name, _) ->
                    FilterChip(selected = engine == i, onClick = { engine = i; search() }, label = { Text(name) })
                }
            }
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth()) else Spacer(Modifier.height(4.dp))
            AndroidView(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                factory = { c ->
                    WebView(c).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                val scheme = request.url.scheme ?: return true
                                if (scheme == "http" || scheme == "https") return false
                                // intent://, market:// usw. nicht im WebView öffnen
                                runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, request.url)) }
                                return true
                            }
                            override fun onPageStarted(view: WebView, u: String?, favicon: Bitmap?) {
                                loading = true; url = u.orEmpty()
                            }
                            override fun onPageFinished(view: WebView, u: String?) {
                                loading = false; url = u.orEmpty(); title = view.title.orEmpty(); canGoBack = view.canGoBack()
                            }
                            override fun doUpdateVisitedHistory(view: WebView, u: String?, isReload: Boolean) {
                                url = u.orEmpty(); canGoBack = view.canGoBack()
                            }
                        }
                        webView = this
                        loadUrl(searchUrl(engine, query))
                    }
                }
            )
        }
    }
}
