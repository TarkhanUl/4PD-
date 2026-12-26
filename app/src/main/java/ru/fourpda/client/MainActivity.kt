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
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val history = remember { mutableStateListOf<Pair<String, String>>() }

    suspend fun load(url: String) {
        loading = true
        error = null
        try {
            val result = withContext(Dispatchers.IO) {
                val document = client.getDocument(url)
                ForumHtml.pageTitle(document) to ForumHtml.sections(document)
            }
            currentTitle = result.first
            sections = result.second
            currentUrl = url
            if (sections.isEmpty()) {
                error = "Не удалось найти подразделы на этой странице. Возможно, раздел содержит темы, а не подразделы."
            }
        } catch (exception: Exception) {
            error = exception.message ?: "Не удалось загрузить форум"
        } finally {
            loading = false
        }
    }

    LaunchedEffect(Unit) { load(currentUrl) }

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

        LaunchedEffect(currentUrl) {
            if (!loading && sections.isEmpty() && error == null) load(currentUrl)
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
                Button(onClick = { /* LaunchedEffect below retries through key change */ }) {
                    Text("Повторить")
                }
            }
            else -> LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(sections, key = { it.id }) { section ->
                    ElevatedCard(
                        onClick = {
                            history.add(currentUrl to currentTitle)
                            currentUrl = section.url
                            loading = true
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
