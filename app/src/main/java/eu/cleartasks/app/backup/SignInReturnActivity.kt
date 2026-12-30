package eu.cleartasks.app.backup

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import eu.cleartasks.app.ACTION_OPEN_DATA
import eu.cleartasks.app.App
import eu.cleartasks.app.MainActivity
import eu.cleartasks.app.leaveBackupMode
import kotlinx.coroutines.launch

/** Where the browser goes after the sign-in. Hands the answer over and leads back to the data page. */
class SignInReturnActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        leaveBackupMode()
        val answer = intent.data
        // Any app can start this with an address of any shape.
        if (answer != null && answer.isHierarchical) {
            val state = answer.getQueryParameter("state")
            val code = answer.getQueryParameter("code")
            val app = application as App
            app.scope.launch { app.backups.finishSignIn(state, code) }
        }
        startActivity(
            Intent(this, MainActivity::class.java)
                .setAction(ACTION_OPEN_DATA)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        )
        finish()
    }
}
