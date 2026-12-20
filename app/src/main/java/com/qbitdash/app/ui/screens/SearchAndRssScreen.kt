package com.qbitdash.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.qbitdash.app.model.LogEntry
import com.qbitdash.app.model.RssArticleItem
import com.qbitdash.app.model.SearchResultItem
import com.qbitdash.app.util.FormatUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchAndRssScreen(
    useBinaryUnits: Boolean,
    use24HourClock: Boolean = true,
    searchResults: List<SearchResultItem>,
    isSearching: Boolean,
    rssFeeds: List<String>,
    rssArticles: List<RssArticleItem>,
    logs: List<LogEntry>,
    onExecuteSearch: (String) -> Unit,
    onAddTorrentFromUrl: (String) -> Unit,
    onRefreshRss: () -> Unit,
    onAddRssFeed: (String) -> Unit,
    onRefreshLogs: () -> Unit,
    onBack: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var searchInput by rememberSaveable { mutableStateOf("") }
    var rssUrlInput by rememberSaveable { mutableStateOf("") }
    var logSearchQuery by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(selectedTab) {
        if (selectedTab == 1) onRefreshRss()
        if (selectedTab == 2) onRefreshLogs()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("Search, RSS & PC Logs", fontWeight = FontWeight.Bold) },
                actions = {
                    if (selectedTab == 1) {
                        IconButton(onClick = onRefreshRss) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh RSS")
                        }
                    } else if (selectedTab == 2) {
                        IconButton(onClick = onRefreshLogs) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh Logs")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Search Plugins") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("RSS (${rssArticles.size})") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("PC Logs") })
            }

            when (selectedTab) {
                0 -> Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = searchInput,
                            onValueChange = { searchInput = it },
                            label = { Text("Search via PC qBittorrent Plugins") },
                            placeholder = { Text("Ubuntu 24.04…") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            enabled = !isSearching && searchInput.isNotBlank(),
                            onClick = { onExecuteSearch(searchInput) }
                        ) {
                            if (isSearching) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            } else {
                                Icon(Icons.Default.Search, contentDescription = "Search")
                            }
                        }
                    }

                    if (searchResults.isEmpty() && !isSearching) {
                        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Run a query above to search directly through the Python Search Plugins installed on your desktop qBittorrent client, then tap Download to add any result straight to your PC.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 80.dp)
                    ) {
                        items(
                            items = searchResults,
                            key = { "${it.fileUrl}-${it.fileName}" },
                            contentType = { "search-result" }
                        ) { item ->
                            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.padding(14.dp).fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(item.fileName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = "${FormatUtils.formatBytes(item.fileSize, useBinaryUnits)} • Seeds: ${item.nbSeeders} • Peers: ${item.nbLeechers}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (item.siteUrl.isNotBlank()) {
                                            Text(item.siteUrl, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    Button(onClick = { onAddTorrentFromUrl(item.fileUrl) }) {
                                        Icon(Icons.Default.Download, contentDescription = "Download")
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = rssUrlInput,
                            onValueChange = { rssUrlInput = it },
                            label = { Text("Subscribe RSS Feed URL on PC") },
                            placeholder = { Text("https://example.org/rss.xml") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            enabled = rssUrlInput.isNotBlank(),
                            onClick = {
                                onAddRssFeed(rssUrlInput)
                                rssUrlInput = ""
                            }
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Add RSS")
                        }
                    }

                    if (rssFeeds.isNotEmpty()) {
                        Text(
                            text = "Configured Feeds: ${rssFeeds.joinToString(", ")}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 80.dp)
                    ) {
                        items(rssArticles, key = { it.id }, contentType = { "rss-article" }) { art ->
                            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.padding(14.dp).fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(art.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text("${art.feedName} • ${art.date}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (art.torrentUrl.isNotBlank()) {
                                        Button(onClick = { onAddTorrentFromUrl(art.torrentUrl) }) {
                                            Icon(Icons.Default.Download, contentDescription = "Download RSS item")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    val formattedLogs = remember(logs, use24HourClock) {
                        logs.map { entry ->
                            FormattedLogRow(
                                entry = entry,
                                timestampText = FormatUtils.formatLogTimestamp(entry.timestamp, use24HourClock),
                                levelLabel = logTypeLabel(entry.type)
                            )
                        }
                    }
                    val logTerms = remember(logSearchQuery) {
                        val trimmed = logSearchQuery.trim()
                        if (trimmed.isEmpty()) {
                            emptyList()
                        } else {
                            trimmed.split(',')
                                .map { it.trim() }
                                .filter { it.isNotEmpty() }
                        }
                    }
                    val filteredLogs = remember(formattedLogs, logTerms) {
                        if (logTerms.isEmpty()) {
                            formattedLogs
                        } else {
                            formattedLogs.filter { row ->
                                logTerms.any { term ->
                                    row.entry.message.contains(term, ignoreCase = true) ||
                                        row.timestampText.contains(term, ignoreCase = true) ||
                                        row.levelLabel.contains(term, ignoreCase = true)
                                }
                            }
                        }
                    }

                    Column(modifier = Modifier.fillMaxSize()) {
                        OutlinedTextField(
                            value = logSearchQuery,
                            onValueChange = { logSearchQuery = it },
                            placeholder = { Text("Search logs by message, level, or time…") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = {
                                if (logSearchQuery.isNotEmpty()) {
                                    IconButton(onClick = { logSearchQuery = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = "Clear log search")
                                    }
                                }
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        )

                        if (filteredLogs.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    if (logs.isEmpty()) "No execution log entries returned yet."
                                    else "No log entries match \"$logSearchQuery\"."
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(top = 4.dp, bottom = 80.dp)
                            ) {
                                items(filteredLogs, key = { it.entry.id }, contentType = { "log-row" }) { row ->
                                    val entry = row.entry
                                    val tsFormatted = row.timestampText
                                    val levelLabel = row.levelLabel
                                    val levelColor = when (entry.type) {
                                        8 -> MaterialTheme.colorScheme.error
                                        4 -> MaterialTheme.colorScheme.tertiary
                                        2 -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                    Card(modifier = Modifier.fillMaxWidth()) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = levelLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = levelColor
                                                )
                                                if (tsFormatted.isNotBlank()) {
                                                    Text(
                                                        text = tsFormatted,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontFamily = FontFamily.Monospace,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            Text(
                                                text = entry.message,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Immutable
private data class FormattedLogRow(
    val entry: LogEntry,
    val timestampText: String,
    val levelLabel: String
)

private fun logTypeLabel(type: Int): String = when (type) {
    8 -> "CRITICAL"
    4 -> "WARNING"
    2 -> "INFO"
    else -> "NORMAL"
}
