package social.entourage.android

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assume
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runners.model.Statement
import java.util.concurrent.atomic.AtomicBoolean

class FailFastRule(
    private val forceEnabled: Boolean? = null
) : TestWatcher() {

    companion object {
        private val hasFailed = AtomicBoolean(false)
    }

    private fun isEnabled(): Boolean = forceEnabled
        ?: InstrumentationRegistry.getArguments()
            .getString("failFast", "true")
            .toBoolean()

    override fun apply(base: Statement, description: Description): Statement {
        if (!isEnabled()) return base
        val watched = super.apply(base, description)
        return object : Statement() {
            override fun evaluate() {
                Assume.assumeFalse(
                    "Test ignoré suite à un échec précédent (fail-fast)",
                    hasFailed.get()
                )
                watched.evaluate()
            }
        }
    }

    override fun failed(e: Throwable?, description: Description?) {
        hasFailed.set(true)
    }
}