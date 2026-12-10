package social.entourage.android

import android.Manifest
import android.os.Build
import androidx.test.rule.GrantPermissionRule
import org.junit.rules.RuleChain
import org.junit.rules.TestRule

/**
 * [GrantPermissionRule.grant] qui ignore les permissions absentes de la version d'Android de l'appareil :
 * POST_NOTIFICATIONS n'existe qu'à partir d'Android 13 (API 33), et l'accorder avant lève
 * "SecurityException: Error granting runtime permission", qui fait échouer le test avant son début.
 */
fun grantPermissionsRule(vararg permissions: String): TestRule {
    val granted = permissions.filter {
        it != Manifest.permission.POST_NOTIFICATIONS || Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    }
    return if (granted.isEmpty()) RuleChain.emptyRuleChain() else GrantPermissionRule.grant(*granted.toTypedArray())
}
