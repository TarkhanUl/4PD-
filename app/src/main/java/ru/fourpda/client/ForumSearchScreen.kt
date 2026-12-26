package ru.fourpda.client

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ru.fourpda.client.data.ForumSearchUrl

@Composable
fun ForumSearchScreen(
    modifier: Modifier = Modifier,
    currentUrl: String,
    onOpenSearch: (String) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    var author by rememberSaveable { mutableStateOf("") }
    var scope by remember(currentUrl) { mutableStateOf(ForumSearchUrl.detectScope(currentUrl)) }
    var source by rememberSaveable { mutableStateOf("all") }
    var result by rememberSaveable { mutableStateOf("topics") }
    var sort by rememberSaveable { mutableStateOf("rel") }
    var error by remember { mutableStateOf<String?>(null) }

    val canSearch = query.trim().length >= 3 || author.trim().length >= 3

    Column(modifier.fillMaxSize().padding(16.dp)) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Поиск", style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(
                value = query, onValueChange = { query = it; error = null },
                modifier = Modifier.fillMaxWidth(), label = { Text("Что ищем") },
                placeholder = { Text("Название, приложение, ошибка…") }, singleLine = true
            )
            OutlinedTextField(
                value = author, onValueChange = { author = it; error = null },
                modifier = Modifier.fillMaxWidth(), label = { Text("Автор (необязательно)") }, singleLine = true
            )

            Text("Где искать", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = scope == "all", onClick = { scope = "all" }, label = { Text("Везде") })
                FilterChip(
                    selected = scope == "topic", onClick = { scope = "topic" },
                    enabled = ForumSearchUrl.contextId(currentUrl, "topic") != null,
                    label = { Text("В теме") }
                )
                FilterChip(
                    selected = scope == "forum", onClick = { scope = "forum" },
                    enabled = ForumSearchUrl.contextId(currentUrl, "forum") != null,
                    label = { Text("В разделе") }
                )
            }

            Text("Искать", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = source == "all", onClick = { source = "all" }, label = { Text("Везде") })
                FilterChip(selected = source == "tit", onClick = { source = "tit" }, label = { Text("В заголовках") })
                FilterChip(selected = source == "pst", onClick = { source = "pst" }, label = { Text("В сообщениях") })
            }

            Text("Показывать", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = result == "topics", onClick = { result = "topics" }, label = { Text("Темы") })
                FilterChip(selected = result == "posts", onClick = { result = "posts" }, label = { Text("Сообщения") })
            }

            Text("Сортировка", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = sort == "rel", onClick = { sort = "rel" }, label = { Text("По релевантности") })
                FilterChip(selected = sort == "dd", onClick = { sort = "dd" }, label = { Text("По дате") })
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }

        Button(
            onClick = {
                runCatching {
                    ForumSearchUrl.build(query, author, scope, currentUrl, source, result, sort)
                }.onSuccess(onOpenSearch)
                    .onFailure { error = it.message ?: "Не удалось подготовить поиск" }
            },
            enabled = canSearch,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
        ) { Text("Найти") }
    }
}
