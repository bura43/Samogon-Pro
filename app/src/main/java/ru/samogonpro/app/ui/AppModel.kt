package ru.samogonpro.app.ui

import android.net.Uri
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ru.samogonpro.app.data.*
import ru.samogonpro.app.domain.*

@HiltViewModel
class AppModel @Inject constructor(
    private val repository: JournalRepository,
    val preferences: SettingsStore,
    private val files: Files,
    private val reminders: Reminders
) : ViewModel() {
    val records = repository.records.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val settings = preferences.settings.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())
    private val notices = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = notices.asSharedFlow()
    private val mutation = Mutex()
    private val drafts = mutableMapOf<String, MutableState<out Record>>()

    @Suppress("UNCHECKED_CAST")
    fun <T : Record> draft(path: String, initial: () -> T): MutableState<T> =
        drafts.getOrPut(path) { mutableStateOf(initial()) } as MutableState<T>

    fun discardDraft(path: String) { drafts.remove(path) }

    fun save(record: Record, onSaved: () -> Unit = {}) = action {
        mutation.withLock {
            repository.save(record)
            if (record is Project) reminders.update(record, preferences.settings.first().notifications)
        }
        notices.emit("Сохранено")
        onSaved()
    }

    fun delete(record: Record, onDeleted: () -> Unit = {}) = action {
        mutation.withLock {
            repository.delete(record)
            if (record is Project) reminders.cancel(record.id)
        }
        notices.emit("Запись удалена")
        onDeleted()
    }

    fun clearHistory() = action {
        mutation.withLock { repository.clearHistory() }
        notices.emit("История очищена")
    }

    fun notifySetting(enabled: Boolean) = action {
        mutation.withLock {
            preferences.setNotifications(enabled)
            repository.snapshot().filterIsInstance<Project>().forEach { reminders.update(it, enabled) }
        }
    }

    fun setting(change: suspend SettingsStore.() -> Unit) = action { preferences.change() }

    fun readPhoto(uri: Uri, result: (String) -> Unit) = action { result(files.photo(uri)) }

    fun export(uri: Uri, format: ExportFormat, recipes: Boolean = false, selection: Set<String>? = null) = action {
        val records = repository.snapshot().filter { (selection == null || it.id in selection) && (!recipes || it is Recipe) }
        files.write(uri, records, format, settings.value.currency, recipes)
        notices.emit("Файл сохранён")
    }

    fun importFile(uri: Uri, recipes: Boolean) = action {
        val data = files.read(uri, recipes)
        mutation.withLock {
            if (recipes) {
                repository.importRecipes(data.filterIsInstance<Recipe>())
            } else {
                val previous = repository.snapshot().filterIsInstance<Project>()
                repository.restore(data)
                val projects = data.filterIsInstance<Project>()
                val retained = projects.map { it.id }.toSet()
                previous.filter { it.id !in retained }.forEach { reminders.cancel(it.id) }
                val enabled = preferences.settings.first().notifications
                projects.forEach { reminders.update(it, enabled) }
            }
        }
        notices.emit(if (recipes) "Рецепты импортированы: ${data.size}" else "Копия восстановлена: ${data.size} записей")
    }

    private fun action(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                val message = error.message?.takeIf { it.length <= 180 && it.any { char -> char in 'А'..'я' } }
                notices.emit(message ?: "Операция не выполнена. Проверьте введённые данные или выбранный файл.")
            }
        }
    }
}
