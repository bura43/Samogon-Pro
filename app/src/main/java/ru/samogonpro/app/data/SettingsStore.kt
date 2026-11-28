package ru.samogonpro.app.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.store by preferencesDataStore("settings")

enum class Widget(val label: String) {
    QUICK("Быстрые расчёты"), FAVORITES("Избранные калькуляторы"), PROJECTS("Активные партии"),
    HISTORY("Последние вычисления"), JOURNAL("Записи дневника"), TOTALS("Расходы и себестоимость")
}

data class Settings(
    val theme: String = "system",
    val dynamic: Boolean = false,
    val currency: String = "₽",
    val precision: Int = 2,
    val units: String = "base",
    val notifications: Boolean = false,
    val favorites: Set<String> = emptySet(),
    val widgets: List<Widget> = Widget.entries.toList(),
    val hidden: Set<Widget> = emptySet()
)

@Singleton
class SettingsStore @Inject constructor(@ApplicationContext context: Context) {
    private val store = context.store
    private val theme = stringPreferencesKey("theme")
    private val dynamic = booleanPreferencesKey("dynamic")
    private val currency = stringPreferencesKey("currency")
    private val precision = intPreferencesKey("precision")
    private val units = stringPreferencesKey("units")
    private val notifications = booleanPreferencesKey("notifications")
    private val favorites = stringSetPreferencesKey("calculator_favorites")
    private val order = stringPreferencesKey("widget_order")
    private val hidden = stringSetPreferencesKey("hidden_widgets")

    val settings = store.data.catch { error ->
        if (error is IOException) emit(emptyPreferences()) else throw error
    }.map { value ->
        val widgets = value[order].orEmpty().split(',').mapNotNull { name -> Widget.entries.find { it.name == name } }
        Settings(value[theme] ?: "system", value[dynamic] ?: false, value[currency] ?: "₽",
            (value[precision] ?: 2).coerceIn(0, 6), value[units] ?: "base", value[notifications] ?: false,
            value[favorites].orEmpty(), (widgets + Widget.entries).distinct(),
            Widget.entries.filter { it.name in value[hidden].orEmpty() }.toSet())
    }

    suspend fun setTheme(value: String) { store.edit { it[theme] = value } }
    suspend fun setDynamic(value: Boolean) { store.edit { it[dynamic] = value } }
    suspend fun setCurrency(value: String) { store.edit { it[currency] = value } }
    suspend fun setPrecision(value: Int) { store.edit { it[precision] = value } }
    suspend fun setUnits(value: String) { store.edit { it[units] = value } }
    suspend fun setNotifications(value: Boolean) { store.edit { it[notifications] = value } }
    suspend fun toggleFavorite(id: String) {
        store.edit {
            val previous = it[favorites].orEmpty()
            it[favorites] = if (id in previous) previous - id else previous + id
        }
    }
    suspend fun setOrder(value: List<Widget>) { store.edit { it[order] = value.joinToString(",") { w -> w.name } } }
    suspend fun toggleWidget(widget: Widget) {
        store.edit {
            val previous = it[hidden].orEmpty()
            it[hidden] = if (widget.name in previous) previous - widget.name else previous + widget.name
        }
    }
}
