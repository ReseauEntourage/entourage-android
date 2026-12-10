package social.entourage.android.events.sheets

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.annotation.StringRes
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import social.entourage.android.R
import social.entourage.android.base.BaseActivity
import social.entourage.android.discussions.DiscussionsPresenter
import social.entourage.android.events.details.PrivateConversationLauncher
import social.entourage.android.home.HomePresenter
import social.entourage.android.tools.log.AnalyticsEvents
import social.entourage.android.ui.theme.ColorOrange
import social.entourage.android.ui.theme.NunitoSansBold
import social.entourage.android.ui.theme.NunitoSansRegular
import social.entourage.android.ui.theme.QuicksandBold

/**
 * Page d'une fiche « Bon à savoir » (change improve-event-journey, écrans `V2-Fiche-*` de la maquette).
 * Ouverte depuis la page d'un événement ou par le lien profond `/app/event-sheets/<id>`.
 */
class EventSheetActivity : BaseActivity() {

    private val homePresenter: HomePresenter by viewModels()
    private val discussionsPresenter: DiscussionsPresenter by lazy { DiscussionsPresenter() }
    private var teamContactId by mutableStateOf<Int?>(null)
    private var isOpeningTeamConversation = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val sheetId = intent.getStringExtra(EXTRA_SHEET_ID).orEmpty()
        val sheet = EventSheetCatalog.sheet(sheetId)
        val content = EventSheetContentCatalog.content(sheetId)
        if (sheet == null || content == null) {
            finish()
            return
        }
        val origin = SheetOrigin.from(intent.getStringExtra(EXTRA_ORIGIN))
        if (savedInstanceState == null) {
            AnalyticsEvents.logEvent(AnalyticsEvents.eventSheetView(sheetId))
        }
        if (content.showsTeamContact) {
            // Le contact Entourage de la personne vient du résumé d'accueil ; sans lui, le lien n'est pas affiché.
            homePresenter.summary.observe(this) { teamContactId = it?.moderator?.id }
            homePresenter.getSummary()
            discussionsPresenter.newConversation.observe(this) { conversation ->
                if (!isOpeningTeamConversation) return@observe
                isOpeningTeamConversation = false
                conversation?.let { PrivateConversationLauncher.open(this, it) }
            }
        }
        setContent {
            EventSheetScreen(
                sheet = sheet,
                content = content,
                backLabelRes = origin.backLabelRes,
                canWriteToTeam = teamContactId != null,
                onWriteToTeam = {
                    teamContactId?.let {
                        isOpeningTeamConversation = true
                        discussionsPresenter.createOrGetConversation(it.toString())
                    }
                },
                onOpenSheet = { open(this, it, SheetOrigin.SHEET) },
                onClose = { finish() },
            )
        }
    }

    /** D'où la fiche est ouverte : fixe le libellé du bouton du bas (la fiche se referme de la même façon). */
    enum class SheetOrigin(@StringRes val backLabelRes: Int) {
        /** Depuis la page d'un événement. */
        EVENT(R.string.event_sheet_back_to_event),

        /** Depuis un lien (email, lien universel) : il n'y a pas de page d'événement derrière. */
        LINK(R.string.event_sheet_close),

        /** Depuis une autre fiche. */
        SHEET(R.string.back);

        companion object {
            fun from(name: String?): SheetOrigin = entries.firstOrNull { it.name == name } ?: EVENT
        }
    }

    companion object {
        private const val EXTRA_SHEET_ID = "event_sheet_id"
        private const val EXTRA_ORIGIN = "event_sheet_origin"

        /** @return faux si l'identifiant ne correspond à aucune fiche livrée (le lien est alors ignoré). */
        fun open(context: Context, sheetId: String, origin: SheetOrigin = SheetOrigin.EVENT): Boolean {
            if (EventSheetCatalog.sheet(sheetId) == null || EventSheetContentCatalog.content(sheetId) == null) return false
            context.startActivity(
                Intent(context, EventSheetActivity::class.java)
                    .putExtra(EXTRA_SHEET_ID, sheetId)
                    .putExtra(EXTRA_ORIGIN, origin.name)
            )
            return true
        }
    }
}

// Valeurs de la maquette (`V2-Fiche-*`) : fond #FFFCFA, tuile #FEEAE3, trait #EBEBEB.
private val PageBackground = Color(0xFFFFFCFA)
private val TileBackground = Color(0xFFFEEAE3)
private val Line = Color(0xFFEBEBEB)
private val Ink = Color(0xFF222222)
private val Muted = Color(0xFF6A6A6A)
private val OrangeDark = Color(0xFFF55F24)
private val SoftBackground = Color(0xFFFEF5EB)
private val ButtonBorder = Color(0xFFDDDDDD)

@Composable
fun EventSheetScreen(
    sheet: EventSheet,
    content: EventSheetContent,
    onClose: () -> Unit,
    @StringRes backLabelRes: Int = R.string.event_sheet_back_to_event,
    canWriteToTeam: Boolean = false,
    onWriteToTeam: () -> Unit = {},
    onOpenSheet: (String) -> Unit = {},
) {
    // Les fiches ne sont écrites qu'en français : tant qu'elles ne sont pas traduites, mise en page de gauche à droite
    // (texte aligné à gauche) même quand la langue de l'application s'écrit de droite à gauche (arabe).
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Column(modifier = Modifier.fillMaxSize().background(PageBackground)) {
        Row(
            modifier = Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(33.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(BorderStroke(1.dp, ButtonBorder), CircleShape)
                    .clickable(role = Role.Button, onClick = onClose)
                    .semantics { contentDescription = "Retour" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_event_chevron), null, tint = Ink, modifier = Modifier.size(18.dp).rotate(180f))
            }
            Text(
                text = stringResource(sheet.titleRes),
                modifier = Modifier.weight(1f).semantics { heading() },
                color = Ink,
                fontFamily = QuicksandBold,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.width(33.dp))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Line))

        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (content.heroIcons.isNotEmpty()) Hero(content.heroIcons)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(painterResource(R.drawable.ic_event_book), null, tint = ColorOrange, modifier = Modifier.size(16.dp))
                    Text(
                        text = stringResource(R.string.event_sheet_kicker, sheet.readMinutes),
                        color = ColorOrange,
                        fontFamily = NunitoSansBold,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                }
                Text(
                    text = content.title,
                    modifier = Modifier.semantics { heading() },
                    color = Ink,
                    fontFamily = QuicksandBold,
                    fontSize = 24.sp,
                    lineHeight = 30.sp,
                )
                content.subtitle?.let {
                    Text(it, color = Muted, fontFamily = NunitoSansRegular, fontSize = 15.sp, lineHeight = 22.sp)
                }
            }
            content.blocks.forEach { Block(it, onOpenSheet) }
        }

        Column(
            modifier = Modifier.fillMaxWidth().background(PageBackground).navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (content.showsTeamContact && canWriteToTeam) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(BorderStroke(1.dp, ButtonBorder), CircleShape)
                        .clickable(role = Role.Button, onClick = onWriteToTeam)
                        .testTag("event_sheet_write_team"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                ) {
                    Icon(painterResource(R.drawable.ic_event_write), null, tint = Ink, modifier = Modifier.size(16.dp))
                    Text(
                        text = stringResource(R.string.event_sheet_write_team),
                        color = Ink,
                        fontFamily = QuicksandBold,
                        fontSize = 14.sp,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(CircleShape)
                    .background(ColorOrange)
                    .clickable(role = Role.Button, onClick = onClose)
                    .testTag("event_sheet_back"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(backLabelRes),
                    color = Color.White,
                    fontFamily = QuicksandBold,
                    fontSize = 14.sp,
                )
            }
        }
    }
    }
}

/** Bandeau d'illustration de 132 dp : trois disques et deux ornements, positionnés comme dans la maquette. */
@Composable
private fun Hero(icons: List<Int>) {
    Box(modifier = Modifier.fillMaxWidth().height(132.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFFFFEADC))) {
        Disc(icons[0], 56.dp, ColorOrange, Color.White, -8f, 34.dp, 26.dp)
        Disc(icons[1], 64.dp, Color(0xFFFFC849), Color(0xFF5C4632), 0f, 150.dp, 54.dp)
        Disc(icons[2], 52.dp, Color(0xFFC0E9EA), Color(0xFF0F355B), 10f, 252.dp, 18.dp)
        Box(Modifier.offset(290.dp, 100.dp).size(10.dp).clip(CircleShape).background(OrangeDark))
        Box(Modifier.offset(118.dp, 22.dp).width(7.dp).height(16.dp).rotate(30f).clip(RoundedCornerShape(4.dp)).background(ColorOrange))
    }
}

@Composable
private fun Disc(icon: Int, size: Dp, background: Color, foreground: Color, angle: Float, x: Dp, y: Dp) {
    Box(
        modifier = Modifier.offset(x, y).size(size).rotate(angle).clip(CircleShape).background(background),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), null, tint = foreground, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun Block(block: EventSheetBlock, onOpenSheet: (String) -> Unit) {
    when (block) {
        is EventSheetBlock.Questions -> Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(3.dp).fillMaxHeight().background(ColorOrange))
            Column(
                modifier = Modifier.padding(start = 14.dp, top = 4.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                block.questions.forEach {
                    Text(it, color = OrangeDark, fontFamily = QuicksandBold, fontSize = 16.sp, lineHeight = 22.sp)
                }
            }
        }
        is EventSheetBlock.Paragraph ->
            Text(block.text, color = Ink, fontFamily = NunitoSansRegular, fontSize = 13.sp, lineHeight = 19.sp)
        is EventSheetBlock.Section -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(TileBackground),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(block.icon), null, tint = ColorOrange, modifier = Modifier.size(20.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                Text(
                    block.title,
                    modifier = Modifier.semantics { heading() },
                    color = Ink,
                    fontFamily = QuicksandBold,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                )
                Text(block.text, color = Ink, fontFamily = NunitoSansRegular, fontSize = 13.sp, lineHeight = 19.sp)
            }
        }
        is EventSheetBlock.Banner -> Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(ColorOrange).padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(painterResource(R.drawable.ic_event_heart), null, tint = Color.White, modifier = Modifier.size(20.dp))
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(fontFamily = NunitoSansBold)) { append(block.bold) }
                    append(block.text)
                },
                color = Color.White,
                fontFamily = NunitoSansRegular,
                fontSize = 15.sp,
                lineHeight = 22.sp,
            )
        }
        is EventSheetBlock.Tips -> Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White)
                .border(BorderStroke(1.dp, ButtonBorder), RoundedCornerShape(16.dp)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(block.title, modifier = Modifier.semantics { heading() }, color = Ink, fontFamily = QuicksandBold, fontSize = 15.sp, lineHeight = 22.sp)
            block.items.forEach { (bold, rest) ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(painterResource(R.drawable.ic_event_check), null, tint = ColorOrange, modifier = Modifier.padding(top = 2.dp).size(16.dp))
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(fontFamily = NunitoSansBold)) { append(bold) }
                            append(rest)
                        },
                        color = Ink,
                        fontFamily = NunitoSansRegular,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                }
            }
        }
        is EventSheetBlock.Highlight -> Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(SoftBackground).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(painterResource(R.drawable.ic_event_heart), null, tint = ColorOrange, modifier = Modifier.size(18.dp))
                Text(block.title, modifier = Modifier.semantics { heading() }, color = Ink, fontFamily = QuicksandBold, fontSize = 15.sp, lineHeight = 22.sp)
            }
            Text(block.text, color = Ink, fontFamily = NunitoSansRegular, fontSize = 13.sp, lineHeight = 19.sp)
        }
        is EventSheetBlock.Faq -> FaqAccordion(block.items)
        is EventSheetBlock.FaqLinks -> Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(SoftBackground).padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(block.title, modifier = Modifier.semantics { heading() }, color = Ink, fontFamily = QuicksandBold, fontSize = 15.sp, lineHeight = 22.sp)
            block.questions.forEach { question ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpenSheet(block.sheetId) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(question, color = ColorOrange, fontFamily = NunitoSansBold, fontSize = 14.sp, lineHeight = 20.sp)
                    Icon(painterResource(R.drawable.ic_event_chevron), null, tint = ColorOrange, modifier = Modifier.size(16.dp))
                }
            }
        }
        is EventSheetBlock.Callout -> Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(SoftBackground).padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(painterResource(R.drawable.ic_event_write), null, tint = ColorOrange, modifier = Modifier.size(18.dp))
                Text(block.title, modifier = Modifier.semantics { heading() }, color = Ink, fontFamily = QuicksandBold, fontSize = 15.sp, lineHeight = 22.sp)
            }
            Text(block.text, color = Ink, fontFamily = NunitoSansRegular, fontSize = 13.sp, lineHeight = 19.sp)
        }
    }
}

/** Questions et réponses repliables : la première est ouverte, une seule l'est à la fois (maquette `V2-Fiche-FAQ-Participant`). */
@Composable
private fun FaqAccordion(items: List<Pair<String, String>>) {
    var opened by remember { mutableStateOf<Int?>(0) }
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White)
            .border(BorderStroke(1.dp, ButtonBorder), RoundedCornerShape(16.dp)).padding(horizontal = 16.dp),
    ) {
        items.forEachIndexed { index, (question, answer) ->
            val isOpen = opened == index
            if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .clickable(role = Role.Button) { opened = if (isOpen) null else index }
                        .testTag("event_sheet_faq_question_$index"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(question, modifier = Modifier.weight(1f), color = Ink, fontFamily = NunitoSansBold, fontSize = 14.sp, lineHeight = 20.sp)
                    Icon(
                        painterResource(R.drawable.ic_event_chevron),
                        null,
                        tint = if (isOpen) ColorOrange else Color(0xFF9A9A9A),
                        modifier = Modifier.size(18.dp).rotate(if (isOpen) -90f else 90f),
                    )
                }
                if (isOpen) {
                    Text(
                        answer,
                        modifier = Modifier.padding(top = 6.dp).testTag("event_sheet_faq_answer_$index"),
                        color = Ink,
                        fontFamily = NunitoSansRegular,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                }
            }
        }
    }
}
