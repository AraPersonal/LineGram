package com.linegram.android.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.linegram.android.core.ayu.AyuSettings
import com.linegram.android.core.media.MediaPipeline
import com.linegram.android.data.model.ChatFolderTab
import com.linegram.android.data.model.ChatListItem
import com.linegram.android.ui.components.ChatAvatar
import com.linegram.android.ui.components.ReadStatusTicks
import com.linegram.android.ui.components.TypingDotsIndicator
import com.linegram.android.ui.theme.GhostAccent
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi

@Composable
fun ChatListScreen(
    chats: List<ChatListItem>,
    searchResults: List<ChatListItem>?,
    folders: List<ChatFolderTab>,
    activeFolder: ChatFolderTab,
    ayuSettings: AyuSettings,
    pauseOffscreenAnim: Boolean,
    userLabel: String?,
    connectionState: TdApi.ConnectionState?,
    fileUpdateTick: Long,
    mediaPipeline: MediaPipeline,
    onSelectChat: (ChatListItem) -> Unit,
    onSelectFolder: (ChatFolderTab) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onLoadMore: () -> Unit,
    onToggleGhostMode: (Boolean) -> Unit,
    onOpenSavedMessages: () -> Unit,
    onOpenAyuSettings: () -> Unit,
    onOpenPerformance: () -> Unit,
    onCycleTheme: () -> Unit,
    onLogOut: () -> Unit
) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val showFab by remember { derivedStateOf { listState.firstVisibleItemIndex < 3 } }

    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val displayed = searchResults ?: chats

    val statusLabel = when (connectionState) {
        is TdApi.ConnectionStateReady -> if (ayuSettings.ghostModeEnabled) "متصل · حالت روح" else "متصل"
        is TdApi.ConnectionStateConnecting,
        is TdApi.ConnectionStateConnectingToProxy -> "در حال اتصال..."
        is TdApi.ConnectionStateUpdating -> "در حال همگام‌سازی..."
        is TdApi.ConnectionStateWaitingForNetwork -> "بدون اینترنت"
        else -> "LineGram"
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(drawerContainerColor = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Telegram-style profile header
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                            .padding(horizontal = 20.dp, vertical = 28.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = (userLabel?.take(2) ?: "LG").uppercase(),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = userLabel?.ifBlank { "LineGram User" } ?: "LineGram",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (ayuSettings.ghostModeEnabled) GhostAccent else MaterialTheme.colorScheme.primary
                        )
                    }

                    // Quick Ghost Mode Card
                    Surface(
                        color = if (ayuSettings.ghostModeEnabled) {
                            GhostAccent.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VisibilityOff,
                                contentDescription = null,
                                tint = if (ayuSettings.ghostModeEnabled) GhostAccent else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("حالت روح (Ghost)", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                Text(
                                    if (ayuSettings.ghostModeEnabled) "فعال — بی‌ردپا" else "غیرفعال",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = ayuSettings.ghostModeEnabled,
                                onCheckedChange = onToggleGhostMode
                            )
                        }
                    }

                    NavigationDrawerItem(
                        icon = { Icon(Icons.Filled.Bookmark, contentDescription = null) },
                        label = { Text("پیام‌های ذخیره‌شده") },
                        selected = false,
                        onClick = {
                            scope.launch { drawerState.close() }
                            onOpenSavedMessages()
                        },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    NavigationDrawerItem(
                        icon = { Icon(Icons.Filled.Tune, contentDescription = null) },
                        label = { Text("تنظیمات AyuGram") },
                        selected = false,
                        onClick = {
                            scope.launch { drawerState.close() }
                            onOpenAyuSettings()
                        },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    NavigationDrawerItem(
                        icon = { Icon(Icons.Filled.Speed, contentDescription = null) },
                        label = { Text("عملکرد ARM32/ARM64") },
                        selected = false,
                        onClick = {
                            scope.launch { drawerState.close() }
                            onOpenPerformance()
                        },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    NavigationDrawerItem(
                        icon = { Icon(Icons.Filled.DarkMode, contentDescription = null) },
                        label = { Text("پوسته: ${ayuSettings.themeMode.label}") },
                        selected = false,
                        onClick = onCycleTheme,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )

                    Spacer(modifier = Modifier.weight(1f))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    NavigationDrawerItem(
                        icon = { Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                        label = { Text("خروج از حساب", color = MaterialTheme.colorScheme.error) },
                        selected = false,
                        onClick = {
                            scope.launch { drawerState.close() }
                            onLogOut()
                        },
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Filled.Menu, contentDescription = "منو")
                        }
                    },
                    title = {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "LineGram",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                AnimatedVisibility(
                                    visible = ayuSettings.ghostModeEnabled,
                                    enter = scaleIn() + fadeIn(),
                                    exit = scaleOut() + fadeOut()
                                ) {
                                    Surface(
                                        color = GhostAccent.copy(alpha = 0.18f),
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .padding(start = 8.dp)
                                            .clickable { onToggleGhostMode(false) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.Filled.VisibilityOff,
                                                contentDescription = null,
                                                tint = GhostAccent,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "روح",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = GhostAccent,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = { onToggleGhostMode(!ayuSettings.ghostModeEnabled) }) {
                            Icon(
                                imageVector = Icons.Filled.VisibilityOff,
                                contentDescription = "تغییر وضعیت حالت روح",
                                tint = if (ayuSettings.ghostModeEnabled) GhostAccent else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = {
                            searchOpen = !searchOpen
                            if (!searchOpen) {
                                searchQuery = ""
                                onSearchQueryChange("")
                            }
                        }) {
                            Icon(
                                imageVector = if (searchOpen) Icons.Filled.Close else Icons.Filled.Search,
                                contentDescription = if (searchOpen) "بستن جستجو" else "جستجو"
                            )
                        }
                    }
                )
            },
            floatingActionButton = {
                AnimatedVisibility(
                    visible = showFab && !searchOpen,
                    enter = scaleIn() + fadeIn(),
                    exit = scaleOut() + fadeOut()
                ) {
                    FloatingActionButton(
                        onClick = onOpenSavedMessages,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ) {
                        Icon(Icons.Filled.Bookmark, contentDescription = "پیام‌های ذخیره‌شده")
                    }
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                AnimatedVisibility(
                    visible = searchOpen,
                    enter = slideInVertically { -it / 2 } + fadeIn(),
                    exit = slideOutVertically { -it / 2 } + fadeOut()
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = {
                            searchQuery = it
                            onSearchQueryChange(it)
                        },
                        placeholder = { Text("جستجو در چت‌ها...") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }

                if (!searchOpen) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(folders, key = { "${it.isMain}_${it.isArchive}_${it.id}" }) { tab ->
                            val selected = tab == activeFolder
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectFolder(tab) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                label = { Text(tab.title, maxLines = 1) }
                            )
                        }
                    }
                }

                if (displayed.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (searchResults != null) "نتیجه‌ای پیدا نشد" else "در حال بارگذاری چت‌ها...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(
                            items = displayed,
                            key = { _, item -> item.id },
                            contentType = { _, _ -> "chat_row" }
                        ) { index, item ->
                            if (searchResults == null && index >= displayed.size - 8) {
                                LaunchedEffect(displayed.size) { onLoadMore() }
                            }

                            ChatRow(
                                item = item,
                                animateTyping = !pauseOffscreenAnim,
                                mediaPipeline = mediaPipeline,
                                fileUpdateTick = fileUpdateTick,
                                onClick = { onSelectChat(item) }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 76.dp),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatRow(
    item: ChatListItem,
    animateTyping: Boolean,
    mediaPipeline: MediaPipeline,
    fileUpdateTick: Long,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ChatAvatar(
            chatId = item.id,
            initials = item.initials,
            accentIndex = item.accentIndex,
            photoFile = item.photoFile,
            minithumbnail = item.minithumbnail,
            mediaPipeline = mediaPipeline,
            fileUpdateTick = fileUpdateTick,
            size = 50.dp,
            isOnline = item.isOnline
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (item.isSecret) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "گفتگوی مخفی",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(15.dp)
                            .padding(end = 3.dp)
                    )
                }
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                if (item.isLastOutgoing && item.typingLabel == null) {
                    ReadStatusTicks(
                        isSending = item.isLastSending,
                        isFailed = false,
                        isRead = item.isLastRead,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                }
                Text(
                    text = item.formattedTime,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (item.unreadCount > 0) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            Spacer(modifier = Modifier.height(3.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val typing = item.typingLabel
                if (typing != null) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TypingDotsIndicator(animate = animateTyping)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = typing,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Text(
                        text = item.previewText.ifBlank { " " },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (item.isPinned) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Filled.PushPin,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }

                AnimatedContent(
                    targetState = item.unreadCount,
                    transitionSpec = { (scaleIn() + fadeIn()) togetherWith (scaleOut() + fadeOut()) },
                    label = "unread_badge"
                ) { count ->
                    if (count > 0) {
                        Box(
                            modifier = Modifier
                                .padding(start = 6.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (count > 99) "99+" else count.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(0.dp))
                    }
                }
            }
        }
    }
}
