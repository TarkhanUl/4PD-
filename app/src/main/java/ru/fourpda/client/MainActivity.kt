package ru.fourpda.client

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.fourpda.client.data.ForumHttpClient
import ru.fourpda.client.data.ForumHtml
import ru.fourpda.client.data.ForumSection
import ru.fourpda.client.data.ForumTopic
import ru.fourpda.client.data.ForumPost

private data class ForumLoadResult(
    val title: String,
    val sections: List<ForumSection>,
    val topics: List<ForumTopic>,
    val posts: List<ForumPost>,
    val isTopicPage: Boolean
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { FourPdaApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FourPdaApp() {
    val labels = listOf("Лента", "Форум", "Поиск", "QMS", "Профиль")
    val icons = listOf(
        Icons.Default.Home, Icons.Default.Home, Icons.Default.Search,
        Icons.Default.Person, Icons.Default.Person
    )
    var selected by rememberSaveable { mutableIntStateOf(1) }
    var feedVisited by rememberSaveable { mutableStateOf(false) }
    var forumVisited by rememberSaveable { mutableStateOf(true) }
    var searchVisited by rememberSaveable { mutableStateOf(false) }
    var qmsVisited by rememberSaveable { mutableStateOf(false) }
    var profileVisited by rememberSaveable { mutableStateOf(false) }
    var forumStartUrl by rememberSaveable { mutableStateOf("https://4pda.to/forum/index.php") }
    var feedUrl by rememberSaveable { mutableStateOf("https://4pda.to/news/") }
    var qmsUrl by rememberSaveable { mutableStateOf("https://4pda.to/forum/index.php?act=qms") }
    val profileHomeUrl = "https://4pda.to/forum/index.php?act=UserCP"
    var profileUrl by rememberSaveable { mutableStateOf(profileHomeUrl) }
    var loginInProgress by rememberSaveable { mutableStateOf(false) }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = androidx.compose.ui.graphics.Color(0xFF64B5F6),
        secondary = androidx.compose.ui.graphics.Color(0xFF90CAF9)
    )) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("4PDA™") },
                    actions = {
                        TextButton(onClick = {
                            profileUrl = "https://4pda.to/forum/index.php?act=auth"
                            loginInProgress = true
                            selected = 4
                            profileVisited = true
                        }) { Text("Войти") }
                    }
                )
            },
            bottomBar = {
                NavigationBar {
                    labels.forEachIndexed { index, label ->
                        NavigationBarItem(
                            selected = selected == index,
                            onClick = {
                                selected = index
                                when (index) {
                                    0 -> feedVisited = true
                                    1 -> forumVisited = true
                                    2 -> searchVisited = true
                                    3 -> qmsVisited = true
                                    4 -> profileVisited = true
                                }
                            },
                            icon = { Icon(icons[index], contentDescription = label) },
                            label = { Text(label) }
                        )
                    }
                }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                if (feedVisited) {
                    ForumBrowserScreen(
                        initialUrl = feedUrl,
                        modifier = if (selected == 0) Modifier.fillMaxSize() else Modifier.size(0.dp),
                        active = selected == 0,
                        onUrlChanged = { feedUrl = it },
                        onUserProfileFound = { profileUrl = it }
                    )
                }
                if (forumVisited) {
                    ForumBrowserScreen(
                        initialUrl = forumStartUrl,
                        modifier = if (selected == 1) Modifier.fillMaxSize() else Modifier.size(0.dp),
                        active = selected == 1,
                        onUrlChanged = { forumStartUrl = it },
                        onUserProfileFound = { profileUrl = it }
                    )
                }
                if (searchVisited) {
                    ForumSearchScreen(
                        modifier = if (selected == 2) Modifier.fillMaxSize() else Modifier.size(0.dp),
                        currentUrl = forumStartUrl,
                        onOpenSearch = { url ->
                            forumStartUrl = url
                            forumVisited = true
                            selected = 1
                        }
                    )
                }
                if (qmsVisited) {
                    ForumBrowserScreen(
                        initialUrl = qmsUrl,
                        modifier = if (selected == 3) Modifier.fillMaxSize() else Modifier.size(0.dp),
                        active = selected == 3,
                        onUrlChanged = { qmsUrl = it },
                        onUserProfileFound = { profileUrl = it }
                    )
                }
                if (profileVisited) {
                    ForumBrowserScreen(
                        initialUrl = profileUrl,
                        modifier = if (selected == 4) Modifier.fillMaxSize() else Modifier.size(0.dp),
                        active = selected == 4,
                        onUserProfileFound = { profileUrl = it },
                        onUrlChanged = { url ->
                            val isNewsLanding = url.startsWith("https://4pda.to/news/")
                            if (loginInProgress && isNewsLanding) {
                                // Авторизация могла вернуть на главную новостей.
                                // Не подменяем личный профиль адресом панели управления:
                                // ссылка showuser=... будет обнаружена отдельно из шапки страницы.
                                loginInProgress = false
                            } else if (url.contains("act=UserCP") || url.contains("showuser=")) {
                                loginInProgress = false
                                profileUrl = url
                            } else if (!loginInProgress && !isNewsLanding) {
                                profileUrl = url
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ForumScreen(
    modifier: Modifier = Modifier,
    initialUrl: String = "https://4pda.to/forum/index.php"
) {
    val client = remember { ForumHttpClient() }
    var currentUrl by remember(initialUrl) { mutableStateOf(initialUrl) }
    var currentTitle by remember { mutableStateOf("Форум") }
    var sections by remember { mutableStateOf<List<ForumSection>>(emptyList()) }
    var topics by remember { mutableStateOf<List<ForumTopic>>(emptyList()) }
    var posts by remember { mutableStateOf<List<ForumPost>>(emptyList()) }
    var isTopicPage by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    val history = remember { mutableStateListOf<Pair<String, String>>() }

    LaunchedEffect(currentUrl, reloadKey) {
        loading = true
        error = null
        try {
            val result = withContext(Dispatchers.IO) {
                val document = client.getDocument(currentUrl)
                val topicPage = currentUrl.contains("showtopic=")
                val sectionPage = currentUrl.contains("showforum=")
                ForumLoadResult(
                    title = ForumHtml.pageTitle(document),
                    sections = if (!sectionPage && !topicPage) ForumHtml.sections(document) else emptyList(),
                    topics = if (sectionPage) ForumHtml.topics(document) else emptyList(),
                    posts = if (topicPage) ForumHtml.posts(document) else emptyList(),
                    isTopicPage = topicPage
                )
            }

            currentTitle = result.title
            sections = result.sections
            topics = result.topics
            posts = result.posts
            isTopicPage = result.isTopicPage

            if ((!isTopicPage && sections.isEmpty() && topics.isEmpty()) ||
                (isTopicPage && posts.isEmpty())) {
                error = when {
                    isTopicPage -> "Не удалось распознать сообщения. Возможно, изменилась разметка форума."
                    currentUrl.contains("showforum=") -> "Не удалось найти темы на этой странице. Возможно, изменилась разметка форума."
                    else -> "Не удалось найти разделы форума."
                }
            }
        } catch (exception: Exception) {
            error = exception.message ?: "Не удалось загрузить форум"
        } finally {
            loading = false
        }
    }

    BackHandler(enabled = history.isNotEmpty()) {
        val previous = history.removeAt(history.lastIndex)
        currentUrl = previous.first
        currentTitle = previous.second
    }

    Column(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (history.isNotEmpty()) {
                TextButton(onClick = {
                    val previous = history.removeAt(history.lastIndex)
                    currentUrl = previous.first
                    currentTitle = previous.second
                }) { Text("← Назад") }
            }
            Text(
                if (history.isEmpty()) "Разделы форума" else currentTitle,
                style = MaterialTheme.typography.titleLarge
            )
        }

        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            error != null -> Column(
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(error!!, style = MaterialTheme.typography.bodyMedium)
                Button(onClick = { reloadKey++ }, modifier = Modifier.padding(top = 12.dp)) {
                    Text("Повторить")
                }
            }
            isTopicPage -> LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                items(posts, key = { "post-${it.id}" }) { post ->
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().padding(16.dp)) {
                            Text(post.author, style = MaterialTheme.typography.titleMedium)
                            if (post.date.isNotBlank()) {
                                Text(
                                    post.date,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 3.dp, bottom = 10.dp)
                                )
                            } else {
                                Spacer(Modifier.height(8.dp))
                            }
                            ForumPostContent(post.contentHtml)
                        }
                    }
                }
            }
            else -> LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                if (sections.isNotEmpty()) {
                    items(sections, key = { "section-${it.id}" }) { section ->
                        ElevatedCard(
                            onClick = {
                                history.add(currentUrl to currentTitle)
                                currentUrl = section.url
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Home, contentDescription = null)
                                Spacer(Modifier.width(12.dp))
                                Text(section.title, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                } else {
                    items(topics, key = { "topic-${it.id}" }) { topic ->
                        ElevatedCard(
                            onClick = {
                                history.add(currentUrl to currentTitle)
                                currentUrl = topic.url
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Home, contentDescription = null)
                                Spacer(Modifier.width(12.dp))
                                Text(topic.title, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaceholderScreen(title: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.headlineMedium)
            Text("Раздел будет реализован на следующих этапах.", modifier = Modifier.padding(top = 8.dp))
        }
    }
}
