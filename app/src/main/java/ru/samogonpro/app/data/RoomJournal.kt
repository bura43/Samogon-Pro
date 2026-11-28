package ru.samogonpro.app.data

import androidx.room.withTransaction
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import ru.samogonpro.app.domain.*

internal val journalJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    classDiscriminator = "_record"
}

@Singleton
class RoomJournal @Inject constructor(private val db: JournalDatabase) : JournalRepository {
    private val dao = db.records()

    override val records = dao.observe().map { rows -> rows.map { decode(it) } }.flowOn(Dispatchers.Default)
    override suspend fun snapshot(): List<Record> = withContext(Dispatchers.IO) { dao.snapshot().map { decode(it) } }
    override suspend fun get(id: String): Record? = withContext(Dispatchers.IO) { dao.get(id)?.let(::decode) }

    override suspend fun save(record: Record) = withContext(Dispatchers.IO) {
        validateRecord(record)
        db.withTransaction {
            val previous = dao.get(record.id)?.let(::decode)
            require(previous == null || previous::class == record::class) { "Идентификатор уже используется." }
            if (record is History && record.projectId != null) {
                require(dao.get(record.projectId)?.kind == "project") { "Партия больше не существует." }
            }
            dao.upsert(encode(record))
        }
    }

    override suspend fun delete(record: Record) = withContext(Dispatchers.IO) {
        db.withTransaction {
            dao.delete(record.id)
            if (record is Project) {
                val histories = dao.snapshot().filter { it.kind == "history" }.map { decode(it) as History }
                dao.upsertAll(histories.filter { it.projectId == record.id }.map { encode(it.copy(projectId = null)) })
            }
        }
    }

    override suspend fun clearHistory() = dao.clearHistory()

    override suspend fun restore(records: List<Record>) = withContext(Dispatchers.IO) {
        validateCollection(records)
        db.withTransaction {
            dao.clear()
            dao.upsertAll(records.map(::encode))
        }
    }

    override suspend fun importRecipes(recipes: List<Recipe>) = withContext(Dispatchers.IO) {
        validateCollection(recipes)
        db.withTransaction {
            val copies = recipes.map { if (dao.get(it.id) == null) it else it.copy(id = newId()) }
            dao.upsertAll(copies.map(::encode))
        }
    }

    private fun decode(entity: RecordEntity): Record = journalJson.decodeFromString<Record>(entity.payload)

    private fun encode(record: Record): RecordEntity {
        val kind = when (record) {
            is Project -> "project"
            is Recipe -> "recipe"
            is Equipment -> "equipment"
            is Tariff -> "tariff"
            is History -> "history"
        }
        val payload = journalJson.encodeToString(Record.serializer(), record)
        require(payload.toByteArray(Charsets.UTF_8).size <= 1_300_000) {
            "Слишком много текста и фотографий в одной записи."
        }
        return RecordEntity(record.id, kind, record.created, payload)
    }
}
