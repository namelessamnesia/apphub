package app.nocturne.books

import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.nocturne.R
import app.nocturne.data.AppState
import app.nocturne.playback.PlaybackManager
import kotlinx.coroutines.launch
import java.io.File

private val novel = """
<FictionBook><description><title-info><book-title>Ключ от маяка</book-title>
<author><nickname>Nocturne</nickname></author></title-info></description>
<body>
<section><title><p>Ночные огни</p></title>
<p>На третий день пути я увидел остров. Солнце скользило по крышам, и казалось, будто весь город сделан из красной меди.</p>
<p>На берегу меня ждал мальчишка в потёртой фуражке. Вместо приветствия он протянул мне маленький ключ.</p>
<p>— От чего он? — спросил я.</p>
<p>— От маяка, конечно, — ответил мальчишка. — Вас ведь за этим прислали?</p>
<p>Я оглянулся на паром. Капитан уже отвязал канат, и белая полоса воды между бортом и причалом становилась всё шире.</p>
<p>— Я приехал чинить часы, — сказал я.</p>
<p>Мальчишка кивнул так серьёзно, словно я подтвердил его лучшие догадки.</p>
</section>
<section><title><p>Без четверти полночь</p></title>
<p>Внутри башни пахло солью и машинным маслом. По каменной стене поднималась узкая лестница.</p>
<p>— Вы всё-таки пришли! — воскликнула женщина на верхней площадке.</p>
<p>— Добрый вечер, — ответил я. — Вы меня ждали?</p>
<p>Хранительница тихо сказала: «Море не любит опозданий».</p>
<p>Я насчитал сто семнадцать ступеней. На последней лежала медная шестерёнка размером с мою ладонь.</p>
<p>За дверью стоял огромный часовой механизм. Его стрелки замерли без четверти двенадцать.</p>
<p>Я поставил шестерёнку на место и повернул ключ. Тихий щелчок прокатился по всей башне.</p>
<p>И тогда внизу, в окнах спящего города, одна за другой зажглись звёзды.</p>
</section></body></FictionBook>
""".trimIndent()

@Composable
fun EmptyLibrary(read: (Long) -> Unit) {
    val c=LocalContext.current
    val scope=rememberCoroutineScope()
    val m=MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal=22.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        if(theatre) Image(painterResource(R.drawable.masquerade),null,Modifier.fillMaxWidth().aspectRatio(2f))
        else MaskPair(Modifier.width(120.dp).height(94.dp))
        Spacer(Modifier.height(20.dp))
        Text("Что почитаем?",style=MaterialTheme.typography.headlineMedium,textAlign=TextAlign.Center)
        Text("Откройте книгу или включите озвучку.\nДесять голосов работают без интернета.",
            textAlign=TextAlign.Center,style=MaterialTheme.typography.bodyMedium,color=m.onSurfaceVariant,
            modifier=Modifier.padding(vertical=12.dp))
        Button(onClick={AppState.showImport=true},modifier=Modifier.fillMaxWidth().height(54.dp)) {
            Text("Добавить книгу",style=MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(m.surface).clickable {
            if(AppState.importBusy==null) scope.launch {
                AppState.importBusy="Открываю рассказ…"
                val source=File(c.cacheDir,"nocturne.fb2")
                try {
                    source.writeText(novel)
                    val voice=c.getSharedPreferences("nocturne",0).getInt("book_voice",0)
                    val b=BookImport.load(c,Uri.fromFile(source),voice)
                    AppState.books.add(0,b)
                    AppState.currentBookId=b.id
                    AppState.persistAll()
                    read(b.id)
                } catch(e:Exception) {
                    Toast.makeText(c,"Не удалось открыть рассказ",Toast.LENGTH_LONG).show()
                } finally {source.delete();AppState.importBusy=null}
            }
        }.padding(13.dp),verticalAlignment=Alignment.CenterVertically) {
            Image(painterResource(R.drawable.harbour),null,
                Modifier.width(77.dp).height(88.dp).clip(RoundedCornerShape(10.dp)),
                contentScale=androidx.compose.ui.layout.ContentScale.Crop)
            Spacer(Modifier.width(15.dp))
            Column(Modifier.weight(1f)) {
                Text("ПОПРОБОВАТЬ  ·  FB2",color=if(theatre) Sun else m.primary,style=MaterialTheme.typography.labelSmall)
                Text("Ключ от маяка",style=MaterialTheme.typography.titleLarge)
                Text("Читать и слушать  →",color=m.primary,style=MaterialTheme.typography.bodySmall)
            }
        }
    }
}
