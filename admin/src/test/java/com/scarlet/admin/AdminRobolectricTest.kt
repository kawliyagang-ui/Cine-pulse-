package com.scarlet.admin

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.scarlet.admin.data.AdminRepository
import com.scarlet.admin.ui.auth.AdminAuthScreen
import com.scarlet.admin.ui.auth.formatCredentialErrorMessage
import com.scarlet.admin.ui.theme.ScarletAdminTheme
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AdminRobolectricTest {

    @get:Rule
    val activityRule = createAndroidComposeRule<AdminActivity>()

    @Test
    fun `admin app name and firebase initialization succeed`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Scarlet Admin", context.getString(R.string.app_name))
        val app = ScarletAdminApp.ensureFirebaseInitialized(context)
        assertTrue(app != null && FirebaseApp.getApps(context).isNotEmpty())
        assertTrue(context.getString(R.string.default_web_client_id).isNotBlank())
    }

    @Test
    fun `admin activity launches into google sign-in gate when unauthenticated`() {
        activityRule.waitForIdle()
        activityRule.onNodeWithTag("admin_google_sign_in_button").assertIsDisplayed()
        activityRule.onNodeWithTag("admin_browser_google_sign_in_button").assertIsDisplayed()
    }

    @Test
    fun `credential error formatter provides actionable messages`() {
        val noCredMsg = formatCredentialErrorMessage(NoCredentialException("no credential"), "AA:BB:CC")
        assertTrue(noCredMsg.contains("Sign in via Google Browser"))
        assertTrue(noCredMsg.contains("AA:BB:CC"))

        val providerMsg = formatCredentialErrorMessage(GetCredentialProviderConfigurationException("missing"))
        assertTrue(providerMsg.contains("Play Services", ignoreCase = true))
    }

    @Test
    fun `verifyOrBootstrapAdmin rejects blank uid gracefully`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val app = ScarletAdminApp.ensureFirebaseInitialized(context) ?: FirebaseApp.getInstance()
        val db = FirebaseFirestore.getInstance(app, context.getString(R.string.firestore_database_id))
        val repo = AdminRepository(db = db, auth = FirebaseAuth.getInstance(app))
        val result = repo.verifyOrBootstrapAdmin(uid = "", email = "test@example.com", displayName = "Test")
        assertTrue(result.isFailure)
    }

    @Test
    fun `bundled proxy worker assets are readable and complete`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val script = context.assets.open("scarlet-proxy-worker.js").bufferedReader().use { it.readText() }
        assertTrue(script.contains("https://inepulse-edge.siamvai9474737.workers.dev"))
        assertTrue(script.contains("/admin/status"))
        assertTrue(script.contains("/proxy/v1/home"))

        val addon = context.assets.open("scarlet-existing-worker-addon.js").bufferedReader().use { it.readText() }
        assertTrue(addon.contains("cinepulseHandler.fetch"))
        assertTrue(addon.contains("/admin/status"))
        assertTrue(addon.contains("/proxy/v1/home"))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AdminAuthScreenStatesTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `verification error displays retry and sign out controls when signed in`() {
        composeRule.setContent {
            ScarletAdminTheme {
                AdminAuthScreen(
                    signedInEmail = "admin@example.com",
                    isCheckingAdmin = false,
                    accessDeniedEmail = null,
                    accessDeniedUid = null,
                    verificationError = "Unable to reach Firebase Firestore.",
                    onSignedIn = {},
                    onRetryVerification = {},
                    onSignOutRequested = {}
                )
            }
        }
        composeRule.onNodeWithTag("admin_retry_verification_button").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_error_sign_out_button").assertIsDisplayed()
        composeRule.onNodeWithText("Signed in as admin@example.com").assertIsDisplayed()
    }

    @Test
    fun `access denied state displays switch account button`() {
        composeRule.setContent {
            ScarletAdminTheme {
                AdminAuthScreen(
                    signedInEmail = "user@example.com",
                    isCheckingAdmin = false,
                    accessDeniedEmail = "user@example.com",
                    accessDeniedUid = "uid_123",
                    verificationError = null,
                    onSignedIn = {},
                    onRetryVerification = {},
                    onSignOutRequested = {}
                )
            }
        }
        composeRule.onNodeWithTag("admin_access_denied_sign_out_button").assertIsDisplayed()
    }
}
