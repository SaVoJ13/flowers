package com.flowers.app.ui.plants

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.res.stringResource
import com.flowers.app.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.flowers.app.data.image.AppPhotoPathResolver
import com.flowers.app.data.image.PhotoPathResolution
import com.flowers.app.data.image.PhotoScope
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.ui.components.FlowersPrimaryPillButton
import com.flowers.app.ui.components.FlowersSurfaceCard
import com.flowers.app.ui.components.StatusDotWithLabel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

private val PillShape = RoundedCornerShape(999.dp)

@Composable
fun PlantsListScreen(
    viewModel: PlantsViewModel,
    onNavigateToAddPlant: () -> Unit,
    onNavigateToPlantDetail: (Long) -> Unit
) {
    val uiState by viewModel.listUiState.collectAsState()
    PlantsListContent(
        plants = uiState.plants,
        rooms = uiState.rooms,
        selectedRoom = uiState.selectedRoom,
        onRoomSelected = viewModel::onRoomSelected,
        onNavigateToAddPlant = onNavigateToAddPlant,
        onNavigateToPlantDetail = onNavigateToPlantDetail
    )
}

@Composable
fun PlantsListContent(
    plants: List<PlantEntity>,
    rooms: List<String>,
    selectedRoom: String,
    onRoomSelected: (String) -> Unit,
    onNavigateToAddPlant: () -> Unit,
    onNavigateToPlantDetail: (Long) -> Unit
) {
    var isSearchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val filteredPlants = remember(plants, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            plants
        } else {
            plants.filter { plant ->
                plant.customName.contains(q, ignoreCase = true) ||
                    plant.roomLocation.contains(q, ignoreCase = true) ||
                    (plant.speciesName?.contains(q, ignoreCase = true) == true)
            }
        }
    }

    val countLabel = pluralStringResource(
        R.plurals.plants_count_label,
        filteredPlants.size,
        filteredPlants.size
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.plants_title),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = countLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (plants.isNotEmpty() || isSearchVisible) {
                    IconButton(
                        onClick = {
                            isSearchVisible = !isSearchVisible
                            if (!isSearchVisible) searchQuery = ""
                        },
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("plants_search_toggle")
                    ) {
                        Icon(
                            imageVector = if (isSearchVisible) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = if (isSearchVisible) {
                                stringResource(R.string.plants_search_close_cd)
                            } else {
                                stringResource(R.string.plants_search_open_cd)
                            },
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }

            if (isSearchVisible) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(stringResource(R.string.plants_search_placeholder)) },
                    singleLine = true,
                    shape = PillShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 8.dp)
                        .testTag("plants_search_input")
                )
            }

            // Room Filter Chips
            if (rooms.size > 1) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 8.dp)
                ) {
                    items(rooms) { room ->
                        val selected = selectedRoom == room
                        val roomLabel = if (room == PlantsViewModel.ROOM_ALL) {
                            stringResource(R.string.plants_filter_all)
                        } else {
                            RoomLocationLocalizer.localizedRoomName(room)
                        }
                        FilterChip(
                            selected = selected,
                            onClick = { onRoomSelected(room) },
                            shape = PillShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            label = { Text(roomLabel, maxLines = 1) }
                        )
                    }
                }
            }

            if (filteredPlants.isEmpty()) {
                val isFiltered = selectedRoom != PlantsViewModel.ROOM_ALL || searchQuery.isNotBlank()
                EmptyPlantsState(
                    isFiltered = isFiltered,
                    searchQuery = searchQuery,
                    selectedRoom = RoomLocationLocalizer.localizedRoomName(selectedRoom),
                    onAddPlantClicked = onNavigateToAddPlant,
                    onResetFiltersClicked = {
                        searchQuery = ""
                        onRoomSelected(PlantsViewModel.ROOM_ALL)
                    }
                )
            } else {
                val fontScale = LocalDensity.current.fontScale
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val columns = if (maxWidth < 340.dp || fontScale >= 1.6f) 1 else 2
                    val horizontalPadding = if (maxWidth < 340.dp) 12.dp else 16.dp

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("plants_grid"),
                        contentPadding = PaddingValues(
                            start = horizontalPadding,
                            end = horizontalPadding,
                            top = 4.dp,
                            bottom = 96.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(filteredPlants, key = { it.id }) { plant ->
                            PlantGridCard(
                                plant = plant,
                                onClick = { onNavigateToPlantDetail(plant.id) }
                            )
                        }
                        item(span = { GridItemSpan(columns) }) {
                            Box(modifier = Modifier.padding(top = 4.dp)) {
                                FlowersPrimaryPillButton(
                                    text = stringResource(R.string.plants_add_cta),
                                    onClick = onNavigateToAddPlant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("plants_add_button")
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlantGridCard(
    plant: PlantEntity,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val resolver = remember(context) { AppPhotoPathResolver(context.filesDir) }
    val photoResolution = remember(plant.photoUri, resolver) {
        val uri = plant.photoUri
        when {
            uri.isNullOrBlank() -> null
            uri.startsWith("content://") -> uri
            else -> resolver.resolve(uri, PhotoScope.PLANT_OR_DIAGNOSIS)
        }
    }
    val resolvedModel: Any? = when (photoResolution) {
        is String -> photoResolution
        is PhotoPathResolution.Resolved -> photoResolution.file
        else -> null
    }
    val hasBrokenPhoto = !plant.photoUri.isNullOrBlank() && resolvedModel == null

    val todayCheckLabel = stringResource(R.string.plants_status_check_today)
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val diffDays = remember(plant.nextCheckDate, today) {
        val targetDate = Instant.ofEpochMilli(plant.nextCheckDate).atZone(zone).toLocalDate()
        ChronoUnit.DAYS.between(today, targetDate)
    }
    val statusText = if (diffDays <= 0L) {
        todayCheckLabel
    } else {
        stringResource(R.string.plants_status_check_in_days, diffDays.toInt())
    }

    FlowersSurfaceCard(
        modifier = Modifier
            .semantics {
                onClick(label = plant.customName) {
                    onClick()
                    true
                }
            }
            .pointerInput(plant.id) {
                detectTapGestures(onTap = { onClick() })
            }
            .testTag("plant_card_${plant.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (resolvedModel != null) {
                AsyncImage(
                    model = resolvedModel,
                    contentDescription = plant.customName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 3f)
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 3f)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (hasBrokenPhoto) Icons.Default.BrokenImage else Icons.Default.Eco,
                        contentDescription = if (hasBrokenPhoto) stringResource(R.string.photo_missing_placeholder) else null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = plant.customName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                StatusDotWithLabel(
                    label = "${RoomLocationLocalizer.localizedRoomName(plant.roomLocation)} • $statusText",
                    dotColor = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun EmptyPlantsState(
    isFiltered: Boolean,
    searchQuery: String,
    selectedRoom: String,
    onAddPlantClicked: () -> Unit,
    onResetFiltersClicked: () -> Unit
) {
    val hasSearch = searchQuery.isNotBlank()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        FlowersSurfaceCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Eco,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(34.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = when {
                        hasSearch -> stringResource(R.string.plants_search_empty_title)
                        isFiltered -> stringResource(R.string.plants_filter_empty_title, selectedRoom)
                        else -> stringResource(R.string.empty_plants_title)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = when {
                        hasSearch -> stringResource(R.string.plants_search_empty_body, searchQuery.trim())
                        isFiltered -> stringResource(R.string.plants_filter_empty_body)
                        else -> stringResource(R.string.plants_empty_body)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(20.dp))
                FlowersPrimaryPillButton(
                    text = if (isFiltered) {
                        stringResource(R.string.plants_search_show_all)
                    } else {
                        stringResource(R.string.empty_plants_add_first)
                    },
                    onClick = if (isFiltered) onResetFiltersClicked else onAddPlantClicked,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
