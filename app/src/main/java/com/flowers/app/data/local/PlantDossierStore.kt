package com.flowers.app.data.local

import com.flowers.app.data.remote.PlantSafetyGuardrail
import com.flowers.app.domain.lia.DossierEntry
import com.flowers.app.domain.lia.LiaMoment
import com.flowers.app.domain.lia.LiaDossierOp
import com.flowers.app.domain.lia.PlantDossier
import com.google.gson.Gson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/**
 * Локальне атомарне JSON-сховище досьє рослин. Рослину визначає пара (plantId, plantCreatedAt),
 * щоб досьє не перейшло на іншу рослину з тим самим id. Видалені людиною факти не записуються знову.
 */
class PlantDossierStore(
    private val storageFile: File,
    private val nowProvider: () -> Long = System::currentTimeMillis
) {
    private data class Removed(val plantId: Long, val plantCreatedAt: Long, val text: String)
    private data class Snapshot(val entries: List<DossierEntry>, val removed: List<Removed>)

    private val gson = Gson()
    private val mutex = Mutex()
    private val state = MutableStateFlow(read(storageFile) ?: Snapshot(emptyList(), emptyList()))

    fun observe(plantId: Long, plantCreatedAt: Long): Flow<List<DossierEntry>> =
        state.map { snapshot -> ofPlant(snapshot, plantId, plantCreatedAt) }.distinctUntilChanged()

    fun entries(plantId: Long, plantCreatedAt: Long): List<DossierEntry> = ofPlant(state.value, plantId, plantCreatedAt)

    /** Тексти, які людина прибрала чи виправила. */
    fun removedTexts(plantId: Long, plantCreatedAt: Long): List<String> = state.value.removed
        .filter { it.plantId == plantId && it.plantCreatedAt == plantCreatedAt }.map { it.text }

    private fun ofPlant(snapshot: Snapshot, plantId: Long, plantCreatedAt: Long) = snapshot.entries
        .filter { it.plantId == plantId && it.plantCreatedAt == plantCreatedAt }
        .sortedWith(compareByDescending<DossierEntry> { it.weight }.thenByDescending { it.updatedAtMillis })

    /** Застосовує операції моделі; повертає додані чи змінені записи (для «Записала…»). */
    suspend fun apply(plantId: Long, plantCreatedAt: Long, ops: List<LiaDossierOp>): List<DossierEntry> = mutex.withLock {
        var entries = state.value.entries
        val removed = state.value.removed
        val changed = mutableListOf<DossierEntry>()
        val now = nowProvider()
        fun mine(e: DossierEntry) = e.plantId == plantId && e.plantCreatedAt == plantCreatedAt
        for (op in ops.take(PlantDossier.MAX_OPS_PER_REPLY)) {
            val text = PlantDossier.cleanText(op.text)
            if (text.isNotBlank() && !isSafe(text)) continue
            val weight = (op.weight ?: 3).coerceIn(1, 5)
            val blocked = removed.any {
                it.plantId == plantId && it.plantCreatedAt == plantCreatedAt &&
                    sameRemovedFact(it.text, text)
            }
            val target = entries.firstOrNull { mine(it) && it.id == op.id }
            when (op.op?.lowercase()) {
                "remove" -> if (target != null) entries = entries - target
                "replace", "add" -> {
                    if (text.isBlank() || blocked) continue
                    val same = entries.firstOrNull { mine(it) && it.text.equals(text, ignoreCase = true) }
                    val old = if (op.op.equals("replace", true)) target ?: same else same
                    if (old != null && old.text == text && old.weight == weight) continue
                    val entry = old?.copy(text = text, weight = weight, updatedAtMillis = now, editedByUser = false)
                        ?: DossierEntry(UUID.randomUUID().toString().take(8), plantId, plantCreatedAt, text, weight, now, now)
                    entries = entries.filterNot { it.id == entry.id && mine(it) } + entry
                    changed += entry
                }
            }
        }
        // Межа: прибираються найстаріші неважливі записи.
        while (entries.count(::mine) > PlantDossier.MAX_ENTRIES) {
            val victim = entries.filter(::mine).minWith(compareBy<DossierEntry> { it.weight > 2 }.thenBy { it.updatedAtMillis })
            entries = entries - victim
        }
        if (entries != state.value.entries) persistLocked(Snapshot(entries, removed))
        changed
    }

    /** Людина прибрала запис: факт більше не записується. */
    suspend fun remove(id: String) = mutex.withLock {
        val entry = state.value.entries.firstOrNull { it.id == id } ?: return@withLock
        persistLocked(
            Snapshot(
                state.value.entries - entry,
                trimRemoved(state.value.removed + Removed(entry.plantId, entry.plantCreatedAt, entry.text))
            )
        )
    }

    suspend fun edit(id: String, text: String) = mutex.withLock {
        val clean = PlantDossier.cleanText(text)
        if (clean.isBlank()) return@withLock
        val old = state.value.entries.firstOrNull { it.id == id } ?: return@withLock
        persistLocked(
            Snapshot(
                state.value.entries.map {
                    if (it.id == id) it.copy(text = clean, updatedAtMillis = nowProvider(), editedByUser = true) else it
                },
                // Виправлений людиною старий факт не повинен повернутися.
                if (sameRemovedFact(old.text, clean)) state.value.removed
                else trimRemoved(state.value.removed + Removed(old.plantId, old.plantCreatedAt, old.text))
            )
        )
    }

    /** Інші цифри — вже інший факт: прибране «8 см» не блокує «12 см». */
    private fun sameRemovedFact(a: String, b: String): Boolean =
        a.equals(b, ignoreCase = true) || (numbers(a) == numbers(b) && LiaMoment.sameFact(a, b))

    private fun numbers(text: String) = Regex("""\d+(?:[.,]\d+)?""").findAll(text).map { it.value.replace(',', '.') }.toSet()

    private fun isSafe(text: String): Boolean =
        !PlantSafetyGuardrail.containsUnsafeAdvice(listOf(text)) && !LiaMoment.containsPersonalData(text)

    private fun trimRemoved(removed: List<Removed>): List<Removed> =
        removed.groupBy { it.plantId to it.plantCreatedAt }.values.flatMap { it.takeLast(100) }

    suspend fun deleteForPlant(plantId: Long) = mutex.withLock {
        persistLocked(
            Snapshot(
                state.value.entries.filterNot { it.plantId == plantId },
                state.value.removed.filterNot { it.plantId == plantId }
            )
        )
    }

    suspend fun exportForBackup(): ByteArray? = mutex.withLock {
        state.value.takeIf { it.entries.isNotEmpty() || it.removed.isNotEmpty() }
            ?.let { gson.toJson(it).toByteArray(Charsets.UTF_8) }
    }

    /** Пошкоджений файл нічого не змінює. */
    suspend fun restoreFromBackup(source: File): Boolean = mutex.withLock {
        val snapshot = read(source) ?: return@withLock false
        persistLocked(snapshot)
        true
    }

    // Gson лишає null у відсутніх полях, тому перевіряємо цілісність.
    @Suppress("SENSELESS_COMPARISON", "USELESS_ELVIS")
    private fun read(source: File): Snapshot? {
        if (!source.exists() || source.length() == 0L) return null
        val snapshot = runCatching { gson.fromJson(source.readText(Charsets.UTF_8), Snapshot::class.java) }.getOrNull()
            ?: return null
        val entries = snapshot.entries ?: return null
        if (entries.any { it == null || it.id == null || it.text == null }) return null
        return Snapshot(entries, snapshot.removed.orEmpty())
    }

    private fun persistLocked(snapshot: Snapshot) {
        storageFile.parentFile?.mkdirs()
        val temp = File(storageFile.parentFile, "${storageFile.name}.tmp")
        FileOutputStream(temp).use { output ->
            output.write(gson.toJson(snapshot).toByteArray(Charsets.UTF_8))
            output.fd.sync()
        }
        Files.move(temp.toPath(), storageFile.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        state.value = snapshot
    }
}
