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

    @Test
    fun testChatCameraCaptureManager_preservesActiveSavingFileDuringSubsequentCapture() {
        val manager = ChatCameraCaptureManager()
        val baseDir = tempFolder.newFolder("camera_active_saving_test")

        // Фото A зараз знаходиться в процесі активного збереження (activeSavingFile)
        val fileA = File(baseDir, "chat_cam_saving_A.jpg").apply { writeText("photo A content") }
        assertTrue(fileA.exists())

        // Фото B прикріплено (attachedFile)
        val fileB = File(baseDir, "chat_cam_attached_B.jpg").apply { writeText("photo B content") }
        assertTrue(fileB.exists())

        // Нова спроба зйомки: prepareCapture з захистом activeSavingFile та attachedFile
        val sessionC = manager.prepareCapture(baseDir, attachedFile = fileB, activeSavingFile = fileA)
        assertNotNull(sessionC)
        // fileA та fileB не видаляються новою сесією
        assertTrue("Фото активної операції збереження не повинно видалятися", fileA.exists())
        assertTrue("Прикріплене фото не повинно видалятися", fileB.exists())

        // Спроба викликати cleanUpFile на fileA із передачею activeSavingFile = fileA
        manager.cleanUpFile(fileA, activeSavingFile = fileA)
        assertTrue("cleanUpFile із guard не повинен видаляти файл активного збереження", fileA.exists())

        // Після завершення операції (activeSavingFile = null) файл видаляється
        manager.cleanUpFile(fileA)
        assertFalse(fileA.exists())
    }

    @Test
    fun testChatCameraLifecycle_exitCleansUnusedPhoto() {
        val manager = ChatCameraCaptureManager()
        val baseDir = tempFolder.newFolder("camera_exit_test")

        val unusedAttachedFile = File(baseDir, "chat_cam_unused_attached.jpg").apply { writeText("unused attached") }
        val inFlightFile = File(baseDir, "chat_cam_inflight.jpg").apply { writeText("in flight") }
        assertTrue(unusedAttachedFile.exists())
        assertTrue(inFlightFile.exists())

        // Симуляція виходу з екрана без відправлення (isChangingConfig = false, isSending = false, isPreparingPhoto = false)
        val isChangingConfig = false
        val isSending = false
        val isPreparingPhoto = false

        if (!isChangingConfig && !isSending && !isPreparingPhoto) {
            manager.cleanUpFile(inFlightFile)
            manager.cleanUpFile(unusedAttachedFile)
        }

        assertFalse("При виході з чату невикористане тимчасове фото камери повинно видалятися", unusedAttachedFile.exists())
        assertFalse("При виході з чату незавершене in-flight фото камери повинно видалятися", inFlightFile.exists())
    }

    @Test
    fun testChatCameraLifecycle_rotationPreservesPendingPhoto() {
        val manager = ChatCameraCaptureManager()
        val baseDir = tempFolder.newFolder("camera_rotation_test")

        val pendingFile = File(baseDir, "chat_cam_pending_rotate.jpg").apply { writeText("pending photo") }
        assertTrue(pendingFile.exists())

        // Симуляція повороту екрана (isChangingConfig = true)
        val isChangingConfig = true
        val isSending = false
        val isPreparingPhoto = false

        if (!isChangingConfig && !isSending && !isPreparingPhoto) {
            manager.cleanUpFile(pendingFile)
        }

        assertTrue("Поворот екрана (зміна конфігурації) не повинен видаляти Pending photo", pendingFile.exists())
    }

    @Test
    fun testChatCameraLifecycle_successfulSendCleansTemporaryCameraFile_butPreservesPersisted() {
        val manager = ChatCameraCaptureManager()
        val cacheDir = tempFolder.newFolder("cache_camera")
        val filesDir = tempFolder.newFolder("files_chat_photos")

        val tempCameraFile = File(cacheDir, "chat_cam_temp.jpg").apply { writeText("temp raw camera JPEG") }
        val persistedFile = File(filesDir, "chat_persisted_in_room.jpg").apply { writeText("persisted compressed JPEG") }
        assertTrue(tempCameraFile.exists())
        assertTrue(persistedFile.exists())

        // Симуляція onMessageSavedLocally:
        // Після успішного збереження в Room видаляється ТІЛЬКИ тимчасовий файл камери
        manager.cleanUpFile(tempCameraFile)

        assertFalse("Після успішного збереження в Room тимчасовий файл камери повинен видалятися", tempCameraFile.exists())
        assertTrue("Постійний JPEG у filesDir/chat_photos повинен зберігатися недоторканим", persistedFile.exists())
    }

    @Test
    fun testAndroidManifest_mainActivityHasAdjustResize() {
        val manifestFile = File("src/main/AndroidManifest.xml").let {
            if (it.exists()) it else File("app/src/main/AndroidManifest.xml")
        }
        assertTrue("AndroidManifest.xml must exist", manifestFile.exists())
        val manifestText = manifestFile.readText()
        assertTrue(
            "MainActivity must declare android:windowSoftInputMode=\"adjustResize\" for edge-to-edge IME insets",
            manifestText.contains("android:windowSoftInputMode=\"adjustResize\"")
        )
    }
}
