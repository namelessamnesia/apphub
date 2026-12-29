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
import kotlin.math.roundToInt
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
                } else install(data.extendFrom(pack))
            }
        }
    }
    val edPick=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) {
            stop()
            importing=true
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        requireNotNull(c.contentResolver.openInputStream(uri)).use { EdVoices.install(c,it) }
                    }
                    changed()
                    report("E+D включён для шести голосов")
                } catch(e:Exception) {
                    report("Проверьте файл .ned, совместимость профилей и свободное место")
                } finally { importing=false }
            }
        }
    }
    if (pack!=null) {
        val chatter=remember(version){ChatterVoices.available(c)}
        val direct=remember(version){ChatterVoices.enabled(c)}
        if(chatter) {
            Text("Chatterbox · прямой синтез",style=MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth(),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                Text("Все шесть семейных голосов",Modifier.weight(1f))
                Switch(checked=direct,enabled=!importing,onCheckedChange={
                    stop();ChatterVoices.switch(c,it);changed()
                })
            }
            Text(if(direct) "Синтез непосредственно по профилю, без Айдара. Первое открытие модели и подготовка главы могут занять время. При ошибке выберите прежний режим вручную."
                else "Сейчас прежний режим. Включите Chatterbox для более естественной дикции.",style=MaterialTheme.typography.bodySmall)
            if(direct) Text("Активно: "+(0..minOf(5,pack.names.lastIndex)).count { ChatterVoices.matches(c,pack,it) }+" из 6",style=MaterialTheme.typography.bodySmall)
        }
        if(android.os.Process.is64Bit() && !direct) {
            val installed=remember(version) { EdVoices.installed(c) }
            val active=remember(version) { EdVoices.enabled(c) }
            if(installed) {
                Text("E+D · офлайн · "+(0..minOf(5,pack.names.lastIndex)).count { EdVoices.matches(c,pack,it) }+" из 6")
                if(active && EdVoices.embedded()) {
                    val distinct=remember(version){ EdVoices.distinct(c) }
                    Row(Modifier.fillMaxWidth(),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                        Text("Усилить сходство · проба",Modifier.weight(1f))
                        Switch(checked=distinct,enabled=!importing,onCheckedChange={
                            stop();EdVoices.setDistinct(c,it);changed()
                        })
                    }
                    Text("Меняет тембр шести голосов. Выключите для звучания версии 177.",style=MaterialTheme.typography.bodySmall)
                }
                TextButton(enabled=!importing,onClick={stop();EdVoices.switch(c,!active);changed()}) {
                    Text(if(active)"Вернуть прежнее звучание" else "Включить E+D")
                }
            } else TextButton(enabled=!importing,onClick={edPick.launch(arrayOf("*/*"))}) {
                Text(if(importing)"Проверяем пакет…" else "Добавить E+D из файла .ned")
            }
            Text(if(EdVoices.embedded()) "Шесть профилей встроены. При первом запуске речи нужно 500 МБ места. Если чтение прерывается, верните прежнее звучание."
                else "Эксперимент для русской речи. Нужен отдельный пакет и 500 МБ места. На слабом устройстве возможны паузы. Мягкий перенос действует в прежнем режиме.",style=MaterialTheme.typography.bodySmall)
        }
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
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("Фон комнаты")
                    Text("Мягкий шум на 35 дБ ниже речи. По умолчанию выключен.",style=MaterialTheme.typography.bodySmall)
                }
                Switch(pack.room,{install(pack.copy(room=it))},enabled=!importing)
            }
            Text(if(direct)"Chatterbox сохраняет исходное произношение модели. Темп и высота прежнего переноса применяются только в старом режиме; скорость воспроизведения доступна в плеере." else "Основа задаёт ритм и интонацию. После замены нажмите ▶ у нужного голоса.",
                style=MaterialTheme.typography.bodySmall)
            for(i in pack.names.indices) {
                HorizontalDivider()
                Text(pack.names[i],style=MaterialTheme.typography.titleMedium)
                val current=pack.delivery[i]
                fun save(value:Delivery) {
                    if(current!=value)install(pack.copy(delivery=pack.delivery.toMutableList().apply { set(i,value) }))
                }
                val blendKey="voice.blend.$i"
                val blendPrefs=c.getSharedPreferences("nocturne",0)
                var softTransfer by remember(blendKey) { mutableStateOf(blendPrefs.getBoolean(blendKey,false)) }
                Text("Мягкий перенос тембра")
                Switch(softTransfer,{ enabled ->
                    stop()
                    blendPrefs.edit().putBoolean(blendKey,enabled).apply()
                    softTransfer=enabled
                    changed()
                },enabled=!importing)
                Text("Больше исходной интонации, меньше окраски диктора. Только русская речь.",style=MaterialTheme.typography.bodySmall)
                val preset=RegisterTrial.forSlot(pack,i)
                if(i>=3) {
                    val key="phrasing.extra.$i"
                    val settings=c.getSharedPreferences("nocturne",0)
                    var enabled by remember(key) { mutableStateOf(settings.getBoolean(key,false)) }
                    Text("Фразовая интонация и окончания")
                    Switch(enabled,{ value ->
                        stop()
                        settings.edit().putBoolean(key,value).apply()
                        enabled=value
                        changed()
                    },enabled=!importing)
                }
                if(preset!=null) {
                    val prefs=c.getSharedPreferences("nocturne",0)
                    var trial by remember(preset.key) { mutableStateOf(prefs.getBoolean(preset.key,false)) }
                    Text("Другой регистр · проба для русской речи")
                    Switch(trial,{ enabled ->
                        stop()
                        prefs.edit().putBoolean(preset.key,enabled).apply()
                        trial=enabled
                        changed()
                    },enabled=!importing)
                    val phraseKey=preset.key+".phrasing"
                    var phrasing by remember(phraseKey) { mutableStateOf(prefs.getBoolean(phraseKey,false)) }
                    Text("Фразовая интонация и окончания")
                    Switch(phrasing,{ enabled ->
                        stop()
                        prefs.edit().putBoolean(phraseKey,enabled).apply()
                        phrasing=enabled
                        changed()
                    },enabled=!importing)
                    Text("Работает при включённой интонации. Можно сочетать с другим регистром.",style=MaterialTheme.typography.bodySmall)
                    if(trial) Text("Высота ${(preset.pitch*100).roundToInt()} %, мелодика ${(preset.expression*100/.12f).roundToInt()} %. Выключите пробу для возврата к своим значениям.")
                }
                VoiceSlider("Темп",current.rate,.80f..1.15f,!importing) { save(current.copy(rate=it)) }
                VoiceSlider("Высота",current.pitch,.85f..1.15f,!importing) { save(current.copy(pitch=it)) }
                VoiceSlider("Мелодика",current.expression,0f..0.12f,!importing,100f/.12f) { save(current.copy(expression=it)) }
                VoiceSlider("Паузы",current.pause,.70f..1.60f,!importing) { save(current.copy(pause=it)) }
                Text("Русская основа",style=MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    listOf("Айдар","Евгений").forEachIndexed { j,name ->
                        FilterChip(selected=pack.defaults[i]==j,enabled=!importing,onClick={
                            val defaults=pack.defaults.toMutableList().apply { set(i,j) }
                            install(pack.copy(defaults=defaults))
                        },label={Text(name)})
                    }
                }
                Text("Английская основа",style=MaterialTheme.typography.labelLarge)
                Text("Меняет акцент и ритм английских фраз. Семейный тембр остаётся.",style=MaterialTheme.typography.bodySmall)
                listOf(listOf(-1 to "Авто",6 to "Низкий"),listOf(7 to "Ясный",9 to "Британский")).forEach { options ->
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        options.forEach { (actor,label) ->
                            FilterChip(selected=current.englishActor==actor, enabled=!importing,
                                onClick={ save(current.copy(englishActor=actor)) }, label={Text(label)})
                        }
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
        confirmButton={TextButton(onClick={stop();EdVoices.remove(c);FamilyProfiles.remove(c);changed();confirm=false}){Text("Сбросить")}},
        dismissButton={TextButton(onClick={confirm=false}){Text("Отмена")}})
}

@Composable private fun VoiceSlider(label:String, initial:Float, range:ClosedFloatingPointRange<Float>,
                                   enabled:Boolean,percent:Float=100f,save:(Float)->Unit) {
    var value by remember(initial,enabled) { mutableFloatStateOf(initial) }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
        Text(label,style=MaterialTheme.typography.bodyMedium)
        Text("${(value*percent).roundToInt()} %",style=MaterialTheme.typography.labelLarge)
    }
    Slider(value=value,onValueChange={value=it},valueRange=range,enabled=enabled,
        onValueChangeFinished={save(value)},modifier=Modifier.fillMaxWidth())
}
