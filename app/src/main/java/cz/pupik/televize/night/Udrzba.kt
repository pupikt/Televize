package cz.pupik.televize.night

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.os.SystemClock
import android.os.storage.StorageManager
import cz.pupik.televize.data.Prefs
import java.util.Calendar
import java.util.Locale
import kotlin.concurrent.thread

/**
 * Údržba telky (29. 12. 2026): po vypnutí ukončí appky na pozadí a případně uvolní mezipaměť,
 * jednou týdně dopoledne telku restartuje a zase uspí.
 * Restart schválně NENÍ v noci – telka je v ložnici a po restartu se rozsvítí.
 */
object Udrzba {
    const val ACTION = "cz.pupik.televize.UDRZBA"
    private const val HOUR = 3600_000L
    private const val DAY = 24 * HOUR
    private const val MB = 1024 * 1024L

    /** Na tohle nesahat – systém, Sony, klávesnice, hledání a obchod. */
    private val KEEP = listOf("com.android.", "com.sony.", "com.mediatek", "com.google.android.gms", "com.google.android.gsf", "com.google.android.tv", "com.google.android.katniss", "com.google.android.inputmethod", "com.google.android.leanback", "com.google.android.webview", "com.android.vending")

    class Disk(val free: Long, val total: Long) {
        val low get() = total > 0 && (free < 400 * MB || free < total / 12)
        val text get() = String.format(Locale("cs", "CZ"), "volno %.1f z %.1f GB", free / 1e9, total / 1e9)
    }
    fun disk(): Disk = runCatching { StatFs(Environment.getDataDirectory().path).let { Disk(it.availableBytes, it.totalBytes) } }.getOrDefault(Disk(0, 0))
    fun uptimeDays() = SystemClock.elapsedRealtime() / DAY.toDouble()

    private fun freeMem(ctx: Context): Long {
        val i = ActivityManager.MemoryInfo()
        (ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(i)
        return i.availMem
    }

    /** Úklid: appky na pozadí + mezipaměť. Mimo hlavní vlákno. Vrací větu, co se povedlo. */
    fun clean(ctx: Context, current: String): String {
        val p = Prefs(ctx)
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val m0 = freeMem(ctx); val d0 = disk()
        // jen appky s dlaždicí (to, co jde pustit); přihlášení ani nastavení se tím nemaže
        val list = ctx.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0)
            .map { it.activityInfo.packageName }.distinct()
            .filter { a -> a != ctx.packageName && a != current && KEEP.none { a.startsWith(it) } }
        for (a in list) runCatching { am.killBackgroundProcesses(a) }
        // mezipaměť cizích appek smí smazat jen systém – když si řekneme o místo, uvolní ji sám (nic se nezapisuje)
        runCatching {
            val sm = ctx.getSystemService(StorageManager::class.java)
            val id = sm.getUuidForPath(ctx.filesDir)
            val can = sm.getAllocatableBytes(id)
            if (can - d0.free > 100 * MB && (d0.free < d0.total / 4 || System.currentTimeMillis() - p.cacheAt > 7 * DAY)) {
                sm.allocateBytes(id, can)
                p.cacheAt = System.currentTimeMillis()
            }
        }
        // stažené instalačky Televize
        runCatching { java.io.File(ctx.cacheDir, "update").listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > DAY) it.delete() } }
        SystemClock.sleep(1500)
        val dm = (freeMem(ctx) - m0) / MB; val d1 = disk(); val dd = (d1.free - d0.free) / MB
        val r = (if (dm > 5) "paměť +$dm MB" else "paměť byla čistá") + (if (dd > 5) ", úložiště +$dd MB" else "")
        p.cleanAt = System.currentTimeMillis(); p.cleanMsg = r
        p.log("údržba: $r (${d1.text})")
        return r
    }

    /** Telka zhasla → uklidit (nejvýš jednou za 16 h). */
    fun onScreenOff(ctx: Context, current: String) {
        val p = Prefs(ctx)
        p.offAt = System.currentTimeMillis()
        if (!p.udrzba || System.currentTimeMillis() - p.cleanAt < 16 * HOUR) return
        val wl = (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "televize:udrzba")
        wl.acquire(60_000)
        thread { try { clean(ctx, current) } catch (e: Throwable) { p.log("údržba se nepovedla: ${e.message}") } finally { runCatching { wl.release() } } }
    }

    /** Budík na nejbližších 10:00 (kontrola, jestli je čas na týdenní restart). */
    fun schedule(ctx: Context) {
        val at = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 10); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
            if (timeInMillis <= System.currentTimeMillis() + 60_000) add(Calendar.DAY_OF_YEAR, 1)
        }.timeInMillis
        val pi = PendingIntent.getBroadcast(ctx, 7, Intent(ACTION).setPackage(ctx.packageName), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        runCatching { (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) }
    }

    /** Dopolední kontrola: restart jen když telka běží přes 6 dní, je zhasnutá aspoň 45 min a při zkoušce po restartu sama zhasla. */
    fun onAlarm(ctx: Context) {
        schedule(ctx)
        val p = Prefs(ctx)
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val on = (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive
        if (!p.udrzba || !p.restartOk || on || hour !in 10..11 || uptimeDays() < 6 || System.currentTimeMillis() - p.offAt < 45 * 60_000L) return
        restart(ctx, auto = true)
    }

    /** Restart přes IP control Sony (průkaz ze spárování ovladače). [done] dostane chybu, nebo null. */
    fun restart(ctx: Context, auto: Boolean, done: (String?) -> Unit = {}) {
        val p = Prefs(ctx)
        thread {
            p.restartAt = System.currentTimeMillis(); p.restartAuto = auto
            p.log(if (auto) "týdenní restart" else "zkouška restartu")
            var r = Bravia.reboot(p.psk, p.irccCookie)
            if (r.code in 401..403 && p.irccCookie.isNotBlank()) {
                val (rc, ck) = Bravia.register(null, p.irccCookie)
                if (rc == 200 && ck != null) { p.irccCookie = ck; r = Bravia.reboot(p.psk, ck) }
            }
            if (r.code != 200) { p.restartAt = 0; p.log("restart odmítnut: ${r.detail}") }
            done(if (r.code == 200) null else r.detail)
        }
    }

    /** Po startu služby: byl to náš restart? Pak má telka zase sama zhasnout (i při zkoušce – zkouší se celé). */
    fun afterBoot(ctx: Context): Boolean {
        val p = Prefs(ctx)
        if (p.restartAt == 0L) return false
        p.restartAt = 0
        if (SystemClock.elapsedRealtime() > 10 * 60_000L) {
            // telka se nerestartovala, nebo služba naběhla moc pozdě na to, aby ji uspala → sama se restartovat nesmí
            p.restartOk = false; p.log("po restartu jsem nestihla telku uspat – týdenní restart vypínám")
            return false
        }
        p.log("restart proběhl, telku zase uspím")
        return true
    }

    /** Usnula po restartu sama? Teprve pak se smí restartovat automaticky; když ne, týdenní restart se vypne. */
    fun sleptAfterBoot(ctx: Context, ok: Boolean) {
        val p = Prefs(ctx)
        p.restartOk = ok
        p.log(if (ok) "po restartu sama zhasla ✓" else "po restartu nezhasla – týdenní restart vypínám")
    }
}
