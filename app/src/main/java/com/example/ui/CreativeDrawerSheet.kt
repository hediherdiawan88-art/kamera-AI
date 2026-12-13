package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material.icons.filled.FilterVintage
import androidx.compose.material.icons.filled.Flare
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.BeautySettings
import com.example.model.EffectSettings
import com.example.model.FilterPreset
import com.example.ui.theme.LensaAmber
import com.example.ui.theme.LensaSurface
import com.example.ui.theme.LensaSurfaceElevated
import com.example.ui.theme.LensaTextPrimary
import com.example.ui.theme.LensaTextSecondary

@Composable
fun CreativeDrawerSheet(
    selectedFilter: FilterPreset,
    effectSettings: EffectSettings,
    beautySettings: BeautySettings,
    onSelectFilter: (FilterPreset) -> Unit,
    onUpdateEffects: (EffectSettings) -> Unit,
    onUpdateBeauty: (BeautySettings) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .background(LensaSurface.copy(alpha = 0.94f))
            .navigationBarsPadding()
            .padding(top = 8.dp, bottom = 12.dp)
    ) {
        // Tab selector icons + reset/close
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DrawerTabChip(
                    icon = Icons.Filled.FilterVintage,
                    label = "Filter",
                    selected = selectedTab == 0,
                    tag = "tab_filter"
                ) { selectedTab = 0 }

                DrawerTabChip(
                    icon = Icons.Filled.Flare,
                    label = "Efek",
                    selected = selectedTab == 1,
                    tag = "tab_effects"
                ) { selectedTab = 1 }

                DrawerTabChip(
                    icon = Icons.Filled.FaceRetouchingNatural,
                    label = "Beauty",
                    selected = selectedTab == 2,
                    tag = "tab_beauty"
                ) { selectedTab = 2 }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        when (selectedTab) {
                            0 -> onSelectFilter(FilterPreset.NATURAL)
                            1 -> onUpdateEffects(EffectSettings())
                            2 -> onUpdateBeauty(BeautySettings())
                        }
                    },
                    modifier = Modifier.testTag("creative_reset_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.RestartAlt,
                        contentDescription = "Reset",
                        tint = LensaTextSecondary
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("creative_close_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Tutup",
                        tint = LensaTextPrimary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        when (selectedTab) {
            0 -> FilterTabContent(
                selectedFilter = selectedFilter,
                intensity = effectSettings.filterIntensity,
                onSelectFilter = onSelectFilter,
                onIntensityChange = { onUpdateEffects(effectSettings.copy(filterIntensity = it)) }
            )
            1 -> EffectsTabContent(
                effects = effectSettings,
                onUpdate = onUpdateEffects
            )
            2 -> BeautyTabContent(
                beauty = beautySettings,
                onUpdate = onUpdateBeauty
            )
        }
    }
}

@Composable
private fun DrawerTabChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) LensaAmber else LensaSurfaceElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(tag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) Color.Black else LensaTextPrimary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            color = if (selected) Color.Black else LensaTextPrimary,
            style = MaterialTheme.typography.labelMedium
        )
    }
}

@Composable
private fun FilterTabContent(
    selectedFilter: FilterPreset,
    intensity: Float,
    onSelectFilter: (FilterPreset) -> Unit,
    onIntensityChange: (Float) -> Unit
) {
    Column {
        if (selectedFilter != FilterPreset.NATURAL) {
            LabeledSliderRow(
                label = "Intensitas",
                value = intensity,
                onValueChange = onIntensityChange
            )
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(FilterPreset.entries) { preset ->
                val isSelected = preset == selectedFilter
                val swatchColors = swatchColorsForFilter(preset)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(68.dp)
                        .clickable { onSelectFilter(preset) }
                        .testTag("filter_${preset.name.lowercase()}")
                ) {
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Brush.linearGradient(swatchColors))
                            .border(
                                width = if (isSelected) 2.dp else 0.5.dp,
                                color = if (isSelected) LensaAmber else Color.White.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(14.dp)
                            )
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = preset.displayName,
                        color = if (isSelected) LensaAmber else LensaTextSecondary,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun EffectsTabContent(
    effects: EffectSettings,
    onUpdate: (EffectSettings) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .height(210.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        item { LabeledSliderRow("Grain", effects.grain) { onUpdate(effects.copy(grain = it)) } }
        item { LabeledSliderRow("Vignette", effects.vignette) { onUpdate(effects.copy(vignette = it)) } }
        item { LabeledSliderRow("Glow", effects.glow) { onUpdate(effects.copy(glow = it)) } }
        item { LabeledSliderRow("Bloom", effects.bloom) { onUpdate(effects.copy(bloom = it)) } }
        item { LabeledSliderRow("Light Leak", effects.lightLeak) { onUpdate(effects.copy(lightLeak = it)) } }
        item { LabeledSliderRow("Lens Flare", effects.lensFlare) { onUpdate(effects.copy(lensFlare = it)) } }
        item { LabeledSliderRow("Soft Focus", effects.softFocus) { onUpdate(effects.copy(softFocus = it)) } }
        item { LabeledSliderRow("Chromatic", effects.chromaticAberration) { onUpdate(effects.copy(chromaticAberration = it)) } }
        item { LabeledSliderRow("Shadow", effects.shadows, -1f..1f) { onUpdate(effects.copy(shadows = it)) } }
        item { LabeledSliderRow("Midtone", effects.midtones, -1f..1f) { onUpdate(effects.copy(midtones = it)) } }
        item { LabeledSliderRow("Highlight", effects.highlights, -1f..1f) { onUpdate(effects.copy(highlights = it)) } }
    }
}

@Composable
private fun BeautyTabContent(
    beauty: BeautySettings,
    onUpdate: (BeautySettings) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 2.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.AutoFixHigh,
                    contentDescription = null,
                    tint = if (beauty.enabled) LensaAmber else LensaTextSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (beauty.enabled) "ON" else "OFF",
                    color = if (beauty.enabled) LensaAmber else LensaTextSecondary,
                    style = MaterialTheme.typography.labelMedium
                )
            }
            Switch(
                checked = beauty.enabled,
                onCheckedChange = { onUpdate(beauty.copy(enabled = it)) },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.Black,
                    checkedTrackColor = LensaAmber
                ),
                modifier = Modifier.testTag("beauty_master_switch")
            )
        }

        if (beauty.enabled) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                item { LabeledSliderRow("Natural", beauty.naturalBeauty) { onUpdate(beauty.copy(naturalBeauty = it)) } }
                item { LabeledSliderRow("Haluskan", beauty.skinSmoothing) { onUpdate(beauty.copy(skinSmoothing = it)) } }
                item { LabeledSliderRow("Cerahkan Kulit", beauty.skinEnhancement) { onUpdate(beauty.copy(skinEnhancement = it)) } }
                item { LabeledSliderRow("Skin Tone", beauty.skinTone) { onUpdate(beauty.copy(skinTone = it)) } }
                item { LabeledSliderRow("Hapus Noda", beauty.blemishRemoval) { onUpdate(beauty.copy(blemishRemoval = it)) } }
                item { LabeledSliderRow("Putihkan Gigi", beauty.teethWhitening) { onUpdate(beauty.copy(teethWhitening = it)) } }
                item { LabeledSliderRow("Mata Cerah", beauty.eyeEnhancement) { onUpdate(beauty.copy(eyeEnhancement = it)) } }
                item { LabeledSliderRow("Tirus Wajah", beauty.faceSlimming) { onUpdate(beauty.copy(faceSlimming = it)) } }
                item { LabeledSliderRow("Bentuk Wajah", beauty.faceReshape) { onUpdate(beauty.copy(faceReshape = it)) } }
                item { LabeledSliderRow("Cahaya Wajah", beauty.faceLighting) { onUpdate(beauty.copy(faceLighting = it)) } }
                item { LabeledSliderRow("Studio Light", beauty.studioLighting) { onUpdate(beauty.copy(studioLighting = it)) } }
                item { LabeledSliderRow("Ekspresi", beauty.expressionBoost) { onUpdate(beauty.copy(expressionBoost = it)) } }
                item { LabeledSliderRow("Lipstik", beauty.lipstick) { onUpdate(beauty.copy(lipstick = it)) } }
                item { LabeledSliderRow("Alis", beauty.eyebrow) { onUpdate(beauty.copy(eyebrow = it)) } }
                item { LabeledSliderRow("Bulu Mata", beauty.eyelash) { onUpdate(beauty.copy(eyelash = it)) } }
                item { LabeledSliderRow("Warna Rambut", beauty.hairColor) { onUpdate(beauty.copy(hairColor = it)) } }
                if (beauty.hairColor > 0.01f) {
                    item { LabeledSliderRow("Nuansa Rambut", beauty.hairColorHue) { onUpdate(beauty.copy(hairColorHue = it)) } }
                }
                item { LabeledSliderRow("Gaya Rambut", beauty.hairstyleEnhance) { onUpdate(beauty.copy(hairstyleEnhance = it)) } }
            }
        }
    }
}

@Composable
private fun LabeledSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChange: (Float) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
    ) {
        Text(
            text = label,
            color = LensaTextPrimary,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.width(88.dp)
        )
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = LensaAmber,
                activeTrackColor = LensaAmber,
                inactiveTrackColor = Color.White.copy(alpha = 0.2f)
            ),
            modifier = Modifier.weight(1f)
        )
        Text(
            text = "${(value * 100).toInt()}",
            color = LensaTextSecondary,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.width(34.dp)
        )
    }
}

private fun swatchColorsForFilter(preset: FilterPreset): List<Color> = when (preset) {
    FilterPreset.NATURAL -> listOf(Color(0xFF3E424B), Color(0xFF6B707B))
    FilterPreset.CINEMATIC -> listOf(Color(0xFF1F3B4D), Color(0xFFD08C60))
    FilterPreset.VINTAGE -> listOf(Color(0xFF705842), Color(0xFFC2A382))
    FilterPreset.FILM_ANALOG -> listOf(Color(0xFF4A4E69), Color(0xFFC9ADA7))
    FilterPreset.WARM_FILM -> listOf(Color(0xFF9C4A1A), Color(0xFFE6A15C))
    FilterPreset.SOFT_GREEN -> listOf(Color(0xFF2D4F44), Color(0xFF8FB9AA))
    FilterPreset.CLASSIC_RANGEFINDER -> listOf(Color(0xFF232528), Color(0xFF8C7A6B))
    FilterPreset.PORTRAIT -> listOf(Color(0xFF8D5B4C), Color(0xFFE6B8A2))
    FilterPreset.MOODY -> listOf(Color(0xFF161A1D), Color(0xFF495057))
    FilterPreset.WARM -> listOf(Color(0xFFB5651D), Color(0xFFF4A261))
    FilterPreset.COOL -> listOf(Color(0xFF1D3557), Color(0xFF74A9D8))
    FilterPreset.PASTEL -> listOf(Color(0xFFA8DADC), Color(0xFFF4ACB7))
    FilterPreset.DREAMY -> listOf(Color(0xFF9D8189), Color(0xFFFFCAD4))
    FilterPreset.GOLDEN_HOUR -> listOf(Color(0xFFD97706), Color(0xFFFBBF24))
    FilterPreset.NIGHT_CITY -> listOf(Color(0xFF0F2027), Color(0xFFC04882))
    FilterPreset.BLACK_WHITE -> listOf(Color(0xFF111111), Color(0xFFCCCCCC))
    FilterPreset.MONOCHROME -> listOf(Color(0xFF2B2B2B), Color(0xFFA0A0A0))
    FilterPreset.RETRO -> listOf(Color(0xFF6D4C3D), Color(0xFFD5B99B))
    FilterPreset.HDR -> listOf(Color(0xFF1B4965), Color(0xFF62B6CB))
    FilterPreset.MATTE -> listOf(Color(0xFF3C3C44), Color(0xFF7A7A86))
    FilterPreset.LUXURY -> listOf(Color(0xFF2B2118), Color(0xFFD4AF37))
    FilterPreset.EDITORIAL -> listOf(Color(0xFF1A1A20), Color(0xFF8A8A9A))
}
