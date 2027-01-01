package com.example.neuplayer

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

/** Одно правило: пока играет [artist], включена тема с ключом [themeKey]. */
data class ArtistRule(val artist: String, val themeKey: String)

/**
 * Тема по артисту. Артистов пользователь вписывает руками, тему выбирает из всех, что есть в плеере
 * (встроенные и свои). Пока играет трек такого артиста, включена его тема; когда артист закончился,
 * возвращается тема, которая была выбрана до него.
 *
 * Тема артиста ставится только на время и в prefs не пишется: там всегда лежит обычный выбранный вид,
 * поэтому возврат — это просто чтение сохранённого ([Look.restoreSaved]), а после перезапуска приложения
 * тема артиста включается заново по играющему треку.
 */
object ArtistThemes {
    private const val PREFS = "neu"
    private const val K_ON = "artist_theme_on"
    private const val K_RULES = "artist_themes"

    /** Опция включена (настройка в «Оформление» → «Тема по артисту»). */
    var enabled by mutableStateOf(false)
        private set

    /** Список «артист → тема» в том порядке, в каком его вписали. */
    var rules by mutableStateOf<List<ArtistRule>>(emptyList())
        private set

    /** Ключ темы артиста, которая включена сейчас; null — идёт обычная выбранная тема. Читает и виджет. */
    @Volatile
    var activeKey: String? = null
        private set

    private var loaded = false

    /** Исполнители играющего трека, приведённые к сравнимому виду. */
    private var now: List<String> = emptyList()

    /** Тему выбрали руками, пока играл этот артист: до смены артиста его тему не включаем. */
    private var heldFor: String? = null

    private val splitRe = Regex("""\s+(?:feat\.?|ft\.?|featuring|vs\.?|with|x|×)\s+|\s*[;,&]\s*""", RegexOption.IGNORE_CASE)
    private val junkRe = Regex("""[^\p{L}\p{N}]+""")

    /** «AC/DC», «ac dc» и «Ac-Dc» — один и тот же артист; «ё» и «е» тоже. */
    private fun norm(s: String): String = s.lowercase().replace('ё', 'е').replace(junkRe, " ").trim()

    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        val p = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        enabled = p.getBoolean(K_ON, false)
        rules = try {
            val a = JSONArray(p.getString(K_RULES, "[]"))
            (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                val name = o.optString("a").trim()
                val key = o.optString("t")
                if (name.isEmpty() || key.isEmpty()) null else ArtistRule(name, key)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun save(ctx: Context) {
        val a = JSONArray()
        rules.forEach { a.put(JSONObject().put("a", it.artist).put("t", it.themeKey)) }
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(K_ON, enabled).putString(K_RULES, a.toString()).apply()
    }

    fun setEnabled(ctx: Context, on: Boolean) {
        load(ctx)
        enabled = on
        save(ctx)
        heldFor = null
        evaluate(ctx)
    }

    /** Добавить правило или (если [old] задан) изменить существующее. Тот же артист второй раз не заводится. */
    fun put(ctx: Context, old: ArtistRule?, artist: String, themeKey: String) {
        load(ctx)
        val name = artist.trim()
        if (name.isEmpty()) return
        val n = norm(name)
        val kept = rules.filter { it != old && norm(it.artist) != n }
        val pos = if (old == null) kept.size else rules.takeWhile { it != old }.count { it in kept }
        rules = kept.toMutableList().also { it.add(pos.coerceIn(0, it.size), ArtistRule(name, themeKey)) }
        save(ctx)
        heldFor = null
        evaluate(ctx)
    }

    fun remove(ctx: Context, r: ArtistRule) {
        load(ctx)
        rules = rules - r
        save(ctx)
        heldFor = null
        evaluate(ctx)
    }

    /**
     * Плеер сообщает, чей трек играет сейчас (теги как есть: «Gesaffelstein feat. X» тоже подойдёт к «Gesaffelstein»).
     * Пустой список — ничего не играет, играет радио или у трека нет исполнителя.
     */
    fun onTrack(ctx: Context, names: List<String>) {
        load(ctx)
        now = names.flatMap { listOf(it) + it.split(splitRe) }.map { norm(it) }.filter { it.isNotEmpty() }.distinct()
        evaluate(ctx)
    }

    /** Тему выбрали руками в «Оформление»: она остаётся, пока играет тот же артист, и дальше становится обычной. */
    fun userChose() {
        if (activeKey == null) return
        heldFor = match()?.let { norm(it.artist) }
        activeKey = null
    }

    private fun match(): ArtistRule? = rules.firstOrNull { norm(it.artist) in now }

    private fun evaluate(ctx: Context) {
        val app = ctx.applicationContext
        val rule = if (enabled) match() else null
        val theme = rule?.let { ThemeStore.find(app, it.themeKey) }
        if (rule == null || theme == null) {
            heldFor = null
            if (activeKey != null) {
                activeKey = null
                Look.restoreSaved(app) // артист закончился — прежняя тема
            }
            return
        }
        if (heldFor == norm(rule.artist)) return
        heldFor = null
        if (activeKey != theme.key) {
            activeKey = theme.key
            Look.applyTemporary(app, theme)
        }
    }
}

// ───────────────────────── настройки ─────────────────────────

/** Раздел вверху «Оформление»: переключатель опции и вход в список артистов. */
@Composable
fun ArtistThemeSection(onOpenList: () -> Unit) {
    val ctx = LocalContext.current
    SheetSection("Тема по артисту")
    SheetToggle(
        "Менять тему по артисту",
        sub = "Пока играет артист из списка — его тема, потом возвращается прежняя",
        checked = ArtistThemes.enabled
    ) { ArtistThemes.setEnabled(ctx, !ArtistThemes.enabled) }
    val n = ArtistThemes.rules.size
    SheetItem(
        Icons.Rounded.Person, "Артисты и темы",
        sub = if (n == 0) "список пуст, добавь первого" else "в списке: $n"
    ) { onOpenList() }
}

/** Список «артист → тема»: нажать — изменить, крестик — убрать, внизу — добавить. */
@Composable
fun ArtistThemesSheet(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    ThemeStore.ensureLoaded(ctx)
    var editing by remember { mutableStateOf<ArtistRule?>(null) }
    var adding by remember { mutableStateOf(false) }
    NeuSheet(onDismiss = onDismiss, title = "Артисты и темы") {
        Text(
            "Впиши артиста так, как он записан в тегах, и выбери тему. Пока играет его трек — эта тема, " +
                "когда он закончится — вернётся прежняя.",
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), color = Neu.textFaint, fontSize = 11.sp
        )
        SheetToggle("Включено", checked = ArtistThemes.enabled) { ArtistThemes.setEnabled(ctx, !ArtistThemes.enabled) }
        SheetSection("Артисты")
        ArtistThemes.rules.forEach { r ->
            val theme = ThemeStore.find(ctx, r.themeKey)
            Row(
                Modifier.fillMaxWidth().clickable { editing = r }.padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(r.artist, color = Neu.text, fontSize = 15.sp, maxLines = 1)
                    Text(
                        theme?.label ?: "такой темы уже нет",
                        color = if (theme == null) Neu.danger else Neu.textDim, fontSize = 12.sp, maxLines = 1
                    )
                }
                if (theme != null) {
                    Swatch(theme)
                    Spacer(Modifier.width(4.dp))
                }
                IconButton(onClick = { ArtistThemes.remove(ctx, r) }) {
                    Icon(Icons.Rounded.Close, null, tint = Neu.textDim)
                }
            }
        }
        SheetItem(Icons.Rounded.Add, "Добавить артиста") { adding = true }
    }
    if (adding) {
        ArtistRuleDialog(null, { adding = false }) { name, key ->
            ArtistThemes.put(ctx, null, name, key)
            adding = false
        }
    }
    editing?.let { r ->
        ArtistRuleDialog(r, { editing = null }) { name, key ->
            ArtistThemes.put(ctx, r, name, key)
            editing = null
        }
    }
}

/** Артист (вписывается руками) и тема (из всех, что есть в плеере). */
@Composable
private fun ArtistRuleDialog(initial: ArtistRule?, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    val ctx = LocalContext.current
    ThemeStore.ensureLoaded(ctx)
    var name by remember { mutableStateOf(initial?.artist ?: "") }
    var key by remember { mutableStateOf(initial?.themeKey) }
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (initial == null) {
            delay(200)
            try { fr.requestFocus() } catch (_: Exception) {}
        }
    }
    NeuDialog(onDismiss) {
        Text(if (initial == null) "Новый артист" else "Артист и тема", color = Neu.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier.fillMaxWidth().height(48.dp).neuInset(24.dp).padding(horizontal = 18.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (name.isEmpty()) Text("Артист, например Gesaffelstein", color = Neu.textFaint, fontSize = 14.sp)
            BasicTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                textStyle = TextStyle(color = Neu.text, fontSize = 15.sp, fontFamily = Look.body),
                cursorBrush = SolidColor(Neu.text),
                modifier = Modifier.fillMaxWidth().focusRequester(fr)
            )
        }
        Spacer(Modifier.height(14.dp))
        Text("ТЕМА", color = Neu.textFaint, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        Column(Modifier.fillMaxWidth().heightIn(max = 280.dp).verticalScroll(rememberScrollState())) {
            (Colorways.all + ThemeStore.custom).forEach { c ->
                ChoiceRow(c.key == key, { key = c.key }) {
                    Text(c.label, Modifier.weight(1f), color = Neu.text, fontSize = 15.sp, maxLines = 1)
                    Swatch(c)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Отмена", color = Neu.textDim, fontSize = 14.sp,
                modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable { onDismiss() }.padding(horizontal = 14.dp, vertical = 10.dp)
            )
            Spacer(Modifier.width(10.dp))
            NeuPrimaryButton("Сохранить") {
                val k = key
                if (name.isNotBlank() && k != null) onSave(name.trim(), k)
            }
        }
    }
}
