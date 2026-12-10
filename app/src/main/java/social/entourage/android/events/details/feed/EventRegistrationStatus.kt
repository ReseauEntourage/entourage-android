package social.entourage.android.events.details.feed

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import social.entourage.android.R
import social.entourage.android.ui.theme.ColorOrange
import social.entourage.android.ui.theme.NunitoSansRegular
import social.entourage.android.ui.theme.NunitoSansSemiBold
import social.entourage.android.ui.theme.QuicksandBold

/** Ce que la zone « statut d'inscription » affiche sous le bloc « Organisé par » (EN-9897). */
enum class RegistrationStatusState {
    /** Non inscrit, ou organisateur : rien. */
    HIDDEN,

    /** Bandeau vert « Vous êtes inscrit·e — Se désinscrire ». */
    REGISTERED,

    /** Toast sombre « Votre inscription a été annulée. », qui remplace le bandeau après la désinscription. */
    CANCELLED,
}

// Valeurs de la maquette Claude Design « Inscrit — Statut visible » (écrans principal, modale, après désinscription).
/** Accord de « inscrit·e » selon le genre de l'utilisateur connecté (`User.gender` : `female` / `male` / `secret`). */
enum class RegistrationWording { FEMININE, MASCULINE, NEUTRAL }

/** `female` → féminin, `male` → masculin ; `secret`, vide ou inconnu → forme neutre « inscrit·e ». */
fun registrationWordingFor(gender: String?): RegistrationWording = when (gender) {
    "female" -> RegistrationWording.FEMININE
    "male" -> RegistrationWording.MASCULINE
    else -> RegistrationWording.NEUTRAL
}

@StringRes
private fun RegistrationWording.bannerTitleRes(): Int = when (this) {
    RegistrationWording.FEMININE -> R.string.event_registered_banner_title_female
    RegistrationWording.MASCULINE -> R.string.event_registered_banner_title_male
    RegistrationWording.NEUTRAL -> R.string.event_registered_banner_title
}

@StringRes
private fun RegistrationWording.stayRes(): Int = when (this) {
    RegistrationWording.FEMININE -> R.string.event_unregister_dialog_stay_female
    RegistrationWording.MASCULINE -> R.string.event_unregister_dialog_stay_male
    RegistrationWording.NEUTRAL -> R.string.event_unregister_dialog_stay
}

private val BannerBackground = Color(0xFFDEF1E8)
private val BannerBorder = Color(0xFFC4E3CF)
private val CheckGreen = Color(0xFF208054)
private val Ink = Color(0xFF222222)
private val Muted = Color(0xFF6A6A6A)
private val SheetHandle = Color(0xFFDDDDDD)
private val Danger = Color(0xFFC42B30)

private const val TOAST_DURATION_MS = 5_000L

/** Zone de statut d'inscription : à placer pleine largeur sous le bloc « Organisé par ». Vide quand [state] vaut [RegistrationStatusState.HIDDEN]. */
@Composable
fun EventRegistrationStatus(
    state: RegistrationStatusState,
    wording: RegistrationWording,
    onUnregisterClick: () -> Unit,
    onToastDismiss: () -> Unit,
    /** Faux une fois l'événement passé : le bandeau reste, sans « Se désinscrire ». */
    canUnregister: Boolean = true,
) {
    if (state == RegistrationStatusState.HIDDEN) return
    Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(14.dp))
        when (state) {
            RegistrationStatusState.REGISTERED -> RegisteredBanner(wording, canUnregister, onUnregisterClick)
            RegistrationStatusState.CANCELLED -> CancelledToast(onToastDismiss)
            RegistrationStatusState.HIDDEN -> Unit
        }
    }
}

@Composable
private fun RegisteredBanner(wording: RegistrationWording, canUnregister: Boolean, onClick: () -> Unit) {
    val title = stringResource(wording.bannerTitleRes())
    val action = stringResource(R.string.event_registered_banner_action)
    val description = if (canUnregister) "$title — $action" else title
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(BannerBackground)
            .drawBehind {
                // Filets de 1 dp en haut et en bas, comme `border-top` / `border-bottom` de la maquette.
                val stroke = 1.dp.toPx()
                drawLine(BannerBorder, Offset(0f, stroke / 2), Offset(size.width, stroke / 2), stroke)
                drawLine(BannerBorder, Offset(0f, size.height - stroke / 2), Offset(size.width, size.height - stroke / 2), stroke)
            }
            .then(if (canUnregister) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f, fill = false),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(CheckGreen),
                contentAlignment = Alignment.Center,
            ) {
                CheckMark(
                    width = 11.dp,
                    height = 8.dp,
                    strokeWidth = 1.8.dp,
                    start = Offset(1f, 4f),
                    middle = Offset(4.2f, 7f),
                    end = Offset(10f, 1f),
                    color = Color.White,
                )
            }
            Text(
                text = title,
                color = Ink,
                fontFamily = QuicksandBold,
                fontSize = 15.sp,
            )
        }
        if (canUnregister) {
            Text(
                text = action,
                modifier = Modifier.padding(start = 12.dp),
                color = ColorOrange,
                fontFamily = NunitoSansSemiBold,
                fontSize = 14.sp,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun CancelledToast(onDismiss: () -> Unit) {
    LaunchedEffect(Unit) {
        delay(TOAST_DURATION_MS)
        onDismiss()
    }
    val closeLabel = stringResource(R.string.close)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Ink)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
        ) {
            CheckMark(
                width = 10.dp,
                height = 8.dp,
                strokeWidth = 1.6.dp,
                start = Offset(1f, 4f),
                middle = Offset(3.7f, 6.5f),
                end = Offset(9f, 1f),
                color = Color.White,
            )
        }
        Text(
            text = stringResource(R.string.event_unregister_success_toast),
            modifier = Modifier.weight(1f),
            color = Color.White,
            fontFamily = NunitoSansSemiBold,
            fontSize = 14.sp,
        )
        Text(
            text = "×",
            modifier = Modifier
                .clickable(role = Role.Button, onClick = onDismiss)
                .semantics { contentDescription = closeLabel }
                .padding(horizontal = 4.dp),
            color = Color.White.copy(alpha = 0.6f),
            fontSize = 18.sp,
        )
    }
}

/** Coche tracée comme dans la maquette (SVG `viewBox` = taille en dp), sans dépendre d'une icône. */
@Composable
private fun CheckMark(
    width: Dp,
    height: Dp,
    strokeWidth: Dp,
    start: Offset,
    middle: Offset,
    end: Offset,
    color: Color,
) {
    Canvas(Modifier.size(width, height)) {
        val path = Path().apply {
            moveTo(start.x.dp.toPx(), start.y.dp.toPx())
            lineTo(middle.x.dp.toPx(), middle.y.dp.toPx())
            lineTo(end.x.dp.toPx(), end.y.dp.toPx())
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/** Modale de confirmation (bottom sheet) ouverte par le bandeau : « Me désinscrire » ou « Rester inscrit·e » (accordé selon le genre). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnregisterEventSheet(
    wording: RegistrationWording,
    onConfirm: () -> Unit,
    onStay: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onStay,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        scrimColor = Color.Black.copy(alpha = 0.52f),
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            // Poignée : 36 × 4 dp, 12 dp au-dessus et 20 dp au-dessous.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 36.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(SheetHandle),
                )
            }
            Text(
                text = stringResource(R.string.event_unregister_dialog_title),
                modifier = Modifier
                    .semantics { heading() }
                    .padding(bottom = 10.dp),
                color = Ink,
                fontFamily = QuicksandBold,
                fontSize = 24.sp,
                lineHeight = 30.sp,
            )
            Text(
                text = stringResource(R.string.event_unregister_dialog_body),
                modifier = Modifier.padding(bottom = 28.dp),
                color = Muted,
                fontFamily = NunitoSansRegular,
                fontSize = 15.sp,
                lineHeight = 22.sp,
            )
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SheetButton(
                    text = stringResource(R.string.event_unregister_dialog_confirm),
                    containerColor = Danger,
                    contentColor = Color.White,
                    border = null,
                    onClick = onConfirm,
                )
                SheetButton(
                    text = stringResource(wording.stayRes()),
                    containerColor = Color.White,
                    contentColor = ColorOrange,
                    border = BorderStroke(1.5.dp, SheetHandle),
                    onClick = onStay,
                )
            }
        }
    }
}

@Composable
private fun SheetButton(
    text: String,
    containerColor: Color,
    contentColor: Color,
    border: BorderStroke?,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(CircleShape)
            .background(containerColor)
            .then(if (border != null) Modifier.border(border, CircleShape) else Modifier)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = contentColor,
            fontFamily = QuicksandBold,
            fontSize = 14.sp,
            letterSpacing = 0.2.sp,
        )
    }
}
