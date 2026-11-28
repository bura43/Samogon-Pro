package ru.samogonpro.app.domain

import kotlinx.coroutines.flow.Flow

interface JournalRepository {
    val records: Flow<List<Record>>
    suspend fun snapshot(): List<Record>
    suspend fun get(id: String): Record?
    suspend fun save(record: Record)
    suspend fun delete(record: Record)
    suspend fun clearHistory()
    suspend fun restore(records: List<Record>)
    suspend fun importRecipes(recipes: List<Recipe>)
}
