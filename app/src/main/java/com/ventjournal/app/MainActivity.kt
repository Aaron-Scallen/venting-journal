package com.ventjournal.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ventjournal.app.data.Entry
import com.ventjournal.app.ui.EditorScreen
import com.ventjournal.app.ui.EditorSession
import com.ventjournal.app.ui.EntryDetailScreen
import com.ventjournal.app.ui.EntryListScreen
import com.ventjournal.app.ui.HelpScreen
import com.ventjournal.app.ui.LockScreen
import com.ventjournal.app.ui.SettingsScreen
import com.ventjournal.core.backup.BackupError
import com.ventjournal.core.backup.BackupException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.launch

private const val KEY_LOST =
    "Your journal's lock can't be opened, maybe because the phone's screen lock changed. " +
        "You can start a new journal and then restore your backup in Settings."

class MainActivity : FragmentActivity() {
    private val container get() = (application as JournalApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Blocks screenshots, screen recording and the recent-apps preview.
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            MaterialTheme {
                Surface(androidx.compose.ui.Modifier.fillMaxSize().safeDrawingPadding()) { JournalRoot() }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        container.lockState.returnedToApp()
    }

    private fun openExternal(uri: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri))) }
    }

    private fun authenticate(onDone: (String?) -> Unit) {
        val cipher = try {
            container.keyManager.cipherForUnwrap()
        } catch (e: Exception) {
            onDone(KEY_LOST)
            return
        }
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                val authed = result.cryptoObject?.cipher
                if (authed == null) { onDone("Unlock didn't finish. Please try again."); return }
                runCatching { container.unlockWith(container.keyManager.unwrapPassphrase(authed)) }
                    .onSuccess { onDone(null) }
                    .onFailure { onDone(KEY_LOST) }
            }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                val cancelled = errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                    errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON || errorCode == BiometricPrompt.ERROR_CANCELED
                onDone(if (cancelled) null else errString.toString())
            }
        })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock your journal")
            .setAllowedAuthenticators(BIOMETRIC_STRONG or DEVICE_CREDENTIAL)
            .build()
        prompt.authenticate(info, BiometricPrompt.CryptoObject(cipher))
    }

    @Composable
    private fun JournalRoot() {
        val locked by container.lockState.isLocked.collectAsStateWithLifecycle()
        var lockMessage by remember { mutableStateOf<String?>(null) }
        var helpWhileLocked by remember { mutableStateOf(false) }

        if (locked) {
            if (helpWhileLocked) HelpScreen(onBack = { helpWhileLocked = false }, onOpen = ::openExternal)
            else LockScreen(
                onUnlock = { lockMessage = null; authenticate { lockMessage = it } },
                onHelp = { helpWhileLocked = true },
                message = lockMessage,
                onStartFresh = if (lockMessage == KEY_LOST) {
                    { container.keyManager.startFresh(); lockMessage = "Starting fresh. Tap Unlock to set up your new journal." }
                } else null,
            )
        } else {
            UnlockedNav()
        }
    }

    @Composable
    private fun UnlockedNav() {
        val nav = rememberNavController()
        // If the journal locks while something is still saving, drop that work instead of crashing.
        val scope = rememberCoroutineScope { CoroutineExceptionHandler { _, _ -> } }
        val editor = remember { EditorSession() }
        DisposableEffect(Unit) {
            container.lockState.draftProvider = { editor.draftText() }
            onDispose { container.lockState.draftProvider = null }
        }
        val repo = remember { container.repository() }
        val drafts = remember { container.drafts() }
        val goHelp = { nav.navigate("help") }

        var pendingMic by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
        val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            pendingMic?.invoke(granted); pendingMic = null
        }
        val ensureMic: ((Boolean) -> Unit) -> Unit = { cb ->
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) cb(true)
            else { pendingMic = cb; container.lockState.allowOneTripAway(); micLauncher.launch(Manifest.permission.RECORD_AUDIO) }
        }

        var settingsStatus by remember { mutableStateOf<String?>(null) }
        var pendingPassword by remember { mutableStateOf<CharArray?>(null) }
        val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
            val pw = pendingPassword; pendingPassword = null
            if (uri == null || pw == null) return@rememberLauncherForActivityResult
            scope.launch {
                settingsStatus = runCatching {
                    container.backups().export(contentResolver.openOutputStream(uri)!!, pw)
                }.fold({ "Backup saved." }, { "Couldn't save the backup. Please try again." })
                pw.fill(' ')
            }
        }
        val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val pw = pendingPassword; pendingPassword = null
            if (uri == null || pw == null) return@rememberLauncherForActivityResult
            scope.launch {
                val result = runCatching { container.backups().restore(contentResolver.openInputStream(uri)!!, pw) }
                    .getOrElse { Result.failure(it) }
                settingsStatus = result.fold(
                    { n -> if (n == 0) "Nothing new in that backup. Your entries are unchanged." else "Restored $n entries." },
                    { e ->
                        when ((e as? BackupException)?.error) {
                            BackupError.NotABackup -> "That file isn't a journal backup. Nothing was changed."
                            else -> "Wrong password, or the backup file is damaged. Nothing was changed."
                        }
                    },
                )
                pw.fill(' ')
            }
        }

        LaunchedEffect(Unit) {
            val d = drafts.load()
            if (!d.isNullOrBlank()) { editor.open(d); nav.navigate("editor?id=-1") }
        }
        val entriesFlow = remember { repo.entries() }

        NavHost(nav, startDestination = "list") {
            composable("list") {
                val entries by entriesFlow.collectAsState(initial = emptyList())
                EntryListScreen(
                    entries = entries,
                    onNew = { editor.open(""); nav.navigate("editor?id=-1") },
                    onOpen = { id -> nav.navigate("entry/$id") },
                    onSettings = { settingsStatus = null; nav.navigate("settings") },
                    onHelp = goHelp,
                )
            }
            composable(
                "editor?id={id}",
                arguments = listOf(navArgument("id") { type = NavType.LongType; defaultValue = -1L }),
            ) { back ->
                val id = back.arguments?.getLong("id") ?: -1L
                var existing by remember { mutableStateOf<Entry?>(null) }
                var loaded by remember { mutableStateOf(id == -1L) }
                LaunchedEffect(id) { if (id != -1L) { existing = repo.get(id); loaded = true } }
                if (loaded) {
                    EditorScreen(
                        session = editor,
                        speech = container.speech,
                        ensureMicPermission = ensureMic,
                        onSave = { text ->
                            scope.launch {
                                val e = existing
                                if (e == null) repo.add(text, System.currentTimeMillis()) else repo.update(e.copy(text = text))
                                drafts.clear(); editor.close()
                                nav.popBackStack()
                            }
                        },
                        onCancel = { scope.launch { drafts.clear(); editor.close(); nav.popBackStack() } },
                        onHelp = goHelp,
                    )
                }
            }
            composable("entry/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { back ->
                val id = back.arguments!!.getLong("id")
                val entries by entriesFlow.collectAsState(initial = null)
                val entry = entries?.firstOrNull { it.id == id }
                if (entry != null) {
                    EntryDetailScreen(
                        entry = entry,
                        askKindWords = {
                            container.kindWords.reply(entry.text).onSuccess {
                                // The journal may have locked while waiting; then the reply is shown but not saved.
                                runCatching { repo.setReply(entry.id, it, System.currentTimeMillis()) }
                            }
                        },
                        onEdit = { editor.open(entry.text); nav.navigate("editor?id=$id") },
                        onDelete = { scope.launch { repo.delete(id); nav.popBackStack() } },
                        onBack = { nav.popBackStack() },
                        onHelp = goHelp,
                    )
                }
            }
            composable("settings") {
                var hasKey by remember { mutableStateOf(container.apiKeys.get() != null) }
                SettingsScreen(
                    hasKey = hasKey,
                    onSaveKey = { container.apiKeys.set(it); hasKey = true; settingsStatus = "Key saved." },
                    onClearKey = { container.apiKeys.clear(); hasKey = false; settingsStatus = "Key removed." },
                    onExport = { pw ->
                        pendingPassword = pw
                        container.lockState.allowOneTripAway()
                        exportLauncher.launch("journal-backup-${java.time.LocalDate.now()}.vjb")
                    },
                    onRestore = { pw ->
                        pendingPassword = pw
                        container.lockState.allowOneTripAway()
                        restoreLauncher.launch(arrayOf("*/*"))
                    },
                    status = settingsStatus,
                    onBack = { nav.popBackStack() },
                    onHelp = goHelp,
                )
            }
            composable("help") { HelpScreen(onBack = { nav.popBackStack() }, onOpen = ::openExternal) }
        }
    }
}
