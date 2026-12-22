package com.example.wearboardgames

import android.os.SystemClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnDefaults
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnItemScope
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ListHeaderDefaults
import androidx.wear.compose.material3.ListSubHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.SwitchButtonDefaults
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight

private val SquircleShape: Shape = RoundedCornerShape(13.dp)
private val PillShape: Shape = RoundedCornerShape(50)

@Composable
internal fun HubListScreen(
    title: String,
    subtitle: String,
    edgeLabel: String? = null,
    onEdgeClick: (() -> Unit)? = null,
    content: TransformingLazyColumnScope.(TransformationSpec) -> Unit,
) {
    val state = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    val isRound = LocalConfiguration.current.isScreenRound
    val glowPrimary = MaterialTheme.colorScheme.primary
    val glowSecondary = MaterialTheme.colorScheme.secondary

    @Composable
    fun ListBody(scaffoldPadding: PaddingValues) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .drawBehind {
                    // Soft OLED-safe atmospheric top radial glow preserving pure-black circular perimeter
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                glowPrimary.copy(alpha = 0.16f),
                                glowSecondary.copy(alpha = 0.06f),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.12f),
                            radius = size.minDimension * 0.72f,
                        ),
                    )
                },
        ) {
            TransformingLazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = state,
                flingBehavior = TransformingLazyColumnDefaults.snapFlingBehavior(state),
                rotaryScrollableBehavior = RotaryScrollableDefaults.snapBehavior(state),
                contentPadding = PaddingValues(
                    start = if (isRound) 20.dp else 10.dp,
                    end = if (isRound) 20.dp else 10.dp,
                    top = maxOf(scaffoldPadding.calculateTopPadding(), if (isRound) 14.dp else 8.dp),
                    bottom = maxOf(scaffoldPadding.calculateBottomPadding(), if (isRound) 16.dp else 10.dp),
                ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item(key = "header-$title") {
                    ListHeader(
                        modifier = Modifier
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(
                                ListHeaderDefaults.minimumTopListContentPadding,
                                ListHeaderDefaults.minimumBottomListContentPadding,
                            )
                            .fillMaxWidth(),
                        transformation = SurfaceTransformation(transformationSpec),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (subtitle.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .clip(PillShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f))
                                        .border(
                                            width = 0.75.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                            shape = PillShape,
                                        )
                                        .padding(horizontal = 9.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
                content(transformationSpec)
            }
        }
    }

    if (edgeLabel != null && onEdgeClick != null) {
        ScreenScaffold(
            scrollState = state,
            edgeButton = {
                EdgeButton(
                    onClick = onEdgeClick,
                    buttonSize = EdgeButtonSize.Small,
                    colors = ButtonDefaults.filledTonalButtonColors(),
                ) {
                    Text(edgeLabel, maxLines = 1)
                }
            },
        ) { padding -> ListBody(padding) }
    } else {
        ScreenScaffold(scrollState = state) { padding -> ListBody(padding) }
    }
}

@Composable
internal fun TransformingLazyColumnItemScope.SectionSubHeader(
    text: String,
    spec: TransformationSpec,
) {
    ListSubHeader(
        modifier = Modifier
            .transformedHeight(this, spec)
            .fillMaxWidth(),
        transformation = SurfaceTransformation(spec),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun TransformingLazyColumnItemScope.HeroPrimaryButton(
    title: String,
    subtitle: String,
    icon: String,
    spec: TransformationSpec,
    onClick: () -> Unit,
) {
    var lastClickAt by remember { mutableLongStateOf(0L) }
    Button(
        onClick = {
            val now = SystemClock.elapsedRealtime()
            if (now - lastClickAt > 280L) {
                lastClickAt = now
                onClick()
            }
        },
        modifier = Modifier
            .transformedHeight(this, spec)
            .fillMaxWidth(),
        transformation = SurfaceTransformation(spec),
        colors = ButtonDefaults.buttonColors(),
        icon = {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.18f))
                    .border(1.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = icon,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        },
        label = {
            Text(
                text = title,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        secondaryLabel = if (subtitle.isNotBlank()) {
            {
                Text(
                    text = subtitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            null
        },
    )
}

@Composable
internal fun TransformingLazyColumnItemScope.TonalActionButton(
    title: String,
    subtitle: String,
    icon: String,
    spec: TransformationSpec,
    badgeColors: BadgeColors = BadgeColors(
        MaterialTheme.colorScheme.primaryContainer,
        MaterialTheme.colorScheme.onPrimaryContainer,
        MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
    ),
    onClick: () -> Unit,
) {
    var lastClickAt by remember { mutableLongStateOf(0L) }
    FilledTonalButton(
        onClick = {
            val now = SystemClock.elapsedRealtime()
            if (now - lastClickAt > 280L) {
                lastClickAt = now
                onClick()
            }
        },
        modifier = Modifier
            .transformedHeight(this, spec)
            .fillMaxWidth(),
        transformation = SurfaceTransformation(spec),
        icon = {
            IconBadge(icon = icon, badgeColors = badgeColors, shape = SquircleShape, sizeDp = 30)
        },
        label = {
            Text(
                text = title,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        secondaryLabel = if (subtitle.isNotBlank()) {
            {
                Text(
                    text = subtitle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            null
        },
    )
}

@Composable
internal fun TransformingLazyColumnItemScope.SettingSwitchItem(
    title: String,
    subtitle: String,
    icon: String,
    checked: Boolean,
    spec: TransformationSpec,
    onCheckedChange: (Boolean) -> Unit,
) {
    SwitchButton(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = Modifier
            .transformedHeight(this, spec)
            .fillMaxWidth(),
        transformation = SurfaceTransformation(spec),
        colors = SwitchButtonDefaults.switchButtonColors(),
        icon = {
            Text(
                text = icon,
                style = MaterialTheme.typography.titleSmall,
            )
        },
        label = {
            Text(
                text = title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        secondaryLabel = if (subtitle.isNotBlank()) {
            {
                Text(
                    text = subtitle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            null
        },
    )
}

@Composable
internal fun TransformingLazyColumnItemScope.ExpressiveCard(
    title: String,
    subtitle: String,
    icon: String,
    spec: TransformationSpec,
    badgeColors: BadgeColors = BadgeColors(
        MaterialTheme.colorScheme.primaryContainer,
        MaterialTheme.colorScheme.onPrimaryContainer,
        MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
    ),
    badgeShape: Shape = SquircleShape,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    onClick: () -> Unit,
) {
    var lastClickAt by remember { mutableLongStateOf(0L) }
    Card(
        onClick = {
            val now = SystemClock.elapsedRealtime()
            if (now - lastClickAt > 280L) {
                lastClickAt = now
                onClick()
            }
        },
        modifier = Modifier
            .transformedHeight(this, spec)
            .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding)
            .fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        transformation = SurfaceTransformation(spec),
    ) {
        CardContents(
            title = title,
            subtitle = subtitle,
            icon = icon,
            badgeColors = badgeColors,
            badgeShape = badgeShape,
        )
    }
}

@Composable
internal fun TransformingLazyColumnItemScope.GameCard(
    game: GameDef,
    favorite: Boolean,
    spec: TransformationSpec,
    hasSave: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    var lastClickAt by remember { mutableLongStateOf(0L) }
    val badge = categoryBadgeColors(game.category)
    Card(
        onClick = {
            val now = SystemClock.elapsedRealtime()
            if (now - lastClickAt > 280L) {
                lastClickAt = now
                onClick()
            }
        },
        onLongClick = onLongClick,
        onLongClickLabel = "收藏或取消收藏",
        modifier = Modifier
            .transformedHeight(this, spec)
            .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding)
            .fillMaxWidth(),
        transformation = SurfaceTransformation(spec),
    ) {
        val pillText = when {
            hasSave -> "存档"
            game.isNew -> "NEW"
            favorite -> "★"
            else -> null
        }
        val pillContainer = when {
            hasSave -> MaterialTheme.colorScheme.primaryContainer
            game.isNew -> MaterialTheme.colorScheme.tertiaryContainer
            else -> MaterialTheme.colorScheme.secondaryContainer
        }
        val pillContent = when {
            hasSave -> MaterialTheme.colorScheme.onPrimaryContainer
            game.isNew -> MaterialTheme.colorScheme.onTertiaryContainer
            else -> MaterialTheme.colorScheme.onSecondaryContainer
        }
        CardContents(
            title = if (favorite && pillText != "★") "★ ${game.title}" else game.title,
            subtitle = game.subtitle,
            icon = game.icon,
            badgeColors = badge,
            badgeShape = SquircleShape,
            statusPill = pillText,
            statusPillContainer = pillContainer,
            statusPillContent = pillContent,
        )
    }
}

@Composable
private fun IconBadge(
    icon: String,
    badgeColors: BadgeColors,
    shape: Shape,
    sizeDp: Int,
) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(badgeColors.accentEnd, badgeColors.container),
                ),
            )
            .border(
                width = 0.85.dp,
                color = badgeColors.content.copy(alpha = 0.24f),
                shape = shape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = icon,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = badgeColors.content,
            maxLines = 1,
        )
    }
}

@Composable
private fun CardContents(
    title: String,
    subtitle: String,
    icon: String,
    badgeColors: BadgeColors,
    badgeShape: Shape,
    statusPill: String? = null,
    statusPillContainer: Color = Color.Transparent,
    statusPillContent: Color = Color.Transparent,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon = icon, badgeColors = badgeColors, shape = badgeShape, sizeDp = 36)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (statusPill != null) {
                    Box(
                        modifier = Modifier
                            .clip(PillShape)
                            .background(statusPillContainer)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = statusPill,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = statusPillContent,
                            maxLines = 1,
                        )
                    }
                }
            }
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun TransformingLazyColumnItemScope.StatsOverviewCard(
    summary: OverallStatsSummary,
    spec: TransformationSpec,
) {
    val cs = MaterialTheme.colorScheme
    Card(
        modifier = Modifier
            .transformedHeight(this, spec)
            .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding)
            .fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = cs.primaryContainer,
            contentColor = cs.onPrimaryContainer,
        ),
        transformation = SurfaceTransformation(spec),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatMetricPill("${summary.playedGameCount}/${games.size}", "已探索")
                StatMetricPill("${summary.totalPlays}", "总局数")
                StatMetricPill("${summary.totalWins}", "胜/完成")
            }
            Text(
                text = buildString {
                    append("累计时长 ${formatDuration(summary.totalTimeMs)}")
                    summary.favoriteGameTitle?.let { append(" · 最常玩 $it") }
                },
                style = MaterialTheme.typography.labelSmall,
                color = cs.onPrimaryContainer.copy(alpha = 0.84f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun StatMetricPill(value: String, label: String) {
    val cs = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = cs.onPrimaryContainer,
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = cs.onPrimaryContainer.copy(alpha = 0.72f),
            maxLines = 1,
        )
    }
}

@Composable
internal fun TransformingLazyColumnItemScope.InfoCard(
    title: String,
    body: String,
    spec: TransformationSpec,
) {
    Card(
        modifier = Modifier
            .transformedHeight(this, spec)
            .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding)
            .fillMaxWidth(),
        transformation = SurfaceTransformation(spec),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun TransformingLazyColumnItemScope.SupportAuthorCard(spec: TransformationSpec) {
    Card(
        modifier = Modifier
            .transformedHeight(this, spec)
            .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding)
            .fillMaxWidth(),
        transformation = SurfaceTransformation(spec),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "微信扫码 · 支持黑白君",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Image(
                painter = painterResource(R.drawable.support_author_qr),
                contentDescription = "黑白君微信收款码",
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(14.dp)),
                contentScale = ContentScale.Fit,
            )
            Text(
                text = "金额随意 · 1~5 元也是莫大鼓励 ☕",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
