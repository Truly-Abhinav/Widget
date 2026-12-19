package app.glasstime

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object C {
    val bg = Color(0xFF07080D)
    val a = Color(0xFFA5D3FF)
    val b = Color(0xFF7C83FF)
    val sub = Color.White.copy(alpha = 0.6f)
    val dim = Color.White.copy(alpha = 0.38f)
    val good = Color(0xFF6EE7A8)
    val warn = Color(0xFFFFB86B)
}

@Composable
fun T(
    text: String, size: Int, color: Color = Color.White, weight: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier, align: TextAlign? = null, spacing: Float = 0f,
) = Text(text, modifier, color = color, fontSize = size.sp, fontWeight = weight, textAlign = align, letterSpacing = spacing.sp)

@Composable
fun Glass(
    modifier: Modifier = Modifier, radius: Dp = 28.dp, pad: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    Column(
        modifier.clip(shape)
            .background(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.04f))))
            .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.38f), Color.White.copy(alpha = 0.04f), Color.White.copy(alpha = 0.16f))), shape)
            .padding(pad),
        content = content,
    )
}

@Composable
fun GlassApp(tick: Int) {
    val ctx = LocalContext.current
    val granted = remember(tick) { UsageCollector.hasPermission(ctx) }
    Box(Modifier.fillMaxSize().background(C.bg)) {
        Orb(Color(0xFF3D5AFE), (-90).dp, (-60).dp, 320.dp, 0.42f)
        Orb(Color(0xFF9B5CFF), 170.dp, 260.dp, 300.dp, 0.30f)
        Orb(Color(0xFF14B8D4), (-60).dp, 620.dp, 280.dp, 0.22f)
        if (granted) Dashboard(tick) else Onboarding()
    }
}

@Composable
private fun Orb(color: Color, x: Dp, y: Dp, size: Dp, alpha: Float) {
    Box(Modifier.offset(x, y).size(size).blur(110.dp, BlurredEdgeTreatment.Unbounded).background(color.copy(alpha = alpha), CircleShape))
}

@Composable
fun GlassButton(text: String, primary: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.fillMaxWidth().clip(shape)
            .background(if (primary) Brush.horizontalGradient(listOf(C.a.copy(alpha = 0.34f), C.b.copy(alpha = 0.34f))) else Brush.linearGradient(listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.06f))))
            .border(1.dp, Color.White.copy(alpha = if (primary) 0.4f else 0.18f), shape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(vertical = 15.dp),
        contentAlignment = Alignment.Center,
    ) { T(text, 15, Color.White, FontWeight.Medium) }
}

private fun openUsageAccess(ctx: Context) {
    try {
        ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
    } catch (_: Exception) {
        ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
    }
}

@Composable
fun Onboarding() {
    val ctx = LocalContext.current
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        T("Glass Time", 13, C.sub, FontWeight.Medium, spacing = 2f)
        Spacer(Modifier.height(10.dp))
        T("Your screen time,\nbeautifully clear.", 38, Color.White, FontWeight.Light)
        Spacer(Modifier.height(24.dp))
        Glass {
            T("What it reads", 12, C.sub, FontWeight.Medium, spacing = 1.2f)
            Spacer(Modifier.height(8.dp))
            T("How long each app is on screen and how often you open it. That's all.", 15, Color.White)
            Spacer(Modifier.height(12.dp))
            T("Everything stays on this phone. The app has no internet permission.", 13, C.sub)
        }
        Spacer(Modifier.height(18.dp))
        GlassButton("Allow usage access", primary = true) { openUsageAccess(ctx) }
        Spacer(Modifier.height(12.dp))
        T("Find Glass Time in the list, switch it on, then come back.", 12, C.dim, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
fun Dashboard(tick: Int) {
    val ctx = LocalContext.current
    var range by remember { mutableStateOf(Range.DAY) }
    var data by remember { mutableStateOf<DashData?>(null) }
    LaunchedEffect(range, tick) {
        data = DashboardLoader.load(ctx, range)
        WidgetRenderer.updateAll(ctx)
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Header(data?.summary)
        Segmented(range) { range = it }
        data?.let { d ->
            ChartCard(d)
            StatRow(d)
            AppsCard(d)
            HeatCard(d)
            InsightsCard(d)
            SetupCard()
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun Header(s: Summary?) {
    Column(Modifier.padding(top = 14.dp, start = 4.dp)) {
        T("SCREEN TIME · TODAY", 11, C.sub, FontWeight.Medium, spacing = 1.4f)
        T(if (s == null) "—" else Fmt.dur(s.todayMs), 56, Color.White, FontWeight.Light)
        if (s != null) {
            val d = Fmt.delta(s.todayMs, s.yesterdaySameMs)
            val col = when (d?.second) { -1 -> C.good; 1 -> C.warn; else -> C.sub }
            Spacer(Modifier.height(4.dp))
            T(d?.first ?: "No data for yesterday yet", 14, col, FontWeight.Medium)
        }
    }
}

@Composable
fun Segmented(sel: Range, onSel: (Range) -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(Modifier.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = 0.07f)).border(1.dp, Color.White.copy(alpha = 0.12f), shape).padding(4.dp)) {
        Range.values().forEach { r ->
            val on = r == sel
            val bg by animateColorAsState(if (on) Color.White.copy(alpha = 0.18f) else Color.Transparent, tween(250), label = "seg")
            Box(
                Modifier.weight(1f).clip(shape).background(bg)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSel(r) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) { T(r.label, 13, if (on) Color.White else C.sub, FontWeight.Medium) }
        }
    }
}

@Composable
fun ChartCard(d: DashData) {
    var sel by remember(d.range) { mutableStateOf<Int?>(null) }
    Glass(Modifier.fillMaxWidth()) {
        val s = sel?.let { d.bars.getOrNull(it) }
        T(
            when {
                s != null -> s.detail
                d.range == Range.DAY -> "Today by hour"
                d.range == Range.WEEK -> "Last 7 days"
                else -> "Last 30 days"
            }, 12, C.sub, FontWeight.Medium, spacing = 0.8f,
        )
        T(
            when {
                s != null -> if (s.tracked) Fmt.dur(s.ms) else "No data"
                else -> Fmt.dur(d.totalMs)
            }, 30, Color.White, FontWeight.Light,
        )
        Spacer(Modifier.height(14.dp))
        BarChart(d.bars, sel, { sel = it }, Modifier.fillMaxWidth().height(150.dp))
        Spacer(Modifier.height(8.dp))
        if (d.range == Range.WEEK) {
            Row(Modifier.fillMaxWidth()) { d.bars.forEach { T(it.label, 11, if (it.highlight) Color.White else C.dim, modifier = Modifier.weight(1f), align = TextAlign.Center) } }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { d.axis.forEach { T(it, 11, C.dim) } }
        }
    }
}

@Composable
fun BarChart(bars: List<Bar>, selected: Int?, onSelect: (Int?) -> Unit, modifier: Modifier) {
    val prog = remember(bars) { Animatable(0f) }
    LaunchedEffect(bars) { prog.animateTo(1f, tween(750, easing = FastOutSlowInEasing)) }
    val maxV = (bars.maxOfOrNull { it.ms } ?: 0L).coerceAtLeast(10 * 60_000L).toFloat()
    Canvas(
        modifier.pointerInput(bars, selected) {
            detectTapGestures { o ->
                val i = (o.x / (size.width / bars.size)).toInt().coerceIn(0, bars.size - 1)
                onSelect(if (selected == i) null else i)
            }
        },
    ) {
        val n = bars.size
        val slot = size.width / n
        val bw = slot * if (n > 20) 0.56f else 0.5f
        for (k in 1..3) {
            val y = size.height * k / 4f
            drawLine(Color.White.copy(alpha = 0.06f), Offset(0f, y), Offset(size.width, y), 1f)
        }
        bars.forEachIndexed { i, b ->
            val x = i * slot + (slot - bw) / 2f
            val h = maxOf(bw, size.height * (b.ms / maxV) * prog.value)
            val dim = selected != null && selected != i
            if (b.ms <= 0) {
                drawRoundRect(Color.White.copy(alpha = if (b.tracked) 0.12f else 0.05f), Offset(x, size.height - bw), Size(bw, bw), CornerRadius(bw / 2))
            } else {
                val hi = b.highlight || selected == i
                val top = size.height - h
                drawRoundRect(
                    Brush.verticalGradient(
                        listOf(if (hi) Color.White else C.a, if (hi) Color(0xFFB9C6FF) else C.b),
                        startY = top, endY = size.height,
                    ),
                    Offset(x, top), Size(bw, h), CornerRadius(bw / 2), alpha = if (dim) 0.45f else 1f,
                )
            }
        }
    }
}

@Composable
fun StatRow(d: DashData) {
    val total = if (d.range == Range.DAY) "Today" else if (d.range == Range.WEEK) "7 days" else "30 days"
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Stat(d.avgLabel, Fmt.dur(d.avgMs), Modifier.weight(1f))
        Stat("Total · $total", Fmt.dur(d.totalMs), Modifier.weight(1f))
        Stat("App opens", "${d.launches}", Modifier.weight(1f))
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    Glass(modifier, radius = 22.dp, pad = 14.dp) {
        T(label, 10, C.sub, FontWeight.Medium, spacing = 0.4f)
        Spacer(Modifier.height(4.dp))
        T(value, 20, Color.White, FontWeight.Light)
    }
}

@Composable
fun AppIcon(pkg: String, size: Dp) {
    val ctx = LocalContext.current
    val bmp = remember(pkg) { Apps.icon(ctx, pkg, 120)?.asImageBitmap() }
    if (bmp != null) Image(bmp, null, Modifier.size(size))
    else Box(Modifier.size(size).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.15f)))
}

@Composable
fun AppsCard(d: DashData) {
    var byOpens by remember { mutableStateOf(false) }
    val rows = (if (byOpens) d.apps.sortedByDescending { it.launches } else d.apps).take(8)
    val ref = if (byOpens) rows.firstOrNull()?.launches?.toFloat() ?: 1f else rows.firstOrNull()?.fgMs?.toFloat() ?: 1f
    Glass(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            T("Apps", 12, C.sub, FontWeight.Medium, Modifier.weight(1f), spacing = 0.8f)
            Row(Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.08f)).padding(3.dp)) {
                listOf("Time" to false, "Opens" to true).forEach { (t, v) ->
                    Box(
                        Modifier.clip(RoundedCornerShape(50)).background(if (byOpens == v) Color.White.copy(alpha = 0.2f) else Color.Transparent)
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { byOpens = v }
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    ) { T(t, 12, if (byOpens == v) Color.White else C.sub, FontWeight.Medium) }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (rows.isEmpty()) T("No app usage recorded yet.", 14, C.sub)
        rows.forEach { r ->
            val frac = ((if (byOpens) r.launches.toFloat() else r.fgMs.toFloat()) / ref).coerceIn(0f, 1f)
            val anim by animateFloatAsState(frac, tween(600), label = "bar")
            Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(r.pkg, 38.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(Modifier.fillMaxWidth()) {
                        T(r.label, 14, Color.White, FontWeight.Medium, Modifier.weight(1f))
                        T(if (byOpens) Fmt.opens(r.launches) else Fmt.dur(r.fgMs), 13, Color.White)
                    }
                    Spacer(Modifier.height(2.dp))
                    T(if (byOpens) Fmt.dur(r.fgMs) else Fmt.opens(r.launches), 11, C.dim)
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.08f))) {
                        Box(Modifier.fillMaxWidth(anim).fillMaxHeight().clip(RoundedCornerShape(50)).background(Brush.horizontalGradient(listOf(C.a, C.b))))
                    }
                }
            }
        }
    }
}

@Composable
fun HeatCard(d: DashData) {
    Glass(Modifier.fillMaxWidth()) {
        T("Usage heatmap", 12, C.sub, FontWeight.Medium, spacing = 0.8f)
        T("Average by weekday and hour · ${d.heatDays} recorded day${if (d.heatDays == 1) "" else "s"}", 11, C.dim)
        Spacer(Modifier.height(12.dp))
        val maxV = d.heat.maxOf { it.maxOrNull() ?: 0.0 }.coerceAtLeast(1.0)
        Row {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                listOf("M", "T", "W", "T", "F", "S", "S").forEach { T(it, 10, C.dim, modifier = Modifier.height(20.dp).width(14.dp)) }
            }
            Canvas(Modifier.weight(1f).height(20.dp * 7 + 3.dp * 6)) {
                val gap = 3.dp.toPx(); val ch = 20.dp.toPx()
                val cw = (size.width - gap * 23) / 24f
                for (r in 0..6) for (h in 0..23) {
                    val t = (d.heat[r][h] / maxV).toFloat().coerceIn(0f, 1f)
                    val col = lerp(Color.White.copy(alpha = 0.06f), lerp(C.a, C.b, t), Math.pow(t.toDouble(), 0.6).toFloat())
                    drawRoundRect(col, Offset(h * (cw + gap), r * (ch + gap)), Size(cw, ch), CornerRadius(4.dp.toPx()))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth().padding(start = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("12 AM", "6 AM", "12 PM", "6 PM").forEach { T(it, 10, C.dim) }
        }
    }
}

@Composable
fun InsightsCard(d: DashData) {
    Glass(Modifier.fillMaxWidth()) {
        T("Insights", 12, C.sub, FontWeight.Medium, spacing = 0.8f)
        Spacer(Modifier.height(10.dp))
        d.insights.forEach {
            Row(Modifier.padding(vertical = 5.dp)) {
                Box(Modifier.padding(top = 7.dp, end = 12.dp).size(6.dp).clip(CircleShape).background(Brush.linearGradient(listOf(C.a, C.b))))
                T(it, 15, Color.White.copy(alpha = 0.92f))
            }
        }
    }
}

@Composable
fun SetupCard() {
    val ctx = LocalContext.current
    Glass(Modifier.fillMaxWidth()) {
        T("Keep it running", 12, C.sub, FontWeight.Medium, spacing = 0.8f)
        Spacer(Modifier.height(8.dp))
        T("realme's battery manager can pause background updates. Allow background activity for Glass Time (Settings → Apps → Glass Time → Battery usage) and lock the app in Recents.", 13, C.sub)
        Spacer(Modifier.height(14.dp))
        GlassButton("Battery optimisation settings") {
            try { ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            catch (_: Exception) { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))) }
        }
        Spacer(Modifier.height(10.dp))
        GlassButton("Add widget to home screen", primary = true) {
            val mgr = AppWidgetManager.getInstance(ctx)
            if (mgr.isRequestPinAppWidgetSupported) mgr.requestPinAppWidget(ComponentName(ctx, ScreenTimeWidget::class.java), null, null)
        }
    }
}
