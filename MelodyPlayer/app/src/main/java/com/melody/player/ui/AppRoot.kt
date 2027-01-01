package com.melody.player.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import com.melody.player.ui.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.melody.player.BuildConfig
import com.melody.player.data.AppIconManager
import com.melody.player.data.AppSettings
import com.melody.player.data.PlayerActionButtons
import com.melody.player.data.model.Track
import com.melody.player.ui.screens.PlaybackActionButtonsScreen
import com.melody.player.data.M3uImportResult
import com.melody.player.data.M3uRepository
import com.melody.player.data.Playlist
import com.melody.player.data.PlaylistRepository
import com.melody.player.data.SettingsRepository
import com.melody.player.data.UpdateChecker
import com.melody.player.data.UpdateInfo
import com.melody.player.playback.PlayerManager
import com.melody.player.playback.shuffleStartIndex
import com.melody.player.ui.components.MiniPlayer
import com.melody.player.ui.components.ChangelogBottomSheet
import com.melody.player.ui.components.UpdateAvailableBottomSheet
import com.melody.player.ui.components.PlayQueueSheet
import com.melody.player.ui.components.PlayerSheetOverlay
import com.melody.player.ui.components.rememberPlayerSheetState
import com.melody.player.ui.components.shouldShowChangelogOnLaunch
import com.melody.player.ui.screens.AboutScreen
import com.melody.player.ui.screens.AlbumDetailScreen
import com.melody.player.ui.screens.AlbumsScreen
import com.melody.player.ui.screens.AppearanceSettingsScreen
import com.melody.player.ui.screens.ArtistDetailScreen
import com.melody.player.ui.screens.ArtistsScreen
import com.melody.player.ui.screens.BackupSettingsScreen
import com.melody.player.ui.screens.LicenseScreen
import com.melody.player.ui.screens.LibrarySettingsScreen
import com.melody.player.ui.screens.LyricsSettingsScreen
import com.melody.player.ui.screens.NowPlayingScreen
import com.melody.player.ui.screens.PlaybackAppearanceSettingsScreen
import com.melody.player.ui.screens.PlaybackSettingsScreen
import com.melody.player.ui.screens.PlaylistDetailScreen
import com.melody.player.ui.screens.PlaylistsScreen
import com.melody.player.ui.screens.SettingsScreen
import com.melody.player.ui.screens.SongsScreen
import com.melody.player.ui.screens.StatsScreen
import com.melody.player.util.AudioPermission
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import com.melody.player.ui.components.MiniPlayerHeight
import com.melody.player.ui.theme.preloadArtworkAccent
import com.melody.player.ui.theme.rememberRetroColors
import com.melody.player.playback.PlayerUiState
import com.melody.player.ui.i18n.AppLanguage
import com.melody.player.ui.components.PlayerSheetState
import com.melody.player.ui.components.miniAlphaAt
import com.melody.player.ui.components.playerAlphaAt
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material.icons.rounded.Home
import com.melody.player.data.PlayStatsRepository
import com.melody.player.ui.screens.ForYouScreen
import com.melody.player.data.FavoriteRepository
import com.melody.player.ui.screens.TrackListScreen
import com.melody.player.data.ProfileRepository
import com.melody.player.data.UserProfile
import com.melody.player.ui.screens.UserInfoScreen
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut

private object Routes {
    const val HOME = "home"
    const val SONGS = "songs"
    const val LIST_ARG = "type"
    const val LIST = "list/{$LIST_ARG}"

    const val USER_INFO = "user_info"
    const val STATS = "stats"

    fun list(type: String) = "list/$type"

    const val ALBUMS = "albums"
    const val ARTISTS = "artists"
    const val PLAYLISTS = "playlists"
    const val SETTINGS = "settings"
    const val SETTINGS_APPEARANCE = "settings/appearance"
    const val SETTINGS_PLAYBACK = "settings/playback"
    const val SETTINGS_PLAYBACK_SETTINGS = "settings/playback-settings"
    const val SETTINGS_PLAYBACK_ACTIONS = "settings/playback-actions"
    const val SETTINGS_LYRICS = "settings/lyrics"
    const val SETTINGS_LIBRARY = "settings/library"
    const val SETTINGS_BACKUP = "settings/backup"
    const val SETTINGS_ABOUT = "settings/about"
    const val SETTINGS_LICENSE = "settings/license"
    const val ALBUM_ARG = "albumId"
    const val ARTIST_ARG = "artistId"
    const val PLAYLIST_ARG = "playlistId"
    const val ALBUM_DETAIL = "album/{$ALBUM_ARG}"
    const val ARTIST_DETAIL = "artist/{$ARTIST_ARG}"
    const val PLAYLIST_DETAIL = "playlist/{$PLAYLIST_ARG}"

    fun album(id: Long) = "album/$id"
    fun artist(id: Long) = "artist/$id"
    fun playlist(id: Long) = "playlist/$id"
}

private data class TabItem(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    TabItem(Routes.HOME, "For you", Icons.Rounded.Home),
    TabItem(Routes.SONGS, "歌曲", Icons.Rounded.LibraryMusic),
    TabItem(Routes.ALBUMS, "专辑", Icons.Rounded.Album),
    TabItem(Routes.ARTISTS, "艺术家", Icons.Rounded.Person),
    TabItem(Routes.PLAYLISTS, "歌单", Icons.Rounded.QueueMusic),
)

@Composable
fun AppRoot(settings: AppSettings) {
    val context = LocalContext.current
    val libraryViewModel: LibraryViewModel = viewModel()
    val library by libraryViewModel.state.collectAsStateWithLifecycle()
    val playerState by PlayerManager.state.collectAsStateWithLifecycle()
    val favoriteIds by remember {
        FavoriteRepository.ids(context)
    }.collectAsStateWithLifecycle(initialValue = emptySet<Long>())
    val playStats by remember {
        PlayStatsRepository.stats(context)
    }.collectAsStateWithLifecycle(initialValue = emptyMap())
    val playEvents by remember {
        PlayStatsRepository.events(context)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val userProfile by remember {
        ProfileRepository.profile(context)
    }.collectAsStateWithLifecycle(initialValue = UserProfile())
    val playlists by remember {
        PlaylistRepository.playlists(context)
    }.collectAsStateWithLifecycle(initialValue = emptyList<Playlist>())
    val tracksById = remember(library.tracks) { library.tracks.associateBy { it.id } }
    val scope = rememberCoroutineScope()

    var hasPermission by remember { mutableStateOf(AudioPermission.isGranted(context)) }
    var settingsLoaded by remember { mutableStateOf(false) }
    var startDestination by remember { mutableStateOf<String?>(null) }

    // 一次性设置迁移（每阶段只跑一次）：歌词字号/间距的新默认值、首页专辑样式恢复默认
    LaunchedEffect(Unit) { SettingsRepository.migrateSettingsIfNeeded(context) }

    // 启动时自动检查更新：读持久化设置（避免首帧默认值误触发），每天最多一次，失败静默
    LaunchedEffect(Unit) {
        val current = SettingsRepository.settings(context.applicationContext).first()
        val savedTab = SettingsRepository.lastTabRoute(context.applicationContext)
        startDestination = savedTab?.takeIf { route -> tabs.any { it.route == route } } ?: Routes.HOME
        settingsLoaded = true
        val now = System.currentTimeMillis()
        if (!current.autoCheckUpdates || !UpdateChecker.shouldAutoCheck(current.lastUpdateCheckAt, now)) {
            return@LaunchedEffect
        }
        val info = UpdateChecker.fetchLatestRelease().getOrNull()
        if (info != null) {
            SettingsRepository.recordUpdateCheck(
                context = context.applicationContext,
                checkedAtMs = now,
                latestVersion = info.latestVersion,
                releaseUrl = info.releaseUrl,
            )
        } else {
            SettingsRepository.recordUpdateCheck(context.applicationContext, now)
        }
    }

    // 语言设置变化时更新运行时语言包；Text 包装会订阅 AppLanguage.currentTag 自动重组
    LaunchedEffect(settings.language) { AppLanguage.setLanguage(settings.language) }

    // 播放速度 / 音调变化时下发给播放器（切歌保持）
    LaunchedEffect(settings.playbackSpeed, settings.playbackPitchSemitones) {
        PlayerManager.setPlaybackParameters(settings.playbackSpeed, settings.playbackPitchSemitones)
    }

    // 「记住上次播放」开关：等持久化设置加载完成后再下发，避免首帧默认值误清已保存的会话
    LaunchedEffect(settingsLoaded, settings.resumePlayback) {
        if (settingsLoaded) PlayerManager.setResumePlaybackEnabled(settings.resumePlayback)
    }

    // 上次播放续播：等设置、权限、媒体库与播放器都就绪后尝试恢复一次（停在原进度，不自动播放）
    LaunchedEffect(
        settingsLoaded,
        hasPermission,
        settings.resumePlayback,
        library.loading,
        library.tracks,
        playerState.connected,
    ) {
        if (!settingsLoaded || !hasPermission || !settings.resumePlayback) return@LaunchedEffect
        if (library.loading || library.tracks.isEmpty() || !playerState.connected) return@LaunchedEffect
        PlayerManager.restoreLastSession(library.tracks)
    }

    // 等持久化设置加载完成后再切换桌面图标，避免首帧默认值把已选图标覆盖回默认
    LaunchedEffect(settingsLoaded, settings.appIcon) {
        if (settingsLoaded) AppIconManager.apply(context, settings.appIcon)
    }

    val hasNewVersion = UpdateChecker.isNewerVersion(
        BuildConfig.VERSION_NAME,
        settings.latestKnownVersion,
    )

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        hasPermission = AudioPermission.isGranted(context)
    }

    LaunchedEffect(hasPermission, settings.sortOrder, settings.minDurationMs, settings.excludedDirs) {
        if (hasPermission) {
            libraryViewModel.refresh(
                sortOrder = settings.sortOrder,
                minDurationMs = settings.minDurationMs,
                excludedDirs = settings.excludedDirs,
            )
        }
    }

    // 用户从系统设置页返回后重新检查一次权限
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && !hasPermission) {
                if (AudioPermission.isGranted(context)) hasPermission = true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val actions = remember {
        PlayerActions(
            playQueue = { tracks, index ->
                if (tracks.isNotEmpty()) {
                    val chosen = index.coerceIn(0, tracks.lastIndex)
                    scope.launch {
                        // 先把封面主色取好再切歌，迷你播放器不会闪一帧默认色
                        preloadArtworkAccent(context, tracks[chosen].albumId)
                        PlayerManager.playQueue(tracks, chosen)
                    }
                }
            },
            shufflePlay = { tracks ->
                if (tracks.isNotEmpty()) {
                    val chosen = shuffleStartIndex(tracks.size)
                    scope.launch {
                        preloadArtworkAccent(context, tracks[chosen].albumId)
                        PlayerManager.playQueue(tracks, chosen, shuffle = true)
                    }
                }
            },
            togglePlayPause = PlayerManager::togglePlayPause,
            next = PlayerManager::next,
            previous = PlayerManager::previous,
            seekTo = { PlayerManager.seekTo(it) },
            seekToKeepingPlayState = { PlayerManager.seekToKeepingPlayState(it) },
            toggleShuffle = PlayerManager::toggleShuffle,
            cycleRepeatMode = PlayerManager::cycleRepeatMode,
            cyclePlayMode = PlayerManager::cyclePlayMode,
            setSleepTimer = PlayerManager::setSleepTimer,
            setSleepTimerCustom = PlayerManager::setSleepTimerCustom,
            playNext = PlayerManager::playNext,
            addToQueue = PlayerManager::addToQueue,
            queueSeek = PlayerManager::queueSeek,
            skipToTrack = PlayerManager::skipToQueueIndex,
            queueRemove = PlayerManager::queueRemove,
            queueMove = PlayerManager::queueMove,
            setPlaybackSpeed = { speed ->
                scope.launch { SettingsRepository.setPlaybackSpeed(context, speed) }
            },
            setPlaybackPitchSemitones = { semitones ->
                scope.launch { SettingsRepository.setPlaybackPitchSemitones(context, semitones) }
            },
        )
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val displayPreferences = settings.toDisplayPreferences()
    val songMenuActions = remember(
        navController,
        libraryViewModel,
        settings.sortOrder,
        settings.minDurationMs,
        settings.excludedDirs,
    ) {
        SongMenuActions(
            openAlbum = { id -> navController.navigate(Routes.album(id)) },
            openArtist = { id -> navController.navigate(Routes.artist(id)) },
            refreshLibrary = {
                libraryViewModel.refresh(
                    sortOrder = settings.sortOrder,
                    minDurationMs = settings.minDurationMs,
                    excludedDirs = settings.excludedDirs,
                    force = true,
                )
            },
        )
    }

    // 播放页不再是一个导航目的地，而是盖在主界面上的抽屉 ——
    // 这样下滑收起时下面的歌曲列表仍然在，才能做出「缩回迷你播放器」的连贯动画
    val sheetState = rememberPlayerSheetState()
    // 播放队列是盖在播放页之上的独立弹层：放在 AppRoot 最外层，和播放页抽屉的手势互不干扰。
    // 放在播放页内部时，队列里的下拉会被抽屉的 draggable / nestedScroll 当成「收起播放页」。
    var showQueue by remember { mutableStateOf(false) }
    var showChangelog by remember { mutableStateOf(false) }
    // 关于页手动检查更新发现新版本时，由这里在最外层弹出更新内容弹层（与更新日志同款）
    var availableUpdate by remember { mutableStateOf<UpdateInfo?>(null) }
    var changelogLaunchChecked by remember { mutableStateOf(false) }

    // 更新或首次安装后第一次打开：弹出更新日志并记住已读版本；设置与权限就绪后再弹，避免盖住权限页
    LaunchedEffect(settingsLoaded, hasPermission) {
        if (!settingsLoaded || !hasPermission || changelogLaunchChecked) return@LaunchedEffect
        changelogLaunchChecked = true
        if (BuildConfig.DEBUG) return@LaunchedEffect
        val lastSeen = SettingsRepository.lastSeenVersionCode(context.applicationContext)
        if (shouldShowChangelogOnLaunch(BuildConfig.VERSION_CODE, lastSeen)) {
            SettingsRepository.setLastSeenVersionCode(
                context.applicationContext,
                BuildConfig.VERSION_CODE,
            )
            showChangelog = true
        }
    }

    // 播放页展开时，系统返回键先收起它；队列打开时由队列自己的 BackHandler 先关队列
    BackHandler(enabled = sheetState.isOpen && !showQueue) { sheetState.collapse(scope) }

    fun navigateTab(route: String) {
        scope.launch { SettingsRepository.setLastTabRoute(context.applicationContext, route) }
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    CompositionLocalProvider(
        LocalPlayerState provides playerState,
        LocalPlayerActions provides actions,
        LocalFavoriteIds provides favoriteIds,
        LocalToggleFavorite provides { id ->
            scope.launch { FavoriteRepository.toggle(context, id) }
        },
        LocalOnlineLyrics provides settings.onlineLyrics,
        LocalOnlineArtwork provides settings.onlineArtwork,
        LocalOnlineArtistImages provides settings.onlineArtistImages,
        LocalShowTrackInfo provides settings.showTrackInfo,
        LocalLyricFontScale provides settings.lyricFontScale,
        LocalLyricSpacing provides settings.lyricSpacing,
        LocalLyricOffsetMs provides settings.lyricOffsetMs,
        LocalDisplayPreferences provides displayPreferences,
        LocalSongMenuActions provides songMenuActions,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val wide = maxWidth >= 720.dp
            // 底部栏一直保留：抽屉盖在上面，隐藏/显示会让下层列表重排，动画看着一跳
            val showBars = hasPermission

            // 抽屉还没挂载时也要知道屏幕高度，第一次上滑才能立刻跟手
            val fullHeightPx = constraints.maxHeight.toFloat()

            // 收起时面板顶边要落到底部栏顶边。这里先用同一套常量算出来，
            // 等底栏真正布局完再由 BottomBarPlaceholder 用实测值校正；
            // 不然测量前 travel 会退化成整屏高，面板连同迷你播放器一起被推出屏幕。
            val density = LocalDensity.current
            val estimatedBarPx = with(density) {
                val mini = if (playerState.current != null) MiniPlayerHeight else 0.dp
                val nav = if (wide) 0.dp else NavigationBarHeight
                (mini + nav).roundToPx() + WindowInsets.navigationBars.getBottom(density)
            }
            SideEffect {
                sheetState.heightPx = fullHeightPx
                // 只兜底初值，之后由底栏实测值校正（实测会随有无歌曲变化）
                if (!showBars) {
                    sheetState.bottomBarHeightPx = 0f
                } else if (sheetState.bottomBarHeightPx <= 0f) {
                    sheetState.bottomBarHeightPx = estimatedBarPx.toFloat()
                }
            }

            Row(modifier = Modifier.fillMaxSize()) {
                if (wide && showBars) {
                    AppNavigationRail(
                        selectedRoute = currentRoute,
                        onNavigate = ::navigateTab,
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) { launchSingleTop = true } },
                    )
                }
                Scaffold(
                    modifier = Modifier.weight(1f),
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = NoInsets,
                    bottomBar = {
                        if (showBars) {
                            // 只做高度占位：迷你播放器跟着面板走，导航栏画在最上层，
                            // 这里量出来的高度就是抽屉收起时面板顶边要落到的位置
                            BottomBarPlaceholder(
                                wide = wide,
                                hasMiniPlayer = playerState.current != null,
                                onMeasured = { measured -> sheetState.bottomBarHeightPx = measured },
                            )
                        }
                    },
                ) { padding ->
                    if (!hasPermission) {
                        PermissionView(
                            modifier = Modifier.padding(padding),
                            onGrant = { permissionLauncher.launch(AudioPermission.required()) },
                        )
                    } else if (startDestination != null) {
                        NavHost(
                            navController = navController,
                            startDestination = startDestination!!,
                            modifier = Modifier.padding(padding),
                            // 默认转场是 700ms 淡入淡出：返回后旧页面还叠在屏幕上
                            // 吃点击，体感就是「退出来要等一会才能触控」。压到 180ms。
                            enterTransition = { fadeIn(tween(180)) },
                            exitTransition = { fadeOut(tween(120)) },
                            popEnterTransition = { fadeIn(tween(180)) },
                            popExitTransition = { fadeOut(tween(120)) },
                        ) {
                            composable(Routes.HOME) {
                                ForYouScreen(
                                    state = library,
                                    stats = playStats,
                                    favorites = favoriteIds,
                                    userName = userProfile.name,
                                    bannerUri = userProfile.bannerUri,
                                    actions = actions,
                                    onOpenAlbum = { id -> navController.navigate(Routes.album(id)) },
                                    onOpenArtist = { id -> navController.navigate(Routes.artist(id)) },
                                    onOpenList = { type -> navController.navigate(Routes.list(type)) },
                                    onOpenUserInfo = {
                                        navController.navigate(Routes.USER_INFO) { launchSingleTop = true }
                                    },
                                    onOpenStats = {
                                        navController.navigate(Routes.STATS) { launchSingleTop = true }
                                    },
                                    onOpenSettings = {
                                        navController.navigate(Routes.SETTINGS) { launchSingleTop = true }
                                    },
                                    playEvents = playEvents,
                                    showHomeBanner = settings.showHomeBanner,
                                    showHomeSuggestions = settings.showHomeSuggestions,
                                    onRescan = {
                                        libraryViewModel.refresh(
                                            settings.sortOrder,
                                            settings.minDurationMs,
                                            settings.excludedDirs,
                                            force = true,
                                        )
                                    },
                                )
                            }

                            composable(Routes.STATS) {
                                StatsScreen(
                                    tracks = library.tracks,
                                    stats = playStats,
                                    events = playEvents,
                                    onBack = { navController.popBackStack() },
                                    onPlayTracks = { list, index -> actions.playQueue(list, index) },
                                )
                            }

                            composable(Routes.USER_INFO) {
                                UserInfoScreen(
                                    profile = userProfile,
                                    onSetName = { name ->
                                        scope.launch { ProfileRepository.setName(context, name) }
                                    },
                                    onSetBanner = { uri ->
                                        scope.launch { ProfileRepository.setBanner(context, uri) }
                                    },
                                    onBack = { navController.popBackStack() },
                                )
                            }

                            composable(Routes.PLAYLISTS) {
                                PlaylistsScreen(
                                    playlists = playlists,
                                    tracksById = tracksById,
                                    onOpenPlaylist = { id -> navController.navigate(Routes.playlist(id)) },
                                    onCreatePlaylist = { name ->
                                        scope.launch { PlaylistRepository.create(context, name) }
                                    },
                                    onRenamePlaylist = { id, name ->
                                        scope.launch { PlaylistRepository.rename(context, id, name) }
                                    },
                                    onDeletePlaylist = { id ->
                                        scope.launch { PlaylistRepository.delete(context, id) }
                                    },
                                    onPlaylistGridSize = { size ->
                                        scope.launch { SettingsRepository.setPlaylistGridSize(context, size) }
                                    },
                                    onPlaylistSortOrder = { order ->
                                        scope.launch { SettingsRepository.setPlaylistSortOrder(context, order) }
                                    },
                                    onImportM3u = { uri ->
                                        scope.launch {
                                            val message = when (
                                                val result = M3uRepository.importFromUri(context, uri, library.tracks)
                                            ) {
                                                is M3uImportResult.Success -> {
                                                    val imported = result.importedCount
                                                    val skipped = result.skippedCount
                                                    "已导入 $imported 首，跳过 $skipped 首"
                                                }
                                                is M3uImportResult.Failure -> result.message
                                            }
                                            Toast.makeText(
                                                context.applicationContext,
                                                AppLanguage.translate(message),
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    },
                                    onOpenSettings = {
                                        navController.navigate(Routes.SETTINGS) { launchSingleTop = true }
                                    },
                                )
                            }

                            composable(
                                route = Routes.PLAYLIST_DETAIL,
                                arguments = listOf(navArgument(Routes.PLAYLIST_ARG) { type = NavType.LongType }),
                            ) { entry ->
                                val playlistId = entry.arguments?.getLong(Routes.PLAYLIST_ARG) ?: 0L
                                val playlist = playlists.firstOrNull { it.id == playlistId }
                                PlaylistDetailScreen(
                                    playlist = playlist,
                                    tracks = playlist?.let {
                                        PlaylistRepository.resolveTracks(it, tracksById)
                                    }.orEmpty(),
                                    allTracks = library.tracks,
                                    onBack = { navController.popBackStack() },
                                    onPlayAll = { list -> actions.playQueue(list, 0) },
                                    onAddTracks = { ids ->
                                        scope.launch { PlaylistRepository.addTracks(context, playlistId, ids) }
                                    },
                                    onRemoveTrack = { trackId ->
                                        scope.launch { PlaylistRepository.removeTrack(context, playlistId, trackId) }
                                    },
                                    onMoveTrack = { from, to ->
                                        scope.launch { PlaylistRepository.moveTrack(context, playlistId, from, to) }
                                    },
                                    onRename = { name ->
                                        scope.launch { PlaylistRepository.rename(context, playlistId, name) }
                                    },
                                    onDelete = {
                                        scope.launch {
                                            PlaylistRepository.delete(context, playlistId)
                                            navController.popBackStack()
                                        }
                                    },
                                    onExportM3u = { uri ->
                                        scope.launch {
                                            val ok = playlist != null && M3uRepository.exportToUri(
                                                context = context,
                                                uri = uri,
                                                playlistName = playlist.name,
                                                tracks = PlaylistRepository.resolveTracks(playlist, tracksById),
                                            )
                                            Toast.makeText(
                                                context.applicationContext,
                                                AppLanguage.translate(if (ok) "已导出 M3U" else "导出 M3U 失败"),
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    },
                                )
                            }

                            composable(
                                route = Routes.LIST,
                                arguments = listOf(navArgument(Routes.LIST_ARG) { type = NavType.StringType }),
                            ) { entry ->
                                TrackListScreen(
                                    type = entry.arguments?.getString(Routes.LIST_ARG) ?: "",
                                    state = library,
                                    stats = playStats,
                                    favorites = favoriteIds,
                                    actions = actions,
                                    onToggleFavorite = { id ->
                                        scope.launch { FavoriteRepository.toggle(context, id) }
                                    },
                                    onOpenAlbum = { id -> navController.navigate(Routes.album(id)) },
                                    onOpenArtist = { id -> navController.navigate(Routes.artist(id)) },
                                    onBack = { navController.popBackStack() },
                                    historySort = settings.historySort,
                                    onHistorySortChange = { sort ->
                                        scope.launch { SettingsRepository.setHistorySort(context, sort) }
                                    },
                                )
                            }

                            composable(Routes.SONGS) {
                                SongsScreen(
                                    state = library,
                                    sortOrder = settings.sortOrder,
                                    onSortOrder = { order ->
                                        scope.launch {
                                            SettingsRepository.setSortOrder(context, order)
                                            libraryViewModel.refresh(
                                                order,
                                                settings.minDurationMs,
                                                settings.excludedDirs,
                                                force = true,
                                            )
                                        }
                                    },
                                    onSongGridSize = { size ->
                                        scope.launch { SettingsRepository.setSongGridSize(context, size) }
                                    },
                                    onSongGridStyle = { style ->
                                        scope.launch { SettingsRepository.setSongGridStyle(context, style) }
                                    },
                                    onOpenSettings = {
                                        navController.navigate(Routes.SETTINGS) { launchSingleTop = true }
                                    },
                                    onRescan = {
                                        libraryViewModel.refresh(
                                            settings.sortOrder,
                                            settings.minDurationMs,
                                            settings.excludedDirs,
                                            force = true,
                                        )
                                    },
                                )
                            }

                            composable(Routes.ALBUMS) {
                                AlbumsScreen(
                                    state = library,
                                    onOpenAlbum = { id -> navController.navigate(Routes.album(id)) },
                                    onAlbumGridStyle = { style ->
                                        scope.launch { SettingsRepository.setAlbumGridStyle(context, style) }
                                    },
                                    onAlbumGridSize = { size ->
                                        scope.launch { SettingsRepository.setAlbumGridSize(context, size) }
                                    },
                                    onAlbumSortOrder = { order ->
                                        scope.launch { SettingsRepository.setAlbumSortOrder(context, order) }
                                    },
                                    onOpenSettings = {
                                        navController.navigate(Routes.SETTINGS) { launchSingleTop = true }
                                    },
                                    onRescan = {
                                        libraryViewModel.refresh(
                                            settings.sortOrder,
                                            settings.minDurationMs,
                                            settings.excludedDirs,
                                            force = true,
                                        )
                                    },
                                )
                            }

                            composable(Routes.ARTISTS) {
                                ArtistsScreen(
                                    state = library,
                                    onOpenArtist = { id -> navController.navigate(Routes.artist(id)) },
                                    onArtistGridStyle = { style ->
                                        scope.launch { SettingsRepository.setArtistGridStyle(context, style) }
                                    },
                                    onArtistGridSize = { size ->
                                        scope.launch { SettingsRepository.setArtistGridSize(context, size) }
                                    },
                                    onArtistSortOrder = { order ->
                                        scope.launch { SettingsRepository.setArtistSortOrder(context, order) }
                                    },
                                    onShowAlbumArtists = { enabled ->
                                        scope.launch { SettingsRepository.setShowAlbumArtists(context, enabled) }
                                    },
                                    onOpenSettings = {
                                        navController.navigate(Routes.SETTINGS) { launchSingleTop = true }
                                    },
                                    onRescan = {
                                        libraryViewModel.refresh(
                                            settings.sortOrder,
                                            settings.minDurationMs,
                                            settings.excludedDirs,
                                            force = true,
                                        )
                                    },
                                )
                            }

                            composable(
                                route = Routes.ALBUM_DETAIL,
                                arguments = listOf(navArgument(Routes.ALBUM_ARG) { type = NavType.LongType }),
                            ) { entry ->
                                val albumId = entry.arguments?.getLong(Routes.ALBUM_ARG) ?: 0L
                                AlbumDetailScreen(
                                    album = library.albums.firstOrNull { it.id == albumId },
                                    onBack = { navController.popBackStack() },
                                )
                            }

                            composable(
                                route = Routes.ARTIST_DETAIL,
                                arguments = listOf(navArgument(Routes.ARTIST_ARG) { type = NavType.LongType }),
                            ) { entry ->
                                val artistId = entry.arguments?.getLong(Routes.ARTIST_ARG) ?: 0L
                                ArtistDetailScreen(
                                    artist = library.artists.firstOrNull { it.id == artistId },
                                    onBack = { navController.popBackStack() },
                                )
                            }

                            composable(Routes.SETTINGS) {
                                SettingsScreen(
                                    settings = settings,
                                    songCount = library.tracks.size,
                                    hasNewVersion = hasNewVersion,
                                    onOpenAppearance = {
                                        navController.navigate(Routes.SETTINGS_APPEARANCE)
                                    },
                                    onOpenPlayback = {
                                        navController.navigate(Routes.SETTINGS_PLAYBACK)
                                    },
                                    onOpenPlaybackSettings = {
                                        navController.navigate(Routes.SETTINGS_PLAYBACK_SETTINGS)
                                    },
                                    onOpenLyrics = {
                                        navController.navigate(Routes.SETTINGS_LYRICS)
                                    },
                                    onOpenLibrary = {
                                        navController.navigate(Routes.SETTINGS_LIBRARY)
                                    },
                                    onOpenBackup = {
                                        navController.navigate(Routes.SETTINGS_BACKUP)
                                    },
                                    onLanguage = { tag ->
                                        scope.launch { SettingsRepository.setLanguage(context, tag) }
                                    },
                                    onOpenAbout = {
                                        navController.navigate(Routes.SETTINGS_ABOUT)
                                    },
                                    onBack = { navController.popBackStack() },
                                )
                            }

                            composable(Routes.SETTINGS_APPEARANCE) {
                                AppearanceSettingsScreen(
                                    settings = settings,
                                    onThemeMode = { mode ->
                                        scope.launch { SettingsRepository.setThemeMode(context, mode) }
                                    },
                                    onDynamicColor = { enabled ->
                                        scope.launch { SettingsRepository.setDynamicColor(context, enabled) }
                                    },
                                    onAmoledBlack = { enabled ->
                                        scope.launch { SettingsRepository.setAmoledBlack(context, enabled) }
                                    },
                                    onUseManropeFont = { enabled ->
                                        scope.launch { SettingsRepository.setUseManropeFont(context, enabled) }
                                    },
                                    onWallpaperAccent = { enabled ->
                                        scope.launch { SettingsRepository.setWallpaperAccent(context, enabled) }
                                    },
                                    onDesaturatedColor = { enabled ->
                                        scope.launch { SettingsRepository.setDesaturatedColor(context, enabled) }
                                    },
                                    onAdaptiveColorApp = { enabled ->
                                        scope.launch { SettingsRepository.setAdaptiveColorApp(context, enabled) }
                                    },
                                    onAccentColor = { argb ->
                                        scope.launch { SettingsRepository.setAccentColor(context, argb) }
                                    },
                                    onHomeArtistGridStyle = { style ->
                                        scope.launch { SettingsRepository.setHomeArtistGridStyle(context, style) }
                                    },
                                    onHomeAlbumGridStyle = { style ->
                                        scope.launch { SettingsRepository.setHomeAlbumGridStyle(context, style) }
                                    },
                                    onShowHomeBanner = { enabled ->
                                        scope.launch { SettingsRepository.setShowHomeBanner(context, enabled) }
                                    },
                                    onShowHomeSuggestions = { enabled ->
                                        scope.launch { SettingsRepository.setShowHomeSuggestions(context, enabled) }
                                    },
                                    onAppIcon = { icon ->
                                        scope.launch { SettingsRepository.setAppIcon(context, icon) }
                                    },
                                    onBack = { navController.popBackStack() },
                                )
                            }

                            composable(Routes.SETTINGS_PLAYBACK) {
                                PlaybackAppearanceSettingsScreen(
                                    settings = settings,
                                    sleepTimer = playerState.sleepTimer,
                                    onSetSleepTimer = PlayerManager::setSleepTimer,
                                    onSetSleepTimerCustom = PlayerManager::setSleepTimerCustom,
                                    onShowTrackInfo = { enabled ->
                                        scope.launch { SettingsRepository.setShowTrackInfo(context, enabled) }
                                    },
                                    onPlaybackTheme = { theme ->
                                        scope.launch { SettingsRepository.setPlaybackTheme(context, theme) }
                                    },
                                    onAlbumCoverTransform = { transform ->
                                        scope.launch { SettingsRepository.setAlbumCoverTransform(context, transform) }
                                    },
                                    onCarouselEffect = { enabled ->
                                        scope.launch { SettingsRepository.setCarouselEffect(context, enabled) }
                                    },
                                    onSnowfall = { enabled ->
                                        scope.launch { SettingsRepository.setSnowfall(context, enabled) }
                                    },
                                    onBlurAmount = { amount ->
                                        scope.launch { SettingsRepository.setBlurAmount(context, amount) }
                                    },
                                    onOpenActionButtons = {
                                        navController.navigate(Routes.SETTINGS_PLAYBACK_ACTIONS)
                                    },
                                    onBack = { navController.popBackStack() },
                                )
                            }

                            composable(Routes.SETTINGS_PLAYBACK_SETTINGS) {
                                PlaybackSettingsScreen(
                                    settings = settings,
                                    onResumePlayback = { enabled ->
                                        scope.launch { SettingsRepository.setResumePlayback(context, enabled) }
                                    },
                                    onPlaybackSpeed = { speed ->
                                        scope.launch { SettingsRepository.setPlaybackSpeed(context, speed) }
                                    },
                                    onPlaybackPitchSemitones = { semitones ->
                                        scope.launch {
                                            SettingsRepository.setPlaybackPitchSemitones(context, semitones)
                                        }
                                    },
                                    onEqualizerEnabled = { enabled ->
                                        scope.launch { SettingsRepository.setEqualizerEnabled(context, enabled) }
                                    },
                                    onEqualizerPreset = { preset ->
                                        scope.launch { SettingsRepository.setEqualizerPreset(context, preset) }
                                    },
                                    onEqualizerBands = { levels ->
                                        scope.launch {
                                            SettingsRepository.setEqualizerPreset(context, "custom")
                                            SettingsRepository.setEqualizerBandLevels(context, levels)
                                        }
                                    },
                                    onBack = { navController.popBackStack() },
                                )
                            }

                            composable(Routes.SETTINGS_PLAYBACK_ACTIONS) {
                                PlaybackActionButtonsScreen(
                                    buttons = PlayerActionButtons.sanitize(settings.playerActionButtons),
                                    onChange = { list ->
                                        scope.launch {
                                            SettingsRepository.setPlayerActionButtons(
                                                context,
                                                list.map { it.id },
                                            )
                                        }
                                    },
                                    onBack = { navController.popBackStack() },
                                )
                            }

                            composable(Routes.SETTINGS_LYRICS) {
                                LyricsSettingsScreen(
                                    settings = settings,
                                    onOnlineLyrics = { enabled ->
                                        scope.launch { SettingsRepository.setOnlineLyrics(context, enabled) }
                                    },
                                    onLyricFontScale = { scale ->
                                        scope.launch { SettingsRepository.setLyricFontScale(context, scale) }
                                    },
                                    onLyricSpacing = { dp ->
                                        scope.launch { SettingsRepository.setLyricSpacing(context, dp) }
                                    },
                                    onLyricOffsetMs = { ms ->
                                        scope.launch { SettingsRepository.setLyricOffsetMs(context, ms) }
                                    },
                                    onBack = { navController.popBackStack() },
                                )
                            }

                            composable(Routes.SETTINGS_LIBRARY) {
                                LibrarySettingsScreen(
                                    settings = settings,
                                    songCount = library.tracks.size,
                                    folders = library.folders,
                                    onOnlineArtwork = { enabled ->
                                        scope.launch { SettingsRepository.setOnlineArtwork(context, enabled) }
                                    },
                                    onOnlineArtistImages = { enabled ->
                                        scope.launch {
                                            SettingsRepository.setOnlineArtistImages(context, enabled)
                                        }
                                    },
                                    onMinDurationMs = { ms ->
                                        scope.launch { SettingsRepository.setMinDurationMs(context, ms) }
                                    },
                                    onExcludedDirs = { dirs ->
                                        scope.launch { SettingsRepository.setExcludedDirs(context, dirs) }
                                    },
                                    onRescan = {
                                        libraryViewModel.refresh(
                                            settings.sortOrder,
                                            settings.minDurationMs,
                                            settings.excludedDirs,
                                            force = true,
                                        )
                                    },
                                    onBack = { navController.popBackStack() },
                                )
                            }

                            composable(Routes.SETTINGS_BACKUP) {
                                BackupSettingsScreen(
                                    onBack = { navController.popBackStack() },
                                    onRestored = {
                                        libraryViewModel.refresh(
                                            sortOrder = settings.sortOrder,
                                            minDurationMs = settings.minDurationMs,
                                            excludedDirs = settings.excludedDirs,
                                            force = true,
                                        )
                                    },
                                )
                            }

                            composable(Routes.SETTINGS_ABOUT) {
                                AboutScreen(
                                    settings = settings,
                                    onAutoCheckUpdates = { enabled ->
                                        scope.launch {
                                            SettingsRepository.setAutoCheckUpdates(context, enabled)
                                        }
                                    },
                                    onOpenLicense = {
                                        navController.navigate(Routes.SETTINGS_LICENSE)
                                    },
                                    onOpenChangelog = { showChangelog = true },
                                    onUpdateAvailable = { info -> availableUpdate = info },
                                    onBack = { navController.popBackStack() },
                                )
                            }

                            composable(Routes.SETTINGS_LICENSE) {
                                LicenseScreen(onBack = { navController.popBackStack() })
                            }
                        }
                    }
                }
            }

            // 播放页抽屉：面板自带背景，迷你播放器是面板顶部的一条，跟着面板一起上下走。
            // 没拿到音频权限时不能挂载：此时底栏高度为 0，抽屉收起后的位移会按屏高比例兜底，
            // 面板底部会露出一截圆角色块，压在权限页下面。
            if (showBars) {
                PlayerSheetOverlay(state = sheetState) {
                    PlayerSheetContent(
                        state = sheetState,
                        playerState = playerState,
                        actions = actions,
                        albumId = playerState.current?.albumId ?: 0L,
                        settings = settings,
                        currentTrack = tracksById[playerState.current?.id],
                        onEqualizerEnabled = { enabled ->
                            scope.launch { SettingsRepository.setEqualizerEnabled(context, enabled) }
                        },
                        onEqualizerPreset = { preset ->
                            scope.launch { SettingsRepository.setEqualizerPreset(context, preset) }
                        },
                        onEqualizerBands = { levels ->
                            scope.launch {
                                SettingsRepository.setEqualizerPreset(context, "custom")
                                SettingsRepository.setEqualizerBandLevels(context, levels)
                            }
                        },
                        onCollapse = { sheetState.collapse(scope) },
                        onExpand = { sheetState.expand(scope) },
                        onOpenQueue = { showQueue = true },
                    )
                }
            }

            // 底部导航栏画在面板之上（与上游同一套 z 序），展开时淡出并滑出屏幕
            if (showBars && !wide) {
                BottomNavigationBar(
                    selectedRoute = currentRoute,
                    onNavigate = ::navigateTab,
                    progress = sheetState.progress,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }

            // 队列弹层必须画在播放页、底栏之上：从播放页打开后，向下滑只关闭队列回到播放页，
            // 不会穿透成「下滑收起播放页」。关闭/返回键也只清掉这一层。
            if (showQueue) {
                PlayQueueSheet(
                    state = playerState,
                    actions = actions,
                    onDismiss = { showQueue = false },
                )
            }

            if (showChangelog) {
                ChangelogBottomSheet(onDismiss = { showChangelog = false })
            }

            availableUpdate?.let { update ->
                UpdateAvailableBottomSheet(
                    version = update.latestVersion,
                    releaseNotes = update.releaseNotes,
                    onDismiss = { availableUpdate = null },
                    onDownload = {
                        val url = update.releaseUrl.ifBlank {
                            UpdateChecker.LATEST_RELEASE_PAGE_URL
                        }
                        val opened = runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }.isSuccess
                        if (opened) availableUpdate = null
                    },
                )
            }
        }
    }
}

/**
 * 面板内部：整块渐变底 + 播放页 + 顶部的迷你播放器。
 *
 * 迷你播放器在**面板顶部**（上游 `sliding_music_panel_layout.xml` 里就是这个结构），
 * 所以它会跟着面板一起上下走，而不是钉在底栏里不动。
 */
@Composable
private fun PlayerSheetContent(
    state: PlayerSheetState,
    playerState: PlayerUiState,
    actions: PlayerActions,
    albumId: Long,
    settings: AppSettings,
    currentTrack: Track?,
    onEqualizerEnabled: (Boolean) -> Unit,
    onEqualizerPreset: (String) -> Unit,
    onEqualizerBands: (List<Int>) -> Unit,
    onCollapse: () -> Unit,
    onExpand: () -> Unit,
    onOpenQueue: () -> Unit,
) {
    val retro = rememberRetroColors(albumId)
    val background = Brush.verticalGradient(
        colorStops = arrayOf(
            0f to retro.gradientTop,
            0.42f to retro.gradientMiddle,
            1f to retro.gradientBottom,
        ),
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(background),
    ) {
        // 播放页常驻，只改透明度：卸载会丢掉歌词位置和 pager 页，
        // 而且它在迷你播放器下面，不会挡住迷你播放器的点击
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = playerAlphaAt(state.progress) },
        ) {
            NowPlayingScreen(
                onBack = onCollapse,
                onOpenQueue = onOpenQueue,
                settings = settings,
                currentTrack = currentTrack,
                onEqualizerEnabled = onEqualizerEnabled,
                onEqualizerPreset = onEqualizerPreset,
                onEqualizerBands = onEqualizerBands,
            )
        }

        // 迷你播放器完全淡出后卸载（等价上游的 isGone），
        // 否则它透明仍会盖在播放页顶栏上吞掉点击
        val miniAlpha = miniAlphaAt(state.progress)
        if (miniAlpha > 0.001f) {
            MiniPlayer(
                state = playerState,
                actions = actions,
                onExpand = onExpand,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .graphicsLayer { alpha = miniAlpha },
            )
        }
    }
}

/** M3 `NavigationBar` 的容器高度（不含系统导航栏 inset），占位要与它对齐。 */
private val NavigationBarHeight = 80.dp

/**
 * 底部导航标签的字号约束。
 *
 * M3 `NavigationBar` 用 `labelMedium`（12sp + 0.5sp 字距）；5 个 Tab 挤出 8dp 间距后，
 * 360dp 屏上每个标签实际只剩约 58dp 可用宽度。es 的 "Canciones"、ja 的
 * "アーティスト"/"プレイリスト" 放不下就会折成两行，把图标顶上去、整条底栏文字跑位。
 * 这里改为单行 + 按可用宽度自动缩字：宁可略小，也不折行、不省略。
 */
private val BottomNavLabelBaseFontSize = 12.sp
// 7sp 是兜底下限：360dp + 系统字体 1.3× 时，日语 6 个全角字仍需约 7.2sp 才能完整显示。
private val BottomNavLabelMinFontSize = 7.sp

/** 缩字时留 2% 余量，抵消测量取整误差，避免刚好卡在边界又溢出 1px。 */
private const val BottomNavLabelWidthSafety = 0.98f

/**
 * 单次缩字计算：当前字号下文本宽 [measuredWidthPx] 超过可用宽 [availableWidthPx] 时按比例缩小，
 * 结果夹在 [minFontSizeSp]..[currentFontSizeSp]；放得下或参数非法时原样返回。
 * 纯函数，单测见 `BottomNavLabelTest`。
 */
internal fun fitBottomNavFontSizeSp(
    currentFontSizeSp: Float,
    minFontSizeSp: Float,
    measuredWidthPx: Int,
    availableWidthPx: Int,
): Float {
    if (currentFontSizeSp <= 0f || minFontSizeSp <= 0f || minFontSizeSp > currentFontSizeSp) {
        return currentFontSizeSp
    }
    if (measuredWidthPx <= 0 || availableWidthPx <= 0 || measuredWidthPx <= availableWidthPx) {
        return currentFontSizeSp
    }
    val targetWidthPx = availableWidthPx * BottomNavLabelWidthSafety
    return (currentFontSizeSp * targetWidthPx / measuredWidthPx)
        .coerceIn(minFontSizeSp, currentFontSizeSp)
}

/**
 * 用 [TextMeasurer] 在单行、不换行的前提下量宽，放不下就迭代缩小字号，返回最终字号。
 * 测量不进入布局阶段，所以不会像 `onTextLayout` 那样先闪一帧双行再缩回去。
 */
private fun fitBottomNavLabelFontSize(
    measurer: TextMeasurer,
    text: String,
    style: TextStyle,
    availableWidthPx: Int,
): TextUnit {
    if (text.isEmpty() || availableWidthPx <= 0) return BottomNavLabelBaseFontSize
    var fontSize = BottomNavLabelBaseFontSize
    // 最多两轮：先按基准字号量；按比例缩小后再量一次，抵消取整/字体度量造成的偏差。
    repeat(2) {
        val measuredWidthPx = measurer.measure(
            text = text,
            style = style.copy(fontSize = fontSize),
            overflow = TextOverflow.Clip,
            softWrap = false,
            maxLines = 1,
        ).size.width
        if (measuredWidthPx <= availableWidthPx) return fontSize
        fontSize = fitBottomNavFontSizeSp(
            currentFontSizeSp = fontSize.value,
            minFontSizeSp = BottomNavLabelMinFontSize.value,
            measuredWidthPx = measuredWidthPx,
            availableWidthPx = availableWidthPx,
        ).sp
    }
    return fontSize
}

/**
 * 底部导航的单个标签：强制单行、居中，并按 `BoxWithConstraints` 给出的真实可用宽度缩字。
 *
 * - `maxLines = 1` + `softWrap = false` 保证任何语言都不会折行；缩到 [BottomNavLabelMinFontSize]
 *   仍放不下（如超大系统字体）时只裁切，不会把底栏撑高。
 * - 行高沿用 `labelMedium` 的 16sp，不随字号缩放，所以各 Tab 的标签高度、图标纵向位置一致。
 * - 去掉 0.5sp 字距，把窄屏下珍贵的宽度留给文字本身。
 */
@Composable
private fun BottomNavLabel(text: String) {
    // 运行时翻译会订阅 AppLanguage.currentTag：切换语言后这里会用新译文重新测宽。
    val translated = AppLanguage.translate(text)
    val typography = MaterialTheme.typography.labelMedium
    val style = remember(typography) { typography.copy(letterSpacing = 0.sp) }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        // 这里的 constraints 已是 NavigationBarItem 扣掉项间距与标签左右 padding 后的真实可用宽度。
        val availableWidthPx = constraints.maxWidth
        val fontSize = remember(translated, availableWidthPx, density, style, measurer) {
            fitBottomNavLabelFontSize(
                measurer = measurer,
                text = translated,
                style = style,
                availableWidthPx = availableWidthPx,
            )
        }
        Text(
            text = text,
            style = style.copy(fontSize = fontSize),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun BottomBarPlaceholder(
    wide: Boolean,
    hasMiniPlayer: Boolean,
    onMeasured: (Float) -> Unit,
) {
    Column(
        modifier = Modifier.onGloballyPositioned { coordinates ->
            onMeasured(coordinates.size.height.toFloat())
        },
    ) {
        if (hasMiniPlayer) Spacer(modifier = Modifier.height(MiniPlayerHeight))
        if (!wide) Spacer(modifier = Modifier.height(NavigationBarHeight))
        Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

@Composable
private fun BottomNavigationBar(
    selectedRoute: String?,
    onNavigate: (String) -> Unit,
    progress: Float,
    modifier: Modifier = Modifier,
) {
    // 与迷你播放器同步浮现：收起时完整显示，展开后淡出并整条滑出屏幕
    val alpha = miniAlphaAt(progress)
    NavigationBar(
        modifier = modifier.graphicsLayer {
            this.alpha = alpha
            translationY = size.height * (1f - alpha)
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        tabs.forEach { tab ->
            NavigationBarItem(
                selected = selectedRoute == tab.route,
                onClick = { onNavigate(tab.route) },
                icon = { Icon(tab.icon, contentDescription = null) },
                label = { BottomNavLabel(tab.label) },
            )
        }
    }
}

@Composable
private fun AppNavigationRail(
    selectedRoute: String?,
    onNavigate: (String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Spacer(modifier = Modifier.height(24.dp))
        tabs.forEach { tab ->
            NavigationRailItem(
                selected = selectedRoute == tab.route,
                onClick = { onNavigate(tab.route) },
                icon = { Icon(tab.icon, contentDescription = null) },
                label = { Text(tab.label) },
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        NavigationRailItem(
            selected = selectedRoute == Routes.SETTINGS,
            onClick = onOpenSettings,
            icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
            label = { Text("设置") },
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun PermissionView(modifier: Modifier = Modifier, onGrant: () -> Unit) {
    val context = LocalContext.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.LibraryMusic,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(72.dp),
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "需要音乐访问权限",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "为了扫描并播放你设备上的本地音乐，请授予音频读取权限。音乐文件与播放记录只保留在本机；仅当你开启在线歌词或封面时才会联网查询，不会上传音频文件。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(28.dp))
        Button(onClick = onGrant) { Text("授予权限") }
        Spacer(modifier = Modifier.height(4.dp))
        TextButton(onClick = { AudioPermission.openAppSettings(context) }) {
            Text("前往系统设置")
        }
        Spacer(modifier = Modifier.width(8.dp))
    }
}
