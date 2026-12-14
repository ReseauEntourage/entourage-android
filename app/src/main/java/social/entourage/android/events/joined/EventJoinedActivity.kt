package social.entourage.android.events.joined

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.CalendarContract
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.collection.ArrayMap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import social.entourage.android.EntourageApplication
import social.entourage.android.R
import social.entourage.android.api.ApiErrorInterceptor
import social.entourage.android.base.BaseActivity
import social.entourage.android.events.EventsPresenter
import social.entourage.android.events.details.EventGenderWording
import social.entourage.android.home.compose.HomeGlideImage
import social.entourage.android.ui.theme.ColorOrange
import social.entourage.android.ui.theme.NunitoSansBold
import social.entourage.android.ui.theme.NunitoSansRegular
import social.entourage.android.ui.theme.QuicksandBold
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Écran de confirmation après « Participer » (change improve-event-journey, écran `S02-Inscription` de la maquette) :
 * photo et confettis, pastille de validation, titre accordé au genre, carte de l'événement avec ajout à l'agenda,
 * puis un message de bienvenue à publier dans l'événement (ou « Plus tard »).
 *
 * Résultat : [Activity.RESULT_OK] quand le message a été publié (l'appelant ouvre alors la conversation de
 * l'événement) ; [Activity.RESULT_CANCELED] avec « Plus tard » ou la croix (rien n'est publié).
 */
class EventJoinedActivity : BaseActivity() {

    private val eventsPresenter: EventsPresenter by viewModels()
    private var isSending by mutableStateOf(false)
    private var hasError by mutableStateOf(false)
    private var silencedPostPath: String? = null

    override fun onDestroy() {
        silencedPostPath?.let { ApiErrorInterceptor.unsilence("POST", it) }
        silencedPostPath = null
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val eventId = intent.getIntExtra(EXTRA_EVENT_ID, -1)
        if (eventId == -1) {
            finish()
            return
        }
        // L'échec de l'envoi s'affiche ici, sous le message : l'écran d'erreur global ne doit pas le recouvrir (EN-9912).
        silencedPostPath = "outings/$eventId/chat_messages".also { ApiErrorInterceptor.silence("POST", it) }
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val startsAt = intent.getLongExtra(EXTRA_STARTS_AT, -1L).takeIf { it >= 0 }?.let(::Date)
        val endsAt = intent.getLongExtra(EXTRA_ENDS_AT, -1L).takeIf { it >= 0 }?.let(::Date)
        val address = intent.getStringExtra(EXTRA_ADDRESS).orEmpty()
        val gender = EntourageApplication.me(this)?.gender
        val firstName = EntourageApplication.me(this)?.firstName?.trim().orEmpty()

        eventsPresenter.hasPost.observe(this) { published ->
            isSending = false
            if (published) {
                setResult(RESULT_OK)
                finish()
            } else {
                hasError = true
            }
        }

        val initialMessage = if (firstName.isEmpty()) {
            getString(R.string.event_joined_message_template_noname)
        } else {
            getString(R.string.event_joined_message_template, firstName)
        }

        setContent {
            EventJoinedScreen(
                coverUrl = intent.getStringExtra(EXTRA_COVER_URL),
                titleRes = EventGenderWording.joinedTitleRes(gender),
                monthText = startsAt?.let { SimpleDateFormat("MMM", Locale.getDefault()).format(it).uppercase(Locale.getDefault()) }.orEmpty(),
                dayText = startsAt?.let { SimpleDateFormat("d", Locale.getDefault()).format(it) }.orEmpty(),
                nameAndTime = startsAt?.let { "$title · ${SimpleDateFormat("HH'h'mm", Locale.getDefault()).format(it)}" } ?: title,
                address = address,
                initialMessage = initialMessage,
                isSending = isSending,
                hasError = hasError,
                onClose = { finish() },
                onAddToCalendar = { addToCalendar(title, address, startsAt, endsAt) },
                onSend = { text ->
                    hasError = false
                    isSending = true
                    val chatMessage = ArrayMap<String, Any>().apply { put("content", text) }
                    val request = ArrayMap<String, Any>().apply { put("chat_message", chatMessage) }
                    eventsPresenter.addPost(eventId, request)
                },
            )
        }
    }

    private fun addToCalendar(title: String, address: String, startsAt: Date?, endsAt: Date?) {
        val start = startsAt?.time ?: return
        val intent = Intent(Intent.ACTION_INSERT)
            .setData(CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endsAt?.time ?: start)
            .putExtra(CalendarContract.Events.TITLE, title)
            .putExtra(CalendarContract.Events.EVENT_LOCATION, address)
            .putExtra(CalendarContract.Events.AVAILABILITY, CalendarContract.Events.AVAILABILITY_BUSY)
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.error_generic, Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        private const val EXTRA_EVENT_ID = "event_joined_event_id"
        private const val EXTRA_TITLE = "event_joined_title"
        private const val EXTRA_STARTS_AT = "event_joined_starts_at"
        private const val EXTRA_ENDS_AT = "event_joined_ends_at"
        private const val EXTRA_ADDRESS = "event_joined_address"
        private const val EXTRA_COVER_URL = "event_joined_cover_url"

        fun intent(
            context: Context,
            eventId: Int,
            title: String?,
            startsAt: Date?,
            endsAt: Date?,
            address: String?,
            coverUrl: String?,
        ): Intent = Intent(context, EventJoinedActivity::class.java)
            .putExtra(EXTRA_EVENT_ID, eventId)
            .putExtra(EXTRA_TITLE, title.orEmpty())
            .putExtra(EXTRA_STARTS_AT, startsAt?.time ?: -1L)
            .putExtra(EXTRA_ENDS_AT, endsAt?.time ?: -1L)
            .putExtra(EXTRA_ADDRESS, address.orEmpty())
            .putExtra(EXTRA_COVER_URL, coverUrl)
    }
}

// Valeurs de la maquette (`S02-Inscription`) : fond #FFFCFA, tuile #FEEAE3, trait #DDD, encart #FEF5EB.
private val PageBackground = Color(0xFFFFFCFA)
private val TileBackground = Color(0xFFFEEAE3)
private val ButtonBorder = Color(0xFFDDDDDD)
private val Ink = Color(0xFF222222)
private val Muted = Color(0xFF6A6A6A)
private val OrangeDark = Color(0xFFF55F24)
private val SoftBackground = Color(0xFFFEF5EB)
private val ErrorRed = Color(0xFFC42B30)
private val DisabledButton = Color(0xFF707070)

@Composable
fun EventJoinedScreen(
    coverUrl: String?,
    titleRes: Int,
    monthText: String,
    dayText: String,
    nameAndTime: String,
    address: String,
    initialMessage: String,
    isSending: Boolean,
    hasError: Boolean,
    onClose: () -> Unit,
    onAddToCalendar: () -> Unit,
    onSend: (String) -> Unit,
) {
    var message by rememberSaveable { mutableStateOf(initialMessage) }
    val canSend = message.isNotBlank() && !isSending

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PageBackground)
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding(),
    ) {
        Box(Modifier.fillMaxWidth().height(236.dp)) {
            HomeGlideImage(
                url = coverUrl,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp)),
                placeholder = R.drawable.illu_group,
            )
            Confetti()
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 16.dp, end = 20.dp)
                    .size(33.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(BorderStroke(1.dp, ButtonBorder), CircleShape)
                    .clickable(role = Role.Button, onClick = onClose)
                    .testTag("event_joined_close")
                    .semantics { contentDescription = "Fermer" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_close_black_24dp), null, tint = Ink, modifier = Modifier.size(16.dp))
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = 32.dp)
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(ColorOrange)
                    .border(BorderStroke(4.dp, PageBackground), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_event_joined_check), null, tint = Color.White, modifier = Modifier.size(32.dp))
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 44.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(titleRes),
                modifier = Modifier.semantics { heading() }.testTag("event_joined_title"),
                color = Ink,
                fontFamily = QuicksandBold,
                fontSize = 24.sp,
                lineHeight = 30.sp,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.event_joined_subtitle),
                modifier = Modifier.padding(top = 6.dp).widthIn(max = 320.dp),
                color = Muted,
                fontFamily = NunitoSansRegular,
                fontSize = 15.sp,
                lineHeight = 22.sp,
                textAlign = TextAlign.Center,
            )

            EventCard(monthText, dayText, nameAndTime, address, onAddToCalendar)

            Column(
                modifier = Modifier
                    .padding(top = 32.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SoftBackground)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column {
                    Text(
                        stringResource(R.string.event_joined_meet_title),
                        color = Ink,
                        fontFamily = QuicksandBold,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        stringResource(R.string.event_joined_meet_subtitle),
                        modifier = Modifier.padding(top = 2.dp),
                        color = Muted,
                        fontFamily = NunitoSansRegular,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_event_heart), null, tint = ColorOrange, modifier = Modifier.size(14.dp))
                    Text(
                        stringResource(R.string.event_joined_suggestion),
                        modifier = Modifier.padding(start = 6.dp),
                        color = Muted,
                        fontFamily = NunitoSansBold,
                        fontSize = 12.sp,
                    )
                }
                BasicTextField(
                    value = message,
                    onValueChange = { message = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 72.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .border(BorderStroke(1.dp, ButtonBorder), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("event_joined_message"),
                    textStyle = TextStyle(color = Ink, fontFamily = NunitoSansRegular, fontSize = 14.sp, lineHeight = 20.sp),
                )
                if (hasError) {
                    Text(
                        stringResource(R.string.event_joined_send_error),
                        modifier = Modifier.testTag("event_joined_error"),
                        color = ErrorRed,
                        fontFamily = NunitoSansRegular,
                        fontSize = 13.sp,
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (canSend || isSending) ColorOrange else DisabledButton)
                        .clickable(enabled = canSend, role = Role.Button) { onSend(message.trim()) }
                        .testTag("event_joined_send"),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isSending) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        } else {
                            Icon(painterResource(R.drawable.ic_event_messages), null, tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                        Text(
                            stringResource(R.string.event_joined_send),
                            color = Color.White,
                            fontFamily = QuicksandBold,
                            fontSize = 14.sp,
                        )
                    }
                }
                Text(
                    stringResource(R.string.event_joined_later),
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clickable(role = Role.Button, onClick = onClose)
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .testTag("event_joined_later"),
                    color = Muted,
                    fontFamily = NunitoSansBold,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    textDecoration = TextDecoration.Underline,
                )
            }
        }
    }
}

@Composable
private fun EventCard(monthText: String, dayText: String, nameAndTime: String, address: String, onAddToCalendar: () -> Unit) {
    Row(
        modifier = Modifier
            .padding(top = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White)
            .border(BorderStroke(1.dp, ButtonBorder), RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.size(width = 48.dp, height = 52.dp).clip(RoundedCornerShape(12.dp)).background(TileBackground),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(monthText, color = OrangeDark, fontFamily = NunitoSansBold, fontSize = 11.sp, lineHeight = 14.sp)
            Text(dayText, color = Ink, fontFamily = QuicksandBold, fontSize = 20.sp, lineHeight = 22.sp)
        }
        Column(Modifier.weight(1f)) {
            Text(nameAndTime, color = Ink, fontFamily = NunitoSansBold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(address, color = Muted, fontFamily = NunitoSansRegular, fontSize = 12.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(BorderStroke(1.dp, ButtonBorder), CircleShape)
                .clickable(role = Role.Button, onClick = onAddToCalendar)
                .testTag("event_joined_calendar")
                .semantics { contentDescription = "Ajouter à mon calendrier" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_event_calendar_plus), null, tint = ColorOrange, modifier = Modifier.size(20.dp))
        }
    }
}

/** Disques et bâtonnets décoratifs de la maquette, posés depuis les bords de la photo. */
@Composable
private fun Confetti() {
    Box(Modifier.fillMaxSize()) {
        Dot(Color(0xFFFFC849), 12, Modifier.offset(44.dp, 34.dp))
        Bar(Color(0xFFFF9739), 8, 20, 35f, Modifier.offset(92.dp, 70.dp))
        Box(Modifier.offset(30.dp, 120.dp).size(10.dp).rotate(20f).clip(RoundedCornerShape(2.dp)).background(Color(0xFFC0E9EA)))
        Dot(Color(0xFFC0E9EA), 12, Modifier.align(Alignment.TopEnd).offset((-40).dp, 96.dp))
        Bar(Color(0xFFFFC849), 8, 20, -30f, Modifier.align(Alignment.TopEnd).offset((-86).dp, 150.dp))
        Dot(OrangeDark, 9, Modifier.offset(120.dp, 160.dp))
    }
}

@Composable
private fun Dot(color: Color, size: Int, modifier: Modifier) {
    Box(modifier.size(size.dp).clip(CircleShape).background(color))
}

@Composable
private fun Bar(color: Color, width: Int, height: Int, angle: Float, modifier: Modifier) {
    Box(modifier.size(width.dp, height.dp).rotate(angle).clip(RoundedCornerShape(4.dp)).background(color))
}
