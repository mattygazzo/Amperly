package com.amperly.app.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.amperly.app.BatteryWidget
import com.amperly.app.Sync
import com.amperly.app.data.LoginStep
import com.amperly.app.data.Repository
import com.amperly.app.data.SessionExpiredException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val repo = Repository.get(app)
    val session = repo.session
    val snapshot = repo.snapshot
    val settings = repo.settings

    var refreshing by mutableStateOf(false); private set
    /** Name of the action currently running (e.g. "hvac"), to show a spinner on its button. */
    var busy by mutableStateOf<String?>(null); private set
    /** Message shown on the login screen (e.g. session expired). */
    var loginNotice by mutableStateOf<String?>(null)

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages

    fun toast(msg: String) { _messages.tryEmit(msg) }

    private fun handle(e: Throwable) {
        if (e is SessionExpiredException) {
            loginNotice = e.message
            val email = repo.store.session.email
            repo.logout()
            prefillEmail = email
            Sync.cancel(getApplication())
        } else {
            toast(e.message ?: "Something went wrong")
        }
    }

    var prefillEmail: String = ""

    // ------------------------------------------------------------ login

    suspend fun login(email: String, password: String, country: String, remember: Boolean): Result<LoginStep> =
        runCatching { repo.login(email.trim(), password, country.trim().uppercase().ifBlank { "IT" }, remember) }
            .onSuccess { if (it == LoginStep.Done) afterLogin() }

    suspend fun submitCode(code: String): Result<LoginStep> =
        runCatching { repo.submitCode(code) }.onSuccess { afterLogin() }

    fun demo() { repo.startDemo(); afterLogin() }

    private fun afterLogin() {
        loginNotice = null
        Sync.schedule(getApplication(), replace = true)
        refresh()
    }

    fun logout() {
        repo.logout()
        Sync.cancel(getApplication())
        BatteryWidget.updateAll(getApplication())
    }

    // ------------------------------------------------------------ data

    private var refreshJob: Job? = null

    fun refresh() {
        if (!session.value.loggedIn || refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            refreshing = true
            runCatching { repo.refresh() }.onFailure(::handle)
            refreshing = false
            BatteryWidget.updateAll(getApplication())
        }
    }

    fun refreshIfStale() {
        val last = snapshot.value?.fetchedAt ?: 0
        if (System.currentTimeMillis() - last > 2 * 60_000) refresh()
    }

    /** Runs a remote command; on success shows [ok] and refreshes the status a bit later. */
    fun command(key: String, ok: String, refreshAfter: Boolean = true, block: suspend () -> Unit) {
        if (busy != null) return
        viewModelScope.launch {
            busy = key
            runCatching { block() }
                .onSuccess {
                    toast(ok)
                    if (refreshAfter) launch { kotlinx.coroutines.delay(20_000); refresh() }
                }
                .onFailure(::handle)
            busy = null
        }
    }

    /** For screens that load their own data (schedules, history). */
    suspend fun <T> load(block: suspend () -> T): T? = runCatching { block() }.onFailure(::handle).getOrNull()

    fun selectVehicle(vin: String) { repo.selectVehicle(vin); refresh() }

    fun setRefreshMinutes(m: Int) {
        repo.updateSettings { it.copy(refreshMinutes = m) }
        Sync.schedule(getApplication(), replace = true)
    }
}
