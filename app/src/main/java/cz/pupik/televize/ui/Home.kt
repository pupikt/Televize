package cz.pupik.televize.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cz.pupik.televize.data.TvApp
import cz.pupik.televize.data.WeatherApi
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val CS = Locale("cs", "CZ")
private val INK = Color(0xFF0B1020)

/** Hlavní obrazovka ve stylu Apple TV: dům na pozadí, hodiny, jeden řádek o domácnosti a dole skleněná lišta. */
@Composable
fun HomeScreen(ui: Ui) {
    val first = remember { FocusRequester() }
    LaunchedEffect(ui.favApps.size, ui.homeFocusTick) {
        delay(60); runCatching { first.requestFocus() }
    }
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) { now = Date(); delay(60_000 - System.currentTimeMillis() % 60_000 + 50) }
    }
    // co se děje doma + obrázek domu – každých 30 s, jen když je obrazovka vidět a telka propojená s Domácností
    val link by cz.pupik.televize.night.Link.state.collectAsState()
    val paired = link.paired || ui.prefs.linkPaired
    LaunchedEffect(paired, ui.resumed) {
        if (previewMode) return@LaunchedEffect
        if (!paired) { delay(4000); if (ui.prefs.linkToken.isBlank()) ui.forgetObraz() else runCatching { ui.lastObraz() }; return@LaunchedEffect }
        if (!ui.resumed) return@LaunchedEffect
        runCatching { ui.lastObraz() }
        while (true) { runCatching { ui.loadHouse() }; delay(30_000) }
    }
    // barvy a velké logo appky: až když se hne ovladačem a na appce se chvilku zůstane; po chvíli klidu zpátky dům
    LaunchedEffect(ui.focused, ui.moves) {
        if (previewMode) return@LaunchedEffect
        if (ui.moves == 0) { ui.brand = null; return@LaunchedEffect }
        delay(380)
        ui.brand = ui.focused
        delay(9000)
        ui.brand = null
    }

    // klidový režim: po chvíli nečinnosti zůstanou jen hodiny, počasí a dům
    val awake by animateFloatAsState(if (ui.idle) 0f else 1f, tween(1400, easing = FastOutSlowInEasing), label = "idle")
    val launch by animateFloatAsState(if (ui.launching != null) 0f else 1f, tween(260), label = "launch")
    val brandA by animateFloatAsState(if (ui.brand != null) 1f else 0f, spring(dampingRatio = 0.85f, stiffness = 170f), label = "brand")

    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 0.25f + 0.75f * launch }) {
        // ---- hodiny ----
        Column(
            Modifier.padding(start = 52.dp, top = 30.dp).enter(0).graphicsLayer {
                val k = 1f - 0.46f * brandA
                scaleX = k; scaleY = k; transformOrigin = TransformOrigin(0f, 0f)
            }
        ) {
            Roll(SimpleDateFormat("H:mm", CS).format(now), ts(86.sp, 250, spacing = (-3.5).sp))
            BasicText(
                SimpleDateFormat("EEEE d. MMMM", CS).format(now).replaceFirstChar { it.uppercase() },
                style = ts(17.sp, 550, C.text.copy(alpha = 0.86f)),
                modifier = Modifier.padding(start = 4.dp),
            )
            StatusLine(ui, now, Modifier.padding(start = 4.dp, top = 16.dp).graphicsLayer { alpha = 1f - brandA })
        }

        // ---- počasí: malá pilulka, po najetí ukáže další hodiny ----
        Box(Modifier.align(Alignment.TopEnd).padding(end = 46.dp, top = 40.dp).enter(90)) { WeatherPill(ui) }

        // ---- velké logo vybrané appky ----
        AnimatedContent(
            ui.brand,
            transitionSpec = { (fadeIn(tween(420)) + slideInVertically(tween(480, easing = FastOutSlowInEasing)) { it / 8 }) togetherWith fadeOut(tween(200)) },
            contentAlignment = Alignment.CenterStart,
            label = "logo",
            modifier = Modifier.align(Alignment.CenterStart).padding(start = 56.dp, bottom = 26.dp),
        ) { app ->
            if (app == null) Spacer(Modifier.size(320.dp, 1.dp))
            else Column {
                val l = app.logo
                if (l != null) Image(l, app.label, Modifier.width(if (l.width > l.height * 2.6f) 320.dp else 250.dp).height(124.dp), contentScale = ContentScale.Fit, alignment = Alignment.CenterStart)
                else BasicText(app.label, style = ts(52.sp, 800, spacing = (-1).sp), maxLines = 1)
                Spacer(Modifier.height(14.dp))
                BasicText("OK = spustit   ·   podržet = posunout", style = ts(14.sp, 600, C.dim))
            }
        }

        // ---- lišta ----
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp).enter(260, 40f).graphicsLayer { alpha = awake }) { Rail(ui, now, first) }
    }
}

/** Jeden řádek: co se doma děje, teplota v obýváku, večer i za jak dlouho telka usne. */
@Composable
private fun StatusLine(ui: Ui, now: Date, mod: Modifier) {
    val n = ui.night
    val h = ui.house
    val parts = buildList {
        if (h != null) {
            if (h.running.isEmpty()) add("Doma je klid") else addAll(h.running)
            h.rooms.firstOrNull { it.name.startsWith("Obýv") }?.temp?.let { add("v obýváku ${String.format(CS, "%.1f", it)}°") }
        }
        if (n.sleepEnd > 0) add("usne za ${((n.sleepEnd - now.time).coerceAtLeast(0) / 60_000 + 1)} min")
        else if (n.level < 0.999f) add("jas ${Math.round(n.level * 100)} %")
        if (!ui.accOn) add("ztlumení a tlačítko Domů zapni ve Večer")
        if (ui.lowDisk) add("v telce dochází místo – Nastavení → Údržba")
        if (ui.update != null) add("je tu nová verze")
    }
    if (parts.isEmpty()) return
    val busy = h != null && h.running.isNotEmpty()
    Row(mod, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).background(if (busy) Color(0xFF4ADE80) else Color.White.copy(alpha = .55f), pill()))
        Spacer(Modifier.width(9.dp))
        BasicText(parts.joinToString(" · ").replaceFirstChar { it.uppercase() }, style = ts(14.sp, 650), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(400.dp))
    }
}

/** Skleněná lišta: appky a tři kulatá tlačítka. */
@Composable
private fun ColumnScope.Rail(ui: Ui, now: Date, first: FocusRequester) {
    var tip by remember { mutableStateOf("") }
    val apps = ui.favApps
    // čtyři appky velké, víc se zmenší; hodně appek se posouvá do strany
    val w = ((580 - 13 * (apps.size - 1)) / apps.size.coerceAtLeast(1)).coerceIn(92, 136).dp
    Box(Modifier.align(Alignment.End).padding(end = 26.dp, bottom = 9.dp).height(20.dp)) { BasicText(tip, style = ts(15.sp, 700)) }
    Row(Modifier.railGlass().padding(horizontal = 15.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        val scroll = rememberScrollState()
        Row(Modifier.then(if (apps.size > 6) Modifier.width(620.dp).horizontalScroll(scroll) else Modifier), horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically) {
            if (apps.isEmpty()) PillButton("grid", "Vybrat aplikace", mod = Modifier.focusRequester(first)) { ui.screen = Screen.All }
            apps.forEachIndexed { i, app ->
                val up by animateFloatAsState(if (ui.focused == app || previewFocus == app.pkg) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 260f), label = "up")
                Box(Modifier.zIndex(up).graphicsLayer { translationY = -9.dp.toPx() * up }) { AppTile(
                    app, w, w * 0.5625f, ui,
                    onClick = { ui.open(app) }, onLong = { ui.moveFav(app, -1) },
                    mod = if (i == 0) Modifier.focusRequester(first) else Modifier, scale = 1.18f,
                ) }
            }
        }
        Spacer(Modifier.width(17.dp))
        Box(Modifier.width(1.dp).height(52.dp).background(Color.White.copy(alpha = .26f)))
        Spacer(Modifier.width(17.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            val n = ui.night
            val set = { t: String -> { f: Boolean -> if (f) tip = t else if (tip == t) tip = "" } }
            RoundButton("moon", ui, "dock-night", lit = n.level < 0.999f || n.sleepEnd > 0, onSel = set("Večer u telky")) { ui.nightOpen = true }
            RoundButton("grid", ui, "dock-apps", onSel = set("Všechny aplikace")) { ui.screen = Screen.All }
            RoundButton("gear", ui, "dock-set", onSel = set("Nastavení")) { ui.screen = Screen.Settings }
            if (ui.update != null) RoundButton("down", ui, "dock-up", lit = true, onSel = set(ui.updating?.let { "Stahuju ${Math.round(it * 100)} %" } ?: "Nainstalovat novou verzi")) { ui.installUpdate() }
        }
    }
}

/** Sklo lišty: starý Android neumí rozmazat pozadí, proto trochu víc matné, s odleskem hran. */
private fun Modifier.railGlass(): Modifier {
    val sh = rounded(30.dp)
    return this
        .background(Brush.linearGradient(listOf(Color.White.copy(alpha = .24f), Color.White.copy(alpha = .10f), Color.White.copy(alpha = .15f))), sh)
        .background(Color(0xFF10172E).copy(alpha = .34f), sh)
        .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = .62f), Color.White.copy(alpha = .12f), Color.White.copy(alpha = .26f))), sh)
}

@Composable
private fun RoundButton(icon: String, ui: Ui, id: String, lit: Boolean = false, onSel: (Boolean) -> Unit, onClick: () -> Unit) {
    Focusable(onClick = onClick, scale = 1.16f, onFocus = { ui.focused = null }, id = id) { f ->
        LaunchedEffect(f, ui.updating) { onSel(f) }
        Box(
            Modifier.size(46.dp).then(
                if (f) Modifier.shadow(16.dp, pill(), ambientColor = Color.White, spotColor = Color.White).background(Brush.verticalGradient(listOf(Color.White, Color(0xFFDDE3FF))), pill())
                else Modifier.background(if (lit) C.indigo.copy(alpha = .55f) else Color.White.copy(alpha = .13f), pill()).border(1.dp, Color.White.copy(alpha = .22f), pill())
            ),
            contentAlignment = Alignment.Center,
        ) { LineIcon(icon, 20.dp, if (f) INK else C.text) }
    }
}

@Composable
private fun WeatherPill(ui: Ui) {
    val w = ui.weather ?: return
    Focusable(onClick = { ui.loadWeather(true) }, scale = 1.04f, onFocus = { ui.focused = null }, id = "weather") { f ->
        Row(
            Modifier.railGlass().then(if (f) Modifier.border(2.dp, Color.White, rounded(30.dp)) else Modifier).padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WeatherIcon(w.code, w.day, 32.dp)
            Spacer(Modifier.width(9.dp))
            Column {
                Roll("${w.temp}°", ts(21.sp, 700))
                if (f) BasicText("${WeatherApi.describe(w.code)} · ↑ ${w.max}° ↓ ${w.min}°", style = ts(12.sp, 600, C.dim))
            }
            if (f && w.hours.isNotEmpty()) {
                Spacer(Modifier.width(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    w.hours.forEach { hr ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            BasicText(hr.time.removePrefix("0"), style = ts(12.sp, 600, C.dim))
                            WeatherIcon(hr.code, hr.day, 26.dp)
                            BasicText("${hr.temp}°", style = ts(14.sp, 700))
                        }
                    }
                }
            }
        }
    }
}

/** Dlaždice aplikace: logo pod sklem, při najetí se zvedne, rozzáří barvou aplikace a přejede po ní odlesk. */
@Composable
fun AppTile(
    app: TvApp, w: Dp, h: Dp, ui: Ui,
    onClick: () -> Unit, onLong: (() -> Unit)? = null,
    mod: Modifier = Modifier, star: Boolean = false, scale: Float = 1.14f,
) {
    val shape = rounded(if (w > 170.dp) 24.dp else 20.dp)
    val launching = ui.launching == app.pkg
    val boom by animateFloatAsState(if (launching) 1.22f else 1f, tween(260, easing = FastOutSlowInEasing), label = "boom")
    Focusable(
        Modifier.graphicsLayer { scaleX = boom; scaleY = boom },
        onClick = onClick, onLong = onLong, scale = scale, focusMod = mod,
        onFocus = { ui.focused = app }, id = app.pkg,
    ) { f ->
        val elev by animateDpAsState(if (f) 30.dp else 6.dp, tween(260), label = "e")
        val sweep = remember { Animatable(0f) }
        LaunchedEffect(f) {
            if (f) { sweep.snapTo(0f); sweep.animateTo(1f, tween(750, easing = FastOutSlowInEasing)) } else sweep.snapTo(0f)
        }
        val halo by animateFloatAsState(if (f) 1f else 0f, tween(350), label = "halo")
        Box(
            Modifier
                .size(w, h)
                .drawBehind {
                    // záře v barvě aplikace kolem vybrané dlaždice
                    if (halo > 0.01f) {
                        // zploštělá, aby se vešla do řady (LazyRow ořezává)
                        val r = size.width * 0.72f
                        val ky = (size.height / 2 + 24.dp.toPx()) / r
                        scale(1f, ky, center) {
                            drawCircle(
                                Brush.radialGradient(listOf(app.tint.copy(alpha = 0.60f * halo), app.tint.copy(alpha = 0.18f * halo), Color.Transparent), center, r),
                                r, center,
                            )
                        }
                    }
                }
                .shadow(elev, shape, ambientColor = if (f) app.tint else Color.Black, spotColor = if (f) app.tint else Color.Black)
                .clip(shape)
                .background(Color(0xFF12162A))
                .drawWithContent {
                    drawContent()
                    // stálý lesk skla
                    drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = if (f) 0.16f else 0.07f), Color.Transparent), Offset.Zero, Offset(size.width * 0.6f, size.height)))
                    // odlesk, který přejede při najetí
                    val p = sweep.value
                    if (p > 0f && p < 1f) {
                        val x = -size.width * 0.6f + p * size.width * 2.2f
                        drawRect(
                            Brush.linearGradient(
                                listOf(Color.Transparent, Color.White.copy(alpha = 0.30f), Color.Transparent),
                                Offset(x, 0f), Offset(x + size.width * 0.45f, size.height),
                            )
                        )
                    }
                    if (!f) drawRect(Color.Black.copy(alpha = 0.18f)) // nevybrané lehce ustoupí
                }
                .border(
                    if (f) 2.dp else 1.dp,
                    Brush.verticalGradient(
                        if (f) listOf(Color.White, Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.8f))
                        else listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.14f))
                    ),
                    shape,
                ),
        ) {
            val b = app.banner
            if (b != null) {
                Image(b, app.label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Column(
                    Modifier.fillMaxSize().background(Brush.linearGradient(listOf(app.tint.copy(alpha = 0.45f), Color(0xFF12162A)))),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    app.icon?.let { Image(it, null, Modifier.size(h * 0.46f)) }
                    Spacer(Modifier.height(6.dp))
                    BasicText(app.label, style = ts(13.sp, 700), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 10.dp))
                }
            }
            if (star) Box(
                Modifier.align(Alignment.TopEnd).padding(7.dp).size(24.dp).background(Color.Black.copy(alpha = .6f), pill()),
                contentAlignment = Alignment.Center,
            ) { LineIcon("star", 14.dp, Color(0xFFFDE68A)) }
        }
    }
}

/** Tlačítko-pilulka: vybrané je bílé s tmavým textem (na telce je to vidět na dálku). */
@Composable
fun PillButton(icon: String, label: String, highlight: Boolean = false, mod: Modifier = Modifier, onClick: () -> Unit) {
    Focusable(onClick = onClick, scale = 1.06f, focusMod = mod) { f ->
        Row(
            Modifier
                .then(
                    if (f) Modifier.shadow(16.dp, pill(), ambientColor = Color.White, spotColor = Color.White).background(Brush.verticalGradient(listOf(Color.White, Color(0xFFDDE3FF))), pill())
                    else Modifier.glass(pill(), tint = if (highlight) C.indigo else Color.White, strong = highlight)
                )
                .padding(horizontal = 22.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val c = if (f) INK else if (highlight) Color(0xFFC7D2FE) else C.text
            LineIcon(icon, 19.dp, c)
            Spacer(Modifier.width(10.dp))
            BasicText(label, style = ts(16.sp, if (f) 800 else 650, c))
        }
    }
}

@Composable
fun Chip(label: String, selected: Boolean, mod: Modifier = Modifier, onClick: () -> Unit) {
    Focusable(onClick = onClick, scale = 1.1f, focusMod = mod) { f ->
        Box(
            Modifier
                .then(
                    when {
                        f -> Modifier.shadow(16.dp, pill(), ambientColor = Color.White, spotColor = Color.White).background(Brush.verticalGradient(listOf(Color.White, Color(0xFFDDE3FF))), pill())
                        selected -> Modifier.background(Brush.horizontalGradient(listOf(C.indigo, C.cyan)), pill()).border(1.dp, Color.White.copy(alpha = .5f), pill())
                        else -> Modifier.glass(pill())
                    }
                )
                .padding(horizontal = 20.dp, vertical = 11.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(label, style = ts(16.sp, if (selected || f) 800 else 600, if (f) INK else C.text))
        }
    }
}

/** Panel „Večer u telky“: jas a usínání. */
@Composable
fun NightSheet(ui: Ui) {
    AnimatedVisibility(
        ui.nightOpen,
        enter = fadeIn(tween(250)) + slideInVertically(spring(dampingRatio = 0.8f, stiffness = 220f)) { it / 3 },
        exit = fadeOut(tween(200)) + slideOutVertically(tween(250)) { it / 3 },
    ) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .30f), Color.Black.copy(alpha = .72f)))), contentAlignment = Alignment.BottomCenter) {
            val first = remember { FocusRequester() }
            LaunchedEffect(Unit) { delay(80); runCatching { first.requestFocus() } }
            Column(Modifier.padding(bottom = 44.dp).width(790.dp).glass(rounded(36.dp), strong = true, solid = true).padding(horizontal = 36.dp, vertical = 28.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LineIcon("moon", 26.dp, Color(0xFFC7D2FE))
                    Spacer(Modifier.width(12.dp))
                    BasicText("Večer u telky", style = ts(26.sp, 800))
                }
                if (!ui.accOn) {
                    Spacer(Modifier.height(16.dp))
                    BasicText(
                        "Aby šlo ztlumit obraz i v YouTube a Netflixu, zapni jednou službu Televize: Usnadnění → Televize → Zapnout.",
                        style = ts(17.sp, 500, C.dim),
                    )
                    Spacer(Modifier.height(18.dp))
                    PillButton("gear", "Otevřít Usnadnění", true, Modifier.focusRequester(first)) { ui.openAccessibility() }
                    return@Column
                }
                val n = ui.night
                Spacer(Modifier.height(22.dp))
                BasicText("Jas obrazu", style = ts(15.sp, 700, C.dim))
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf(1f, .7f, .5f, .35f, .2f, .1f).forEachIndexed { i, l ->
                        val sel = n.sleepEnd == 0L && kotlin.math.abs(n.level - l) < .03f
                        Chip(if (l >= .999f) "Plný" else "${Math.round(l * 100)} %", sel, if (i == 0) Modifier.focusRequester(first) else Modifier) { ui.setLevel(l) }
                    }
                }
                Spacer(Modifier.height(24.dp))
                BasicText("Usínání", style = ts(15.sp, 700, C.dim))
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf(0, 15, 30, 45, 60, 90).forEach { m ->
                        val sel = if (m == 0) n.sleepEnd == 0L else n.sleepMin == m && n.sleepEnd > 0
                        Chip(if (m == 0) "Ne" else "$m min", sel) { ui.sleep(m) }
                    }
                }
                Spacer(Modifier.height(18.dp))
                val txt = when {
                    n.sleepEnd > 0 -> "Obraz bude pomalu tmavnout a za ${n.sleepMin} min se telka sama vypne. Dobrou noc."
                    n.level < .999f -> "Obraz je ztlumený všude – i v YouTube a Netflixu. Ráno se jas vrátí sám."
                    else -> "Tip: modré tlačítko na ovladači mění jas kdykoli, i uprostřed filmu."
                }
                BasicText(txt, style = ts(16.sp, 500, C.dim))
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    PillButton("power", "Vypnout telku teď") { ui.powerOff() }
                    PillButton("check", "Hotovo") { ui.nightOpen = false }
                }
            }
        }
    }
}
