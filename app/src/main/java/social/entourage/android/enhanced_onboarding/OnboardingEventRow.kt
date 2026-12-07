package social.entourage.android.enhanced_onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import social.entourage.android.R
import social.entourage.android.api.model.Events
import social.entourage.android.ui.theme.ColorOrange
import social.entourage.android.ui.theme.NunitoSansBold
import social.entourage.android.ui.theme.NunitoSansRegular
import social.entourage.android.ui.theme.NunitoSansSemiBold
import java.text.DateFormat

data class OnboardingEventUi(val id: Int?, val title: String, val dateTime: String?, val isOnline: Boolean)

fun Events.toOnboardingEventUi(dateFormat: DateFormat) = OnboardingEventUi(
    id = id,
    title = title.orEmpty(),
    dateTime = metadata?.startsAt?.let { dateFormat.format(it) },
    isOnline = online == true,
)

private val EventRowShape = RoundedCornerShape(16.dp)

/** Mini-cards des événements de l'écran de fin d'onboarding (EN-9894), au style d'`ExplorerRow` (suggestion/). */
@Composable
fun OnboardingEventsList(events: List<OnboardingEventUi>, onClick: (OnboardingEventUi) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        events.forEach { event -> OnboardingEventRow(event) { onClick(event) } }
    }
}

@Composable
fun OnboardingEventRow(event: OnboardingEventUi, onClick: () -> Unit) {
    val onlineLabel = stringResource(R.string.online)
    val subtitle = listOfNotNull(event.dateTime, onlineLabel.takeIf { event.isOnline }).joinToString(" · ")
    val readout = listOf(event.title, subtitle).filter { it.isNotBlank() }.joinToString(". ")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(EventRowShape)
            .background(Color.White)
            .border(1.dp, colorResource(R.color.beige), EventRowShape)
            .clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = readout
                role = Role.Button
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFFFDDCD0)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_onboarding_event_calendar),
                contentDescription = null,
                // Orange déjà dans le vecteur : pas de teinte, donc rien qui puisse le rendre transparent
                tint = Color.Unspecified,
                modifier = Modifier.size(22.dp),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                event.title,
                color = Color(0xFF1A1A1A),
                fontFamily = NunitoSansSemiBold,
                fontSize = 14.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    color = Color(0xFF6D6C6C),
                    fontFamily = NunitoSansRegular,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text("›", color = ColorOrange, fontFamily = NunitoSansBold, fontSize = 22.sp)
    }
}
