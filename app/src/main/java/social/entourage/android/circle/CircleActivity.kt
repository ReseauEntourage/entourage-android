package social.entourage.android.circle

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import social.entourage.android.EntourageApplication
import social.entourage.android.base.BaseSecuredActivity
import social.entourage.android.tools.log.AnalyticsEvents

/**
 * "Mon cercle": shows the people within reach of the user as three glowing clouds
 * (close, events, neighborhood group). The layout is computed by the Rust module (UniFFI).
 */
class CircleActivity : BaseSecuredActivity() {
    private val viewModel: CircleViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AnalyticsEvents.logEvent(AnalyticsEvents.VIEW_CIRCLE)
        val seed = (EntourageApplication.me(this)?.id ?: 0).toLong()

        setContent {
            MaterialTheme {
                CircleScreen(
                    state = viewModel.state,
                    seed = seed,
                    onBack = { finish() },
                    onRetry = viewModel::load
                )
            }
        }
        if (savedInstanceState == null) viewModel.load()
    }

    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, CircleActivity::class.java))
        }
    }
}
