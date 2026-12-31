package com.flowers.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.flowers.app.BuildConfig
import com.flowers.app.R
import com.flowers.app.data.image.AppPhotoPathResolver
import com.flowers.app.data.image.PhotoPathResolution
import com.flowers.app.data.image.PhotoScope
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.ui.theme.BotanicalSpeciesTextStyle
import com.flowers.app.ui.theme.CalmCoachColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ConfidenceLevel {
    HIGH,
    MEDIUM,
    LOW
}

data class GrowthHistoryPhoto(
    val id: String,
    val photoModel: Any,
    val timestamp: Long,
    val label: String? = null
)

@Composable
fun rememberResolvedPlantPhoto(photoUri: String?): Any? {
    val context = LocalContext.current
    val resolver = remember(context) { AppPhotoPathResolver(context.filesDir) }
    return remember(photoUri, resolver) {
        when {
            photoUri.isNullOrBlank() -> null
            photoUri.startsWith("content://") -> photoUri
            else -> (resolver.resolve(photoUri, PhotoScope.PLANT_OR_DIAGNOSIS) as? PhotoPathResolution.Resolved)?.file
        }
    }
}

@Composable
fun calmCardSurfaceColor(): Color {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    if (isDark) return CalmCoachColors.DarkCardSurface
    return if (BuildConfig.NEW_NAV) MaterialTheme.colorScheme.surface else CalmCoachColors.WarmCardSurface
}

@Composable
fun calmMutedSurfaceColor(): Color {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    if (isDark) return CalmCoachColors.DarkSurfaceMuted
    return if (BuildConfig.NEW_NAV) MaterialTheme.colorScheme.surfaceVariant else CalmCoachColors.WarmSurfaceMuted
}

@Composable
fun calmForestColor(): Color {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    if (isDark) return CalmCoachColors.DarkDeepForest
    return if (BuildConfig.NEW_NAV) MaterialTheme.colorScheme.onPrimaryContainer else CalmCoachColors.DeepForestGreen
}

@Composable
fun calmSageContainerColor(): Color {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    if (isDark) return CalmCoachColors.DarkMutedSage
    return if (BuildConfig.NEW_NAV) MaterialTheme.colorScheme.primaryContainer else CalmCoachColors.MutedSage
}

@Composable
fun calmSageTextColor(): Color {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    if (isDark) return CalmCoachColors.DarkMutedSageText
    return if (BuildConfig.NEW_NAV) MaterialTheme.colorScheme.onPrimaryContainer else CalmCoachColors.MutedSageText
}

/**
 * Compact profile avatar button in top-right of Today screen; opens Settings.
 */
@Composable
fun ProfileButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cd = stringResource(R.string.calm_profile_settings_cd)
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = calmSageContainerColor(),
        border = BorderStroke(1.dp, calmForestColor().copy(alpha = 0.18f)),
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .size(48.dp)
            .semantics { contentDescription = cd }
            .testTag("profile_settings_button")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Default.Person,
                contentDescription = null,
                tint = calmForestColor(),
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

/**
 * Large photo-first botanical hero card used on Today and Plant Detail.
 */
@Composable
fun PlantHero(
    plantName: String,
    photoModel: Any?,
    statusLabel: String,
    scientificName: String? = null,
    highlightFact: String? = null,
    height: Dp = 276.dp,
    showLiaPresence: Boolean = false,
    liaState: LiaPresenceState = LiaPresenceState.Idle,
    onLiaClick: (() -> Unit)? = null,
    onHeroClick: (() -> Unit)? = null,
    topOverlay: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(24.dp)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .then(
                if (onHeroClick != null) Modifier.clickable(role = Role.Button, onClick = onHeroClick)
                else Modifier
            ),
        shape = shape,
        color = CalmCoachColors.DeepForestGreen,
        shadowElevation = 2.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (photoModel != null) {
                AsyncImage(
                    model = photoModel,
                    contentDescription = plantName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFF335C32),
                                    Color(0xFF213D21)
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Eco,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.25f),
                        modifier = Modifier.size(88.dp)
                    )
                }
            }

            // Bottom gradient scrim for readable text over photo
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.14f),
                                Color.Black.copy(alpha = 0.08f),
                                Color.Black.copy(alpha = 0.72f)
                            )
                        )
                    )
            )

            // Optional top overlay (e.g. Back and Menu buttons on Plant Detail)
            if (topOverlay != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(12.dp)
                ) {
                    topOverlay()
                }
            }

            // Optional calm LIA presence badge on hero
            if (showLiaPresence) {
                val liaLabel = stringResource(R.string.nav_lia)
                Surface(
                    onClick = { onLiaClick?.invoke() },
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.34f),
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 16.dp, bottom = 36.dp)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("today_hero_lia_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LiaAvatar(
                            state = liaState,
                            size = 28.dp,
                            showHalo = true
                        )
                        Text(
                            text = liaLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Bottom text overlay: Name, optional scientific name, status pill, and emotional fact
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = plantName,
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (!scientificName.isNullOrBlank()) {
                    Text(
                        text = scientificName,
                        style = BotanicalSpeciesTextStyle,
                        fontStyle = FontStyle.Italic,
                        color = Color.White.copy(alpha = 0.88f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = CalmCoachColors.MutedSage.copy(alpha = 0.94f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Eco,
                            contentDescription = null,
                            tint = CalmCoachColors.DeepForestGreen,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = CalmCoachColors.DeepForestGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!highlightFact.isNullOrBlank()) {
                    Text(
                        text = highlightFact,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.92f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Single primary action card on Today screen with optional progressive disclosure.
 */
@Composable
fun PrimaryCareActionCard(
    title: String,
    subtitle: String,
    actionLabel: String,
    onActionClick: () -> Unit,
    isProcessing: Boolean = false,
    icon: ImageVector = Icons.Default.WaterDrop,
    detailsText: String? = null,
    isExpanded: Boolean = false,
    onToggleExpand: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val accentBarColor = CalmCoachColors.RestrainedTerracotta
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = calmCardSurfaceColor()),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isDark) 0.dp else 2.dp),
        border = if (isDark) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else BorderStroke(0.5.dp, CalmCoachColors.SoftDivider)
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            // Subtle terracotta vertical accent
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .defaultMinSize(minHeight = 88.dp)
                    .background(accentBarColor)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(calmSageContainerColor()),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = calmForestColor(),
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (!detailsText.isNullOrBlank() && onToggleExpand != null) {
                        TextButton(
                            onClick = onToggleExpand,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    if (isExpanded) R.string.calm_less_details else R.string.calm_more_details
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = calmForestColor()
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    Button(
                        onClick = onActionClick,
                        enabled = !isProcessing,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CalmCoachColors.DeepForestGreen,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("today_primary_action_button")
                    ) {
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (isExpanded && !detailsText.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = calmMutedSurfaceColor(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = detailsText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact horizontal plant card for "Мої рослини" row on Today screen.
 */
@Composable
fun CompactPlantCard(
    plant: PlantEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val photoModel = rememberResolvedPlantPhoto(plant.photoUri)
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = calmMutedSurfaceColor()),
        border = if (isDark) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        modifier = modifier
            .width(116.dp)
            .defaultMinSize(minHeight = 132.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                    .background(calmSageContainerColor()),
                contentAlignment = Alignment.Center
            ) {
                if (photoModel != null) {
                    AsyncImage(
                        model = photoModel,
                        contentDescription = plant.customName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Eco,
                        contentDescription = null,
                        tint = calmForestColor(),
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
            Text(
                text = plant.customName,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(horizontal = 10.dp, vertical = 10.dp)
                    .fillMaxWidth()
            )
        }
    }
}

/**
 * Confidence badge for AI / LIA conclusions.
 */
@Composable
fun ConfidenceBadge(
    level: ConfidenceLevel,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val (bg, fg, labelRes) = when (level) {
        ConfidenceLevel.HIGH -> Triple(
            calmSageContainerColor(),
            calmSageTextColor(),
            R.string.lia_confidence_high
        )
        ConfidenceLevel.MEDIUM -> Triple(
            if (isDark) CalmCoachColors.DarkCautionAmberContainer else CalmCoachColors.CautionAmberContainer,
            if (isDark) CalmCoachColors.DarkCautionAmber else Color(0xFF7C4A10),
            R.string.lia_confidence_medium
        )
        ConfidenceLevel.LOW -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            R.string.lia_confidence_low
        )
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Eco,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.labelMedium,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Calm Coach LIA insight card used on Plant Detail and LIA responses.
 */
@Composable
fun LiaInsightCard(
    title: String,
    body: String,
    confidence: ConfidenceLevel? = null,
    liaState: LiaPresenceState = LiaPresenceState.Idle,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = calmCardSurfaceColor()),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isDark) 0.dp else 1.5.dp),
        border = if (isDark) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else BorderStroke(0.5.dp, CalmCoachColors.SoftDivider)
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .defaultMinSize(minHeight = 84.dp)
                    .background(CalmCoachColors.RestrainedTerracotta.copy(alpha = 0.85f))
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = calmSageContainerColor(),
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            LiaAvatar(
                                state = liaState,
                                size = 34.dp,
                                showHalo = false
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = body,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (confidence != null) {
                    ConfidenceBadge(level = confidence)
                }

                if (!actionLabel.isNullOrBlank() && onActionClick != null) {
                    Button(
                        onClick = onActionClick,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CalmCoachColors.DeepForestGreen,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact pill selector for choosing which plant LIA is advising on.
 */
@Composable
fun PlantContextSelector(
    selectedPlant: PlantEntity?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = selectedPlant?.customName ?: stringResource(R.string.lia_select_plant)
    val photoModel = rememberResolvedPlantPhoto(selectedPlant?.photoUri)

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = calmSageContainerColor(),
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .testTag("lia_plant_context_selector")
    ) {
        Row(
            modifier = Modifier.padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(calmMutedSurfaceColor()),
                contentAlignment = Alignment.Center
            ) {
                if (photoModel != null) {
                    AsyncImage(
                        model = photoModel,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Eco,
                        contentDescription = null,
                        tint = calmForestColor(),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(R.string.lia_change_plant_cd),
                tint = calmForestColor(),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * Horizontal row of real user plant growth photos with dates, or calm empty state.
 */
@Composable
fun GrowthHistoryRow(
    photos: List<GrowthHistoryPhoto>,
    onAddPhotoClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val activeLocale = Locale.getDefault()
    val dateFormat = remember(activeLocale.toLanguageTag()) {
        SimpleDateFormat("d MMMM", activeLocale)
    }

    if (photos.isEmpty()) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = calmMutedSurfaceColor(),
            modifier = modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(calmSageContainerColor()),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoCamera,
                        contentDescription = null,
                        tint = calmForestColor()
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.plant_detail_growth_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.plant_detail_growth_empty_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (onAddPhotoClick != null) {
                    TextButton(
                        onClick = onAddPhotoClick,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(stringResource(R.string.chat_add_photo))
                    }
                }
            }
        }
    } else {
        LazyRow(
            modifier = modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(photos, key = { it.id }) { item ->
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = calmMutedSurfaceColor()),
                    modifier = Modifier.width(120.dp)
                ) {
                    Column {
                        AsyncImage(
                            model = item.photoModel,
                            contentDescription = item.label ?: dateFormat.format(Date(item.timestamp)),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(104.dp)
                                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                        )
                        Text(
                            text = dateFormat.format(Date(item.timestamp)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }
}
