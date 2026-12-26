package app.nocturne.books

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** Local overrides affect this spelling only. No replacement of words or free-form engine tags. */
@Composable internal fun Pronunciation(close:()->Unit) {
    val ctx=LocalContext.current
    val prefs=remember {ctx.getSharedPreferences("pronunciation",0)}
    var words by remember {mutableStateOf(prefs.all.filterValues {it is String}.mapValues {it.value as String})}
    var word by remember {mutableStateOf("")}
    var latin by remember {mutableStateOf("")}
    var reading by remember {mutableStateOf("")}
    fun change(key:String,value:String?) {
        prefs.edit().putString(key,value).putLong("version",prefs.getLong("version",0)+1).apply()
        words=if(value==null)words-key else words+(key to value)
        word=""
    }
    fun display(v:String)=v.replace(Regex("""\+([аеёиоуыэюя])""")){it.groupValues[1].uppercase()}
    AlertDialog(onDismissRequest=close,title={Text("Ударения Silero")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text("Введите слово и нажмите на верный вариант. Ударная буква выделена заглавной. Выбор сразу сохранится для всех книг на этом устройстве.",
                style=MaterialTheme.typography.bodyMedium)
            OutlinedTextField(word,{word=it.lowercase().filter {c->c in 'а'..'я' || c=='ё'}.take(40)},
                label={Text("Слово или имя")},singleLine=true,modifier=Modifier.fillMaxWidth())
            val vowels=SpokenRussian.vocals(word)
            if(word.isNotBlank() && vowels.size<2) Text("Нужно хотя бы две гласные",style=MaterialTheme.typography.bodySmall)
            if(vowels.size>=2) {
                val allowed=words.size<300 || word in words
                if(!allowed)Text("В словаре уже 300 слов. Уберите одно, чтобы добавить новое.")
                for(i in vowels) {
                    val variant=word.take(i)+"+"+word.drop(i)
                    OutlinedButton(enabled=allowed,onClick={change(word,variant)},modifier=Modifier.fillMaxWidth()) {
                        Text(display(variant),style=MaterialTheme.typography.titleMedium)
                    }
                }
            }
            HorizontalDivider()
            Text("Иностранные имена",style=MaterialTheme.typography.titleSmall)
            Text("Укажите, как читать имя по-русски. Например, John → Джон.",style=MaterialTheme.typography.bodySmall)
            OutlinedTextField(latin,{ latin=it.lowercase().filter {c->c in 'a'..'z'}.take(40) },
                label={Text("Имя латиницей")},singleLine=true,modifier=Modifier.fillMaxWidth())
            OutlinedTextField(reading,{ reading=it.lowercase().filter {c->c in 'а'..'я' || c in "ё+"}.take(48) },
                label={Text("Как произнести")},singleLine=true,modifier=Modifier.fillMaxWidth())
            TextButton(enabled=latin.isNotEmpty() && latin!="version" && (words.size<300 || latin in words)
                && Regex("""[а-яё]*(?:\+[аеёиоуыэюя][а-яё]*|[а-яё]+)""").matches(reading),onClick={
                change(latin,reading)
                latin=""
                reading=""
            }){Text("Сохранить имя")}
            if(words.isNotEmpty()) {
                HorizontalDivider()
                Text("Сохранено · ${words.size}",style=MaterialTheme.typography.titleSmall)
                for((k,v) in words.toSortedMap()) {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        val foreign=k.firstOrNull()?.let {it in 'a'..'z'}==true
                        Text(if(foreign)"$k → ${display(v)}" else display(v),Modifier.weight(1f).clickable {
                            if(foreign){latin=k;reading=v}else word=k
                        })
                        TextButton(onClick={change(k,null)}) {Text("Убрать")}
                    }
                }
            }
        }
    },confirmButton={TextButton(onClick=close){Text("Готово")}})
}
