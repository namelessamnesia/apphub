package app.nocturne.books

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable internal fun FamilyPanel(version:Long, stop:()->Unit, changed:()->Unit) {
    val c=LocalContext.current.applicationContext
    val pack=remember(version) { FamilyProfiles.pack }
    val scope=rememberCoroutineScope()
    var confirm by remember { mutableStateOf(false) }
    var advanced by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    fun report(message:String) = Toast.makeText(c,message,Toast.LENGTH_LONG).show()
    fun install(data:FamilyPack) {
        stop()
        importing=true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { FamilyProfiles.install(c,data) }
                changed()
            } catch (e:Exception) { report("Не удалось сохранить семейные голоса") }
            finally { importing=false }
        }
    }
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) {
            importing=true
            scope.launch {
                val data=withContext(Dispatchers.IO) { runCatching {
                    c.contentResolver.openInputStream(uri)?.use { FamilyPack.parse(it.limited(131072)) }
                }.getOrNull() }
                if(data==null) {
                    importing=false
                    report("Выберите файл профилей Nocturne с расширением .nvoice")
                } else install(data)
            }
        }
    }
    if (pack!=null) {
        Text("Манера чтения",style=MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            listOf("Ровно","Рассказ","На ночь").forEachIndexed { i,label ->
                FilterChip(selected=pack.style==i,enabled=!importing,onClick={
                    if(pack.style!=i) install(pack.copy(style=i))
                },label={Text(label)})
            }
        }
        Text(when(pack.style) {
            0 -> "Исходный ритм речи и паузы диктора."
            1 -> "Чуть больше времени после вопроса, реплики или многоточия."
            else -> "Мягче громкость, длиннее паузы между предложениями."
        },
            style=MaterialTheme.typography.bodySmall)
        TextButton(onClick={advanced=!advanced}) { Text(if(advanced) "Скрыть настройки" else "Настроить звучание") }
        if (advanced) {
            Text("Основа задаёт ритм и интонацию. После замены нажмите ▶ у нужного голоса.",
                style=MaterialTheme.typography.bodySmall)
            for(i in pack.names.indices) {
                Text(pack.names[i],style=MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    listOf("Айдар","Евгений").forEachIndexed { j,name ->
                        FilterChip(selected=pack.defaults[i]==j,enabled=!importing,onClick={
                            val defaults=pack.defaults.toMutableList().apply { set(i,j) }
                            install(pack.copy(defaults=defaults))
                        },label={Text(name)})
                    }
                }
            }
        }
    } else Text("Для дополнительных голосов установите личные профили из файла .nvoice. Синтез выполняется на устройстве.",
        style=MaterialTheme.typography.bodyMedium)
    if (advanced || pack==null) {
        if (importing) LinearProgressIndicator(Modifier.fillMaxWidth())
        OutlinedButton(onClick={stop();pick.launch(arrayOf("*/*"))},enabled=!importing) {
            Text(if(pack==null) "Добавить голоса" else "Заменить профили")
        }
        if (pack!=null) TextButton(onClick={confirm=true},enabled=!importing) {
            Text(if(FamilyProfiles.bundled) "Вернуть настройки APK" else "Удалить профили")
        }
        Text("Используйте свои записи или записи с согласия диктора. Не передавайте личную сборку посторонним.",
            style=MaterialTheme.typography.bodySmall)
    }
    if(confirm) AlertDialog(onDismissRequest={confirm=false},title={Text("Сбросить изменения?")},
        text={Text(if(FamilyProfiles.bundled) "Вернутся голоса из вашей сборки и их исходные настройки."
            else "Профили будут удалены с этого устройства. Вместо них будет читать Айдар.")},
        confirmButton={TextButton(onClick={stop();FamilyProfiles.remove(c);changed();confirm=false}){Text("Сбросить")}},
        dismissButton={TextButton(onClick={confirm=false}){Text("Отмена")}})
}
