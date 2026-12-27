package ru.fourpda.client

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.fourpda.client.data.NativeSiteRepository
import ru.fourpda.client.data.NewsCard
import ru.fourpda.client.data.NewsArticleData
import ru.fourpda.client.data.UserProfileData
import ru.fourpda.client.data.QmsContactData
import ru.fourpda.client.data.QmsThreadData
import ru.fourpda.client.data.QmsMessageData

@Composable
internal fun NewsScreen(repository: NativeSiteRepository, modifier: Modifier = Modifier) {
    var news by remember { mutableStateOf<List<NewsCard>>(emptyList()) }
    var selected by remember { mutableStateOf<NewsCard?>(null) }
    var article by remember { mutableStateOf<NewsArticleData?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }

    LaunchedEffect(selected?.url, refresh) {
        loading = true
        error = null
        val result = runCatching {
            withContext(Dispatchers.IO) {
                if (selected == null) repository.loadNews() else repository.loadArticle(selected!!.url)
            }
        }
        result.onSuccess {
            if (selected == null) {
                @Suppress("UNCHECKED_CAST")
                news = it as List<NewsCard>
                article = null
            } else {
                article = it as NewsArticleData
            }
        }.onFailure { error = it.message ?: "Не удалось загрузить страницу" }
        loading = false
    }

    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (selected != null) {
                IconButton(onClick = { selected = null; error = null }) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Назад")
                }
            }
            Text(if (selected == null) "Новости 4PDA" else selected!!.title,
                style = MaterialTheme.typography.titleLarge, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            IconButton(onClick = { refresh++ }) { Icon(Icons.Default.Refresh, contentDescription = "Обновить") }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let {
            Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(it, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = { refresh++ }) { Text("Повторить") }
            }
        }
        if (selected == null) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(news, key = { it.id }) { item ->
                    ElevatedCard(Modifier.fillMaxWidth().clickable { selected = item }) {
                        Column {
                            if (item.imageUrl.isNotBlank()) {
                                AsyncImage(item.imageUrl, null, contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxWidth().heightIn(max = 190.dp))
                            }
                            Column(Modifier.padding(14.dp)) {
                                Text(item.title, style = MaterialTheme.typography.titleMedium)
                                if (item.excerpt.isNotBlank()) Text(item.excerpt, maxLines = 3,
                                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                                val meta = listOf(item.date, item.author).filter { it.isNotBlank() }.joinToString(" · ")
                                if (meta.isNotBlank()) Text(meta, style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                            }
                        }
                    }
                }
                if (news.isEmpty() && !loading && error == null) item {
                    Text("В полученной разметке новости не найдены.", modifier = Modifier.padding(12.dp))
                }
            }
        } else {
            article?.let { data ->
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
                    item {
                        Text(data.title, style = MaterialTheme.typography.headlineSmall)
                        val meta = listOf(data.date, data.author).filter { it.isNotBlank() }.joinToString(" · ")
                        if (meta.isNotBlank()) Text(meta, style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp))
                        if (data.imageUrl.isNotBlank()) AsyncImage(data.imageUrl, null,
                            contentScale = ContentScale.FillWidth, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp))
                        if (data.contentHtml.isNotBlank()) ForumPostContent(data.contentHtml)
                        else Text("Содержимое статьи пока не удалось распознать.")
                    }
                }
            }
        }
    }
}

@Composable
internal fun ProfileScreen(
    profileUrl: String,
    repository: NativeSiteRepository,
    modifier: Modifier = Modifier,
    onOpenQms: () -> Unit
) {
    var profile by remember { mutableStateOf<UserProfileData?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }

    LaunchedEffect(profileUrl, refresh) {
        loading = true
        error = null
        profile = null
        runCatching { withContext(Dispatchers.IO) { repository.loadProfile(profileUrl) } }
            .onSuccess { profile = it }
            .onFailure { error = it.message ?: "Не удалось загрузить профиль" }
        loading = false
    }

    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Мой профиль", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            IconButton(onClick = { refresh++ }) { Icon(Icons.Default.Refresh, contentDescription = "Обновить профиль") }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let {
            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(it, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = { refresh++ }) { Text("Повторить") }
            }
        }
        profile?.let { data ->
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    ElevatedCard(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (data.avatarUrl.isNotBlank()) AsyncImage(data.avatarUrl, "Аватар",
                                modifier = Modifier.size(68.dp), contentScale = ContentScale.Crop)
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(data.nickname.ifBlank { "Профиль пользователя" }, style = MaterialTheme.typography.titleLarge)
                                if (data.status.isNotBlank()) Text(data.status)
                                if (data.group.isNotBlank()) Text(data.group, style = MaterialTheme.typography.labelSmall)
                                Text("ID: " + data.id, style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        TextButton(onClick = onOpenQms, modifier = Modifier.padding(start = 8.dp)) { Text("Открыть QMS") }
                    }
                }
                if (data.rows.isNotEmpty()) item {
                    ElevatedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            Text("Информация и статистика", style = MaterialTheme.typography.titleMedium)
                            data.rows.forEach { row ->
                                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(row.label, style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                                    Text(row.value, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
                if (data.contacts.isNotEmpty()) item {
                    ElevatedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            Text("Контакты", style = MaterialTheme.typography.titleMedium)
                            data.contacts.forEach { Text(it.title + ": " + it.url, style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(top = 6.dp)) }
                        }
                    }
                }
                if (data.aboutHtml.isNotBlank()) item {
                    ElevatedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            Text("О пользователе", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(8.dp))
                            ForumPostContent(data.aboutHtml)
                        }
                    }
                }
                if (data.signatureHtml.isNotBlank()) item {
                    ElevatedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            Text("Подпись", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(8.dp))
                            ForumPostContent(data.signatureHtml)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun QmsScreen(
    userId: String?,
    repository: NativeSiteRepository,
    modifier: Modifier = Modifier,
    onLoginRequired: () -> Unit
) {
    var contacts by remember { mutableStateOf<List<QmsContactData>>(emptyList()) }
    var threads by remember { mutableStateOf<List<QmsThreadData>>(emptyList()) }
    var messages by remember { mutableStateOf<List<QmsMessageData>>(emptyList()) }
    var contactId by rememberSaveable { mutableStateOf<String?>(null) }
    var threadId by rememberSaveable { mutableStateOf<String?>(null) }
    var draft by rememberSaveable { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(userId, contactId, threadId, refresh) {
        if (userId.isNullOrBlank()) return@LaunchedEffect
        loading = true
        error = null
        runCatching {
            withContext(Dispatchers.IO) {
                when {
                    contactId == null -> repository.loadQmsContacts()
                    threadId == null -> repository.loadQmsThreads(contactId!!)
                    else -> repository.loadQmsMessages(contactId!!, threadId!!)
                }
            }
        }.onSuccess { value ->
            when {
                contactId == null -> {
                    @Suppress("UNCHECKED_CAST")
                    contacts = value as List<QmsContactData>
                }
                threadId == null -> {
                    @Suppress("UNCHECKED_CAST")
                    threads = value as List<QmsThreadData>
                }
                else -> {
                    @Suppress("UNCHECKED_CAST")
                    messages = value as List<QmsMessageData>
                }
            }
        }.onFailure { error = it.message ?: "Не удалось загрузить QMS" }
        loading = false
    }

    BackHandler(enabled = contactId != null || threadId != null) {
        if (threadId != null) { threadId = null; messages = emptyList(); draft = "" }
        else { contactId = null; threads = emptyList() }
        error = null
    }

    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (contactId != null) IconButton(onClick = {
                if (threadId != null) { threadId = null; messages = emptyList(); draft = "" }
                else { contactId = null; threads = emptyList() }
            }) { Icon(Icons.Default.ArrowBack, contentDescription = "Назад") }
            val heading = when {
                threadId != null -> threads.firstOrNull { it.id == threadId }?.title ?: "Диалог"
                contactId != null -> contacts.firstOrNull { it.id == contactId }?.nickname ?: "Диалоги"
                else -> "Личные сообщения"
            }
            Text(heading, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            IconButton(onClick = { refresh++ }) { Icon(Icons.Default.Refresh, contentDescription = "Обновить") }
        }
        if (userId.isNullOrBlank()) {
            Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                Text("Для работы с QMS необходимо войти в аккаунт 4PDA.")
                Button(onClick = onLoginRequired, modifier = Modifier.padding(top = 12.dp)) { Text("Войти") }
            }
        } else {
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            error?.let {
                Column(Modifier.fillMaxWidth().padding(10.dp)) {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { refresh++ }) { Text("Повторить") }
                }
            }
            when {
                threadId != null -> {
                    LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(messages, key = { it.id }) { message ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = if (message.mine) Arrangement.End else Arrangement.Start) {
                                ElevatedCard(Modifier.fillMaxWidth(0.88f),
                                    colors = CardDefaults.elevatedCardColors(containerColor =
                                        if (message.mine) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant)) {
                                    Column(Modifier.padding(10.dp)) {
                                        ForumPostContent(message.html)
                                        if (message.date.isNotBlank()) Text(message.date, style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.align(Alignment.End).padding(top = 5.dp))
                                    }
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.Bottom) {
                        OutlinedTextField(draft, { draft = it }, modifier = Modifier.weight(1f),
                            placeholder = { Text("Сообщение") }, maxLines = 4)
                        IconButton(enabled = draft.isNotBlank() && !sending, onClick = {
                            val mid = contactId ?: return@IconButton
                            val tid = threadId ?: return@IconButton
                            val text = draft
                            sending = true
                            scope.launch {
                                runCatching { withContext(Dispatchers.IO) { repository.sendQmsMessage(mid, tid, text) } }
                                    .onSuccess { result ->
                                        draft = ""
                                        messages = if (result.isNotEmpty()) result else withContext(Dispatchers.IO) {
                                            repository.loadQmsMessages(mid, tid)
                                        }
                                    }
                                    .onFailure { error = it.message ?: "Не удалось отправить сообщение" }
                                sending = false
                            }
                        }) {
                            if (sending) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            else Icon(Icons.Default.Send, contentDescription = "Отправить")
                        }
                    }
                }
                contactId != null -> {
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(threads, key = { it.id }) { thread ->
                            ElevatedCard(onClick = { threadId = thread.id; messages = emptyList(); error = null },
                                modifier = Modifier.fillMaxWidth()) {
                                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(thread.title, style = MaterialTheme.typography.titleMedium)
                                        if (thread.count > 0) Text("Сообщений: " + thread.count, style = MaterialTheme.typography.labelSmall)
                                    }
                                    if (thread.unread > 0) Badge { Text(thread.unread.toString()) }
                                }
                            }
                        }
                        if (threads.isEmpty() && !loading && error == null) item { Text("Диалоги не найдены.") }
                    }
                }
                else -> {
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(contacts, key = { it.id }) { contact ->
                            ElevatedCard(onClick = { contactId = contact.id; threads = emptyList(); error = null },
                                modifier = Modifier.fillMaxWidth()) {
                                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (contact.avatarUrl.isNotBlank()) AsyncImage(contact.avatarUrl, null, modifier = Modifier.size(44.dp))
                                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                        Text(contact.nickname, style = MaterialTheme.typography.titleMedium)
                                        Text("ID: " + contact.id, style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (contact.unread > 0) Badge { Text(contact.unread.toString()) }
                                }
                            }
                        }
                        if (contacts.isEmpty() && !loading && error == null) item { Text("Контакты QMS не найдены.") }
                    }
                }
            }
        }
    }
}