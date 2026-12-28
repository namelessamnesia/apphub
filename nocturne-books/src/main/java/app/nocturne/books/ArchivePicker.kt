package app.nocturne.books

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

internal class ArchivePicker {
    private var choices by mutableStateOf(emptyList<String>())
    val visible get()=choices.isNotEmpty()
    private var result:CompletableDeferred<String>?=null

    suspend fun choose(names:List<String>):String=withContext(Dispatchers.Main) {
        val pending=CompletableDeferred<String>()
        result=pending
        val busy=app.nocturne.data.AppState.importBusy
        app.nocturne.data.AppState.importBusy=null
        choices=names
        try { pending.await() } finally {
            result=null
            app.nocturne.data.AppState.importBusy=busy
            choices=emptyList()
        }
    }

    @Composable fun Dialog() {
        if(choices.isEmpty())return
        AlertDialog(onDismissRequest={result?.cancel()},
            title={Text("Выберите книгу из ZIP")},
            text={
                LazyColumn(Modifier.fillMaxWidth().heightIn(max=400.dp)) {
                    items(choices) { name ->
                        TextButton(onClick={result?.complete(name)},modifier=Modifier.fillMaxWidth()) {
                            Text(name,Modifier.fillMaxWidth())
                        }
                    }
                }
            },
            confirmButton={TextButton(onClick={result?.cancel()}) { Text("Отмена") }})
    }
}
