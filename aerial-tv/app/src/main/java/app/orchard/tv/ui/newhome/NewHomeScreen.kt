package app.orchard.tv.ui.newhome

import android.view.KeyEvent as NativeKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import app.orchard.tv.CcPage
import app.orchard.tv.HomeViewModel
import app.orchard.tv.Overlay
import app.orchard.tv.R
import app.orchard.tv.apps.AppEntry
import app.orchard.tv.apps.SourceLooks
import app.orchard.tv.guard.KidsWatch
import app.orchard.tv.settings.AerialSettings
import app.orchard.tv.settings.Restricted
import app.orchard.tv.system.MemoryBooster
import app.orchard.tv.system.SystemProbe
import app.orchard.tv.ui.components.Pressable
import app.orchard.tv.ui.components.liquidGlass
import app.orchard.tv.ui.control.ControlCenter
import app.orchard.tv.ui.home.AppMenu
import app.orchard.tv.ui.home.AppTile
import app.orchard.tv.ui.home.FolderView
import app.orchard.tv.ui.home.HiddenAppsSheet
import app.orchard.tv.ui.home.HomeBackground
import app.orchard.tv.ui.home.gridGap
import app.orchard.tv.ui.home.HomeVideo
import app.orchard.tv.ui.home.KidsLockScreen
import app.orchard.tv.ui.home.KidsSetupSheet
import app.orchard.tv.ui.home.LiveFilm
import app.orchard.tv.ui.home.LiveWallpaper
import app.orchard.tv.ui.home.Lunar
import app.orchard.tv.ui.home.NoticeBanner
import app.orchard.tv.ui.home.PinMode
import app.orchard.tv.ui.home.PinPad
import app.orchard.tv.ui.home.SaverCarry
import app.orchard.tv.ui.home.Screensaver
import app.orchard.tv.ui.home.SourceWallpaper
import app.orchard.tv.ui.home.StatusPill
import app.orchard.tv.ui.home.VideoWallpaper
import app.orchard.tv.ui.home.saverCarriesWallpaper
import app.orchard.tv.ui.theme.Glyph
import app.orchard.tv.ui.theme.Motion
import app.orchard.tv.ui.theme.Type
import app.orchard.tv.ui.wallpaper.WallpaperSheet
import app.orchard.tv.wallpaper.Wallpapers
import app.orchard.tv.weather.Weather
import app.orchard.tv.weather.WeatherKind
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private val ScreenMargin = 56.dp
private val PlatePadH = 26.dp
private val PlatePadV = 20.dp
private val TodayTop = 152.dp
private val TodayLabelHeight = 24.dp
private val TodayCardHeight = 72.dp
private val TodayCardWidth = 182.dp
private val TodayGap = 16.dp
private val DetailWidth = 460.dp

/** How long the screensaver waits for the wallpaper's film to move before playing its own. */
private const val FILM_SAVER_WAIT_MS = 10_000L

/**
 * Grid geometry for the 960×540 dp canvas. The top row sits on the plate and the next one peeks
 * under it; focus walking down scrolls the grid up to [restY] while the clock and plate fade out.
 */
private class NewGridMetrics(screenW: Dp, val screenH: Dp, val columns: Int) {
    val margin = ScreenMargin
    val gap = gridGap(columns)
    val tileW = (screenW - margin * 2 - gap * (columns - 1)) / columns
    val tileH = tileW * 9f / 16f
    val pitchX = tileW + gap
    /** Names live in the gap between rows, so a row keeps the same pitch on and off the plate. */
    val pitchY = tileH + 50.dp

    /** Enough of the second row shows under the plate to read as another row, not a stray edge. */
    val topRowY = screenH - pitchY - tileH * 0.4f
    /** Once focus enters the grid, the row above rests just clear of the status pill. */
    val restY = maxOf(screenH * 0.37f, 72.dp + pitchY)
    /** How far the grid scrolls before the shelf has given way to it. */
    val collapse = (topRowY - restY).coerceAtLeast(pitchY / 2)

    fun slot(index: Int): Pair<Dp, Dp> =
        Pair(margin + pitchX * (index % columns), topRowY + pitchY * (index / columns))

    fun scrollFor(row: Int, rows: Int): Dp {
        if (row <= 0) return 0.dp
        val wanted = topRowY + pitchY * row - restY
        val bottom = topRowY + pitchY * rows + 36.dp - screenH
        return minOf(wanted, maxOf(bottom, topRowY + pitchY - restY))
    }
}

/**
 * Aerial Next's home screen: a top information band, an optional Today strip, the glass shelf with
 * the first row of tiles, and a quiet hint of the rows below.
 *
 * Kept separate from [app.orchard.tv.ui.home.HomeScreen] on purpose, but it now sits on the same
 * wallpaper players, screensaver and overlays. Those carry state that must survive Home's compose
 * (the film's player, the PIN sheet's callback): it is held here, beside the shelf, and passed down.
 * Only the visual structure and the grid below the shelf are new; swapping them in is a separate
 * tested step.
 */
@Composable
fun NewHomeScreen(
    vm: HomeViewModel,
    onLaunch: (AppEntry, Rect?) -> Unit,
    onOpen: (android.content.Intent) -> Unit,
    onAppInfo: (String) -> Unit,
    onUninstall: (String) -> Unit,
    onStartScreensaver: () -> Unit,
) {
    val apps = vm.apps
    val overlay = vm.overlay
    val columns = AerialSettings.homeColumns
    val todayVisible = AerialSettings.todayCards
    val context = LocalContext.current
    val now = rememberNow()

    // One player per home, shared by the wallpaper and the screensaver that carries it on.
    val cover = remember { Animatable(0f) }
    val liveFilm = remember { LiveFilm() }
    val homeVideo = remember { HomeVideo() }
    DisposableEffect(liveFilm) {
        LiveFilm.onHome = liveFilm
        onDispose { if (LiveFilm.onHome === liveFilm) LiveFilm.onHome = null }
    }
    DisposableEffect(homeVideo) {
        HomeVideo.onHome = homeVideo
        onDispose { if (HomeVideo.onHome === homeVideo) HomeVideo.onHome = null }
    }

    // New Home is always on its top row: a film that already shows can carry into the screensaver.
    var filmFailed by remember(vm.screensaverVisible) { mutableStateOf(false) }
    val filmSaverChosen = remember(vm.screensaverVisible) {
        vm.screensaverVisible && saverCarriesWallpaper(context.applicationContext) && cover.value > 0.5f
    }
    val filmSaver = filmSaverChosen && !filmFailed
    LaunchedEffect(filmSaverChosen) {
        if (!filmSaverChosen) return@LaunchedEffect
        if (withTimeoutOrNull(FILM_SAVER_WAIT_MS) { snapshotFlow { cover.value > 0.99f }.first { it } } == null) {
            filmFailed = true
        }
    }
    val stillCarry = remember(vm.screensaverVisible) {
        if (vm.screensaverVisible && overlay == Overlay.None && vm.movingKey == null && Wallpapers.backdrop != null) {
            Wallpapers.screensaverPicture()?.let { SaverCarry.Still(it) }
        } else null
    }

    val kidsLock = if (Restricted.active) Restricted.lock else null
    val shelfEnabled = overlay == Overlay.None && kidsLock == null

    val requesters = remember { HashMap<String, FocusRequester>() }
    fun requester(key: String) = requesters.getOrPut(key) { FocusRequester() }
    val pillRequester = remember { FocusRequester() }
    val todayRequesters = remember { List(3) { FocusRequester() } }
    val detailRequester = remember { FocusRequester() }

    var focusedKey by remember { mutableStateOf<String?>(null) }
    var pillFocused by remember { mutableStateOf(false) }
    var todayDetail by remember { mutableStateOf<Int?>(null) }
    val focusedIndex = apps.indexOfFirst { it.key == focusedKey }

    fun focusApp(index: Int) {
        val app = apps.getOrNull(index.coerceIn(0, (apps.size - 1).coerceAtLeast(0))) ?: return
        runCatching { requester(app.key).requestFocus() }
    }

    LaunchedEffect(vm.loaded, apps.size) {
        if (!vm.loaded || apps.isEmpty()) return@LaunchedEffect
        if (focusedKey == null) focusApp(0)
    }
    // HOME pressed while an app is open comes back here with a pending reset, as on the full home.
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(windowFocused, vm.homeResetPending, vm.loaded) {
        if (windowFocused && vm.homeResetPending && vm.loaded) {
            focusApp(0)
            vm.homeResetPending = false
        }
    }
    LaunchedEffect(todayDetail) {
        if (todayDetail != null) runCatching { detailRequester.requestFocus() }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val metrics = remember(maxWidth, maxHeight, columns) { NewGridMetrics(maxWidth, maxHeight, columns) }
        val tileW = metrics.tileW
        val tileH = metrics.tileH
        val plateHeight = tileH + PlatePadV * 2 + 24.dp
        val density = LocalDensity.current
        val collapsePx = with(density) { metrics.collapse.toPx() }
        val rows = (apps.size + columns - 1) / columns

        // Focus walks the grid by position; the scroll only follows it, so the shelf gives way
        // once focus reaches the second row. A touch drag takes it over until a key is pressed.
        val scroll = remember { Animatable(0f) }
        var dragged by remember { mutableStateOf(false) }
        val decay = rememberSplineBasedDecay<Float>()
        val scope = rememberCoroutineScope()
        val focusedRow = if (pillFocused || focusedIndex < 0) 0 else focusedIndex / columns
        val inGrid = focusedRow >= 1
        val pastShelf by remember(collapsePx) { derivedStateOf { scroll.value > collapsePx / 2 } }
        val filmMoves = vm.filmFront && overlay == Overlay.None && !vm.screensaverVisible && !pastShelf && !inGrid && vm.movingKey == null
        val target = with(density) { metrics.scrollFor(if (inGrid) focusedRow else 0, rows).toPx() }
        val maxScroll = with(density) { metrics.scrollFor(rows - 1, rows).toPx() }.coerceAtLeast(0f)
        LaunchedEffect(maxScroll) { scroll.updateBounds(0f, maxScroll) }
        LaunchedEffect(vm.homeResetPending) { if (vm.homeResetPending) dragged = false }
        LaunchedEffect(target, dragged) {
            if (dragged) return@LaunchedEffect
            scroll.animateTo(target, spring(dampingRatio = 1f, stiffness = 280f))
        }

        BackHandler(enabled = shelfEnabled && vm.movingKey == null && todayDetail == null) {
            // tvOS: Back from inside the grid returns to the top row; Back on the top row starts
            // the screensaver. Handled even when that is turned off, or Home would close itself.
            val scrolled = dragged && scroll.value > 1f
            dragged = false
            if (focusedRow > 0 || scrolled) focusApp(focusedIndex.coerceAtLeast(0) % columns)
            else if (AerialSettings.backStartsScreensaver) onStartScreensaver()
        }

        Box(
            Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { event ->
                    val code = event.nativeKeyEvent.keyCode
                    // A key takes the grid back from the finger (Back goes to BackHandler, which
                    // needs to know the grid was dragged).
                    if (code != NativeKeyEvent.KEYCODE_BACK) dragged = false
                    // Moving an app takes the arrows before anything else (AppMenu's Move).
                    if (vm.movingKey != null) {
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent code != NativeKeyEvent.KEYCODE_HOME
                        when (code) {
                            NativeKeyEvent.KEYCODE_DPAD_LEFT -> vm.moveBy(-1)
                            NativeKeyEvent.KEYCODE_DPAD_RIGHT -> vm.moveBy(1)
                            NativeKeyEvent.KEYCODE_DPAD_UP -> vm.moveBy(-columns)
                            NativeKeyEvent.KEYCODE_DPAD_DOWN -> vm.moveBy(columns)
                            NativeKeyEvent.KEYCODE_BACK, NativeKeyEvent.KEYCODE_DPAD_CENTER,
                            NativeKeyEvent.KEYCODE_ENTER, NativeKeyEvent.KEYCODE_NUMPAD_ENTER -> vm.endMove()
                            else -> return@onPreviewKeyEvent false
                        }
                        return@onPreviewKeyEvent true
                    }
                    // While a card's detail is up it owns the remote: no focus escapes into the shelf.
                    if (todayDetail != null) {
                        if (event.type == KeyEventType.KeyDown) {
                            if (code == NativeKeyEvent.KEYCODE_BACK ||
                                code == NativeKeyEvent.KEYCODE_DPAD_CENTER ||
                                code == NativeKeyEvent.KEYCODE_ENTER
                            ) todayDetail = null
                        }
                        return@onPreviewKeyEvent true
                    }
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (code) {
                        NativeKeyEvent.KEYCODE_MENU -> {
                            if (kidsLock != null) return@onPreviewKeyEvent true
                            vm.overlay = if (focusedIndex >= 0 && !pillFocused) {
                                Overlay.AppMenu(apps[focusedIndex].key, Rect.Zero)
                            } else Overlay.ControlCenter()
                            true
                        }
                        NativeKeyEvent.KEYCODE_SETTINGS -> {
                            vm.whenUnlocked { onOpen(SystemProbe.settingsIntent(context)) }
                            true
                        }
                        NativeKeyEvent.KEYCODE_TV_INPUT -> {
                            if (vm.sources.isEmpty() && SystemProbe.openInputPicker(context)) true
                            else { vm.overlay = Overlay.ControlCenter(CcPage.Inputs); true }
                        }
                        else -> false
                    }
                },
        ) {
            NewHomeWallpaper(vm, cover, liveFilm, homeVideo, filmSaver, filmMoves, scroll, collapsePx)

            // The clock is also Home's swipe-right handle for freeing memory (touch only: the
            // remote's right arrow still walks the shelf). It fades with the shelf as the grid rises.
            MemorySwipeClock(
                now = now,
                enabled = shelfEnabled && !vm.screensaverVisible && vm.movingKey == null && todayDetail == null,
                onClean = { MemoryBooster.clean(context.applicationContext) },
                onDone = { text -> vm.notify(text, Glyph.Trash) },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = ScreenMargin, top = 28.dp),
                clockModifier = Modifier.graphicsLayer {
                    alpha = 1f - (scroll.value / collapsePx * 1.6f).coerceIn(0f, 1f)
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                },
            )

            if (todayVisible) {
                Box(Modifier.graphicsLayer {
                    alpha = 1f - (scroll.value / collapsePx * 2f).coerceIn(0f, 1f)
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }) {
                    TodayStrip(
                        requesters = todayRequesters,
                        pill = pillRequester,
                        tileAt = { index -> if (index < apps.size) requester(apps[index].key) else FocusRequester.Default },
                        now = now,
                        onOpen = { todayDetail = it },
                    )
                }
            }

            StatusPill(
                now = now,
                network = vm.network,
                showTime = if (dragged) pastShelf else inGrid,
                enabled = shelfEnabled && vm.movingKey == null,
                focusRequester = pillRequester,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 28.dp, end = ScreenMargin - 14.dp)
                    .focusProperties {
                        val rowEnd = minOf(apps.size, columns) - 1
                        if (focusedKey != null && apps.indexOfFirst { it.key == focusedKey } in 0..rowEnd) {
                            down = requester(focusedKey!!)
                        } else if (rowEnd >= 0) {
                            down = requester(apps[rowEnd].key)
                        }
                    },
                onFocused = { gained ->
                    if (gained) {
                        if (focusedKey == null) focusApp(0) else pillFocused = true
                    }
                },
                onClick = { pillFocused = true; vm.overlay = Overlay.ControlCenter() },
            )

            // The glass shelf: full row width, however few apps there are, with tiles at its left.
            // It fades as the grid takes over rather than travelling up with the tiles.
            Box(
                Modifier
                    .padding(start = ScreenMargin - PlatePadH, top = metrics.topRowY - PlatePadV)
                    .height(plateHeight)
                    .fillMaxWidth()
                    .liquidGlass(26.dp)
                    .graphicsLayer {
                        alpha = 1f - (scroll.value / collapsePx * 1.6f).coerceIn(0f, 1f)
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    },
            )

            // Every app is on the canvas now: rows below the shelf scroll up as focus walks down.
            Box(
                Modifier
                    .fillMaxSize()
                    .draggable(
                        state = rememberDraggableState { delta ->
                            dragged = true
                            scope.launch(start = CoroutineStart.UNDISPATCHED) { scroll.snapTo(scroll.value - delta) }
                        },
                        orientation = Orientation.Vertical,
                        enabled = shelfEnabled && rows > 1,
                        onDragStopped = { velocity -> scope.launch { scroll.animateDecay(-velocity, decay) } },
                    )
                    .pointerInput(Unit) { detectTapGestures { if (vm.movingKey != null) vm.endMove() } },
            ) {
                apps.forEachIndexed { index, app ->
                    key(app.key) {
                        val (x, y) = metrics.slot(index)
                        AppTile(
                            app = app,
                            width = tileW,
                            height = tileH,
                            focusRequester = requester(app.key),
                            enabled = shelfEnabled,
                            moving = vm.movingKey == app.key,
                            onFocused = { focusedKey = app.key; pillFocused = false },
                            onClick = { bounds ->
                                val folder = app.folder
                                if (folder == null) onLaunch(app, bounds)
                                else vm.overlay = Overlay.Folder(folder.id)
                            },
                            onLongPress = { bounds ->
                                if (!vm.noteHomeLocked()) vm.overlay = Overlay.AppMenu(app.key, bounds ?: Rect.Zero)
                            },
                            modifier = Modifier
                                .offset { IntOffset(x.roundToPx(), (y.toPx() - scroll.value).roundToInt()) }
                                .focusProperties {
                                    up = when {
                                        index >= columns -> requester(apps[index - columns].key)
                                        todayVisible && index < todayRequesters.size -> todayRequesters[index]
                                        else -> pillRequester
                                    }
                                    down = if (index + columns < apps.size) requester(apps[index + columns].key)
                                    else FocusRequester.Default
                                },
                            rowEnd = index % columns == columns - 1 || index == apps.lastIndex,
                            showName = index >= columns,
                            nameOnPlate = index < columns,
                        )
                    }
                }
            }

            BasicText(
                "全部应用 ↓",
                style = Type.Caption.copy(color = Color.White.copy(alpha = 0.5f)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = metrics.topRowY + tileH + 6.dp)
                    .graphicsLayer {
                        alpha = 1f - (scroll.value / collapsePx * 2f).coerceIn(0f, 1f)
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    },
            )
        }

        // The verified overlay stack, reused unchanged: Control Center, folders, the app menu,
        // Personalize, the PIN pad, Kids/Elders setup and lock, hidden apps and notices.
        ControlCenter(
            visible = overlay is Overlay.ControlCenter,
            page = (overlay as? Overlay.ControlCenter)?.page ?: CcPage.Main,
            vm = vm,
            now = now,
            onOpen = { vm.overlay = Overlay.None; onOpen(it) },
            onClose = { vm.overlay = Overlay.None },
            onShelf = true,
            focusInputSettings = (overlay as? Overlay.ControlCenter)?.focusInputSettings == true,
        )

        val openFolder = (overlay as? Overlay.Folder)?.id
        FolderView(
            name = openFolder?.let { id -> apps.firstOrNull { it.folder?.id == id }?.label },
            apps = openFolder?.let { vm.folderApps[it] }.orEmpty(),
            visible = openFolder != null,
            enabled = overlay is Overlay.Folder,
            movingKey = vm.movingKey?.takeIf { vm.movingInFolder != null },
            tileW = tileW,
            tileH = tileH,
            gap = metrics.gap,
            columns = columns,
            onLaunch = onLaunch,
            onLongPress = { app, bounds -> vm.overlay = Overlay.AppMenu(app.key, bounds ?: Rect.Zero, inFolder = openFolder) },
            onDismiss = { vm.overlay = Overlay.None },
        )

        val menu = overlay as? Overlay.AppMenu
        fun closeMenu() { vm.overlay = menu?.inFolder?.let { Overlay.Folder(it) } ?: Overlay.None }
        AppMenu(
            app = menu?.let { vm.entry(it.key) },
            anchor = menu?.anchor,
            inFolder = menu?.inFolder != null,
            folders = vm.folders(),
            onMove = { vm.startMove(it, menu?.inFolder) },
            onHide = { key -> closeMenu(); vm.hide(key) },
            onInfo = { closeMenu(); onAppInfo(it) },
            onUninstall = { closeMenu(); onUninstall(it) },
            onUnpin = { key -> closeMenu(); vm.entry(key)?.source?.let { vm.setSourcePinned(it, false) } },
            onResetIcon = { key -> closeMenu(); vm.resetIcon(key) },
            onBootTarget = { key ->
                closeMenu()
                val entry = vm.entry(key)
                val source = entry?.source
                when {
                    source != null -> vm.chooseBootTarget(sourceId = source.id.takeIf { it != AerialSettings.bootSource })
                    entry != null -> vm.chooseBootTarget(pkg = key.takeIf { it != AerialSettings.bootApp })
                }
            },
            onSourceDevice = { id, device -> closeMenu(); SourceLooks.chooseDevice(id, device) },
            onToFolder = { key, id -> vm.putInFolder(key, id); closeMenu() },
            onOutOfFolder = { key -> vm.takeOutOfFolder(key); closeMenu() },
            onRenameFolder = { id, name -> vm.renameFolder(id, name); closeMenu() },
            onUngroup = { id -> vm.ungroup(id); closeMenu() },
            onDismiss = ::closeMenu,
        )

        AnimatedVisibility(
            visible = vm.movingKey != null,
            enter = fadeIn(tween(200, easing = Motion.EaseOut)) + slideInVertically(tween(260, easing = Motion.EaseOut)) { it / 2 },
            exit = fadeOut(tween(150, easing = Motion.EaseOut)) + slideOutVertically(tween(150, easing = Motion.EaseOut)) { it / 2 },
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp),
        ) {
            val touch = LocalConfiguration.current.touchscreen != android.content.res.Configuration.TOUCHSCREEN_NOTOUCH
            BasicText(
                stringResource(if (touch) R.string.move_hint_touch else R.string.move_hint),
                style = Type.Body,
                modifier = Modifier.liquidGlass(20.dp).height(40.dp).padding(horizontal = 20.dp, vertical = 10.dp),
            )
        }

        KidsSetupSheet(
            visible = overlay is Overlay.Kids,
            candidates = vm.kidsCandidates,
            onStart = {
                if (!Restricted.enabled) Restricted.chooseEnabled(true)
                Restricted.start()
                vm.overlay = Overlay.None
                vm.homeResetPending = true
                KidsWatch.poke()
            },
            onDismiss = { vm.overlay = Overlay.Wallpaper },
        )
        LaunchedEffect(kidsLock != null) {
            if (kidsLock != null && vm.overlay !is Overlay.Pin) vm.overlay = Overlay.None
        }
        KidsLockScreen(
            lock = kidsLock,
            pinOpen = overlay is Overlay.Pin,
            onParent = { right -> vm.overlay = Overlay.Pin(PinMode.Verify) { vm.overlay = Overlay.None; right() } },
            onLeave = { Restricted.suspend(); KidsWatch.poke() },
        )

        HiddenAppsSheet(
            visible = overlay is Overlay.HiddenApps,
            apps = vm.hiddenApps,
            onUnhide = { key -> vm.unhide(key); if (vm.hiddenApps.isEmpty()) vm.overlay = Overlay.Wallpaper },
            onDismiss = { vm.overlay = Overlay.Wallpaper },
        )

        WallpaperSheet(
            visible = overlay is Overlay.Wallpaper,
            onDismiss = { vm.overlay = Overlay.ControlCenter() },
            hiddenCount = vm.hiddenApps.size,
            onHiddenApps = { vm.whenUnlocked { vm.overlay = Overlay.HiddenApps } },
            onHomeLock = { on ->
                if (on == AerialSettings.homeLocked) Unit
                else if (on) AerialSettings.chooseHomeLocked(true)
                else vm.whenUnlocked { AerialSettings.chooseHomeLocked(false); vm.overlay = Overlay.Wallpaper }
            },
            onKids = vm::setUpKidsMode,
            homeStatus = vm.homeStatus,
            onUpdate = { vm.overlay = Overlay.ControlCenter(CcPage.Update) },
            onStartScreensaver = { vm.overlay = Overlay.None; onStartScreensaver() },
            onPin = { on ->
                if (on) vm.overlay = Overlay.Pin(PinMode.Create) { vm.overlay = Overlay.Wallpaper }
                else vm.whenUnlocked {
                    AerialSettings.choosePin(null)
                    Restricted.chooseEnabled(false)
                    vm.overlay = Overlay.Wallpaper
                }
            },
        )

        val pin = overlay as? Overlay.Pin
        PinPad(
            visible = pin != null,
            mode = pin?.mode,
            onDone = { pin?.onDone?.invoke() },
            onCancel = { vm.overlay = Overlay.None },
        )

        todayDetail?.let { index ->
            TodayDetail(
                index = index,
                now = now,
                focusRequester = detailRequester,
                onClose = { todayDetail = null },
            )
        }

        NoticeBanner(vm.notice, Modifier.align(Alignment.TopCenter).padding(top = 24.dp), vm.noticeGlyph)

        Screensaver(
            visible = vm.screensaverVisible,
            apps = apps,
            now = now,
            skips = vm.screensaverSkips,
            carry = when {
                filmSaver -> if (Wallpapers.isVideo()) SaverCarry.Video(homeVideo) else SaverCarry.Film(liveFilm)
                stillCarry != null -> stillCarry
                else -> null
            },
        )
    }
}

/** The chosen wallpaper, through the same players and backdrop the shipped Home uses. */
@Composable
private fun NewHomeWallpaper(
    vm: HomeViewModel,
    cover: Animatable<Float, *>,
    live: LiveFilm,
    homeVideo: HomeVideo,
    filmSaver: Boolean,
    filmMoves: Boolean,
    scroll: Animatable<Float, *>,
    collapsePx: Float,
) {
    val source = Wallpapers.sourceInput
    when {
        Wallpapers.selectedId == Wallpapers.LIVE -> LiveWallpaper(
            moving = filmMoves,
            keep = vm.filmFront && (!vm.screensaverVisible || filmSaver),
            cover = cover,
            hold = false,
            standIn = true,
            otherFormatSaver = false,
            lastInputAt = { vm.lastInputAt },
            live = live,
        )
        Wallpapers.isVideo() -> key(Wallpapers.selectedId) {
            VideoWallpaper(
                moving = Wallpapers.keepsMoving && filmMoves,
                keep = vm.filmFront && (!vm.screensaverVisible || filmSaver),
                hold = false,
                home = homeVideo,
                standIn = true,
                lastInputAt = vm.lastInputAt,
                cover = cover,
            )
        }
        source != null -> SourceWallpaper(source, show = vm.resumed && !vm.screensaverVisible, cover = cover)
    }
    HomeBackground(
        backdrop = Wallpapers.backdrop,
        frosted = Wallpapers.frosted.takeIf { Wallpapers.backdrop != null },
        plate = null,
        scroll = { scroll.value },
        collapse = collapsePx,
        cover = { cover.value },
        shadeMoving = source != null,
        filmGlass = (Wallpapers.filmFrost ?: Wallpapers.frosted).takeIf { Wallpapers.moves() && Wallpapers.backdrop != null },
        wallpaper = Wallpapers.selectedId,
    )
}

/** The clock's time, refreshed every half minute like the rest of Home. */
@Composable
private fun rememberNow(): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            now = LocalDateTime.now()
        }
    }
    return now
}

/** Today's three cards, with the values Home already knows rather than stand-in text. */
@Composable
private fun TodayStrip(
    requesters: List<FocusRequester>,
    pill: FocusRequester,
    tileAt: (Int) -> FocusRequester,
    now: LocalDateTime,
    onOpen: (Int) -> Unit,
) {
    val atMs = now.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val date = now.toLocalDate()
    val calendar = buildString {
        append(date.monthValue).append('月').append(date.dayOfMonth).append('日')
        Lunar.text(date)?.let { append(" · ").append(it) }
    }
    val note = AerialSettings.familyNote
    val weather = Weather.shown(atMs)
    val titles = listOf("日历", "家庭便签", "天气")
    val values = listOf(
        calendar,
        note.ifEmpty { "用手机添加一条便签" },
        weather?.let { "${it.celsius}° ${conditionName(it.kind)}" } ?: "天气尚未就绪",
    )
    Box(Modifier.padding(start = ScreenMargin, top = TodayTop)) {
        BasicText(
            "TODAY · 今日",
            style = Type.Caption.copy(color = Color.White.copy(alpha = 0.6f), letterSpacing = 2.sp),
        )
        Row(Modifier.padding(top = TodayLabelHeight)) {
            titles.forEachIndexed { index, title ->
                val focused = remember { mutableStateOf(false) }
                Pressable(
                    onClick = { onOpen(index) },
                    focusRequester = requesters[index],
                    focusedScale = 1.04f,
                    modifier = Modifier
                        .width(TodayCardWidth)
                        .height(TodayCardHeight)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            if (focused.value) Color(0xFF4C9AFF).copy(alpha = 0.35f)
                            else Color.White.copy(alpha = 0.10f),
                        )
                        .onFocusChanged { focused.value = it.isFocused }
                        .focusProperties {
                            up = if (index == 0) pill else FocusRequester.Default
                            down = tileAt(index)
                            left = if (index > 0) requesters[index - 1] else FocusRequester.Default
                            right = if (index < titles.size - 1) requesters[index + 1] else FocusRequester.Default
                        },
                    label = title,
                ) {
                    BasicText(title, style = Type.Caption.copy(color = Color.White.copy(alpha = 0.7f)))
                    Spacer(Modifier.height(6.dp))
                    BasicText(
                        values[index],
                        style = Type.Body.copy(color = Color.White, fontSize = 16.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (index < titles.size - 1) Spacer(Modifier.width(TodayGap))
            }
        }
    }
}

/** What a card opens when OK is pressed. A light sheet, not a new page: the shelf stays underneath. */
@Composable
private fun TodayDetail(
    index: Int,
    now: LocalDateTime,
    focusRequester: FocusRequester,
    onClose: () -> Unit,
) {
    val atMs = now.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val title = listOf("日历", "家庭便签", "天气")[index]
    val lines = when (index) {
        0 -> {
            val date = now.toLocalDate()
            listOfNotNull(
                "${date.year}年${date.monthValue}月${date.dayOfMonth}日",
                Lunar.text(date)?.let { "农历 $it" },
                "日程由电视自带的日历管理，按返回键回到桌面。",
            )
        }
        1 -> listOf(
            AerialSettings.familyNote.ifEmpty { "还没有便签。" },
            "在手机配置页写入家庭便签，电视上就会显示在这里。",
        )
        else -> {
            val w = Weather.shown(atMs)
            if (w == null) {
                listOf("天气数据尚未就绪。", "在个性化面板里设置城市，或等网络恢复后再看。")
            } else {
                listOfNotNull(
                    Weather.place,
                    "${w.celsius}° ${conditionName(w.kind)}",
                    if (w.high != null && w.low != null) stringResource(R.string.weather_high_low, w.high, w.low) else null,
                    Weather.hoursOld(w, atMs)?.let { stringResource(R.string.weather_hours_ago, it) },
                )
            }
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f))) {
        Column(
            Modifier
                .align(Alignment.Center)
                .width(DetailWidth)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF16243A))
                .padding(24.dp),
        ) {
            BasicText(title, style = Type.Headline.copy(color = Color.White))
            Spacer(Modifier.height(16.dp))
            lines.forEach { line ->
                BasicText(
                    line,
                    style = Type.Body.copy(color = Color.White.copy(alpha = 0.85f)),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(10.dp))
            }
            Spacer(Modifier.height(8.dp))
            Pressable(
                onClick = onClose,
                focusRequester = focusRequester,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF4C9AFF).copy(alpha = 0.35f))
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                label = "关闭",
            ) {
                BasicText("关闭", style = Type.Body.copy(color = Color.White))
            }
        }
    }
}

@Composable
private fun conditionName(kind: WeatherKind): String = stringResource(
    when (kind) {
        WeatherKind.Clear -> R.string.weather_clear
        WeatherKind.PartlyCloudy -> R.string.weather_partly_cloudy
        WeatherKind.Cloudy -> R.string.weather_cloudy
        WeatherKind.Fog -> R.string.weather_fog
        WeatherKind.Rain -> R.string.weather_rain
        WeatherKind.Snow -> R.string.weather_snow
        WeatherKind.Thunder -> R.string.weather_thunder
    },
)
