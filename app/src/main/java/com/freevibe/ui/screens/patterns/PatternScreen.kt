package com.freevibe.ui.screens.patterns

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.freevibe.R
import com.freevibe.data.model.Wallpaper
import com.freevibe.service.PatternPalette
import com.freevibe.service.PatternStyle
import com.freevibe.ui.components.AuraSnackbarHost
import com.freevibe.ui.components.GlassCard
import com.freevibe.ui.theme.AuraShapes

/** Draws a wallpaper on the phone from a pattern and some colors, and opens it like any other wallpaper. */
@Composable
fun PatternScreen(
    onBack: () -> Unit,
    onOpen: (Wallpaper) -> Unit,
    viewModel: PatternViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val failedMessage = stringResource(R.string.patterns_failed)

    LaunchedEffect(state.opened) {
        state.opened?.let {
            viewModel.onOpened()
            onOpen(it)
        }
    }
    LaunchedEffect(state.failed) {
        if (state.failed) {
            snackbarHostState.showSnackbar(failedMessage)
            viewModel.onFailureShown()
        }
    }

    Scaffold(
        snackbarHost = { AuraSnackbarHost(snackbarHostState) },
        containerColor = Color.Transparent,
    ) { padding ->
        PatternContent(
            state = state,
            palettes = viewModel.palettes,
            onBack = onBack,
            onStyle = viewModel::setStyle,
            onPalette = viewModel::setPalette,
            onDrawAnother = viewModel::drawAnother,
            onOpen = viewModel::open,
            modifier = Modifier.padding(padding),
        )
    }
}

@Composable
internal fun PatternContent(
    state: PatternState,
    palettes: List<PatternPalette>,
    onBack: () -> Unit,
    onStyle: (PatternStyle?) -> Unit,
    onPalette: (PatternPalette?) -> Unit,
    onDrawAnother: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back))
            }
            Column {
                Text(
                    stringResource(R.string.nav_patterns),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    stringResource(R.string.patterns_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Box(
            modifier = Modifier.fillMaxWidth().height(PREVIEW_HEIGHT),
            contentAlignment = Alignment.Center,
        ) {
            val recipe = state.recipe
            val picture = state.picture
            if (recipe != null && picture != null) {
                Image(
                    bitmap = remember(picture) { picture.asImageBitmap() },
                    contentDescription = stringResource(
                        R.string.patterns_preview_cd,
                        stringResource(recipe.style.labelRes()),
                    ),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .aspectRatio(recipe.width / recipe.height.toFloat())
                        .clip(AuraShapes.Medium),
                )
            }
            if (state.isBusy) CircularProgressIndicator()
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onDrawAnother, shape = AuraShapes.Medium, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.patterns_draw_another))
            }
            Button(
                onClick = onOpen,
                enabled = !state.isBusy && state.picture != null,
                shape = AuraShapes.Medium,
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Default.Wallpaper, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.patterns_use))
            }
        }

        ChoiceCard(R.string.patterns_style_label) {
            Choice(stringResource(R.string.patterns_mix), selected = state.style == null, onClick = { onStyle(null) })
            PatternStyle.entries.forEach { style ->
                Choice(stringResource(style.labelRes()), selected = state.style == style, onClick = { onStyle(style) })
            }
        }
        ChoiceCard(R.string.patterns_colors_label) {
            Choice(stringResource(R.string.patterns_mix), selected = state.palette == null, onClick = { onPalette(null) })
            palettes.forEach { palette ->
                Choice(
                    label = stringResource(palette.labelRes()),
                    selected = state.palette == palette,
                    onClick = { onPalette(palette) },
                    colors = palette.colors,
                )
            }
        }
        Text(
            stringResource(R.string.patterns_rotation_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp),
        )
        Spacer(Modifier.height(12.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoiceCard(@StringRes titleRes: Int, choices: @Composable () -> Unit) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = AuraShapes.Medium,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(
            stringResource(titleRes),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { choices() }
    }
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit, colors: List<Int> = emptyList()) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        shape = AuraShapes.Medium,
        leadingIcon = if (selected) {
            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
        } else null,
        trailingIcon = if (colors.isEmpty()) null else {
            {
                Row(horizontalArrangement = Arrangement.spacedBy((-4).dp)) {
                    colors.forEach { Box(Modifier.size(12.dp).clip(CircleShape).background(Color(it))) }
                }
            }
        },
    )
}

@StringRes
internal fun PatternStyle.labelRes(): Int = when (this) {
    PatternStyle.GLOW -> R.string.patterns_style_glow
    PatternStyle.WAVES -> R.string.patterns_style_waves
    PatternStyle.FACETS -> R.string.patterns_style_facets
    PatternStyle.BUBBLES -> R.string.patterns_style_bubbles
    PatternStyle.STRIPES -> R.string.patterns_style_stripes
    PatternStyle.RINGS -> R.string.patterns_style_rings
}

@StringRes
private fun PatternPalette.labelRes(): Int = when (this) {
    PatternPalette.PHONE -> R.string.patterns_palette_phone
    PatternPalette.MIDNIGHT -> R.string.patterns_palette_midnight
    PatternPalette.EMBER -> R.string.patterns_palette_ember
    PatternPalette.FOREST -> R.string.patterns_palette_forest
    PatternPalette.DUSK -> R.string.patterns_palette_dusk
    PatternPalette.SAND -> R.string.patterns_palette_sand
    PatternPalette.BLACK -> R.string.patterns_palette_black
}

private val PREVIEW_HEIGHT = 380.dp
