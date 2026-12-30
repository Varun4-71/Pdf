package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.engine.AppThemePreset
import com.example.engine.ThemeMode
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.NexusRadii
import com.example.ui.theme.NexusSpacing
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueSoft
import com.example.ui.theme.SurfaceSubtle
import com.example.ui.theme.SurfaceWhite
import com.example.ui.theme.readableContentColorOn

private val ModePillShape = RoundedCornerShape(NexusRadii.Field)
private val SwatchCardShape = RoundedCornerShape(NexusRadii.Button)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemePickerSheet(
    selectedPreset: AppThemePreset,
    selectedMode: ThemeMode,
    onSelectPreset: (AppThemePreset) -> Unit,
    onSelectMode: (ThemeMode) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceWhite,
        contentColor = InkPrimary,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = NexusSpacing.Sm, bottom = 6.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(BorderSubtle)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(
                    start = NexusSpacing.Lg,
                    end = NexusSpacing.Lg,
                    top = NexusSpacing.Xs,
                    bottom = NexusSpacing.Xl
                ),
            verticalArrangement = Arrangement.spacedBy(NexusSpacing.Md)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.themes_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = InkPrimary
                )
                Text(
                    text = stringResource(R.string.themes_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = InkMuted
                )
            }

            // Appearance mode selector
            Column(verticalArrangement = Arrangement.spacedBy(NexusSpacing.Xs)) {
                Text(
                    text = stringResource(R.string.themes_appearance),
                    style = MaterialTheme.typography.labelLarge,
                    color = InkSecondary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(NexusRadii.Button))
                        .background(SurfaceSubtle)
                        .padding(NexusSpacing.Xxs),
                    horizontalArrangement = Arrangement.spacedBy(NexusSpacing.Xxs)
                ) {
                    ModeOptionPill(
                        label = stringResource(R.string.theme_mode_system),
                        icon = Icons.Rounded.BrightnessAuto,
                        selected = selectedMode == ThemeMode.SYSTEM,
                        testTag = "theme_mode_system",
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectMode(ThemeMode.SYSTEM) }
                    )
                    ModeOptionPill(
                        label = stringResource(R.string.theme_mode_light),
                        icon = Icons.Rounded.LightMode,
                        selected = selectedMode == ThemeMode.LIGHT,
                        testTag = "theme_mode_light",
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectMode(ThemeMode.LIGHT) }
                    )
                    ModeOptionPill(
                        label = stringResource(R.string.theme_mode_dark),
                        icon = Icons.Rounded.DarkMode,
                        selected = selectedMode == ThemeMode.DARK,
                        testTag = "theme_mode_dark",
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectMode(ThemeMode.DARK) }
                    )
                }
            }

            // Featured Nexus brand preset + classic 3 x 2 palette grid
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.themes_palette),
                    style = MaterialTheme.typography.labelLarge,
                    color = InkSecondary
                )
                FeaturedNexusTile(
                    selected = selectedPreset == AppThemePreset.NEXUS,
                    onClick = { onSelectPreset(AppThemePreset.NEXUS) }
                )
                val classicPresets = AppThemePreset.values().filter { it != AppThemePreset.NEXUS }
                classicPresets.chunked(3).forEach { rowPresets ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowPresets.forEach { preset ->
                            ThemePresetTile(
                                preset = preset,
                                selected = preset == selectedPreset,
                                modifier = Modifier.weight(1f),
                                onClick = { onSelectPreset(preset) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeaturedNexusTile(
    selected: Boolean,
    onClick: () -> Unit
) {
    val brandLight = Color(AppThemePreset.NEXUS.previewPrimaryHex)
    val brandDeep = Color(AppThemePreset.NEXUS.previewSoftHex)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(SwatchCardShape)
            .background(if (selected) PrimaryBlueSoft else SurfaceSubtle)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) PrimaryBlue else BorderSubtle,
                shape = SwatchCardShape
            )
            .clickable(onClick = onClick)
            .testTag("theme_preset_${AppThemePreset.NEXUS.id}")
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NexusSpacing.Sm)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(brandDeep)
                .border(1.dp, brandLight.copy(alpha = 0.55f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(brandLight),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = stringResource(R.string.label_selected),
                        tint = readableContentColorOn(brandLight),
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.nexus_brand_name),
                style = MaterialTheme.typography.titleSmall,
                color = if (selected) PrimaryBlue else InkPrimary
            )
            Text(
                text = stringResource(R.string.themes_nexus_caption),
                style = MaterialTheme.typography.bodySmall,
                color = InkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = stringResource(R.string.label_selected),
                tint = PrimaryBlue,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun ModeOptionPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(ModePillShape)
            .background(if (selected) SurfaceWhite else Color.Transparent)
            .then(
                if (selected) {
                    Modifier.border(1.dp, BorderSubtle, ModePillShape)
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .testTag(testTag)
            .padding(horizontal = NexusSpacing.Xs, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) PrimaryBlue else InkMuted,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (selected) InkPrimary else InkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ThemePresetTile(
    preset: AppThemePreset,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val swatchPrimary = Color(preset.previewPrimaryHex)
    val swatchSoft = Color(preset.previewSoftHex)

    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(SwatchCardShape)
            .background(if (selected) PrimaryBlueSoft else SurfaceSubtle)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) PrimaryBlue else BorderSubtle,
                shape = SwatchCardShape
            )
            .clickable(onClick = onClick)
            .testTag("theme_preset_${preset.id}")
            .padding(horizontal = 10.dp, vertical = NexusSpacing.Sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(NexusSpacing.Xs)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(swatchSoft)
                .border(1.dp, swatchPrimary.copy(alpha = 0.25f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(swatchPrimary),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = stringResource(R.string.label_selected),
                        tint = readableContentColorOn(swatchPrimary),
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
        Text(
            text = preset.label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (selected) PrimaryBlue else InkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
