package cz.pupik.televize.data

import android.content.Context
import android.content.SharedPreferences

/** Všechno, co si Televize pamatuje (jen v telce). */
class Prefs(ctx: Context) {
    private val p: SharedPreferences = ctx.applicationContext.getSharedPreferences("tv", Context.MODE_PRIVATE)

    /** Oblíbené aplikace na hlavní obrazovce (balíčky v pořadí); null = ještě nevybráno → výchozí. */
    var favs: List<String>?
        get() = p.getString("favs", null)?.split(',')?.filter { it.isNotBlank() }
        set(v) = p.edit().putString("favs", v?.joinToString(",")).apply()

    var city: String
        get() = p.getString("city", "Olomouc")!!
        set(v) = p.edit().putString("city", v).apply()
    var lat: Double
        get() = p.getFloat("lat", 49.5938f).toDouble()
        set(v) = p.edit().putFloat("lat", v.toFloat()).apply()
    var lon: Double
        get() = p.getFloat("lon", 17.2509f).toDouble()
        set(v) = p.edit().putFloat("lon", v.toFloat()).apply()

    /** Klíč „IP control“ telky Sony – záložní způsob vypnutí. */
    var psk: String
        get() = p.getString("psk", "")!!
        set(v) = p.edit().putString("psk", v.trim()).apply()

    /** Tlačítko Domů otevře Televizi místo obrazovky Sony. */
    var takeHome: Boolean
        get() = p.getBoolean("home", true)
        set(v) = p.edit().putBoolean("home", v).apply()

    /** Pohyblivá polární záře v pozadí. */
    var aurora: Boolean
        get() = p.getBoolean("aurora", true)
        set(v) = p.edit().putBoolean("aurora", v).apply()

    /** Jas 0..1 (1 = neztlumeno) a kdy se nastavil. */
    var level: Float
        get() = p.getFloat("level", 1f)
        set(v) = p.edit().putFloat("level", v).putLong("levelAt", System.currentTimeMillis()).apply()
    val levelAt: Long get() = p.getLong("levelAt", 0)

    /** Záznam služby (posledních 40 řádků) – v Nastavení, pro hledání chyb. */
    val log: List<String> get() = p.getString("log", "")!!.split('\n').filter { it.isNotBlank() }
    fun log(msg: String) {
        val t = java.text.SimpleDateFormat("d.M. H:mm:ss", java.util.Locale.ROOT).format(java.util.Date())
        val l = (log + "$t  $msg").takeLast(40)
        p.edit().putString("log", l.joinToString("\n")).apply()
    }

    /** Propojení s Domácností: tajný klíč telky, kód k zadání, hotovo? */
    var linkToken: String
        get() = p.getString("linkToken", "")!!
        set(v) = p.edit().putString("linkToken", v).apply()
    var linkCode: String?
        get() = p.getString("linkCode", null)
        set(v) = p.edit().putString("linkCode", v).apply()
    var linkPaired: Boolean
        get() = p.getBoolean("linkPaired", false)
        set(v) = p.edit().putBoolean("linkPaired", v).apply()

    /** Spárování ovladače přes PIN (Sony „Normální“ ověřování) – cookie auth=… */
    var irccCookie: String
        get() = p.getString("irccCookie", "")!!
        set(v) = p.edit().putString("irccCookie", v).putLong("irccCookieAt", System.currentTimeMillis()).apply()
    val irccCookieAt: Long get() = p.getLong("irccCookieAt", 0)

    /** Údržba: zapnutá?, kdy a jak dopadl úklid, kdy zhasla obrazovka, restart (čeká / automatický / už jednou vyšel). */
    var udrzba: Boolean
        get() = p.getBoolean("udrzba", true)
        set(v) = p.edit().putBoolean("udrzba", v).apply()
    var cleanAt: Long
        get() = p.getLong("cleanAt", 0)
        set(v) = p.edit().putLong("cleanAt", v).apply()
    var cleanMsg: String
        get() = p.getString("cleanMsg", "")!!
        set(v) = p.edit().putString("cleanMsg", v).apply()
    var cacheAt: Long
        get() = p.getLong("cacheAt", 0)
        set(v) = p.edit().putLong("cacheAt", v).apply()
    var offAt: Long
        get() = p.getLong("offAt", 0)
        set(v) = p.edit().putLong("offAt", v).apply()
    // commit(): telka se hned potom restartuje, zápis musí být na disku
    var restartAt: Long
        get() = p.getLong("restartAt", 0)
        set(v) { p.edit().putLong("restartAt", v).commit() }
    var restartAuto: Boolean
        get() = p.getBoolean("restartAuto", false)
        set(v) { p.edit().putBoolean("restartAuto", v).commit() }
    var restartOk: Boolean
        get() = p.getBoolean("restartOk", false)
        set(v) = p.edit().putBoolean("restartOk", v).apply()

    var weatherCache: String?
        get() = p.getString("wcache", null)
        set(v) = p.edit().putString("wcache", v).apply()
}
