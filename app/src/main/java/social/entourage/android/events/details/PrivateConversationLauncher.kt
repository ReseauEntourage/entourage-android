package social.entourage.android.events.details

import android.content.Context
import android.content.Intent
import android.os.Bundle
import social.entourage.android.api.model.Conversation
import social.entourage.android.discussions.DetailConversationActivity
import social.entourage.android.tools.utils.Const

/**
 * Ouvre une conversation privée (1 à 1) déjà créée ou récupérée par `DiscussionsPresenter.createOrGetConversation` :
 * « Écrire » et « Contacter l'organisateur » (page d'un événement), « Écrire à l'équipe Entourage » (fiches).
 */
object PrivateConversationLauncher {

    fun open(context: Context, conversation: Conversation) {
        DetailConversationActivity.isSmallTalkMode = false
        context.startActivity(
            Intent(context, DetailConversationActivity::class.java)
                .putExtras(
                    Bundle().apply {
                        conversation.id?.let { putInt(Const.ID, it) }
                        conversation.user?.id?.let { putInt(Const.POST_AUTHOR_ID, it) }
                        putBoolean(Const.SHOULD_OPEN_KEYBOARD, false)
                        putString(Const.NAME, conversation.title)
                        putBoolean(Const.IS_CONVERSATION_1TO1, true)
                        putBoolean(Const.IS_MEMBER, true)
                        putBoolean(Const.IS_CONVERSATION, true)
                        putBoolean(Const.HAS_TO_SHOW_MESSAGE, conversation.hasToShowFirstMessage())
                    }
                )
        )
    }
}
