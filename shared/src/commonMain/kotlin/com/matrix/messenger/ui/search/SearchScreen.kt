package com.matrix.messenger.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.matrix.messenger.data.model.SearchResultItem
import com.matrix.messenger.i18n.rememberAppStrings
import com.matrix.messenger.ui.components.TimeFormat
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    onNavigateBack: () -> Unit,
    onOpenRoom: (String) -> Unit,
    viewModel: SearchViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val strings = rememberAppStrings()
    var filtersExpanded by remember { mutableStateOf(false) }
    var roomMenuExpanded by remember { mutableStateOf(false) }
    var dateMenuExpanded by remember { mutableStateOf(false) }

    val selectedRoomName = uiState.rooms.firstOrNull { it.roomId == uiState.roomId }?.name

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.searchMessages) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = strings.back)
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            OutlinedTextField(
                value = uiState.query,
                onValueChange = viewModel::onQueryChange,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text(strings.searchAllChatsPlaceholder) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = MaterialTheme.shapes.extraLarge
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { filtersExpanded = !filtersExpanded }) {
                    Icon(Icons.Default.FilterList, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.searchFilters)
                }
                if (filtersExpanded) {
                    Box {
                        TextButton(onClick = { roomMenuExpanded = true }) {
                            Text(selectedRoomName ?: strings.searchFilterAllRooms)
                        }
                        DropdownMenu(
                            expanded = roomMenuExpanded,
                            onDismissRequest = { roomMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(strings.searchFilterAllRooms) },
                                onClick = {
                                    roomMenuExpanded = false
                                    viewModel.setRoomFilter(null)
                                }
                            )
                            uiState.rooms.forEach { room ->
                                DropdownMenuItem(
                                    text = { Text(room.name ?: room.roomId) },
                                    onClick = {
                                        roomMenuExpanded = false
                                        viewModel.setRoomFilter(room.roomId)
                                    }
                                )
                            }
                        }
                    }
                    Box {
                        TextButton(onClick = { dateMenuExpanded = true }) {
                            Text(
                                when (uiState.dateRange) {
                                    SearchDateRange.ANY -> strings.searchDateAny
                                    SearchDateRange.TODAY -> strings.searchDateToday
                                    SearchDateRange.WEEK -> strings.searchDateWeek
                                    SearchDateRange.MONTH -> strings.searchDateMonth
                                }
                            )
                        }
                        DropdownMenu(
                            expanded = dateMenuExpanded,
                            onDismissRequest = { dateMenuExpanded = false }
                        ) {
                            SearchDateRange.entries.forEach { range ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            when (range) {
                                                SearchDateRange.ANY -> strings.searchDateAny
                                                SearchDateRange.TODAY -> strings.searchDateToday
                                                SearchDateRange.WEEK -> strings.searchDateWeek
                                                SearchDateRange.MONTH -> strings.searchDateMonth
                                            }
                                        )
                                    },
                                    onClick = {
                                        dateMenuExpanded = false
                                        viewModel.setDateRange(range)
                                    }
                                )
                            }
                        }
                    }
                    TextButton(onClick = viewModel::clearFilters) { Text(strings.searchClearFilters) }
                }
            }
            if (filtersExpanded) {
                OutlinedTextField(
                    value = uiState.senderQuery,
                    onValueChange = viewModel::setSenderFilter,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    placeholder = { Text(strings.searchFilterSender) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.extraLarge
                )
            }
            when {
                uiState.isSearching -> Text(
                    text = strings.searching,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
                uiState.error != null -> Text(
                    text = uiState.error!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(16.dp)
                )
                uiState.searched && uiState.visibleResults.isEmpty() -> Text(
                    text = strings.nothingFound,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
                else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(
                        items = uiState.visibleResults,
                        key = { it.eventId }
                    ) { item ->
                        SearchResultRow(item = item, onClick = { onOpenRoom(item.roomId) })
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultRow(item: SearchResultItem, onClick: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = item.roomName ?: item.roomId,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = TimeFormat.listLabel(item.timestamp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "${item.senderName?.substringBefore(":") ?: "?"}: ${item.body}",
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
