package cz.pupik.televize.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

/**
 * Pozadí hlavní obrazovky (29. 12. 2026): náš dům z makety podle denní doby, počasí a sněhu,
 * v oknech se svítí tam, kde je opravdu rozsvíceno. Vybraná appka přes něj přelije svoje barvy.
 * Obrázky posílá Domácnost (soukromé – v tomhle veřejném repu být nesmí).
 */
@Composable
fun DumBg(ui: Ui) {
    val o = ui.obraz ?: return
    // klidový režim: obraz se nepatrně přibližuje a zase vrací, jako spořič na Apple TV
    val zoom = remember { Animatable(1f) }
    LaunchedEffect(ui.idle, ui.aurora) {
        if (ui.idle && ui.aurora) while (true) {
            zoom.animateTo(1.08f, tween(45_000, easing = FastOutSlowInEasing))
            zoom.animateTo(1f, tween(45_000, easing = FastOutSlowInEasing))
        } else zoom.animateTo(1f, tween(1500, easing = FastOutSlowInEasing))
    }
    Box(Modifier.fillMaxSize().graphicsLayer { scaleX = zoom.value; scaleY = zoom.value; transformOrigin = TransformOrigin(0.66f, 0.45f) }) {
        Crossfade(o.id to o.img, animationSpec = tween(if (previewMode) 0 else 1800), label = "dum") { (_, img) ->
            Canvas(Modifier.fillMaxSize()) {
                drawImage(img, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.Low)
            }
        }
        // rozsvícená okna
        Crossfade(o.sviti to o.okna, animationSpec = tween(if (previewMode) 0 else 900), label = "okna") { (list, okna) ->
            if (okna != null && list.isNotEmpty()) Canvas(Modifier.fillMaxSize()) {
                val k = size.width / 1920f
                for (r in list) drawImage(
                    okna,
                    srcOffset = r.topLeft, srcSize = r.size,
                    dstOffset = IntOffset((r.left * k).toInt(), (r.top * k).toInt()),
                    dstSize = IntSize((r.width * k).toInt(), (r.height * k).toInt()),
                    filterQuality = FilterQuality.Low,
                )
            }
        }
        if (ui.house?.burner == true) Smoke(ui.aurora)
    }
    // ztmavení pod hodinami a lištou, ať se to dá číst i na bílém dni
    val day = o.id.getOrNull(1) == 'd'
    val shade = if (day) Color(0xFF0C2748) else Color(0xFF070A16)
    val awake by animateFloatAsState(if (ui.idle) 0f else 1f, tween(1400), label = "aw")
    Canvas(Modifier.fillMaxSize()) {
        val a = 0.35f + 0.65f * awake
        drawRect(Brush.horizontalGradient(0f to shade.copy(alpha = 0.62f), 0.48f to Color.Transparent))
        drawRect(Brush.verticalGradient(0.52f to Color.Transparent, 0.78f to shade.copy(alpha = 0.58f * a), 1f to shade.copy(alpha = 0.93f * a)))
    }
    Brand(ui)
}

/** Barvy vybrané appky přes celou obrazovku, dům ustoupí do pozadí. */
@Composable
private fun Brand(ui: Ui) {
    var last by remember { mutableStateOf(C.indigo) }
    ui.brand?.let { last = it.tint }
    val a by animateFloatAsState(if (ui.brand != null) 1f else 0f, tween(if (previewMode) 0 else 700, easing = FastOutSlowInEasing), label = "ba")
    val tint by animateColorAsState(last, tween(if (previewMode) 0 else 600), label = "bt")
    if (a < 0.005f) return
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width; val h = size.height
        val dark = lerp(tint, Color.Black, 0.90f)
        drawRect(dark.copy(alpha = 0.72f * a))
        val c = Offset(w * 0.20f, h * 0.42f)
        drawCircle(Brush.radialGradient(0f to lerp(tint, Color.Black, 0.30f).copy(alpha = 0.72f * a), 0.45f to lerp(tint, Color.Black, 0.55f).copy(alpha = 0.55f * a), 1f to Color.Transparent, center = c, radius = w * 0.72f), w * 0.72f, c)
        drawRect(Brush.verticalGradient(0.45f to Color.Transparent, 1f to dark.copy(alpha = 0.95f * a)))
    }
}

/** Kouř z komína, když v kotli hoří hořák. */
@Composable
private fun Smoke(animate: Boolean) {
    val t = if (animate) {
        val tr = rememberInfiniteTransition(label = "smoke")
        val v by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart), label = "s")
        v
    } else 0.4f
    Canvas(Modifier.fillMaxSize()) {
        val k = size.width / 1920f
        for (i in 0 until 5) {
            val p = (t + i / 5f) % 1f
            val c = Offset((1211f + 70f * p * p + 6f * kotlin.math.sin((p * 6f + i).toDouble()).toFloat()) * k, (82f - 120f * p) * k)
            val r = (10f + 34f * p) * k
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.34f * (1f - p) * (p * 8f).coerceAtMost(1f)), Color.Transparent), c, r), r, c)
        }
    }
}
