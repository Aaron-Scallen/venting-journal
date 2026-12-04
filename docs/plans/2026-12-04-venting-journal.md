# Private Venting Journal Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A single-user Android app where Aaron types or speaks private journal entries that stay encrypted on his phone, with an optional "kind words" AI reply per entry, an always-reachable help screen, and encrypted backup/restore.

**Architecture:** One-module Kotlin app with Jetpack Compose UI. Entries live in a Room database encrypted with SQLCipher; the database passphrase is wrapped by an Android Keystore key that requires fingerprint or device PIN. The only network call is one HTTPS request to the Claude Messages API, made only when Aaron confirms "kind words" for one entry.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), Navigation Compose, Room + SQLCipher for Android (`net.zetetic:sqlcipher-android`), AndroidX Biometric, Android `SpeechRecognizer` (on-device), OkHttp + kotlinx.serialization, JUnit4 + Robolectric + OkHttp MockWebServer for tests.

**Spec:** [Private Venting Journal: Design](https://claude.ai/artifact/FoQnfN97FWyYBertAi3hgh) (approved by Aaron 2026-12-04)

## Global Constraints

- Package / applicationId: `com.ventjournal.app`. App name shown on phone: "Journal".
- `minSdk = 33` (Android 13, Samsung Galaxy S20's last major update). `targetSdk` and `compileSdk` = latest stable at build time.
- Permissions: `INTERNET`, `RECORD_AUDIO`, `USE_BIOMETRIC` only. No other permissions.
- No analytics, crash reporting, ads, accounts, Firebase, or Google Play Services dependencies.
- No network call anywhere except `KindWordsClient`, and only after the confirm dialog.
- Voice audio is never written to disk; only the recognized text is kept.
- `FLAG_SECURE` on the activity (blocks screenshots and recent-apps preview).
- App locks whenever it leaves the foreground.
- Keystore key: `setInvalidatedByBiometricEnrollment(false)` and allow `BIOMETRIC_STRONG or DEVICE_CREDENTIAL`, so adding a fingerprint never locks Aaron out of his own entries.
- Reply model: a Claude Haiku model (current id `claude-haiku-5-5`); load the `claude-api` skill before writing `KindWordsClient` to confirm the id, headers and request shape. Model id is one constant.
- Help screen copy (exact):
  - "988 Suicide & Crisis Lifeline: call or text 988 (free, 24/7)"
  - "Crisis Text Line: text HOME to 741741"
  - "SAMHSA National Helpline: 1-800-662-4357 (free, confidential)"
  - "If you are in immediate danger, call 911."
- Kind-words button label: "I could use some kind words". Confirm text: "This one entry will be sent to Claude, an AI service, to write you a reply. Nothing else leaves your phone." Buttons: "Send" / "Cancel".
- Help entry point label: "Need more help?" — visible on every screen except the lock screen's biometric prompt itself (the lock screen shows it too).

## Review Focus

1. **Kind words with no internet, a bad API key, or no credit left** → friendly message ("Couldn't get a reply right now. Your entry is safe."), entry unchanged, "Need more help?" still shown. Test in Task 7.
2. **App leaves the screen mid-typing** (phone call, home button) → the draft survives the lock and reappears after unlock. Test in Task 3.
3. **Wrong backup password or a damaged backup file** → clear error, nothing imported, existing entries untouched. Test in Task 8.
4. **Restoring the same backup twice** → no duplicate entries. Test in Task 8.
5. **On-device speech unavailable or microphone permission denied** → mic button shows a short message; typing still works. Test in Task 5.

---

## File Structure

```
app/src/main/java/com/ventjournal/app/
  MainActivity.kt              FLAG_SECURE, nav host, lock gate
  JournalApp.kt                Application: owns AppContainer
  AppContainer.kt              manual DI: KeyManager, db, repository, clients
  security/KeyManager.kt       Keystore key + wrapped DB passphrase
  security/LockState.kt        locked/unlocked state, lock on ON_STOP
  data/Entry.kt                Room entity
  data/EntryDao.kt
  data/JournalDatabase.kt      SQLCipher-backed Room db
  data/EntryRepository.kt
  data/DraftStore.kt           encrypted single draft (in db table `draft`)
  speech/SpeechInput.kt        on-device SpeechRecognizer wrapper
  reply/ReplyPrompt.kt         system prompt constant
  reply/KindWordsClient.kt     one Messages API call
  settings/ApiKeyStore.kt      API key encrypted with a non-auth Keystore key
  backup/BackupCodec.kt        password-based encrypt/decrypt of entries
  backup/BackupManager.kt      SAF export/import + dedupe
  help/HelpResources.kt        exact help copy
  ui/LockScreen.kt  ui/EntryListScreen.kt  ui/EditorScreen.kt
  ui/EntryDetailScreen.kt  ui/HelpScreen.kt  ui/SettingsScreen.kt
  ui/HelpButton.kt             shared "Need more help?" action
app/src/test/java/com/ventjournal/app/...   JVM + Robolectric tests
docs/INSTALL.md                plain-language install guide for Aaron
```

---

### Task 1: Project skeleton that builds an APK

**Files:** Create Gradle files (`settings.gradle.kts`, `build.gradle.kts`, `app/build.gradle.kts`, `gradle/libs.versions.toml`), `AndroidManifest.xml`, `MainActivity.kt`, `JournalApp.kt`. Test: `app/src/test/.../ManifestTest.kt`.

**Interfaces:** Produces `JournalApp.container: AppContainer` (empty for now).

- [ ] **Step 1:** Install JDK 17 and Android command-line tools + platform + build-tools in the build environment; confirm `./gradlew --version` runs.
- [ ] **Step 2: Failing test** `ManifestTest.permissions_are_exactly_the_allowed_set` (Robolectric): reads the merged manifest's requested permissions and asserts set equals `{INTERNET, RECORD_AUDIO, USE_BIOMETRIC}`. Also `mainActivity_sets_flag_secure`: launch activity, assert `window.attributes.flags and FLAG_SECURE != 0`.
- [ ] **Step 3:** Run `./gradlew testDebugUnitTest` → FAIL.
- [ ] **Step 4:** Create project with values from Global Constraints; `MainActivity` sets `FLAG_SECURE` before `setContent`.
- [ ] **Step 5:** `./gradlew testDebugUnitTest assembleDebug` → PASS, `app-debug.apk` exists.
- [ ] **Step 6:** `git init`, commit "chore: project skeleton".

### Task 2: Encrypted storage

**Files:** Create `security/KeyManager.kt`, `data/Entry.kt`, `data/EntryDao.kt`, `data/JournalDatabase.kt`, `data/EntryRepository.kt`, `data/DraftStore.kt`. Tests: `data/EntryRepositoryTest.kt`, `security/KeyManagerTest.kt`.

**Interfaces (produces):**
- `@Entity data class Entry(@PrimaryKey(autoGenerate=true) val id: Long = 0, val createdAt: Long, val text: String, val reply: String? = null, val repliedAt: Long? = null)`
- `class EntryRepository(dao: EntryDao) { fun entries(): Flow<List<Entry>> /* newest first */; suspend fun add(text: String, now: Long): Long; suspend fun update(entry: Entry); suspend fun delete(id: Long); suspend fun get(id: Long): Entry?; suspend fun setReply(id: Long, reply: String, now: Long) }`
- `class DraftStore(db: JournalDatabase) { suspend fun save(text: String); suspend fun load(): String?; suspend fun clear() }` (table `draft`, single row id=1)
- `class KeyManager(context) { fun cipherForUnwrap(): Cipher; fun unwrapPassphrase(authenticated: Cipher): ByteArray; fun createIfMissing() }` — on first run generates 32 random bytes, wraps with AES-256-GCM Keystore key `journal_db_key` (auth required, per Global Constraints), stores wrapped bytes + IV in `noBackupFilesDir/db_key.bin`.
- `fun JournalDatabase.Companion.open(context, passphrase: ByteArray): JournalDatabase` using SQLCipher `SupportOpenHelperFactory`.

- [ ] **Step 1: Failing tests** (Robolectric, in-memory Room without SQLCipher via a `JournalDatabase.inMemory(context)` test helper):
  - `entries_are_newest_first`: add at t=1 and t=2 → list ids `[second, first]`.
  - `setReply_stores_reply_and_time`.
  - `delete_removes_entry`.
  - `draft_round_trips_and_clears`.
- [ ] **Step 2:** Run → FAIL.
- [ ] **Step 3:** Implement entity, DAO, db, repository, draft store.
- [ ] **Step 4:** Run → PASS.
- [ ] **Step 5:** Implement `KeyManager`. Its Keystore behavior can't run in Robolectric; add an instrumented test `KeyManagerDeviceTest.wrap_then_unwrap_returns_same_bytes` under `androidTest` (run on device/emulator in Task 9).
- [ ] **Step 6:** Commit "feat: encrypted entry storage".

### Task 3: Unlock, auto-lock, draft survival

**Files:** Create `security/LockState.kt`, `ui/LockScreen.kt`, `AppContainer.kt` (wire db open after unlock). Modify `MainActivity.kt`. Test: `security/LockStateTest.kt`.

**Interfaces:**
- Consumes: `KeyManager`, `JournalDatabase.open`, `DraftStore`.
- Produces: `class LockState { val isLocked: StateFlow<Boolean>; fun unlock(db: JournalDatabase); fun lock() }`; `AppContainer.repository(): EntryRepository` (throws if locked), `AppContainer.drafts(): DraftStore`.

- [ ] **Step 1: Failing tests:**
  - `lock_on_stop`: drive `ProcessLifecycleOwner`-style observer to ON_STOP → `isLocked == true` and db closed.
  - `pending_draft_saved_before_lock`: register a draft provider returning "half a thought", trigger ON_STOP, then reopen → `DraftStore.load() == "half a thought"`.
- [ ] **Step 2:** Run → FAIL.
- [ ] **Step 3:** Implement: `LockState` observes process lifecycle; before closing the db it calls the registered `draftProvider: () -> String?` and saves non-blank text. `LockScreen` shows app name, "Unlock" button (opens `BiometricPrompt` with `BIOMETRIC_STRONG or DEVICE_CREDENTIAL` and `CryptoObject(keyManager.cipherForUnwrap())`), and the "Need more help?" button.
- [ ] **Step 4:** Run → PASS.
- [ ] **Step 5:** Commit "feat: fingerprint unlock and auto-lock".

### Task 4: Entries UI

**Files:** Create `ui/EntryListScreen.kt`, `ui/EditorScreen.kt`, `ui/EntryDetailScreen.kt`, `ui/HelpButton.kt` (placeholder nav to `help` route). Modify `MainActivity.kt` (nav routes `list`, `editor?id={id}`, `entry/{id}`, `help`, `settings`). Test: `ui/EntriesFlowTest.kt` (Compose + Robolectric, fake repository).

- [ ] **Step 1: Failing tests:**
  - `save_new_entry_appears_at_top_of_list`.
  - `editor_restores_saved_draft`: draft store holds "hi" → editor opens with "hi"; saving clears the draft.
  - `delete_asks_confirmation_then_removes`.
  - `every_screen_shows_need_more_help` for list, editor, detail.
- [ ] **Step 2:** Run → FAIL.
- [ ] **Step 3:** Implement. List shows date/time (device locale) and first line; big "New entry" button. Editor: one multiline text field, mic button (wired in Task 5), Save. Detail: full text, Edit, Delete, and space for the kind-words section (Task 7). Editor registers itself as the `draftProvider`.
- [ ] **Step 4:** Run → PASS.
- [ ] **Step 5:** Commit "feat: write, list, edit, delete entries".

### Task 5: Voice input

**Files:** Create `speech/SpeechInput.kt`. Modify `ui/EditorScreen.kt`. Test: `speech/SpeechInputTest.kt`.

**Interfaces:** `class SpeechInput(context) { fun isAvailable(): Boolean /* SpeechRecognizer.isOnDeviceRecognitionAvailable */; fun start(onText: (String) -> Unit, onError: (SpeechError) -> Unit); fun stop() }`, `enum class SpeechError { Unavailable, PermissionDenied, NoMatch, Other }`. Uses `SpeechRecognizer.createOnDeviceSpeechRecognizer` only; never the default (cloud) recognizer.

- [ ] **Step 1: Failing tests:**
  - `unavailable_shows_message_and_keeps_typing`: fake `SpeechInput.isAvailable() = false` → tapping mic shows "Voice typing isn't available on this phone. You can still type." and text field remains enabled.
  - `permission_denied_shows_message`: → "Microphone permission is off. You can turn it on in Settings, or keep typing."
  - `recognized_text_appends_to_field`: existing "Today" + recognized "was hard" → "Today was hard".
- [ ] **Step 2:** Run → FAIL.
- [ ] **Step 3:** Implement; request `RECORD_AUDIO` at first mic tap.
- [ ] **Step 4:** Run → PASS.
- [ ] **Step 5:** Commit "feat: on-device voice typing".

### Task 6: Help screen and settings shell

**Files:** Create `help/HelpResources.kt`, `ui/HelpScreen.kt`, `ui/SettingsScreen.kt`, `settings/ApiKeyStore.kt`. Test: `ui/HelpScreenTest.kt`, `settings/ApiKeyStoreTest.kt`.

**Interfaces:** `object HelpResources { val lines: List<HelpLine> }`, `data class HelpLine(val text: String, val dialUri: String?, val smsUri: String?)`; `class ApiKeyStore(context) { fun get(): String?; fun set(key: String); fun clear() }` (encrypted with non-auth Keystore key `api_key_key`; tests use an injectable `Crypter` fake).

- [ ] **Step 1: Failing tests:**
  - `help_shows_exact_copy`: each Global Constraints help line present verbatim.
  - `help_buttons_use_tel_and_sms`: 988 call → `tel:988`, 988 text → `sms:988`, Crisis Text Line → `sms:741741?body=HOME`, SAMHSA → `tel:18006624357`, 911 → `tel:911`.
  - `help_needs_no_network` : screen renders with no repository/network dependencies injected.
  - `api_key_round_trip_and_clear`.
- [ ] **Step 2:** Run → FAIL.
- [ ] **Step 3:** Implement. Settings has: API key field (masked, Save/Clear) and placeholders for Export/Restore (Task 8).
- [ ] **Step 4:** Run → PASS.
- [ ] **Step 5:** Commit "feat: help screen and settings".

### Task 7: Kind words

**Files:** Create `reply/ReplyPrompt.kt`, `reply/KindWordsClient.kt`. Modify `ui/EntryDetailScreen.kt`. Tests: `reply/KindWordsClientTest.kt` (MockWebServer), `ui/KindWordsFlowTest.kt`.

**Interfaces:** `class KindWordsClient(http: OkHttpClient, baseUrl: HttpUrl, apiKey: () -> String?) { suspend fun reply(entryText: String): Result<String> }`; failures map to `KindWordsError { NoKey, Network, Rejected /* 401/403 */, OutOfCredit /* 400 credit / 402 / billing */, Other }`.

`ReplyPrompt.SYSTEM` (exact intent; wording may be polished): "You are a warm, caring friend reading someone's private journal entry because they asked for kind words. Reply in 3 to 6 sentences. Reflect back what they seem to feel, validate it, and offer comfort and gentle encouragement. Do not diagnose, lecture, give a list of tips, or claim to be a therapist. If the entry suggests they might hurt themselves or are in danger, gently and clearly encourage them to reach out now to the 988 Suicide & Crisis Lifeline by calling or texting 988, and say they deserve support."

- [ ] **Step 1: Failing tests (client):**
  - `sends_one_message_with_system_prompt_and_entry`: request has headers `x-api-key`, `anthropic-version`, body `model` = constant, `system` = `ReplyPrompt.SYSTEM`, single user message = entry text, `max_tokens` = 400.
  - `returns_text_of_first_content_block`.
  - `no_key_returns_NoKey_without_network_call` (server request count 0).
  - `401_maps_to_Rejected`, `socket_timeout_maps_to_Network`.
- [ ] **Step 2:** Run → FAIL.
- [ ] **Step 3:** Implement client (timeouts 30 s).
- [ ] **Step 4:** Run → PASS.
- [ ] **Step 5: Failing tests (UI):**
  - `button_opens_confirm_and_cancel_sends_nothing`.
  - `send_saves_reply_under_entry_and_shows_help_link`.
  - `failure_shows_safe_message_and_entry_unchanged` (Review Focus 1): text "Couldn't get a reply right now. Your entry is safe." plus a hint for NoKey: "Add your key in Settings first."
- [ ] **Step 6:** Run → FAIL; implement; run → PASS.
- [ ] **Step 7:** Commit "feat: kind words reply".

### Task 8: Encrypted backup and restore

**Files:** Create `backup/BackupCodec.kt`, `backup/BackupManager.kt`. Modify `ui/SettingsScreen.kt`. Tests: `backup/BackupCodecTest.kt`, `backup/BackupManagerTest.kt`.

**Interfaces:** `object BackupCodec { fun encrypt(entries: List<Entry>, password: CharArray): ByteArray; fun decrypt(bytes: ByteArray, password: CharArray): Result<List<Entry>> }`; `class BackupManager(repo: EntryRepository) { suspend fun export(out: OutputStream, password: CharArray); suspend fun restore(input: InputStream, password: CharArray): Result<Int /* entries added */> }`.

File format: ASCII magic `VJB1` | 16-byte salt | 12-byte IV | AES-256-GCM ciphertext of JSON `{"version":1,"entries":[{createdAt,text,reply,repliedAt}]}`. Key = PBKDF2WithHmacSHA256, 600,000 iterations, 256-bit. Password minimum 8 characters, entered twice on export. Files chosen with SAF `CreateDocument("application/octet-stream")`, default name `journal-backup-YYYY-MM-DD.vjb`, and `OpenDocument`.

- [ ] **Step 1: Failing tests:**
  - `round_trip_preserves_entries`.
  - `wrong_password_fails_and_imports_nothing` (Review Focus 3).
  - `truncated_or_bad_magic_fails_cleanly` (Review Focus 3).
  - `restore_twice_adds_no_duplicates`: dedupe on `(createdAt, text)` (Review Focus 4); second restore returns 0.
  - `restore_is_all_or_nothing`: inserts in one transaction.
- [ ] **Step 2:** Run → FAIL; implement; run → PASS.
- [ ] **Step 3:** Settings UI: "Export encrypted backup", "Restore from backup", with the line "Keep your backup password somewhere safe. Without it, the backup can't be opened."
- [ ] **Step 4:** Commit "feat: encrypted backup and restore".

### Task 9: Release build and install guide

**Files:** Create `docs/INSTALL.md`; modify `app/build.gradle.kts` (release signing from a keystore file kept outside the repo).

- [ ] **Step 1:** Generate a release keystore (kept in the project's private files, never committed); configure signing; `./gradlew testDebugUnitTest assembleRelease` → PASS.
- [ ] **Step 2:** Run `androidTest` (`KeyManagerDeviceTest`) on an API 33 emulator → PASS.
- [ ] **Step 3:** Write `docs/INSTALL.md` for a non-developer: download the APK to the phone, allow "Install unknown apps" for the browser/Files app once, install, open, set up fingerprint unlock, create an Anthropic API account and add a small amount of credit, paste key in Settings, make a first backup. Note: future updates must be signed with the same keystore.
- [ ] **Step 4:** Copy signed APK to `/mnt/project-files/venting-journal/release/` and commit "chore: release build and install guide".
