package social.entourage.android.events.details.feed

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import social.entourage.android.R
import social.entourage.android.events.details.EventHostInitials
import social.entourage.android.home.compose.HomeGlideImage
import social.entourage.android.events.sheets.EventSheet
import social.entourage.android.events.sheets.EventSheetCatalog
import social.entourage.android.ui.theme.ColorOrange
import social.entourage.android.ui.theme.NunitoSansBold
import social.entourage.android.ui.theme.NunitoSansRegular
import social.entourage.android.ui.theme.QuicksandBold

// Valeurs des écrans `V2-S01-Detail` et `V2-S01b-Inscrit` de la maquette Claude Design.
private val SoftBackground = Color(0xFFFEF5EB)
private val AccentSoft = Color(0xFFFEEAE3)
private val Ink = Color(0xFF222222)
private val Muted = Color(0xFF6A6A6A)
private val Separator = Color(0xFFF3F0EC)
private val Faint = Color(0xFF9A9A9A)

/**
 * Bloc « La garantie conviviale » du visiteur : trois lignes, puis, dessous, le bandeau « Première fois ? »
 * (commentaire Jira EN-9906, absent du markup de la maquette), puis « Contacter l'organisateur » (si [showsContactOrganizer]).
 */
@Composable
fun EventGuaranteeBlock(
    showsContactOrganizer: Boolean,
    onFirstTimeLinkClick: () -> Unit,
    onContactOrganizerClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SoftBackground)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.event_detail_guarantee_title),
            modifier = Modifier.semantics { heading() },
            color = Ink,
            fontFamily = QuicksandBold,
            fontSize = 15.sp,
            lineHeight = 22.sp,
        )

        GuaranteeRow(R.drawable.ic_event_gift, R.string.event_detail_guarantee_free, R.string.event_detail_guarantee_free_desc)
        GuaranteeRow(R.drawable.ic_event_heart, R.string.event_detail_guarantee_inclusive, R.string.event_detail_guarantee_inclusive_desc)
        GuaranteeRow(R.drawable.ic_event_messages, R.string.event_detail_guarantee_friendly, R.string.event_detail_guarantee_friendly_desc)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.event_detail_first_time_title),
                color = Ink,
                fontFamily = QuicksandBold,
                fontSize = 14.sp,
            )
            Text(
                text = stringResource(R.string.event_detail_first_time_body),
                color = Muted,
                fontFamily = NunitoSansRegular,
                fontSize = 13.sp,
                lineHeight = 19.sp,
            )
            Text(
                text = stringResource(R.string.event_detail_first_time_link),
                modifier = Modifier.clickable(onClick = onFirstTimeLinkClick),
                color = ColorOrange,
                fontFamily = NunitoSansBold,
                fontSize = 13.sp,
            )
        }

        if (showsContactOrganizer) ContactOrganizerRow(onContactOrganizerClick)
    }
}

/**
 * « Une question, un besoin ? Contacter l'organisateur » : dans « La garantie conviviale » (visiteur) et dans
 * « Avant l'événement » (inscrit, retour d'Alex du 10 décembre).
 */
@Composable
private fun ContactOrganizerRow(onClick: () -> Unit) {
    Row(modifier = Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(R.string.event_detail_contact_prompt) + " ",
            color = Muted,
            fontFamily = NunitoSansRegular,
            fontSize = 13.sp,
        )
        Text(
            text = stringResource(R.string.event_detail_contact_link),
            modifier = Modifier.clickable(onClick = onClick),
            color = ColorOrange,
            fontFamily = NunitoSansBold,
            fontSize = 13.sp,
        )
    }
}

@Composable
private fun GuaranteeRow(@DrawableRes icon: Int, @StringRes boldRes: Int, @StringRes descRes: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painter = painterResource(icon), contentDescription = null, tint = ColorOrange, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        // Les chaînes de description commencent par « · » : l'espace de tête est retiré par Android, on le remet.
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(fontFamily = NunitoSansBold)) { append(stringResource(boldRes)) }
                append(" ")
                append(stringResource(descRes).trim())
            },
            color = Ink,
            fontFamily = NunitoSansRegular,
            fontSize = 13.sp,
            lineHeight = 19.sp,
        )
    }
}

/**
 * Encart « Avant l'événement » de l'inscrit (écran `V2-S01b-Inscrit`, change add-participant-before-you-come) :
 * se présenter dans la discussion (ouvre la conversation), l'organisateur qui accueille (nom « Prénom N. » et photo),
 * venir comme on est, puis « Contacter l'organisateur » ([showsContactOrganizer]). [hostName] absent : la ligne de
 * l'organisateur n'est pas affichée.
 */
@Composable
fun EventBeforeTheEventBlock(
    hostName: String?,
    hostAvatarUrl: String?,
    showsContactOrganizer: Boolean,
    onIntroClick: () -> Unit,
    onContactOrganizerClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SoftBackground)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.event_before_title),
            modifier = Modifier.semantics { heading() },
            color = Ink,
            fontFamily = QuicksandBold,
            fontSize = 15.sp,
            lineHeight = 22.sp,
        )
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onIntroClick),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BeforeTile { Icon(painterResource(R.drawable.ic_event_messages), null, tint = ColorOrange, modifier = Modifier.size(20.dp)) }
            Spacer(Modifier.width(12.dp))
            BeforeText(R.string.event_before_intro_title, stringResource(R.string.event_before_intro_desc), Modifier.weight(1f))
            Icon(painterResource(R.drawable.ic_event_chevron), null, tint = Faint, modifier = Modifier.size(16.dp))
        }
        if (!hostName.isNullOrBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BeforeTile {
                    if (hostAvatarUrl.isNullOrBlank()) {
                        // Sans photo : initiales sur un disque de couleur (maquette V2-S01b-Inscrit).
                        Box(
                            modifier = Modifier.size(28.dp).clip(CircleShape).background(AccentSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = EventHostInitials.of(hostName),
                                color = ColorOrange,
                                fontFamily = QuicksandBold,
                                fontSize = 12.sp,
                            )
                        }
                    } else {
                        HomeGlideImage(
                            url = hostAvatarUrl,
                            modifier = Modifier.size(28.dp),
                            placeholder = R.drawable.placeholder_user,
                            circleCrop = true,
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                BeforeText(
                    titleRes = R.string.event_before_host_title,
                    description = stringResource(R.string.event_before_host_desc),
                    modifier = Modifier.weight(1f),
                    titleArg = hostName,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            BeforeTile { Icon(painterResource(R.drawable.ic_event_heart), null, tint = ColorOrange, modifier = Modifier.size(20.dp)) }
            Spacer(Modifier.width(12.dp))
            BeforeText(R.string.event_before_asis_title, stringResource(R.string.event_before_asis_desc), Modifier.weight(1f))
        }
        if (showsContactOrganizer) ContactOrganizerRow(onContactOrganizerClick)
    }
}

@Composable
private fun BeforeTile(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(Color.White),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun BeforeText(
    @StringRes titleRes: Int,
    description: String,
    modifier: Modifier = Modifier,
    titleArg: String? = null,
) {
    Column(modifier) {
        Text(
            text = if (titleArg != null) stringResource(titleRes, titleArg) else stringResource(titleRes),
            color = Ink,
            fontFamily = NunitoSansBold,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        )
        Text(text = description, color = Muted, fontFamily = NunitoSansRegular, fontSize = 12.sp, lineHeight = 17.sp)
    }
}

/** Bloc « Bon à savoir » : une ligne par fiche livrée (catalogue [EventSheetCatalog]). */
@Composable
fun EventGoodToKnowBlock(
    sheets: List<EventSheet> = EventSheetCatalog.participantSheets,
    onSheetClick: (EventSheet) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SoftBackground)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.event_detail_good_to_know),
            modifier = Modifier.semantics { heading() },
            color = Ink,
            fontFamily = QuicksandBold,
            fontSize = 15.sp,
            lineHeight = 22.sp,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White),
        ) {
            sheets.forEachIndexed { index, sheet ->
                if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Separator))
                SheetRow(sheet, onClick = { onSheetClick(sheet) })
            }
        }
    }
}

@Composable
private fun SheetRow(sheet: EventSheet, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(sheet.tileBackground)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(sheet.iconRes),
                contentDescription = null,
                tint = Color(sheet.tileForeground),
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(sheet.titleRes),
                color = Ink,
                fontFamily = NunitoSansBold,
                fontSize = 14.sp,
            )
            Text(
                text = stringResource(R.string.event_sheet_read_time, sheet.readMinutes),
                color = Muted,
                fontFamily = NunitoSansRegular,
                fontSize = 12.sp,
            )
        }
        Icon(
            painter = painterResource(R.drawable.ic_event_chevron),
            contentDescription = null,
            tint = ColorOrange,
            modifier = Modifier.size(18.dp),
        )
    }
}
