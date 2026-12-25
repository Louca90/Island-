package com.louca.islandmusic

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import kotlin.math.roundToInt
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.drawText
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons as MIcons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.foundation.clickable
import androidx.compose.animation.togetherWith
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.louca.islandmusic.ui.Equalizer
import com.louca.islandmusic.ui.HeartIcon
import com.louca.islandmusic.ui.PlayPauseIcon
import com.louca.islandmusic.ui.RepeatIcon
import com.louca.islandmusic.ui.ShuffleIcon
import com.louca.islandmusic.ui.SkipIcon
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import com.louca.islandmusic.ui.LocalIconPhase

private const val SPOTIFY = "com.spotify.music"
private val Num = TextStyle(fontFeatureSettings = "tnum")
private val Green = Color(0xFF1ED760)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Spotify.init(this)
        Pc.init(this)
        Updater.init(this)
        Standby.init(this)
        MediaWatcher.rebind(this)  // the widget's watcher, in case Android had stopped it
        enableEdgeToEdge()
        setShowWhenLocked(true)
        onIntent(intent)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Green, background = Color.Black, surface = Color(0xFF121212))) {
                App()
            }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); onIntent(intent) }

    private var charger: Standby.Charger? = null

    private fun onIntent(i: Intent?) {
        // opened from the widget: remember where it sits, for its blurred background
        if (i?.getBooleanExtra("fromWidget", false) == true) i.sourceBounds?.let { BlurBackground.saveBounds(this, it) }
        // the flag stays in the intent when Android recreates the app: only believe it while really on the charger
        if (i?.getBooleanExtra(Standby.EXTRA, false) == true && Standby.onCharger(this)) enterStandby()
    }

    /** Put on the wireless charger: wake the screen, landscape with the camera on the left, always on. */
    private fun enterStandby() {
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // not SENSOR_LANDSCAPE: lying on a charger the phone can't tell which way it's turned
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        Standby.active.value = true
        if (charger == null) charger = Standby.Charger(applicationContext, onPlaced = { }, onRemoved = { leaveStandby() }).also { it.start() }
    }

    /** Taken off the charger: back to the lock screen (or to whatever was there), and the phone sleeps as usual. */
    private fun leaveStandby() {
        charger?.stop(); charger = null
        if (!Standby.active.value) return
        Standby.active.value = false
        setTurnScreenOn(false)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        intent?.removeExtra(Standby.EXTRA)
        if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) moveTaskToBack(true)
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    override fun onDestroy() { charger?.stop(); charger = null; Standby.active.value = false; super.onDestroy() }

    /** No status bar, no navigation bar: swipe from an edge to see them for a moment. */
    override fun onResume() {
        super.onResume()
        Updater.visible = true
        updateLater.removeCallbacksAndMessages(null)
        Updater.pendingConfirm?.let { i -> Updater.pendingConfirm = null; runCatching { startActivity(i) } }
        // back from the settings with the permission just granted: install at once
        val granted = Updater.canInstall(this)
        val justGranted = granted && !couldInstall && Updater.ready.value
        couldInstall = granted
        Spotify.scope.launch { Updater.check(applicationContext, opened = true, now = justGranted) }
    }

    private var couldInstall = true
    private val updateLater = android.os.Handler(android.os.Looper.getMainLooper())

    /** Left the app with an update waiting: install it a bit later (not during the Spotify sign-in in the browser). */
    override fun onStop() {
        super.onStop()
        Updater.visible = false
        if (Updater.ready.value && Spotify.signedIn.value && !Spotify.signingIn)
            updateLater.postDelayed({ Spotify.scope.launch { Updater.check(applicationContext) } }, 20_000)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyBars()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyBars()
    }

    /** Status + navigation bars in portrait (normal phone use); full screen in landscape (desk / StandBy). */
    private fun applyBars() {
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
            if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                isAppearanceLightStatusBars = false; isAppearanceLightNavigationBars = false
            }
        }
    }

    /**
     * Volume keys move the volume of the device that's playing (PC, speaker…) — not the phone's.
     * When the phone itself plays, Android's own volume handling is kept.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val up = event.keyCode == KeyEvent.KEYCODE_VOLUME_UP
        if ((up || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) && remoteVolume(this) != null) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                val v = Spotify.playback.value?.device?.volume ?: 50
                Spotify.setVolume(v + if (up) 5 else -5)
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}

/** The playing device's volume can be set through Spotify (it's not this phone, and Spotify allows it). */
private fun remoteVolume(ctx: Context): Device? {
    val d = Spotify.playback.value?.device ?: return null
    if (isThisPhone(ctx, d)) return null
    return d.takeIf { it.supportsVolume && it.volume != null }
}

/** Spotify gives no id for "this phone": it has this phone's name (paused too), or it's a smartphone while this one plays music. */
private fun isThisPhone(ctx: Context, d: Device): Boolean =
    d.type.equals("Smartphone", true) && (Spotify.isMe(d) || ctx.getSystemService(AudioManager::class.java).isMusicActive)

// ------------------------------------------------------------------ app

@Composable
private fun App() {
    val signed by Spotify.signedIn.collectAsState()
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Crossfade(signed, animationSpec = tween(400), label = "root") { s ->
            if (s) PlayerScreen() else Setup()
        }
    }
}

// ------------------------------------------------------------------ setup

@Composable
private fun Setup() {
    val ctx = LocalContext.current
    val id by Spotify.clientId.collectAsState()
    val err by Spotify.authError.collectAsState()
    var field by remember { mutableStateOf(id) }
    val clip = LocalClipboardManager.current
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(30.dp))
        Text("Island Music", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Bold)
        Text("Contrôle Spotify sur n'importe quel appareil : volume du PC, paroles, file d'attente.",
            color = Color.White.copy(alpha = .6f), fontSize = 15.sp)
        Spacer(Modifier.height(6.dp))
        StepCard("1", "Crée ton app Spotify", "Une seule fois. Spotify impose un compte Premium pour ça.") {
            Bullet("Ouvre le tableau de bord, connecte-toi, puis « Create app ».")
            Bullet("Nom et description : ce que tu veux.")
            Bullet("Redirect URI : colle exactement l'adresse ci-dessous, puis « Add ».")
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = .08f))
                    .pointerInput(Unit) { detectTapGestures { clip.setText(AnnotatedString(Spotify.REDIRECT)) } }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(Spotify.REDIRECT, color = Green, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("Copier", color = Color.White.copy(alpha = .6f), fontSize = 13.sp)
            }
            Bullet("Coche « Web API », accepte les conditions, « Save ».")
            Pill("Ouvrir le tableau de bord", Color.White, Color.Black) {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://developer.spotify.com/dashboard")))
            }
        }
        StepCard("2", "Colle le Client ID", "Dans ton app Spotify › Settings › Client ID.") {
            OutlinedTextField(
                value = field, onValueChange = { field = it.trim(); Spotify.setClientId(field) },
                singleLine = true, placeholder = { Text("ex. 3f9a…") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Green, focusedTextColor = Color.White, unfocusedTextColor = Color.White),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        StepCard("3", "Connecte-toi", "Spotify s'ouvre dans le navigateur, accepte, puis reviens ici.") {
            Pill("Se connecter à Spotify", Green, Color.Black, enabled = field.length >= 20) { Spotify.signIn(ctx) }
            err?.let { Text(it, color = Color(0xFFFF6B6B), fontSize = 14.sp) }
        }
        Spacer(Modifier.height(30.dp))
    }
}

@Composable
private fun StepCard(n: String, title: String, sub: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Color.White.copy(alpha = .06f)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(30.dp).clip(RoundedCornerShape(15.dp)).background(Green), contentAlignment = Alignment.Center) {
                Text(n, color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text(sub, color = Color.White.copy(alpha = .55f), fontSize = 13.sp)
            }
        }
        content()
    }
}

@Composable
private fun Bullet(t: String) = Row {
    Text("•", color = Green, fontSize = 15.sp, modifier = Modifier.padding(end = 8.dp))
    Text(t, color = Color.White.copy(alpha = .85f), fontSize = 15.sp)
}

@Composable
private fun Pill(label: String, bg: Color, fg: Color, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var down by remember { mutableStateOf(false) }
    val click by rememberUpdatedState(onClick)  // the latest one: labels like « Couper / Rétablir » change between taps
    val bgA by animateColorAsState(bg, tween(260), label = "pbg")
    Box(
        modifier.heightIn(min = 46.dp).jelly(down).graphicsLayer { alpha = if (enabled) 1f else .4f }
            .clip(RoundedCornerShape(23.dp)).background(bgA)
            .pointerInput(enabled) { if (enabled) detectTapGestures(onPress = { down = true; tryAwaitRelease(); down = false }, onTap = { click() }) }
            .padding(horizontal = 22.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { BlurSwap(label) { Text(it, color = fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) } }
}

@Composable
private fun Tap(size: Dp, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    var down by remember { mutableStateOf(false) }
    val click by rememberUpdatedState(onClick)
    Box(
        modifier.size(size).jelly(down, 1.4f)
            .semantics { contentDescription = label; role = Role.Button }
            .pointerInput(Unit) { detectTapGestures(onPress = { down = true; tryAwaitRelease(); down = false }, onTap = { click() }) },
        contentAlignment = Alignment.Center, content = content,
    )
}

// ------------------------------------------------------------------ player

@Composable
private fun PlayerScreen() {
    val ctx = LocalContext.current
    val pb by Spotify.playback.collectAsState()
    val problem by Spotify.problem.collectAsState()
    var devicesOpen by remember { mutableStateOf(false) }
    val settingsOpen by AppUi.settings.collectAsState()
    val widgetOpen by AppUi.widget.collectAsState()

    // Poll while the app is on screen. The Web API works whatever Android does to the Spotify app on this phone.
    LifecycleResumeEffect(Unit) {
        val job = Spotify.scope.launch {
            var n = 0
            while (true) {
                Spotify.refresh()
                if (n % 15 == 0) Spotify.refreshQueue()
                if (Spotify.playback.value == null && n % 5 == 0) Spotify.refreshDevices()
                n++
                delay(1000)
            }
        }
        onPauseOrDispose { job.cancel() }
    }

    val track = pb?.track
    val cover by produceState(Covers.cached(track?.image), track?.image) { value = Covers.load(track?.image) }
    val accent = remember(cover) { Color(Covers.accent(cover)) }
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    // keep the screen on while it's shown in landscape (desk / charging stand)
    val act = ctx as? ComponentActivity
    val docked by Standby.active.collectAsState()
    LaunchedEffect(landscape, docked) {
        if (landscape || docked) act?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else act?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    // bass-reactive background: listen only while the player is on screen
    val bassOn by Spotify.bassOn.collectAsState()
    val micOk = remember(bassOn) { ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED }
    var micGranted by remember { mutableStateOf(micOk) }
    val askMic = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { micGranted = it; if (!it) Spotify.setBass(false) }
    LaunchedEffect(Unit) { if (bassOn && !micGranted) askMic.launch(android.Manifest.permission.RECORD_AUDIO) }
    LifecycleResumeEffect(bassOn, micGranted) {
        if (bassOn && micGranted) Bass.start(ctx)
        onPauseOrDispose { Bass.stop() }
    }

    Box(Modifier.fillMaxSize()) {
        // swipe sideways: player · big clock & calendar · library
        val pager = androidx.compose.foundation.pager.rememberPagerState(pageCount = { 4 })
        // the player has the living cover background; every other page sits on one calm, still background
        val still by remember { derivedStateOf { (pager.currentPage + pager.currentPageOffsetFraction).coerceIn(0f, 1f) } }
        if (still < 1f) DepthBackdrop(cover, accent, pb?.playing == true)
        if (still > 0f) StillBackdrop(Modifier.graphicsLayer { alpha = still })
        PcLink()
        val goPage by AppUi.goPage.collectAsState()
        LaunchedEffect(goPage) { if (goPage >= 0) { pager.animateScrollToPage(goPage); AppUi.goPage.value = -1 } }
        // on the charger: the player if music plays, else the clock
        LaunchedEffect(docked) {
            if (!docked) return@LaunchedEffect
            AppUi.settings.value = false; AppUi.widget.value = false; AppUi.library.value = false; AppUi.recap.value = null; devicesOpen = false
            val music = kotlinx.coroutines.withTimeoutOrNull(2500) { while (Spotify.playback.value?.playing != true) delay(100); true } == true
            pager.scrollToPage(if (music) 0 else 1)
        }
        // hours on the same picture mark an OLED screen: everything moves by a hair every minute
        var tick by remember { mutableIntStateOf(0) }
        LaunchedEffect(docked) { tick = 0; while (docked) { delay(60_000); tick++ } }
        val hair = with(LocalDensity.current) { 3.dp.toPx() }
        val dx by animateFloatAsState(if (docked) hair * listOf(0, 1, 1, 0, -1, -1, -1, 0)[tick % 8] else 0f, tween(4000), label = "dx")
        val dy by animateFloatAsState(if (docked) hair * listOf(0, 0, 1, 1, 1, 0, -1, -1)[tick % 8] else 0f, tween(4000), label = "dy")
        Column(Modifier.fillMaxSize().graphicsLayer { translationX = dx; translationY = dy }.windowInsetsPadding(WindowInsets.safeDrawing)) {
        androidx.compose.foundation.pager.HorizontalPager(pager, Modifier.fillMaxWidth().weight(1f)) { page ->
            Column(Modifier.fillMaxSize().padding(horizontal = if (landscape) 28.dp else 20.dp)) {
                val openDevices = { devicesOpen = true; Spotify.scope.launch { Spotify.refreshDevices() }; Unit }
                val extras: @Composable () -> Unit = { LibraryButton(); DeviceButton(pb?.device, openDevices); GearButton { AppUi.settings.value = true } }
                when (page) {
                    1 -> ClockPage(pb, cover, accent, landscape)
                    2 -> PcPage(pb, cover, landscape)
                    3 -> DeckPage(landscape)
                    else -> if (pb == null || track == null) {
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) { extras() }
                        NothingPlaying(problem, openDevices)
                    } else if (landscape) Landscape(pb!!, track, cover, accent, extras) else Portrait(pb!!, track, cover, accent, extras)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(if (landscape) 14.dp else 22.dp), contentAlignment = Alignment.Center) {
            PageDots(pager.currentPage, 4, Modifier)
        }
        }
        // the widget needs to see Spotify's session to follow it: ask once, visibly, while it isn't allowed
        var resumedW by remember { mutableIntStateOf(0) }
        LifecycleResumeEffect(Unit) { resumedW++; onPauseOrDispose { } }
        val needAccess = remember(resumedW) {
            !MediaWatcher.granted(ctx) && android.appwidget.AppWidgetManager.getInstance(ctx)
                .getAppWidgetIds(android.content.ComponentName(ctx, MusicWidget::class.java)).isNotEmpty()
        }
        if (needAccess && pager.currentPage == 0) Row(
            Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 56.dp, start = 20.dp, end = 20.dp)
                .clip(RoundedCornerShape(18.dp)).background(Color(0xF21A1B1F)).clickable { MediaWatcher.openSettings(ctx) }.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Pour que le widget suive Spotify tout seul, autorise l'accès aux notifications.", color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(10.dp))
            Text("Autoriser", color = Green, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        val mixer by Pc.mixerOpen.collectAsState()
        AnimatedVisibility(mixer, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) { MixerSheet { Pc.mixerOpen.value = false } }
        AnimatedVisibility(devicesOpen, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
            DeviceSheet { devicesOpen = false }
        }
        AnimatedVisibility(settingsOpen, enter = fadeIn(tween(220)) + androidx.compose.animation.slideInVertically { it / 8 }, exit = fadeOut(tween(200))) {
            SettingsScreen { AppUi.settings.value = false }
        }
        AnimatedVisibility(widgetOpen, enter = fadeIn(tween(220)), exit = fadeOut(tween(220))) {
            WidgetScreen { AppUi.widget.value = false }
        }
        val libOpen by AppUi.library.collectAsState()
        AnimatedVisibility(libOpen, enter = fadeIn(tween(220)) + androidx.compose.animation.slideInVertically { it / 10 }, exit = fadeOut(tween(200))) {
            LibrarySheet { AppUi.library.value = false }
        }
        val recapFrom by AppUi.recap.collectAsState()
        recapFrom?.let { RecapPage(it) { AppUi.recap.value = null } }
        UpdateBanner(Modifier.align(Alignment.BottomCenter))
        PcSheets()  // guide can open from the settings: keep it above them
    }
}

/** The device that plays, as a round button on the tab row (doesn't push the player down). */
@Composable
private fun DeviceButton(device: Device?, onClick: () -> Unit) {
    Tap(40.dp, "Appareil : ${device?.name ?: "aucun"}", onClick) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(18.dp)).background(if (device != null) Green.copy(alpha = .18f) else Color.White.copy(alpha = .1f)),
            contentAlignment = Alignment.Center) {
            DeviceIcon(device?.type ?: "", if (device != null) Green else Color.White.copy(alpha = .7f), 18.dp)
        }
    }
}

@Composable
private fun MenuButton(onClick: () -> Unit) {
    Tap(40.dp, "Menu", onClick) {
        Canvas(Modifier.size(20.dp)) {
            listOf(.2f, .5f, .8f).forEach { drawCircle(Color.White.copy(alpha = .8f), size.width * .09f, Offset(size.width * it, size.height / 2)) }
        }
    }
}

@Composable
private fun NothingPlaying(problem: Problem, openDevices: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var reviving by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            when (problem) {
                Problem.PREMIUM -> "Spotify Premium requis"
                Problem.NETWORK -> "Pas de connexion"
                else -> "Rien ne joue"
            },
            color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            when (problem) {
                Problem.PREMIUM -> "Spotify ne laisse contrôler la lecture qu'avec un compte Premium."
                Problem.NETWORK -> "Island Music réessaie toute seule."
                else -> "Spotify est fermé partout, ou Android l'a coupé sur ce téléphone."
            },
            color = Color.White.copy(alpha = .6f), fontSize = 15.sp, modifier = Modifier.padding(horizontal = 24.dp),
        )
        Spacer(Modifier.height(22.dp))
        if (problem != Problem.PREMIUM) {
            Pill(if (reviving) "Relance en cours…" else "Relancer Spotify sur ce téléphone", Green, Color.Black, enabled = !reviving) {
                reviving = true
                scope.launch { revive(ctx); reviving = false }
            }
            Spacer(Modifier.height(10.dp))
            Pill("Choisir un appareil", Color.White.copy(alpha = .12f), Color.White, onClick = openDevices)
        }
    }
}

/**
 * Brings Spotify back after Android killed it, without leaving this app: a "play" media button sent
 * straight to Spotify restarts its player service and resumes. If it still doesn't show up, open it.
 */
private suspend fun revive(ctx: Context) {
    fun key(action: Int) = Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(SPOTIFY)
        .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(action, KeyEvent.KEYCODE_MEDIA_PLAY))
    runCatching { ctx.sendBroadcast(key(KeyEvent.ACTION_DOWN)); ctx.sendBroadcast(key(KeyEvent.ACTION_UP)) }
    repeat(8) {
        delay(800)
        Spotify.refresh()
        if (Spotify.playback.value != null) return
    }
    Spotify.refreshDevices()
    val phone = Spotify.devices.value.firstOrNull { it.type.equals("Smartphone", true) }
    if (phone != null) { Spotify.transfer(phone); return }
    ctx.packageManager.getLaunchIntentForPackage(SPOTIFY)?.let { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

// ---- layouts

@Composable
private fun Portrait(pb: Playback, t: Track, cover: android.graphics.Bitmap?, accent: Color, extras: @Composable () -> Unit) {
    var view by remember { mutableIntStateOf(0) } // 0 cover, 1 lyrics, 2 queue
    BackHandler(view != 0) { view = 0 }
    Column(Modifier.fillMaxSize().padding(top = 12.dp, bottom = 8.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Crossfade(view, animationSpec = tween(320), label = "view") { v ->
                when (v) {
                    1 -> LyricsPanel(t, pb, big = false)
                    2 -> QueuePanel(pb)
                    else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Cover(cover, pb.playing, Modifier.fillMaxWidth()) }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        TitleRow(t)
        Spacer(Modifier.height(12.dp))
        Scrubber(pb, t.durationMs)
        Spacer(Modifier.height(4.dp))
        Controls(pb, accent)
        Spacer(Modifier.height(10.dp))
        VolumeBar(pb)
        Spacer(Modifier.height(12.dp))
        val lyricsOn by Spotify.lyricsOn.collectAsState()
        TabRow(Modifier, lyricsOn, view == 1, view == 2, { view = if (view == 1) 0 else 1 }, { view = if (view == 2) 0 else 2 }, extras)
    }
}

/**
 * Lyrics / queue on the left, library, device and settings on the right. On a narrow screen, or with Android's big
 * text, the words don't fit: they become icons, so the last button (settings) is never squeezed off the edge.
 */
@Composable
internal fun TabRow(modifier: Modifier, lyrics: Boolean, onLyrics: Boolean, onQueue: Boolean, tapLyrics: () -> Unit, tapQueue: () -> Unit, extras: @Composable () -> Unit) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val style = MaterialTheme.typography.bodyLarge.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val d = LocalDensity.current
        val words = (if (lyrics) listOf("Paroles") else emptyList()) + "File d'attente"
        // the pills (text + 32 dp each), the three round buttons, the gaps
        val need = with(d) { words.sumOf { measurer.measure(it, style, maxLines = 1).size.width }.toDp() } + 32.dp * words.size + 120.dp + 8.dp * (words.size + 3)
        val text = need <= maxWidth
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (text) {
                if (lyrics) TabPill("Paroles", onLyrics, tapLyrics)
                TabPill("File d'attente", onQueue, tapQueue)
            } else {
                if (lyrics) TabIcon("Paroles", MIcons.Rounded.Lyrics, onLyrics, tapLyrics)
                TabIcon("File d'attente", MIcons.AutoMirrored.Rounded.QueueMusic, onQueue, tapQueue)
            }
            Spacer(Modifier.weight(1f))
            extras()
        }
    }
}

/** The row's three buttons, for the screen tests. */
@Composable
internal fun TestExtras() { LibraryButton(); DeviceButton(Device("", "S23", "Smartphone", true, 50, true)) { }; GearButton { } }

@Composable
private fun TabIcon(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, on: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(if (on) Color.White else Color.White.copy(alpha = .1f), tween(220), label = "ti")
    val fg by animateColorAsState(if (on) Color.Black else Color.White.copy(alpha = .85f), tween(220), label = "tj")
    Tap(40.dp, label, onClick) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(18.dp)).background(bg), contentAlignment = Alignment.Center) {
            androidx.compose.material3.Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun Landscape(pb: Playback, t: Track, cover: android.graphics.Bitmap?, accent: Color, extras: @Composable () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    Row(Modifier.fillMaxSize().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.fillMaxHeight().weight(.46f), verticalArrangement = Arrangement.Center) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Cover(cover, pb.playing, Modifier.size(140.dp))
                Spacer(Modifier.width(18.dp))
                Box(Modifier.weight(1f)) { TitleRow(t) }
            }
            Spacer(Modifier.height(18.dp))
            Scrubber(pb, t.durationMs)
            Spacer(Modifier.height(4.dp))
            Controls(pb, accent)
            Spacer(Modifier.height(10.dp))
            VolumeBar(pb)
        }
        Spacer(Modifier.width(36.dp))
        Column(Modifier.fillMaxHeight().weight(.54f)) {
            val lyricsOn by Spotify.lyricsOn.collectAsState()
            LaunchedEffect(lyricsOn) { if (!lyricsOn) tab = 1 }
            TabRow(Modifier.padding(top = 8.dp), lyricsOn, tab == 0, tab == 1, { tab = 0 }, { tab = 1 }, extras)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Crossfade(tab, animationSpec = tween(300), label = "tab") { if (it == 1) QueuePanel(pb) else LyricsPanel(t, pb, big = true) }
            }
        }
    }
}

@Composable
private fun Cover(b: android.graphics.Bitmap?, playing: Boolean, modifier: Modifier) {
    val sc by animateFloatAsState(if (playing) 1f else .9f, tween(450, easing = FastOutSlowInEasing), label = "cs")
    Crossfade(b, animationSpec = tween(450), label = "cover", modifier = modifier) { bmp ->
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).graphicsLayer { scaleX = sc; scaleY = sc }
                .clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = .08f))
        ) { if (bmp != null) Image(bmp.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}

/**
 * A line that scrolls like a car radio when it's too long, with soft faded edges so the text
 * slips in and out instead of being cut. Short text just sits still.
 */
@Composable
private fun Marquee(text: String, color: Color, textSize: androidx.compose.ui.unit.TextUnit, weight: FontWeight = FontWeight.Normal, modifier: Modifier = Modifier) {
    val style = TextStyle(color = color, fontSize = textSize, fontWeight = weight)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val fade = with(LocalDensity.current) { 18.dp.toPx() }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val textW = remember(text, style) { measurer.measure(text, style, maxLines = 1, softWrap = false).size.width }
        val overflow = textW > constraints.maxWidth
        Box(
            Modifier.fillMaxWidth().clipToBounds()
                .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    if (overflow) {
                        val w = size.width
                        drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(
                            0f to Color.Transparent, fade / w to Color.Black, 1f - fade / w to Color.Black, 1f to Color.Transparent,
                        ), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
                    }
                },
        ) {
            if (overflow) Text(
                text, style = style, maxLines = 1, softWrap = false,
                modifier = Modifier.padding(horizontal = 6.dp).basicMarquee(
                    iterations = Int.MAX_VALUE, initialDelayMillis = 3000, repeatDelayMillis = 3500,
                    spacing = androidx.compose.foundation.MarqueeSpacing(48.dp), velocity = 38.dp,
                ),
            ) else Text(text, style = style, maxLines = 1)
        }
    }
}

@Composable
private fun TitleRow(t: Track) {
    val liked by Spotify.liked.collectAsState()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            BlurSwap(t.name) { Marquee(it, Color.White, 22.sp, FontWeight.Bold) }
            BlurSwap(t.artists.joinToString(", ")) { Marquee(it, Color.White.copy(alpha = .62f), 16.sp) }
        }
        Tap(46.dp, if (liked == true) "Retirer des titres likés" else "Ajouter aux titres likés", { Spotify.toggleLike() }) {
            HeartIcon(liked == true, Color.White.copy(alpha = .6f), Green, 26.dp)
        }
    }
}

@Composable
private fun Scrubber(pb: Playback, dur: Long) {
    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(pb.playing) { while (pb.playing) withFrameMillis { frame = it } }
    frame.let { }
    val d = dur.coerceAtLeast(1)
    val pos = pb.position()
    var scrub by remember { mutableFloatStateOf(-1f) }
    val frac = if (scrub >= 0f) scrub else pos.toFloat() / d
    val h by animateFloatAsState(if (scrub >= 0f) 10f else 6f, tween(160), label = "sh")
    Column {
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(28.dp)
                .pointerInput(d) { detectTapGestures { o -> Spotify.seek(((o.x / size.width).coerceIn(0f, 1f) * d).toLong()) } }
                .pointerInput(d) {
                    detectHorizontalDragGestures(
                        onDragStart = { o -> scrub = (o.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = { Spotify.seek((scrub * d).toLong()); scrub = -1f },
                        onDragCancel = { scrub = -1f },
                    ) { ch, dx -> ch.consume(); scrub = (scrub + dx / size.width).coerceIn(0f, 1f) }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(Modifier.fillMaxWidth().height(h.dp).clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = .18f))) {
                Box(Modifier.fillMaxWidth(frac.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(6.dp)).background(Color.White))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(fmt((frac * d).toLong()), color = Color.White.copy(alpha = .5f), fontSize = 12.sp, style = Num)
            Text("-" + fmt(d - (frac * d).toLong()), color = Color.White.copy(alpha = .5f), fontSize = 12.sp, style = Num)
        }
    }
}

@Composable
private fun Controls(pb: Playback, accent: Color) {
    var nextT by remember { mutableIntStateOf(0) }
    var prevT by remember { mutableIntStateOf(0) }
    val on = lerp(accent, Color.White, .3f)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Tap(52.dp, "Aléatoire", { Spotify.toggleShuffle() }) { ShuffleIcon(pb.shuffle, Color.White.copy(alpha = .55f), on, 28.dp) }
        Tap(64.dp, "Précédent", { prevT++; Spotify.prev() }) { SkipIcon(false, prevT, Color.White, 38.dp) }
        Tap(78.dp, if (pb.playing) "Pause" else "Lecture", { Spotify.playPause() }) {
            Box(Modifier.size(72.dp).clip(RoundedCornerShape(36.dp)).background(Color.White), contentAlignment = Alignment.Center) {
                PlayPauseIcon(pb.playing, Color.Black, 34.dp)
            }
        }
        Tap(64.dp, "Suivant", { nextT++; Spotify.next() }) { SkipIcon(true, nextT, Color.White, 38.dp) }
        Tap(52.dp, "Répéter", { Spotify.cycleRepeat() }) { RepeatIcon(pb.repeat, Color.White.copy(alpha = .55f), on, 26.dp) }
    }
}

/**
 * Volume of the device that's actually playing: the PC / speaker / TV through Spotify Connect,
 * or the phone's media volume when the phone itself plays.
 */
@Composable
private fun VolumeBar(pb: Playback) {
    val ctx = LocalContext.current
    val am = remember { ctx.getSystemService(AudioManager::class.java) }
    val dev = pb.device ?: return
    val local = isThisPhone(ctx, dev)
    val canRemote = !local && dev.supportsVolume && dev.volume != null
    val max = remember { am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var localVol by remember { mutableIntStateOf(am.getStreamVolume(AudioManager.STREAM_MUSIC)) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(local) { while (local) { if (!dragging) localVol = am.getStreamVolume(AudioManager.STREAM_MUSIC); delay(500) } }
    val target = when {
        local -> localVol.toFloat() / max
        canRemote -> (dev.volume ?: 0) / 100f
        else -> 0f
    }
    val f by animateFloatAsState(target, tween(120), label = "v")
    fun set(x: Float, w: Float) {
        val k = (x / w).coerceIn(0f, 1f)
        if (local) { localVol = (k * max).toInt(); am.setStreamVolume(AudioManager.STREAM_MUSIC, localVol, 0) }
        else if (canRemote) Spotify.setVolume((k * 100).toInt())
    }
    Column(Modifier.graphicsLayer { alpha = if (local || canRemote) 1f else .4f }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val pcMix = Pc.configured && dev?.type.equals("Computer", true)
            if (pcMix) Tap(36.dp, "Volume des apps du PC", { Pc.mixerOpen.value = true }) {
                Box(Modifier.size(32.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = .12f)), contentAlignment = Alignment.Center) {
                    SpeakerIcon(Color.White, 16.dp, 2)
                }
            } else SpeakerIcon(Color.White.copy(alpha = .55f), 18.dp, 0)
            Spacer(Modifier.width(12.dp))
            BoxWithConstraints(
                Modifier.weight(1f).height(28.dp)
                    .pointerInput(local, canRemote) { detectTapGestures { o -> set(o.x, size.width.toFloat()) } }
                    .pointerInput(local, canRemote) {
                        detectHorizontalDragGestures(
                            onDragStart = { dragging = true }, onDragEnd = { dragging = false }, onDragCancel = { dragging = false },
                        ) { ch, _ -> ch.consume(); set(ch.position.x, size.width.toFloat()) }
                    },
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = .18f))) {
                    Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = .9f)))
                }
            }
            Spacer(Modifier.width(12.dp))
            SpeakerIcon(Color.White.copy(alpha = .55f), 18.dp, 2)
        }
        Text(
            when {
                local -> "Volume du téléphone"
                canRemote -> "Volume de ${dev.name}"
                else -> "Volume non réglable sur ${dev.name}"
            },
            color = Color.White.copy(alpha = .45f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 30.dp),
        )
    }
}

@Composable
private fun TabPill(label: String, on: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(if (on) Color.White else Color.White.copy(alpha = .1f), tween(220), label = "tp")
    val fg by animateColorAsState(if (on) Color.Black else Color.White.copy(alpha = .75f), tween(220), label = "tf")
    val click by rememberUpdatedState(onClick)
    Box(
        Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(bg)
            .pointerInput(Unit) { detectTapGestures { click() } }.padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
}

// ---- lyrics

@Composable
private fun LyricsPanel(t: Track, pb: Playback, big: Boolean) {
    val state by produceState<Pair<String, Lyrics?>?>(null, t.id) { value = t.id to LyricsFinder.find(t) }
    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(pb.playing) { while (pb.playing) withFrameMillis { frame = it } }
    frame.let { }
    val shift by Spotify.lyricsShift.collectAsState()
    val ly = state?.takeIf { it.first == t.id }?.second
    when {
        state == null || state?.first != t.id -> Center("Recherche des paroles…")
        ly == null -> Center("Pas de paroles trouvées pour ce titre")
        ly.instrumental -> Center("Instrumental ♪")
        ly.synced != null -> Karaoke(ly.synced, pb.position() + shift, big)
        else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 16.dp)) {
            Text("Paroles non synchronisées", color = Color.White.copy(alpha = .4f), fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            Text(ly.plain ?: "", color = Color.White.copy(alpha = .85f), fontSize = if (big) 22.sp else 19.sp, lineHeight = if (big) 32.sp else 28.sp,
                fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun Center(t: String) = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Text(t, color = Color.White.copy(alpha = .4f), fontSize = 17.sp)
}

/** Karaoke: current line bright, auto-scroll, edges faded, tap a line to jump there. */
@Composable
private fun Karaoke(lines: List<Pair<Long, String>>, pos: Long, big: Boolean) {
    val idx = max(0, lines.indexOfLast { it.first <= pos + 250 })
    val state = rememberLazyListState()
    LaunchedEffect(idx, lines) { state.animateScrollToItem(max(0, idx - 1)) }
    LazyColumn(
        state = state,
        contentPadding = PaddingValues(vertical = 40.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(Brush.verticalGradient(0f to Color.Transparent, .12f to Color.Black, .82f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
            },
    ) {
        items(lines.size) { i ->
            val cur = i == idx
            val col by animateColorAsState(
                when { cur -> Color.White; i < idx -> Color.White.copy(alpha = .25f); else -> Color.White.copy(alpha = .45f) }, tween(380), label = "c")
            val sc by animateFloatAsState(if (cur) 1f else .92f, tween(380, easing = FastOutSlowInEasing), label = "s")
            Text(
                lines[i].second.ifBlank { "♪" }, color = col, fontSize = if (big) 30.sp else 26.sp, fontWeight = FontWeight.Bold,
                lineHeight = if (big) 36.sp else 32.sp,
                modifier = Modifier.fillMaxWidth()
                    .graphicsLayer { scaleX = sc; scaleY = sc; transformOrigin = TransformOrigin(0f, .5f) }
                    .pointerInput(i) { detectTapGestures { Spotify.seek(lines[i].first) } },
            )
        }
    }
}

// ---- queue, with covers

@Composable
private fun QueuePanel(pb: Playback) {
    val q by Spotify.queue.collectAsState()
    LaunchedEffect(pb.track?.id) { Spotify.refreshQueue() }
    if (q.isEmpty()) { Center("File d'attente vide"); return }
    LazyColumn(contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxSize()) {
        item {
            pb.track?.let { cur ->
                Text("En cours", color = Color.White.copy(alpha = .5f), fontSize = 13.sp, modifier = Modifier.padding(start = 10.dp, bottom = 4.dp))
                QueueRow(cur, current = true, playing = pb.playing) {}
                Text("À suivre", color = Color.White.copy(alpha = .5f), fontSize = 13.sp, modifier = Modifier.padding(start = 10.dp, top = 12.dp, bottom = 4.dp))
            }
        }
        items(q.size) { i -> QueueRow(q[i], current = false, playing = false) { Spotify.playFromQueue(i) } }
    }
}

@Composable
private fun QueueRow(t: Track, current: Boolean, playing: Boolean, onTap: () -> Unit) {
    val img by produceState(Covers.cached(t.thumb), t.thumb) { value = Covers.load(t.thumb) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (current) Color.White.copy(alpha = .1f) else Color.Transparent)
            .pointerInput(t.id) { detectTapGestures { onTap() } }.padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = .08f))) {
            Crossfade(img, animationSpec = tween(250), label = "qi") { b ->
                if (b != null) Image(b.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(t.name, color = Color.White, fontSize = 16.sp, fontWeight = if (current) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(t.artists.joinToString(", "), color = Color.White.copy(alpha = .5f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (current) Equalizer(playing, Green, 18.dp)
    }
}

// ---- devices

@Composable
private fun DeviceSheet(close: () -> Unit) {
    val ctx = LocalContext.current
    val list by Spotify.devices.collectAsState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { while (true) { Spotify.refreshDevices(); delay(3000) } }
    Sheet(close) {
        Text("Écouter sur", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        if (list.isEmpty()) Text("Aucun appareil Spotify ouvert. Ouvre Spotify sur un appareil, ou relance-le ici.",
            color = Color.White.copy(alpha = .6f), fontSize = 14.sp)
        list.forEach { d ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (d.active) Green.copy(alpha = .15f) else Color.White.copy(alpha = .06f))
                    .pointerInput(d.id) { detectTapGestures { Spotify.transfer(d); close() } }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DeviceIcon(d.type, if (d.active) Green else Color.White, 22.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(d.name, color = if (d.active) Green else Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(if (d.active) "En cours d'écoute" else d.type, color = Color.White.copy(alpha = .5f), fontSize = 13.sp)
                }
                if (d.active) Equalizer(true, Green, 18.dp)
            }
        }
        Pill("Relancer Spotify sur ce téléphone", Color.White.copy(alpha = .12f), Color.White, modifier = Modifier.fillMaxWidth()) {
            scope.launch { revive(ctx) }
        }
    }
}

@Composable
private fun Sheet(close: () -> Unit, content: @Composable () -> Unit) {
    BackHandler { close() }
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = .6f)).pointerInput(Unit) { detectTapGestures { close() } },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier.widthIn(max = 520.dp).fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).padding(10.dp)
                .clip(RoundedCornerShape(30.dp)).background(Color(0xFF1A1B1F))
                .pointerInput(Unit) { detectTapGestures { } }
                .verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) { content() }
    }
}

// ---- small drawings

@Composable
private fun DeviceIcon(type: String, color: Color, size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val st = Stroke(w * .09f, cap = StrokeCap.Round)
        when (type.lowercase()) {
            "computer" -> {
                drawRoundRect(color, Offset(w * .1f, w * .16f), Size(w * .8f, w * .52f), androidx.compose.ui.geometry.CornerRadius(w * .08f), style = st)
                drawLine(color, Offset(w * .3f, w * .84f), Offset(w * .7f, w * .84f), w * .09f, StrokeCap.Round)
            }
            "smartphone" -> drawRoundRect(color, Offset(w * .28f, w * .08f), Size(w * .44f, w * .84f), androidx.compose.ui.geometry.CornerRadius(w * .1f), style = st)
            "tv" -> {
                drawRoundRect(color, Offset(w * .06f, w * .18f), Size(w * .88f, w * .56f), androidx.compose.ui.geometry.CornerRadius(w * .06f), style = st)
                drawLine(color, Offset(w * .36f, w * .88f), Offset(w * .64f, w * .88f), w * .09f, StrokeCap.Round)
            }
            "" -> drawCircle(color, w * .3f, style = st)
            else -> { // speaker & co
                drawRoundRect(color, Offset(w * .22f, w * .08f), Size(w * .56f, w * .84f), androidx.compose.ui.geometry.CornerRadius(w * .12f), style = st)
                drawCircle(color, w * .14f, Offset(w * .5f, w * .6f), style = st)
                drawCircle(color, w * .05f, Offset(w * .5f, w * .26f))
            }
        }
    }
}

@Composable
private fun SpeakerIcon(color: Color, size: Dp, waves: Int) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val p = Path().apply {
            moveTo(w * .1f, w * .38f); lineTo(w * .3f, w * .38f); lineTo(w * .52f, w * .18f)
            lineTo(w * .52f, w * .82f); lineTo(w * .3f, w * .62f); lineTo(w * .1f, w * .62f); close()
        }
        drawPath(p, color)
        val st = Stroke(w * .08f, cap = StrokeCap.Round)
        if (waves >= 1) drawArc(color, -45f, 90f, false, Offset(w * .36f, w * .34f), Size(w * .32f, w * .32f), style = st)
        if (waves >= 2) drawArc(color, -45f, 90f, false, Offset(w * .16f, w * .14f), Size(w * .72f, w * .72f), style = st)
    }
}

/**
 * Apple Music–style living background: the cover, heavily blurred, flows out of the centre in layers
 * (a slow flight into depth). Bass hits push the layers forward, swell them and light the centre.
 */
@Composable
private fun DepthBackdrop(cover: android.graphics.Bitmap?, accent: Color, playing: Boolean) {
    val bassRaw by Bass.level.collectAsState()
    val bass by animateFloatAsState(bassRaw, spring(1f, 420f), label = "bass")
    val img = remember(cover) { cover?.let { android.graphics.Bitmap.createScaledBitmap(it, 96, 96, true).asImageBitmap() } }
    val speed by animateFloatAsState(if (playing) 1f else .2f, tween(1600), label = "spd")
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) withFrameMillis { t ->
            if (last != 0L) phase += (t - last) / 1000f * speed * (1f + bass * 2.2f)
            last = t
        }
    }
    val glowCol by animateColorAsState(lerp(accent, Color.White, .25f), tween(1500), label = "glow")
    Box(Modifier.fillMaxSize()) {
        Crossfade(img, animationSpec = tween(1400), label = "bg") { im ->
            Canvas(
                Modifier.fillMaxSize().graphicsLayer {
                    renderEffect = androidx.compose.ui.graphics.BlurEffect(110f, 110f, androidx.compose.ui.graphics.TileMode.Mirror)
                }
            ) {
                val w = size.width; val h = size.height
                val c = Offset(w / 2, h / 2)
                val base = max(w, h)
                if (im == null) {
                    drawRect(Brush.radialGradient(listOf(accent, Color.Black), c, base * .7f))
                    return@Canvas
                }
                fun layer(scale: Float, rot: Float, alpha: Float) {
                    if (alpha <= 0f) return
                    val s = base * scale
                    withTransform({ rotate(rot, c) }) {
                        drawImage(im, dstOffset = androidx.compose.ui.unit.IntOffset((c.x - s / 2).toInt(), (c.y - s / 2).toInt()),
                            dstSize = androidx.compose.ui.unit.IntSize(s.toInt(), s.toInt()), alpha = alpha)
                    }
                }
                // backdrop that fills everything, turning slowly
                layer(2.6f, phase * 4f, 1f)
                // the tunnel: layers born small in the centre, growing towards you and fading at the edges
                val n = 5
                for (i in 0 until n) {
                    val k = ((phase * .07f + i.toFloat() / n) % 1f)
                    val sc = (.25f + k * 2.4f) * (1f + bass * .18f)
                    val al = kotlin.math.sin(k * Math.PI.toFloat()).coerceAtLeast(0f) * .85f
                    layer(sc, (if (i % 2 == 0) 1 else -1) * phase * 9f + i * 72f, al)
                }
            }
        }
        // light in the centre that breathes with the bass, darker edges for depth and readability
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2, size.height / 2)
            val r = max(size.width, size.height)
            drawRect(Brush.radialGradient(listOf(glowCol.copy(alpha = .08f + .32f * bass), Color.Transparent), c, r * (.35f + .15f * bass)))
            drawRect(Brush.radialGradient(0f to Color.Transparent, .55f to Color.Black.copy(alpha = .25f), 1f to Color.Black.copy(alpha = .75f), center = c, radius = r * .75f))
            drawRect(Color.Black.copy(alpha = .22f))
        }
    }
}

/** Soft blobs in the cover's colour drifting slowly while music plays. */
@Composable
private fun MovingBackdrop(accent: Color, playing: Boolean) {
    val inf = rememberInfiniteTransition(label = "bd")
    val t by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(18_000, easing = LinearEasing)), label = "t")
    val pulse by inf.animateFloat(.9f, 1.08f, infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "p")
    val amt by animateFloatAsState(if (playing) 1f else .35f, tween(1200), label = "amt")
    val col by animateColorAsState(accent, tween(1200), label = "col")
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width; val h = size.height
        val a = t * 2f * Math.PI.toFloat()
        val r = max(w, h)
        fun blob(cx: Float, cy: Float, rad: Float, alpha: Float) =
            drawCircle(Brush.radialGradient(listOf(col.copy(alpha = alpha), Color.Transparent), Offset(cx, cy), rad), rad, Offset(cx, cy))
        val k = 1f + (pulse - 1f) * amt
        blob(w * (.22f + .08f * kotlin.math.cos(a) * amt), h * (.3f + .08f * kotlin.math.sin(a) * amt), r * .6f * k, .38f)
        blob(w * (.8f + .07f * kotlin.math.sin(a * 1.3f) * amt), h * (.72f + .06f * kotlin.math.cos(a * .8f) * amt), r * .55f * (2f - k), .26f)
        blob(w * (.55f + .1f * kotlin.math.cos(a * .7f + 1f) * amt), h * (.1f + .05f * kotlin.math.sin(a * 1.1f) * amt), r * .4f, .18f)
    }
}

private fun fmt(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}


// ------------------------------------------------------------------ pages: clock & calendar, PC

@Composable
private fun PageDots(current: Int, n: Int, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(n) { i ->
            val w by animateFloatAsState(if (i == current) 18f else 6f, tween(260), label = "dot")
            Box(Modifier.size(w.dp, 6.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = if (i == current) .8f else .3f)))
        }
    }
}

private data class Ev(val title: String, val start: Long, val end: Long, val allDay: Boolean, val color: Int)

/** Events from the start of today to a week ahead (today's past ones too: the day timeline shows them). */
private fun loadEvents(ctx: Context): List<Ev> {
    if (ctx.checkSelfPermission(android.Manifest.permission.READ_CALENDAR) != android.content.pm.PackageManager.PERMISSION_GRANTED) return emptyList()
    val day0 = java.util.Calendar.getInstance().apply { set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0) }.timeInMillis
    val uri = android.provider.CalendarContract.Instances.CONTENT_URI.buildUpon()
        .let { android.content.ContentUris.appendId(it, day0); android.content.ContentUris.appendId(it, day0 + 8 * 86_400_000L); it.build() }
    val out = ArrayList<Ev>()
    runCatching {
        ctx.contentResolver.query(uri, arrayOf(
            android.provider.CalendarContract.Instances.TITLE, android.provider.CalendarContract.Instances.BEGIN,
            android.provider.CalendarContract.Instances.END, android.provider.CalendarContract.Instances.ALL_DAY,
            android.provider.CalendarContract.Instances.DISPLAY_COLOR,
        ), null, null, android.provider.CalendarContract.Instances.BEGIN + " ASC")?.use { c ->
            while (c.moveToNext() && out.size < 40) {
                out += Ev(c.getString(0) ?: "(sans titre)", c.getLong(1), c.getLong(2), c.getInt(3) == 1, c.getInt(4))
            }
        }
    }
    return out
}

private fun upcoming(evs: List<Ev>, now: Long) = evs.filter { it.end > now }

/** Everything a clock face may need. */
private class FaceData(
    val now: Long, val color: Color, val landscape: Boolean, val events: List<Ev>, val calOk: Boolean,
    val askCal: () -> Unit, val pb: Playback?, val cover: android.graphics.Bitmap?,
)

private val FaceNames = listOf("Calendrier", "Météo", "Ville", "Lignes", "Bulles", "Compte à rebours", "Pixel", "Néon")

private val FaceColors = listOf(0, 0xFFFFFFFF, 0xFFFF3B30, 0xFFFF9F0A, 0xFFFFD60A, 0xFF30D158, 0xFF64D2FF, 0xFF0A84FF, 0xFFBF5AF2, 0xFFFF375F)
    .map { it.toInt() }

/**
 * Time & agenda, StandBy style: the whole screen scrolls vertically from one face to the next
 * (remembered). Long-press a face to change its colour (red = night).
 */
@Composable
private fun ClockPage(pb: Playback?, cover: android.graphics.Bitmap?, accent: Color, landscape: Boolean) {
    val ctx = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { withFrameMillis { now = System.currentTimeMillis() } } }
    var calOk by remember { mutableStateOf(ctx.checkSelfPermission(android.Manifest.permission.READ_CALENDAR) == android.content.pm.PackageManager.PERMISSION_GRANTED) }
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { calOk = it }
    val events = remember(calOk, now / 300_000) { loadEvents(ctx) }
    val prefs = remember { ctx.getSharedPreferences("clock", Context.MODE_PRIVATE) }
    val n = FaceNames.size
    // endless: a huge page count, starting in the middle, so it loops both ways
    val loops = 10_000
    val vp = androidx.compose.foundation.pager.rememberPagerState(initialPage = loops / 2 * n + prefs.getInt("face3", 0).coerceIn(0, n - 1)) { loops * n }
    val cur = vp.currentPage % n
    var colors by remember { mutableStateOf(List(n) { prefs.getInt("fc3_$it", 0) }) }
    var picking by remember { mutableStateOf(false) }
    var showName by remember { mutableStateOf(false) }
    LaunchedEffect(vp.settledPage) { prefs.edit().putInt("face3", vp.settledPage % n).apply(); showName = true; delay(1400); showName = false }

    // centered on the whole screen (not just the space between the status bar and the page dots)
    var shiftY by remember { mutableFloatStateOf(0f) }
    Box(Modifier.fillMaxSize().onGloballyPositioned {
        val root = it.findRootCoordinates().size
        shiftY = root.height / 2f - it.boundsInRoot().center.y
    }) {
        androidx.compose.foundation.pager.VerticalPager(vp, Modifier.fillMaxSize().graphicsLayer { translationY = shiftY }, beyondViewportPageCount = 0, key = { it }) { page ->
            val i = page % n
            val c = colors[i].let { if (it == 0) lerp(accent, Color.White, .2f) else Color(it) }
            val d = FaceData(now, c, landscape, events, calOk, { ask.launch(android.Manifest.permission.READ_CALENDAR) }, pb, cover)
            Box(
                Modifier.fillMaxSize().padding(vertical = 18.dp)
                    .pointerInput(i) { detectTapGestures(onLongPress = { picking = true }) },
                contentAlignment = Alignment.Center,
            ) {
                when (i) {
                    0 -> CalendarFace(d)
                    1 -> WeatherFace(d)
                    2 -> CityFace(d)
                    3 -> LinesFace(d)
                    4 -> BubbleFace(d)
                    5 -> CountdownFace(d)
                    6 -> PixelFace(d)
                    else -> NeonFace(d)
                }
            }
        }
        // which face: a rail on the right, and its name for a moment after a swipe
        Column(Modifier.align(Alignment.CenterEnd).padding(end = 2.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(n) { i ->
                val h by animateFloatAsState(if (i == cur) 16f else 5f, tween(260), label = "vd")
                Box(Modifier.size(5.dp, h.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = if (i == cur) .8f else .25f)))
            }
        }
        AnimatedVisibility(showName && !picking, Modifier.align(Alignment.TopCenter).padding(top = 6.dp), enter = fadeIn(), exit = fadeOut()) {
            Text(FaceNames[cur], color = Color.White.copy(alpha = .75f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = .12f)).padding(horizontal = 12.dp, vertical = 5.dp))
        }
        AnimatedVisibility(picking, Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp), enter = fadeIn() + androidx.compose.animation.slideInVertically { it / 2 }, exit = fadeOut()) {
            Row(
                Modifier.clip(RoundedCornerShape(28.dp)).background(Color(0xE61A1B1F)).padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                FaceColors.forEach { col ->
                    val on = colors[cur] == col
                    Box(
                        Modifier.size(32.dp).clip(RoundedCornerShape(16.dp))
                            .background(if (col == 0) androidx.compose.ui.graphics.Brush.sweepGradient(listOf(Color(0xFFFF375F), Color(0xFFFFD60A), Color(0xFF30D158), Color(0xFF0A84FF), Color(0xFFFF375F)))
                                else androidx.compose.ui.graphics.SolidColor(Color(col)))
                            .border(if (on) 3.dp else 0.dp, Color.White, RoundedCornerShape(16.dp))
                            .clickable(onClickLabel = if (col == 0) "Couleur de la pochette" else "Couleur") {
                                colors = colors.toMutableList().also { it[cur] = col }
                                prefs.edit().putInt("fc3_$cur", col).apply()
                            },
                    )
                }
                Text("OK", color = Color.Black, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Color.White).clickable { picking = false }.padding(horizontal = 14.dp, vertical = 7.dp))
            }
        }
    }
}

// ---- helpers

private val fr = java.util.Locale.FRANCE
private fun fmt(p: String, t: Long) = java.text.SimpleDateFormat(p, fr).format(java.util.Date(t))
private fun cap(s: String) = s.replaceFirstChar { it.uppercase() }
private fun cal(t: Long) = java.util.Calendar.getInstance().apply { timeInMillis = t }

/** Hour, minute, second (with fractions) of the day. */
private data class Hms(val h: Int, val m: Int, val s: Float) {
    val hf get() = h + m / 60f + s / 3600f
}
private fun hms(t: Long): Hms = cal(t).let { Hms(it.get(java.util.Calendar.HOUR_OF_DAY), it.get(java.util.Calendar.MINUTE), it.get(java.util.Calendar.SECOND) + it.get(java.util.Calendar.MILLISECOND) / 1000f) }

@Composable
private fun Card(modifier: Modifier, content: @Composable BoxScope.() -> Unit) =
    Box(modifier.clip(RoundedCornerShape(32.dp)).background(Color.White.copy(alpha = .08f)).padding(18.dp), content = content)

@Composable
private fun EventList(d: FaceData, max: Int, modifier: Modifier = Modifier) {
    val list = upcoming(d.events, d.now).take(max)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            !d.calOk -> Text("Afficher mon agenda", color = d.color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { d.askCal() }.padding(vertical = 4.dp))
            list.isEmpty() -> Text("Rien de prévu cette semaine", color = Color.White.copy(alpha = .45f), fontSize = 13.sp)
            else -> list.forEach { e ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(4.dp, 28.dp).clip(RoundedCornerShape(2.dp)).background(if (e.color != 0) Color(e.color) else d.color))
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(e.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(evWhen(e, d.now), color = Color.White.copy(alpha = .55f), fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun FlipDigit(ch: Char, w: Dp, h: Dp, color: Color) {
    var shown by remember { mutableStateOf(ch) }
    var prev by remember { mutableStateOf(ch) }
    val k = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(ch) {
        if (ch != shown) { prev = shown; shown = ch; k.snapTo(0f); k.animateTo(1f, tween(620, easing = FastOutSlowInEasing)) }
    }
    val card = Color(0xFF1C1C1F)
    val fs = (h.value * .7f).sp
    val digitStyle = TextStyle(
        color = color, fontSize = fs, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum", lineHeight = fs,
        platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
            androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.Both),
    )
    // One layer = the whole card with its digit, clipped to the top or bottom half. All layers share
    // exactly the same geometry, so the digit sits in the same place during and after the flip.
    @Composable
    fun layer(c: Char, top: Boolean, mod: Modifier = Modifier) = Box(
        mod.size(w, h).drawWithContent {
            clipRect(top = if (top) 0f else size.height / 2f, bottom = if (top) size.height / 2f else size.height) { this@drawWithContent.drawContent() }
        }.clip(RoundedCornerShape(14.dp)).background(if (top) card else lerp(card, Color.Black, .18f)),
        contentAlignment = Alignment.Center,
    ) { Text("$c", style = digitStyle, maxLines = 1, softWrap = false) }

    val p = k.value
    Box(Modifier.size(w, h)) {
        layer(shown, true)                                  // new top, revealed under the falling flap
        layer(if (p < .5f) prev else shown, false)          // old bottom until the flap lands
        if (p < 1f) {
            if (p < .5f) layer(prev, true, Modifier.graphicsLayer { rotationX = -180f * p; cameraDistance = 14f * density })
            else layer(shown, false, Modifier.graphicsLayer { rotationX = 180f * (1f - p); cameraDistance = 14f * density })
        }
        Box(Modifier.align(Alignment.Center).fillMaxWidth().height(2.dp).background(Color.Black.copy(alpha = .7f)))
    }
}

// ---- StandBy faces (landscape: two panels side by side; portrait: stacked)

/** The black StandBy panel the faces are drawn on. */
@Composable
private fun Panel(modifier: Modifier, content: @Composable BoxScope.() -> Unit) =
    Box(
        modifier.padding(18.dp),  // nothing behind the faces: just the page's background
        content = content,
    )

/** Two halves (left/right in landscape, top/bottom in portrait), or one big panel. */
@Composable
private fun Split(d: FaceData, first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) {
    if (d.landscape) Row(Modifier.fillMaxSize().padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        first(Modifier.weight(1f).fillMaxHeight()); second(Modifier.weight(1f).fillMaxHeight())
    } else Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        first(Modifier.weight(1f).fillMaxWidth()); second(Modifier.weight(1f).fillMaxWidth())
    }
}

private val Orange = Color(0xFFFF9F0A)

/**
 * The StandBy dial: bold numerals, minute ticks, white hands with a dark core, an orange seconds hand
 * that sweeps. [label] / [sub] sit inside the dial (a city, an offset, the day…).
 */
@Composable
private fun StandbyDial(now: Long, seconds: Color, modifier: Modifier, label: String = "", sub: String = "", numerals: Boolean = true) {
    val x = hms(now)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    Canvas(modifier) {
        val r = size.minDimension / 2; val c = center
        fun p(deg: Float, k: Float) = Math.toRadians(deg - 90.0).let { Offset(c.x + r * k * kotlin.math.cos(it).toFloat(), c.y + r * k * kotlin.math.sin(it).toFloat()) }
        for (i in 0 until 60) {
            val five = i % 5 == 0
            drawLine(Color.White.copy(alpha = if (five) .9f else .35f), p(i * 6f, if (five) .9f else .93f), p(i * 6f, .98f), r * (if (five) .018f else .01f), StrokeCap.Round)
        }
        if (numerals) for (n in 1..12) {
            val lay = measurer.measure(n.toString(), TextStyle(color = Color.White, fontSize = (r * .17f / density).sp, fontWeight = FontWeight.Bold))
            val q = p(n * 30f, .74f)
            drawText(lay, topLeft = Offset(q.x - lay.size.width / 2f, q.y - lay.size.height / 2f))
        }
        if (label.isNotBlank()) {
            val lay = measurer.measure(label, TextStyle(color = Color.White.copy(alpha = .55f), fontSize = (r * .13f / density).sp, fontWeight = FontWeight.SemiBold))
            drawText(lay, topLeft = Offset(c.x - lay.size.width / 2f, c.y - r * .42f))
        }
        if (sub.isNotBlank()) {
            val lay = measurer.measure(sub, TextStyle(color = Color.White.copy(alpha = .55f), fontSize = (r * .13f / density).sp, fontWeight = FontWeight.SemiBold))
            drawText(lay, topLeft = Offset(c.x - lay.size.width / 2f, c.y + r * .28f))
        }
        fun hand(deg: Float, len: Float, w: Float) {
            drawLine(Color.White, p(deg, 0f), p(deg, .2f), w * .45f, StrokeCap.Round)
            drawLine(Color.White, p(deg, .2f), p(deg, len), w, StrokeCap.Round)
        }
        hand(((x.h % 12) + x.m / 60f) * 30f, .52f, r * .065f)
        hand((x.m + x.s / 60f) * 6f, .82f, r * .065f)
        drawLine(seconds, p(x.s * 6f + 180f, .14f), p(x.s * 6f, .9f), r * .016f, StrokeCap.Round)
        drawCircle(seconds, r * .045f, c)
        drawCircle(Color.Black, r * .02f, c)
    }
}

// 1 · Calendar: the dial + this month (StandBy's classic pair)
@Composable
private fun CalendarFace(d: FaceData) = Split(d,
    { m -> Panel(m) { StandbyDial(d.now, Orange, Modifier.fillMaxSize()) } },
    { m -> Panel(m) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            Text(fmt("MMMM", d.now).uppercase(), color = Color(0xFFFF3B30), fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.height(8.dp))
            StandbyMonth(d.now, Color(0xFFFF3B30))
        }
    } })

@Composable
private fun StandbyMonth(now: Long, today: Color) {
    val c = java.util.Calendar.getInstance(fr).apply { timeInMillis = now }
    val td = c.get(java.util.Calendar.DAY_OF_MONTH)
    c.set(java.util.Calendar.DAY_OF_MONTH, 1)
    val lead = (c.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7
    val days = c.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
    val rows = (lead + days + 6) / 7
    val pulse by rememberInfiniteTransition(label = "tdp").animateFloat(1f, 1.08f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "tdps")
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row { listOf("L", "M", "M", "J", "V", "S", "D").forEach { Text(it, color = Color.White.copy(alpha = .45f), fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center) } }
        for (row in 0 until rows) Row {
            for (col in 0 until 7) {
                val dd = row * 7 + col - lead + 1
                Box(Modifier.weight(1f).height(30.dp), contentAlignment = Alignment.Center) {
                    if (dd in 1..days) {
                        if (dd == td) Box(Modifier.size(30.dp).graphicsLayer { scaleX = pulse; scaleY = pulse }.clip(RoundedCornerShape(15.dp)).background(today))
                        Text("$dd", color = if (dd < td) Color.White.copy(alpha = .4f) else Color.White, fontSize = 15.sp,
                            fontWeight = if (dd == td) FontWeight.Bold else FontWeight.SemiBold, style = Num)
                    }
                }
            }
        }
    }
}

// 2 · Weather: the dial + the sky outside (Open-Meteo, no account)
private object Weather {
    data class Now(val city: String, val temp: Int, val code: Int, val hi: Int, val lo: Int, val day: Boolean)
    val now = kotlinx.coroutines.flow.MutableStateFlow<Now?>(null)
    @Volatile private var at = 0L

    suspend fun refresh(ctx: Context) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        if (System.currentTimeMillis() - at < 20 * 60_000L && now.value != null) return@withContext
        if (ctx.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED) return@withContext
        runCatching {
            val lm = ctx.getSystemService(android.location.LocationManager::class.java)
            val loc = lm.getProviders(true).mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time } ?: return@runCatching
            val url = "https://api.open-meteo.com/v1/forecast?latitude=${loc.latitude}&longitude=${loc.longitude}" +
                "&current=temperature_2m,weather_code,is_day&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1"
            val j = org.json.JSONObject(java.net.URL(url).readText())
            val cur = j.getJSONObject("current"); val dl = j.getJSONObject("daily")
            @Suppress("DEPRECATION")
            val city = runCatching { android.location.Geocoder(ctx, fr).getFromLocation(loc.latitude, loc.longitude, 1)?.firstOrNull()?.locality }.getOrNull() ?: ""
            now.value = Now(city, cur.getDouble("temperature_2m").roundToInt(), cur.getInt("weather_code"),
                dl.getJSONArray("temperature_2m_max").getDouble(0).roundToInt(), dl.getJSONArray("temperature_2m_min").getDouble(0).roundToInt(), cur.optInt("is_day", 1) == 1)
            at = System.currentTimeMillis()
        }
    }

    fun words(code: Int) = when (code) {
        0 -> "Ciel dégagé"; 1, 2 -> "Éclaircies"; 3 -> "Couvert"; 45, 48 -> "Brouillard"
        in 51..57 -> "Bruine"; in 61..67, in 80..82 -> "Pluie"; in 71..77, 85, 86 -> "Neige"; in 95..99 -> "Orage"; else -> "—"
    }
}

/** A little animated sky: the sun turns, clouds drift, rain and snow fall. */
@Composable
private fun SkyIcon(code: Int, day: Boolean, modifier: Modifier) {
    val t by rememberInfiniteTransition(label = "sky").animateFloat(0f, 1f, infiniteRepeatable(tween(6000, easing = LinearEasing)), label = "skyt")
    Canvas(modifier) {
        val w = size.width; val h = size.height; val u = minOf(w, h)
        val sunny = code <= 2; val cloudy = code >= 1; val wet = code in 51..67 || code in 80..82 || code >= 95; val snow = code in 71..77 || code == 85 || code == 86
        if (sunny) {
            val c = Offset(w * .4f, h * .38f)
            if (day) {
                rotate(t * 360f, c) { for (i in 0 until 8) { val a = Math.toRadians(i * 45.0); drawLine(Color(0xFFFFD60A), c + Offset((u * .26f * kotlin.math.cos(a)).toFloat(), (u * .26f * kotlin.math.sin(a)).toFloat()), c + Offset((u * .36f * kotlin.math.cos(a)).toFloat(), (u * .36f * kotlin.math.sin(a)).toFloat()), u * .05f, StrokeCap.Round) } }
                drawCircle(Color(0xFFFFD60A), u * .19f, c)
            } else {
                drawCircle(Color(0xFFE5E5EA), u * .2f, c)
                drawCircle(Color.Black, u * .17f, c + Offset(u * .09f, -u * .06f))
            }
        }
        if (cloudy) {
            val dx = kotlin.math.sin(t * 2 * Math.PI).toFloat() * u * .05f
            val base = Offset(w * .55f + dx, h * .58f)
            val col = Color.White.copy(alpha = .92f)
            drawCircle(col, u * .17f, base + Offset(-u * .18f, u * .02f)); drawCircle(col, u * .23f, base); drawCircle(col, u * .15f, base + Offset(u * .2f, u * .05f))
            drawRoundRect(col, Offset(base.x - u * .33f, base.y), Size(u * .66f, u * .17f), androidx.compose.ui.geometry.CornerRadius(u * .09f))
        }
        if (wet || snow) for (i in 0 until 6) {
            val ph = (t * (if (snow) 1.5f else 4f) + i / 6f) % 1f
            val x0 = w * (.3f + i * .08f); val y0 = h * (.75f + ph * .25f)
            if (snow) drawCircle(Color.White.copy(alpha = 1f - ph), u * .025f, Offset(x0, y0))
            else drawLine(Color(0xFF64D2FF).copy(alpha = 1f - ph), Offset(x0, y0), Offset(x0 - u * .03f, y0 + u * .07f), u * .025f, StrokeCap.Round)
        }
    }
}

@Composable
private fun WeatherFace(d: FaceData) {
    val ctx = LocalContext.current
    val wx by Weather.now.collectAsState()
    var granted by remember { mutableStateOf(ctx.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED) }
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(granted) { while (granted) { Weather.refresh(ctx); delay(10 * 60_000L) } }
    Split(d,
        { m -> Panel(m) { StandbyDial(d.now, Orange, Modifier.fillMaxSize()) } },
        { m -> Panel(m) {
            val w = wx
            if (!granted) Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                SkyIcon(1, true, Modifier.size(90.dp))
                Pill("Afficher la météo", Color.White, Color.Black) { ask.launch(android.Manifest.permission.ACCESS_COARSE_LOCATION) }
            } else if (w == null) Box(Modifier.align(Alignment.Center)) { LoadingDots() }
            else Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                Text(w.city.ifBlank { "Ici" }, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("${w.temp}°", color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Medium, style = Num, lineHeight = 66.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SkyIcon(w.code, w.day, Modifier.size(34.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(Weather.words(w.code), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
                Text("Max ${w.hi}° · Min ${w.lo}°", color = Color.White.copy(alpha = .6f), fontSize = 15.sp)
            }
        } })
}

// 3 · City + PC: the dial with the place inside, and the PC's load drawn like a stock chart
@Composable
private fun CityFace(d: FaceData) {
    val wx by Weather.now.collectAsState()
    val st by Pc.stats.collectAsState()
    val hist = remember { mutableStateListOf<Float>() }
    LaunchedEffect(Unit) { while (true) { if (Pc.online.value == true) Pc.refreshStats(); Pc.stats.value?.let { hist.add(it.cpu); if (hist.size > 60) hist.removeAt(0) }; delay(2000) } }
    val city = (wx?.city ?: "").take(3).uppercase().ifBlank { fmt("EEE", d.now).uppercase().take(3) }
    Split(d,
        { m -> Panel(m) { StandbyDial(d.now, Orange, Modifier.fillMaxSize(), label = city, sub = fmt("d", d.now)) } },
        { m -> Panel(m) {
            val s = st
            val up = (hist.lastOrNull() ?: 0f) <= (hist.firstOrNull() ?: 0f)
            val green = Color(0xFF30D158); val red = Color(0xFFFF453A)
            Column(Modifier.fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (up) "▲" else "▼", color = if (up) green else red, fontSize = 16.sp)
                    Spacer(Modifier.width(6.dp))
                    Text("CPU", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(s?.cpuTemp?.let { "${it.toInt()}°" } ?: "", color = if (up) green else red, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                }
                Text(Pc.pcName.collectAsState().value.ifBlank { "PC" }, color = Color.White.copy(alpha = .5f), fontSize = 15.sp)
                Canvas(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp)) {
                    if (hist.size < 2) return@Canvas
                    val w = size.width; val h = size.height
                    val pts = hist.mapIndexed { i, v -> Offset(w * i / 59f, h * (1f - v / 100f)) }
                    val line = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
                    val area = Path().apply { addPath(line); lineTo(pts.last().x, h); lineTo(pts[0].x, h); close() }
                    val col = if (up) green else red
                    drawPath(area, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(col.copy(alpha = .45f), Color.Transparent)))
                    drawLine(Color.White.copy(alpha = .25f), Offset(0f, pts[0].y), Offset(w, pts[0].y), 2f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
                    drawPath(line, col, style = Stroke(4f, join = StrokeJoin.Round))
                }
                Text(s?.let { "${it.cpu.toInt()} %" } ?: "—", color = Color.White, fontSize = 52.sp, fontWeight = FontWeight.Light, style = Num,
                    modifier = Modifier.align(Alignment.End))
            }
        } })
}

// 4 · Lines: one big dial, long lines from the middle to the edges, the day in red
@Composable
private fun LinesFace(d: FaceData) = Panel(Modifier.fillMaxSize()) {
    val x = hms(d.now)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val col = d.color
    Canvas(Modifier.fillMaxSize()) {
        val c = center; val w = size.width; val h = size.height
        val r = minOf(w, h) / 2
        fun edge(deg: Float): Offset {  // where a ray from the centre leaves the panel
            val a = Math.toRadians(deg - 90.0); val dx = kotlin.math.cos(a).toFloat(); val dy = kotlin.math.sin(a).toFloat()
            val k = minOf(if (dx != 0f) (w / 2) / kotlin.math.abs(dx) else Float.MAX_VALUE, if (dy != 0f) (h / 2) / kotlin.math.abs(dy) else Float.MAX_VALUE)
            return Offset(c.x + dx * k, c.y + dy * k)
        }
        for (i in 0 until 60) {
            val e = edge(i * 6f)
            val five = i % 5 == 0
            val start = c + (e - c) * (if (five) .55f else .9f)
            if (i % 15 != 0) drawLine(Color.White.copy(alpha = if (five) .55f else .25f), start, e, if (five) 3f else 2f, StrokeCap.Round)
        }
        for ((n, deg) in listOf(12 to 0f, 3 to 90f, 6 to 180f, 9 to 270f)) {
            val e = edge(deg); val q = c + (e - c) * .72f
            val lay = measurer.measure("$n", TextStyle(color = Color.White, fontSize = (r * .2f / density).sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp))
            drawText(lay, topLeft = Offset(q.x - lay.size.width / 2f, q.y - lay.size.height / 2f))
        }
        val day = measurer.measure(androidx.compose.ui.text.buildAnnotatedString {
            withStyle(androidx.compose.ui.text.SpanStyle(color = Color(0xFFFF3B30))) { append(fmt("EEE", d.now).uppercase().trimEnd('.')) }
            append(" " + fmt("d", d.now))
        }, TextStyle(color = Color.White, fontSize = (r * .11f / density).sp, fontWeight = FontWeight.SemiBold))
        drawText(day, topLeft = Offset(c.x + r * .42f, c.y - day.size.height / 2f))
        fun hand(deg: Float, len: Float, wd: Float) {
            val a = Math.toRadians(deg - 90.0); val dir = Offset(kotlin.math.cos(a).toFloat(), kotlin.math.sin(a).toFloat())
            drawLine(Color.White, c, c + dir * (r * .18f), wd * .45f, StrokeCap.Round)
            drawLine(Color.White, c + dir * (r * .18f), c + dir * (r * len), wd, StrokeCap.Round)
        }
        hand(((x.h % 12) + x.m / 60f) * 30f, .5f, r * .055f)
        hand((x.m + x.s / 60f) * 6f, .85f, r * .055f)
        val a = Math.toRadians(x.s * 6.0 - 90); val dir = Offset(kotlin.math.cos(a).toFloat(), kotlin.math.sin(a).toFloat())
        drawLine(col, c - dir * (r * .15f), c + dir * (r * .92f), r * .014f, StrokeCap.Round)
        drawCircle(col, r * .035f, c); drawCircle(Color.Black, r * .015f, c)
    }
}

// 5 · Bubbles: fat rounded digits that overlap like see-through stickers
@Composable
private fun BubbleFace(d: FaceData) = Panel(Modifier.fillMaxSize()) {
    val t = fmt("HHmm", d.now)
    val light = lerp(d.color, Color.White, .25f)
    val deep = lerp(d.color, Color.Black, .35f)
    val size = if (d.landscape) 190.sp else 130.sp
    val breathe by rememberInfiniteTransition(label = "br").animateFloat(.92f, 1f, infiniteRepeatable(tween(1000), RepeatMode.Reverse), label = "brs")
    @Composable
    fun digit(i: Int, col: Color) = androidx.compose.animation.AnimatedContent(t[i], label = "bd", transitionSpec = {
        (androidx.compose.animation.scaleIn(spring(.5f, 320f), .4f) + fadeIn()) togetherWith (androidx.compose.animation.scaleOut(tween(180), 1.4f) + fadeOut(tween(180)))
    }) { ch ->
        Text("$ch", color = col.copy(alpha = .88f), fontSize = size, fontWeight = FontWeight.Black, lineHeight = size, style = Num.copy(letterSpacing = 0.sp))
    }
    val row: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((-28).dp)) {
            digit(0, light); digit(1, deep)
            Column(Modifier.padding(horizontal = 10.dp).zIndex(2f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                repeat(2) { Box(Modifier.size(if (d.landscape) 34.dp else 24.dp).graphicsLayer { scaleX = breathe; scaleY = breathe; alpha = .75f }.clip(RoundedCornerShape(50)).background(Color(0xFFD1D1D6))) }
            }
            digit(2, deep); digit(3, light)
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { row() }
}

// 6 · Countdown: giant gradient numerals around the hands + a flip counter to the next big day
@Composable
private fun CountdownFace(d: FaceData) {
    val next = d.events.firstOrNull { !it.allDay && it.start > d.now } ?: d.events.firstOrNull { it.start > d.now }
    val xmas = java.util.Calendar.getInstance(fr).apply {
        timeInMillis = d.now; set(java.util.Calendar.MONTH, 11); set(java.util.Calendar.DAY_OF_MONTH, 25); set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
        if (timeInMillis < d.now) add(java.util.Calendar.YEAR, 1)
    }.timeInMillis
    val (title, target) = if (next != null && next.start - d.now < 3 * 86_400_000L) next.title to next.start else "Noël" to xmas
    val left = (target - d.now).coerceAtLeast(0)
    val days = left / 86_400_000L
    val (num, unit) = if (days >= 1) "%02d".format(minOf(days, 99)) to "jours" else "%02d".format(left / 3_600_000L) to "heures"
    Split(d,
        { m -> Panel(m) {
            val x = hms(d.now)
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val g = androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF64D2FF), lerp(d.color, Color.White, .5f)))
                val big = if (d.landscape) 92.sp else 80.sp
                Box(Modifier.fillMaxSize()) {
                    Text("12", style = TextStyle(brush = g, fontSize = big, fontWeight = FontWeight.Black), modifier = Modifier.align(Alignment.TopCenter))
                    Text("9", style = TextStyle(brush = g, fontSize = big, fontWeight = FontWeight.Black), modifier = Modifier.align(Alignment.CenterStart))
                    Text("3", style = TextStyle(brush = g, fontSize = big, fontWeight = FontWeight.Black), modifier = Modifier.align(Alignment.CenterEnd))
                    Text("6", style = TextStyle(brush = g, fontSize = big, fontWeight = FontWeight.Black), modifier = Modifier.align(Alignment.BottomCenter))
                }
                Canvas(Modifier.fillMaxSize()) {
                    val r = size.minDimension / 2; val c = center
                    fun hand(deg: Float, len: Float, w: Float, col: Color) { val a = Math.toRadians(deg - 90.0); drawLine(col, c, c + Offset((kotlin.math.cos(a) * r * len).toFloat(), (kotlin.math.sin(a) * r * len).toFloat()), w, StrokeCap.Round) }
                    hand(((x.h % 12) + x.m / 60f) * 30f, .45f, r * .045f, Color.White)
                    hand((x.m + x.s / 60f) * 6f, .75f, r * .035f, Color.White)
                    hand(x.s * 6f, .8f, r * .015f, Color.White.copy(alpha = .8f))
                    drawCircle(Color.Black, r * .05f, c); drawCircle(Color.White, r * .05f, c, style = Stroke(r * .02f))
                }
                Text(fmt("HH:mm:ss", d.now), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, style = Num,
                    modifier = Modifier.align(Alignment.Center).offset(x = 40.dp, y = 34.dp))
            }
        } },
        { m -> Panel(m) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$title dans", color = Color.White.copy(alpha = .7f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    val h = if (d.landscape) 120.dp else 100.dp
                    FlipDigit(num[0], h * .72f, h, Color.White); FlipDigit(num[1], h * .72f, h, Color.White)
                    Text(unit, color = Color.White.copy(alpha = .5f), fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp).graphicsLayer { rotationZ = 90f })
                }
                Spacer(Modifier.height(10.dp))
                Text(fmt("d/MM/yyyy", target), color = Color.White.copy(alpha = .4f), fontSize = 13.sp, style = Num)
            }
        } })
}

// 7 · Pixel: an 8-bit heart that beats, and the time in big pixels
private val PixelFont = mapOf(
    '0' to listOf("111", "101", "101", "101", "111"), '1' to listOf("010", "110", "010", "010", "111"),
    '2' to listOf("111", "001", "111", "100", "111"), '3' to listOf("111", "001", "111", "001", "111"),
    '4' to listOf("101", "101", "111", "001", "001"), '5' to listOf("111", "100", "111", "001", "111"),
    '6' to listOf("111", "100", "111", "101", "111"), '7' to listOf("111", "001", "010", "010", "010"),
    '8' to listOf("111", "101", "111", "101", "111"), '9' to listOf("111", "101", "111", "001", "111"),
    ':' to listOf("0", "1", "0", "1", "0"),
)
private val Heart = listOf("01100110", "11111111", "11111111", "11111111", "01111110", "00111100", "00011000")

@Composable
private fun PixelFace(d: FaceData) {
    val beat by rememberInfiniteTransition(label = "hb").animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "hbt")
    val pump = 1f + .12f * kotlin.math.max(0f, kotlin.math.sin(beat * 2 * Math.PI.toFloat() * 2).let { if (beat < .5f) it else 0f })
    val col = d.color
    Split(d,
        { m -> Panel(m) {
            Canvas(Modifier.fillMaxSize()) {
                val cell = minOf(size.width / 10f, size.height / 9f)
                val ox = (size.width - cell * 8) / 2; val oy = (size.height - cell * 7) / 2
                scale(pump, center) {
                    Heart.forEachIndexed { y, row -> row.forEachIndexed { x, ch ->
                        if (ch == '1') {
                            val shade = if (x == 1 && y == 1) Color.White.copy(alpha = .85f) else if (y >= 4) lerp(col, Color.Black, .25f) else col
                            drawRect(shade, Offset(ox + x * cell + 1, oy + y * cell + 1), Size(cell - 2, cell - 2))
                        }
                    } }
                }
            }
        } },
        { m -> Panel(m) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(fmt("yyyy-MM-dd", d.now), color = Color.Black, fontSize = 16.sp, fontWeight = FontWeight.Bold, style = Num,
                    modifier = Modifier.background(Color.White).padding(horizontal = 8.dp, vertical = 2.dp))
                Spacer(Modifier.height(12.dp))
                val txt = fmt("HH:mm", d.now)
                val blink = (d.now / 500) % 2 == 0L
                Canvas(Modifier.fillMaxWidth().aspectRatio(3.2f)) {
                    val cols = txt.sumOf { PixelFont.getValue(it)[0].length + 1 } - 1
                    val cell = minOf(size.width / cols, size.height / 5f)
                    var ox = (size.width - cell * cols) / 2; val oy = (size.height - cell * 5) / 2
                    txt.forEach { ch ->
                        val g = PixelFont.getValue(ch)
                        g.forEachIndexed { y, row -> row.forEachIndexed { x, b ->
                            if (b == '1' && (ch != ':' || blink)) drawRect(Color.White, Offset(ox + x * cell + 1, oy + y * cell + 1), Size(cell - 2, cell - 2))
                        } }
                        ox += (g[0].length + 1) * cell
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(fmt("EEEE", d.now).uppercase(), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp,
                    modifier = Modifier.border(2.dp, Color.White).padding(horizontal = 12.dp, vertical = 3.dp))
            }
        } })
}

// 8 · Neon: glowing tubes that flicker a little, and the month in neon
@Composable
private fun NeonFace(d: FaceData) {
    val flick by rememberInfiniteTransition(label = "nf").animateFloat(0f, 1f, infiniteRepeatable(tween(4200, easing = LinearEasing)), label = "nft")
    val on = if (flick in .62f..0.64f || flick in .66f..0.67f) .35f else 1f
    val pink = Color(0xFFFF2D95); val cyan = Color(0xFF5CF2FF)
    fun glow(c: Color, a: Float) = TextStyle(shadow = androidx.compose.ui.graphics.Shadow(c.copy(alpha = a), Offset.Zero, 28f))
    Split(d,
        { m -> Panel(m) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(Modifier.size(70.dp, 46.dp).graphicsLayer { alpha = on }) {  // a neon sign frame
                    drawRoundRect(cyan.copy(alpha = .25f), style = Stroke(14f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(26f))
                    drawRoundRect(cyan, style = Stroke(4f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(26f))
                    drawCircle(pink.copy(alpha = .3f), 16f, center); drawCircle(pink, 8f, center, style = Stroke(4f))
                }
                Spacer(Modifier.height(8.dp))
                Text(fmt("HH:mm", d.now), color = Color.White, fontSize = if (d.landscape) 96.sp else 80.sp, fontWeight = FontWeight.Light, style = glow(pink, on).merge(Num),
                    modifier = Modifier.graphicsLayer { alpha = .6f + .4f * on })
            }
        } },
        { m -> Panel(m) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                Text(fmt("MMMM", d.now).uppercase(), color = cyan, fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp, style = glow(cyan, .9f))
                Spacer(Modifier.height(8.dp))
                StandbyMonth(d.now, pink)
            }
        } })
}

private fun evWhen(e: Ev, now: Long): String {
    val d = cal(e.start)
    val today = cal(now)
    val sameDay = d.get(java.util.Calendar.DAY_OF_YEAR) == today.get(java.util.Calendar.DAY_OF_YEAR) && d.get(java.util.Calendar.YEAR) == today.get(java.util.Calendar.YEAR)
    today.add(java.util.Calendar.DAY_OF_YEAR, 1)
    val tomorrow = d.get(java.util.Calendar.DAY_OF_YEAR) == today.get(java.util.Calendar.DAY_OF_YEAR)
    val dayTxt = when { sameDay -> "Aujourd'hui"; tomorrow -> "Demain"; else -> cap(fmt("EEEE d", e.start)) }
    return when {
        e.allDay -> "$dayTxt · toute la journée"
        e.start <= now -> "En cours · jusqu'à " + fmt("HH:mm", e.end)
        else -> dayTxt + " · " + fmt("HH:mm", e.start)
    }
}

@Composable
private fun MonthGrid(now: Long, color: Color = Color.White, compact: Boolean = false) {
    val c = java.util.Calendar.getInstance(fr).apply { timeInMillis = now }
    val today = c.get(java.util.Calendar.DAY_OF_MONTH)
    c.set(java.util.Calendar.DAY_OF_MONTH, 1)
    val lead = (c.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7  // Monday first
    val days = c.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
    val rowH = if (compact) 22.dp else 28.dp
    Column(Modifier.widthIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Row { listOf("L", "M", "M", "J", "V", "S", "D").forEach { Text(it, color = Color.White.copy(alpha = .4f), fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center) } }
        for (row in 0 until 6) Row {   // always 6 rows: the block never changes height
            for (col in 0 until 7) {
                val d = row * 7 + col - lead + 1
                Box(Modifier.weight(1f).height(rowH), contentAlignment = Alignment.Center) {
                    if (d in 1..days) {
                        if (d == today) Box(Modifier.size(rowH).clip(RoundedCornerShape(rowH / 2)).background(color))
                        Text("$d", color = if (d == today) Color.Black else Color.White.copy(alpha = if (d < today) .35f else .85f),
                            fontSize = if (compact) 11.sp else 13.sp, fontWeight = if (d == today) FontWeight.Bold else FontWeight.Normal, style = Num)
                    }
                }
            }
        }
    }
}

/** The song, small, so the clock page still controls the music. */
@Composable
private fun MiniPlayer(pb: Playback?, cover: android.graphics.Bitmap?) {
    val t = pb?.track ?: return
    Row(
        Modifier.fillMaxWidth().widthIn(max = 560.dp).height(72.dp).clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = .1f)).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(50.dp).clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = .08f))) {
            if (cover != null) Image(cover.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BlurSwap(t.name) { Marquee(it, Color.White, 15.sp, FontWeight.SemiBold) }
            BlurSwap(t.artists.joinToString(", ")) { Marquee(it, Color.White.copy(alpha = .6f), 13.sp) }
        }
        Tap(48.dp, if (pb.playing) "Pause" else "Lecture", { Spotify.playPause() }) { PlayPauseIcon(pb.playing, Color.White, 26.dp) }
    }
}

// ---- Settings: one place for everything (Spotify, PC, widget, background, updates)

private object AppUi {
    val settings = kotlinx.coroutines.flow.MutableStateFlow(false)
    val widget = kotlinx.coroutines.flow.MutableStateFlow(false)
    val library = kotlinx.coroutines.flow.MutableStateFlow(false)
    /** The weekly recap, growing from the card that was touched (its place on screen). */
    val recap = kotlinx.coroutines.flow.MutableStateFlow<androidx.compose.ui.geometry.Rect?>(null)
    /** Ask the main pager to show a page (0 player, 1 clock, 2 PC). */
    val goPage = kotlinx.coroutines.flow.MutableStateFlow(-1)
}

@Composable
private fun GearButton(onClick: () -> Unit) {
    Tap(40.dp, "Réglages", onClick) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = .1f)), contentAlignment = Alignment.Center) {
            androidx.compose.material3.Icon(MIcons.Rounded.Settings, null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun SettingsGroup(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Color.White.copy(alpha = .06f)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Icon(icon, null, tint = Green, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        content()
    }
}

@Composable
private fun SwitchRow(title: String, sub: String?, on: Boolean, set: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 15.sp)
            if (sub != null) Text(sub, color = Color.White.copy(alpha = .5f), fontSize = 12.sp)
        }
        LiquidSwitch(on, set)
    }
}

@Composable
private fun Hint(t: String, warn: Boolean = false) =
    Text(t, color = if (warn) Color(0xFFFFB340) else Color.White.copy(alpha = .55f), fontSize = 13.sp)

@Composable
private fun SettingsScreen(close: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var resumed by remember { mutableIntStateOf(0) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { resumed++; onPauseOrDispose { } }

    // Spotify
    val signedIn by Spotify.signedIn.collectAsState()
    val clientId by Spotify.clientId.collectAsState()
    val bassOn by Spotify.bassOn.collectAsState()
    val lyricsOnS by Spotify.lyricsOn.collectAsState()
    val dockOn by Standby.enabled.collectAsState()
    val dockReady = remember(resumed) { Standby.canShow(ctx) && MediaWatcher.granted(ctx) }
    val askMic = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { if (!it) Spotify.setBass(false) }
    // PC
    val look by Pc.look.collectAsState()
    val sessions by Pc.sessions.collectAsState()
    val pcName by Pc.pcName.collectAsState()
    val pcAddr by Pc.address.collectAsState()
    val pcOnline by Pc.online.collectAsState()
    val pcVersion by Pc.version.collectAsState()
    val pcUpd by Pc.updateState.collectAsState()
    LaunchedEffect(Unit) { if (Pc.configured) { Pc.heartbeat(); Pc.refreshSessions() } }
    // app
    val upd by Updater.state.collectAsState()
    val auto by Updater.auto.collectAsState()
    val canInstall = remember(resumed) { Updater.canInstall(ctx) }
    val instant = remember(resumed) { MediaWatcher.granted(ctx) }

    val groups = listOf(
        SetGroup("Spotify", if (signedIn) "Compte connecté" else "Pas connecté", MIcons.Rounded.MusicNote, Color(0xFF1DB954)) {
            Text(if (signedIn) "Compte connecté" else "Pas connecté", color = Color.White, fontSize = 15.sp)
            Hint("Client ID : " + if (clientId.length > 8) clientId.take(4) + "…" + clientId.takeLast(4) else clientId.ifBlank { "aucun" })
            Pill("Batterie de Spotify : « Non restreinte »", Color.White.copy(alpha = .1f), Color.White, modifier = Modifier.fillMaxWidth()) {
                ctx.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$SPOTIFY")))
            }
            Hint("Évite qu'Android ferme Spotify en arrière-plan.")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill("Se reconnecter", Color.White.copy(alpha = .1f), Color.White, modifier = Modifier.weight(1f)) { Spotify.signOut(); close() }
                Pill("Changer de Client ID", Color(0x33FF453A), Color(0xFFFF6B6B), modifier = Modifier.weight(1f)) {
                    Spotify.signOut(); Spotify.setClientId(""); close()
                }
            }
        },
        SetGroup("PC", if (!Pc.configured) "Aucun PC associé" else "${pcName.ifBlank { "PC" }} · ${if (pcOnline == true) "connecté" else "hors ligne"}", MIcons.Rounded.DesktopWindows, Color(0xFF0A84FF)) {
            if (!Pc.configured) {
                Hint("Aucun PC associé. Boutons Stream Deck, volume de chaque app et Claude en direct.")
                Pill("Associer un PC", Green, Color.Black, modifier = Modifier.fillMaxWidth()) { close(); AppUi.goPage.value = 2 }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).clip(RoundedCornerShape(5.dp)).background(if (pcOnline == true) Green else Color(0xFFFFB340)))
                    Spacer(Modifier.width(10.dp))
                    Text("${pcName.ifBlank { "PC" }} · ${if (pcOnline == true) "connecté" else "hors ligne"}", color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
                }
                Hint("$pcAddr · Island PC ${pcVersion.ifBlank { "?" }}" + (if (pcUpd.isNotBlank()) " · $pcUpd" else "") + " · se met à jour tout seul")
                val stt by Pc.stats.collectAsState()
                if (stt != null && !stt!!.sensors) Hint("Températures et charge du GPU : lance LibreHardwareMonitor sur le PC en administrateur, avec Options › Remote Web Server activé (port 8085).")
                var tsAddr by remember { mutableStateOf(Pc.knownAddrs().firstOrNull { it.startsWith("100.") }.orEmpty()) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(tsAddr, { tsAddr = it.trim() }, singleLine = true, label = { Text("Adresse Tailscale du PC") }, placeholder = { Text("100.x.x.x") },
                        shape = RoundedCornerShape(16.dp), modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Green, focusedTextColor = Color.White, unfocusedTextColor = Color.White))
                    Pill("OK", Color.White.copy(alpha = .1f), Color.White, enabled = tsAddr.isNotBlank()) { Pc.addKnown(tsAddr); toast(ctx, "Adresse ajoutée : l'app l'utilisera hors de la maison") }
                }
                Hint("Hors de la maison, active Tailscale : l'app passe toute seule par cette adresse.")
                Section("Boutons : colonnes") { Chips(listOf("3" to "3", "4" to "4", "5" to "5"), "${look.cols}") { Pc.setLook(look.copy(cols = it.toInt())) } }
                Section("Boutons : style") { Chips(listOf("tile" to "Pastel", "solid" to "Plein", "outline" to "Contour"), look.style) { Pc.setLook(look.copy(style = it)) } }
                Section("Claude : taille du texte") {
                    Chips(listOf("12" to "Petit", "14" to "Moyen", "17" to "Grand"), "${look.claudeSize}") { Pc.setLook(look.copy(claudeSize = it.toInt())) }
                }
                SwitchRow("Afficher les actions de Claude", "commandes lancées, fichiers lus ou modifiés", look.claudeTools) { Pc.setLook(look.copy(claudeTools = it)) }
                Section("Claude : session suivie") {
                    SessionRow("Automatique", "la plus récente, change toute seule", look.claudeSession.isBlank(), false) { Pc.setLook(look.copy(claudeSession = "")) }
                    sessions.take(8).forEach { s ->
                        SessionRow(s.title, "${s.project} · ${agoFr(s.mtime)}", look.claudeSession == s.id, s.active) { Pc.setLook(look.copy(claudeSession = s.id)) }
                    }
                }
                Pill("Comment marche le direct Claude ?", Color.White.copy(alpha = .1f), Color.White, modifier = Modifier.fillMaxWidth()) { PcUi.guide.value = true }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Pill("Mettre à jour le PC", Color.White.copy(alpha = .1f), Color.White, modifier = Modifier.weight(1f)) { scope.launch { Pc.update() } }
                    Pill("Changer de PC", Color(0x33FF453A), Color(0xFFFF6B6B), modifier = Modifier.weight(1f)) { Pc.forget(); close(); AppUi.goPage.value = 2 }
                }
            }
        },
        SetGroup("Widget", "Écran d'accueil", MIcons.Rounded.Apps, Color(0xFFFF9F0A)) {
            Pill("Personnaliser le widget", Color.White.copy(alpha = .1f), Color.White, modifier = Modifier.fillMaxWidth()) { AppUi.widget.value = true }
            SwitchRow("Mise à jour instantanée", if (instant) "le widget suit Spotify tout seul, même app fermée" else "à autoriser : accès aux notifications", instant) {
                MediaWatcher.openSettings(ctx)
            }
        },
        SetGroup("Paroles", if (lyricsOnS) "Dans le lecteur et le widget" else "Désactivées", MIcons.Rounded.Lyrics, Color(0xFFFF375F)) {
            SwitchRow("Afficher les paroles", "l'onglet Paroles du lecteur et la page paroles du widget (balaie vers le haut)", lyricsOnS) { Spotify.setLyrics(it) }
            val shift by Spotify.lyricsShift.collectAsState()
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Décalage", color = Color.White, fontSize = 15.sp)
                    Text(if (shift == 0) "aucun" else (if (shift > 0) "+" else "−") + String.format(fr, "%.1f s", kotlin.math.abs(shift) / 1000f) + (if (shift > 0) " plus tôt" else " plus tard"),
                        color = Color.White.copy(alpha = .5f), fontSize = 12.sp)
                }
                Pill("−", Color.White.copy(alpha = .1f), Color.White) { Spotify.setLyricsShift(Spotify.lyricsShift.value - 100) }
                Pill("+", Color.White.copy(alpha = .1f), Color.White) { Spotify.setLyricsShift(Spotify.lyricsShift.value + 100) }
            }
            Hint("Avec des écouteurs Bluetooth le son arrive un peu en retard : mets − si les paroles passent trop tôt.")
            Hint("Dans le widget, la page paroles n'existe que si la chanson a des paroles synchronisées.")
        },
        SetGroup("Fond animé", if (bassOn) "Réagit aux basses" else "Suit la pochette", MIcons.Rounded.GraphicEq, Color(0xFFBF5AF2)) {
            SwitchRow("Réagit aux basses", "si le son vient d'un autre appareil, le micro écoute la pièce (rien n'est enregistré)", bassOn) { on ->
                Spotify.setBass(on)
                if (on && ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                    askMic.launch(android.Manifest.permission.RECORD_AUDIO)
            }
        },
        SetGroup("Horloge", "${FaceNames.size} cadrans StandBy", MIcons.Rounded.Schedule, Color(0xFFFF453A)) {
            Hint("Fais défiler l'écran horloge de haut en bas pour changer de style (ça tourne en boucle). Appui long sur une horloge pour changer sa couleur.")
        },
        SetGroup("Charge sans fil", if (dockOn && dockReady) "L'app s'affiche sur le chargeur" else if (dockOn) "Autorisation à donner" else "Désactivé", MIcons.Rounded.BatteryChargingFull, Color(0xFF64D2FF)) {
            SwitchRow("Afficher sur le chargeur", "posé sur la charge à induction, l'écran s'allume avec l'app en paysage, même verrouillé, et se ferme quand tu le retires", dockOn) { on ->
                Standby.set(ctx, on)
                if (on && !Standby.canShow(ctx)) Standby.askShow(ctx)
            }
            if (dockOn && !Standby.canShow(ctx)) {
                Hint("Autorise « Apparaître au-dessus » : sans ça, Android empêche l'app de s'ouvrir toute seule.", warn = true)
                Pill("Autoriser l'affichage", Color.White, Color.Black) { Standby.askShow(ctx) }
            }
            if (dockOn && !instant) {
                Hint("Autorise l'accès aux notifications : c'est ce qui garde l'app éveillée pour voir le chargeur en veille.", warn = true)
                Pill("Autoriser l'accès", Color.White, Color.Black) { MediaWatcher.openSettings(ctx) }
            }
            if (dockOn && !dockReady) Hint("Interrupteur grisé ? Infos de l'appli › ⋮ en haut à droite › Autoriser les paramètres restreints.")
            Hint("Le téléphone se met en paysage, caméra à gauche. Le lecteur s'affiche si de la musique joue, sinon l'horloge.")
        },
        SetGroup("Mises à jour", "Island Music ${Updater.versionName(ctx)}", MIcons.Rounded.SystemUpdate, Color(0xFF30D158)) {
            Text("Island Music ${Updater.versionName(ctx)}" + (if (upd.isNotBlank()) " · $upd" else ""), color = Color.White, fontSize = 15.sp)
            SwitchRow("Mise à jour automatique", "vérifie toutes les 2 h même app fermée, et s'installe quand tu quittes l'app", auto) { Updater.setAuto(ctx, it) }
            if (!canInstall) {
                Hint("Autorise Island Music à installer des applis, une seule fois : ensuite les mises à jour se font sans rien demander.", warn = true)
                Pill("Autoriser", Color.White, Color.Black) { Updater.askPermission(ctx) }
            }
            Pill("Rechercher maintenant", Color.White.copy(alpha = .1f), Color.White, modifier = Modifier.fillMaxWidth()) {
                scope.launch { Updater.check(ctx, manual = true) }
            }
        }
    )
    var openG by remember { mutableIntStateOf(-1) }
    val rowBounds = remember { mutableStateMapOf<Int, androidx.compose.ui.geometry.Rect>() }
    val p = remember { androidx.compose.animation.core.Animatable(0f) }
    fun back() { scope.launch { p.animateTo(0f, spring(.92f, 380f)); openG = -1 } }
    BackHandler { if (openG >= 0) back() else close() }
    Box(Modifier.fillMaxSize()) {
        StillBackdrop(Modifier)
        Column(
            Modifier.align(Alignment.TopCenter).widthIn(max = 680.dp).fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
                .scrollBlurred(rememberScrollState()).padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp).graphicsLayer { alpha = 1f - p.value.coerceIn(0f, 1f) }) {
                Text("Réglages", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Tap(44.dp, "Fermer", close) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = .1f)), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.Icon(MIcons.Rounded.Close, null, tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                }
            }
            val shift = with(LocalDensity.current) { 260.dp.toPx() }
            groups.forEachIndexed { i, g ->
                SetRow(g, Modifier.enterBlur(i).onGloballyPositioned { rowBounds[i] = it.boundsInRoot() }.graphicsLayer {
                    if (openG >= 0) {
                        val pv = p.value
                        if (i == openG) alpha = 0f
                        else { translationY = (if (i < openG) -1f else 1f) * shift * pv; alpha = (1f - pv).coerceIn(0f, 1f) }
                    }
                }) {
                    if (openG < 0) { openG = i; scope.launch { p.snapTo(0f); p.animateTo(1f, spring(.82f, 230f)) } }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
        if (openG >= 0) {
            val g = groups[openG]
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val to = androidx.compose.ui.geometry.Rect(0f, 0f, constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
                val pv = p.value
                MorphCard(rowBounds[openG] ?: to, to, pv, 24.dp, 0.dp, lerp(Color(0xFF26262B), Color(0xF20B0D12), pv.coerceIn(0f, 1f))) {
                    val inA = ((pv - .45f) / .55f).coerceIn(0f, 1f)
                    val icA = (1f - pv.coerceIn(0f, 1f) / .3f).coerceIn(0f, 1f)
                    if (icA > 0f) Box(Modifier.align(Alignment.Center).graphicsLayer { alpha = icA }.focusIn(icA, 12.dp)) {
                        androidx.compose.material3.Icon(g.icon, null, tint = g.color, modifier = Modifier.size(30.dp))
                    }
                    if (inA > 0f) Column(
                        Modifier.fillMaxSize().graphicsLayer { alpha = inA; translationY = (1f - inA) * 40f }.focusIn(inA)
                            .windowInsetsPadding(WindowInsets.safeDrawing).scrollBlurred(rememberScrollState()).padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Tap(44.dp, "Retour", { back() }) {
                                Box(Modifier.size(40.dp).clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = .1f)), contentAlignment = Alignment.Center) {
                                    androidx.compose.material3.Icon(MIcons.AutoMirrored.Rounded.ArrowBack, null, tint = Color.White, modifier = Modifier.size(22.dp))
                                }
                            }
                            Text(g.title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        }
                        SetHero(g)
                        g.content(this)
                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
        }
    }
}

private class SetGroup(
    val title: String, val sub: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val color: Color,
    val content: @Composable ColumnScope.() -> Unit,
)

@Composable
private fun SetRow(g: SetGroup, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().height(76.dp).clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = .07f))
            .clickable(onClickLabel = "Ouvrir ${g.title}") { onClick() }.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(g.color), contentAlignment = Alignment.Center) {
            androidx.compose.material3.Icon(g.icon, null, tint = Color.White, modifier = Modifier.size(23.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(g.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(g.sub, color = Color.White.copy(alpha = .5f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        androidx.compose.material3.Icon(MIcons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Color.White.copy(alpha = .3f))
    }
}

/** The colored banner at the top of a settings page: two soft orbs drifting, the icon breathing. */
@Composable
private fun SetHero(g: SetGroup) {
    val tr = rememberInfiniteTransition(label = "hero")
    val t by tr.animateFloat(0f, (2 * Math.PI).toFloat(), infiniteRepeatable(tween(6000, easing = LinearEasing)), label = "ht")
    Box(
        Modifier.fillMaxWidth().height(130.dp).clip(RoundedCornerShape(28.dp))
            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(g.color, lerp(g.color, Color.Black, .45f)))),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Color.White.copy(alpha = .16f), size.height * .7f, Offset(size.width * .86f + 14.dp.toPx() * kotlin.math.cos(t), size.height * .1f + 10.dp.toPx() * kotlin.math.sin(t)))
            drawCircle(Color.Black.copy(alpha = .16f), size.height * .42f, Offset(size.width * .12f + 12.dp.toPx() * kotlin.math.sin(t), size.height * 1.05f + 8.dp.toPx() * kotlin.math.cos(t)))
        }
        androidx.compose.material3.Icon(g.icon, null, tint = Color.White, modifier = Modifier.size(54.dp)
            .graphicsLayer { val k = 1f + .06f * kotlin.math.sin(t * 2); scaleX = k; scaleY = k })
    }
}

private fun toast(ctx: Context, t: String) = android.widget.Toast.makeText(ctx, t, android.widget.Toast.LENGTH_SHORT).show()

// ---- PC: stream deck, Claude live, per-app volume

/** Which PC sheet is open (shown above everything, like the mixer). */
private object PcUi {
    val guide = kotlinx.coroutines.flow.MutableStateFlow(false)
    /** Conversation picker. */
    val sessions = kotlinx.coroutines.flow.MutableStateFlow(false)
    /** Claude full screen. */
    val claudeFull = kotlinx.coroutines.flow.MutableStateFlow(false)
    /** The window opened full screen, and where its card was (so it can grow out of it and back). */
    val window = kotlinx.coroutines.flow.MutableStateFlow<Pair<Pc.PcWindow, androidx.compose.ui.geometry.Rect>?>(null)
    val windowClosing = kotlinx.coroutines.flow.MutableStateFlow(false)
    /** A key opened into its panel (volume, mic, app launch). */
    val key = kotlinx.coroutines.flow.MutableStateFlow<KeyOpen?>(null)
    /** Where the Claude card sits, so full screen grows out of it. */
    var claudeFrom = androidx.compose.ui.geometry.Rect.Zero
    var claudeType = false
}

@Composable
private fun PcSheets() {
    val guide by PcUi.guide.collectAsState()
    val picker by PcUi.sessions.collectAsState()
    val full by PcUi.claudeFull.collectAsState()

    ClaudeMorph(full)
    KeyMorph()
    AnimatedVisibility(picker, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) { SessionPicker { PcUi.sessions.value = false } }
    WindowViewer()
    AnimatedVisibility(guide, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) { ClaudeGuide { PcUi.guide.value = false } }
}

/** Keeps the PC link alive while the app is open (both PC pages use it). */
@Composable
private fun PcLink() {
    LaunchedEffect(Unit) {  // not keyed on the address: a switch to another address must not cancel the loop
        while (true) {
            if (Pc.configured) {
                Pc.heartbeat()
                if (Pc.online.value == true && Pc.buttons.value.isEmpty()) Pc.refreshButtons()
            }
            delay(3000)
        }
    }
}

/** The PC page: the song, how the PC is doing (load, temperatures) and Claude. */
@Composable
private fun PcPage(pb: Playback?, cover: android.graphics.Bitmap?, landscape: Boolean) {
    val addr by Pc.address.collectAsState()
    val online by Pc.online.collectAsState()
    val wasOnline by Pc.wasOnline.collectAsState()
    val look by Pc.look.collectAsState()
    LaunchedEffect(addr, look.claudeSession) {
        while (true) { if (Pc.online.value == true) Pc.refreshClaude(); delay(1500) }
    }
    LaunchedEffect(addr) { while (true) { if (Pc.online.value == true) Pc.refreshStats(); delay(2000) } }
    // setup only if never connected (or wrong code); a drop after that just shows "reconnecting"
    if (!Pc.configured || (online == false && !wasOnline)) {
        PcSetup(online == false && Pc.configured); return
    }
    val header: @Composable () -> Unit = {
        PcHeader(false, {}, { AppUi.settings.value = true }, showEdit = false) { Pc.mixerOpen.value = true }
    }
    if (landscape) Row(Modifier.fillMaxSize().padding(top = 16.dp, bottom = 22.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            header()
            Reconnecting(online == false)
            StatsRow()
            // the windows take what's left, so the player below always keeps its full height
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val cardW = ((maxHeight - 54.dp) * 1.6f).coerceIn(90.dp, 200.dp)
                WindowsStrip(cardW = cardW)
            }
            MiniPlayer(pb, cover)
        }
        ClaudeFeed(Modifier.weight(1.2f).fillMaxHeight())
    } else Column(Modifier.fillMaxSize().padding(top = 16.dp, bottom = 22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        header()
        Reconnecting(online == false)
        StatsRow()
        WindowsStrip()
        MiniPlayer(pb, cover)
        ClaudeFeed(Modifier.weight(1f))
    }
}

// ---- the PC's windows: live thumbnails, one opens full screen

/** Cards of the open windows, refreshed every few seconds. Tap one: it grows to the whole screen. */
@Composable
private fun WindowsStrip(modifier: Modifier = Modifier, cardW: Dp = 170.dp) {
    val wins by Pc.windows.collectAsState()
    val open by PcUi.window.collectAsState()
    val closing by PcUi.windowClosing.collectAsState()
    LaunchedEffect(Unit) { while (true) { if (Pc.online.value == true) Pc.refreshWindows(); delay(4000) } }
    if (wins.isEmpty()) return
    val shown = wins.filter { !it.minimized }
    val selIndex = open?.let { o -> shown.indexOfFirst { it.id == o.first.id } } ?: -1
    // the other cards leave the screen while one is open
    val away by animateFloatAsState(if (open != null && !closing) 1f else 0f, spring(.85f, 260f), label = "away")
    val screenW = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.toPx() }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Fenêtres", color = Color.White.copy(alpha = .55f), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = .6.sp)
        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(shown.size, key = { shown[it].id }) { k ->
                val w = shown[k]
                val dir = when { selIndex < 0 -> 0f; k < selIndex -> -1f; k > selIndex -> 1f; else -> 0f }
                WindowCard(w, cardW, Modifier.graphicsLayer {
                    translationX = dir * away * screenW
                    alpha = if (k == selIndex) (if (open != null) 0f else 1f) else 1f - away * .6f
                })
            }
        }
    }
}

@Composable
private fun WindowCard(w: Pc.PcWindow, cardW: Dp, modifier: Modifier) {
    val shots by Pc.shots.collectAsState()
    val img = shots[w.id]
    var bounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    LaunchedEffect(w.id) { while (true) { if (Pc.online.value == true && PcUi.window.value == null) Pc.shoot(w.id, 420); delay(3500) } }
    Column(
        modifier.width(cardW).onGloballyPositioned { bounds = it.boundsInRoot() }
            .clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = .07f))
            .clickable(onClickLabel = "Voir ${w.title} en grand") { PcUi.windowClosing.value = false; PcUi.window.value = w to bounds },
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 10f).background(Color.Black.copy(alpha = .35f)), contentAlignment = Alignment.Center) {
            if (img != null) androidx.compose.foundation.Image(img.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            else LoadingDots()
        }
        Text(w.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp))
    }
}

@Composable
private fun LoadingDots() {
    val t by rememberInfiniteTransition(label = "ld").animateFloat(0f, 3f, infiniteRepeatable(tween(1100)), label = "ldt")
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(3) { i -> Box(Modifier.size(6.dp).graphicsLayer { alpha = if (t.toInt() == i) 1f else .3f }.clip(RoundedCornerShape(3.dp)).background(Color.White)) }
    }
}

/**
 * One window full screen: it grows out of its card to the middle of the screen (the other cards fly
 * away), refreshes every second, pinch to zoom. Back / tap outside: it shrinks back into its card.
 */
@Composable
private fun WindowViewer() {
    val open by PcUi.window.collectAsState()
    val o = open ?: return
    val (w, from) = o
    val shots by Pc.shots.collectAsState()
    val img = shots[w.id]
    val p = remember(w.id) { androidx.compose.animation.core.Animatable(0f) }
    val scope = rememberCoroutineScope()
    var zoom by remember(w.id) { mutableFloatStateOf(1f) }
    var pan by remember(w.id) { mutableStateOf(Offset.Zero) }
    fun close() {
        PcUi.windowClosing.value = true
        scope.launch { p.animateTo(0f, spring(.9f, 380f)); PcUi.window.value = null; PcUi.windowClosing.value = false }
    }
    LaunchedEffect(w.id) { p.animateTo(1f, spring(.78f, 260f)) }
    LaunchedEffect(w.id) { while (true) { Pc.shoot(w.id, 1400); delay(1000) } }
    BackHandler { close() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val dens = LocalDensity.current
        val W = constraints.maxWidth.toFloat(); val Hh = constraints.maxHeight.toFloat()
        val ratio = img?.let { it.width.toFloat() / it.height } ?: (16f / 10f)
        val pad = with(dens) { 14.dp.toPx() }
        var tw = W - 2 * pad; var th = tw / ratio
        val maxH = Hh * .72f
        if (th > maxH) { th = maxH; tw = th * ratio }
        val to = androidx.compose.ui.geometry.Rect(Offset((W - tw) / 2, (Hh - th) / 2 - with(dens) { 10.dp.toPx() }), androidx.compose.ui.geometry.Size(tw, th))
        val k = p.value
        fun lerpF(a: Float, b: Float) = a + (b - a) * k
        val l = lerpF(from.left, to.left); val t = lerpF(from.top, to.top)
        val rw = lerpF(from.width, to.width); val rh = lerpF(from.height.coerceAtLeast(1f) * 0f + from.width / (16f / 10f), to.height)
        // scrim
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = k.coerceIn(0f, 1f) }.background(Color(0xF0070709))
            .pointerInput(Unit) { detectTapGestures { close() } })
        // title + actions, fading in once it's big
        Column(Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 18.dp, start = 20.dp, end = 20.dp)
            .graphicsLayer { alpha = ((k - .55f) / .45f).coerceIn(0f, 1f); translationY = (1f - k) * -40f }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(w.title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(w.exe.removeSuffix(".exe") + " · en direct", color = Color.White.copy(alpha = .5f), fontSize = 13.sp)
                }
                val cx = LocalContext.current
                Pill("Premier plan", Color.White.copy(alpha = .12f), Color.White) {
                    scope.launch { toast(cx, if (Pc.focusWindow(w.id)) "Fenêtre au premier plan sur le PC" else "Le PC n'a pas pu l'afficher") }
                }
            }
        }
        // the window itself
        Box(
            Modifier.offset { IntOffset(l.toInt(), t.toInt()) }.size(with(dens) { rw.toDp() }, with(dens) { rh.toDp() })
                .graphicsLayer { shadowElevation = 30f * k; shape = RoundedCornerShape(with(dens) { (16 + 4 * k).dp.toPx() }); clip = true }
                .background(Color.Black)
                .pointerInput(w.id) {
                    detectTransformGestures { _, panBy, z, _ ->
                        zoom = (zoom * z).coerceIn(1f, 5f)
                        pan = if (zoom == 1f) Offset.Zero else pan + panBy
                    }
                }
                .pointerInput(w.id) { detectTapGestures(onDoubleTap = { zoom = if (zoom > 1f) 1f else 2.5f; pan = Offset.Zero }) },
        ) {
            if (img != null) androidx.compose.foundation.Image(img.asImageBitmap(), w.title,
                Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = pan.x; translationY = pan.y },
                contentScale = androidx.compose.ui.layout.ContentScale.Fit)
            else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingDots() }
        }
        Text("Pince pour zoomer · double-touche · touche à côté pour fermer", color = Color.White.copy(alpha = .4f), fontSize = 12.sp,
            modifier = Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = 24.dp)
                .graphicsLayer { alpha = ((k - .7f) / .3f).coerceIn(0f, 1f) })
    }
}

/**
 * The buttons page: each page of buttons fills the screen, and you scroll up/down from one to the
 * next — endlessly, it loops.
 */
@Composable
private fun DeckPage(landscape: Boolean) {
    val online by Pc.online.collectAsState()
    val wasOnline by Pc.wasOnline.collectAsState()
    val buttons by Pc.buttons.collectAsState()
    val look by Pc.look.collectAsState()
    val states by Pc.states.collectAsState()
    val pages by Pc.pages.collectAsState()
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("pc", Context.MODE_PRIVATE) }
    if (!Pc.configured || (online == false && !wasOnline)) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Boutons du PC", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text("Associe d'abord ton PC sur la page d'à côté.", color = Color.White.copy(alpha = .6f), fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
        }
        return
    }
    val all = remember(pages) { listOf("") + pages }
    val n = all.size
    val loops = if (n > 1) 2000 else 1
    val start = all.indexOf(prefs.getString("page", "") ?: "").coerceAtLeast(0)
    val vp = androidx.compose.foundation.pager.rememberPagerState(initialPage = loops / 2 * n + start) { loops * n }
    val cur = vp.currentPage % n
    var showName by remember { mutableStateOf(false) }
    LaunchedEffect(vp.settledPage, n) {
        prefs.edit().putString("page", all[vp.settledPage % n]).apply()
        if (n > 1) { showName = true; delay(1200); showName = false }
    }
    Column(Modifier.fillMaxSize().padding(top = 16.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Boutons", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                if (n > 1) Text(all[cur].ifBlank { "Principal" } + " · ${cur + 1}/$n", color = Color.White.copy(alpha = .5f), fontSize = 13.sp)
            }
            RoundIcon("Modifier les boutons sur le PC", onClick = { scope.launch { if (Pc.openEditor()) toast(ctx, "Éditeur ouvert sur le PC") } }) { PencilIcon(Color.White, 18.dp) }
        }
        Reconnecting(online == false)
        Spacer(Modifier.height(10.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            androidx.compose.foundation.pager.VerticalPager(vp, Modifier.fillMaxSize().edgeBlur(top = 18.dp, bottom = 18.dp), pageSpacing = 16.dp, beyondViewportPageCount = 0) { pg ->
                val name = all[pg % n]
                val shown = buttons.withIndex().filter { it.value.page == name || (name.isBlank() && it.value.page !in pages && it.value.page.isNotBlank()) }
                androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                    androidx.compose.foundation.lazy.grid.GridCells.Fixed(look.cols + if (landscape) 2 else 0), Modifier.fillMaxSize().padding(end = if (n > 1) 14.dp else 0.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
                    userScrollEnabled = false,
                ) {
                    items(shown.size, span = { k -> androidx.compose.foundation.lazy.grid.GridItemSpan(if (shown[k].value.wide) minOf(2, maxLineSpan) else 1) }) { k ->
                        val (i, bt) = shown[k]
                        val appOpen = bt.isAppKey && states["app:$i"] == true
                        DeckKey(i, bt, look.style, false, states, onHold = when {
                            appOpen -> ({ Pc.focusApp(i) })            // already open: just bring it to the front
                            bt.hasHold -> ({ Pc.press(i, hold = true) })
                            else -> null
                        }) {
                            if (bt.type == "toggle") { Pc.toggle(bt.target); true }
                            else { if (bt.isAppKey) Pc.flipApp(i); Pc.press(i) }
                        }
                    }
                    if (shown.isEmpty()) item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = .06f)).padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(if (buttons.isEmpty()) "Aucun bouton pour l'instant" else "Page vide", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text("Ajoute-les depuis le PC : Island PC › Modifier les boutons.", color = Color.White.copy(alpha = .6f), fontSize = 13.sp)
                            Pill("Ouvrir l'éditeur sur le PC", Color.White, Color.Black) { scope.launch { Pc.openEditor() } }
                        }
                    }
                }
            }
            // which page: a rail on the right, and its name for a moment after a swipe
            if (n > 1) Column(Modifier.align(Alignment.CenterEnd), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(n) { i ->
                    val h by animateFloatAsState(if (i == cur) 18f else 5f, tween(260), label = "dp")
                    Box(Modifier.size(5.dp, h.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = if (i == cur) .85f else .25f)))
                }
            }
            val nameA by animateFloatAsState(if (showName) 1f else 0f, tween(220), label = "pn")
            if (nameA > 0f) Text(all[cur].ifBlank { "Principal" }, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.Center).graphicsLayer { alpha = nameA }.clip(RoundedCornerShape(16.dp))
                    .background(Color(0xE61A1B1F)).padding(horizontal = 18.dp, vertical = 10.dp))
        }
    }
}

/** CPU · GPU · RAM as small rings, with temperatures when the PC can read them. */
@Composable
private fun StatsRow() {
    val st by Pc.stats.collectAsState()
    val s = st ?: return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Gauge("CPU", s.cpu, s.cpuTemp?.let { "${it.toInt()}°" }, Modifier.weight(1f))
        Gauge("GPU", s.gpu, s.gpuTemp?.let { "${it.toInt()}°" }, Modifier.weight(1f))
        Gauge("RAM", s.ram, "${"%.1f".format(s.ramUsed)}/${s.ramTotal.toInt()} Go", Modifier.weight(1f))
    }
}

@Composable
private fun Gauge(label: String, pct: Float?, sub: String?, modifier: Modifier) {
    val v by animateFloatAsState((pct ?: 0f) / 100f, tween(700), label = "g")
    val col = when { (pct ?: 0f) > 85f -> Color(0xFFFF453A); (pct ?: 0f) > 60f -> Color(0xFFFF9F0A); else -> Green }
    Row(modifier.clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = .07f)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val w = 4.dp.toPx()
                drawArc(Color.White.copy(alpha = .12f), 135f, 270f, false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w, cap = StrokeCap.Round))
                if (pct != null) drawArc(col, 135f, 270f * v, false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w, cap = StrokeCap.Round))
            }
            Text(if (pct != null) "${pct.toInt()}" else "–", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, style = Num)
        }
        Spacer(Modifier.width(8.dp))
        Column {
            Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(sub ?: "", color = Color.White.copy(alpha = .55f), fontSize = 11.sp, maxLines = 1, style = Num)
        }
    }
}

@Composable
private fun Reconnecting(show: Boolean) {
    val err by Pc.error.collectAsState()
    AnimatedVisibility(show) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x33FFB340)).padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Reconnexion au PC…", color = Color(0xFFFFB340), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("Changer", color = Color.White.copy(alpha = .7f), fontSize = 13.sp, modifier = Modifier.clickable { Pc.wasOnline.value = false })
            }
            if (err.isNotBlank()) Text(err, color = Color.White.copy(alpha = .6f), fontSize = 12.sp)
        }
    }
}

@Composable
private fun RoundIcon(label: String, on: Boolean = false, onClick: () -> Unit, content: @Composable () -> Unit) {
    Tap(44.dp, label, onClick) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(20.dp)).background(if (on) Color.White else Color.White.copy(alpha = .1f)), contentAlignment = Alignment.Center) {
            content()
        }
    }
}

@Composable
private fun PcHeader(editing: Boolean, toggleEdit: () -> Unit, openSettings: () -> Unit, showEdit: Boolean = true, openMixer: () -> Unit) {
    val name by Pc.pcName.collectAsState()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DeviceIcon("computer", Green, 22.dp)
        Spacer(Modifier.width(4.dp))
        Text(name.ifBlank { "PC" }, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (editing) Pill("Terminé", Color.White, Color.Black, onClick = toggleEdit)
        else {
            if (showEdit) RoundIcon("Modifier les boutons sur le PC", onClick = toggleEdit) { PencilIcon(Color.White, 18.dp) }
            RoundIcon("Volume des apps", onClick = openMixer) { SpeakerIcon(Color.White, 20.dp, 2) }
            val sc = rememberCoroutineScope()
            val cx = LocalContext.current
            RoundIcon("Éteindre l'écran du PC", onClick = { sc.launch { if (Pc.screenOff()) toast(cx, "Écran du PC éteint") } }) {
                androidx.compose.material3.Icon(MIcons.Rounded.DesktopAccessDisabled, null, tint = Color.White, modifier = Modifier.size(19.dp))
            }
            RoundIcon("Réglages", onClick = openSettings) { GearIcon(Color.White, 20.dp) }
        }
    }
}

@Composable
private fun PencilIcon(c: Color, size: Dp) = Canvas(Modifier.size(size)) {
    val w = size.toPx(); val s = w / 24f
    val p = Path().apply {
        moveTo(4f * s, 20f * s); lineTo(4.6f * s, 16.2f * s); lineTo(15.8f * s, 5f * s)
        lineTo(19f * s, 8.2f * s); lineTo(7.8f * s, 19.4f * s); close()
    }
    drawPath(p, c, style = Stroke(2f * s, join = StrokeJoin.Round))
    drawLine(c, Offset(13.6f * s, 7.2f * s), Offset(16.8f * s, 10.4f * s), 2f * s)
}

@Composable
private fun GearIcon(c: Color, size: Dp) = Canvas(Modifier.size(size)) {
    val r = size.toPx() / 2; val ctr = center
    for (i in 0 until 8) {
        val a = Math.toRadians(i * 45.0).toFloat()
        drawLine(c, Offset(ctr.x + r * .55f * kotlin.math.cos(a), ctr.y + r * .55f * kotlin.math.sin(a)),
            Offset(ctr.x + r * .92f * kotlin.math.cos(a), ctr.y + r * .92f * kotlin.math.sin(a)), r * .3f, StrokeCap.Round)
    }
    drawCircle(c, r * .62f, ctr)
    drawCircle(Color(0xFF2A2B30), r * .26f, ctr)
}

// ---- deck keys: icons, toggles, library

/** Icons a key can use ("mi:<name>"); Material Symbols, drawn by the app. */
private val KeyIcons: List<Pair<String, androidx.compose.ui.graphics.vector.ImageVector>> = listOf(
        "mic" to MIcons.Rounded.Mic, "mic_off" to MIcons.Rounded.MicOff, "record" to MIcons.Rounded.FiberManualRecord, "videocam" to MIcons.Rounded.Videocam, "screenshot" to MIcons.Rounded.Screenshot,
        "camera" to MIcons.Rounded.PhotoCamera, "volume_up" to MIcons.AutoMirrored.Rounded.VolumeUp,
        "volume_down" to MIcons.AutoMirrored.Rounded.VolumeDown,
        "volume_off" to MIcons.AutoMirrored.Rounded.VolumeOff,
        "play" to MIcons.Rounded.PlayArrow, "pause" to MIcons.Rounded.Pause,
        "next" to MIcons.Rounded.SkipNext, "prev" to MIcons.Rounded.SkipPrevious, "music" to MIcons.Rounded.MusicNote, "headset" to MIcons.Rounded.Headset, "lock" to MIcons.Rounded.Lock, "sleep" to MIcons.Rounded.Bedtime,
        "power" to MIcons.Rounded.PowerSettingsNew, "restart" to MIcons.Rounded.RestartAlt, "logout" to MIcons.AutoMirrored.Rounded.Logout,
        "dark" to MIcons.Rounded.DarkMode, "light" to MIcons.Rounded.LightMode, "coffee" to MIcons.Rounded.Coffee,
        "desktop" to MIcons.Rounded.DesktopWindows, "window" to MIcons.Rounded.WebAsset, "close" to MIcons.Rounded.Close, "fullscreen" to MIcons.Rounded.Fullscreen, "minimize" to MIcons.Rounded.Minimize,
        "settings" to MIcons.Rounded.Settings, "apps" to MIcons.Rounded.Apps, "folder" to MIcons.Rounded.Folder, "download" to MIcons.Rounded.Download, "delete" to MIcons.Rounded.Delete,
        "link" to MIcons.Rounded.Link, "web" to MIcons.Rounded.Language, "search" to MIcons.Rounded.Search, "keyboard" to MIcons.Rounded.Keyboard, "text" to MIcons.Rounded.TextFields, "terminal" to MIcons.Rounded.Terminal,
        "code" to MIcons.Rounded.Code, "copy" to MIcons.Rounded.ContentCopy, "paste" to MIcons.Rounded.ContentPaste, "undo" to MIcons.AutoMirrored.Rounded.Undo,
        "clipboard" to MIcons.Rounded.ContentPasteSearch, "emoji" to MIcons.Rounded.EmojiEmotions, "game" to MIcons.Rounded.SportsEsports, "chat" to MIcons.AutoMirrored.Rounded.Chat,
        "mail" to MIcons.Rounded.Mail, "star" to MIcons.Rounded.Star, "heart" to MIcons.Rounded.Favorite, "bolt" to MIcons.Rounded.Bolt, "rocket" to MIcons.Rounded.RocketLaunch, "timer" to MIcons.Rounded.Timer,
        "home" to MIcons.Rounded.Home, "brush" to MIcons.Rounded.Brush, "build" to MIcons.Rounded.Build, "cloud" to MIcons.Rounded.Cloud, "wifi" to MIcons.Rounded.Wifi, "bluetooth" to MIcons.Rounded.Bluetooth,
        "task" to MIcons.Rounded.Checklist, "monitor" to MIcons.Rounded.Monitor, "memory" to MIcons.Rounded.Memory, "notif_off" to MIcons.Rounded.NotificationsOff,
    )
private val KeyIconMap = KeyIcons.toMap()

/** What a key shows when its icon is on "auto". */
private fun autoIcon(b: DeckButton, on: Boolean?): String = when (b.type) {
    "url" -> "link"; "text" -> "text"; "command" -> "terminal"; "screenshot" -> "screenshot"; "mute" -> "volume_off"
    "lock" -> "lock"; "sleep" -> "sleep"; "folder" -> "folder"; "close" -> "close"; "app" -> "apps"; "multi" -> "bolt"
    "keys" -> when (b.target) { "win+alt+r" -> "record"; "win+alt+g" -> "videocam"; "win+shift+s", "win+printscreen" -> "screenshot"
        "win+d" -> "desktop"; "win+v" -> "clipboard"; "win+." -> "emoji"; "ctrl+c" -> "copy"; "ctrl+v" -> "paste"; "ctrl+z" -> "undo"
        "alt+f4" -> "close"; "win+l" -> "lock"; "win+e" -> "folder"; "ctrl+shift+esc" -> "monitor"; "win+up" -> "fullscreen"
        "win+down" -> "minimize"; "win+g" -> "game"; else -> "keyboard" }
    "media" -> when (b.target) { "next" -> "next"; "prev" -> "prev"; "volup" -> "volume_up"; "voldown" -> "volume_down"; else -> "play" }
    "toggle" -> when (b.target) { "mic" -> if (on == true) "mic_off" else "mic"; "mute" -> if (on == true) "volume_off" else "volume_up"
        "dark" -> if (on == true) "dark" else "light"; else -> "coffee" }
    "power" -> when (b.target) { "restart" -> "restart"; "logoff" -> "logout"; else -> "power" }
    else -> "bolt"
}

/** Toggles are "on" when: mic/sound are LIVE, dark mode on, stay-awake on. (The PC reports mic/mute as "muted".) */
private fun toggleLit(b: DeckButton, states: Map<String, Boolean>, index: Int = -1): Boolean? {
    if (b.isAppKey) return states["app:$index"] ?: false   // lit = the app is open
    if (b.type != "toggle") return null
    val v = states[b.target] ?: return null
    return if (b.target == "mic" || b.target == "mute") !v else v
}

private fun usesAppIcon(b: DeckButton) = b.icon.startsWith("img:") || (b.icon.isBlank() && (b.type in setOf("app", "launch", "command", "close", "url")))

@Composable
private fun KeyBadge(index: Int, b: DeckButton, style: String, big: Dp, states: Map<String, Boolean> = emptyMap()) {
    val col = Color(b.color)
    val onCol = if (WidgetStyle.lum(b.color) > .6f) Color.Black else Color.White
    val appIcon by produceState<android.graphics.Bitmap?>(null, index, b) { value = if (index >= 0 && usesAppIcon(b)) Pc.buttonIcon(index, b) else null }
    val tint = if (style == "solid") Color.White.copy(alpha = .22f) else col
    val raw = states[b.target]
    when {
        appIcon != null -> androidx.compose.foundation.Image(appIcon!!.asImageBitmap(), b.label, Modifier.size(big))
        b.icon.isNotBlank() && !b.icon.startsWith("mi:") && !b.icon.startsWith("img:") -> Box(Modifier.size(big).clip(RoundedCornerShape(big * .3f)).background(tint), contentAlignment = Alignment.Center) {
            Text(b.icon, fontSize = (big.value * .55f).sp)
        }
        else -> {
            val name = if (b.icon.startsWith("mi:")) b.icon.removePrefix("mi:").let {
                // a chosen mic/volume icon still follows the toggle
                if (b.type == "toggle" && raw == true) when (it) { "mic" -> "mic_off"; "volume_off", "volume_up" -> "volume_off"; else -> it }
                else if (b.type == "toggle" && raw == false) when (it) { "mic_off" -> "mic"; "volume_off" -> "volume_up"; else -> it } else it
            } else autoIcon(b, raw)
            Box(Modifier.size(big).clip(RoundedCornerShape(big * .3f)).background(tint), contentAlignment = Alignment.Center) {
                androidx.compose.material3.Icon(KeyIconMap[name] ?: KeyIconMap.getValue("bolt"), null,
                    tint = if (style == "solid") Color.White else onCol, modifier = Modifier.size(big * .62f))
            }
        }
    }
}

/**
 * One key: press → the PC does it, and the key answers with ✓ (or ✕ if the PC didn't).
 * Long press → its second action, when it has one. Keys that ask for it want a second tap.
 */
@Composable
private fun DeckKey(
    index: Int, b: DeckButton, style: String, editing: Boolean, states: Map<String, Boolean>,
    onHold: (suspend () -> Boolean)? = null, onTap: suspend () -> Boolean,
) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var down by remember { mutableStateOf(false) }
    var armed by remember { mutableStateOf(false) }  // keys that ask for confirmation, and power keys
    var result by remember { mutableStateOf<Boolean?>(null) }  // ✓ / ✕ for a moment
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(armed) { if (armed) { delay(3000); armed = false } }
    LaunchedEffect(result) { if (result != null) { delay(900); result = null } }
    val glow by animateFloatAsState(if (down || busy) 1f else 0f, tween(160), label = "dg")
    val flash by animateFloatAsState(if (result != null) 1f else 0f, tween(180), label = "fl")
    val lit = toggleLit(b, states, index)
    val litF by animateFloatAsState(if (lit == false) 0f else 1f, tween(220), label = "lit")
    val col = if (armed) Color(0xFFFF453A) else Color(b.color)
    val base = when (style) {
        "solid" -> lerp(col, Color.White, glow * .25f)
        "outline" -> col.copy(alpha = glow * .35f)
        else -> lerp(col.copy(alpha = .22f), col.copy(alpha = .55f), glow)
    }
    val bg = lerp(Color.White.copy(alpha = .05f), base, .25f + .75f * litF)
    val fg = if (style == "solid" && litF > .5f && WidgetStyle.lum(b.color) > .6f) Color.Black else Color.White
    val needsConfirm = b.confirm || b.type == "power"
    val tapNow by rememberUpdatedState(onTap)
    val holdNow by rememberUpdatedState(onHold)
    var bounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    val kind = if (editing || index < 0) null else morphKind(b)
    fun fire(hold: Boolean) {
        if (!hold && kind != null) {  // this key opens into its panel, which does the action
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
            PcUi.key.value = KeyOpen(index, b, bounds, kind, lit); return
        }
        val f = if (hold) holdNow ?: return else tapNow
        busy = true
        haptic.performHapticFeedback(if (hold) androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress else androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
        scope.launch { result = runCatching { f() }.getOrDefault(false); busy = false }
    }
    val fireNow by rememberUpdatedState<(Boolean) -> Unit>({ h -> fire(h) })
    val opened by PcUi.key.collectAsState()
    val hidden = opened?.index == index && kind != null
    Box(Modifier.then(if (b.wide) Modifier.aspectRatio(2.08f) else Modifier.aspectRatio(1f)).enterBlur(index % 12).onGloballyPositioned { bounds = it.boundsInRoot() }
        .jelly(down).graphicsLayer { alpha = if (hidden) 0f else 1f }) {
        Box(
            Modifier.fillMaxSize().clip(RoundedCornerShape(22.dp)).background(bg)
                .then(if (style == "outline") Modifier.border(2.dp, col.copy(alpha = .4f + .6f * litF), RoundedCornerShape(22.dp)) else Modifier)
                .pointerInput(b, editing, armed, onHold != null) {
                    detectTapGestures(
                        onPress = { down = true; tryAwaitRelease(); down = false },
                        onLongPress = if (onHold != null) ({ fireNow(true) }) else null,
                        onTap = { if (!editing && needsConfirm && !armed) armed = true else { armed = false; fireNow(false) } },
                    )
                }
                .semantics { contentDescription = b.label + (if (lit != null) if (lit) ", activé" else ", désactivé" else "") + (if (onHold != null) ", appui long : autre action" else ""); role = Role.Button }
                .padding(12.dp),
        ) {
            if (b.hideLabel && !armed) Box(Modifier.align(Alignment.Center).graphicsLayer { alpha = .5f + .5f * litF }) { KeyBadge(index, b, style, if (b.wide) 52.dp else 46.dp, states) }
            else {
                Box(Modifier.align(Alignment.TopStart).graphicsLayer { alpha = .5f + .5f * litF }) { KeyBadge(index, b, style, 34.dp, states) }
                Text(if (armed) "Toucher encore pour confirmer" else b.label, color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 15.sp, modifier = Modifier.align(Alignment.BottomStart))
            }
            Row(Modifier.align(Alignment.TopEnd), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onHold != null) Box(Modifier.size(5.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = .45f)))
                if (lit != null) Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(if (lit) Green else Color.White.copy(alpha = .3f)))
            }
        }
        // the PC's answer
        if (flash > 0f) Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = flash }.clip(RoundedCornerShape(22.dp))
                .background((if (result == false) Color(0xFFFF453A) else Green).copy(alpha = .28f)),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.material3.Icon(if (result == false) MIcons.Rounded.Close else MIcons.Rounded.Check, null,
                tint = Color.White, modifier = Modifier.size(30.dp).graphicsLayer { scaleX = .7f + .3f * flash; scaleY = .7f + .3f * flash })
        }
    }
}

@Composable
private fun AddKey(onTap: () -> Unit) {
    Box(
        Modifier.aspectRatio(1f).clip(RoundedCornerShape(20.dp)).border(2.dp, Color.White.copy(alpha = .25f), RoundedCornerShape(20.dp))
            .clickable(onClickLabel = "Ajouter un bouton") { onTap() },
        contentAlignment = Alignment.Center,
    ) { Text("+", color = Color.White.copy(alpha = .7f), fontSize = 34.sp, fontWeight = FontWeight.Light) }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Chips(options: List<Pair<String, String>>, selected: String, pick: (String) -> Unit) {
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (k, l) ->
            val on = k == selected
            Text(l, color = if (on) Color.Black else Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(if (on) Color.White else Color.White.copy(alpha = .1f))
                    .clickable { pick(k) }.padding(horizontal = 14.dp, vertical = 9.dp))
        }
    }
}

private val KeyColors = listOf(
    0xFF1ED760, 0xFF34C759, 0xFF30B0C7, 0xFF0A84FF, 0xFF5865F2, 0xFFBF5AF2,
    0xFFFF2D55, 0xFFFF453A, 0xFFFF9F0A, 0xFFFFD60A, 0xFF8E8E93, 0xFF2C2C2E,
).map { it.toInt() }

private val ActionTypes = listOf(
    "app" to "Ouvrir / fermer une app", "url" to "Ouvrir un lien", "folder" to "Ouvrir un dossier", "keys" to "Raccourci clavier",
    "toggle" to "Interrupteur", "media" to "Musique", "text" to "Écrire un texte", "command" to "Commande",
    "close" to "Fermer une app", "screenshot" to "Capture", "lock" to "Verrouiller", "sleep" to "Veille", "power" to "Éteindre…",
)

private val KeyPresets = listOf(
    "win+shift+s" to "Capture", "win+alt+r" to "Enregistrer l'écran", "win+alt+g" to "Clip 30 s", "win+g" to "Game Bar",
    "win+d" to "Bureau", "alt+tab" to "Changer d'app", "win+tab" to "Vue des tâches", "ctrl+win+right" to "Bureau suivant",
    "ctrl+win+left" to "Bureau précédent", "win+up" to "Agrandir", "win+down" to "Réduire", "alt+f4" to "Fermer la fenêtre",
    "ctrl+shift+esc" to "Gestionnaire des tâches", "win+e" to "Explorateur", "win+v" to "Presse-papiers", "win+." to "Emoji",
    "ctrl+c" to "Copier", "ctrl+v" to "Coller", "ctrl+z" to "Annuler", "win+l" to "Verrouiller",
)

/** Ready-made keys, grouped. None of them are on the deck by default: pick what you want. */
private data class Preset(val group: String, val b: DeckButton)

private val Presets: List<Preset> = run {
    fun p(g: String, label: String, color: Long, icon: String, type: String, target: String = "") =
        Preset(g, DeckButton(label, color.toInt(), if (icon.isEmpty()) "" else "mi:$icon", type, target))
    listOf(
        p("Micro & son", "Micro", 0xFFFF453A, "mic", "toggle", "mic"),
        p("Micro & son", "Son du PC", 0xFFFF9F0A, "volume_up", "toggle", "mute"),
        p("Micro & son", "Volume +", 0xFF0A84FF, "volume_up", "media", "volup"),
        p("Micro & son", "Volume −", 0xFF0A84FF, "volume_down", "media", "voldown"),
        p("Micro & son", "Lecture / pause", 0xFF1ED760, "play", "media", "playpause"),
        p("Micro & son", "Suivant", 0xFF1ED760, "next", "media", "next"),
        p("Micro & son", "Précédent", 0xFF1ED760, "prev", "media", "prev"),
        p("Enregistrement", "Enregistrer l'écran", 0xFFFF2D55, "record", "keys", "win+alt+r"),
        p("Enregistrement", "Clip 30 s", 0xFFFF2D55, "videocam", "keys", "win+alt+g"),
        p("Enregistrement", "Capture", 0xFFBF5AF2, "screenshot", "screenshot"),
        p("Enregistrement", "Capture plein écran", 0xFFBF5AF2, "camera", "keys", "win+printscreen"),
        p("Enregistrement", "Game Bar", 0xFF34C759, "game", "keys", "win+g"),
        p("Fenêtres", "Bureau", 0xFF30B0C7, "desktop", "keys", "win+d"),
        p("Fenêtres", "Changer d'app", 0xFF30B0C7, "window", "keys", "alt+tab"),
        p("Fenêtres", "Vue des tâches", 0xFF30B0C7, "apps", "keys", "win+tab"),
        p("Fenêtres", "Bureau suivant", 0xFF30B0C7, "next", "keys", "ctrl+win+right"),
        p("Fenêtres", "Bureau précédent", 0xFF30B0C7, "prev", "keys", "ctrl+win+left"),
        p("Fenêtres", "Agrandir", 0xFF30B0C7, "fullscreen", "keys", "win+up"),
        p("Fenêtres", "Fermer la fenêtre", 0xFFFF453A, "close", "keys", "alt+f4"),
        p("Système", "Mode sombre", 0xFF5865F2, "dark", "toggle", "dark"),
        p("Système", "Rester éveillé", 0xFFFF9F0A, "coffee", "toggle", "awake"),
        p("Système", "Verrouiller", 0xFF8E8E93, "lock", "lock"),
        p("Système", "Veille", 0xFF2C2C2E, "sleep", "sleep"),
        p("Système", "Gestionnaire des tâches", 0xFF34C759, "monitor", "keys", "ctrl+shift+esc"),
        p("Système", "Paramètres", 0xFF8E8E93, "settings", "url", "ms-settings:"),
        p("Système", "Explorateur", 0xFFFFD60A, "folder", "keys", "win+e"),
        p("Système", "Téléchargements", 0xFFFFD60A, "download", "folder", "~\\Downloads"),
        p("Système", "Presse-papiers", 0xFF8E8E93, "clipboard", "keys", "win+v"),
        p("Système", "Vider la corbeille", 0xFFFF453A, "delete", "command", "powershell -NoProfile -Command Clear-RecycleBin -Force"),
        p("Système", "Éteindre", 0xFFFF453A, "power", "power", "shutdown"),
        p("Système", "Redémarrer", 0xFFFF9F0A, "restart", "power", "restart"),
        p("Liens", "YouTube", 0xFFFF0033, "web", "url", "https://www.youtube.com"),
        p("Liens", "Claude", 0xFFD97757, "chat", "url", "https://claude.ai"),
        p("Liens", "GitHub", 0xFF2C2C2E, "code", "url", "https://github.com"),
        p("Liens", "Gmail", 0xFFFF453A, "mail", "url", "https://mail.google.com"),
    )
}

private fun agoFr(epochSec: Long): String {
    val d = System.currentTimeMillis() / 1000 - epochSec
    return when {
        d < 60 -> "à l'instant"
        d < 3600 -> "il y a ${d / 60} min"
        d < 86400 -> "il y a ${d / 3600} h"
        else -> "il y a ${d / 86400} j"
    }
}

@Composable
private fun SessionRow(title: String, sub: String, selected: Boolean, active: Boolean, onTap: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = if (selected) .16f else .05f))
            .clickable { onTap() }.padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(if (active) Color(0xFFD97757) else Color.White.copy(alpha = .25f)))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = Color.White.copy(alpha = .5f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (selected) Text("✓", color = Green, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

/** What the live Claude panel is, and how to get something in it. */
@Composable
private fun ClaudeGuide(close: () -> Unit) {
    Sheet(close) {
        Text("Claude en direct", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("Tu suis depuis le téléphone ce que Claude Code fait sur ton PC, pendant que la musique tourne.", color = Color.White.copy(alpha = .7f), fontSize = 15.sp)
        StepCard("1", "Garde Island PC lancé", "Il tourne près de l'horloge et démarre avec Windows : rien à faire.") {}
        StepCard("2", "Utilise Claude Code sur ce PC", "Dans un terminal ou dans l'app. Chaque session est enregistrée sur le PC, et Island PC la lit.") {
            Bullet("Les conversations sur claude.ai ou sur un autre ordi ne sont pas sur ce PC : elles n'apparaissent pas.")
        }
        StepCard("3", "Regarde", "Par défaut, Island suit la session la plus récente.") {
            Bullet("À droite, dans une bulle : ce que tu as demandé.")
            Bullet("En blanc : ce que Claude répond.")
            Bullet("En petit gris : ce qu'il fait (commande lancée, fichier lu ou modifié). Tu peux les masquer.")
            Bullet("Point orange qui pulse : Claude travaille en ce moment.")
        }
        Section("Bon à savoir") {
            Bullet("C'est en lecture seule : on ne peut pas écrire à Claude depuis le téléphone.")
            Bullet("Rien ne passe par internet : le téléphone lit directement ton PC sur ton réseau.")
            Bullet("Pour suivre une autre session, ou changer la taille du texte : Réglages › PC.")
        }
        Pill("Ouvrir les réglages", Color.White, Color.Black) { close(); AppUi.settings.value = true }
    }
}

/** Just enough Markdown for Claude's replies: **bold**, `code`, # titles. */
private fun mdLite(src: String): androidx.compose.ui.text.AnnotatedString = androidx.compose.ui.text.buildAnnotatedString {
    src.lines().forEachIndexed { li, raw ->
        if (li > 0) append("\n")
        var line = raw
        val title = line.trimStart().startsWith("#")
        if (title) line = line.trimStart().trimStart('#').trimStart()
        if (line.trimStart().startsWith("- ")) line = line.replaceFirst("- ", "• ")
        if (title) pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold, color = Color.White))
        var i = 0
        while (i < line.length) {
            when {
                line.startsWith("**", i) -> {
                    val e = line.indexOf("**", i + 2)
                    if (e > 0) { withStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold, color = Color.White)) { append(line.substring(i + 2, e)) }; i = e + 2 }
                    else { append("**"); i += 2 }
                }
                line[i] == '`' -> {
                    val e = line.indexOf('`', i + 1)
                    if (e > 0) { withStyle(androidx.compose.ui.text.SpanStyle(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, background = Color.White.copy(alpha = .1f))) { append(line.substring(i + 1, e)) }; i = e + 1 }
                    else { append('`'); i++ }
                }
                else -> { append(line[i]); i++ }
            }
        }
        if (title) pop()
    }
}

/** Conversations on the PC: discussions (started from the phone) and code sessions, newest first. */
@Composable
private fun SessionPicker(close: () -> Unit) {
    val sessions by Pc.sessions.collectAsState()
    val projects by Pc.projects.collectAsState()
    val root by Pc.projectsRoot.collectAsState()
    val look by Pc.look.collectAsState()
    val err by Pc.claudeError.collectAsState()
    var tab by remember { mutableStateOf("all") }
    var newName by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { Pc.refreshProjects(); while (true) { Pc.refreshSessions(); delay(4000) } }
    fun startIn(project: String) {
        Pc.setLook(look.copy(claudeSession = "new", claudeProject = project)); close(); PcUi.claudeFull.value = true
    }
    Sheet(close) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Claude", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Pill("＋ Discussion", Green, Color.Black) { startIn("") }
        }
        Chips(listOf("all" to "Conversations", "projects" to "Projets", "chat" to "Discussions"), tab) { tab = it }
        if (tab == "projects") {
            Text("Dossiers de ${root.ifBlank { "Louca" }} : choisis-en un pour y travailler avec Claude.", color = Color.White.copy(alpha = .5f), fontSize = 13.sp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(newName, { newName = it.take(60) }, singleLine = true, placeholder = { Text("Nouveau projet") },
                    shape = RoundedCornerShape(16.dp), modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Green, focusedTextColor = Color.White, unfocusedTextColor = Color.White))
                Pill("Créer", Green, Color.Black, enabled = newName.isNotBlank()) {
                    val n = newName.trim(); newName = ""
                    scope.launch { Pc.createProject(n)?.let { startIn(it) } }
                }
            }
            if (err.isNotBlank()) Text(err, color = Color(0xFFFF8A80), fontSize = 12.sp)
            projects.forEach { pr ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = if (look.claudeProject == pr.name) .16f else .05f))
                        .clickable { startIn(pr.name) }.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.Icon(MIcons.Rounded.Folder, null, tint = Color(0xFFFFD60A), modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(pr.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(agoFr(pr.last), color = Color.White.copy(alpha = .45f), fontSize = 12.sp)
                    }
                    Tap(44.dp, "Ouvrir ${pr.name} dans VS Code", { scope.launch { Pc.openProject(pr.name) } }) {
                        androidx.compose.material3.Icon(MIcons.Rounded.Code, null, tint = Color.White.copy(alpha = .8f), modifier = Modifier.size(20.dp))
                    }
                }
            }
            return@Sheet
        }
        SessionRow("Automatique", "suit la conversation la plus récente", look.claudeSession.isBlank(), false) { Pc.setLook(look.copy(claudeSession = "")); close() }
        sessions.filter { tab == "all" || it.chat }.forEach { c ->
            val sel = look.claudeSession == c.id
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = if (sel) .16f else .05f))
                    .clickable { Pc.setLook(look.copy(claudeSession = c.id)); close() }.padding(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(Modifier.padding(top = 5.dp).size(8.dp).clip(RoundedCornerShape(4.dp)).background(if (c.active) Color(0xFFD97757) else Color.White.copy(alpha = .25f)))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(c.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (c.preview.isNotBlank()) Text(c.preview, color = Color.White.copy(alpha = .6f), fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text((if (c.chat) "Discussion" else "Projet ${c.project}") + " · " + agoFr(c.mtime), color = Color.White.copy(alpha = .4f), fontSize = 12.sp)
                }
            }
        }
    }
}

/**
 * The Claude conversation, live — and you can answer it. Messages go to Claude Code on the PC
 * (it resumes the conversation, or starts a new discussion), and its answer streams in here.
 */
@Composable
private fun ClaudeFeed(modifier: Modifier, full: Boolean = false) {
    val all by Pc.claude.collectAsState()
    val active by Pc.claudeActive.collectAsState()
    val title by Pc.claudeTitle.collectAsState()
    val look by Pc.look.collectAsState()
    val running by Pc.claudeRunning.collectAsState()
    val err by Pc.claudeError.collectAsState()
    val pending by Pc.pendingPrompt.collectAsState()
    val sessions by Pc.sessions.collectAsState()
    val isNew = look.claudeSession == "new"
    val items = if (isNew) emptyList() else if (look.claudeTools) all else all.filter { it.kind != "tool" }
    val fs = look.claudeSize
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf("") }
    // the conversation shown: the pinned one, or the most recent in automatic mode
    val cur = if (look.claudeSession.isBlank()) sessions.firstOrNull() else sessions.firstOrNull { it.id == look.claudeSession }
    var mode by remember(look.claudeSession, cur?.id, look.claudeProject) {
        mutableStateOf(if ((isNew && look.claudeProject.isNotBlank()) || (!isNew && cur?.chat == false)) "code" else "chat")
    }
    var expanded by remember { mutableStateOf(setOf<Int>()) }
    LaunchedEffect(Unit) { Pc.refreshSessions() }
    LaunchedEffect(running) { while (running) { delay(1500); Pc.pollClaude() } }
    // always show the very end of the last answer (not its first line), also once the list has been laid out
    LaunchedEffect(items.size, items.lastOrNull()?.text?.length, pending, running, full) {
        val n = items.size + (if (pending.isNotBlank()) 1 else 0) + (if (running) 1 else 0)
        if (n > 0) {
            state.scrollToItem(n - 1)
            repeat(3) { withFrameNanos { }; state.scrollBy(1e6f) }
        }
    }
    Column(modifier.fillMaxWidth().then(if (!full) Modifier.onGloballyPositioned { PcUi.claudeFrom = it.boundsInRoot() } else Modifier)
        .clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = .07f)).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val pulse by rememberInfiniteTransition(label = "cp").animateFloat(.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "cpa")
            val live = active || running
            Box(Modifier.size(8.dp).graphicsLayer { alpha = if (live) pulse else .4f }.clip(RoundedCornerShape(4.dp)).background(if (live) Color(0xFFD97757) else Color.White))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = "Choisir une conversation") { PcUi.sessions.value = true }) {
                Text(when { isNew && look.claudeProject.isNotBlank() -> "Nouveau · ${look.claudeProject}"; isNew -> "Nouvelle discussion"; cur != null -> cur.title; else -> "Claude" + (if (title.isNotBlank()) " · $title" else "") },
                    color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text((if (look.claudeSession.isBlank()) "la plus récente" else if (isNew) "écris ton premier message" else if (cur?.chat == true) "discussion" else "code · ${cur?.project ?: title}") + "  ▾",
                    color = Color.White.copy(alpha = .5f), fontSize = 12.sp, maxLines = 1)
            }
            Box(Modifier.size(30.dp).clip(RoundedCornerShape(15.dp)).background(Color.White.copy(alpha = .1f))
                .clickable(onClickLabel = if (full) "Réduire" else "Plein écran") { PcUi.claudeFull.value = !full }, contentAlignment = Alignment.Center) {
                androidx.compose.material3.Icon(if (full) MIcons.Rounded.CloseFullscreen else MIcons.Rounded.OpenInFull, null, tint = Color.White, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(6.dp))
            Box(Modifier.size(30.dp).clip(RoundedCornerShape(15.dp)).background(Color.White.copy(alpha = .1f)).clickable(onClickLabel = "Guide") { PcUi.guide.value = true },
                contentAlignment = Alignment.Center) { Text("?", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (items.isEmpty() && pending.isBlank() && !running) Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (isNew) "Demande ce que tu veux à Claude" else "Aucune conversation pour l'instant", color = Color.White.copy(alpha = .6f), fontSize = 14.sp)
                if (!isNew) Text("Nouvelle discussion", color = Green, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 6.dp).clickable { Pc.setLook(look.copy(claudeSession = "new")) })
            }
            else LazyColumn(state = state, verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize().then(
                // the soft edges only when there's room for them: full screen, upright
                if (full && LocalConfiguration.current.orientation != Configuration.ORIENTATION_LANDSCAPE) Modifier.edgeBlur(top = 16.dp, bottom = 10.dp) else Modifier)) {
                items(items.size) { i ->
                    val it = items[i]
                    val open = i in expanded
                    val toggle = Modifier.clickable { expanded = if (open) expanded - i else expanded + i }
                    when {
                        it.kind == "tool" -> Row(verticalAlignment = Alignment.CenterVertically, modifier = toggle) {
                            Box(Modifier.size(5.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = .4f)))
                            Spacer(Modifier.width(8.dp))
                            Text(it.text, color = Color.White.copy(alpha = .5f), fontSize = (fs - 2).sp, maxLines = if (open) 12 else 1, overflow = TextOverflow.Ellipsis, style = Num)
                        }
                        it.role == "user" -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Text(it.text, color = Color.White, fontSize = fs.sp, maxLines = if (open) 100 else 4, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = .14f)).then(toggle).padding(horizontal = 12.dp, vertical = 8.dp))
                        }
                        else -> Text(mdLite(it.text), color = Color.White.copy(alpha = .88f), fontSize = fs.sp, lineHeight = (fs + 5).sp,
                            maxLines = if (open || full) 400 else 8, overflow = TextOverflow.Ellipsis, modifier = toggle)
                    }
                }
                if (pending.isNotBlank()) item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Text(pending, color = Color.White, fontSize = fs.sp, maxLines = 4, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = .14f)).padding(horizontal = 12.dp, vertical = 8.dp))
                    }
                }
                if (running) item {
                    val dots by rememberInfiniteTransition(label = "th").animateFloat(0f, 3f, infiniteRepeatable(tween(1200)), label = "thd")
                    Text("Claude réfléchit" + ".".repeat(dots.toInt() + 1), color = Color(0xFFD97757), fontSize = (fs - 1).sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (err.isNotBlank()) Text(err, color = Color(0xFFFF8A80), fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        // answer box — slim: a one-line bar on the panel, a messaging-style field full screen
        Spacer(Modifier.height(8.dp))
        val accentC = Color(0xFFD97757)
        val modeIcon = if (mode == "chat") MIcons.AutoMirrored.Rounded.Chat else MIcons.Rounded.Code
        if (!full) Row(
            Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = .08f))
                .clickable(onClickLabel = "Écrire à Claude") { PcUi.claudeType = true; PcUi.claudeFull.value = true }.padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.material3.Icon(modeIcon, null, tint = Color.White.copy(alpha = .5f), modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(10.dp))
            Text(if (running) "Claude répond…" else "Écrire à Claude", color = Color.White.copy(alpha = .45f), fontSize = 14.sp, modifier = Modifier.weight(1f))
            if (running) Box(Modifier.size(32.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = .12f))
                .clickable(onClickLabel = "Arrêter") { scope.launch { Pc.stopClaude() } }, contentAlignment = Alignment.Center) {
                androidx.compose.material3.Icon(MIcons.Rounded.Stop, null, tint = Color.White, modifier = Modifier.size(16.dp))
            }
        } else {
            val canSend = draft.isNotBlank() && !running
            val focus = remember { androidx.compose.ui.focus.FocusRequester() }
            // the keyboard only when you asked to write (« Écrire à Claude »), not when you just enlarge the card
            LaunchedEffect(Unit) { if (PcUi.claudeType) { PcUi.claudeType = false; runCatching { focus.requestFocus() } } }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = .09f))
                    .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                // mode: one small round button inside the field
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(18.dp)).background(if (mode == "code") accentC.copy(alpha = .25f) else Color.Transparent)
                    .clickable(onClickLabel = if (mode == "chat") "Passer en mode Code" else "Passer en mode Discussion") { mode = if (mode == "chat") "code" else "chat" },
                    contentAlignment = Alignment.Center) {
                    androidx.compose.material3.Icon(modeIcon, null, tint = if (mode == "code") accentC else Color.White.copy(alpha = .6f), modifier = Modifier.size(18.dp))
                }
                androidx.compose.foundation.text.BasicTextField(
                    draft, { draft = it },
                    textStyle = TextStyle(fontSize = 15.sp, color = Color.White, lineHeight = 20.sp),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(accentC), maxLines = 5,
                    modifier = Modifier.weight(1f).padding(horizontal = 6.dp, vertical = 8.dp).focusRequester(focus),
                    decorationBox = { inner ->
                        Box {
                            if (draft.isEmpty()) Text(if (running) "Claude répond…" else if (mode == "chat") "Écrire à Claude" else "Demander à Claude (peut modifier le projet)",
                                color = Color.White.copy(alpha = .4f), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            inner()
                        }
                    },
                )
                Box(
                    Modifier.size(36.dp).clip(RoundedCornerShape(18.dp))
                        .background(if (running) Color.White.copy(alpha = .15f) else if (canSend) accentC else Color.White.copy(alpha = .06f))
                        .clickable(enabled = canSend || running, onClickLabel = if (running) "Arrêter" else "Envoyer") {
                            if (running) scope.launch { Pc.stopClaude() }
                            else {
                                val t = draft.trim(); draft = ""
                                val sid = if (isNew) "" else look.claudeSession.ifBlank { sessions.firstOrNull()?.id.orEmpty() }
                                scope.launch { Pc.sendClaude(t, sid, mode) }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.material3.Icon(if (running) MIcons.Rounded.Stop else MIcons.Rounded.ArrowUpward, null,
                        tint = if (canSend || running) Color.White else Color.White.copy(alpha = .35f), modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun PcSetup(failed: Boolean) {
    val ctx = LocalContext.current
    var addr by remember { mutableStateOf(Pc.address.value) }
    var code by remember { mutableStateOf(Pc.code.value) }
    var found by remember { mutableStateOf<List<Pc.Found>>(emptyList()) }
    var searching by remember { mutableStateOf(true) }
    var manual by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        while (true) {
            searching = true
            val f = Pc.discover().distinctBy { it.name }  // one row per PC, even with Ethernet + Wi-Fi
            found = f; searching = false
            if (f.size == 1 && addr.isBlank()) addr = f[0].addr
            delay(4000)
        }
    }
    val field = OutlinedTextFieldDefaults.colors(focusedBorderColor = Green, focusedTextColor = Color.White, unfocusedTextColor = Color.White)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 24.dp, bottom = 30.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Contrôle du PC", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text("Boutons façon Stream Deck, volume de chaque app, et ta session Claude Code en direct.", color = Color.White.copy(alpha = .6f), fontSize = 15.sp)
        val err by Pc.error.collectAsState()
        if (failed) Text(err.ifBlank { "Le PC ne répond pas : vérifie qu'Island PC tourne (icône près de l'horloge) et que vous êtes sur le même Wi-Fi." }, color = Color(0xFFFFB340), fontSize = 14.sp)
        StepCard("1", "Sur le PC, une seule fois", "Télécharge et lance IslandPC.exe. Il se met près de l'horloge et démarre avec Windows.") {
            Pill("Télécharger IslandPC.exe", Color.White, Color.Black) {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Louca90/Island-/releases/download/pc-latest/IslandPC.exe")))
            }
            Bullet("Si Windows SmartScreen bloque : Informations complémentaires › Exécuter quand même.")
            Bullet("Quand Windows le demande, autorise les réseaux privés.")
        }
        StepCard("2", "Choisis ton PC", if (searching && found.isEmpty()) "Recherche sur le Wi-Fi…" else if (found.isEmpty()) "Aucun PC trouvé pour l'instant." else "Trouvé sur le Wi-Fi :") {
            found.forEach { f ->
                val sel = addr == f.addr
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = if (sel) .16f else .06f))
                        .clickable { addr = f.addr }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DeviceIcon("computer", if (sel) Green else Color.White, 20.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(f.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text(f.addr, color = Color.White.copy(alpha = .5f), fontSize = 12.sp, style = Num)
                    }
                }
            }
            if (manual || found.isEmpty() && !searching)
                OutlinedTextField(addr, { addr = it.trim() }, singleLine = true, label = { Text("Adresse (Tailscale ou IP)") }, placeholder = { Text("192.168.1.20:8765") },
                    shape = RoundedCornerShape(16.dp), colors = field, modifier = Modifier.fillMaxWidth())
            else Text("Entrer l'adresse à la main", color = Color.White.copy(alpha = .5f), fontSize = 13.sp, modifier = Modifier.clickable { manual = true })
        }
        StepCard("3", "Tape le code", "Il est affiché dans la fenêtre Island PC.") {
            OutlinedTextField(code, { code = it.filter(Char::isDigit).take(6) }, singleLine = true, placeholder = { Text("6 chiffres") }, shape = RoundedCornerShape(16.dp),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
                colors = field, modifier = Modifier.fillMaxWidth())
            Pill("Connecter", Green, Color.Black, enabled = addr.isNotBlank() && code.length == 6) {
                Pc.save(addr, code); scope.launch { Pc.heartbeat(); Pc.refreshButtons() }
            }
        }
    }
}

/** Volume of each app on the PC (Spotify, Discord, games…), plus the general volume. */
@Composable
private fun MixerSheet(close: () -> Unit) {
    val master by Pc.master.collectAsState()
    val apps by Pc.apps.collectAsState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { while (true) { Pc.refreshAudio(); delay(2000) } }
    Sheet(close) {
        Text("Volume du PC", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        if (master == null) Text("Le PC ne répond pas.", color = Color.White.copy(alpha = .6f), fontSize = 14.sp)
        (listOfNotNull(master) + apps).forEach { a ->
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(a.name, color = Color.White, fontSize = 15.sp, fontWeight = if (a.id == "master") FontWeight.Bold else FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text("${a.volume} %", color = Color.White.copy(alpha = .5f), fontSize = 13.sp, style = Num)
                    Tap(40.dp, if (a.muted) "Réactiver le son" else "Couper le son", { scope.launch { Pc.setMuted(a.id, !a.muted) } }) {
                        SpeakerIcon(if (a.muted) Color(0xFFFF6B6B) else Color.White.copy(alpha = .8f), 18.dp, if (a.muted) 0 else 2)
                    }
                }
                androidx.compose.material3.Slider(a.volume.toFloat(), { v -> scope.launch { Pc.setVolume(a.id, v.toInt()) } }, valueRange = 0f..100f)
            }
        }
    }
}

// ------------------------------------------------------------------ widget customisation

private val WBgs = listOf(0xFF0E0F12, 0xFFF4F2F7, 0xFF2A1A55, 0xFF0F2E24, 0xFF3A1414, 0xFF1B2A44).map { it.toInt() }
private val WAccents = listOf(0xFF1ED760, 0xFFFFFFFF, 0xFFC9B6FF, 0xFFFF9F0A, 0xFF16151A).map { it.toInt() }

@Composable
private fun WidgetScreen(close: () -> Unit) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { WidgetPrefs.load(ctx) }
    val st by WidgetPrefs.style.collectAsState()
    val pb by Spotify.playback.collectAsState()
    val cover by produceState(Covers.cached(pb?.track?.thumb), pb?.track?.thumb) { value = Covers.load(pb?.track?.thumb) }
    fun set(s: WidgetStyle) = WidgetPrefs.save(ctx, s)
    BackHandler { close() }
    Column(
        Modifier.fillMaxSize().background(Color.Black).windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Tap(44.dp, "Retour", close) {
                Canvas(Modifier.size(20.dp)) {
                    val w = size.width
                    drawLine(Color.White, Offset(w * .65f, w * .2f), Offset(w * .3f, w * .5f), w * .1f, StrokeCap.Round)
                    drawLine(Color.White, Offset(w * .3f, w * .5f), Offset(w * .65f, w * .8f), w * .1f, StrokeCap.Round)
                }
            }
            Text("Widget", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        }
        // live preview, drawn like the real widget
        Box(Modifier.fillMaxWidth().height(250.dp).clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF3B2F6E), Color(0xFF151022)))), contentAlignment = Alignment.Center) {
            WidgetPreview(st, pb, cover)
        }
        // ready-made looks; « Fond d'écran » takes its colours from the wallpaper, and follows it when it changes
        Section("Styles") {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val presets = listOf(
                    "Fond d'écran" to st.copy(wall = true, duotone = true, pill = true, opacity = 92, radius = 30),
                    "Lavande" to st.copy(wall = false, bg = 0xFF241A3A.toInt(), accent = 0xFF9A7FE0.toInt(), pill = true, duotone = true, opacity = 94, radius = 30),
                    "Nuit" to st.copy(wall = false, bg = 0xFF0E0F12.toInt(), accent = 0xFF1ED760.toInt(), pill = false, duotone = false, opacity = 100, radius = 28),
                    "Clair" to st.copy(wall = false, bg = 0xFFF4F2F7.toInt(), accent = 0xFF16151A.toInt(), pill = true, duotone = false, opacity = 100, radius = 28),
                )
                presets.forEach { (name, ps) ->
                    val on = ps == st
                    Pill(name, if (on) Color.White else Color.White.copy(alpha = .1f), if (on) Color.Black else Color.White) { set(ps) }
                }
            }
        }
        // a screenshot of the home screen → its wallpaper tone and its icons' colour → a proposed theme
        var prop by remember { mutableStateOf<ThemeFromImage.Proposal?>(null) }
        val scopeT = rememberCoroutineScope()
        val shot = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) scopeT.launch(kotlinx.coroutines.Dispatchers.IO) {
                val bmp = runCatching { ctx.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it) } }.getOrNull()
                prop = bmp?.let { ThemeFromImage.analyze(it) }
            }
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = .07f)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Thème depuis une capture", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text("Fais une capture de ton écran d'accueil : l'app trouve la couleur du fond et celle des icônes, et te propose le thème.",
                color = Color.White.copy(alpha = .55f), fontSize = 13.sp)
            prop?.let { pr ->
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf("Fond d'écran" to pr.wallpaper, "Icônes" to pr.icons, "Widget" to pr.bg, "Bouton" to pr.accent).forEachIndexed { i, (n, c) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.enterBlur(i)) {
                            Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(Color(c)).border(1.dp, Color.White.copy(alpha = .15f), RoundedCornerShape(13.dp)))
                            Text(n, color = Color.White.copy(alpha = .6f), fontSize = 11.sp)
                        }
                    }
                }
                Pill("Appliquer ce thème", Color(pr.accent), Color(if (WidgetStyle.lum(pr.accent) > .55f) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()), modifier = Modifier.fillMaxWidth()) {
                    set(st.copy(wall = false, bg = pr.bg, accent = pr.accent, pill = true, duotone = true, opacity = 94, radius = 30))
                }
            }
            Pill(if (prop == null) "Choisir la capture" else "Une autre capture", Color.White.copy(alpha = .1f), Color.White, modifier = Modifier.fillMaxWidth()) {
                shot.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Couleurs du fond d'écran", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text("Fond foncé et bouton clair pris de ton fond d'écran, mis à jour quand tu le changes", color = Color.White.copy(alpha = .5f), fontSize = 13.sp)
            }
            LiquidSwitch(st.wall) { set(st.copy(wall = it)) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Pochette teintée", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text("La pochette dans les deux couleurs du widget, comme un écran d'accueil monochrome", color = Color.White.copy(alpha = .5f), fontSize = 13.sp)
            }
            LiquidSwitch(st.duotone) { set(st.copy(duotone = it)) }
        }
        AnimatedVisibility(!st.wall) {
            Section("Fond") {
                Swatches(WBgs, st.bg) { set(st.copy(bg = it)) }
            }
        }
        Section("Opacité du fond · ${st.opacity} %") {
            androidx.compose.material3.Slider(st.opacity.toFloat(), { set(st.copy(opacity = it.toInt())) }, valueRange = 0f..100f)
        }
        Section("Arrondi · ${st.radius}") {
            androidx.compose.material3.Slider(st.radius.toFloat(), { set(st.copy(radius = it.toInt())) }, valueRange = 10f..40f)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Pastille derrière lecture", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text("Sinon juste l'icône, comme dans l'app", color = Color.White.copy(alpha = .5f), fontSize = 13.sp)
            }
            LiquidSwitch(st.pill) { set(st.copy(pill = it)) }
        }
        AnimatedVisibility(st.pill && !st.wall) {
            Section("Couleur de la pastille") { Swatches(WAccents, st.accent) { set(st.copy(accent = it)) } }
        }
        val exactOk = remember(st) { ctx.getSystemService(android.app.AlarmManager::class.java).canScheduleExactAlarms() }
        if (!exactOk) Pill("Barre d'avancement fluide : autoriser", Color.White.copy(alpha = .12f), Color.White, modifier = Modifier.fillMaxWidth()) {
            runCatching { ctx.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}"))) }
        }
        Pill("Ajouter à l'écran d'accueil", Green, Color.Black, modifier = Modifier.fillMaxWidth()) {
            val mgr = android.appwidget.AppWidgetManager.getInstance(ctx)
            if (mgr.isRequestPinAppWidgetSupported) mgr.requestPinAppWidget(android.content.ComponentName(ctx, MusicWidget::class.java), null, null)
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(title, color = Color.White.copy(alpha = .7f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    content()
}

@Composable
private fun Swatches(colors: List<Int>, selected: Int, pick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        colors.forEach { col ->
            val on = col == selected
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(22.dp)).background(if (on) Green else Color.White.copy(alpha = .25f))
                    .padding(if (on) 3.dp else 1.dp).clip(RoundedCornerShape(22.dp)).background(Color(col))
                    .semantics { contentDescription = "Couleur"; role = Role.Button }
                    .pointerInput(col) { detectTapGestures { pick(col) } }
            )
        }
    }
}

@Composable
private fun WidgetPreview(st0: WidgetStyle, pb: Playback?, cover0: android.graphics.Bitmap?) {
    val ctx = LocalContext.current
    val st = remember(st0) { MusicWidget.previewStyle(ctx, st0) }
    val cover = remember(st, cover0) { MusicWidget.previewCover(cover0, st) }
    val fg = Color(st.fg)
    var nextT by remember { mutableIntStateOf(0) }
    var prevT by remember { mutableIntStateOf(0) }
    val t = pb?.track
    Column(
        Modifier.size(180.dp).clip(RoundedCornerShape(st.radius.dp)).background(Color(st.bgWithAlpha)).padding(13.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(Modifier.size(58.dp).clip(RoundedCornerShape((st.radius * .55f).coerceAtLeast(10f).dp))) {
            Image(cover.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Column {
            Text(t?.name ?: "Midnight City", color = fg, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(t?.artists?.joinToString(", ") ?: "M83", color = fg.copy(alpha = .62f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Tap(40.dp, "Précédent", { prevT++; Spotify.prev() }) { SkipIcon(false, prevT, fg, 24.dp) }
            Tap(46.dp, "Lecture", { Spotify.playPause() }) {
                if (st.pill) Box(Modifier.size(46.dp).clip(RoundedCornerShape((st.radius * .55f).coerceIn(12f, 22f).dp)).background(Color(st.accent)), contentAlignment = Alignment.Center) {
                    PlayPauseIcon(pb?.playing == true, Color(st.onAccent), 22.dp)
                } else PlayPauseIcon(pb?.playing == true, fg, 30.dp)
            }
            Tap(40.dp, "Suivant", { nextT++; Spotify.next() }) { SkipIcon(true, nextT, fg, 24.dp) }
        }
    }
}

// ---- things that grow out of where you touched them

private data class KeyOpen(val index: Int, val b: DeckButton, val from: androidx.compose.ui.geometry.Rect, val kind: String, val wasLit: Boolean?)

/** Keys that open into a panel: volume (a big slider), the mic (its wave), apps (a ring that fills, then ✓). */
private fun morphKind(b: DeckButton): String? = when {
    b.type == "media" && (b.target == "volup" || b.target == "voldown") -> "volume"
    b.type == "toggle" && b.target == "mute" -> "volume"
    b.type == "toggle" && b.target == "mic" -> "mic"
    b.type == "app" || b.type == "launch" -> "launch"
    else -> null
}

/**
 * A card that goes from [from] to [to] as [p] goes 0 → 1, like a drop of water: first it pulls itself
 * round (a little ball where you touched), then it spreads out to its full size. Springs overshoot a bit.
 */
@Composable
private fun MorphCard(
    from: androidx.compose.ui.geometry.Rect, to: androidx.compose.ui.geometry.Rect, p: Float,
    fromR: Dp, toR: Dp, color: Color, content: @Composable BoxScope.() -> Unit,
) {
    val d = LocalDensity.current
    // the drop: round, a bit bigger than the short side of what was touched, a little toward where it's going
    val side = (minOf(from.width, from.height) * 1.15f).coerceIn(with(d) { 56.dp.toPx() }, with(d) { 150.dp.toPx() })
    val c = androidx.compose.ui.geometry.Offset(from.center.x + (to.center.x - from.center.x) * .18f, from.center.y + (to.center.y - from.center.y) * .18f)
    val drop = androidx.compose.ui.geometry.Rect(c.x - side / 2, c.y - side / 2, c.x + side / 2, c.y + side / 2)
    val q = .28f
    val (a, b, t, ra, rb) = if (p < q) {
        val k = FastOutSlowInEasing.transform((p / q).coerceIn(0f, 1f))
        Quint(from, drop, k, with(d) { fromR.toPx() }, side / 2)
    } else Quint(drop, to, (p - q) / (1f - q), side / 2, with(d) { toR.toPx() })
    fun l(x: Float, y: Float) = x + (y - x) * t
    val w = l(a.width, b.width).coerceAtLeast(1f); val h = l(a.height, b.height).coerceAtLeast(1f)
    val r = (ra + (rb - ra) * t.coerceIn(0f, 1f)).coerceAtMost(minOf(w, h) / 2)
    Box(
        Modifier.offset { IntOffset(l(a.left, b.left).roundToInt(), l(a.top, b.top).roundToInt()) }
            .size(with(d) { w.toDp() }, with(d) { h.toDp() })
            .graphicsLayer { shape = RoundedCornerShape(r); clip = true; shadowElevation = 28f * p.coerceIn(0f, 1f) }
            .background(color)
            .border(1.dp, Color.White.copy(alpha = .1f * p.coerceIn(0f, 1f)), RoundedCornerShape(r)),
        content = content,
    )
}

private data class Quint(val a: androidx.compose.ui.geometry.Rect, val b: androidx.compose.ui.geometry.Rect, val t: Float, val ra: Float, val rb: Float)

/** Content that comes into focus as [a] goes 0 → 1 (blurred, then sharp). */
private fun Modifier.focusIn(a: Float, max: Dp = 18.dp): Modifier =
    if (a >= .99f) this else this.blur(max * (1f - a.coerceIn(0f, 1f)), BlurredEdgeTreatment.Unbounded)

@Composable
private fun KeyMorph() {
    val open by PcUi.key.collectAsState()
    val k = open ?: return
    val p = remember(k) { androidx.compose.animation.core.Animatable(0f) }
    val scope = rememberCoroutineScope()
    var closing by remember(k) { mutableStateOf(false) }
    fun close() {
        if (closing) return; closing = true
        scope.launch { p.animateTo(0f, spring(.9f, 380f)); if (PcUi.key.value == k) PcUi.key.value = null }
    }
    LaunchedEffect(k) { p.animateTo(1f, spring(.8f, 240f)) }
    BackHandler { close() }
    val col = Color(k.b.color)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val d = LocalDensity.current
        val W = constraints.maxWidth.toFloat(); val H = constraints.maxHeight.toFloat()
        val m = with(d) { 20.dp.toPx() }
        val tw = minOf(W - 2 * m, with(d) { 400.dp.toPx() })
        val th = minOf(H - 2 * m - with(d) { 30.dp.toPx() }, with(d) { 620.dp.toPx() })
        val to = androidx.compose.ui.geometry.Rect(Offset((W - tw) / 2, (H - th) / 2), androidx.compose.ui.geometry.Size(tw, th))
        val pv = p.value; val pc = pv.coerceIn(0f, 1f)
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = pc }.background(Color(0xB3000000)).pointerInput(k) { detectTapGestures { close() } })
        MorphCard(k.from, to, pv, 22.dp, 40.dp, lerp(col.copy(alpha = .4f), lerp(col, Color(0xFF0C0C0E), .45f), pc)) {
            val inA = ((pv - .55f) / .45f).coerceIn(0f, 1f)
            // the key's icon, while it's still small
            val icA = (1f - pv.coerceIn(0f, 1f) / .4f).coerceIn(0f, 1f)
            if (icA > 0f) Box(Modifier.align(Alignment.Center).graphicsLayer { alpha = icA }.focusIn(icA, 14.dp)) { KeyBadge(k.index, k.b, "tile", 44.dp) }
            if (inA > 0f) Column(
                Modifier.fillMaxSize().graphicsLayer { alpha = inA; translationY = (1f - inA) * 40f; val s = .92f + .08f * inA; scaleX = s; scaleY = s }
                    .focusIn(inA).pointerInput(Unit) { detectTapGestures { } }.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(k.b.label, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    when (k.kind) {
                        "volume" -> VolumePanel(col)
                        "mic" -> MicPanel(col)
                        else -> LaunchPanel(k, col) { close() }
                    }
                }
                Tap(56.dp, "Fermer", { close() }) {
                    Box(Modifier.size(52.dp).clip(RoundedCornerShape(26.dp)).background(Color.White.copy(alpha = .14f)), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.Icon(MIcons.Rounded.Close, null, tint = Color.White, modifier = Modifier.size(24.dp))
                    }
                }
            }
        }
    }
}

/** The PC's volume as one big slider you drag, and mute. */
@Composable
private fun VolumePanel(col: Color) {
    val master by Pc.master.collectAsState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { Pc.refreshAudio() }
    var v by remember { mutableFloatStateOf(-1f) }
    LaunchedEffect(master) { if (v < 0f) master?.let { v = it.volume / 100f } }
    val shown = if (v < 0f) 0f else v
    val fill by animateFloatAsState(shown, spring(.85f, 500f), label = "vf")
    LaunchedEffect(v) { if (v >= 0f) { delay(90); Pc.setVolume("master", (v * 100).roundToInt()) } }
    val muted = master?.muted == true
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxHeight().padding(vertical = 14.dp)) {
        BoxWithConstraints(
            Modifier.weight(1f).width(116.dp).clip(RoundedCornerShape(38.dp)).background(Color.Black.copy(alpha = .3f))
                .pointerInput(Unit) {
                    fun at(y: Float) { v = (1f - y / size.height).coerceIn(0f, 1f) }
                    detectTapGestures { at(it.y) }
                }
                .pointerInput(Unit) {
                    detectVerticalDragGestures { ch, _ -> v = (1f - ch.position.y / size.height).coerceIn(0f, 1f) }
                },
        ) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(fill).background(if (muted) Color.White.copy(alpha = .35f) else Color.White))
            Text(if (v < 0f) "…" else "${(shown * 100).roundToInt()}", color = if (fill > .18f) Color.Black else Color.White, fontSize = 30.sp,
                fontWeight = FontWeight.Black, style = Num, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill(if (muted) "Son coupé" else "Couper le son", if (muted) Color.White else Color.Black.copy(alpha = .3f), if (muted) Color.Black else Color.White) {
                scope.launch { Pc.setMuted("master", !muted) }
            }
            Pill("Par app", Color.Black.copy(alpha = .3f), Color.White) { PcUi.key.value = null; Pc.mixerOpen.value = true }
        }
    }
}

/** The mic: toggled as the key opens; a live wave while it's on, flat when it's off. */
@Composable
private fun MicPanel(col: Color) {
    val states by Pc.states.collectAsState()
    LaunchedEffect(Unit) { Pc.toggle("mic") }
    val live = states["mic"] == false
    val scope = rememberCoroutineScope()
    val t by rememberInfiniteTransition(label = "mw").animateFloat(0f, (2 * Math.PI).toFloat(), infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "mwt")
    val amp by animateFloatAsState(if (live) 1f else .06f, tween(380), label = "ma")
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(30.dp)) {
        Canvas(Modifier.size(220.dp, 120.dp)) {
            val n = 9; val gap = size.width / n
            for (i in 0 until n) {
                val h = size.height * (.18f + .82f * amp * (.5f + .5f * kotlin.math.sin(t + i * .9f)) * (1f - kotlin.math.abs(i - n / 2) / (n * .75f)))
                val x = gap * (i + .5f)
                drawLine(Color.White, Offset(x, size.height / 2 - h / 2), Offset(x, size.height / 2 + h / 2), gap * .42f, StrokeCap.Round)
            }
        }
        Pill(if (live) "Micro activé" else "Micro coupé", if (live) Color.Black.copy(alpha = .3f) else Color(0xFFFF453A), Color.White) {
            scope.launch { Pc.toggle("mic") }
        }
    }
}

/** App keys: a ring fills while the PC opens (or closes) it, then a ✓ is drawn, then it goes back. */
@Composable
private fun LaunchPanel(k: KeyOpen, col: Color, done: () -> Unit) {
    val ring = remember { androidx.compose.animation.core.Animatable(0f) }
    val tick = remember { androidx.compose.animation.core.Animatable(0f) }
    var ok by remember { mutableStateOf<Boolean?>(null) }
    val closingApp = k.b.isAppKey && k.wasLit == true
    LaunchedEffect(Unit) {
        launch { ring.animateTo(.82f, tween(1100, easing = FastOutSlowInEasing)) }
        if (k.b.isAppKey) Pc.flipApp(k.index)
        val r = runCatching { Pc.press(k.index) }.getOrDefault(false)
        ok = r
        ring.animateTo(1f, tween(260))
        tick.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
        delay(750); done()
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(22.dp)) {
        Canvas(Modifier.size(150.dp)) {
            val w = 10.dp.toPx(); val r = size.minDimension / 2 - w
            drawCircle(Color.Black.copy(alpha = .3f), r, center, style = Stroke(w))
            drawArc(if (ok == false) Color(0xFFFF453A) else Color.White, -90f, 360f * ring.value, false,
                Offset(center.x - r, center.y - r), Size(2 * r, 2 * r), style = Stroke(w, cap = StrokeCap.Round))
            val tk = tick.value
            if (tk > 0f) {
                val path = Path()
                if (ok == false) {
                    val a = r * .38f
                    path.moveTo(center.x - a, center.y - a); path.lineTo(center.x + a, center.y + a)
                    path.moveTo(center.x + a, center.y - a); path.lineTo(center.x - a, center.y + a)
                } else {
                    path.moveTo(center.x - r * .42f, center.y + r * .02f); path.lineTo(center.x - r * .1f, center.y + r * .34f); path.lineTo(center.x + r * .46f, center.y - r * .3f)
                }
                val pm = android.graphics.PathMeasure(path.asAndroidPath(), false)
                var total = 0f; do { total += pm.length } while (pm.nextContour())
                drawPath(path, Color.White, style = Stroke(w * 1.1f, cap = StrokeCap.Round, join = StrokeJoin.Round,
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(total * tk, total), 0f)))
            }
        }
        Text(when (ok) { null -> if (closingApp) "Fermeture…" else "Ouverture sur le PC…"; false -> "Le PC n'a pas répondu"; else -> if (closingApp) "Fermé" else "Ouvert sur le PC" },
            color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Claude full screen: grows out of its card on the PC page, and back into it. */
@Composable
private fun ClaudeMorph(full: Boolean) {
    val p = remember { androidx.compose.animation.core.Animatable(0f) }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(full) {
        if (full) { shown = true; p.animateTo(1f, spring(.82f, 220f)) }
        else if (shown) { p.animateTo(0f, spring(.92f, 380f)); shown = false }
    }
    if (!shown) return
    BackHandler { PcUi.claudeFull.value = false }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val W = constraints.maxWidth.toFloat(); val H = constraints.maxHeight.toFloat()
        val to = androidx.compose.ui.geometry.Rect(0f, 0f, W, H)
        val from = PcUi.claudeFrom.takeIf { it.width > 0f } ?: androidx.compose.ui.geometry.Rect(W * .1f, H * .4f, W * .9f, H * .9f)
        val pv = p.value
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = pv.coerceIn(0f, 1f) }.background(Color(0x99000000)))
        MorphCard(from, to, pv, 24.dp, 0.dp, lerp(Color(0xFF1E1E21), Color(0xFF0C0C0E), pv.coerceIn(0f, 1f))) {
            val inA = ((pv - .45f) / .55f).coerceIn(0f, 1f)
            if (inA > 0f) Column(Modifier.fillMaxSize().graphicsLayer { alpha = inA }.focusIn(inA).windowInsetsPadding(WindowInsets.safeDrawing).imePadding().padding(12.dp)) {
                ClaudeFeed(Modifier.weight(1f), full = true)
            }
        }
    }
}

// ---- small liquid touches used everywhere

/** Pressed: the thing squashes a little like a drop; let go: it wobbles back into shape. */
@Composable
private fun Modifier.jelly(down: Boolean, amount: Float = 1f): Modifier {
    val press = spring<Float>(.75f, 1100f)
    val release = spring<Float>(.32f, 420f)
    val sx by animateFloatAsState(if (down) 1f + .035f * amount else 1f, if (down) press else release, label = "jx")
    val sy by animateFloatAsState(if (down) 1f - .075f * amount else 1f, if (down) press else release, label = "jy")
    return this.graphicsLayer { scaleX = sx; scaleY = sy }
}

/** Comes in once, a beat after the ones before it: from blurred, low and small, to sharp and in place. */
@Composable
private fun Modifier.enterBlur(index: Int): Modifier {
    val a = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { delay(38L * index.coerceIn(0, 14)); a.animateTo(1f, spring(.72f, 200f)) }
    val v = a.value
    return this.graphicsLayer {
        alpha = v.coerceIn(0f, 1f); translationY = (1f - v) * 22.dp.toPx(); val sc = .92f + .08f * v; scaleX = sc; scaleY = sc
    }.focusIn(v, 12.dp)
}

/** A value that changes by blurring out the old one while the new one comes into focus. */
@Composable
private fun <T> BlurSwap(value: T, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    var shown by remember { mutableStateOf(value) }
    var old by remember { mutableStateOf<Pair<T, Int>?>(null) }
    val k = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(value) {
        if (value != shown) {
            old = shown to 0; shown = value
            k.snapTo(0f); k.animateTo(1f, tween(460, easing = FastOutSlowInEasing)); old = null
        }
    }
    val v = k.value
    Box(modifier) {
        old?.let { (o, _) ->
            Box(Modifier.graphicsLayer { alpha = 1f - v; translationY = -v * 6.dp.toPx() }.focusIn(1f - v, 10.dp)) { content(o) }
        }
        Box(Modifier.graphicsLayer { alpha = v; translationY = (1f - v) * 6.dp.toPx() }.focusIn(v, 10.dp)) { content(shown) }
    }
}

/** A switch whose knob stretches like a drop while it slides, and settles with a little bounce. */
@Composable
private fun LiquidSwitch(on: Boolean, set: (Boolean) -> Unit) {
    val x by animateFloatAsState(if (on) 1f else 0f, spring(.55f, 380f), label = "lx")
    val col by animateColorAsState(if (on) Green else Color.White.copy(alpha = .18f), tween(240), label = "lc")
    var down by remember { mutableStateOf(false) }
    val cur by rememberUpdatedState(on); val setNow by rememberUpdatedState(set)
    Box(
        Modifier.size(54.dp, 32.dp).clip(RoundedCornerShape(16.dp)).background(col)
            .semantics { role = Role.Switch; stateDescription = if (on) "activé" else "désactivé" }
            .pointerInput(Unit) { detectTapGestures(onPress = { down = true; tryAwaitRelease(); down = false }, onTap = { setNow(!cur) }) },
    ) {
        val stretch = kotlin.math.sin(Math.PI * x.coerceIn(0f, 1f)).toFloat() * 10f + if (down) 6f else 0f
        val w = 26f + stretch
        val left = 3f + (54f - 6f - w) * x.coerceIn(0f, 1f)
        Box(Modifier.offset(left.dp, 3.dp).size(w.dp, 26.dp).graphicsLayer { shadowElevation = 6f; shape = RoundedCornerShape(13.dp); clip = true }.background(Color.White))
    }
}

/**
 * Scroll edges like frosted glass: what goes under the top and bottom edges gets more and more blurred
 * and fades away, instead of being cut by a hard line. Drawn once, nothing is laid out twice.
 * [topOn] / [bottomOn] (0..1): how much of it shows; nothing at all at the very top, where nothing is hidden.
 */
@Composable
private fun Modifier.edgeBlur(top: Dp = 24.dp, bottom: Dp = 24.dp, radius: Dp = 12.dp, topOn: () -> Float = { 1f }, bottomOn: () -> Float = { 1f }): Modifier {
    val content = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val blurred = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val masked = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val sharp = androidx.compose.ui.graphics.rememberGraphicsLayer()
    return this.drawWithContent {
        val h = size.height
        if (h <= 0f || !drawContext.canvas.nativeCanvas.isHardwareAccelerated) { drawContent(); return@drawWithContent }
        val t = (top.toPx() / h).coerceIn(0f, .45f); val b = (bottom.toPx() / h).coerceIn(0f, .45f)
        val kt = topOn().coerceIn(0f, 1f); val kb = bottomOn().coerceIn(0f, 1f)
        if (kt == 0f && kb == 0f) { drawContent(); return@drawWithContent }
        content.record { this@drawWithContent.drawContent() }
        // the sharp content, fading out toward each edge
        sharp.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
        sharp.record {
            drawLayer(content)
            drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(
                0f to Color.Black.copy(alpha = 1f - kt), t to Color.Black, 1f - b to Color.Black, 1f to Color.Black.copy(alpha = 1f - kb),
            ), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
        }
        // a blurred copy, only near the edges
        val r = radius.toPx()
        blurred.renderEffect = androidx.compose.ui.graphics.BlurEffect(r, r, androidx.compose.ui.graphics.TileMode.Decal)
        blurred.record { drawLayer(content) }
        masked.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
        masked.record {
            drawLayer(blurred)
            drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(
                0f to Color.Transparent, t * .35f to Color.Black.copy(alpha = .9f * kt), t to Color.Transparent,
                1f - b to Color.Transparent, 1f - b * .35f to Color.Black.copy(alpha = .9f * kb), 1f to Color.Transparent,
            ), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
        }
        drawLayer(sharp)
        drawLayer(masked)
    }
}

/**
 * The background of every page but the player: deep graphite, two soft lights, a fine grid that fades
 * downward and a light vignette. It doesn't move, so it never fights with what's on top.
 */

/** [edgeBlur] on a scrolling column: each edge comes in as soon as something goes under it, and goes away at the end. */
@Composable
private fun Modifier.scrollBlurred(state: androidx.compose.foundation.ScrollState, top: Dp = 10.dp, bottom: Dp = 24.dp): Modifier {
    val reach = with(LocalDensity.current) { 28.dp.toPx() }
    return edgeBlur(top, bottom, topOn = { state.value / reach }, bottomOn = { (state.maxValue - state.value) / reach }).verticalScroll(state)
}

@Composable
private fun StillBackdrop(modifier: Modifier) {
    Spacer(
        modifier.fillMaxSize().drawWithCache {
            val w = size.width; val h = size.height
            val base = androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF0B0E15), Color(0xFF0E1119), Color(0xFF08090D)))
            val glowA = androidx.compose.ui.graphics.Brush.radialGradient(
                listOf(Color(0xFF3B5BDB).copy(alpha = .30f), Color.Transparent), Offset(w * .08f, h * .02f), maxOf(w, h) * .62f)
            val glowB = androidx.compose.ui.graphics.Brush.radialGradient(
                listOf(Color(0xFF8E5CF7).copy(alpha = .20f), Color.Transparent), Offset(w * .98f, h * .96f), maxOf(w, h) * .58f)
            val glowC = androidx.compose.ui.graphics.Brush.radialGradient(
                listOf(Color(0xFF2EC4B6).copy(alpha = .07f), Color.Transparent), Offset(w * .7f, h * .3f), maxOf(w, h) * .35f)
            val step = 26.dp.toPx(); val dot = 1.1.dp.toPx()
            val fade = androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.Black, .55f to Color.Black.copy(alpha = .35f), 1f to Color.Transparent)
            val vignette = androidx.compose.ui.graphics.Brush.radialGradient(
                .55f to Color.Transparent, 1f to Color.Black.copy(alpha = .55f), center = Offset(w / 2, h / 2), radius = maxOf(w, h) * .8f)
            onDrawBehind {
                drawRect(base); drawRect(glowA); drawRect(glowB); drawRect(glowC)
                drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(0f, 0f, w, h), androidx.compose.ui.graphics.Paint())
                var y = step / 2
                while (y < h) {
                    var x = step / 2
                    while (x < w) { drawCircle(Color.White.copy(alpha = .06f), dot, Offset(x, y)); x += step }
                    y += step
                }
                drawRect(fade, blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
                drawContext.canvas.restore()
                drawRect(vignette)
            }
        },
    )
}


// ---- Spotify library: everything you saved, one tap plays it

/** Spotify's own « Your Library » mark: two books standing and one leaning. */
@Composable
private fun LibraryButton() {
    Tap(40.dp, "Bibliothèque", { AppUi.library.value = true }) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = .1f)), contentAlignment = Alignment.Center) {
            // two books standing and one leaning on them, filled, on a shelf line: Spotify's library, drawn cleanly
            Canvas(Modifier.size(20.dp)) {
                val w = size.width
                val r = androidx.compose.ui.geometry.CornerRadius(w * .05f)
                drawRoundRect(Color.White, Offset(w * .08f, w * .12f), androidx.compose.ui.geometry.Size(w * .17f, w * .74f), r)
                drawRoundRect(Color.White, Offset(w * .33f, w * .2f), androidx.compose.ui.geometry.Size(w * .17f, w * .66f), r)
                rotate(-24f, Offset(w * .74f, w * .86f)) {
                    drawRoundRect(Color.White, Offset(w * .655f, w * .12f), androidx.compose.ui.geometry.Size(w * .17f, w * .74f), r)
                }
                drawRoundRect(Color.White, Offset(w * .02f, w * .9f), androidx.compose.ui.geometry.Size(w * .96f, w * .08f), r)
            }
        }
    }
}

@Composable
internal fun LibrarySheet(close: () -> Unit) {
    val ctx = LocalContext.current
    val lists by Spotify.playlists.collectAsState()
    val albums by Spotify.albums.collectAsState()
    val likedN by Spotify.likedCount.collectAsState()
    val reconnect by Spotify.needsReconnect.collectAsState()
    var loading by remember { mutableStateOf(true) }
    var filter by remember { mutableIntStateOf(0) }  // 0 all · 1 playlists · 2 albums
    LaunchedEffect(Unit) { runCatching { Spotify.refreshLibrary() }; loading = false }
    BackHandler { close() }
    fun play(uri: String?) {
        if (uri == null) Spotify.playLiked() else Spotify.playContext(uri)
        close()
    }
    // opaque: the player must not show through
    Box(Modifier.fillMaxSize().background(Color(0xFF0B0D12)).pointerInput(Unit) { detectTapGestures { } }) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp)) {
            val wide = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
            val tabs: @Composable () -> Unit = {
                TabPill("Tout", filter == 0) { filter = 0 }
                TabPill("Playlists", filter == 1) { filter = 1 }
                TabPill("Albums", filter == 2) { filter = 2 }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp, bottom = 12.dp)) {
                Text("Bibliothèque", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (wide) tabs()  // little height: everything on one line
                Tap(44.dp, "Fermer", close) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = .1f)), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.Icon(MIcons.Rounded.Close, null, tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                }
            }
            if (!wide) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 12.dp)) { tabs() }
            if (reconnect) Row(
                Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(16.dp)).background(Color(0x332EC4B6))
                    .clickable { Spotify.signIn(ctx) }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Reconnecte Spotify une fois pour voir toutes tes playlists (même privées)", color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text("Reconnecter", color = Green, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            // one column on a phone held upright, two or three across the whole width in landscape
            val full: androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope.() -> androidx.compose.foundation.lazy.grid.GridItemSpan =
                { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }
            val grid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
            val reach = with(LocalDensity.current) { 28.dp.toPx() }
            androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                androidx.compose.foundation.lazy.grid.GridCells.Adaptive(230.dp), Modifier.fillMaxSize().edgeBlur(top = 8.dp, bottom = 20.dp,
                    topOn = { if (grid.firstVisibleItemIndex > 0) 1f else grid.firstVisibleItemScrollOffset / reach },
                    bottomOn = { if (grid.canScrollForward) 1f else 0f }),
                state = grid,
                verticalArrangement = Arrangement.spacedBy(6.dp), horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                item("recap", span = full) { RecapCard() }
                if (filter != 2) item("liked") {
                    LibRow("Titres likés", "Playlist · $likedN titres", null, liked = true, i = 0) { play(null) }
                }
                if (filter != 2) items(lists.size, key = { "p" + lists[it].uri }) { i ->
                    val p = lists[i]
                    LibRow(p.name, "Playlist · ${p.owner}" + (if (p.count > 0) " · ${p.count} titres" else ""), p.image, i = i + 1) { play(p.uri) }
                }
                if (filter != 1) items(albums.size, key = { "a" + albums[it].uri }) { i ->
                    val a = albums[i]
                    LibRow(a.name, "Album · ${a.artist}", a.image, i = i + 1) { play(a.uri) }
                }
                if (loading && lists.isEmpty()) item(span = full) { Text("Chargement…", color = Color.White.copy(alpha = .5f), fontSize = 14.sp, modifier = Modifier.padding(16.dp)) }
                item(span = full) { Spacer(Modifier.height(30.dp)) }
            }
        }
    }
}

@Composable
private fun LibRow(title: String, sub: String, image: String?, liked: Boolean = false, i: Int, onClick: () -> Unit) {
    val img by produceState(Covers.cached(image), image) { value = Covers.load(image) }
    var down by remember { mutableStateOf(false) }
    val click by rememberUpdatedState(onClick)
    Row(
        Modifier.fillMaxWidth().enterBlur(i).jelly(down, .5f).clip(RoundedCornerShape(14.dp))
            .pointerInput(Unit) { detectTapGestures(onPress = { down = true; tryAwaitRelease(); down = false }, onTap = { click() }) }
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)).background(
            if (liked) Brush.linearGradient(listOf(Color(0xFF4B2BD6), Color(0xFF8FB6E8))) else SolidColor(Color.White.copy(alpha = .08f))),
            contentAlignment = Alignment.Center) {
            if (liked) androidx.compose.material3.Icon(MIcons.Rounded.Favorite, null, tint = Color.White, modifier = Modifier.size(24.dp))
            else img?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                ?: androidx.compose.material3.Icon(MIcons.Rounded.MusicNote, null, tint = Color.White.copy(alpha = .4f), modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = Color.White.copy(alpha = .55f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ---- updates: said on screen, never failing quietly

@Composable
private fun UpdateBanner(modifier: Modifier) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val ready by Updater.ready.collectAsState()
    val auto by Updater.auto.collectAsState()
    val st by Updater.state.collectAsState()
    var resumed by remember { mutableIntStateOf(0) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { resumed++; onPauseOrDispose { } }
    var hidden by remember { mutableStateOf(false) }
    val allowed = remember(resumed) { Updater.canInstall(ctx) }
    val snoozed = remember(resumed, hidden) { Updater.snoozed(ctx) }
    val signedIn by Spotify.signedIn.collectAsState()
    val show = auto && signedIn && !hidden && (if (allowed) ready else !snoozed)
    AnimatedVisibility(show, modifier, enter = fadeIn(tween(260)) + androidx.compose.animation.slideInVertically(spring(.7f, 260f)) { it }, exit = fadeOut(tween(200)) + androidx.compose.animation.slideOutVertically { it / 2 }) {
        Row(
            Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(start = 16.dp, end = 16.dp, bottom = 26.dp).widthIn(max = 520.dp)
                .clip(RoundedCornerShape(26.dp)).background(Color(0xF7202127)).padding(start = 18.dp, top = 12.dp, bottom = 12.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(if (!allowed) "Mises à jour automatiques" else "Mise à jour prête", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(if (!allowed) "Autorise Island Music une seule fois" else if (st == "Installation…") st else "Sinon elle s'installe quand tu quittes l'app",
                    color = Color.White.copy(alpha = .6f), fontSize = 12.sp)
            }
            Pill(if (!allowed) "Autoriser" else "Installer", Green, Color.Black) {
                if (!allowed) Updater.askPermission(ctx) else scope.launch { Updater.check(ctx, now = true) }
            }
            Tap(36.dp, "Plus tard", { if (!allowed) Updater.snooze(ctx); hidden = true }) {
                androidx.compose.material3.Icon(MIcons.Rounded.Close, null, tint = Color.White.copy(alpha = .5f), modifier = Modifier.size(20.dp))
            }
        }
    }
}

// ---- the week in music

/** The recap wears the app's plain cards; its only colour is the week's most played cover's, kept soft. */
private val RecapCardColor = Color(0xFF1D2027)
@Composable
private fun recapAccent(r: Recap?): Color {
    val b = r?.tracks?.firstOrNull()?.let { recapCover(it) }
    val c = remember(b) {
        if (b == null) Color.White else {
            val hsv = FloatArray(3); android.graphics.Color.colorToHSV(Covers.accent(b), hsv)
            if (hsv[1] < .2f) Color.White else Color(android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], hsv[1].coerceIn(.3f, .55f), .95f)))
        }
    }
    return animateColorAsState(c, tween(500), label = "ra").value
}

private fun hm(ms: Long): String { val m = ms / 60_000; return if (m < 60) "$m min" else "${m / 60} h ${(m % 60).toString().padStart(2, '0')}" }
private fun times(n: Int) = "$n écoute" + if (n > 1) "s" else ""

/** The way in: a banner with the week's bars, on top of the library. The page grows out of it. */
@Composable
private fun RecapCard() {
    val ctx = LocalContext.current
    val v by History.version.collectAsState()
    val r by produceState<Recap?>(null, v) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { recapOf(History.all(ctx), 0) } }
    var at by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    var down by remember { mutableStateOf(false) }
    val open by AppUi.recap.collectAsState()
    Row(
        Modifier.fillMaxWidth().padding(bottom = 8.dp).enterBlur(0).jelly(down, .5f).onGloballyPositioned { at = it.boundsInRoot() }
            .graphicsLayer { alpha = if (open != null) 0f else 1f }
            .clip(RoundedCornerShape(24.dp)).background(RecapCardColor)
            .semantics { contentDescription = "Récap de la semaine"; role = Role.Button }
            .pointerInput(Unit) { detectTapGestures(onPress = { down = true; tryAwaitRelease(); down = false }, onTap = { AppUi.recap.value = at }) }
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        r?.tracks?.firstOrNull()?.let { RecapPic(recapCover(it), RoundedCornerShape(10.dp), 48.dp); Spacer(Modifier.width(14.dp)) }
        Column(Modifier.weight(1f)) {
            Text("Ta semaine", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(r?.takeIf { it.total > 0 }?.let { hm(it.total) + " d'écoute" + (it.artists.firstOrNull()?.let { a -> " · ${a.name}" } ?: "") } ?: "Tes titres, tes artistes, ton temps d'écoute",
                color = Color.White.copy(alpha = .55f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(12.dp))
        val days = r?.days ?: List(7) { 0L }
        val col = recapAccent(r)
        val max = (days.maxOrNull() ?: 0L).coerceAtLeast(1)
        Row(Modifier.height(34.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
            days.forEach { d ->
                val h by animateFloatAsState(.14f + .86f * d / max, spring(.6f, 160f), label = "rb")
                Box(Modifier.width(6.dp).fillMaxHeight(h.coerceIn(.1f, 1f)).clip(RoundedCornerShape(3.dp)).background(if (d == max) col else Color.White.copy(alpha = .28f)))
            }
        }
    }
}

@Composable
internal fun RecapPage(from: androidx.compose.ui.geometry.Rect, close: () -> Unit) {
    val scope = rememberCoroutineScope()
    val p = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { p.animateTo(1f, spring(.82f, 230f)) }
    fun back() { scope.launch { p.animateTo(0f, spring(.92f, 380f)); close() } }
    BackHandler { back() }
    BoxWithConstraints(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) {
        val to = androidx.compose.ui.geometry.Rect(0f, 0f, constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val pv = p.value
        MorphCard(from, to, pv, 24.dp, 0.dp, lerp(RecapCardColor, Color(0xFF0B0D12), pv.coerceIn(0f, 1f))) {
            val inA = ((pv - .45f) / .55f).coerceIn(0f, 1f)
            if (inA > 0f) Box(Modifier.fillMaxSize().graphicsLayer { alpha = inA; translationY = (1f - inA) * 40f }.focusIn(inA)) { RecapContent { back() } }
        }
    }
}

@Composable
private fun RecapContent(back: () -> Unit) {
    val ctx = LocalContext.current
    val v by History.version.collectAsState()
    var week by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { runCatching { History.importRecent(ctx.applicationContext) } }
    val r by produceState<Recap?>(null, v, week) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { recapOf(History.all(ctx), week) } }
    val needs by Spotify.needsHistory.collectAsState()
    val wide = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 18.dp)) {
        val tabs: @Composable () -> Unit = {
            TabPill("7 derniers jours", week == 0) { week = 0 }
            TabPill("Semaine d'avant", week == 1) { week = 1 }
        }
        Row(Modifier.padding(top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tap(44.dp, "Retour", back) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = .1f)), contentAlignment = Alignment.Center) {
                    androidx.compose.material3.Icon(MIcons.AutoMirrored.Rounded.ArrowBack, null, tint = Color.White, modifier = Modifier.size(22.dp))
                }
            }
            Text("Ta semaine", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (wide) tabs()
        }
        if (!wide) Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { tabs() }
        val rec = r
        val reconnect: @Composable () -> Unit = {
            if (needs) Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = .07f)).clickable { Spotify.signIn(ctx) }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Reconnecte Spotify une fois pour compter aussi ce que tu écoutes sur le PC", color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(10.dp))
                Text("Reconnecter", color = Green, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
        val since: @Composable () -> Unit = {
            if (rec != null && rec.since > 0) Hint("Historique noté sur ce téléphone depuis le ${fmt("d MMMM", rec.since)}.")
        }
        if (rec == null) return@Column
        if (rec.total == 0L) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.fillMaxWidth().enterBlur(0).clip(RoundedCornerShape(28.dp)).background(Color.White.copy(alpha = .06f)).padding(26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    androidx.compose.material3.Icon(MIcons.Rounded.GraphicEq, null, tint = Color.White.copy(alpha = .7f), modifier = Modifier.size(44.dp))
                    Spacer(Modifier.height(12.dp))
                    Text(if (week == 0) "Ça commence maintenant" else "Rien de noté cette semaine-là", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text("Écoute de la musique : l'app note tes titres et ton temps d'écoute au fur et à mesure.", color = Color.White.copy(alpha = .6f), fontSize = 14.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
                reconnect()
            }
            return@Column
        }
        if (wide) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight().scrollBlurred(rememberScrollState(), 8.dp, 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                RecapTotal(rec, week); RecapStats(rec); reconnect(); since(); Spacer(Modifier.height(20.dp))
            }
            Column(Modifier.weight(1f).fillMaxHeight().scrollBlurred(rememberScrollState(), 8.dp, 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                RecapTracks(rec, week); RecapArtists(rec, week); Spacer(Modifier.height(20.dp))
            }
        } else Column(Modifier.fillMaxSize().scrollBlurred(rememberScrollState(), 8.dp, 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            RecapTotal(rec, week); RecapTracks(rec, week); RecapArtists(rec, week); RecapStats(rec); reconnect(); since(); Spacer(Modifier.height(30.dp))
        }
    }
}

/** The listening time counting up, and one bar per day growing like the deck's keys. */
@Composable
private fun RecapTotal(r: Recap, week: Int) {
    val total by animateFloatAsState(r.total / 60_000f, tween(1100, easing = FastOutSlowInEasing), label = "rt")
    var on by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { on = true }
    var pick by remember(week) { mutableIntStateOf(-1) }
    val col = recapAccent(r)
    Column(Modifier.fillMaxWidth().enterBlur(1).clip(RoundedCornerShape(28.dp)).background(Color.White.copy(alpha = .06f)).padding(20.dp)) {
        BlurSwap(if (pick < 0) "Temps d'écoute" else "Ce jour-là") { Text(it, color = Color.White.copy(alpha = .55f), fontSize = 14.sp) }
        Text(if (pick < 0) hm((if (on) total else 0f).toLong() * 60_000) else hm(r.days[pick]), color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Bold, style = Num)
        val diff = r.total - r.before
        if (r.before > 0) Text((if (diff >= 0) "+" else "−") + hm(kotlin.math.abs(diff)) + " par rapport à la semaine d'avant", color = Color.White.copy(alpha = .55f), fontSize = 13.sp)
        Spacer(Modifier.height(16.dp))
        val max = (r.days.maxOrNull() ?: 0L).coerceAtLeast(1)
        Row(Modifier.fillMaxWidth().height(110.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            r.days.forEachIndexed { i, d ->
                val h by animateFloatAsState(if (on) .05f + .95f * d / max else .05f, spring(.55f, 130f - i * 8f), label = "day$i")
                // one bar stands out: the day touched, else the week's best
                val bar by animateColorAsState(if (if (pick < 0) d == max else pick == i) col else Color.White.copy(alpha = .16f), tween(240), label = "da$i")
                Column(Modifier.weight(1f).fillMaxHeight().semantics { contentDescription = "${r.dayNames[i]} : ${hm(d)}" }
                    .pointerInput(i) { detectTapGestures { pick = if (pick == i) -1 else i } }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.fillMaxWidth().fillMaxHeight(h.coerceIn(.03f, 1f)).clip(RoundedCornerShape(10.dp)).background(bar))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(r.dayNames[i], color = Color.White.copy(alpha = if (pick == i) 1f else .55f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun recapCover(t: TopItem): android.graphics.Bitmap? {
    val b by produceState(Covers.cached(t.image), t.image, t.uri) { value = Covers.load(t.image ?: runCatching { Spotify.coverOf(t.uri) }.getOrNull()) }
    return b
}

@Composable
private fun RecapTracks(r: Recap, week: Int) {
    if (r.tracks.isEmpty()) return
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth().enterBlur(3).clip(RoundedCornerShape(28.dp)).background(Color.White.copy(alpha = .06f)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Titres les plus écoutés", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        val max = r.tracks.maxOf { it.ms }.coerceAtLeast(1)
        val col = recapAccent(r)
        r.tracks.forEachIndexed { i, t ->
            androidx.compose.runtime.key(week, t.name, t.sub) {
                var down by remember { mutableStateOf(false) }
                var on by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { delay(180L + 70L * i); on = true }
                val w by animateFloatAsState(if (on) t.ms.toFloat() / max else 0f, spring(.7f, 120f), label = "tw")
                Row(Modifier.fillMaxWidth().enterBlur(4 + i).jelly(down, .5f).pointerInput(t.uri) {
                    detectTapGestures(onPress = { down = true; tryAwaitRelease(); down = false }, onTap = {
                        if (t.uri.isNotBlank()) { Spotify.playTracks(listOf(t.uri)); toast(ctx, "Lecture : ${t.name}") }
                    })
                }, verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", color = Color.White.copy(alpha = if (i == 0) 1f else .5f), fontSize = 18.sp, fontWeight = FontWeight.Bold, style = Num, modifier = Modifier.width(24.dp))
                    RecapPic(recapCover(t), RoundedCornerShape(10.dp), 50.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${times(t.plays)} · ${t.sub}", color = Color.White.copy(alpha = .55f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(5.dp))
                        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = .08f))) {
                            Box(Modifier.fillMaxWidth(w.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(if (i == 0) col else Color.White.copy(alpha = .45f)))
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(hm(t.ms), color = Color.White.copy(alpha = .7f), fontSize = 12.sp, style = Num)
                }
            }
        }
    }
}

@Composable
private fun RecapPic(b: android.graphics.Bitmap?, shape: androidx.compose.ui.graphics.Shape, size: Dp) {
    Box(Modifier.size(size).clip(shape).background(Color.White.copy(alpha = .08f)), contentAlignment = Alignment.Center) {
        if (b != null) Image(b.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else androidx.compose.material3.Icon(MIcons.Rounded.MusicNote, null, tint = Color.White.copy(alpha = .4f), modifier = Modifier.size(size * .42f))
    }
}

@Composable
private fun RecapArtists(r: Recap, week: Int) {
    if (r.artists.isEmpty()) return
    Column(Modifier.fillMaxWidth().enterBlur(6).clip(RoundedCornerShape(28.dp)).background(Color.White.copy(alpha = .06f)).padding(vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Artistes les plus écoutés", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 18.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            r.artists.forEachIndexed { i, a ->
                androidx.compose.runtime.key(week, a.name) {
                    Column(Modifier.width(92.dp).enterBlur(7 + i), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(contentAlignment = Alignment.BottomEnd) {
                            RecapPic(recapCover(a), RoundedCornerShape(50), 84.dp)
                            Box(Modifier.size(26.dp).clip(RoundedCornerShape(13.dp)).background(if (i == 0) Color.White else Color(0xFF2A2B31)), contentAlignment = Alignment.Center) {
                                Text("${i + 1}", color = if (i == 0) Color.Black else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(a.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(hm(a.ms), color = Color.White.copy(alpha = .55f), fontSize = 12.sp, style = Num)
                    }
                }
            }
        }
    }
}

@Composable
private fun RecapStats(r: Recap) {
    Row(Modifier.fillMaxWidth().enterBlur(9), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf("${r.plays}" to "écoutes", "${r.distinct}" to "titres différents", (if (r.peakHour < 0) "—" else "${r.peakHour} h") to "ton heure préférée").forEach { (n, l) ->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = .06f)).padding(vertical = 16.dp, horizontal = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                BlurSwap(n) { Text(it, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, style = Num) }
                Text(l, color = Color.White.copy(alpha = .55f), fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2)
            }
        }
    }
}
