package dev.k3be.restv.ui.vod

import androidx.compose.foundation.verticalScroll

import dev.k3be.restv.ui.components.backKey

import dev.k3be.restv.ui.components.cardFocus

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import dev.k3be.restv.PlayItem
import dev.k3be.restv.RestvApp
import dev.k3be.restv.Session
import dev.k3be.restv.data.Episode
import dev.k3be.restv.data.MovieInfo
import dev.k3be.restv.data.Naming
import dev.k3be.restv.data.MediaSpec
import dev.k3be.restv.data.MediaSpecs
import dev.k3be.restv.data.VodNaming
import dev.k3be.restv.data.SeriesInfo
import dev.k3be.restv.data.db.MovieEntity
import dev.k3be.restv.data.db.SeriesEntity
import dev.k3be.restv.data.db.WatchEntity
import dev.k3be.restv.data.db.WishEntity
import dev.k3be.restv.ui.components.Badge
import dev.k3be.restv.ui.components.BadgeKind
import dev.k3be.restv.ui.components.Icons
import dev.k3be.restv.ui.components.ProgressBar
import dev.k3be.restv.ui.components.TvButton
import dev.k3be.restv.ui.components.Txt
import dev.k3be.restv.ui.components.focusGlow
import dev.k3be.restv.ui.components.glass
import dev.k3be.restv.ui.components.remoteClickable
import dev.k3be.restv.ui.theme.C
import dev.k3be.restv.ui.theme.S
import dev.k3be.restv.ui.theme.T
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

/** The title's logo when there is one, otherwise its name in large type. */
@Composable
fun TitleOrLogo(title: String, logo: String?, height: androidx.compose.ui.unit.Dp = 96.dp) {
    LogoOrTitle(logo, title, height, 0.8f, T.displayXl)
}

// ---------------------------------------------------------------- Versions

/** One copy of a title in the picker: "English" / "EN · 4K · MKV · Netflix Movies". */
data class VersionOption(val id: Long, val title: String, val detail: String)

/** "EN · 4K", "AR SUBS · 1080p", "Netflix · HD": short enough for a chip. */
fun chipLabel(raw: String, categoryName: String?, quality: Int): String {
    val src = VodNaming.source(raw, categoryName)
        ?: categoryName?.let { Naming.split(it).name.trim() }?.takeIf { it.isNotBlank() }?.take(14) ?: "Standard"
    val q = Naming.qualityLabel(quality)
    return if (q != null) "$src · $q" else src
}

/** " · DV · Atmos" for a chip: only what sets a copy apart. */
fun chipExtras(sp: MediaSpec): String =
    listOfNotNull(sp.hdr?.let { if (it == "Dolby Vision") "DV" else it }, if (sp.atmos) "Atmos" else null, if (sp.english == true && sp.multiAudio) "EN audio" else null)
        .joinToString("") { " · $it" }

fun movieSpec(v: MovieEntity, cats: Map<String, String>, probes: Map<Long, dev.k3be.restv.data.Probe?>): MediaSpec =
    MediaSpecs.merge(MediaSpecs.fromName(v.rawName, cats[v.categoryId], v.quality), probes[v.streamId])

/** The copy worth playing: best picture and sound, then the usual language order. */
fun bestMovieVersion(versions: List<MovieEntity>, cats: Map<String, String>, probes: Map<Long, dev.k3be.restv.data.Probe?>): MovieEntity {
    val top = versions.maxOf { movieSpec(it, cats, probes).score }
    return VodNaming.pickVersion(versions.filter { movieSpec(it, cats, probes).score == top }, { VodNaming.source(it.rawName, cats[it.categoryId]) }, { it.quality })
}

/** The versions of a title as a row of glass chips; the one that plays is white-edged with a check. */
@Composable
fun VersionChips(options: List<VersionOption>, current: Long, onPick: (VersionOption) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Txt("VERSION", T.section)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(vertical = 4.dp, horizontal = 2.dp)) {
            items(options.size, key = { options[it].id }) { i ->
                val o = options[i]
                val source = remember { MutableInteractionSource() }
                val focused by source.collectIsFocusedAsState()
                val selected = o.id == current
                val scale by androidx.compose.animation.core.animateFloatAsState(if (focused) 1.05f else 1f, dev.k3be.restv.ui.theme.M.focus(), label = "chip")
                val shape = RoundedCornerShape(50)
                Row(
                    Modifier
                        .graphicsLayer { scaleX = scale; scaleY = scale }
                        .height(34.dp)
                        .then(
                            when {
                                focused -> Modifier.clip(shape).background(C.focus, shape)
                                selected -> Modifier.glass(shape, 1.4f, dev.k3be.restv.ui.components.Glass.Regular).border(1.5.dp, C.ink.copy(alpha = 0.85f), shape)
                                else -> Modifier.glass(shape, 1f, dev.k3be.restv.ui.components.Glass.Thin)
                            }
                        )
                        .remoteClickable(source, { onPick(o) })
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val fg = if (focused) C.focusInk else if (selected) C.ink else C.inkMuted
                    if (selected) dev.k3be.restv.ui.components.Icon(Icons.check, fg, 14.dp)
                    Txt(o.title, T.label, color = fg)
                }
            }
        }
    }
}

/** "Arabic subtitles", or the provider category ("Netflix Movies") when the name has no language tag. */
fun versionTitle(raw: String, categoryName: String?): String =
    VodNaming.source(raw, categoryName)?.let(VodNaming::sourceDescription)
        ?: categoryName?.let { Naming.split(it).name.trim() }?.takeIf { it.isNotBlank() }
        ?: "Standard"

fun versionDetail(raw: String, quality: Int, ext: String?, categoryName: String?): String =
    listOfNotNull(VodNaming.source(raw, categoryName), Naming.qualityLabel(quality) ?: "SD", ext?.uppercase(), categoryName?.let { Naming.split(it).name.trim() })
        .distinct().joinToString("  ·  ")

/** A calm list on the right: pick the language/quality copy once, it stays picked for this title. */
@Composable
fun VersionPicker(options: List<VersionOption>, current: Long, onPick: (VersionOption) -> Unit, onClose: () -> Unit, modifier: Modifier) {
    androidx.activity.compose.BackHandler { onClose() }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
    Column(
        modifier.backKey(onClose).padding(16.dp).width(420.dp).fillMaxHeight().background(C.bg000.copy(alpha = 0.6f), RoundedCornerShape(S.radiusLg)).glass(RoundedCornerShape(S.radiusLg), 1.4f)
            .padding(start = S.s6, end = S.safeX, top = S.safeY + 8.dp, bottom = S.safeY),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Txt("Choose a version", T.titleLg)
        Txt("Language and picture quality. Your choice is remembered for this title.", T.caption, color = C.inkFaint, maxLines = 2)
        androidx.compose.foundation.lazy.LazyColumn(Modifier.padding(top = S.s3), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(options.size) { k ->
                val o = options[k]
                val selected = o.id == current
                dev.k3be.restv.ui.components.FocusRow(
                    modifier = if (selected || (k == 0 && options.none { it.id == current })) Modifier.focusRequester(first) else Modifier,
                    selected = selected,
                    height = 62.dp,
                    onClick = { onPick(o) },
                ) { _ ->
                    Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Txt(if (selected) "✓" else " ", T.title, color = C.accent, modifier = Modifier.width(18.dp))
                        Column {
                            Txt(o.title, T.title)
                            Txt(o.detail, T.caption, color = C.inkMuted)
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Movie

@Composable
fun MovieDetailScreen(
    session: Session,
    id: Long,
    onOpen: (VodCard) -> Unit = {},
    onPlay: (List<PlayItem>, Int, Boolean) -> Unit,
) {
    val app = LocalContext.current.applicationContext as RestvApp
    val scope = rememberCoroutineScope()
    val accountId = session.viewer
    val loginId = session.login.id
    var movie by remember { mutableStateOf<MovieEntity?>(null) }
    var versions by remember { mutableStateOf<List<MovieEntity>>(emptyList()) }
    var chosen by remember { mutableStateOf(id) }
    /** True once you picked a version (now or before): the app then never switches it for you. */
    var userPicked by remember { mutableStateOf(false) }
    /** The provider's file analysis of each version, as it arrives. */
    var probes by remember { mutableStateOf<Map<Long, dev.k3be.restv.data.Probe?>>(emptyMap()) }
    var info by remember { mutableStateOf<MovieInfo?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var cats by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var picking by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(toast) { if (toast != null) { kotlinx.coroutines.delay(2_500); toast = null } }
    LaunchedEffect(id) {
        val m = app.db.vod().movie(loginId, id) ?: return@LaunchedEffect
        cats = app.db.vod().categories(loginId, "movie").associate { it.categoryId to it.rawName }
        versions = app.db.vod().movieVersions(loginId, m.titleKey)
            .filter { it.year == null || m.year == null || it.year == m.year }
            .sortedWith(compareByDescending<MovieEntity> { it.quality }.thenBy { it.streamId })
        // The version picked last time wins over whichever copy the poster pointed at.
        val saved = app.prefs.chosenVersion("movie", m.titleKey)?.takeIf { c -> versions.any { it.streamId == c } }
        userPicked = saved != null
        chosen = saved ?: bestMovieVersion(versions.ifEmpty { listOf(m) }, cats, emptyMap()).streamId
        movie = m
    }
    // Read what the provider knows about each copy's picture and sound, then (unless you chose
    // one yourself) play the best: 4K HDR with English sound beats 4K SDR, any English beats none.
    LaunchedEffect(versions) {
        if (versions.size < 2) return@LaunchedEffect
        val found = kotlinx.coroutines.coroutineScope {
            versions.take(8).map { v ->
                async { v.streamId to runCatching { app.vod.movieInfo(session.login, v.streamId).probe }.getOrNull() }
            }.map { it.await() }.toMap()
        }
        probes = found
        if (!userPicked) chosen = bestMovieVersion(versions, cats, found).streamId
    }
    LaunchedEffect(chosen) {
        info = null
        error = null
        info = runCatching { app.vod.movieInfo(session.login, chosen) }.onFailure { error = it.message }.getOrNull()
    }
    val watch by remember(chosen) { app.db.watch().observe(accountId, loginId, "movie", chosen) }.collectAsState(null)
    val wish by remember { app.db.wish().observe(accountId, loginId) }.collectAsState(emptyList<WishEntity>())
    val inList = wish.any { it.kind == "movie" && it.itemId == id }
    val primary = remember { FocusRequester() }
    LaunchedEffect(movie) { if (movie != null) runCatching { primary.requestFocus() } }

    val m = movie ?: return
    val current = versions.firstOrNull { it.streamId == chosen } ?: m
    fun spec(v: MovieEntity) = movieSpec(v, cats, probes)
    // Best first, so the row reads from the copy worth watching.
    val ranked = versions.sortedByDescending { spec(it).score }
    val i = info
    fun play(fromStart: Boolean) {
        app.prefs.setChosenVersion("movie", m.titleKey, current.streamId)
        onPlay(
            listOf(PlayItem("movie", current.streamId, 0, 0, 0, i?.title ?: m.name,
                listOfNotNull(VodNaming.source(current.rawName)?.let(VodNaming::sourceDescription), Naming.qualityLabel(current.quality), m.year?.toString(), i?.genre)
                    .joinToString(" · ").ifBlank { null },
                i?.backdrop ?: m.poster, i?.ext ?: current.ext, i?.durationMs ?: 0)),
            0, fromStart,
        )
    }

    val details = rememberTitleDetails("movie", i?.title ?: m.name, i?.year ?: m.year, i?.tmdbId)
    val similar = rememberSimilar(loginId, "movie", m.titleKey, details)
    val scroll = androidx.compose.foundation.rememberScrollState()
    Box(Modifier.fillMaxSize()) {
        val art = rememberArt(VodCard("movie", current.streamId, m.name, m.year, m.poster))
        DetailBackdrop(art?.backdrop ?: i?.backdrop ?: m.poster)
        // The picture dims as you scroll down to the cast and details.
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = (scroll.value / 500f).coerceIn(0f, 0.82f) }.background(C.bg000))
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val pageH = maxHeight
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
        Row(Modifier.fillMaxWidth().height(pageH - 70.dp).padding(start = S.safeX, end = S.safeX, top = 64.dp), horizontalArrangement = Arrangement.spacedBy(S.s6)) {
            Column(Modifier.width(600.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TitleOrLogo(i?.title ?: m.name, art?.logo)
                Row(horizontalArrangement = Arrangement.spacedBy(S.s2), verticalAlignment = Alignment.CenterVertically) {
                    val meta = listOfNotNull(
                        (i?.year ?: m.year)?.toString(),
                        i?.durationMs?.takeIf { it > 0 }?.let(::duration),
                        i?.genre?.split(',')?.take(3)?.joinToString(", ") { it.trim() },
                        (i?.rating ?: m.rating)?.let { "★ %.1f".format(it) },
                    )
                    Txt(meta.joinToString("  ·  "), T.label, color = C.inkMuted)
                }
                // What this copy is: 4K · Dolby Vision · Atmos · English audio.
                val tags = spec(current).let { sp -> MediaSpecs.merge(sp, i?.probe.takeIf { probes[current.streamId] == null }) }.tags()
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    tags.forEach { t ->
                        val strong = t == "4K" || t == "Atmos" || t.startsWith("HDR") || t == "Dolby Vision" || t == "HLG"
                        Badge(t, if (strong) BadgeKind.Uhd else BadgeKind.Outline)
                    }
                }
                Txt(i?.plot ?: if (error != null) "Couldn't load the details: $error" else "", T.bodyLg, color = C.inkMuted, maxLines = 3)
                details?.tagline?.let { Txt(it, T.caption, color = C.inkFaint, maxLines = 1) }
                val w = watch
                val started = w != null && w.positionMs > 30_000 && !w.finished
                if (started && w != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(S.s3)) {
                        ProgressBar(w.fraction, Modifier.width(220.dp))
                        Txt(left(w) ?: "", T.caption, color = C.inkMuted)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(S.s2)) {
                    TvButton(if (started) "Resume" else if (w?.finished == true) "Play again" else "Play", primary = true, icon = Icons.play, modifier = Modifier.focusRequester(primary)) { play(fromStart = !started) }
                    if (started) TvButton("Start over", icon = Icons.history) { play(fromStart = true) }
                    TvButton(if (inList) "In My List" else "My List", icon = if (inList) Icons.check else Icons.star) {
                        scope.launch {
                            if (inList) app.db.wish().remove(accountId, loginId, "movie", id)
                            else app.db.wish().add(WishEntity(accountId, loginId, "movie", id, System.currentTimeMillis()))
                        }
                    }
                }
                // The copy that plays: one press on a chip switches language or quality.
                if (versions.size > 1) VersionChips(
                    ranked.map { v ->
                        val sp = spec(v)
                        VersionOption(v.streamId, chipLabel(v.rawName, cats[v.categoryId], sp.quality) + chipExtras(sp),
                            versionDetail(v.rawName, sp.quality, v.ext, cats[v.categoryId]))
                    },
                    current = current.streamId,
                ) { o ->
                    userPicked = true
                    chosen = o.id
                    app.prefs.setChosenVersion("movie", m.titleKey, o.id)
                    toast = "Now playing: ${o.detail}"
                } else {
                    val cat = cats[current.categoryId]
                    Txt("${versionTitle(current.rawName, cat)}  ·  ${Naming.qualityLabel(current.quality) ?: "SD"}", T.label, color = C.inkMuted)
                }
            }
        }
        DetailExtras(
            details = details,
            providerCast = i?.cast,
            facts = detailFacts(details, "movie", i?.genre, i?.director, i?.durationMs, i?.rating ?: m.rating, i?.year ?: m.year),
            similar = similar,
            onOpen = onOpen,
        )
        }
        }
        if (picking) VersionPicker(
            options = ranked.map { v -> VersionOption(v.streamId, versionTitle(v.rawName, cats[v.categoryId]), spec(v).tags().joinToString("  ·  ") + (v.ext?.let { "  ·  ${it.uppercase()}" } ?: "")) },
            current = chosen,
            onPick = { o ->
                userPicked = true
                chosen = o.id
                app.prefs.setChosenVersion("movie", m.titleKey, o.id)
                picking = false
                toast = "Now playing: ${o.title}"
            },
            onClose = { picking = false },
            modifier = Modifier.align(Alignment.CenterEnd),
        )
        toast?.let { dev.k3be.restv.ui.components.Toast(it, Modifier.align(Alignment.BottomCenter).padding(bottom = S.safeY)) }
    }
}

// ---------------------------------------------------------------- Series

@Composable
fun SeriesDetailScreen(
    session: Session,
    id: Long,
    onOpen: (VodCard) -> Unit = {},
    onPlay: (List<PlayItem>, Int, Boolean) -> Unit,
) {
    // The version picked last time opens directly; switching versions happens on this page.
    val app = LocalContext.current.applicationContext as RestvApp
    var current by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(id) {
        val s = app.db.vod().series(session.login.id, id)
        current = s?.let { app.prefs.chosenVersion("series", it.titleKey) }
            ?.takeIf { c -> app.db.vod().seriesByKeys(session.login.id, listOf(s.titleKey)).any { it.seriesId == c } } ?: id
    }
    val c = current ?: return
    androidx.compose.runtime.key(c) { SeriesDetailBody(session, c, { current = it }, onOpen, onPlay) }
}

@Composable
private fun SeriesDetailBody(
    session: Session,
    id: Long,
    onSwitch: (Long) -> Unit,
    onOpen: (VodCard) -> Unit,
    onPlay: (List<PlayItem>, Int, Boolean) -> Unit,
) {
    val app = LocalContext.current.applicationContext as RestvApp
    val scope = rememberCoroutineScope()
    val accountId = session.viewer
    val loginId = session.login.id
    var series by remember { mutableStateOf<SeriesEntity?>(null) }
    var info by remember { mutableStateOf<SeriesInfo?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var versions by remember { mutableStateOf<List<SeriesEntity>>(emptyList()) }
    var cats by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var picking by remember { mutableStateOf(false) }
    LaunchedEffect(id) {
        cats = app.db.vod().categories(loginId, "series").associate { it.categoryId to it.rawName }
        series = app.db.vod().series(loginId, id)
        series?.let { s0 ->
            versions = app.db.vod().seriesByKeys(loginId, listOf(s0.titleKey))
                .filter { it.year == null || s0.year == null || kotlin.math.abs(it.year - s0.year) <= 1 }
                .sortedByDescending { it.seriesId == id }
        }
        info = runCatching { app.vod.seriesInfo(session.login, id) }.onFailure { error = it.message }.getOrNull()
    }
    // Null until the database has answered: the season isn't chosen before we know what you watched.
    val watchedOrNull by remember { app.db.watch().observeSeries(accountId, loginId, id) }.collectAsState<List<WatchEntity>, List<WatchEntity>?>(null)
    val watched = watchedOrNull.orEmpty()
    val byEpisode = watched.associateBy { it.itemId }
    val wish by remember { app.db.wish().observe(accountId, loginId) }.collectAsState(emptyList<WishEntity>())
    val inList = wish.any { it.kind == "series" && it.itemId == id }

    val s = series
    val i = info
    val all: List<Episode> = i?.seasons?.flatMap { it.episodes }.orEmpty()
    // Where to pick up: the last episode touched, or the one after it when that one is finished.
    val last = watched.maxByOrNull { it.updatedAt }
    val resumeIndex = last?.let { w ->
        val k = all.indexOfFirst { it.id == w.itemId }
        when {
            k < 0 -> 0
            w.finished && k + 1 < all.size -> k + 1
            else -> k
        }
    } ?: 0
    val resumeEp = all.getOrNull(resumeIndex)
    var season by remember { mutableIntStateOf(-1) }
    // Coming back from the player: open on that season with the episode you're on in focus.
    val cameBack = remember { app.vod.lastPlayedSeries == id }
    val ready = i != null && watchedOrNull != null
    LaunchedEffect(ready) { if (ready && season == -1) season = resumeEp?.season ?: i!!.seasons.firstOrNull()?.number ?: 1 }
    var focusedEp by remember { mutableStateOf<Episode?>(null) }
    val primary = remember { FocusRequester() }
    LaunchedEffect(ready) { if (ready && !cameBack) runCatching { primary.requestFocus() } }

    val title = i?.title ?: s?.name ?: ""
    fun queue(): List<PlayItem> = all.map { e ->
        PlayItem("episode", e.id, id, e.season, e.number, title,
            listOfNotNull("S${e.season}:E${e.number} · ${e.title}", s?.let { VodNaming.source(it.rawName) }?.let(VodNaming::sourceDescription)).joinToString(" · "),
            e.image ?: i?.backdrop ?: s?.backdrop ?: s?.poster, e.ext, e.durationMs)
    }
    fun play(index: Int) {
        val e = all.getOrNull(index) ?: return
        app.vod.lastPlayedSeries = id
        s?.let { app.prefs.setChosenVersion("series", it.titleKey, id) }
        val w = byEpisode[e.id]
        onPlay(queue(), index, w == null || w.finished)
    }

    val details = rememberTitleDetails("series", title.ifBlank { null }, i?.year ?: s?.year, i?.tmdbId)
    val similar = rememberSimilar(loginId, "series", s?.titleKey, details)
    val scroll = androidx.compose.foundation.rememberScrollState()
    Box(Modifier.fillMaxSize()) {
        val art = s?.let { rememberArt(VodCard("series", it.seriesId, it.name, it.year, it.poster, backdrop = it.backdrop)) }
        DetailBackdrop(art?.backdrop ?: i?.backdrop ?: s?.backdrop ?: s?.poster)
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = (scroll.value / 500f).coerceIn(0f, 0.82f) }.background(C.bg000))
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(top = S.safeY + 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.padding(start = S.safeX).width(600.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TitleOrLogo(title, art?.logo, height = 76.dp)
                val meta = listOfNotNull(
                    (i?.year ?: s?.year)?.toString(),
                    i?.seasons?.size?.let { "$it season${if (it == 1) "" else "s"}" },
                    (i?.genre ?: s?.genre)?.split(',')?.take(3)?.joinToString(", ") { it.trim() },
                    (i?.rating ?: s?.rating)?.let { "★ %.1f".format(it) },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Txt(meta.joinToString("  ·  "), T.label, color = C.accent)
                    s?.let { Badge(versionTitle(it.rawName, cats[it.categoryId]), BadgeKind.Plain) }
                }
                Txt(i?.plot ?: s?.plot ?: if (error != null) "Couldn't load the episodes: $error" else "Loading…", T.body, color = C.inkMuted, maxLines = 3)
            }
            Row(Modifier.padding(start = S.safeX), horizontalArrangement = Arrangement.spacedBy(S.s2)) {
                val w = resumeEp?.let { byEpisode[it.id] }
                val label = when {
                    resumeEp == null -> "Play"
                    w != null && !w.finished -> "Resume S${resumeEp.season}:E${resumeEp.number}" + (left(w)?.let { " · $it" } ?: "")
                    last != null -> "Next  S${resumeEp.season}:E${resumeEp.number}"
                    else -> "Play  S${resumeEp.season}:E${resumeEp.number}"
                }
                TvButton(label, primary = true, icon = Icons.play, enabled = resumeEp != null, modifier = Modifier.focusRequester(primary)) { play(resumeIndex) }
                TvButton(if (inList) "In My List" else "My List", icon = if (inList) Icons.check else Icons.star) {
                    scope.launch {
                        if (inList) app.db.wish().remove(accountId, loginId, "series", id)
                        else app.db.wish().add(WishEntity(accountId, loginId, "series", id, System.currentTimeMillis()))
                    }
                }
            }
            // Other versions of this show (EN, AR, AR SUBS…): one press switches.
            if (versions.size > 1) Box(Modifier.padding(start = S.safeX)) {
                VersionChips(
                    versions.sortedByDescending { MediaSpecs.fromName(it.rawName, cats[it.categoryId], Naming.quality(it.rawName)).score }.map { v ->
                        val sp = MediaSpecs.fromName(v.rawName, cats[v.categoryId], Naming.quality(v.rawName))
                        VersionOption(v.seriesId, chipLabel(v.rawName, cats[v.categoryId], sp.quality) + chipExtras(sp), versionTitle(v.rawName, cats[v.categoryId]))
                    },
                    current = id,
                ) { o ->
                    s?.let { app.prefs.setChosenVersion("series", it.titleKey, o.id) }
                    if (o.id != id) onSwitch(o.id)
                }
            }
            if (i != null && i.seasons.isNotEmpty()) {
                Row(Modifier.padding(start = S.safeX, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Txt("Seasons", T.title)
                    Txt("   OK to switch season", T.caption, color = C.inkFaint)
                }
                LazyRow(contentPadding = PaddingValues(horizontal = S.safeX, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(i.seasons.size) { k ->
                        val se = i.seasons[k]
                        val done = se.episodes.count { byEpisode[it.id]?.finished == true }
                        SeasonPosterCard(
                            name = se.name,
                            poster = details?.seasonPosters?.get(se.number) ?: s?.poster,
                            selected = se.number == season,
                            done = done,
                            total = se.episodes.size,
                            onSelect = { season = se.number },
                        )
                    }
                }
                val meta = rememberSeasonMeta(details?.id, season)
                val eps = i.seasons.firstOrNull { it.number == season }?.episodes ?: i.seasons.first().episodes
                val rowState = rememberLazyListState()
                LaunchedEffect(season, resumeEp?.id) {
                    val k = eps.indexOfFirst { it.id == resumeEp?.id }
                    rowState.scrollToItem(if (k > 0) k else 0)
                }
                var focusDone by remember { mutableStateOf(!cameBack) }
                LazyRow(
                    state = rowState,
                    contentPadding = PaddingValues(horizontal = S.safeX),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(eps.size, key = { eps[it].id }) { k ->
                        val e = eps[k]
                        val em = meta[e.number]
                        EpisodeTile(
                            number = e.number,
                            title = e.title.takeUnless { it.isBlank() || Regex("(?i)^(episode\\s*)?\\d+$").matches(it.trim()) || it.contains(Regex("(?i)S\\d+\\s*E\\d+")) }
                                ?: em?.name ?: e.title,
                            plot = e.plot?.takeIf { it.isNotBlank() } ?: em?.overview,
                            image = e.image ?: em?.still ?: i.backdrop ?: s?.backdrop,
                            score = em?.score,
                            airDate = em?.airDate,
                            durationMin = e.durationMs.takeIf { it > 0 }?.let { (it / 60_000).toInt() } ?: em?.runtimeMin,
                            requestFocus = !focusDone && e.id == resumeEp?.id && season == e.season,
                            onFocused = { focusDone = true },
                            watch = byEpisode[e.id],
                            onFocus = { focusedEp = e },
                            onClick = { play(all.indexOf(e)) },
                            onLongClick = {
                                // Hold OK: mark watched / unwatched.
                                scope.launch {
                                    val w = byEpisode[e.id]
                                    val dur = e.durationMs.takeIf { it > 0 } ?: w?.durationMs?.takeIf { it > 0 } ?: 1
                                    val finished = w?.finished == true
                                    app.db.watch().upsert(
                                        WatchEntity(accountId, loginId, "episode", e.id, id, e.season, e.number, title,
                                            "S${e.season}:E${e.number} · ${e.title}", e.image, e.ext,
                                            if (finished) 0 else dur, dur, System.currentTimeMillis())
                                    )
                                }
                            },
                        )
                    }
                }
                Txt("Hold OK on an episode to mark it watched.", T.caption, color = C.inkFaint, modifier = Modifier.padding(horizontal = S.safeX))
            }
            Spacer(Modifier.height(8.dp))
            DetailExtras(
                details = details,
                providerCast = i?.cast ?: s?.let { null },
                facts = detailFacts(details, "series", i?.genre ?: s?.genre, null, null, i?.rating ?: s?.rating, i?.year ?: s?.year),
                similar = similar,
                onOpen = onOpen,
            )
        }
        if (picking) VersionPicker(
            options = versions.map { v -> VersionOption(v.seriesId, versionTitle(v.rawName, cats[v.categoryId]), versionDetail(v.rawName, 0, null, cats[v.categoryId]).replace("SD  ·  ", "")) },
            current = id,
            onPick = { o ->
                picking = false
                s?.let { app.prefs.setChosenVersion("series", it.titleKey, o.id) }
                if (o.id != id) onSwitch(o.id)
            },
            onClose = { picking = false },
            modifier = Modifier.align(Alignment.CenterEnd),
        )
    }
}
