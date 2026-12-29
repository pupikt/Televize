package cz.pupik.televize.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cz.pupik.televize.data.Weather
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

// =====================================================================
// 3) Živé počasí v pozadí – podle aktuálního kódu počasí (WMO) a dne/noci
// =====================================================================
private class Drop(val x: Float, val y: Float, val speed: Float, val len: Float, val size: Float, val sway: Float)

/** [pada] = co venku padá podle Domácnosti (stejně jako v maketě), null = podle vlastní předpovědi; [dum] = na pozadí je obrázek domu (slunce a mraky už má v sobě). */
@Composable
fun WeatherFx(w: Weather?, animate: Boolean, pada: String? = null, dum: Boolean = false) {
    if (w == null && pada == null) return
    val code = w?.code ?: -1
    val kind = pada ?: when (code) {
        in 95..99 -> "storm"
        in 71..77, 85, 86 -> "snow"
        in 61..67, in 80..82 -> "rain"
        in 51..57 -> "drizzle"
        45, 48 -> "fog"
        2, 3 -> "cloud"
        0, 1 -> if (w?.day == true) "sun" else "clear"
        else -> ""
    }
    if (kind == "" || kind == "clear" || kind == "nic" || (dum && (kind == "sun" || kind == "cloud"))) return // za jasné noci stačí hvězdy z pozadí
    val drops = remember(kind, dum) {
        val r = Random(7)
        val n = when (kind) { "storm" -> 90; "rain" -> 70; "drizzle" -> 40; "snow" -> if (dum) 110 else 70; else -> 0 }
        List(n) { Drop(r.nextFloat(), r.nextFloat(), 0.7f + r.nextFloat() * 0.6f, 0.6f + r.nextFloat() * 0.8f, 0.6f + r.nextFloat(), r.nextFloat() * 6.28f) }
    }
    // jeden společný čas (0..1 za 6 s) – telka má slabý procesor, žádné další smyčky
    val t = if (animate) {
        val tr = rememberInfiniteTransition(label = "wx")
        val v by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Restart), label = "t")
        v
    } else 0.3f
    // blesk: občas krátce zbělá obloha
    var flash by remember { mutableStateOf(0f) }
    if (kind == "storm" && animate) LaunchedEffect(Unit) {
        val r = Random(System.currentTimeMillis())
        while (true) {
            delay(6000L + r.nextLong(9000))
            flash = 1f; delay(90); flash = 0.2f; delay(70); flash = 0.8f; delay(110); flash = 0f
        }
    }
    val fl by animateFloatAsState(flash, tween(80), label = "flash")
    Canvas(Modifier.fillMaxSize()) {
        val W = size.width; val H = size.height
        when (kind) {
            "rain", "drizzle", "storm" -> {
                val k = if (kind == "drizzle") 0.55f else 1f
                for (d in drops) {
                    val p = (d.y + t * 3f * d.speed) % 1f
                    val x = (d.x + 0.05f * p) * W
                    val y = p * (H + 80f) - 40f
                    val l = (if (kind == "drizzle") 14f else 26f) * d.len * density
                    drawLine(Color(0xFFBFD8FF).copy(alpha = 0.16f * k + 0.1f * d.size * k), Offset(x, y), Offset(x - l * 0.12f, y + l), strokeWidth = 1.1f * density, cap = StrokeCap.Round)
                }
                if (kind == "storm" && fl > 0f) drawRect(Color(0xFFDDE6FF).copy(alpha = 0.22f * fl))
            }
            "snow" -> for (d in drops) {
                val p = (d.y + t * 0.7f * d.speed) % 1f
                val x = (d.x + 0.012f * sin(t * 2 * PI.toFloat() * 2 + d.sway)) * W
                val y = p * (H + 40f) - 20f
                drawCircle(Color.White.copy(alpha = (if (dum) 0.45f else 0.22f) + 0.25f * (d.size - 0.6f)), (if (dum) 0.5f + 1.05f * d.size else 1.2f + 1.8f * d.size) * density, Offset(x, y))
            }
            "sun" -> {
                // teplá záře shora vpravo (za kartou počasí), pomalu dýchá
                val c = Offset(W * 0.82f, -H * 0.08f)
                val r = W * (0.42f + 0.02f * sin(t * 2 * PI.toFloat()))
                drawCircle(Brush.radialGradient(listOf(Color(0xFFFDE68A).copy(alpha = 0.16f), Color(0xFFFDE68A).copy(alpha = 0.05f), Color.Transparent), c, r), r, c)
            }
            "cloud" -> {
                // měkké mraky pomalu plují zleva doprava
                for (i in 0 until 4) {
                    val x = ((i * 0.31f + t * 0.5f) % 1.3f - 0.15f) * W
                    val y = H * (0.10f + 0.07f * i)
                    val r = W * (0.14f + 0.03f * i)
                    drawCircle(Brush.radialGradient(listOf(Color(0xFFC7D2FE).copy(alpha = 0.07f), Color.Transparent), Offset(x, y), r), r, Offset(x, y))
                }
            }
            "fog" -> for (i in 0 until 3) {
                val y = H * (0.35f + 0.18f * i)
                val dx = sin(t * 2 * PI.toFloat() + i) * W * 0.04f
                drawRect(
                    Brush.verticalGradient(listOf(Color.Transparent, Color(0xFFDDE3F0).copy(alpha = 0.07f), Color.Transparent), y - 60 * density, y + 60 * density),
                    Offset(dx - W * 0.1f, y - 60 * density), Size(W * 1.2f, 120 * density),
                )
            }
        }
    }
}

// =====================================================================
// 5) Večerní nálada – po západu slunce teplejší a tmavší, ráno zpátky
// =====================================================================
/** 0 = den, 1 = noc; přechod hodinu po západu a půl hodiny před východem. */
fun eveningFactor(w: Weather?, now: Long = System.currentTimeMillis()): Float {
    val cal = Calendar.getInstance()
    val sunset = w?.sunset?.let { sameDay(it, now) } ?: cal.apply { timeInMillis = now; set(Calendar.HOUR_OF_DAY, 17); set(Calendar.MINUTE, 0) }.timeInMillis
    val sunrise = w?.sunrise?.let { sameDay(it, now) } ?: cal.apply { timeInMillis = now; set(Calendar.HOUR_OF_DAY, 7); set(Calendar.MINUTE, 0) }.timeInMillis
    return when {
        now >= sunset -> ((now - sunset) / 3_600_000f).coerceIn(0f, 1f)
        now < sunrise -> ((sunrise - now) / 1_800_000f).coerceIn(0f, 1f)
        else -> 0f
    }
}
// východ/západ z předpovědi posunutý na dnešní datum (cache může být ze včerejška)
private fun sameDay(t: Long, now: Long): Long {
    val a = Calendar.getInstance().apply { timeInMillis = t }
    return Calendar.getInstance().apply {
        timeInMillis = now; set(Calendar.HOUR_OF_DAY, a.get(Calendar.HOUR_OF_DAY)); set(Calendar.MINUTE, a.get(Calendar.MINUTE)); set(Calendar.SECOND, 0)
    }.timeInMillis
}

/** Teplý tmavý závoj přes celou obrazovku (bez blend módů – na staré telce spolehlivé). */
@Composable
fun EveningTint(w: Weather?, k: Float = 1f) {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(60_000); now = System.currentTimeMillis() } }
    val f by animateFloatAsState(eveningFactor(w, now), tween(4000), label = "eve")
    if (f < 0.01f || k <= 0f) return
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Color(0xFF2B1206).copy(alpha = 0.20f * f * k))
        // vršek ještě o kus tmavší – jako když večer zhasneš velké světlo
        drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.18f * f * k), Color.Transparent), 0f, size.height * 0.6f))
    }
}
