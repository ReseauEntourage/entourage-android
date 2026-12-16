package social.entourage.android.circle

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import social.entourage.android.R
import social.entourage.android.api.model.Circle
import social.entourage.android.api.model.CirclePerson
import uniffi.entourage_circle.Cloud
import uniffi.entourage_circle.Person
import uniffi.entourage_circle.PlacedPerson
import uniffi.entourage_circle.computeLayout
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin

private val SkyTop = Color(0xFF1B2A4E)
private val SkyBottom = Color(0xFF3A2459)
private val CloseColor = Color(0xFFFFB27A)
private val EventsColor = Color(0xFFD2A8FF)
private val GroupsColor = Color(0xFF9CC0FF)

private fun Cloud.color() = when (this) {
    Cloud.CLOSE -> CloseColor
    Cloud.EVENTS -> EventsColor
    Cloud.GROUPS -> GroupsColor
}

@Composable
fun CircleScreen(state: CircleUiState, seed: Long, onBack: () -> Unit, onRetry: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(SkyTop, SkyBottom)))
            .systemBarsPadding()
    ) {
        Column(Modifier.fillMaxSize()) {
            Text(
                text = "←",
                color = Color.White,
                fontSize = 26.sp,
                modifier = Modifier
                    .padding(16.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onBack)
                    .padding(8.dp)
            )
            when (state) {
                CircleUiState.Loading -> Centered { CircularProgressIndicator(color = Color.White) }
                CircleUiState.Error -> Centered {
                    Text(stringResource(R.string.circle_error), color = Color.White, textAlign = TextAlign.Center)
                    Text(
                        stringResource(R.string.circle_retry),
                        color = CloseColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .padding(top = 16.dp)
                            .clickable(onClick = onRetry)
                            .padding(12.dp)
                    )
                }
                is CircleUiState.Loaded -> CircleContent(state.circle, seed)
            }
        }
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) { content() }
}

@Composable
private fun CircleContent(circle: Circle, seed: Long) {
    var selected by remember { mutableStateOf<CirclePerson?>(null) }
    val byId = remember(circle) { (circle.close + circle.events + circle.groups).associateBy { it.id.toLong() } }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 24.dp)) {
            Text(stringResource(R.string.circle_title), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text(
                text = if (circle.total == 0) stringResource(R.string.circle_empty)
                else pluralStringResource(R.plurals.circle_subtitle, circle.total, circle.total),
                color = Color.White.copy(alpha = 0.8f),
                fontSize = 16.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val w = maxWidth.value
            val h = maxHeight.value
            val layout = remember(circle, w, h, seed) {
                runCatching {
                    val people = circle.close.map { Person(it.id.toLong(), Cloud.CLOSE) } +
                        circle.events.map { Person(it.id.toLong(), Cloud.EVENTS) } +
                        circle.groups.map { Person(it.id.toLong(), Cloud.GROUPS) }
                    computeLayout(people, w, h, seed.toULong())
                }
            }.getOrNull()

            if (layout == null) {
                // Native library missing (see rust/README.md): do not crash the app.
                Centered { Text(stringResource(R.string.circle_error), color = Color.White, textAlign = TextAlign.Center) }
            } else {
                CloudsCanvas(layout.clouds, layout.people, byId, selected?.id?.toLong()) { id -> selected = id?.let { byId[it] } }
            }
        }

        Legend(circle)
        Text(
            text = selected?.displayName.orEmpty(),
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp)
        )
    }
}

@Composable
private fun CloudsCanvas(
    clouds: List<uniffi.entourage_circle.CloudShape>,
    people: List<PlacedPerson>,
    byId: Map<Long, CirclePerson>,
    selectedId: Long?,
    onSelect: (Long?) -> Unit
) {
    val density = LocalDensity.current.density
    val measurer = rememberTextMeasurer()
    val drift by rememberInfiniteTransition(label = "drift").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(7000, easing = LinearEasing), RepeatMode.Restart),
        label = "drift"
    )

    Canvas(
        Modifier
            .fillMaxSize()
            .pointerInput(people) {
                detectTapGestures { tap ->
                    val hit = people.minByOrNull { hypot(tap.x - it.x * density, tap.y - it.y * density) }
                    val close = hit != null && hypot(tap.x - hit.x * density, tap.y - hit.y * density) <= hit.radius * density * 1.8f
                    onSelect(if (close) hit?.id else null)
                }
            }
    ) {
        // Soft glowing clouds, outermost first.
        clouds.forEach { c ->
            val center = Offset(c.cx * density, c.cy * density)
            val rx = c.rx * density
            val ry = c.ry * density
            scale(scaleX = 1f, scaleY = if (rx > 0f) ry / rx else 1f, pivot = center) {
                drawCircle(
                    brush = Brush.radialGradient(
                        0f to c.cloud.color().copy(alpha = 0.30f),
                        0.7f to c.cloud.color().copy(alpha = 0.12f),
                        1f to Color.Transparent,
                        center = center,
                        radius = rx.coerceAtLeast(1f)
                    ),
                    radius = rx.coerceAtLeast(1f),
                    center = center
                )
            }
        }

        people.forEach { p ->
            val wave = sin(2 * PI * (drift + p.phase)).toFloat()
            val wave2 = sin(2 * PI * (drift * 2 + p.phase * 3)).toFloat()
            val pos = Offset((p.x + wave * 3f) * density, (p.y + wave2 * 3f) * density)
            val r = p.radius * density
            val color = p.cloud.color()
            drawCircle(color.copy(alpha = 0.22f), radius = r * 1.9f, center = pos)
            drawCircle(color, radius = r, center = pos)
            if (p.id == selectedId) drawCircle(Color.White, radius = r * 1.25f, center = pos, style = Stroke(width = 2.5f * density))
            if (r >= 12f * density) {
                val initials = initialsOf(byId[p.id]?.displayName)
                val layoutResult = measurer.measure(initials, TextStyle(color = SkyTop, fontSize = (r / density * 0.75f).sp, fontWeight = FontWeight.Bold))
                drawText(layoutResult, topLeft = Offset(pos.x - layoutResult.size.width / 2f, pos.y - layoutResult.size.height / 2f))
            }
        }
    }
}

@Composable
private fun Legend(circle: Circle) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        LegendItem(CloseColor, R.string.circle_legend_close, circle.counts.close)
        LegendItem(EventsColor, R.string.circle_legend_events, circle.counts.events)
        LegendItem(GroupsColor, R.string.circle_legend_groups, circle.counts.groups)
    }
}

@Composable
private fun LegendItem(color: Color, label: Int, count: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Text("  $count", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        Text(stringResource(label), color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp, textAlign = TextAlign.Center)
    }
}

private fun initialsOf(name: String?): String =
    name.orEmpty().trim().split(" ").filter { it.isNotEmpty() }.take(2).joinToString("") { it.first().uppercase() }
