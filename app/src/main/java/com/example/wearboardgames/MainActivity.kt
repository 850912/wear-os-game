package com.example.wearboardgames

import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.TimeText
import java.util.concurrent.atomic.AtomicReference

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_TILE_ACTION = "tile_action"
        const val TILE_ACTION_RESUME = "resume"
        const val TILE_ACTION_DAILY = "daily"
        const val TILE_ACTION_SHUFFLE = "shuffle"
    }

    private var activeGameView: View? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialTileAction = intent?.getStringExtra(EXTRA_TILE_ACTION)
        val versionName = runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, 0)
            }
            info.versionName
        }.getOrNull().orEmpty().ifBlank { "9.0.0" }
        AppLog.i("MainActivity onCreate; version=$versionName action=$initialTileAction")

        @Suppress("DEPRECATION")
        window.navigationBarColor = Color.BLACK

        setContent {
            val context = LocalContext.current
            val prefs = remember { AppSettings.prefs(context) }
            var themeRevision by remember { mutableIntStateOf(0) }
            val useDynamic = remember(themeRevision) { AppSettings.dynamicColor(prefs) }
            val expressiveMotion = remember(themeRevision) {
                AppSettings.animations(prefs) && !AppSettings.saver(prefs)
            }
            WearGamesTheme(
                useDynamicColor = useDynamic,
                expressiveMotion = expressiveMotion,
                themeRevision = themeRevision,
            ) {
                WearGamesApp(
                    versionName = versionName,
                    initialTileAction = initialTileAction,
                    onGameViewChanged = { activeGameView = it },
                    onPersistActiveGame = { (activeGameView as? BaseGameView)?.persistCurrentState() },
                    onThemeSettingChanged = { themeRevision++ },
                )
            }
        }

        // Apply WindowInsetsController only after setContent() so DecorView is initialized
        // (avoids PhoneWindow.getInsetsController() NPE on Android 15/16 / SDK 35-36).
        window.decorView.post { hideSystemBars() }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
        }
    }

    private fun hideSystemBars() {
        val decor = window.peekDecorView() ?: return
        val controller = decor.windowInsetsController ?: return
        controller.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
        controller.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    override fun onPause() {
        AppLog.i("MainActivity onPause; activeView=${activeGameView?.javaClass?.simpleName ?: "none"}")
        when (val view = activeGameView) {
            is BaseGameView -> {
                view.onHostPause()
                view.persistCurrentState()
            }
        }
        super.onPause()
    }

    override fun onDestroy() {
        SoundManager.release()
        super.onDestroy()
    }
}

private enum class HubPage {
    HOME, CATEGORY, MODE, GAME, SAVES, DAILY, ACHIEVEMENTS, XIANGQI_ENDGAMES,
    TOOLS, RECORDS, FAVORITES, RECENT, INDEX, SETTINGS, SUPPORT, ABOUT, LICENSES
}

private fun decodeNavStack(serialized: String): List<HubPage> {
    val parsed = serialized.split(',').mapNotNull { token ->
        HubPage.entries.firstOrNull { it.name == token }
    }
    return if (parsed.isEmpty()) listOf(HubPage.HOME) else parsed
}

@Composable
private fun WearGamesApp(
    versionName: String,
    initialTileAction: String?,
    onGameViewChanged: (View?) -> Unit,
    onPersistActiveGame: () -> Unit,
    onThemeSettingChanged: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { AppSettings.prefs(context) }

    // Process-death resilient navigation & launch state.
    var navStackRaw by rememberSaveable { mutableStateOf(HubPage.HOME.name) }
    val navStack = remember(navStackRaw) { decodeNavStack(navStackRaw) }
    val page = navStack.last()

    var category by rememberSaveable { mutableStateOf(categories.first().first) }
    var selectedMode by rememberSaveable { mutableIntStateOf(games.first().mode) }
    val selected = remember(selectedMode) { games.firstOrNull { it.mode == selectedMode } ?: games.first() }
    var singlePlayer by rememberSaveable { mutableStateOf(true) }
    var resume by rememberSaveable { mutableStateOf(false) }

    var prefsRevision by remember { mutableIntStateOf(0) }
    var gameBackConfirmUntil by remember { mutableLongStateOf(0L) }
    var tileActionConsumed by rememberSaveable { mutableStateOf(false) }

    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, changed ->
            if (changed == null ||
                changed.startsWith("setting_") ||
                changed == "favorite_modes" ||
                changed == "recent_modes" ||
                changed == "has_save" ||
                changed == "last_mode" ||
                changed.startsWith("save_") ||
                changed.startsWith("stat_") ||
                changed.startsWith("daily_") ||
                changed.startsWith("xq_endgame_")
            ) {
                prefsRevision++
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    val favorites = remember(prefsRevision) { readFavorites(prefs) }
    val recentGames = remember(prefsRevision) {
        readRecent(prefs).mapNotNull { id -> games.firstOrNull { it.mode == id } }
    }
    val savedGames = remember(prefsRevision) {
        GameSaveManager.savedGameIds(prefs).mapNotNull { id -> games.firstOrNull { it.mode == id } }
    }
    val savedModeSet = remember(savedGames) { savedGames.map { it.mode }.toSet() }
    val dailySummary = remember(prefsRevision) { DailyChallenge.buildSummary(prefs) }
    val motionEnabled = remember(prefsRevision) {
        AppSettings.animations(prefs) && !AppSettings.saver(prefs)
    }
    val gamePalette = rememberGameThemePalette()

    fun refreshPrefs() { prefsRevision++ }
    fun navigateTo(target: HubPage) {
        if (navStack.last() != target) {
            navStackRaw = (navStack + target).joinToString(",") { it.name }
        }
    }
    fun navigateBack() {
        if (navStack.size > 1) {
            navStackRaw = navStack.dropLast(1).joinToString(",") { it.name }
        }
    }

    fun enterGame(game: GameDef, asResume: Boolean = false, forceSingle: Boolean? = null) {
        selectedMode = game.mode
        resume = asResume
        AppLog.i("enterGame mode=${game.mode} title=${game.title} resume=$asResume")
        if (asResume) {
            singlePlayer = GameSaveManager.load(prefs, game.mode)?.ai ?: prefs.getBoolean("save_ai", true)
        }
        forceSingle?.let { singlePlayer = it }
        gameBackConfirmUntil = 0L
        pushRecent(prefs, game.mode)
        refreshPrefs()
        navigateTo(HubPage.GAME)
    }

    fun openGame(game: GameDef) {
        selectedMode = game.mode
        resume = false
        if (game.modeChoice) {
            navigateTo(HubPage.MODE)
        } else {
            val hasSlot = game.persistable && game.mode in savedModeSet
            enterGame(game, asResume = hasSlot, forceSingle = if (hasSlot) null else true)
        }
    }

    LaunchedEffect(initialTileAction) {
        if (!tileActionConsumed && initialTileAction != null) {
            tileActionConsumed = true
            when (initialTileAction) {
                MainActivity.TILE_ACTION_RESUME -> {
                    savedGames.firstOrNull()?.let { enterGame(it, asResume = true) }
                }
                MainActivity.TILE_ACTION_DAILY -> navigateTo(HubPage.DAILY)
                MainActivity.TILE_ACTION_SHUFFLE -> openGame(games.random())
            }
        }
    }

    fun returnFromGame() {
        AppLog.i("returnFromGame mode=${selected.mode} title=${selected.title}")
        onPersistActiveGame()
        onGameViewChanged(null)
        resume = false
        gameBackConfirmUntil = 0L
        navigateBack()
    }

    BackHandler(enabled = navStack.size > 1) {
        if (page == HubPage.GAME) {
            val now = SystemClock.elapsedRealtime()
            if (now <= gameBackConfirmUntil) {
                returnFromGame()
            } else {
                gameBackConfirmUntil = now + 1_400L
                Toast.makeText(context, "再按一次返回退出游戏", Toast.LENGTH_SHORT).show()
            }
            return@BackHandler
        }
        navigateBack()
    }

    AppScaffold(timeText = { if (page != HubPage.GAME) TimeText() }) {
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                if (!motionEnabled || targetState == HubPage.GAME || initialState == HubPage.GAME) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    (fadeIn(tween(170)) + scaleIn(tween(210), initialScale = 0.94f)) togetherWith
                        (fadeOut(tween(120)) + scaleOut(tween(140), targetScale = 0.97f))
                }
            },
            label = "hub-page-transition",
        ) { targetPage ->
            when (targetPage) {
                HubPage.HOME -> {
                    val isSupporter = remember(prefsRevision) { prefs.getBoolean("supporter_badge_v1", false) }
                    HubListScreen(
                        title = "腕上小游戏",
                        subtitle = if (isSupporter) {
                            "★ 感谢赞助支持 · ${games.size} 款离线游戏"
                        } else {
                            "${games.size} 款 · 零广告纯离线"
                        },
                    ) { spec ->
                    savedGames.firstOrNull()?.let { latest ->
                        item(key = "resume-${latest.mode}") {
                            HeroPrimaryButton(
                                title = "继续 · ${latest.title}",
                                subtitle = if (savedGames.size > 1) {
                                    "恢复上次存档 · 共 ${savedGames.size} 局进行中"
                                } else {
                                    "恢复上次自动存档"
                                },
                                icon = "▶",
                                spec = spec,
                            ) {
                                enterGame(latest, asResume = true)
                            }
                        }
                    }

                    item(key = "sec-quick") { SectionSubHeader("快速开始", spec) }

                    item(key = "daily-challenge") {
                        TonalActionButton(
                            title = "每日一题 · ${dailySummary.completedCount}/${dailySummary.tasks.size}",
                            subtitle = if (dailySummary.streakDays > 0) {
                                "已连续打卡 ${dailySummary.streakDays} 天 · 今日离线挑战"
                            } else {
                                "每日固定残局 / 数织 / 密码 / 数独"
                            },
                            icon = "☀",
                            spec = spec,
                            badgeColors = BadgeColors(
                                MaterialTheme.colorScheme.tertiaryContainer,
                                MaterialTheme.colorScheme.onTertiaryContainer,
                            ),
                        ) { navigateTo(HubPage.DAILY) }
                    }

                    if (savedGames.size > 1) {
                        item(key = "saves") {
                            TonalActionButton(
                                title = "进行中的游戏",
                                subtitle = savedGames.take(3).joinToString(" · ") { it.title },
                                icon = "⏯",
                                spec = spec,
                                badgeColors = BadgeColors(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    MaterialTheme.colorScheme.onPrimaryContainer,
                                ),
                            ) { navigateTo(HubPage.SAVES) }
                        }
                    }

                    if (recentGames.isNotEmpty()) {
                        item(key = "recent") {
                            TonalActionButton(
                                title = "最近游戏",
                                subtitle = recentGames.take(3).joinToString(" · ") { it.title },
                                icon = "↺",
                                spec = spec,
                                badgeColors = BadgeColors(
                                    MaterialTheme.colorScheme.secondaryContainer,
                                    MaterialTheme.colorScheme.onSecondaryContainer,
                                ),
                            ) { navigateTo(HubPage.RECENT) }
                        }
                    }
                    item(key = "favorites") {
                        TonalActionButton(
                            title = "收藏",
                            subtitle = if (favorites.isEmpty()) "长按游戏卡片即可收藏" else "${favorites.size} 款常玩游戏",
                            icon = "♥",
                            spec = spec,
                            badgeColors = BadgeColors(
                                MaterialTheme.colorScheme.tertiaryContainer,
                                MaterialTheme.colorScheme.onTertiaryContainer,
                            ),
                        ) { navigateTo(HubPage.FAVORITES) }
                    }
                    item(key = "shuffle") {
                        TonalActionButton(
                            title = "随机开一局",
                            subtitle = "从 ${games.size} 款游戏中随机挑一款开玩",
                            icon = "🎲",
                            spec = spec,
                            badgeColors = BadgeColors(
                                MaterialTheme.colorScheme.primaryContainer,
                                MaterialTheme.colorScheme.onPrimaryContainer,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.30f),
                            ),
                        ) {
                            openGame(games.random())
                        }
                    }
                    item(key = "index") {
                        TonalActionButton(
                            title = "查找游戏",
                            subtitle = "按名称浏览全部 ${games.size} 款",
                            icon = "A-Z",
                            spec = spec,
                        ) { navigateTo(HubPage.INDEX) }
                    }

                    item(key = "sec-categories") { SectionSubHeader("游戏分类", spec) }

                    items(items = categories, key = { it.first }, contentType = { "category" }) { (name, desc) ->
                        val count = remember(name) { games.count { it.category == name } }
                        ExpressiveCard(
                            title = name,
                            subtitle = "$count 款 · $desc",
                            icon = categoryIcon(name),
                            spec = spec,
                            badgeColors = categoryBadgeColors(name),
                        ) {
                            category = name
                            navigateTo(HubPage.CATEGORY)
                        }
                    }

                    item(key = "sec-more") { SectionSubHeader("更多", spec) }

                    item(key = "home-support") {
                        TonalActionButton(
                            title = if (isSupporter) "感谢你的赞助" else "支持作者继续更新",
                            subtitle = if (isSupporter) "★ 已点亮赞助者星标 · 点击查看收款码" else "无广告纯免费 · 请黑白君喝杯咖啡",
                            icon = if (isSupporter) "★" else "♥",
                            spec = spec,
                            badgeColors = BadgeColors(
                                MaterialTheme.colorScheme.secondaryContainer,
                                MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                        ) { navigateTo(HubPage.SUPPORT) }
                    }

                    item(key = "tools") {
                        TonalActionButton(
                            title = "设置与关于",
                            subtitle = "偏好、战绩、开源声明与版本",
                            icon = "⋯",
                            spec = spec,
                            badgeColors = BadgeColors(
                                MaterialTheme.colorScheme.surfaceContainerHigh,
                                MaterialTheme.colorScheme.onSurface,
                            ),
                        ) { navigateTo(HubPage.TOOLS) }
                    }
                }
                }

                HubPage.SAVES -> HubListScreen(
                    title = "进行中的游戏",
                    subtitle = if (savedGames.isEmpty()) "暂无存档" else "${savedGames.size} 款独立存档 · 点选继续",
                    edgeLabel = "返回",
                    onEdgeClick = ::navigateBack,
                ) { spec ->
                    if (savedGames.isEmpty()) {
                        item(key = "empty-saves") { InfoCard("暂无进行中的游戏", "支持存档的游戏离开时会自动保存到独立槽位。", spec) }
                    }
                    items(items = savedGames, key = { it.mode }, contentType = { "game" }) { game ->
                        GameCard(
                            game = game,
                            favorite = game.mode in favorites,
                            spec = spec,
                            hasSave = true,
                            onClick = { enterGame(game, asResume = true) },
                            onLongClick = {
                                toggleFavorite(prefs, game.mode)
                                refreshPrefs()
                            },
                        )
                    }
                }

                HubPage.CATEGORY -> {
                    val list = remember(category) { games.filter { it.category == category } }
                    val categoryDesc = remember(category) {
                        categories.firstOrNull { it.first == category }?.second.orEmpty()
                    }
                    HubListScreen(
                        title = category,
                        subtitle = "${list.size} 款 · $categoryDesc",
                        edgeLabel = "返回",
                        onEdgeClick = ::navigateBack,
                    ) { spec ->
                        items(items = list, key = { it.mode }, contentType = { "game" }) { game ->
                            GameCard(
                                game = game,
                                favorite = game.mode in favorites,
                                spec = spec,
                                hasSave = game.mode in savedModeSet,
                                onClick = { openGame(game) },
                                onLongClick = {
                                    toggleFavorite(prefs, game.mode)
                                    refreshPrefs()
                                },
                            )
                        }
                    }
                }

                HubPage.MODE -> {
                    val isFav = selected.mode in favorites
                    val hasSlotSave = selected.persistable && selected.mode in savedModeSet
                    HubListScreen(
                        title = selected.title,
                        subtitle = if (isFav) "已收藏 · 选择本局模式" else "选择本局模式",
                        edgeLabel = "返回",
                        onEdgeClick = ::navigateBack,
                    ) { spec ->
                        if (hasSlotSave) {
                            item(key = "resume-selected") {
                                HeroPrimaryButton(
                                    title = "继续上次对局",
                                    subtitle = "恢复该游戏独立存档",
                                    icon = "▶",
                                    spec = spec,
                                ) {
                                    enterGame(selected, asResume = true)
                                }
                            }
                        }
                        if (selected.mode == GameModes.BLOCK_DROP) {
                            item(key = "tetris-classic") {
                                if (hasSlotSave) {
                                    TonalActionButton(
                                        title = "经典新局",
                                        subtitle = "标准 7 种随机方块",
                                        icon = "▤",
                                        spec = spec,
                                    ) {
                                        prefs.edit().putBoolean(TetrisView.PREF_LAUNCH_TROLL, false).commit()
                                        singlePlayer = true
                                        enterGame(selected)
                                    }
                                } else {
                                    HeroPrimaryButton(
                                        title = "经典模式",
                                        subtitle = "标准 7 种随机方块",
                                        icon = "▤",
                                        spec = spec,
                                    ) {
                                        prefs.edit().putBoolean(TetrisView.PREF_LAUNCH_TROLL, false).commit()
                                        singlePlayer = true
                                        enterGame(selected)
                                    }
                                }
                            }
                            item(key = "tetris-troll") {
                                TonalActionButton(
                                    title = "恶搞版 · 自选方块",
                                    subtitle = "手动多选只刷哪些方块",
                                    icon = "▦",
                                    spec = spec,
                                    badgeColors = BadgeColors(
                                        MaterialTheme.colorScheme.tertiaryContainer,
                                        MaterialTheme.colorScheme.onTertiaryContainer,
                                    ),
                                ) {
                                    prefs.edit().putBoolean(TetrisView.PREF_LAUNCH_TROLL, true).commit()
                                    singlePlayer = true
                                    enterGame(selected)
                                }
                            }
                        } else {
                            item(key = "single") {
                                if (hasSlotSave) {
                                    TonalActionButton(
                                        title = "单人新局",
                                        subtitle = "与手表 AI 对战",
                                        icon = "AI",
                                        spec = spec,
                                    ) {
                                        if (selected.mode == GameModes.XIANGQI) {
                                            prefs.edit()
                                                .putBoolean(XiangqiView.PREF_LAUNCH_EMPEROR, false)
                                                .putInt(XiangqiView.PREF_LAUNCH_MODE, XiangqiEngine.RULE_STANDARD)
                                                .putInt(XiangqiView.PREF_LAUNCH_ENDGAME_IDX, -1)
                                                .apply()
                                        }
                                        singlePlayer = true
                                        enterGame(selected)
                                    }
                                } else {
                                    HeroPrimaryButton(
                                        title = "单人模式",
                                        subtitle = "与手表 AI 对战",
                                        icon = "AI",
                                        spec = spec,
                                    ) {
                                        if (selected.mode == GameModes.XIANGQI) {
                                            prefs.edit()
                                                .putBoolean(XiangqiView.PREF_LAUNCH_EMPEROR, false)
                                                .putInt(XiangqiView.PREF_LAUNCH_MODE, XiangqiEngine.RULE_STANDARD)
                                                .putInt(XiangqiView.PREF_LAUNCH_ENDGAME_IDX, -1)
                                                .apply()
                                        }
                                        singlePlayer = true
                                        enterGame(selected)
                                    }
                                }
                            }
                            item(key = "double") {
                                TonalActionButton(
                                    title = if (hasSlotSave) "双人新局" else "双人模式",
                                    subtitle = "同一块手表轮流 / 分区操作",
                                    icon = "2P",
                                    spec = spec,
                                    badgeColors = BadgeColors(
                                        MaterialTheme.colorScheme.secondaryContainer,
                                        MaterialTheme.colorScheme.onSecondaryContainer,
                                    ),
                                ) {
                                    if (selected.mode == GameModes.XIANGQI) {
                                        prefs.edit()
                                            .putBoolean(XiangqiView.PREF_LAUNCH_EMPEROR, false)
                                            .putInt(XiangqiView.PREF_LAUNCH_MODE, XiangqiEngine.RULE_STANDARD)
                                            .putInt(XiangqiView.PREF_LAUNCH_ENDGAME_IDX, -1)
                                            .apply()
                                    }
                                    singlePlayer = false
                                    enterGame(selected)
                                }
                            }
                            if (selected.mode == GameModes.XIANGQI) {
                                item(key = "xiangqi-endgames") {
                                    val cleared = remember(prefsRevision) { XiangqiEndgames.clearedCount(prefs) }
                                    TonalActionButton(
                                        title = "经典残局 · $cleared/${XiangqiEndgames.count()}",
                                        subtitle = "20 关古谱绝杀 · 碎片时间红先破局",
                                        icon = "局",
                                        spec = spec,
                                        badgeColors = BadgeColors(
                                            MaterialTheme.colorScheme.tertiaryContainer,
                                            MaterialTheme.colorScheme.onTertiaryContainer,
                                        ),
                                    ) {
                                        navigateTo(HubPage.XIANGQI_ENDGAMES)
                                    }
                                }
                                item(key = "xiangqi-emperor-2p") {
                                    TonalActionButton(
                                        title = "御驾亲征 · 双人",
                                        subtitle = "将帅出宫车炮斜走 · 无安全限制",
                                        icon = "帅",
                                        spec = spec,
                                        badgeColors = BadgeColors(
                                            MaterialTheme.colorScheme.tertiaryContainer,
                                            MaterialTheme.colorScheme.onTertiaryContainer,
                                        ),
                                    ) {
                                        prefs.edit()
                                            .putBoolean(XiangqiView.PREF_LAUNCH_EMPEROR, true)
                                            .putInt(XiangqiView.PREF_LAUNCH_MODE, XiangqiEngine.RULE_EMPEROR)
                                            .putInt(XiangqiView.PREF_LAUNCH_ENDGAME_IDX, -1)
                                            .apply()
                                        singlePlayer = false
                                        enterGame(selected)
                                    }
                                }
                                item(key = "xiangqi-emperor-ai") {
                                    TonalActionButton(
                                        title = "御驾亲征 · 单人",
                                        subtitle = "将帅出宫车炮斜走 · 对战 AI",
                                        icon = "将",
                                        spec = spec,
                                        badgeColors = BadgeColors(
                                            MaterialTheme.colorScheme.tertiaryContainer,
                                            MaterialTheme.colorScheme.onTertiaryContainer,
                                        ),
                                    ) {
                                        prefs.edit()
                                            .putBoolean(XiangqiView.PREF_LAUNCH_EMPEROR, true)
                                            .putInt(XiangqiView.PREF_LAUNCH_MODE, XiangqiEngine.RULE_EMPEROR)
                                            .putInt(XiangqiView.PREF_LAUNCH_ENDGAME_IDX, -1)
                                            .apply()
                                        singlePlayer = true
                                        enterGame(selected)
                                    }
                                }
                                item(key = "xiangqi-modern-2p") {
                                    TonalActionButton(
                                        title = "现代作战 · 双人",
                                        subtitle = "兵种合成 · 骑/伞/坦/导/机/特/雷",
                                        icon = "坦",
                                        spec = spec,
                                        badgeColors = BadgeColors(
                                            MaterialTheme.colorScheme.primaryContainer,
                                            MaterialTheme.colorScheme.onPrimaryContainer,
                                        ),
                                    ) {
                                        prefs.edit()
                                            .putBoolean(XiangqiView.PREF_LAUNCH_EMPEROR, false)
                                            .putInt(XiangqiView.PREF_LAUNCH_MODE, XiangqiEngine.RULE_MODERN)
                                            .putInt(XiangqiView.PREF_LAUNCH_ENDGAME_IDX, -1)
                                            .apply()
                                        singlePlayer = false
                                        enterGame(selected)
                                    }
                                }
                                item(key = "xiangqi-modern-ai") {
                                    TonalActionButton(
                                        title = "现代作战 · 单人",
                                        subtitle = "现代合成旅 · 对战 AI",
                                        icon = "伞",
                                        spec = spec,
                                        badgeColors = BadgeColors(
                                            MaterialTheme.colorScheme.primaryContainer,
                                            MaterialTheme.colorScheme.onPrimaryContainer,
                                        ),
                                    ) {
                                        prefs.edit()
                                            .putBoolean(XiangqiView.PREF_LAUNCH_EMPEROR, false)
                                            .putInt(XiangqiView.PREF_LAUNCH_MODE, XiangqiEngine.RULE_MODERN)
                                            .putInt(XiangqiView.PREF_LAUNCH_ENDGAME_IDX, -1)
                                            .apply()
                                        singlePlayer = true
                                        enterGame(selected)
                                    }
                                }
                                item(key = "xiangqi-jiang-2p") {
                                    TonalActionButton(
                                        title = "老蒋模式 · 双人",
                                        subtitle = "全现代开局 · 双蒋微操 · 禁飞禁打",
                                        icon = "蒋",
                                        spec = spec,
                                        badgeColors = BadgeColors(
                                            MaterialTheme.colorScheme.secondaryContainer,
                                            MaterialTheme.colorScheme.onSecondaryContainer,
                                        ),
                                    ) {
                                        prefs.edit()
                                            .putBoolean(XiangqiView.PREF_LAUNCH_EMPEROR, false)
                                            .putInt(XiangqiView.PREF_LAUNCH_MODE, XiangqiEngine.RULE_JIANG)
                                            .putInt(XiangqiView.PREF_LAUNCH_ENDGAME_IDX, -1)
                                            .apply()
                                        singlePlayer = false
                                        enterGame(selected)
                                    }
                                }
                                item(key = "xiangqi-jiang-ai") {
                                    TonalActionButton(
                                        title = "老蒋模式 · 单人",
                                        subtitle = "现代满编开局 · 对战微操 AI",
                                        icon = "蒋",
                                        spec = spec,
                                        badgeColors = BadgeColors(
                                            MaterialTheme.colorScheme.secondaryContainer,
                                            MaterialTheme.colorScheme.onSecondaryContainer,
                                        ),
                                    ) {
                                        prefs.edit()
                                            .putBoolean(XiangqiView.PREF_LAUNCH_EMPEROR, false)
                                            .putInt(XiangqiView.PREF_LAUNCH_MODE, XiangqiEngine.RULE_JIANG)
                                            .putInt(XiangqiView.PREF_LAUNCH_ENDGAME_IDX, -1)
                                            .apply()
                                        singlePlayer = true
                                        enterGame(selected)
                                    }
                                }
                            }
                        }
                        item(key = "favorite-mode") {
                            SettingSwitchItem(
                                title = "收藏此游戏",
                                subtitle = "常玩游戏会出现在首页收藏入口",
                                icon = "★",
                                checked = isFav,
                                spec = spec,
                            ) {
                                toggleFavorite(prefs, selected.mode)
                                refreshPrefs()
                            }
                        }
                    }
                }

                HubPage.GAME -> key("${selected.mode}-$singlePlayer-$resume") {
                    GameHost(
                        game = selected,
                        singlePlayer = singlePlayer,
                        resume = resume,
                        palette = gamePalette,
                        onExit = ::returnFromGame,
                        onGameViewChanged = onGameViewChanged,
                    )
                }

                HubPage.DAILY -> HubListScreen(
                    title = "每日一题",
                    subtitle = if (dailySummary.streakDays > 0) {
                        "今日 ${dailySummary.completedCount}/${dailySummary.tasks.size} · 连签 ${dailySummary.streakDays} 天"
                    } else {
                        "今日 ${dailySummary.completedCount}/${dailySummary.tasks.size} · 纯离线固定题"
                    },
                    edgeLabel = "返回",
                    onEdgeClick = ::navigateBack,
                ) { spec ->
                    items(items = dailySummary.tasks, key = { it.id }, contentType = { "daily" }) { task ->
                        val targetGame = remember(task.mode) { games.firstOrNull { it.mode == task.mode } }
                        TonalActionButton(
                            title = if (task.completed) "✓ ${task.title}" else task.title,
                            subtitle = if (task.completed) "今日已完成 · 可再次挑战" else task.subtitle,
                            icon = if (task.completed) "✓" else task.icon,
                            spec = spec,
                            badgeColors = if (task.completed) {
                                BadgeColors(
                                    MaterialTheme.colorScheme.tertiaryContainer,
                                    MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                            } else {
                                BadgeColors(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            },
                        ) {
                            if (targetGame != null) {
                                DailyChallenge.prepareLaunch(prefs, task)
                                if (task.mode == GameModes.XIANGQI) {
                                    prefs.edit()
                                        .putInt(XiangqiView.PREF_LAUNCH_ENDGAME_IDX, task.seedIndex)
                                        .putInt(XiangqiView.PREF_LAUNCH_MODE, XiangqiEngine.RULE_STANDARD)
                                        .apply()
                                }
                                enterGame(targetGame, asResume = false, forceSingle = true)
                            }
                        }
                    }
                }

                HubPage.ACHIEVEMENTS -> {
                    val badges = remember(prefsRevision) { evaluateAchievements(prefs) }
                    val unlocked = remember(badges) { badges.filter { it.unlocked } }
                    val locked = remember(badges) { badges.filterNot { it.unlocked } }
                    HubListScreen(
                        title = "成就徽章",
                        subtitle = "已解锁 ${unlocked.size} / ${badges.size}",
                        edgeLabel = "返回",
                        onEdgeClick = ::navigateBack,
                    ) { spec ->
                        if (unlocked.isNotEmpty()) {
                            item(key = "sec-unlocked") { SectionSubHeader("已解锁 (${unlocked.size})", spec) }
                            items(items = unlocked, key = { it.id }, contentType = { "badge" }) { b ->
                                InfoCard("${b.icon}  ${b.title} · 已达成", "${b.description}\n进度：${b.progressLabel}", spec)
                            }
                        }
                        if (locked.isNotEmpty()) {
                            item(key = "sec-locked") { SectionSubHeader("待解锁 (${locked.size})", spec) }
                            items(items = locked, key = { it.id }, contentType = { "badge" }) { b ->
                                InfoCard("${b.icon}  ${b.title}", "${b.description}\n进度：${b.progressLabel}", spec)
                            }
                        }
                    }
                }

                HubPage.XIANGQI_ENDGAMES -> {
                    val total = XiangqiEndgames.count()
                    val cleared = remember(prefsRevision) { XiangqiEndgames.clearedCount(prefs) }
                    val indices = remember { (0 until total).toList() }
                    val xqGame = remember { games.first { it.mode == GameModes.XIANGQI } }
                    HubListScreen(
                        title = "象棋经典残局",
                        subtitle = "已破 $cleared / $total 关 · 红先胜",
                        edgeLabel = "返回",
                        onEdgeClick = ::navigateBack,
                    ) { spec ->
                        items(items = indices, key = { "xq-eg-$it" }, contentType = { "endgame" }) { idx ->
                            val puzzle = remember(idx) { XiangqiEndgames.get(idx) }
                            val done = remember(prefsRevision, idx) { XiangqiEndgames.isCleared(prefs, idx) }
                            TonalActionButton(
                                title = if (done) "✓ ${idx + 1}. ${puzzle.name}" else "${idx + 1}. ${puzzle.name}",
                                subtitle = puzzle.hint,
                                icon = if (done) "✓" else "${idx + 1}",
                                spec = spec,
                                badgeColors = if (done) {
                                    BadgeColors(
                                        MaterialTheme.colorScheme.tertiaryContainer,
                                        MaterialTheme.colorScheme.onTertiaryContainer,
                                    )
                                } else {
                                    BadgeColors(
                                        MaterialTheme.colorScheme.primaryContainer,
                                        MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                },
                            ) {
                                prefs.edit()
                                    .putInt(XiangqiView.PREF_LAUNCH_ENDGAME_IDX, idx)
                                    .putInt(XiangqiView.PREF_LAUNCH_MODE, XiangqiEngine.RULE_STANDARD)
                                    .putBoolean(XiangqiView.PREF_LAUNCH_EMPEROR, false)
                                    .apply()
                                enterGame(xqGame, asResume = false, forceSingle = true)
                            }
                        }
                    }
                }

                HubPage.TOOLS -> HubListScreen(
                    title = "设置与关于",
                    subtitle = "统一偏好、战绩、成就和应用信息",
                    edgeLabel = "返回",
                    onEdgeClick = ::navigateBack,
                ) { spec ->
                    item(key = "settings") {
                        TonalActionButton("设置", "触觉、声音、表冠、AI 难度与性能", "⚙", spec) {
                            navigateTo(HubPage.SETTINGS)
                        }
                    }
                    item(key = "achievements") {
                        val badges = remember(prefsRevision) { evaluateAchievements(prefs) }
                        val unlockedCount = remember(badges) { badges.count { it.unlocked } }
                        TonalActionButton(
                            "成就徽章",
                            "已解锁 $unlockedCount / ${badges.size} 枚离线徽章",
                            "♛",
                            spec,
                            badgeColors = BadgeColors(
                                MaterialTheme.colorScheme.primaryContainer,
                                MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        ) { navigateTo(HubPage.ACHIEVEMENTS) }
                    }
                    item(key = "records") {
                        TonalActionButton(
                            "战绩记录",
                            "游玩时长、胜负、连胜与最佳成绩",
                            "★",
                            spec,
                            badgeColors = BadgeColors(
                                MaterialTheme.colorScheme.tertiaryContainer,
                                MaterialTheme.colorScheme.onTertiaryContainer,
                            ),
                        ) { navigateTo(HubPage.RECORDS) }
                    }
                    item(key = "support") {
                        TonalActionButton(
                            "支持作者",
                            "查看黑白君的微信赞赏码",
                            "♥",
                            spec,
                            badgeColors = BadgeColors(
                                MaterialTheme.colorScheme.secondaryContainer,
                                MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                        ) { navigateTo(HubPage.SUPPORT) }
                    }
                    item(key = "feedback") {
                        TonalActionButton("手机反馈", "在配对手机打开反馈主页", "↗", spec) {
                            val sent = PhoneLinkOpener(context).openOnPhone("https://www.coolapk.com/u/22532694")
                            Toast.makeText(
                                context,
                                if (sent) "已请求在手机打开" else "未能连接配对手机",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                    item(key = "licenses") {
                        TonalActionButton("开源声明", "第三方组件与开源协议", "§", spec) {
                            navigateTo(HubPage.LICENSES)
                        }
                    }
                    item(key = "about") {
                        TonalActionButton("关于", "v$versionName · ${games.size} 款游戏", "i", spec) {
                            navigateTo(HubPage.ABOUT)
                        }
                    }
                }

                HubPage.RECORDS -> {
                    val (summary, allSnapshots) = remember(prefsRevision) { buildRecordSnapshots(prefs) }
                    val played = remember(allSnapshots) {
                        allSnapshots.filter { it.plays > 0 }.sortedByDescending { it.plays }
                    }
                    val unplayed = remember(allSnapshots) { allSnapshots.filter { it.plays == 0 } }
                    HubListScreen(
                        title = "战绩记录",
                        subtitle = "按玩法显示有意义的统计",
                        edgeLabel = "返回",
                        onEdgeClick = ::navigateBack,
                    ) { spec ->
                        item(key = "stats-overview") { StatsOverviewCard(summary, spec) }
                        if (played.isNotEmpty()) {
                            item(key = "sec-played") { SectionSubHeader("已游玩 (${played.size})", spec) }
                            items(items = played, key = { it.game.mode }, contentType = { "record" }) { rec ->
                                InfoCard("${rec.game.icon}  ${rec.game.title}", rec.summary, spec)
                            }
                        }
                        if (unplayed.isNotEmpty()) {
                            item(key = "sec-unplayed") { SectionSubHeader("待探索 (${unplayed.size})", spec) }
                            items(items = unplayed, key = { it.game.mode }, contentType = { "record" }) { rec ->
                                InfoCard("${rec.game.icon}  ${rec.game.title}", rec.summary, spec)
                            }
                        }
                    }
                }

                HubPage.FAVORITES -> {
                    val list = remember(favorites) { games.filter { it.mode in favorites } }
                    HubListScreen(
                        title = "收藏",
                        subtitle = if (list.isEmpty()) "在分类页长按游戏卡片收藏" else "${list.size} 款 · 长按可取消",
                        edgeLabel = "返回",
                        onEdgeClick = ::navigateBack,
                    ) { spec ->
                        if (list.isEmpty()) {
                            item(key = "empty") { InfoCard("还没有收藏", "打开任意分类，长按游戏卡片即可加入收藏。", spec) }
                        }
                        items(items = list, key = { it.mode }, contentType = { "game" }) { game ->
                            GameCard(
                                game = game,
                                favorite = true,
                                spec = spec,
                                hasSave = game.mode in savedModeSet,
                                onClick = { openGame(game) },
                                onLongClick = {
                                    toggleFavorite(prefs, game.mode)
                                    refreshPrefs()
                                },
                            )
                        }
                    }
                }

                HubPage.RECENT -> HubListScreen(
                    title = "最近游戏",
                    subtitle = if (recentGames.isEmpty()) "还没有游玩记录" else "最近 ${recentGames.size} 款",
                    edgeLabel = "返回",
                    onEdgeClick = ::navigateBack,
                ) { spec ->
                    if (recentGames.isEmpty()) {
                        item(key = "empty-recent") { InfoCard("暂无记录", "开始任意一款游戏后会显示在这里。", spec) }
                    }
                    items(items = recentGames, key = { it.mode }, contentType = { "game" }) { game ->
                        GameCard(
                            game = game,
                            favorite = game.mode in favorites,
                            spec = spec,
                            hasSave = game.mode in savedModeSet,
                            onClick = { openGame(game) },
                            onLongClick = {
                                toggleFavorite(prefs, game.mode)
                                refreshPrefs()
                            },
                        )
                    }
                }

                HubPage.INDEX -> {
                    val list = remember { games.sortedBy { it.title } }
                    HubListScreen(
                        title = "查找游戏",
                        subtitle = "按名称浏览 · 无需小屏键盘",
                        edgeLabel = "返回",
                        onEdgeClick = ::navigateBack,
                    ) { spec ->
                        items(items = list, key = { it.mode }, contentType = { "game" }) { game ->
                            GameCard(
                                game = game,
                                favorite = game.mode in favorites,
                                spec = spec,
                                hasSave = game.mode in savedModeSet,
                                onClick = { openGame(game) },
                                onLongClick = {
                                    toggleFavorite(prefs, game.mode)
                                    refreshPrefs()
                                },
                            )
                        }
                    }
                }

                HubPage.SETTINGS -> {
                    val dynamicOn = remember(prefsRevision) { AppSettings.dynamicColor(prefs) }
                    val hapticsOn = remember(prefsRevision) { AppSettings.haptics(prefs) }
                    val soundOn = remember(prefsRevision) { AppSettings.sound(prefs) }
                    val animOn = remember(prefsRevision) { AppSettings.animations(prefs) }
                    val leftHanded = remember(prefsRevision) { AppSettings.leftHanded(prefs) }
                    val confirmMove = remember(prefsRevision) { AppSettings.moveConfirm(prefs) }
                    val perf = remember(prefsRevision) { AppSettings.performance(prefs) }
                    val perfLabel = when (perf) {
                        "smooth" -> "流畅"
                        "saver" -> "省电"
                        else -> "平衡"
                    }
                    val rotarySens = remember(prefsRevision) { AppSettings.rotarySensitivity(prefs) }
                    val rotaryLabel = when (rotarySens) {
                        "low" -> "低"
                        "high" -> "高"
                        else -> "标准"
                    }
                    val aiDiff = remember(prefsRevision) { AppSettings.aiDifficultyKey(prefs) }
                    val aiLabel = when (aiDiff) {
                        "easy" -> "简单"
                        "master" -> "大师"
                        else -> "标准"
                    }
                    var confirmClearSavesUntil by remember { mutableLongStateOf(0L) }
                    var confirmResetStatsUntil by remember { mutableLongStateOf(0L) }

                    HubListScreen(
                        title = "设置",
                        subtitle = "所有实时游戏统一读取",
                        edgeLabel = "返回",
                        onEdgeClick = ::navigateBack,
                    ) { spec ->
                        item(key = "sec-visual") { SectionSubHeader("外观与反馈", spec) }

                        item(key = "dynamic") {
                            SettingSwitchItem(
                                title = "动态配色",
                                subtitle = "跟随手表系统 Material 3 配色",
                                icon = "◐",
                                checked = dynamicOn,
                                spec = spec,
                            ) { enabled ->
                                prefs.edit().putBoolean(AppSettings.KEY_DYNAMIC_COLOR, enabled).apply()
                                refreshPrefs()
                                onThemeSettingChanged()
                            }
                        }
                        item(key = "haptics") {
                            SettingSwitchItem(
                                title = "触觉反馈",
                                subtitle = "点击、得分、碰撞与表冠刻度震动",
                                icon = "〰",
                                checked = hapticsOn,
                                spec = spec,
                            ) { enabled ->
                                prefs.edit().putBoolean(AppSettings.KEY_HAPTICS, enabled).apply()
                                refreshPrefs()
                            }
                        }
                        item(key = "sound") {
                            SettingSwitchItem(
                                title = "声音提示",
                                subtitle = "默认静音，开启后仅播放短提示音",
                                icon = "♪",
                                checked = soundOn,
                                spec = spec,
                            ) { enabled ->
                                prefs.edit().putBoolean(AppSettings.KEY_SOUND, enabled).apply()
                                if (!enabled) SoundManager.release()
                                refreshPrefs()
                            }
                        }
                        item(key = "animations") {
                            SettingSwitchItem(
                                title = "动画效果",
                                subtitle = "Expressive 弹性动效、落子与结算过渡",
                                icon = "✦",
                                checked = animOn,
                                spec = spec,
                            ) { enabled ->
                                prefs.edit().putBoolean(AppSettings.KEY_ANIMATIONS, enabled).apply()
                                refreshPrefs()
                                onThemeSettingChanged()
                            }
                        }

                        item(key = "sec-control") { SectionSubHeader("操控、AI 与性能", spec) }

                        item(key = "rotary-sens") {
                            TonalActionButton(
                                title = "表冠灵敏度 · $rotaryLabel",
                                subtitle = "适配不同手表的物理表冠阻尼手感",
                                icon = "◎",
                                spec = spec,
                                badgeColors = BadgeColors(
                                    MaterialTheme.colorScheme.secondaryContainer,
                                    MaterialTheme.colorScheme.onSecondaryContainer,
                                ),
                            ) {
                                val next = when (rotarySens) {
                                    "normal" -> "high"
                                    "high" -> "low"
                                    else -> "normal"
                                }
                                prefs.edit().putString(AppSettings.KEY_ROTARY_SENSITIVITY, next).apply()
                                refreshPrefs()
                            }
                        }
                        item(key = "ai-diff") {
                            TonalActionButton(
                                title = "棋类 AI 难度 · $aiLabel",
                                subtitle = "作用于中国象棋、国际象棋（大师启用多层搜索）",
                                icon = "♟",
                                spec = spec,
                                badgeColors = BadgeColors(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    MaterialTheme.colorScheme.onPrimaryContainer,
                                ),
                            ) {
                                val next = when (aiDiff) {
                                    "normal" -> "master"
                                    "master" -> "easy"
                                    else -> "normal"
                                }
                                prefs.edit().putString(AppSettings.KEY_AI_DIFFICULTY, next).apply()
                                refreshPrefs()
                            }
                        }
                        item(key = "hand") {
                            SettingSwitchItem(
                                title = "左手模式",
                                subtitle = if (leftHanded) "已交换到左手顺手一侧" else "默认右手布局",
                                icon = "↔",
                                checked = leftHanded,
                                spec = spec,
                            ) { enabled ->
                                prefs.edit().putBoolean(AppSettings.KEY_LEFT_HANDED, enabled).apply()
                                refreshPrefs()
                            }
                        }
                        item(key = "confirm-move") {
                            SettingSwitchItem(
                                title = "棋类落子确认",
                                subtitle = "象棋、五子棋、黑白棋、四子棋先预览再确认",
                                icon = "✓",
                                checked = confirmMove,
                                spec = spec,
                            ) { enabled ->
                                prefs.edit().putBoolean(AppSettings.KEY_MOVE_CONFIRM, enabled).apply()
                                refreshPrefs()
                            }
                        }
                        item(key = "perf") {
                            TonalActionButton(
                                title = "性能模式 · $perfLabel",
                                subtitle = "流畅跟随刷新 · 平衡 40fps 降负载 · 省电 25fps",
                                icon = "⚡",
                                spec = spec,
                                badgeColors = BadgeColors(
                                    MaterialTheme.colorScheme.tertiaryContainer,
                                    MaterialTheme.colorScheme.onTertiaryContainer,
                                ),
                            ) {
                                val next = when (perf) {
                                    "balanced" -> "smooth"
                                    "smooth" -> "saver"
                                    else -> "balanced"
                                }
                                prefs.edit().putString(AppSettings.KEY_PERFORMANCE, next).apply()
                                refreshPrefs()
                                onThemeSettingChanged()
                            }
                        }

                        item(key = "sec-data") { SectionSubHeader("数据管理", spec) }

                        item(key = "clear-saves") {
                            val armed = SystemClock.elapsedRealtime() <= confirmClearSavesUntil
                            TonalActionButton(
                                title = if (armed) "再次点击确认清空存档" else "清空全部游戏存档",
                                subtitle = "仅清除所有自动与手动存档槽，不影响战绩",
                                icon = "⌫",
                                spec = spec,
                                badgeColors = BadgeColors(
                                    MaterialTheme.colorScheme.errorContainer,
                                    MaterialTheme.colorScheme.onErrorContainer,
                                ),
                            ) {
                                val now = SystemClock.elapsedRealtime()
                                if (now <= confirmClearSavesUntil) {
                                    clearAllSaves(prefs)
                                    confirmClearSavesUntil = 0L
                                    refreshPrefs()
                                    Toast.makeText(context, "已清空全部存档", Toast.LENGTH_SHORT).show()
                                } else {
                                    confirmClearSavesUntil = now + 2_500L
                                    Toast.makeText(context, "再点一次确认清空存档", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                        item(key = "reset-stats") {
                            val armed = SystemClock.elapsedRealtime() <= confirmResetStatsUntil
                            TonalActionButton(
                                title = if (armed) "再次点击确认重置战绩" else "重置战绩与每日进度",
                                subtitle = "清除胜负记录、每日连签与残局通关标记",
                                icon = "↺",
                                spec = spec,
                                badgeColors = BadgeColors(
                                    MaterialTheme.colorScheme.errorContainer,
                                    MaterialTheme.colorScheme.onErrorContainer,
                                ),
                            ) {
                                val now = SystemClock.elapsedRealtime()
                                if (now <= confirmResetStatsUntil) {
                                    resetAllStats(prefs)
                                    confirmResetStatsUntil = 0L
                                    refreshPrefs()
                                    Toast.makeText(context, "已重置战绩与进度", Toast.LENGTH_SHORT).show()
                                } else {
                                    confirmResetStatsUntil = now + 2_500L
                                    Toast.makeText(context, "再点一次确认重置战绩", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                }

                HubPage.SUPPORT -> {
                    val isSupporter = remember(prefsRevision) { prefs.getBoolean("supporter_badge_v1", false) }
                    HubListScreen(
                        title = "支持作者",
                        subtitle = "独立开发 · 零广告纯离线",
                        edgeLabel = "返回",
                        onEdgeClick = ::navigateBack,
                    ) { spec ->
                        item(key = "qr") { SupportAuthorCard(spec) }
                        item(key = "support-note") {
                            InfoCard(
                                "来自黑白君的感谢",
                                "腕上小游戏已更新至 ${games.size} 款玩法，全部永久免费、无广告。个人利用业余时间持续维护与适配小米/OPPO/华为/Wear OS 手表，你的每一份赞助都将直接用于设备测试与新玩法开发。",
                                spec,
                            )
                        }
                        item(key = "supporter-badge") {
                            SettingSwitchItem(
                                title = "点亮赞助者星标",
                                subtitle = if (isSupporter) "已在首页展示 ★ 感谢徽章" else "赞助后可点亮首页专属星标（凭心自愿）",
                                icon = "★",
                                checked = isSupporter,
                                spec = spec,
                            ) { checked ->
                                prefs.edit().putBoolean("supporter_badge_v1", checked).commit()
                                refreshPrefs()
                                if (checked) {
                                    Toast.makeText(context, "非常感谢你的赞助与支持！", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                }

                HubPage.ABOUT -> HubListScreen(
                    title = "关于",
                    subtitle = "腕上小游戏 · v$versionName",
                    edgeLabel = "返回",
                    onEdgeClick = ::navigateBack,
                ) { spec ->
                    item(key = "m3") {
                        InfoCard(
                            "Material 3 Expressive",
                            "采用 Wear Compose M3E 动态配色、弹性 MotionScheme、TransformingLazyColumn、SwitchButton 与 EdgeButton，游戏内外配色全量同步。",
                            spec,
                        )
                    }
                    item(key = "rotary") {
                        InfoCard(
                            "表冠旋转与智能暂停",
                            "俄罗斯方块、贪吃蛇、乒乓、砖块、弹球、闪避、四子棋、数独及可缩放棋盘均支持表冠操作；实时动作游戏熄屏/失焦自动暂停。",
                            spec,
                        )
                    }
                    item(key = "saves") {
                        InfoCard(
                            "自动 + 手动多槽存档",
                            "每款可存档游戏拥有自动存档槽 + 2 个手动存档槽，同步落盘防丢档，菜单内随时存/读。",
                            spec,
                        )
                    }
                    item(key = "perf") {
                        InfoCard(
                            "性能策略",
                            "仅实时游戏保持常亮，棋类与益智游戏自动息屏省电；绘制路径零帧内对象分配；Release 启用 R8、资源压缩与 Baseline Profile。",
                            spec,
                        )
                    }
                    item(key = "games") {
                        InfoCard("${games.size} 款游戏", "涵盖棋盘对战、益智解谜、街机经典与轻松挑战，全程离线可玩。", spec)
                    }
                    item(key = "about-licenses") {
                        TonalActionButton("第三方开源声明", "查看所有依赖组件与 LICENSE", "§", spec) {
                            navigateTo(HubPage.LICENSES)
                        }
                    }
                }

                HubPage.LICENSES -> HubListScreen(
                    title = "第三方开源声明",
                    subtitle = "感谢以下开源项目与组件",
                    edgeLabel = "返回",
                    onEdgeClick = ::navigateBack,
                ) { spec ->
                    item(key = "lic-cnwearoverlay") {
                        InfoCard(
                            "CN Wear Overlay (v1.3.1)",
                            "作者：Star-ZER0 · 修复小米/OPPO/华为手表缺失 Google Wear SDK 类导致的闪退，并补全表冠触觉与动态配色异常回退。\n协议：Apache License 2.0 (with LLVM Exceptions)",
                            spec,
                        )
                    }
                    item(key = "lic-chesslib") {
                        InfoCard(
                            "chesslib (v1.3.4)",
                            "作者：Ben-Hur Carlos Vieira Langoni Junior · 用于国际象棋完整走法与规则校验。\n协议：Apache License 2.0",
                            spec,
                        )
                    }
                    item(key = "lic-androidx") {
                        InfoCard(
                            "AndroidX / Jetpack & Wear Compose",
                            "包含 Wear Compose Material 3、Foundation、Activity Compose、Wear Remote Interactions 与 ProfileInstaller。\n协议：Apache License 2.0",
                            spec,
                        )
                    }
                    item(key = "lic-2048") {
                        InfoCard(
                            "2048 (视觉与动效参考)",
                            "作者：Gabriele Cirulli · 2048 配色、方格动画与计分视觉参考。\n协议：MIT License",
                            spec,
                        )
                    }
                    item(key = "lic-junit") {
                        InfoCard(
                            "JUnit 4 (v4.13.2 · 测试)",
                            "用于本地引擎单元测试校验。\n协议：Eclipse Public License 1.0",
                            spec,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GameHost(
    game: GameDef,
    singlePlayer: Boolean,
    resume: Boolean,
    palette: GameThemePalette,
    onExit: () -> Unit,
    onGameViewChanged: (View?) -> Unit,
) {
    val viewRef = remember { AtomicReference<BaseGameView?>(null) }
    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                fun attach(view: BaseGameView): BaseGameView {
                    view.keepScreenOn = view.keepsScreenOn()
                    view.setPersistable(game.persistable)
                    view.setGameAccessibilityTitle(game.title)
                    view.applyThemePalette(
                        palette.background,
                        palette.surface,
                        palette.surfaceHigh,
                        palette.primary,
                        palette.secondary,
                        palette.onSurface,
                        palette.onSurfaceVariant,
                        palette.dangerContainer,
                        palette.onDangerContainer,
                    )
                    viewRef.set(view)
                    view.setHostListener(object : BaseGameView.HostListener {
                        override fun onExitToHub() = onExit()
                    })
                    onGameViewChanged(view)
                    view.post {
                        if (resume) view.resumeSavedGameExternal(game.mode, singlePlayer)
                        else view.openGame(game.mode, singlePlayer)
                        view.keepScreenOn = view.keepsScreenOn()
                    }
                    return view
                }
                attach(GameViewRegistry.create(context, game.mode))
            },
            update = { view ->
                view.applyThemePalette(
                    palette.background,
                    palette.surface,
                    palette.surfaceHigh,
                    palette.primary,
                    palette.secondary,
                    palette.onSurface,
                    palette.onSurfaceVariant,
                    palette.dangerContainer,
                    palette.onDangerContainer,
                )
            },
        )
    }
    DisposableEffect(Unit) {
        onDispose {
            viewRef.get()?.let { view ->
                view.persistCurrentState()
                view.keepScreenOn = false
            }
            viewRef.set(null)
            onGameViewChanged(null)
        }
    }
}
