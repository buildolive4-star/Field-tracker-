package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.GoogleAuthHelper
import com.example.data.local.OfflineLocationDatabase
import com.example.data.model.WorkspaceMode
import com.example.data.repository.FieldPulseReadRepository
import com.example.data.repository.FieldPulseWriteRepository
import com.example.ui.admin.AdminDashboardShell
import com.example.ui.auth.AuthScreen
import com.example.ui.employee.EmployeeAppScaffold
import com.example.ui.theme.FieldPulseTheme
import com.example.viewmodel.FieldPulseViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FieldPulseTheme {
                FieldPulseAppRoot()
            }
        }
    }
}

@Composable
private fun FieldPulseAppRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var revocationNotice by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            revocationNotice = revocationNotice,
            onClearRevocationNotice = { revocationNotice = null },
            onAuthSuccess = {
                revocationNotice = null
                currentUser = Firebase.auth.currentUser
            }
        )
    } else {
        val uid = user.uid
        key(uid) {
            AuthenticatedWorkspace(
                currentUserId = uid,
                onForceRevokedSignOut = { notice ->
                    revocationNotice = notice
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedWorkspace(
    currentUserId: String,
    onForceRevokedSignOut: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: FieldPulseViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val offlineDb = OfflineLocationDatabase.getInstance(app)
                FieldPulseViewModel(
                    currentUserId = currentUserId,
                    readRepo = FieldPulseReadRepository(db),
                    writeRepo = FieldPulseWriteRepository(db),
                    pendingLocationDao = offlineDb.pendingLocationDao(),
                    appContext = app.applicationContext
                )
            }
        }
    )

    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val handleSignOut: () -> Unit = {
        GoogleAuthHelper.signOut(
            credentialManager = credentialManager,
            scope = scope,
            appContext = context.applicationContext,
            onBeforeSignOut = { viewModel.stopTrackingBeforeSignOut() }
        )
    }

    // INSTANT REVOCATION ENFORCEMENT: Immediately sign out revoked Co-Admin!
    androidx.compose.runtime.LaunchedEffect(state.forcedRevocationMessage) {
        val msg = state.forcedRevocationMessage
        if (!msg.isNullOrBlank()) {
            onForceRevokedSignOut(msg)
            GoogleAuthHelper.signOut(
                credentialManager = credentialManager,
                scope = scope,
                appContext = context.applicationContext,
                onBeforeSignOut = { viewModel.stopTrackingBeforeSignOut() }
            )
        }
    }

    if (state.isLoading && state.userAccount == null) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp)
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Connecting FieldPulse Workspace...",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }
    } else {
        when (state.activeMode) {
            WorkspaceMode.ADMIN -> AdminDashboardShell(
                state = state,
                viewModel = viewModel,
                onSignOut = handleSignOut
            )
            WorkspaceMode.EMPLOYEE -> EmployeeAppScaffold(
                state = state,
                viewModel = viewModel,
                onSignOut = handleSignOut
            )
        }
    }
}
