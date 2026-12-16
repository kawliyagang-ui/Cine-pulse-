package com.scarlet.admin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.scarlet.admin.data.AdminRepository
import com.scarlet.admin.ui.auth.AdminAuthScreen
import com.scarlet.admin.ui.auth.adminSignOut
import com.scarlet.admin.ui.screens.AdminDashboardScreen
import com.scarlet.admin.ui.theme.ScarletAdminTheme
import com.scarlet.admin.ui.viewmodel.AdminIdentityInfo
import com.scarlet.admin.ui.viewmodel.AdminViewModel

class AdminActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val firebaseApp = ScarletAdminApp.ensureFirebaseInitialized(this) ?: FirebaseApp.getInstance()
        val dbId = getString(R.string.firestore_database_id)
        val projectId = getString(R.string.firebase_project_id)
        val firestore = FirebaseFirestore.getInstance(firebaseApp, dbId)
        val repository = AdminRepository(db = firestore)

        setContent {
            ScarletAdminTheme {
                val context = LocalContext.current
                val scope = rememberCoroutineScope()
                val credentialManager = remember(context) { CredentialManager.create(context) }

                var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
                var isCheckingAdmin by remember { mutableStateOf(false) }
                var isAuthorizedAdmin by remember { mutableStateOf(false) }
                var accessDeniedEmail by remember { mutableStateOf<String?>(null) }
                var verificationError by remember { mutableStateOf<String?>(null) }
                var verificationAttempt by remember { mutableIntStateOf(0) }

                DisposableEffect(Unit) {
                    val listener = FirebaseAuth.AuthStateListener { auth ->
                        currentUser = auth.currentUser
                        if (auth.currentUser == null) {
                            isAuthorizedAdmin = false
                            accessDeniedEmail = null
                            verificationError = null
                            isCheckingAdmin = false
                        }
                    }
                    Firebase.auth.addAuthStateListener(listener)
                    onDispose { Firebase.auth.removeAuthStateListener(listener) }
                }

                val uid = currentUser?.uid
                LaunchedEffect(uid, verificationAttempt) {
                    val user = currentUser
                    if (user == null) {
                        isAuthorizedAdmin = false
                        accessDeniedEmail = null
                        verificationError = null
                        return@LaunchedEffect
                    }
                    isCheckingAdmin = true
                    verificationError = null
                    accessDeniedEmail = null
                    val result = repository.verifyOrBootstrapAdmin(
                        uid = user.uid,
                        email = user.email,
                        displayName = user.displayName
                    )
                    isCheckingAdmin = false
                    result.fold(
                        onSuccess = { allowed ->
                            isAuthorizedAdmin = allowed
                            if (!allowed) {
                                accessDeniedEmail = user.email ?: user.uid
                            }
                        },
                        onFailure = { err ->
                            isAuthorizedAdmin = false
                            verificationError = err.localizedMessage ?: "Unable to verify administrator role."
                        }
                    )
                }

                if (uid != null && isAuthorizedAdmin) {
                    key(uid) {
                        val identity = remember(uid) {
                            AdminIdentityInfo(
                                uid = uid,
                                email = currentUser?.email.orEmpty(),
                                displayName = currentUser?.displayName.orEmpty(),
                                projectId = projectId,
                                firestoreDatabaseId = dbId
                            )
                        }
                        val adminViewModel: AdminViewModel = viewModel(
                            key = "admin_vm_$uid",
                            factory = AdminViewModel.Factory(repository, identity)
                        )
                        AdminDashboardScreen(
                            viewModel = adminViewModel,
                            onSignOut = {
                                adminSignOut(credentialManager = credentialManager, scope = scope)
                            }
                        )
                    }
                } else {
                    AdminAuthScreen(
                        signedInEmail = currentUser?.email ?: currentUser?.uid,
                        isCheckingAdmin = isCheckingAdmin,
                        accessDeniedEmail = accessDeniedEmail,
                        accessDeniedUid = uid,
                        verificationError = verificationError,
                        onSignedIn = {
                            currentUser = Firebase.auth.currentUser
                            verificationAttempt++
                        },
                        onRetryVerification = {
                            verificationAttempt++
                        },
                        onSignOutRequested = {
                            adminSignOut(credentialManager = credentialManager, scope = scope) {
                                currentUser = null
                                isAuthorizedAdmin = false
                                accessDeniedEmail = null
                                verificationError = null
                            }
                        }
                    )
                }
            }
        }
    }
}
