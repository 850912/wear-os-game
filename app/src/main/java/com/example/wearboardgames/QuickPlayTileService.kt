package com.example.wearboardgames

import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.DimensionBuilders.wrap
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit

/**
 * Lightweight Wear OS Quick-Play Tile ("腕上小游戏").
 * Lets players swipe right from the watch face to immediately resume their latest saved game,
 * jump into today's Daily Challenge, or shuffle into a random offline game.
 */
class QuickPlayTileService : TileService() {

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        val prefs = AppSettings.prefs(applicationContext)
        val savedIds = GameSaveManager.savedGameIds(prefs)
        val latestGame = savedIds.firstOrNull()?.let { id -> games.firstOrNull { it.mode == id } }
        val daily = DailyChallenge.buildSummary(prefs)

        val primaryLabel = latestGame?.let { "▶ 继续 · ${it.title}" } ?: "☀ 每日一题 (${daily.completedCount}/${daily.tasks.size})"
        val primaryAction = latestGame?.let { MainActivity.TILE_ACTION_RESUME } ?: MainActivity.TILE_ACTION_DAILY
        val subtitleText = if (daily.streakDays > 0) {
            "今日 ${daily.completedCount}/${daily.tasks.size} · 连签 ${daily.streakDays} 天"
        } else {
            "${games.size} 款离线游戏 · 今日 ${daily.completedCount}/${daily.tasks.size}"
        }

        val root = LayoutElementBuilders.Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setBackground(
                        ModifiersBuilders.Background.Builder()
                            .setColor(argb(0xFF000000.toInt()))
                            .build(),
                    )
                    .setPadding(
                        ModifiersBuilders.Padding.Builder()
                            .setStart(dp(16f))
                            .setEnd(dp(16f))
                            .setTop(dp(14f))
                            .setBottom(dp(14f))
                            .build(),
                    )
                    .build(),
            )
            .addContent(
                LayoutElementBuilders.Column.Builder()
                    .setWidth(expand())
                    .setHeight(wrap())
                    .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                    .addContent(
                        LayoutElementBuilders.Text.Builder()
                            .setText("腕上小游戏")
                            .setFontStyle(
                                LayoutElementBuilders.FontStyle.Builder()
                                    .setSize(sp(15f))
                                    .setWeight(LayoutElementBuilders.FONT_WEIGHT_BOLD)
                                    .setColor(argb(0xFFF4F7FB.toInt()))
                                    .build(),
                            )
                            .setMaxLines(1)
                            .build(),
                    )
                    .addContent(LayoutElementBuilders.Spacer.Builder().setHeight(dp(3f)).build())
                    .addContent(
                        LayoutElementBuilders.Text.Builder()
                            .setText(subtitleText)
                            .setFontStyle(
                                LayoutElementBuilders.FontStyle.Builder()
                                    .setSize(sp(11f))
                                    .setColor(argb(0xFFB3BDCC.toInt()))
                                    .build(),
                            )
                            .setMaxLines(1)
                            .build(),
                    )
                    .addContent(LayoutElementBuilders.Spacer.Builder().setHeight(dp(10f)).build())
                    .addContent(
                        tilePillButton(
                            label = primaryLabel,
                            bgColor = 0xFF8CD3FF.toInt(),
                            textColor = 0xFF00253A.toInt(),
                            actionValue = primaryAction,
                            fullWidth = true,
                        ),
                    )
                    .addContent(LayoutElementBuilders.Spacer.Builder().setHeight(dp(8f)).build())
                    .addContent(
                        LayoutElementBuilders.Row.Builder()
                            .setWidth(wrap())
                            .setHeight(wrap())
                            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
                            .addContent(
                                tilePillButton(
                                    label = "☀ 每日",
                                    bgColor = 0xFF134532.toInt(),
                                    textColor = 0xFFC7FCE2.toInt(),
                                    actionValue = MainActivity.TILE_ACTION_DAILY,
                                    fullWidth = false,
                                ),
                            )
                            .addContent(LayoutElementBuilders.Spacer.Builder().setWidth(dp(8f)).build())
                            .addContent(
                                tilePillButton(
                                    label = "🎲 随机",
                                    bgColor = 0xFF3C2760.toInt(),
                                    textColor = 0xFFF0E0FF.toInt(),
                                    actionValue = MainActivity.TILE_ACTION_SHUFFLE,
                                    fullWidth = false,
                                ),
                            )
                            .build(),
                    )
                    .build(),
            )
            .build()

        val tile = TileBuilders.Tile.Builder()
            .setResourcesVersion(RESOURCES_VERSION)
            .setFreshnessIntervalMillis(15 * 60 * 1000L)
            .setTileTimeline(
                TimelineBuilders.Timeline.Builder()
                    .addTimelineEntry(
                        TimelineBuilders.TimelineEntry.Builder()
                            .setLayout(LayoutElementBuilders.Layout.Builder().setRoot(root).build())
                            .build(),
                    )
                    .build(),
            )
            .build()

        return ImmediateValueFuture(tile)
    }

    override fun onTileResourcesRequest(
        requestParams: RequestBuilders.ResourcesRequest,
    ): ListenableFuture<ResourceBuilders.Resources> {
        val resources = ResourceBuilders.Resources.Builder()
            .setVersion(RESOURCES_VERSION)
            .build()
        return ImmediateValueFuture(resources)
    }

    private fun tilePillButton(
        label: String,
        bgColor: Int,
        textColor: Int,
        actionValue: String,
        fullWidth: Boolean,
    ): LayoutElementBuilders.Box {
        val launchAction = ActionBuilders.LaunchAction.Builder()
            .setAndroidActivity(
                ActionBuilders.AndroidActivity.Builder()
                    .setPackageName(packageName)
                    .setClassName(MainActivity::class.java.name)
                    .addKeyToExtraMapping(
                        MainActivity.EXTRA_TILE_ACTION,
                        ActionBuilders.AndroidStringExtra.Builder().setValue(actionValue).build(),
                    )
                    .build(),
            )
            .build()

        return LayoutElementBuilders.Box.Builder()
            .setWidth(if (fullWidth) expand() else wrap())
            .setHeight(wrap())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setClickable(
                        ModifiersBuilders.Clickable.Builder()
                            .setId("tile_$actionValue")
                            .setOnClick(launchAction)
                            .build(),
                    )
                    .setBackground(
                        ModifiersBuilders.Background.Builder()
                            .setColor(argb(bgColor))
                            .setCorner(ModifiersBuilders.Corner.Builder().setRadius(dp(18f)).build())
                            .build(),
                    )
                    .setPadding(
                        ModifiersBuilders.Padding.Builder()
                            .setStart(dp(12f))
                            .setEnd(dp(12f))
                            .setTop(dp(8f))
                            .setBottom(dp(8f))
                            .build(),
                    )
                    .build(),
            )
            .addContent(
                LayoutElementBuilders.Text.Builder()
                    .setText(label)
                    .setFontStyle(
                        LayoutElementBuilders.FontStyle.Builder()
                            .setSize(sp(12.5f))
                            .setWeight(LayoutElementBuilders.FONT_WEIGHT_BOLD)
                            .setColor(argb(textColor))
                            .build(),
                    )
                    .setMaxLines(1)
                    .build(),
            )
            .build()
    }

    private class ImmediateValueFuture<T>(private val value: T) : ListenableFuture<T> {
        override fun addListener(listener: Runnable, executor: Executor) = executor.execute(listener)
        override fun cancel(mayInterruptIfRunning: Boolean): Boolean = false
        override fun isCancelled(): Boolean = false
        override fun isDone(): Boolean = true
        override fun get(): T = value
        override fun get(timeout: Long, unit: TimeUnit): T = value
    }

    companion object {
        private const val RESOURCES_VERSION = "1"
    }
}
