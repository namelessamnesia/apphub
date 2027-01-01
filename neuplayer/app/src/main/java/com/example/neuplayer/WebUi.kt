package com.example.neuplayer

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Открыть страницу трека в браузере или приложении сервиса (так же указывается источник и автор). */
fun openInBrowser(ctx: Context, url: String) {
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        Toast.makeText(ctx, "Нечем открыть ссылку", Toast.LENGTH_SHORT).show()
    }
}

/** Состояние экрана «Онлайн». Живёт в `App`, поэтому запрос и результаты не пропадают, если закрыть экран и вернуться. */
class WebNav {
    var query by mutableStateOf("")
    var src by mutableStateOf(WebSource.SOUNDCLOUD)
    var results by mutableStateOf<List<WebTrack>>(emptyList())
    var hasMore by mutableStateOf(false)
    var loading by mutableStateOf(false)
    var loadingMore by mutableStateOf(false)
    var error by mutableStateOf("")
    /** Для какого запроса (и сервиса) показаны результаты; пусто — результатов нет или их надо обновить. */
    var shownFor by mutableStateOf("")
    var search: WebSearch? = null
}

@Composable
private fun WebChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .then(if (selected) Modifier.neuRaised(corner = 16.dp, depth = 3.dp) else Modifier.neuInset(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (selected) Neu.text else Neu.textFaint,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
internal fun WebRow(
    w: WebTrack,
    playing: Boolean,
    onClick: () -> Unit,
    onNext: () -> Unit,
    onLast: () -> Unit,
    onOpen: () -> Unit,
    onTracks: () -> Unit,
    onRemove: (() -> Unit)? = null,
    /** Трек уже лежит на устройстве: играет файлом, качать не нужно. */
    local: Boolean = false,
    onDownload: (() -> Unit)? = null,
    onVariant: (() -> Unit)? = null,
    /** Избранное онлайн: в избранном ли трек и как переключить (null — пункта нет). */
    fav: Boolean = false,
    onFav: (() -> Unit)? = null,
    /** Переставить трек в плейлисте: "top", "up", "down", "bottom" (null — пункта нет). */
    onMove: ((String) -> Unit)? = null
) {
    var menu by remember { mutableStateOf(false) }
    var moveMenu by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 3.dp)
            .then(if (playing) Modifier.neuInset(18.dp) else Modifier)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(start = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(54.dp).neuRaised(corner = 16.dp, depth = 4.dp)) {
            RemoteImage(
                w.artUrl,
                Modifier.padding(3.dp).fillMaxSize().clip(RoundedCornerShape(13.dp)),
                Icons.Rounded.MusicNote,
                if (w.artUrl.isBlank()) radioCover(w.title) else null
            )
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(
                w.title,
                color = Neu.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val sub = listOf(
                if (w.isAlbum) "Альбом" else "", w.artist, if (w.durationMs > 0) fmt(w.durationMs) else "",
                if (local) "на устройстве" else if (w.isLocalOnly) "файл не найден" else ""
            ).filter { it.isNotEmpty() }.joinToString(" · ")
            Text(sub, color = Neu.textDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Rounded.MoreVert, null, tint = Neu.textFaint, modifier = Modifier.size(18.dp))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false; moveMenu = false }) {
              if (moveMenu && onMove != null) {
                DropdownMenuItem(text = { Text("В начало") }, onClick = { menu = false; moveMenu = false; onMove("top") })
                DropdownMenuItem(text = { Text("Выше") }, onClick = { menu = false; moveMenu = false; onMove("up") })
                DropdownMenuItem(text = { Text("Ниже") }, onClick = { menu = false; moveMenu = false; onMove("down") })
                DropdownMenuItem(text = { Text("В конец") }, onClick = { menu = false; moveMenu = false; onMove("bottom") })
              } else {
                if (w.isAlbum) {
                    DropdownMenuItem(text = { Text("Показать треки") }, onClick = { menu = false; onTracks() })
                } else {
                    DropdownMenuItem(text = { Text("Играть следующим") }, onClick = { menu = false; onNext() })
                    DropdownMenuItem(text = { Text("В конец очереди") }, onClick = { menu = false; onLast() })
                }
                if (onDownload != null && !w.isAlbum && !local && !w.isLocalOnly) {
                    DropdownMenuItem(text = { Text("Скачать") }, onClick = { menu = false; onDownload() })
                }
                if (onVariant != null && !w.isAlbum) {
                    DropdownMenuItem(text = { Text("Другой вариант…") }, onClick = { menu = false; onVariant() })
                }
                if (w.url.isNotBlank()) {
                    DropdownMenuItem(text = { Text("Открыть в ${w.sourceName}") }, onClick = { menu = false; onOpen() })
                }
                if (onFav != null && !w.isAlbum && w.url.isNotBlank()) {
                    DropdownMenuItem(text = { Text(if (fav) "Убрать из избранного" else "В избранное") }, onClick = { menu = false; onFav() })
                }
                if (onMove != null) {
                    // «Переместить…» открывает те же пункты меню, но про порядок
                    DropdownMenuItem(text = { Text("Переместить…") }, onClick = { moveMenu = true })
                }
                if (onRemove != null) {
                    DropdownMenuItem(text = { Text("Убрать из плейлиста") }, onClick = { menu = false; onRemove() })
                }
              }
            }
        }
    }
}

@Composable
private fun WebNote(text: String) {
    Box(Modifier.fillMaxSize().padding(horizontal = 40.dp), contentAlignment = Alignment.Center) {
        Text(text, color = Neu.textFaint, fontSize = 14.sp, textAlign = TextAlign.Center)
    }
}

/** Экран «Онлайн»: поиск по SoundCloud, Audius, Bandcamp и YouTube (или вставленная ссылка на трек, плейлист или альбом) и воспроизведение прямо в плеере. */
@Composable
fun WebScreen(c: PlayerController, nav: WebNav, onClose: () -> Unit, onOpenPlayer: () -> Unit) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var retry by remember { mutableIntStateOf(0) }
    val chipScroll = rememberScrollState()

    LaunchedEffect(nav.query, nav.src, retry) {
        val q = nav.query.trim()
        if (q.isEmpty() && nav.src != WebSource.AUDIUS) {
            nav.results = emptyList()
            nav.hasMore = false
            nav.error = ""
            nav.loading = false
            nav.search = null
            nav.shownFor = ""
            return@LaunchedEffect
        }
        val sig = q + "|" + nav.src.name
        if (sig == nav.shownFor && nav.error.isEmpty()) return@LaunchedEffect // экран открыт заново: результаты уже есть
        delay(if (WebMusic.isLink(q)) 250 else 650) // не ищем на каждую букву
        nav.loading = true
        nav.error = ""
        try {
            if (WebMusic.isLink(q)) {
                nav.search = null
                nav.results = WebMusic.fromLink(q)
                nav.hasMore = false
            } else {
                val s = WebSearch(nav.src, q)
                nav.results = s.first()
                nav.search = s
                nav.hasMore = s.hasMore
            }
            nav.shownFor = sig
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            nav.error = e.message ?: "Не удалось загрузить"
            nav.results = emptyList()
            nav.hasMore = false
            nav.shownFor = ""
        } finally {
            nav.loading = false
        }
    }

    val playingUrl = c.web?.url

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        TopBar("ОНЛАЙН", onClose)
        SearchField(nav.query, hint = "Название или ссылка", autoFocus = nav.query.isEmpty()) { nav.query = it }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(chipScroll).padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            WebChip("SoundCloud", nav.src == WebSource.SOUNDCLOUD) {
                if (nav.src != WebSource.SOUNDCLOUD) {
                    nav.src = WebSource.SOUNDCLOUD; nav.results = emptyList(); nav.shownFor = ""; nav.error = ""
                }
            }
            WebChip("Audius", nav.src == WebSource.AUDIUS) {
                if (nav.src != WebSource.AUDIUS) {
                    nav.src = WebSource.AUDIUS; nav.results = emptyList(); nav.shownFor = ""; nav.error = ""
                }
            }
            WebChip("Bandcamp", nav.src == WebSource.BANDCAMP) {
                if (nav.src != WebSource.BANDCAMP) {
                    nav.src = WebSource.BANDCAMP; nav.results = emptyList(); nav.shownFor = ""; nav.error = ""
                }
            }
            WebChip("YouTube β", nav.src == WebSource.YOUTUBE) {
                if (nav.src != WebSource.YOUTUBE) {
                    nav.src = WebSource.YOUTUBE; nav.results = emptyList(); nav.shownFor = ""; nav.error = ""
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                nav.query.isBlank() && nav.src != WebSource.AUDIUS ->
                    Column(
                        Modifier.fillMaxSize().padding(horizontal = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            "Введи название трека или исполнителя.\nМожно вставить ссылку на трек, плейлист или альбом SoundCloud, Bandcamp и YouTube — они откроются здесь же.",
                            color = Neu.textFaint, fontSize = 14.sp, textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(16.dp))
                        Box(
                            Modifier
                                .neuRaised(corner = 18.dp, depth = 5.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { clipboard.getText()?.text?.let { nav.query = it.trim() } }
                                .padding(horizontal = 22.dp, vertical = 12.dp)
                        ) {
                            Text("Вставить из буфера", color = Neu.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                nav.loading && nav.results.isEmpty() -> WebNote("Ищу…")
                nav.error.isNotEmpty() ->
                    Column(
                        Modifier.fillMaxSize().padding(horizontal = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(nav.error, color = Neu.textFaint, fontSize = 14.sp, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(16.dp))
                        Box(
                            Modifier
                                .neuRaised(corner = 18.dp, depth = 5.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { nav.shownFor = ""; nav.error = ""; retry++ }
                                .padding(horizontal = 22.dp, vertical = 12.dp)
                        ) {
                            Text("Повторить", color = Neu.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                nav.results.isEmpty() -> WebNote("Ничего не найдено")
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                    itemsIndexed(nav.results, key = { _, w -> w.url }) { _, w ->
                        val loc = c.localFor(w)
                        val playing = w.url == playingUrl || (loc != null && loc.id == c.currentId)
                        WebRow(
                            w = w,
                            playing = playing,
                            local = loc != null,
                            fav = c.webLists.isFavorite(w),
                            onFav = { c.webLists.toggleFavorite(w) },
                            onDownload = { c.downloadWeb(w) },
                            onClick = {
                                if (w.isAlbum) {
                                    // альбом Bandcamp: достаём треки и играем с первого
                                    scope.launch {
                                        try {
                                            c.playWeb(WebMusic.fromLink(w.url), 0)
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (e: Exception) {
                                            Toast.makeText(ctx, e.message ?: "Не удалось открыть альбом", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                } else if (playing) {
                                    onOpenPlayer()
                                } else {
                                    val list = nav.results.filter { !it.isAlbum }
                                    c.playWeb(list, list.indexOfFirst { it.url == w.url }.coerceAtLeast(0))
                                }
                            },
                            onNext = { c.enqueueWeb(w, true) },
                            onLast = { c.enqueueWeb(w, false) },
                            onOpen = { openInBrowser(ctx, w.url) },
                            onTracks = { nav.query = w.url }
                        )
                    }
                    item {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (nav.hasMore) {
                                Box(
                                    Modifier
                                        .neuRaised(corner = 18.dp, depth = 5.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .clickable(enabled = !nav.loadingMore) {
                                            val s = nav.search ?: return@clickable
                                            nav.loadingMore = true
                                            scope.launch {
                                                try {
                                                    nav.results = nav.results + s.more()
                                                } catch (e: CancellationException) {
                                                    throw e
                                                } catch (e: Exception) {
                                                    Toast.makeText(ctx, e.message ?: "Не удалось загрузить", Toast.LENGTH_SHORT).show()
                                                } finally {
                                                    nav.hasMore = s.hasMore
                                                    nav.loadingMore = false
                                                }
                                            }
                                        }
                                        .padding(horizontal = 22.dp, vertical = 12.dp)
                                ) {
                                    Text(
                                        if (nav.loadingMore) "Загружаю…" else "Показать ещё",
                                        color = Neu.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Spacer(Modifier.height(12.dp))
                            }
                            Text(
                                "Треки и обложки принадлежат авторам и сервисам-источникам. Страницу трека можно открыть из меню ⋮.",
                                color = Neu.textFaint, fontSize = 11.sp, textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}
