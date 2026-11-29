package com.apkorbit.store.system

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Backups and shares run here, outside any screen, so leaving the page does not stop them. */
class BackupJobs(private val context: Context, private val scope: CoroutineScope, private val backup: ApkBackup) {

    sealed interface State {
        data class Working(val share: Boolean, val progress: Float) : State
        data class Done(val message: String) : State
        data class Failed(val message: String) : State
    }

    private val _states = MutableStateFlow<Map<String, State>>(emptyMap())
    val states: StateFlow<Map<String, State>> = _states.asStateFlow()

    fun backup(packageName: String) = run(packageName, share = false)
    fun share(packageName: String) = run(packageName, share = true)
    fun dismiss(packageName: String) = _states.update { it - packageName }

    private fun run(packageName: String, share: Boolean) {
        if (_states.value[packageName] is State.Working) return
        set(packageName, State.Working(share, 0f))
        scope.launch {
            var last = 0f
            val progress = { p: Float -> if (p - last >= 0.01f || p >= 1f) { last = p; set(packageName, State.Working(share, p)) } }
            runCatching {
                if (share) {
                    val chooser = backup.shareIntent(packageName, progress)
                    context.startActivity(chooser)
                    set(packageName, State.Done(""))
                    dismiss(packageName)
                } else {
                    val where = backup.backup(packageName, progress)
                    set(packageName, State.Done(context.getString(com.apkorbit.store.R.string.backup_saved, where)))
                }
            }.onFailure { e ->
                set(packageName, State.Failed(context.getString(com.apkorbit.store.R.string.error_generic, e.message ?: e.javaClass.simpleName)))
            }
        }
    }

    private fun set(packageName: String, state: State) = _states.update { it + (packageName to state) }
}
