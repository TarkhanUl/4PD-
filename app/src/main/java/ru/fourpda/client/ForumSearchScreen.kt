package ru.fourpda.client

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.fourpda.client.data.ForumHtml
import ru.fourpda.client.data.ForumHttpClient
import ru.fourpda.client.data.ForumTopic
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

@Composable
fun ForumSearchScreen(
    modifier: Modifier = Modifier,
    onOpenTopic: (String) -> Unit
) {
    val client = remember { ForumHttpClient() }
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<ForumTopic>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text("Поиск по форуму", style = MaterialTheme.typography.titleLarge)
        Text(
            "Поиск выполняется на самом 4PDA. Введите не менее трёх символов.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Ключевые слова") },
            singleLine = true
        )
        Button(
            onClick = {
                val term = query.trim()
                if (term.length >= 3) {
                    scope.launch {
                        loading = true
                        searched = true
                        error = null
                        results = emptyList()
                        try {
                            results = withContext(Dispatchers.IO) {
                                val encoded = URLEncoder.encode(term, StandardCharsets.UTF_8.name())
                                val document = client.getDocument(
                                    "forum/index.php?act=search&source=all&forums=all&subforums=1&query=$encoded"
                                )
                                ForumHtml.topics(document)
                            }
                            if (results.isEmpty()) {
                                error = "Подходящих тем не найдено. Попробуйте изменить запрос."
                            }
                        } catch (exception: Exception) {
                            error = exception.message ?: "Не удалось выполнить поиск"
                        } finally {
                            loading = false
                        }
                    }
                }
            },
            enabled = query.trim().length >= 3 && !loading,
            modifier = Modifier.padding(top = 10.dp)
        ) {
            Text("Искать")
        }

        if (loading) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator()
                Text("Ищем на 4PDA…", modifier = Modifier.padding(top = 10.dp))
            }
        } else if (error != null) {
            Text(
                error!!,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 20.dp)
            )
        } else if (searched && results.isNotEmpty()) {
            Text(
                "Найденные темы: ${results.size}",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(vertical = 12.dp)
            )
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                items(results, key = { it.id }) { topic ->
                    ElevatedCard(
                        onClick = { onOpenTopic(topic.url) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            topic.title,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
        }
    }
}
