package androidx.lifecycle

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/** Заглушки androidx.lifecycle для проверки AppViewModel на JVM. */
open class ViewModel {
    internal val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    fun clear() { scope.cancel() }
}

open class AndroidViewModel(private val app: android.app.Application) : ViewModel() {
    @Suppress("UNCHECKED_CAST")
    fun <T : android.app.Application> getApplication(): T = app as T
}

val ViewModel.viewModelScope: CoroutineScope get() = scope
