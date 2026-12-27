package com.prismforge.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesomeMotion
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.prismforge.app.R
import com.prismforge.app.model.GalleryFilter
import com.prismforge.app.model.GalleryPhoto
import com.prismforge.app.model.GallerySort
import com.prismforge.app.ui.components.StatusPill
import com.prismforge.app.ui.theme.CardBorder
import com.prismforge.app.ui.theme.CardSurface
import com.prismforge.app.ui.theme.ObsidianBg
import com.prismforge.app.ui.theme.OnPrimaryContainer
import com.prismforge.app.ui.theme.OnSurface
import com.prismforge.app.ui.theme.OnSurfaceVariant
import com.prismforge.app.ui.theme.Primary
import com.prismforge.app.ui.theme.PrimaryContainer

@Composable
fun FullGalleryScreen(
    photos: List<GalleryPhoto>,
    onBack: () -> Unit,
    onOpenPhoto: (GalleryPhoto) -> Unit,
    onOpenBatchEdit: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedFilter by remember { mutableStateOf(GalleryFilter.ALL) }
    var selectedSort by remember { mutableStateOf(GallerySort.RECENT) }
    var searchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val filteredPhotos = remember(photos, selectedFilter, selectedSort, searchQuery) {
        val base = photos.filter { photo ->
            val matchesFilter = when (selectedFilter) {
                GalleryFilter.ALL -> true
                GalleryFilter.RAW_DNG -> photo.formatBadge.equals("RAW", true) || photo.formatBadge.equals("DNG", true)
                GalleryFilter.JPEG -> photo.formatBadge.equals("JPG", true) || photo.formatBadge.equals("JPEG", true)
                GalleryFilter.WEBP -> photo.formatBadge.equals("WEBP", true)
            }
            val matchesQuery = searchQuery.isBlank() ||
                photo.fileName.contains(searchQuery.trim(), ignoreCase = true) ||
                photo.formatBadge.contains(searchQuery.trim(), ignoreCase = true)
            matchesFilter && matchesQuery
        }

        when (selectedSort) {
            GallerySort.RECENT -> base.sortedBy { it.sortOrder }
            GallerySort.NAME -> base.sortedBy { it.fileName }
            GallerySort.RESOLUTION -> base.sortedByDescending { it.megapixels }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = OnSurface
                    )
                }
                Text(
                    text = "All Edits",
                    style = MaterialTheme.typography.titleLarge,
                    color = OnSurface
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                StatusPill(label = stringResource(R.string.on_device))
                IconButton(onClick = onOpenBatchEdit) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesomeMotion,
                        contentDescription = "Batch edit photos",
                        tint = Primary
                    )
                }
                IconButton(onClick = { searchVisible = !searchVisible }) {
                    Icon(
                        imageVector = if (searchVisible) Icons.Outlined.Close else Icons.Outlined.Search,
                        contentDescription = "Search local photos",
                        tint = OnSurfaceVariant
                    )
                }
                Surface(
                    color = ObsidianBg,
                    shape = CircleShape
                ) {
                    IconButton(onClick = { sortMenuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Outlined.SwapVert,
                            contentDescription = "Sort photos",
                            tint = OnSurfaceVariant
                        )
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false },
                        modifier = Modifier.background(CardSurface)
                    ) {
                        GallerySort.entries.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = option.label,
                                        color = if (option == selectedSort) Primary else OnSurface
                                    )
                                },
                                onClick = {
                                    selectedSort = option
                                    sortMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }
        }

        if (searchVisible) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search filename or format…", color = OnSurfaceVariant) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = CardSurface,
                    unfocusedContainerColor = CardSurface,
                    focusedBorderColor = Primary,
                    unfocusedBorderColor = CardBorder,
                    focusedTextColor = OnSurface,
                    unfocusedTextColor = OnSurface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        // Format Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GalleryFilter.entries.forEach { filter ->
                val isSelected = filter == selectedFilter
                val label = if (filter == GalleryFilter.ALL) "All (${photos.size})" else filter.label
                Surface(
                    modifier = Modifier.clickable { selectedFilter = filter },
                    shape = CircleShape,
                    color = if (isSelected) PrimaryContainer else CardSurface,
                    border = if (isSelected) null else BorderStroke(1.dp, CardBorder)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) OnPrimaryContainer else OnSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }

        // 2-Column Photo Grid
        if (filteredPhotos.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "No matching local photos",
                    style = MaterialTheme.typography.titleMedium,
                    color = OnSurface
                )
                Text(
                    text = "Try switching the format filter or clearing your search.",
                    style = MaterialTheme.typography.bodySmall,
                    color = OnSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 160.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp, top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredPhotos, key = { it.id }) { photo ->
                    RecentEditCard(
                        photo = photo,
                        onClick = { onOpenPhoto(photo) }
                    )
                }
            }
        }
    }
}
