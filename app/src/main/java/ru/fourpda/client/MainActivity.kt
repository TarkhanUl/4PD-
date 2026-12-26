package ru.fourpda.client

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.fourpda.client.data.ForumHttpClient
import ru.fourpda.client.data.ForumHtml
import ru.fourpda.client.data.ForumSection
import ru.fourpda.client.data.ForumTopic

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
        Icons.Default.Home, Icons.Default.Forum, Icons.Default.Search,
        Icons.Default.Mail, Icons.Default.Person
    )
    var selected by remember { mutableIntStateOf(1) }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = androidx.compose.ui.graphics.Color(0xFF64B5F6),
        secondary = androidx.compose.ui.graphics.Color(0xFF90CAF9)
    )) {
        Scaffold(
            topBar = { TopAppBar(title = { Text("4PDA™") }) },
            bottomBar = {
                NavigationBar {
                    labels.forEachIndexed { index, label ->
                        NavigationBarItem(
                            selected = selected == index,
                            onClick = { selected = index },
                            icon = { Icon(icons[index], contentDescription = label) },
                            label = { Text(label) }
                        )
                    }
                }
            }
        ) { padding ->
            when (selected) {
                1 -> ForumScreen(Modifier.padding(padding))
                else -> PlaceholderScreen(labels[selected], Modifier.padding(padding))
            }
        }
    }
}

@Composable
private fun ForumScreen(modifier: Modifier = Modifier) {
    val client = remember { ForumHttpClient() }
    var currentUrl by remember { mutableStateOf("https://4pda.to/forum/index.php") }
    var currentTitle by remember { mutableStateOf("Форум") }
    var sections by remember { mutableStateOf<List<ForumSection>>(emptyList()) }
    var topics by remember { mutableStateOf<List<ForumTopic>>(emptyList()) }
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
                Triple(
                    ForumHtml.pageTitle(document),
                    if (!sectionPage && !topicPage) ForumHtml.sections(document) else emptyList(),
                    if (sectionPage) ForumHtml.topics(document) else emptyList()
                ) to topicPage
            }
            currentTitle = result.first.first
            sections = result.first.second
            topics = result.first.third
            isTopicPage = result.second

            if (!isTopicPage && sections.isEmpty() && topics.isEmpty()) {
                error = if (currentUrl.contains("showforum=")) {
                    "Не удалось найти темы на этой странице. Возможно, изменилась разметка форума."
                } else {
                    "Не удалось найти разделы форума."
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
            isTopicPage -> Box(
                Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Тема открывается. Отображение сообщений, цитат и вложений — следующий этап разработки.",
                    style = MaterialTheme.typography.bodyLarge
                )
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
                                Icon(Icons.Default.Forum, contentDescription = null)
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
                                Icon(Icons.Default.Forum, contentDescription = null)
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
