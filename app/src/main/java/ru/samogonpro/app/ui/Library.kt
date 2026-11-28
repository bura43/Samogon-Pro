package ru.samogonpro.app.ui

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import ru.samogonpro.app.data.Settings
import ru.samogonpro.app.domain.*

@Composable
fun RecipesPage(recipes: List<Recipe>, model: AppModel, go: (String) -> Unit) = Screen {
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }
    var favorites by rememberSaveable { mutableStateOf(false) }
    val categories = listOf("") + recipes.map { it.category }.filter(String::isNotBlank).distinct().sorted()
    Button({ go("recipe/new") }) { Text("Новый рецепт") }
    Entry("Название или ингредиент", query, { query = it })
    Choice("Категория", category.takeIf { it in categories }.orEmpty(), categories, { it.ifEmpty { "Все категории" } }) {
        category = it
    }
    Toggle("Только избранные", favorites) { favorites = it }
    val shown = recipes.filter {
        (!favorites || it.favorite) && (category.isBlank() || it.category == category) &&
            (it.title.contains(query.trim(), true) || it.ingredients.any { item -> item.name.contains(query.trim(), true) })
    }
    if (shown.isEmpty()) Empty(if (recipes.isEmpty()) "Добавьте собственный рецепт или импортируйте файл." else "Рецепты не найдены.")
    shown.forEach { recipe ->
        val details = listOfNotNull(recipe.category.takeIf(String::isNotBlank), recipe.liters?.let { "${formatted(it, 3)} л" },
            recipe.rating?.let { "Оценка $it/5" }, "В избранном".takeIf { recipe.favorite }).joinToString(" · ")
        ActionRow(recipe.title, details) { go("recipe/${recipe.id}") }
    }
    Section("Перенос рецептов")
    ImportButton(model, recipes = true)
    ReportButtons(model, "recepty", recipes = true)
}

@Composable
fun RecipePage(state: MutableState<Recipe>, existing: Boolean, model: AppModel, go: (String) -> Unit, back: () -> Unit) = Screen {
    var draft by state
    val form = rememberForm(mapOf("title" to draft.title, "category" to draft.category, "liters" to numeric(draft.liters),
        "notes" to draft.notes, "rating" to numeric(draft.rating)))
    var confirmation by rememberSaveable { mutableStateOf(false) }
    var scaling by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf("") }
    val read = {
        draft.copy(title = form.required("title", "Название рецепта"), category = form.text("category"),
            liters = form.number("liters", "Выход", min = 1e-9), notes = form.text("notes"), rating = form.rating())
    }

    Heading(if (existing) draft.title else "Новый рецепт")
    FormField(form, "title", "Название рецепта")
    FormField(form, "category", "Категория")
    FormField(form, "liters", "Выход по рецепту", "л", number = true)
    FormField(form, "rating", "Оценка рецепта", "из 5", number = true)
    FormField(form, "notes", "Заметки и способ приготовления", multiline = true)
    Toggle("Избранный рецепт", draft.favorite) { draft = draft.copy(favorite = it) }
    ItemsEditor("Ингредиенты", "Добавить ингредиент", draft.ingredients,
        { draft = draft.copy(ingredients = it) }, { it.name to "${formatted(it.quantity, 4)} ${it.unit}" },
        editor = { item, dismiss, save, remove -> IngredientEditor(item, dismiss, save, remove) })
    if ((decimal(form.text("liters")) ?: 0.0) > 0 && draft.ingredients.isNotEmpty()) {
        OutlinedButton({ scaling = true }) { Text("Масштабировать ингредиенты") }
    }
    PhotoSection(draft.photos, model) { draft = draft.copy(photos = it) }
    if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
    Actions {
        Button({
            try { model.save(read(), back) } catch (failure: IllegalArgumentException) { error = failure.message.orEmpty() }
        }) { Text("Сохранить рецепт") }
        if (existing) {
            TextButton({ confirmation = true }) { Text("Удалить") }
        }
        OutlinedButton({
            try {
                val source = read()
                val path = "project/new/${source.id}"
                model.draft(path) {
                    Project(title = source.title, material = source.category, plannedLiters = source.liters,
                        notes = source.notes, ingredients = source.ingredients, photos = source.photos)
                }
                go(path)
            } catch (failure: IllegalArgumentException) { error = failure.message.orEmpty() }
        }) { Text("Создать партию") }
    }
    if (existing) ReportButtons(model, "recept", recipes = true, selection = setOf(draft.id))
    if (confirmation) Confirm("Удалить рецепт?", draft.title, "Удалить", { confirmation = false }) { model.delete(draft, back) }
    if (scaling) {
        val scale = rememberForm()
        val old = decimal(form.text("liters"))
        val candidate = decimal(scale.text("target"))
        val source = draft.copy(liters = old)
        val preview = if (candidate != null && candidate > 0 && old != null && old > 0) source.scaled(candidate) else emptyList()
        EditDialog("Масштабировать рецепт", { scaling = false }, { next: Double ->
            draft = draft.copy(ingredients = source.scaled(next))
            form.fields["liters"] = numeric(next)
            scaling = false
        }, {
            val target = checkNotNull(scale.number("target", "Новый выход", min = 1e-9, required = true))
            require(source.scaled(target).all { it.quantity <= 1e9 }) { "Количество ингредиентов превышает допустимый диапазон." }
            target
        }) {
            FormField(scale, "target", "Новый выход", "л", number = true)
            preview.forEach { Muted("${it.name} · ${formatted(it.quantity, 4)} ${it.unit}") }
            Muted("Изменения сохранятся после нажатия «Сохранить рецепт».")
        }
    }
}
