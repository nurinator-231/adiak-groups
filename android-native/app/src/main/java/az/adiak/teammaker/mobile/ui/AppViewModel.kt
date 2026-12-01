package az.adiak.teammaker.mobile.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import az.adiak.teammaker.mobile.data.AdiakRepository
import az.adiak.teammaker.mobile.data.ApiException
import az.adiak.teammaker.mobile.data.AppContainer
import az.adiak.teammaker.mobile.data.Classroom
import az.adiak.teammaker.mobile.data.MyAccess
import az.adiak.teammaker.mobile.data.Note
import az.adiak.teammaker.mobile.data.Snapshot
import az.adiak.teammaker.mobile.data.SupabaseApi
import az.adiak.teammaker.mobile.i18n.I18n
import az.adiak.teammaker.mobile.i18n.Lang
import az.adiak.teammaker.mobile.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive

sealed interface Screen {
    data object Loading : Screen

    data class Login(
        val lastId: String = "",
        val busy: Boolean = false,
        val error: String? = null,
    ) : Screen

    data class SetPassword(
        val busy: Boolean = false,
        val error: String? = null,
    ) : Screen

    data class PickClass(
        val options: List<Classroom>,
        val staff: Boolean,
        val busy: Boolean = false,
        val error: String? = null,
    ) : Screen

    data class Main(
        val snapshot: Snapshot,
        val activeClass: String?,
        val classes: List<Classroom> = emptyList(),
        val refreshing: Boolean = false,
        val offline: Boolean = false,
        val savedAt: Long? = null,
        val notes: List<Note> = emptyList(),
        val notesBusy: Boolean = false,
        val notesLoaded: Boolean = false,
    ) : Screen

    data class Fatal(val message: String) : Screen
}

data class UiState(
    val screen: Screen = Screen.Loading,
    val theme: ThemeMode = ThemeMode.Auto,
    val lang: Lang = Lang.Az,
    val toast: String? = null,
)

class AppViewModel(private val container: AppContainer) : ViewModel() {

    private val repo: AdiakRepository = container.repo
    private val api: SupabaseApi = container.api
    private val store = container.store
    private val json = api.json

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var activeClass: String? = null
    private var classes: List<Classroom> = emptyList()
    private var staffMode = false

    init {
        viewModelScope.launch {
            store.themeFlow.collect { _state.value = _state.value.copy(theme = it) }
        }
        viewModelScope.launch {
            store.langFlow.collect { code ->
                I18n.lang = if (code == "en") Lang.En else Lang.Az
                _state.value = _state.value.copy(lang = I18n.lang)
            }
        }
        boot()
    }

    // ---------- bootstrap ----------

    private fun boot() {
        viewModelScope.launch {
            val session = store.load()
            if (session == null) {
                showLogin(lastId = store.lastId())
                return@launch
            }
            _state.value = _state.value.copy(screen = Screen.Loading)
            try {
                if (!store.hasClaimed()) {
                    runCatching { repo.claimSession(repo.deviceSessionId()) }
                }
                enterApp(session.userId)
            } catch (e: ApiException) {
                if (e.isAuth) {
                    store.clearSession()
                    showLogin(lastId = store.lastId(), error = I18n.t("Connection problem. Please try again."))
                } else {
                    val cached = session.userId?.let { repo.cachedSnapshot(it) }
                    if (cached != null) {
                        staffMode = isStaff(cached)
                        activeClass = cached.me.classTag
                        _state.value = _state.value.copy(
                            screen = Screen.Main(cached, activeClass, classes, offline = true),
                        )
                    } else {
                        showLogin(lastId = store.lastId(), error = errorText(e))
                    }
                }
            } catch (e: Exception) {
                showLogin(lastId = store.lastId(), error = I18n.t("Something went wrong. Please try again."))
            }
        }
    }

    private suspend fun showLogin(lastId: String, error: String? = null) {
        _state.value = _state.value.copy(screen = Screen.Login(lastId = lastId, error = error))
    }

    /** Shared path after sign-in and after the password step. */
    private suspend fun enterApp(uid: String?) {
        val sid = repo.deviceSessionId()
        runCatching { repo.claimSession(sid) }

        val access: MyAccess? = repo.myAccess()
        val snapshot = try {
            repo.loadSnapshot(uid ?: access?.uid.orEmpty(), access)
        } catch (e: ApiException) {
            val cached = uid?.let { repo.cachedSnapshot(it) }
            if (cached == null) throw e
            cached
        }

        staffMode = isStaff(snapshot)
        classes = when {
            staffMode -> repo.staffClasses()
            snapshot.me.classTag == null -> repo.classChoices()
            else -> emptyList()
        }

        if (!staffMode && snapshot.me.classTag == null && classes.isNotEmpty()) {
            _state.value = _state.value.copy(
                screen = Screen.PickClass(options = classes, staff = false),
            )
            return
        }

        activeClass = snapshot.me.classTag
        if (staffMode) {
            activeClass = classes.singleOrNull()?.tag ?: classes.firstOrNull()?.tag
            if (classes.size > 1) {
                _state.value = _state.value.copy(
                    screen = Screen.PickClass(options = classes, staff = true),
                )
                return
            }
        }

        repo.saveSnapshot(snapshot.me.id, snapshot)
        _state.value = _state.value.copy(
            screen = Screen.Main(snapshot = snapshot, activeClass = activeClass, classes = classes),
        )
        // Warm the notification badge, the way the web pxBoot does.
        loadNotes()
    }

    private fun isStaff(snapshot: Snapshot): Boolean {
        val a = snapshot.access
        return snapshot.me.isAdmin || snapshot.me.role != "student" ||
            a?.admin == true || a?.owner == true ||
            a?.teaches?.isNotEmpty() == true || a?.leads?.isNotEmpty() == true
    }

    // ---------- actions ----------

    fun login(rawId: String, password: String) {
        val current = _state.value.screen as? Screen.Login ?: return
        if (current.busy) return
        if (rawId.isBlank()) {
            _state.value = _state.value.copy(
                screen = current.copy(error = I18n.t("Type your ID")),
            )
            return
        }
        _state.value = _state.value.copy(screen = current.copy(busy = true, error = null))
        viewModelScope.launch {
            try {
                val session = api.signIn(rawId, password)
                store.rememberId(rawId)
                val mustChange = session.user?.userMetadata?.get("must_change")?.jsonPrimitive?.booleanOrNull == true
                if (mustChange) {
                    _state.value = _state.value.copy(screen = Screen.SetPassword())
                } else {
                    _state.value = _state.value.copy(screen = Screen.Loading)
                    enterApp(session.user?.id)
                }
            } catch (e: ApiException) {
                _state.value = _state.value.copy(
                    screen = current.copy(busy = false, error = errorText(e)),
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    screen = current.copy(busy = false, error = I18n.t("Something went wrong. Please try again.")),
                )
            }
        }
    }

    fun submitPassword(first: String, second: String) {
        val current = _state.value.screen as? Screen.SetPassword ?: return
        if (current.busy) return
        val error = when {
            first.length < 6 -> I18n.t("At least 6 characters")
            first != second -> I18n.t("Passwords do not match")
            else -> null
        }
        if (error != null) {
            _state.value = _state.value.copy(screen = current.copy(error = error))
            return
        }
        _state.value = _state.value.copy(screen = current.copy(busy = true, error = null))
        viewModelScope.launch {
            try {
                api.updatePassword(first)
                repo.setMyPasswordCopy(first)
                _state.value = _state.value.copy(screen = Screen.Loading)
                enterApp(store.load()?.userId)
            } catch (e: ApiException) {
                _state.value = _state.value.copy(
                    screen = current.copy(busy = false, error = errorText(e)),
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    screen = current.copy(busy = false, error = I18n.t("Something went wrong. Please try again.")),
                )
            }
        }
    }

    fun chooseClass(tag: String) {
        val current = _state.value.screen as? Screen.PickClass ?: return
        if (current.busy) return
        _state.value = _state.value.copy(screen = current.copy(busy = true, error = null))
        viewModelScope.launch {
            if (current.staff) {
                activeClass = tag
                val main = _state.value.screen as? Screen.Main
                if (main != null) {
                    _state.value = _state.value.copy(screen = main.copy(activeClass = tag))
                } else {
                    val snapshot = repo.cachedSnapshot(store.load()?.userId.orEmpty())
                    if (snapshot != null) {
                        _state.value = _state.value.copy(
                            screen = Screen.Main(snapshot, tag, classes),
                        )
                    }
                }
                return@launch
            }
            try {
                repo.setMyClassTag(tag)
                _state.value = _state.value.copy(screen = Screen.Loading)
                enterApp(store.load()?.userId)
            } catch (e: ApiException) {
                _state.value = _state.value.copy(
                    screen = current.copy(busy = false, error = errorText(e)),
                )
            }
        }
    }

    fun refresh() {
        val main = _state.value.screen as? Screen.Main ?: return
        if (main.refreshing) return
        _state.value = _state.value.copy(screen = main.copy(refreshing = true))
        viewModelScope.launch {
            val uid = main.snapshot.me.id
            try {
                val sid = repo.deviceSessionId()
                if (repo.wasKicked(uid, sid)) {
                    store.clearSession()
                    _state.value = _state.value.copy(
                        screen = Screen.Fatal(I18n.t("You were signed out because this account was opened on another device.")),
                    )
                    return@launch
                }
                val access = repo.myAccess() ?: main.snapshot.access
                val snapshot = repo.loadSnapshot(uid, access)
                repo.saveSnapshot(uid, snapshot)
                _state.value = _state.value.copy(
                    screen = Screen.Main(
                        snapshot = snapshot,
                        activeClass = activeClass ?: snapshot.me.classTag,
                        classes = classes,
                        offline = false,
                        savedAt = System.currentTimeMillis(),
                        notes = main.notes,
                        notesLoaded = main.notesLoaded,
                    ),
                )
            } catch (e: ApiException) {
                _state.value = _state.value.copy(
                    screen = main.copy(refreshing = false, offline = true),
                    toast = errorText(e),
                )
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            api.signOut()
            activeClass = null
            classes = emptyList()
            showLogin(lastId = store.lastId())
        }
    }

    // ---------- group actions (existing RPCs only) ----------

    fun requestJoin(groupId: Long) = mutate(I18n.t("Join request")) { repo.requestJoin(groupId) }

    fun cancelRequest(groupId: Long) = mutate(I18n.t("Cancel")) { repo.cancelRequest(groupId) }

    fun leaveGroup() = mutate(I18n.t("You left the group")) { repo.leaveGroup() }

    fun createGroup(name: String, capacity: Int) = mutate(I18n.t("New group")) {
        repo.createGroup(name.trim(), capacity)
    }

    fun updateName(name: String) {
        val clean = name.trim()
        if (clean.length !in 2..30) {
            _state.value = _state.value.copy(toast = I18n.t("Name must be 2 to 30 characters"))
            return
        }
        mutate(I18n.t("Saved")) { repo.updateMe(name = clean) }
    }

    // ---------- notifications ----------

    private fun updateMain(block: (Screen.Main) -> Screen.Main) {
        val main = _state.value.screen as? Screen.Main ?: return
        _state.value = _state.value.copy(screen = block(main))
    }

    fun loadNotes() {
        val main = _state.value.screen as? Screen.Main ?: return
        if (main.notesBusy) return
        _state.value = _state.value.copy(screen = main.copy(notesBusy = true))
        viewModelScope.launch {
            val list = repo.notes()
            updateMain { it.copy(notes = list, notesBusy = false, notesLoaded = true) }
        }
    }

    fun markNotesRead(ids: List<Long>? = null) {
        viewModelScope.launch {
            repo.markNotesRead(ids)
            val list = repo.notes()
            updateMain { it.copy(notes = list, notesBusy = false, notesLoaded = true) }
        }
    }

    /** `change_my_password` answers "ok" / "wrong"; the dialog shows the error itself. */
    fun changePassword(current: String, next: String, done: (String?) -> Unit) {
        viewModelScope.launch {
            val error = try {
                when {
                    next.length < 6 -> I18n.t("At least 6 characters")
                    !repo.changeMyPassword(current, next) -> I18n.t("Wrong password")
                    else -> null
                }
            } catch (e: ApiException) {
                errorText(e)
            } catch (e: Exception) {
                I18n.t("Something went wrong. Please try again.")
            }
            done(error)
            if (error == null) _state.value = _state.value.copy(toast = I18n.t("Password changed"))
        }
    }

    private fun mutate(success: String, block: suspend () -> Unit) {
        if (_state.value.screen !is Screen.Main) return
        viewModelScope.launch {
            try {
                block()
                _state.value = _state.value.copy(toast = success)
            } catch (e: ApiException) {
                _state.value = _state.value.copy(toast = errorText(e))
            } catch (e: Exception) {
                _state.value = _state.value.copy(toast = I18n.t("Something went wrong. Please try again."))
            }
            refresh()
        }
    }

    fun setTheme(mode: ThemeMode) {
        viewModelScope.launch { store.setTheme(mode) }
    }

    fun setLang(lang: Lang) {
        viewModelScope.launch { store.setLang(lang.code) }
    }

    fun dismissToast() {
        _state.value = _state.value.copy(toast = null)
    }

    fun showMessage(text: String) {
        _state.value = _state.value.copy(toast = text)
    }

    private fun errorText(e: ApiException): String = when {
        e.isNetwork -> I18n.t("No connection to the server. Check your internet.")
        e.isAuth -> I18n.t("Wrong ID or password")
        else -> translateServerMessage(e.rawMessage)
            ?: I18n.t("Something went wrong. Please try again.")
    }

    /** Server RPC errors are English; reuse the AZ map when it has the sentence. */
    private fun translateServerMessage(msg: String): String? {
        if (msg.isBlank()) return null
        return if (I18n.lang == Lang.En) msg else msg.takeIf { I18n.known(it) }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = AppViewModel(container) as T
    }
}
