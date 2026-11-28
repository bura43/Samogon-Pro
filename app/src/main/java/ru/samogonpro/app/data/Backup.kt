package ru.samogonpro.app.data

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.MessageDigest
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import ru.samogonpro.app.domain.Record
import ru.samogonpro.app.domain.Recipe

private const val FORMAT = "samogon-pro"
private const val VERSION = 1
private const val MAX_BYTES = 24 * 1024 * 1024

@Serializable
private data class Envelope(val format: String, val version: Int, val scope: String, val sha256: String, val payload: String)

internal object Backup {
    private val serializer = ListSerializer(Record.serializer())

    fun encode(records: List<Record>, recipes: Boolean): ByteArray {
        validateCollection(records)
        require(!recipes || records.all { it is Recipe })
        val payload = journalJson.encodeToString(serializer, records)
        val scope = if (recipes) "recipes" else "journal"
        val data = journalJson.encodeToString(Envelope.serializer(), Envelope(FORMAT, VERSION, scope, digest(scope, payload), payload))
            .toByteArray(Charsets.UTF_8)
        require(data.size <= MAX_BYTES) { "Размер копии превышает 24 МБ." }
        return data
    }

    fun decode(input: InputStream, recipes: Boolean): List<Record> {
        val buffer = ByteArray(8192)
        val data = ByteArrayOutputStream()
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            require(data.size() + count <= MAX_BYTES) { "Размер копии превышает 24 МБ." }
            data.write(buffer, 0, count)
        }
        val envelope = journalJson.decodeFromString(Envelope.serializer(), data.toString("UTF-8"))
        val scope = if (recipes) "recipes" else "journal"
        require(envelope.format == FORMAT && envelope.version == VERSION && envelope.scope == scope) { "Неподдерживаемый формат или тип файла." }
        require(envelope.sha256 == digest(scope, envelope.payload)) { "Контрольная сумма не совпадает. Файл повреждён." }
        val records = journalJson.decodeFromString(serializer, envelope.payload)
        require(!recipes || records.all { it is Recipe }) { "Файл содержит данные помимо рецептов." }
        validateCollection(records)
        return records
    }

    private fun digest(scope: String, payload: String) = MessageDigest.getInstance("SHA-256")
        .digest("$FORMAT\n$VERSION\n$scope\n$payload".toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
}
