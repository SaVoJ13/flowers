package com.flowers.app.data.local

import com.flowers.app.domain.lia.DossierEntry
import com.flowers.app.domain.lia.LiaDossierOp
import com.flowers.app.domain.lia.PlantDossier
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PlantDossierStoreTest {
    @get:Rule val folder = TemporaryFolder()

    private fun store() = PlantDossierStore(File(folder.root, "dossier.json"))

    @Test
    fun `add replace and persist`() = runBlocking {
        val first = store()
        val added = first.apply(1, 10, listOf(LiaDossierOp("add", text = "Висота 8 см", weight = 4)))
        first.apply(1, 10, listOf(LiaDossierOp("replace", id = added.single().id, text = "Висота 12 см", weight = 4)))

        assertEquals(listOf("Висота 12 см"), store().entries(1, 10).map { it.text })
    }

    @Test
    fun `other plant and other identity do not see the entry`() = runBlocking {
        val s = store()
        s.apply(1, 10, listOf(LiaDossierOp("add", text = "Ванна")))
        assertTrue(s.entries(2, 10).isEmpty())
        assertTrue(s.entries(1, 11).isEmpty())
    }

    @Test
    fun `removed fact is not written again`() = runBlocking {
        val s = store()
        val id = s.apply(1, 10, listOf(LiaDossierOp("add", text = "Це традесканція"))).single().id
        s.remove(id)
        assertTrue(s.apply(1, 10, listOf(LiaDossierOp("add", text = "Це традесканція"))).isEmpty())
        assertTrue(s.entries(1, 10).isEmpty())
    }

    @Test
    fun `unsafe or personal text is not stored`() = runBlocking {
        val s = store()
        assertTrue(s.apply(1, 10, listOf(LiaDossierOp("add", text = "Телефон власника +48 600 700 800"))).isEmpty())
    }

    @Test
    fun `edited old fact is not written again`() = runBlocking {
        val s = store()
        val id = s.apply(1, 10, listOf(LiaDossierOp("add", text = "Це традесканція зебріна"))).single().id
        s.edit(id, "Орхідея фаленопсис")
        assertTrue(s.apply(1, 10, listOf(LiaDossierOp("add", text = "Це традесканція зебріна"))).isEmpty())
    }

    @Test
    fun `removed size does not block a new size`() = runBlocking {
        val s = store()
        val id = s.apply(1, 10, listOf(LiaDossierOp("add", text = "Висота 8 см"))).single().id
        s.remove(id)
        assertEquals(1, s.apply(1, 10, listOf(LiaDossierOp("add", text = "Висота 12 см"))).size)
    }

    @Test
    fun `entry edited by the person is marked and reaches the prompt as such`() = runBlocking {
        val s = store()
        val id = s.apply(1, 10, listOf(LiaDossierOp("add", text = "Корінець 2 см"))).single().id
        s.edit(id, "Корінець 3 см")
        assertTrue(store().entries(1, 10).single().editedByUser)
        assertTrue(PlantDossier.promptLines(s.entries(1, 10)).single().contains("виправила людина"))
        assertTrue(s.apply(1, 10, listOf(LiaDossierOp("add", text = "Корінець 2 см"))).isEmpty())
    }

    @Test
    fun `limit drops old unimportant entries first`() = runBlocking {
        var now = 0L
        val s = PlantDossierStore(File(folder.root, "d.json")) { ++now }
        s.apply(1, 10, listOf(LiaDossierOp("add", text = "Вид фаленопсис", weight = 5)))
        repeat(PlantDossier.MAX_ENTRIES + 3) { s.apply(1, 10, listOf(LiaDossierOp("add", text = "дрібниця $it", weight = 1))) }
        val entries = s.entries(1, 10)
        assertEquals(PlantDossier.MAX_ENTRIES, entries.size)
        assertTrue(entries.any { it.text == "Вид фаленопсис" })
    }

    @Test
    fun `backup round trip and damaged file is ignored`() = runBlocking {
        val s = store()
        s.apply(1, 10, listOf(LiaDossierOp("add", text = "Ванна")))
        val backup = folder.newFile("backup.json").apply { writeBytes(s.exportForBackup()!!) }
        val other = PlantDossierStore(File(folder.root, "other.json"))
        assertTrue(other.restoreFromBackup(backup))
        assertEquals("Ванна", other.entries(1, 10).single().text)
        val broken = folder.newFile("broken.json").apply { writeText("{") }
        assertEquals(false, other.restoreFromBackup(broken))
        assertEquals(1, other.entries(1, 10).size)
    }

    @Test
    fun `prompt keeps important entries and question about the past is detected`() {
        val entries = listOf(
            DossierEntry("a", 1, 10, "важливе", 5, 0, 1),
            DossierEntry("b", 1, 10, "дрібне", 1, 0, 99)
        )
        assertEquals("[a] (вага 5) важливе", PlantDossier.promptLines(entries).first())
        assertTrue(PlantDossier.asksAboutPast("Що було в листопаді місяці?"))
        assertEquals(false, PlantDossier.asksAboutPast("Як поливати?"))
    }
}
