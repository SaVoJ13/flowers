package com.flowers.app.ui.chat

import com.flowers.app.data.image.ChatPhotoAvailability
import com.flowers.app.data.image.ChatPhotoException
import com.flowers.app.data.image.ImageSource
import com.flowers.app.data.local.entity.ChatAttachmentEntity
import com.flowers.app.data.local.entity.ChatMessageEntity
import com.flowers.app.data.local.entity.ChatMessageWithAttachments
import com.flowers.app.data.local.entity.MessageRole
import com.flowers.app.data.local.entity.MessageStatus
import com.flowers.app.ui.navigation.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PlantChatScreenUnitTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun testPlantChatNavigationRoute() {
        assertEquals("plant_chat/{plantId}", Screen.PlantChat.route)
        assertEquals("plant_chat/1", Screen.PlantChat.createRoute(1L))
        assertEquals("plant_chat/42", Screen.PlantChat.createRoute(42L))
        assertEquals("plant_chat/999999", Screen.PlantChat.createRoute(999999L))
    }

    @Test
    fun testMaxQuestionLength() {
        assertEquals(500, ChatViewModel.MAX_QUESTION_LENGTH)
    }

    @Test
    fun testChatCameraCaptureManager_lifecycle() {
        val manager = ChatCameraCaptureManager()
        val baseDir = tempFolder.newFolder("camera_test")

        val session1 = manager.prepareCapture(baseDir)
        assertNotNull(session1)
        assertTrue(session1.file.name.startsWith("chat_cam_"))
        assertEquals(session1, manager.activeSession)

        session1.file.writeText("photo 1")
        assertTrue(session1.file.exists())

        // Нова сесія очищує файл попередньої
        val session2 = manager.prepareCapture(baseDir)
        assertFalse(session1.file.exists())
        assertEquals(session2, manager.activeSession)

        // Очищення активної сесії
        session2.file.writeText("photo 2")
        manager.cleanUpActiveSession()
        assertFalse(session2.file.exists())
        assertNull(manager.activeSession)
    }

    @Test
    fun testChatCameraCaptureManager_preservesAttachedFileOnSubsequentCaptureAndCancel() {
        val manager = ChatCameraCaptureManager()
        val baseDir = tempFolder.newFolder("camera_attached_test")

        // Перша фотосесія успішна: фото стає attachedFile
        val session1 = manager.prepareCapture(baseDir)
        session1.file.writeText("attached photo content")
        val attachedFile = session1.file
        assertTrue(attachedFile.exists())

        // Користувач відкриває камеру вдруге: нова сесія in-flight
        val session2 = manager.prepareCapture(baseDir, attachedFile = attachedFile)
        assertNotNull(session2)
        // attachedFile НЕ видаляється при старті другої сесії
        assertTrue(attachedFile.exists())

        session2.file.writeText("in-flight photo content")
        val inFlightFile = session2.file
        assertTrue(inFlightFile.exists())

        // Користувач скасовує зйомку: cleanUpFile(inFlightFile, attachedFile)
        manager.cleanUpFile(inFlightFile, attachedFile)
        assertFalse(inFlightFile.exists())
        // attachedFile надійно збережено
        assertTrue(attachedFile.exists())

        // Спроба викликати cleanUpFile напряму на attachedFile передаючи його як attachedFile
        manager.cleanUpFile(attachedFile, attachedFile)
        assertTrue(attachedFile.exists())

        // Видалення при відкріпленні (без attachedFile guard)
        manager.cleanUpFile(attachedFile)
        assertFalse(attachedFile.exists())
    }

    @Test
    fun testChatMessageUiItem_flags() {
        val file = tempFolder.newFile("test.jpg")
        val msg = ChatMessageEntity(
            id = 1L,
            plantId = 10L,
            role = MessageRole.USER,
            content = "Текст",
            status = MessageStatus.SENT
        )
        val attachment = ChatAttachmentEntity(
            id = 2L,
            messageId = 1L,
            filePath = file.absolutePath
        )

        // Без вкладення
        val itemNoAttachment = ChatMessageUiItem(
            item = ChatMessageWithAttachments(message = msg, attachments = emptyList())
        )
        assertFalse(itemNoAttachment.hasPhoto)
        assertNull(itemNoAttachment.primaryPhoto)
        assertFalse(itemNoAttachment.isPhotoAvailable)
        assertFalse(itemNoAttachment.isPhotoMissing)

        // З доступним вкладенням
        val itemAvailable = ChatMessageUiItem(
            item = ChatMessageWithAttachments(message = msg, attachments = listOf(attachment)),
            photoAvailability = ChatPhotoAvailability.Available(file, file.canonicalPath, file.length())
        )
        assertTrue(itemAvailable.hasPhoto)
        assertEquals(attachment, itemAvailable.primaryPhoto)
        assertTrue(itemAvailable.isPhotoAvailable)
        assertFalse(itemAvailable.isPhotoMissing)

        // З відсутнім вкладенням (Missing)
        val itemMissing = ChatMessageUiItem(
            item = ChatMessageWithAttachments(message = msg, attachments = listOf(attachment)),
            photoAvailability = ChatPhotoAvailability.Missing(file.absolutePath, "missing")
        )
        assertTrue(itemMissing.hasPhoto)
        assertFalse(itemMissing.isPhotoAvailable)
        assertTrue(itemMissing.isPhotoMissing)

        // З невалідним шляхом (InvalidPath)
        val itemInvalid = ChatMessageUiItem(
            item = ChatMessageWithAttachments(message = msg, attachments = listOf(attachment)),
            photoAvailability = ChatPhotoAvailability.InvalidPath(file.absolutePath, ChatPhotoException.SecurityViolation("test violation"))
        )
        assertTrue(itemInvalid.hasPhoto)
        assertFalse(itemInvalid.isPhotoAvailable)
        assertTrue(itemInvalid.isPhotoMissing)
    }

    @Test
    fun testChatUiState_defaults() {
        val state = ChatUiState()
        assertNull(state.plant)
        assertTrue(state.messages.isEmpty())
        assertTrue(state.messageItems.isEmpty())
        assertNull(state.pendingPhoto)
        assertFalse(state.hasPendingPhoto)
        assertFalse(state.isSending)
        assertFalse(state.isPreparingPhoto)
        assertTrue(state.isLoading)
        assertNull(state.errorMessage)
        assertNull(state.photoErrorMessage)
    }
}
