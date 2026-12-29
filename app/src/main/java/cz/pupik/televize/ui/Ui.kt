package cz.pupik.televize.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntRect
import org.json.JSONObject
import java.io.File
import cz.pupik.televize.data.Apps
import cz.pupik.televize.data.Place
import cz.pupik.televize.data.Prefs
import cz.pupik.televize.data.Release
import cz.pupik.televize.data.TvApp
import cz.pupik.televize.data.Updater
import cz.pupik.televize.data.Weather
import cz.pupik.televize.data.WeatherApi
import cz.pupik.televize.night.Night
import cz.pupik.televize.night.NightService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen { Home, All, Settings }

/** Souhrn z Domácnosti pro hlavní obrazovku. */
class House(val rooms: List<Room>, val running: List<String>, val burner: Boolean = false)
/** Dům na pozadí: který obrázek, kde se svítí (výřezy v 1920×1080), co venku padá (nic/snow/rain/drizzle/storm/fog). */
class Obraz(val id: String, val img: ImageBitmap, val okna: ImageBitmap?, val sviti: List<IntRect>, val pada: String?)
class Room(val name: String, val temp: Double?, val hum: Double?)

/** Stav celé obrazovky. */
class Ui(private val ctx: Context, private val scope: CoroutineScope) {
    val prefs = Prefs(ctx)

    var screen by mutableStateOf(Screen.Home)
    var nightOpen by mutableStateOf(false)
    var homeFocusTick by mutableStateOf(0)

    /** Aplikace, na které je zrovna ovladač (podle ní svítí pozadí). */
    var focused by mutableStateOf<TvApp?>(null)
    /** Balíček, který se právě spouští (animace). */
    var launching by mutableStateOf<String?>(null)
    /** Klidový režim – po chvíli nečinnosti zůstanou jen hodiny. */
    var idle by mutableStateOf(false)
    var lastKey = System.currentTimeMillis()

    var apps by mutableStateOf<List<TvApp>>(emptyList())
    var favPkgs by mutableStateOf<List<String>>(emptyList())
    val favApps: List<TvApp> get() = favPkgs.mapNotNull { p -> apps.firstOrNull { it.pkg == p } }

    var weather by mutableStateOf<Weather?>(null)
    var city by mutableStateOf(prefs.city)

    var night by mutableStateOf(Night())
    var accOn by mutableStateOf(false)
    var takeHome by mutableStateOf(prefs.takeHome)
    var aurora by mutableStateOf(prefs.aurora)

    var house by mutableStateOf<House?>(null)
    var obraz by mutableStateOf<Obraz?>(null)
    /** Appka, jejíž barvy a velké logo teď zabírají obrazovku (null = je vidět dům). */
    var brand by mutableStateOf<TvApp?>(null)
    /** Kolikrát se od otevření hlavní obrazovky hnulo ovladačem – nejdřív má být vidět dům. */
    var moves by mutableStateOf(0)
    var resumed by mutableStateOf(false)

    var update by mutableStateOf<Release?>(null)
    var updating by mutableStateOf<Float?>(null)
    var updateMsg by mutableStateOf("")

    // ---------- aplikace ----------
    fun reloadApps() {
        scope.launch {
            val list = withContext(Dispatchers.IO) { Apps.load(ctx) }
            apps = list
            val stored = prefs.favs
            favPkgs = (stored ?: Apps.defaultFavs(list)).filter { p -> list.any { it.pkg == p } }
            if (stored == null && favPkgs.isNotEmpty()) prefs.favs = favPkgs
        }
    }

    fun open(app: TvApp) {
        if (launching != null) return
        launching = app.pkg
        scope.launch {
            delay(230)
            Apps.launch(ctx, app.pkg)
            delay(900)
            launching = null
        }
    }

    fun toggleFav(app: TvApp) {
        favPkgs = if (app.pkg in favPkgs) favPkgs - app.pkg else favPkgs + app.pkg
        prefs.favs = favPkgs
    }

    /** Podržení OK na hlavní obrazovce posune aplikaci o místo doleva (první jde na konec). */
    fun moveFav(app: TvApp, dir: Int) {
        val l = favPkgs.toMutableList()
        val i = l.indexOf(app.pkg); if (i < 0) return
        val j = (i + dir + l.size) % l.size
        l.removeAt(i); l.add(j, app.pkg)
        favPkgs = l; prefs.favs = l
    }

    // ---------- počasí ----------
    fun loadWeather(force: Boolean = false) {
        val cached = prefs.weatherCache
        if (weather == null && cached != null) runCatching {
            val at = cached.substringBefore('|').toLong()
            weather = WeatherApi.parse(cached.substringAfter('|'), at)
        }
        val w = weather
        if (!force && w != null && System.currentTimeMillis() - w.at < 20 * 60_000) return
        scope.launch {
            runCatching {
                val json = withContext(Dispatchers.IO) { WeatherApi.fetch(prefs.lat, prefs.lon) }
                val now = System.currentTimeMillis()
                weather = WeatherApi.parse(json, now)
                prefs.weatherCache = "$now|$json"
            }
        }
    }

    fun setPlace(p: Place) {
        prefs.city = p.name; prefs.lat = p.lat; prefs.lon = p.lon
        city = p.name
        prefs.weatherCache = null; weather = null
        loadWeather(true)
    }

    // ---------- večer ----------
    fun setLevel(l: Float) { NightService.instance?.let { it.startSleep(0); it.setLevel(l) } }
    fun sleep(min: Int) { NightService.instance?.startSleep(min) }
    fun powerOff() { NightService.instance?.powerOff() ?: run { cz.pupik.televize.night.Bravia.let { b -> scope.launch(Dispatchers.IO) { b.powerOff(prefs.psk) } } } }

    fun openAccessibility() {
        runCatching { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Obrazovka Úložiště v nastavení telky (tam jde smazat mezipaměť všech appek naráz). */
    fun openStorage() {
        runCatching { ctx.startActivity(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { openTvSettings() }
    }
    var lowDisk by mutableStateOf(false)

    fun openTvSettings() {
        runCatching { ctx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    // ---------- Domácnost ----------
    suspend fun loadHouse() {
        val o = withContext(Dispatchers.IO) { cz.pupik.televize.night.Link.house(ctx) } ?: return
        val rooms = o.optJSONArray("rooms")?.let { a ->
            (0 until a.length()).mapNotNull { i ->
                val r = a.optJSONObject(i) ?: return@mapNotNull null
                Room(
                    r.optString("name").replace(Regex("^(o[bv]ývací)\\s*pokoj$", RegexOption.IGNORE_CASE), "Obývák"),
                    if (r.isNull("temp")) null else r.optDouble("temp"),
                    if (r.isNull("hum")) null else r.optDouble("hum"),
                )
            }
        } ?: emptyList()
        // co se doma děje – krátce, vejde se na jeden řádek
        val run = ArrayList<String>()
        o.optJSONObject("wm")?.let { w ->
            when (w.optInt("mode")) {
                2 -> run += "Pračka dopere v ${w.optString("end")}"
                3 -> run += "Pračka stojí v pauze"
                7 -> run += "Pračka doprala"
            }
        }
        if (o.optJSONObject("vac")?.optBoolean("cleaning") == true) run += "Vysavač uklízí"
        house = House(rooms, run, o.optJSONObject("house")?.optBoolean("burner") ?: false)
        o.optJSONObject("obraz")?.let { showObraz(it) }
    }

    private val dum = File(ctx.filesDir, "dum").apply { mkdirs() }
    private var oknaImg: ImageBitmap? = null

    /** Hned po spuštění ukázat poslední známý obrázek domu, než odpoví server. */
    suspend fun lastObraz() {
        if (obraz != null) return
        val t = withContext(Dispatchers.IO) { runCatching { File(dum, "posledni.json").readText() }.getOrNull() } ?: return
        runCatching { showObraz(JSONObject(t).put("pada", JSONObject.NULL), offline = true) }
    }

    /** Domácnost telku odpojila → obrázky domu smazat. */
    fun forgetObraz() { obraz = null; oknaImg = null; dum.listFiles()?.forEach { it.delete() } }

    private fun picture(name: String, offline: Boolean): ImageBitmap? {
        val f = File(dum, "$name.webp")
        if (!f.exists()) {
            if (offline) return null
            val b = cz.pupik.televize.night.Link.obraz(ctx, name.substringBefore('-')) ?: return null
            val tmp = File(dum, "$name.tmp"); tmp.writeBytes(b); tmp.renameTo(f)
        }
        val b = BitmapFactory.decodeFile(f.path)
        if (b == null) f.delete() // poškozený soubor → příště stáhnout znovu
        return b?.asImageBitmap()
    }

    private suspend fun showObraz(o: JSONObject, offline: Boolean = false) {
        val id = o.getString("id"); val v = o.optInt("v", 1)
        val a = o.optJSONArray("okna")
        val sviti = (0 until (a?.length() ?: 0)).mapNotNull { i ->
            a!!.optJSONArray(i)?.let { r -> IntRect(r.getInt(0), r.getInt(1), r.getInt(2), r.getInt(3)) }
        }
        val pada = if (o.isNull("pada")) null else o.optString("pada")
        val key = "$id-$v"
        val old = obraz
        if (old != null && old.id == key && old.sviti == sviti && old.pada == pada) return
        val img = if (old?.id == key) old.img else withContext(Dispatchers.IO) { runCatching { picture(key, offline) }.getOrNull() } ?: return
        if (oknaImg == null && sviti.isNotEmpty()) oknaImg = withContext(Dispatchers.IO) { runCatching { picture("okna-$v", offline) }.getOrNull() }
        obraz = Obraz(key, img, oknaImg, sviti, pada)
        if (!offline) withContext(Dispatchers.IO) { runCatching { File(dum, "posledni.json").writeText(o.toString()) } }
    }

    // ---------- aktualizace ----------
    fun checkUpdate(manual: Boolean = false) {
        scope.launch {
            val r = runCatching { withContext(Dispatchers.IO) { Updater.check() } }
            update = r.getOrNull()
            if (manual) updateMsg = when {
                r.isFailure -> "Nepodařilo se spojit s GitHubem."
                update == null -> "Máš nejnovější verzi."
                else -> ""
            }
        }
    }

    fun installUpdate() {
        val r = update ?: return
        if (updating != null) return
        updating = 0f
        scope.launch {
            val f = runCatching { withContext(Dispatchers.IO) { Updater.download(ctx, r) { p -> updating = p } } }.getOrNull()
            updating = null
            if (f == null) { updateMsg = "Stažení se nepovedlo."; return@launch }
            runCatching { Updater.install(ctx, f) }.onFailure { updateMsg = "Instalace se nespustila." }
        }
    }
}
