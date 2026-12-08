package com.aibokey.keyboard.ui.languages

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aibokey.keyboard.appContainer
import com.aibokey.keyboard.languages.Language
import com.aibokey.keyboard.languages.LanguageSection
import com.aibokey.keyboard.languages.LanguageSelection
import com.aibokey.keyboard.languages.Languages
import com.aibokey.keyboard.languages.Quality
import com.aibokey.keyboard.settings.UserSettings
import com.aibokey.keyboard.ui.components.AppScaffold
import kotlinx.coroutines.launch

/** Searchable list with favorites and recents. [selected] is a language code or [Languages.AUTO]. */
@Composable
fun LanguagePickerContent(
    languages: List<Language>,
    favorites: Set<String>,
    recents: List<String>,
    selected: String?,
    includeAuto: Boolean,
    onSelect: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val groups = remember(languages, favorites, recents, query) {
        LanguageSelection.groups(languages, favorites, recents, query)
    }
    Column(modifier) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            placeholder = { Text("Search languages") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        LazyColumn(Modifier.fillMaxSize()) {
            if (includeAuto && query.isBlank()) {
                item(key = "auto") {
                    ListItem(
                        headlineContent = { Text("Detect automatically") },
                        supportingContent = { Text("The translation service identifies the language") },
                        leadingContent = { Icon(Icons.Filled.AutoAwesome, contentDescription = null) },
                        trailingContent = { if (selected == Languages.AUTO) Icon(Icons.Filled.Check, contentDescription = "Selected") },
                        modifier = Modifier.clickable { onSelect(Languages.AUTO) },
                    )
                }
            }
            if (groups.isEmpty()) {
                item { Text("No matching languages", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.secondary) }
            }
            for (group in groups) {
                item(key = "h-${group.section}") {
                    Text(
                        text = when (group.section) {
                            LanguageSection.FAVORITES -> "Favorites"
                            LanguageSection.RECENT -> "Recently used"
                            LanguageSection.ALL -> "All languages"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
                    )
                }
                items(group.languages, key = { "${group.section}-${it.code}" }) { lang ->
                    val favorite = lang.code in favorites
                    ListItem(
                        headlineContent = { Text(lang.name) },
                        supportingContent = {
                            val extra = if (lang.quality == Quality.LIMITED) " · quality may be limited" else ""
                            Text("${lang.nativeName} · ${lang.code}$extra")
                        },
                        leadingContent = { if (lang.code == selected) Icon(Icons.Filled.Check, contentDescription = "Selected") },
                        trailingContent = {
                            IconButton(onClick = { onToggleFavorite(lang.code) }) {
                                Icon(
                                    if (favorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                    contentDescription = if (favorite) "Remove ${lang.name} from favorites" else "Add ${lang.name} to favorites",
                                )
                            }
                        },
                        modifier = Modifier.clickable { onSelect(lang.code) },
                    )
                }
            }
        }
    }
}

enum class PickerRole { SOURCE, TARGET }

/** Full-screen picker that edits the default keyboard languages. */
@Composable
fun LanguagePickerScreen(role: PickerRole, onDone: () -> Unit) {
    val container = LocalContext.current.appContainer
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle(UserSettings())
    val catalog by container.languageRepository.catalog.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    AppScaffold(title = if (role == PickerRole.SOURCE) "Translate from" else "Translate into", onBack = onDone) { padding ->
        LanguagePickerContent(
            languages = catalog.languages,
            favorites = settings.favorites,
            recents = settings.recents,
            selected = if (role == PickerRole.SOURCE) (if (settings.autoDetect) Languages.AUTO else settings.sourceLanguage) else settings.targetLanguage,
            includeAuto = role == PickerRole.SOURCE && catalog.autoDetection,
            onSelect = { code ->
                scope.launch {
                    when {
                        code == Languages.AUTO -> container.settingsRepository.setAutoDetect(true)
                        role == PickerRole.SOURCE -> container.settingsRepository.setSourceLanguage(code)
                        else -> container.settingsRepository.setTargetLanguage(code)
                    }
                    onDone()
                }
            },
            onToggleFavorite = { code -> scope.launch { container.settingsRepository.toggleFavorite(code) } },
            modifier = Modifier.padding(padding),
        )
    }
}
