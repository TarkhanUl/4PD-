package ru.fourpda.client

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
    val sections = listOf(
        "Android — устройства и прошивки",
        "Программы и игры",
        "Обсуждение новостей",
        "Помощь и поддержка",
        "Разработка для Android"
    )
    Column(modifier.fillMaxSize().padding(16.dp)) {
        Text("Форум", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Стартовая версия клиента. Подключение к реальным разделам форума будет следующим этапом.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 8.dp, bottom = 16.dp)
        )
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(sections) { name ->
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Text(name, Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium)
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
