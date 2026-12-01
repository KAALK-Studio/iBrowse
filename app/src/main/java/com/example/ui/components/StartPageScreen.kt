package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.home.MarketChartSnapshot
import com.example.home.SystemTelemetrySnapshot
import com.example.home.WeatherSnapshot
import com.example.model.BrowserSettings
import com.example.model.HomeFavoriteSite
import com.example.model.HomeWidgetItem
import com.example.model.HomeWidgetType
import com.example.model.SearchEngine
import org.json.JSONObject

private sealed interface WidgetRowLayout {
    data class Full(val item: HomeWidgetItem) : WidgetRowLayout
    data class PairRow(val left: HomeWidgetItem, val right: HomeWidgetItem?) : WidgetRowLayout
}

private val FAVORITE_PALETTE = listOf(
    Color(0xFF3B82F6),
    Color(0xFF10B981),
    Color(0xFFF59E0B),
    Color(0xFFEC4899),
    Color(0xFF8B5CF6),
    Color(0xFF06B6D4)
)

/**
 * Mobile-home-screen style Start Page: wallpaper support, inline search engine switcher,
 * pinned favorites launcher grid, and customizable offline-capable widget grid.
 */
@Composable
fun StartPageScreen(
    settings: BrowserSettings,
    favorites: List<HomeFavoriteSite>,
    widgets: List<HomeWidgetItem>,
    telemetry: SystemTelemetrySnapshot,
    weatherCache: WeatherSnapshot?,
    marketCaches: Map<String, MarketChartSnapshot>,
    isSyncingWidget: Boolean,
    isDownloadingWallpaper: Boolean,
    onNavigate: (String) -> Unit,
    onSelectSearchEngine: (SearchEngine) -> Unit,
    onAddFavorite: (title: String, url: String) -> Unit,
    onRemoveFavorite: (id: String) -> Unit,
    onUpdateGreeting: (String) -> Unit,
    onInstallAndEnableWidget: (String) -> Unit,
    onToggleWidgetEnabled: (String) -> Unit,
    onUninstallWidget: (String) -> Unit,
    onMoveWidget: (String, Int) -> Unit,
    onToggleWidgetSpan: (String) -> Unit,
    onUpdateWidgetConfig: (String, String) -> Unit,
    onRefreshWeather: (String?) -> Unit,
    onRefreshMarket: (String?) -> Unit,
    onRefreshPhoto: () -> Unit,
    onDownloadWallpaper: () -> Unit,
    onToggleWallpaperDim: (Boolean) -> Unit,
    onClearWallpaper: () -> Unit,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    var isEngineDropdownOpen by remember { mutableStateOf(false) }
    var isEditMode by remember { mutableStateOf(false) }
    var showWidgetStore by remember { mutableStateOf(false) }
    var showAddFavoriteDialog by remember { mutableStateOf(false) }
    var showEditGreetingDialog by remember { mutableStateOf(false) }
    var showEditWeatherCityDialog by remember { mutableStateOf(false) }

    val focusManager = LocalFocusManager.current
    val textToolbar = LocalTextToolbar.current
    val brandAccent = MaterialTheme.colorScheme.primary
    val subtleRing = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    val wallpaperBitmap = rememberOfflineWallpaperBitmap(settings.homeWallpaperPath)
    val hasWallpaper = wallpaperBitmap != null

    DisposableEffect(Unit) {
        onDispose {
            if (textToolbar.status == TextToolbarStatus.Shown) {
                textToolbar.hide()
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (wallpaperBitmap != null) {
            Image(
                bitmap = wallpaperBitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (settings.homeWallpaperDim) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.56f))
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 620.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Top Launcher Bar: Brand Mark + Customize / Edit Mode
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Canvas(modifier = Modifier.size(22.dp)) {
                            val r = size.minDimension / 2f - 2.dp.toPx()
                            drawCircle(subtleRing, r, style = Stroke(width = 1.6.dp.toPx()))
                            drawLine(
                                color = brandAccent,
                                start = Offset(size.width * 0.24f, size.height * 0.68f),
                                end = Offset(size.width * 0.76f, size.height * 0.32f),
                                strokeWidth = 2.1.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            drawCircle(
                                color = brandAccent,
                                radius = 2.3.dp.toPx(),
                                center = Offset(size.width * 0.76f, size.height * 0.32f)
                            )
                        }
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-0.4).sp
                            ),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = { isEditMode = !isEditMode },
                            modifier = Modifier.testTag("home_edit_mode_btn")
                        ) {
                            Icon(
                                imageVector = if (isEditMode) Icons.Rounded.Check else Icons.Rounded.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(if (isEditMode) stringResource(R.string.done_btn) else stringResource(R.string.edit_home_btn))
                        }
                        FilledTonalButton(
                            onClick = { showWidgetStore = true },
                            modifier = Modifier.testTag("home_widgets_store_btn")
                        ) {
                            Icon(Icons.Rounded.Widgets, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(5.dp))
                            Text(stringResource(R.string.widgets_btn))
                        }
                    }
                }

                // Search Capsule with Inline Search Engine Selector
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("start_omnibox_button"),
                    shape = RoundedCornerShape(24.dp),
                    color = if (hasWallpaper) MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                    else MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    shadowElevation = 1.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 8.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box {
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { isEngineDropdownOpen = true }
                                    .testTag("start_search_engine_selector"),
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = settings.searchEngine.badge,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = stringResource(R.string.search_engine_title),
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = isEngineDropdownOpen,
                                onDismissRequest = { isEngineDropdownOpen = false }
                            ) {
                                SearchEngine.entries.forEach { engine ->
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = engine.badge,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                Text(engine.displayName)
                                            }
                                        },
                                        onClick = {
                                            isEngineDropdownOpen = false
                                            onSelectSearchEngine(engine)
                                        },
                                        modifier = Modifier.testTag("start_engine_option_${engine.name.lowercase()}")
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            if (query.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.search_with_engine_hint, settings.searchEngine.displayName),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Uri,
                                    imeAction = ImeAction.Go
                                ),
                                keyboardActions = KeyboardActions(
                                    onGo = {
                                        if (query.isNotBlank()) {
                                            if (textToolbar.status == TextToolbarStatus.Shown) {
                                                textToolbar.hide()
                                            }
                                            focusManager.clearFocus(force = true)
                                            onNavigate(query)
                                        }
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("start_search_input")
                            )
                        }

                        if (query.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                                    .clickable {
                                        if (textToolbar.status == TextToolbarStatus.Shown) {
                                            textToolbar.hide()
                                        }
                                        focusManager.clearFocus(force = true)
                                        onNavigate(query)
                                    }
                                    .testTag("start_search_go"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = stringResource(R.string.go_action),
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }

                // Pinned Favorite Sites Launcher Grid (4 icons per row)
                FavoritesLauncherGrid(
                    favorites = favorites,
                    editMode = isEditMode,
                    hasWallpaper = hasWallpaper,
                    onOpenSite = onNavigate,
                    onRemoveFavorite = onRemoveFavorite,
                    onOpenAddDialog = { showAddFavoriteDialog = true }
                )

                // Mobile-Home-Screen Style Adaptive 2-Column Widget Grid
                val enabledWidgets = remember(widgets) {
                    widgets.filter { it.installedOffline && it.enabled }.sortedBy { it.order }
                }
                val widgetRows = remember(enabledWidgets) { packWidgetsIntoRows(enabledWidgets) }

                widgetRows.forEach { rowLayout ->
                    when (rowLayout) {
                        is WidgetRowLayout.Full -> {
                            RenderWidgetTile(
                                widget = rowLayout.item,
                                editMode = isEditMode,
                                hasWallpaper = hasWallpaper,
                                settings = settings,
                                telemetry = telemetry,
                                weatherCache = weatherCache,
                                marketCaches = marketCaches,
                                isSyncingWidget = isSyncingWidget,
                                onEditGreeting = { showEditGreetingDialog = true },
                                onEditWeatherCity = { showEditWeatherCityDialog = true },
                                onMoveUp = { onMoveWidget(rowLayout.item.id, -1) },
                                onMoveDown = { onMoveWidget(rowLayout.item.id, 1) },
                                onToggleSpan = { onToggleWidgetSpan(rowLayout.item.id) },
                                onRemove = { onToggleWidgetEnabled(rowLayout.item.id) },
                                onUpdateConfig = { cfg -> onUpdateWidgetConfig(rowLayout.item.id, cfg) },
                                onRefreshWeather = { onRefreshWeather(null) },
                                onRefreshMarket = onRefreshMarket,
                                onRefreshPhoto = onRefreshPhoto,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        is WidgetRowLayout.PairRow -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                RenderWidgetTile(
                                    widget = rowLayout.left,
                                    editMode = isEditMode,
                                    hasWallpaper = hasWallpaper,
                                    settings = settings,
                                    telemetry = telemetry,
                                    weatherCache = weatherCache,
                                    marketCaches = marketCaches,
                                    isSyncingWidget = isSyncingWidget,
                                    onEditGreeting = { showEditGreetingDialog = true },
                                    onEditWeatherCity = { showEditWeatherCityDialog = true },
                                    onMoveUp = { onMoveWidget(rowLayout.left.id, -1) },
                                    onMoveDown = { onMoveWidget(rowLayout.left.id, 1) },
                                    onToggleSpan = { onToggleWidgetSpan(rowLayout.left.id) },
                                    onRemove = { onToggleWidgetEnabled(rowLayout.left.id) },
                                    onUpdateConfig = { cfg -> onUpdateWidgetConfig(rowLayout.left.id, cfg) },
                                    onRefreshWeather = { onRefreshWeather(null) },
                                    onRefreshMarket = onRefreshMarket,
                                    onRefreshPhoto = onRefreshPhoto,
                                    modifier = Modifier.weight(1f)
                                )
                                if (rowLayout.right != null) {
                                    RenderWidgetTile(
                                        widget = rowLayout.right,
                                        editMode = isEditMode,
                                        hasWallpaper = hasWallpaper,
                                        settings = settings,
                                        telemetry = telemetry,
                                        weatherCache = weatherCache,
                                        marketCaches = marketCaches,
                                        isSyncingWidget = isSyncingWidget,
                                        onEditGreeting = { showEditGreetingDialog = true },
                                        onEditWeatherCity = { showEditWeatherCityDialog = true },
                                        onMoveUp = { onMoveWidget(rowLayout.right.id, -1) },
                                        onMoveDown = { onMoveWidget(rowLayout.right.id, 1) },
                                        onToggleSpan = { onToggleWidgetSpan(rowLayout.right.id) },
                                        onRemove = { onToggleWidgetEnabled(rowLayout.right.id) },
                                        onUpdateConfig = { cfg -> onUpdateWidgetConfig(rowLayout.right.id, cfg) },
                                        onRefreshWeather = { onRefreshWeather(null) },
                                        onRefreshMarket = onRefreshMarket,
                                        onRefreshPhoto = onRefreshPhoto,
                                        modifier = Modifier.weight(1f)
                                    )
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showWidgetStore) {
        WidgetStoreAndHomeConfigDialog(
            widgets = widgets,
            hasWallpaper = settings.homeWallpaperPath.isNotBlank(),
            wallpaperDim = settings.homeWallpaperDim,
            isDownloadingWallpaper = isDownloadingWallpaper,
            onInstallAndEnableWidget = onInstallAndEnableWidget,
            onToggleWidgetEnabled = onToggleWidgetEnabled,
            onUninstallWidget = onUninstallWidget,
            onDownloadRandomWallpaper = onDownloadWallpaper,
            onToggleWallpaperDim = onToggleWallpaperDim,
            onClearWallpaper = onClearWallpaper,
            onDismiss = { showWidgetStore = false }
        )
    }

    if (showAddFavoriteDialog) {
        AddFavoriteSiteDialog(
            onAdd = onAddFavorite,
            onDismiss = { showAddFavoriteDialog = false }
        )
    }

    if (showEditGreetingDialog) {
        EditTextInputDialog(
            title = stringResource(R.string.edit_greeting_title),
            label = stringResource(R.string.greeting_message_label),
            initialValue = settings.homeGreetingText,
            testTag = "greeting_text_input",
            onSave = onUpdateGreeting,
            onDismiss = { showEditGreetingDialog = false }
        )
    }

    if (showEditWeatherCityDialog) {
        val weatherWidget = widgets.firstOrNull { it.type == HomeWidgetType.WEATHER }
        val currentCity = remember(weatherWidget, weatherCache) {
            weatherCache?.city ?: extractConfigString(weatherWidget?.configJson, "city", "Tehran")
        }
        EditTextInputDialog(
            title = stringResource(R.string.weather_city_title),
            label = stringResource(R.string.weather_city_label),
            initialValue = currentCity,
            testTag = "weather_city_input",
            onSave = { city -> onRefreshWeather(city) },
            onDismiss = { showEditWeatherCityDialog = false }
        )
    }
}

@Composable
private fun FavoritesLauncherGrid(
    favorites: List<HomeFavoriteSite>,
    editMode: Boolean,
    hasWallpaper: Boolean,
    onOpenSite: (String) -> Unit,
    onRemoveFavorite: (String) -> Unit,
    onOpenAddDialog: () -> Unit
) {
    val surfaceBg = if (hasWallpaper) {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.84f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val totalSlots = favorites.size + 1
    val itemsPerRow = 4
    val rows = (0 until totalSlots).chunked(itemsPerRow)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        rows.forEach { rowIndices ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                for (col in 0 until itemsPerRow) {
                    val idx = rowIndices.getOrNull(col)
                    if (idx == null) {
                        Spacer(modifier = Modifier.weight(1f))
                    } else if (idx < favorites.size) {
                        val fav = favorites[idx]
                        val accent = FAVORITE_PALETTE[fav.colorIndex.mod(FAVORITE_PALETTE.size)]
                        Box(modifier = Modifier.weight(1f)) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onOpenSite(fav.url) }
                                    .padding(vertical = 6.dp, horizontal = 2.dp)
                                    .testTag("home_favorite_${idx}"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    modifier = Modifier.size(52.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    color = surfaceBg,
                                    tonalElevation = 2.dp
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(accent.copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = fav.title.firstOrNull()?.uppercaseChar()?.toString() ?: "W",
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                                color = accent
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = fav.title,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                            if (editMode) {
                                Surface(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(end = 6.dp)
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .clickable { onRemoveFavorite(fav.id) }
                                        .testTag("remove_favorite_${idx}"),
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.error
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.widget_remove_cd),
                                            tint = MaterialTheme.colorScheme.onError,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(onClick = onOpenAddDialog)
                                .padding(vertical = 6.dp, horizontal = 2.dp)
                                .testTag("home_add_favorite_btn"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                modifier = Modifier.size(52.dp),
                                shape = RoundedCornerShape(16.dp),
                                color = surfaceBg,
                                tonalElevation = 1.dp
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = stringResource(R.string.add_favorite_title),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.add_site_short),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RenderWidgetTile(
    widget: HomeWidgetItem,
    editMode: Boolean,
    hasWallpaper: Boolean,
    settings: BrowserSettings,
    telemetry: SystemTelemetrySnapshot,
    weatherCache: WeatherSnapshot?,
    marketCaches: Map<String, MarketChartSnapshot>,
    isSyncingWidget: Boolean,
    onEditGreeting: () -> Unit,
    onEditWeatherCity: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onToggleSpan: () -> Unit,
    onRemove: () -> Unit,
    onUpdateConfig: (String) -> Unit,
    onRefreshWeather: () -> Unit,
    onRefreshMarket: (String?) -> Unit,
    onRefreshPhoto: () -> Unit,
    modifier: Modifier = Modifier
) {
    HomeWidgetCardFrame(
        widget = widget,
        editMode = editMode,
        hasWallpaper = hasWallpaper,
        onMoveUp = onMoveUp,
        onMoveDown = onMoveDown,
        onToggleSpan = onToggleSpan,
        onRemove = onRemove,
        modifier = modifier
    ) {
        when (widget.type) {
            HomeWidgetType.GREETING -> GreetingWidgetContent(
                greetingText = settings.homeGreetingText,
                onEditGreeting = onEditGreeting
            )
            HomeWidgetType.CLOCK -> ClockWidgetContent()
            HomeWidgetType.WEATHER -> {
                val city = extractConfigString(widget.configJson, "city", "Tehran")
                WeatherWidgetContent(
                    weather = weatherCache,
                    configuredCity = city,
                    isSyncing = isSyncingWidget,
                    onSyncWeather = onRefreshWeather,
                    onEditCity = onEditWeatherCity
                )
            }
            HomeWidgetType.MEMORY_RAM -> RamMonitorWidgetContent(telemetry = telemetry)
            HomeWidgetType.BATTERY_CPU -> BatteryCpuWidgetContent(telemetry = telemetry)
            HomeWidgetType.MARKET_CHART -> {
                val symbol = extractConfigString(widget.configJson, "symbol", "EUR/USD")
                MarketChartWidgetContent(
                    selectedSymbol = symbol,
                    snapshot = marketCaches[symbol],
                    isSyncing = isSyncingWidget,
                    onSelectSymbol = { nextSym ->
                        val nextCfg = JSONObject().put("symbol", nextSym).toString()
                        onUpdateConfig(nextCfg)
                        if (!marketCaches.containsKey(nextSym)) {
                            onRefreshMarket(nextSym)
                        }
                    },
                    onSyncSymbol = { sym -> onRefreshMarket(sym) }
                )
            }
            HomeWidgetType.PHOTO_FRAME -> PhotoFrameWidgetContent(
                configJson = widget.configJson,
                isSyncing = isSyncingWidget,
                onRefreshPhoto = onRefreshPhoto
            )
        }
    }
}

private fun packWidgetsIntoRows(widgets: List<HomeWidgetItem>): List<WidgetRowLayout> {
    val rows = mutableListOf<WidgetRowLayout>()
    var pendingHalf: HomeWidgetItem? = null
    for (item in widgets) {
        if (item.spanFullWidth) {
            if (pendingHalf != null) {
                rows.add(WidgetRowLayout.PairRow(pendingHalf, null))
                pendingHalf = null
            }
            rows.add(WidgetRowLayout.Full(item))
        } else {
            if (pendingHalf == null) {
                pendingHalf = item
            } else {
                rows.add(WidgetRowLayout.PairRow(pendingHalf, item))
                pendingHalf = null
            }
        }
    }
    if (pendingHalf != null) {
        rows.add(WidgetRowLayout.PairRow(pendingHalf, null))
    }
    return rows
}

private fun extractConfigString(raw: String?, key: String, fallback: String): String {
    if (raw.isNullOrBlank()) return fallback
    return runCatching { JSONObject(raw).optString(key).ifBlank { fallback } }.getOrDefault(fallback)
}
