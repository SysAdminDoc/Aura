package com.freevibe.ui.screens.categories

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.freevibe.R
import com.freevibe.ui.theme.AuraShapes

data class WallpaperCategory(
    val id: String,
    val nameRes: Int,
    val query: String,
    val gradient: List<Color>,
    val icon: String,
)

// Every source here wants all the words at once, so these stay short: "technology circuit" found nothing.
internal val wallpaperCategories = listOf(
    WallpaperCategory("nature", R.string.category_nature, "nature landscape", listOf(Color(0xFF2E7D32), Color(0xFF1B5E20)), "🌿"),
    WallpaperCategory("space", R.string.category_space, "space galaxy nebula", listOf(Color(0xFF1A237E), Color(0xFF0D47A1)), "🌌"),
    WallpaperCategory("abstract", R.string.category_abstract, "abstract art", listOf(Color(0xFF6A1B9A), Color(0xFF4A148C)), "🎨"),
    WallpaperCategory("minimal", R.string.category_minimal, "minimal", listOf(Color(0xFF37474F), Color(0xFF263238)), "◻"),
    WallpaperCategory("anime", R.string.category_anime, "anime", listOf(Color(0xFFD81B60), Color(0xFF880E4F)), "🎌"),
    WallpaperCategory("cars", R.string.category_cars, "car", listOf(Color(0xFFE65100), Color(0xFFBF360C)), "🏎"),
    WallpaperCategory("city", R.string.category_city, "city skyline urban", listOf(Color(0xFF455A64), Color(0xFF263238)), "🌆"),
    WallpaperCategory("dark", R.string.category_dark, "dark background", listOf(Color(0xFF212121), Color(0xFF000000)), "🖤"),
    WallpaperCategory("ocean", R.string.category_ocean, "ocean sea water", listOf(Color(0xFF006064), Color(0xFF004D40)), "🌊"),
    WallpaperCategory("mountain", R.string.category_mountains, "mountain peak", listOf(Color(0xFF4E342E), Color(0xFF3E2723)), "🏔"),
    WallpaperCategory("sunset", R.string.category_sunset, "sunset sunrise sky", listOf(Color(0xFFFF6F00), Color(0xFFE65100)), "🌅"),
    WallpaperCategory("flower", R.string.category_flowers, "flower", listOf(Color(0xFFC2185B), Color(0xFF880E4F)), "🌸"),
    WallpaperCategory("tech", R.string.category_technology, "technology", listOf(Color(0xFF00695C), Color(0xFF004D40)), "💻"),
    WallpaperCategory("animal", R.string.category_animals, "animal", listOf(Color(0xFF558B2F), Color(0xFF33691E)), "🦁"),
    WallpaperCategory("retro", R.string.category_retro, "retro", listOf(Color(0xFFFF8F00), Color(0xFFF57F17)), "📺"),
    WallpaperCategory("neon", R.string.category_neon, "neon glow cyberpunk", listOf(Color(0xFF7C4DFF), Color(0xFF651FFF)), "💜"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(
    onBack: () -> Unit,
    onCategoryClick: (query: String) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.categories_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_back)) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            itemsIndexed(wallpaperCategories, key = { _, cat -> cat.id }) { index, cat ->
                val animatable = remember(cat.id) { Animatable(0f) }
                LaunchedEffect(cat.id) {
                    animatable.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 350, delayMillis = index * 40),
                    )
                }
                Box(
                    modifier = Modifier.graphicsLayer {
                        alpha = animatable.value
                        translationY = (1f - animatable.value) * 40f
                    },
                ) {
                    CategoryCard(category = cat, onClick = { onCategoryClick(cat.query) })
                }
            }
        }
    }
}

@Composable
private fun CategoryCard(category: WallpaperCategory, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(100.dp)
            .clip(AuraShapes.Medium)
            .background(Brush.linearGradient(category.gradient))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(category.icon, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(category.nameRes),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
        }
    }
}
