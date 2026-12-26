package ru.fourpda.client

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ru.fourpda.client.data.ForumSearchUrl

@Composable
fun ForumSearchScreen(modifier: Modifier = Modifier, onOpenSearch: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    Column(modifier.fillMaxSize().padding(16.dp)) {
        Text("Поиск по форуму", style = MaterialTheme.typography.titleLarge)
        Text(
            "Поиск откроется на сайте 4PDA внутри приложения.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it; validationError = null },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Ключевые слова") },
            singleLine = true
        )
        validationError?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
        }
        Button(
            onClick = {
                runCatching { ForumSearchUrl.forAllForums(query) }
                    .onSuccess(onOpenSearch)
                    .onFailure { validationError = it.message ?: "Проверьте запрос" }
            },
            enabled = query.trim().length >= 3,
            modifier = Modifier.padding(top = 12.dp)
        ) { Text("Искать") }
    }
}
