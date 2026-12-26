package com.flowers.app.data

import com.flowers.app.data.local.dao.CarePodDao
import com.flowers.app.data.local.dao.CatalogDao
import com.flowers.app.data.local.entity.CareEventEntity
import com.flowers.app.data.local.entity.ChatMessageEntity
import com.flowers.app.data.local.entity.MessageRole
import com.flowers.app.data.local.entity.MessageStatus
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.data.remote.AiErrorMapper
import com.flowers.app.data.remote.GeminiPlantService
import com.flowers.app.data.remote.NetworkChecker
import com.flowers.app.data.remote.PlantChatResult
import com.flowers.app.data.remote.PlantSafetyGuardrail
import com.flowers.app.domain.PlantChatContextBuilder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import com.flowers.app.data.analytics.LiaBillableTokens
import com.flowers.app.data.analytics.LiaCostLedger
import com.flowers.app.data.remote.RawChatGenerationResponse
import com.flowers.app.domain.lia.RecoveryPlan
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.lang.reflect.Proxy
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class GeminiPlantServiceChatTest {

    @get:Rule val folder = TemporaryFolder()

    @Test
    fun `billable plan generation is counted once and uses active plan context`() = runBlocking {
        val file = folder.newFile()
        val response = """
            {"message":"Plan ready","recoveryPlanProposal":{"reason":"New leaf changes",
            "steps":[{"description":"Check soil"},{"description":"Take a photo"},{"description":"Check leaves"}]}}
        """.trimIndent()
        val service = GeminiPlantService(
            catalogDao, carePodDao, object : NetworkChecker {
                override fun isOnline() = true
            },
            generateChatMultimodal = { _, _, _ ->
                RawChatGenerationResponse(response, billableTokens = LiaBillableTokens(1_000, 0, 100, 25))
            },
            costLedger = LiaCostLedger(file)
        )
        val prompt = PlantChatContextBuilder.buildPrompt(testPlant(), emptyList(), emptyList(), "Plan?", "en")
        val plan = RecoveryPlan("plan", 1, "Care", "Observe", 3, 0, 0)
        assertTrue(service.sendPlantChatMessage(prompt, imageFile = null, plantId = 1) is PlantChatResult.Success)
        assertTrue(service.sendPlantChatMessage(prompt, imageFile = null, plantId = 1, activePlan = plan) is PlantChatResult.Success)
        assertEquals(listOf("PLAN_CREATE", "PLAN_UPDATE"), file.readLines().map { it.split(',')[2] })
    }

    private lateinit var catalogDao: CatalogDao
    private lateinit var carePodDao: CarePodDao

    private inline fun <reified T : Any> failingProxy(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, m, _ ->
            throw AssertionError("DAO не мав викликатись: ${m.name}")
        } as T

    private fun testPlant(id: Long = 1L) = PlantEntity(
        id = id,
        customName = "Фікус Каучуконосний",
        speciesName = "Ficus elastica",
        roomLocation = "Спальня",
        lightLevel = "INDIRECT",
        checkIntervalDays = 7,
        lastWateredDate = 1700000000000L,
        nextCheckDate = 1700604800000L
    )

    @Before
    fun setUp() {
        catalogDao = failingProxy()
        carePodDao = failingProxy()
    }

    private fun service(
        isOnline: Boolean = true,
        chatGenerator: suspend (systemInstruction: String, userPrompt: String) -> String? = { _, _ -> "Порада: поливайте помірно." }
    ): GeminiPlantService {
        val fakeNetwork = object : NetworkChecker {
            override fun isOnline(): Boolean = isOnline
        }
        return GeminiPlantService(
            catalogDao = catalogDao,
            carePodDao = carePodDao,
            networkChecker = fakeNetwork,
            generateChatText = chatGenerator
        )
    }

    @Test
    fun `chatSeparatesSystemInstructionAndUserPrompt`() = runBlocking {
        var capturedSystemInstruction: String? = null
        var capturedUserPrompt: String? = null

        val s = service(chatGenerator = { sys, user ->
            capturedSystemInstruction = sys
            capturedUserPrompt = user
            "Добре освітлене місце."
        })
        val prompt = PlantChatContextBuilder.buildPrompt(testPlant(), emptyList(), emptyList(), "Яке світло потрібне?", "en")

        val result = s.sendPlantChatMessage(prompt, plantId = 1L)
        assertTrue(result is PlantChatResult.Success)

        // 1. SystemInstruction передається окремо й містить системну роль та динамічну мову
        assertTrue(capturedSystemInstruction!!.contains("Ти Лія (LIA), ШІ-помічниця"))
        assertTrue(capturedSystemInstruction!!.contains("English"))
        assertFalse(capturedSystemInstruction!!.contains("Фікус Каучуконосний"))
        assertFalse(capturedSystemInstruction!!.contains("Спальня"))
        assertFalse(capturedSystemInstruction!!.contains("Яке світло потрібне?"))

        // 2. UserPrompt передається окремо й містить паспорт рослини та запит
        assertTrue(capturedUserPrompt!!.contains("<plant_passport>"))
        assertTrue(capturedUserPrompt!!.contains("Фікус Каучуконосний"))
        assertTrue(capturedUserPrompt!!.contains("Яке світло потрібне?"))
        assertFalse(capturedUserPrompt!!.contains("Ти Лія (LIA), ШІ-помічниця"))
    }

    @Test
    fun `chatSuccess returnsSuccessWithCleanModelReply`() = runBlocking {
        val s = service(chatGenerator = { _, _ -> "Фікус любить розсіяне світло і регулярне обприскування." })
        val prompt = PlantChatContextBuilder.buildPrompt(testPlant(), emptyList(), emptyList(), "Яке світло потрібне?", "uk")

        val result = s.sendPlantChatMessage(prompt, plantId = 1L)

        assertTrue(result is PlantChatResult.Success)
        val success = result as PlantChatResult.Success
        assertEquals("Фікус любить розсіяне світло і регулярне обприскування.", success.reply)
        assertFalse(success.isSafetySanitized)
    }

    @Test
    fun `offline returnsOffline withoutCallingGemini`() = runBlocking {
        var called = false
        val s = service(isOnline = false, chatGenerator = { _, _ ->
            called = true
            "Відповідь"
        })
        val prompt = PlantChatContextBuilder.buildPrompt(testPlant(), emptyList(), emptyList(), "Питання", "uk")

        val result = s.sendPlantChatMessage(prompt, plantId = 1L)

        assertTrue(result is PlantChatResult.Offline)
        assertEquals(AiErrorMapper.MSG_NO_INTERNET, (result as PlantChatResult.Offline).message)
        assertFalse("Модель не повинна викликатися при відсутності мережі", called)
    }

    @Test
    fun `emptyOrBlankResponse returnsInvalidResponse`() = runBlocking {
        val s1 = service(chatGenerator = { _, _ -> "" })
        val prompt = PlantChatContextBuilder.buildPrompt(testPlant(), emptyList(), emptyList(), "Питання", "uk")
        val r1 = s1.sendPlantChatMessage(prompt, plantId = 1L)
        assertTrue(r1 is PlantChatResult.InvalidResponse)

        val s2 = service(chatGenerator = { _, _ -> "    \n   " })
        val r2 = s2.sendPlantChatMessage(prompt, plantId = 1L)
        assertTrue(r2 is PlantChatResult.InvalidResponse)

        val s3 = service(chatGenerator = { _, _ -> null })
        val r3 = s3.sendPlantChatMessage(prompt, plantId = 1L)
        assertTrue(r3 is PlantChatResult.InvalidResponse)
    }

    @Test
    fun `cancellationException isRethrownAndNotSwallowed`() = runBlocking {
        val s = service(chatGenerator = { _, _ ->
            throw kotlinx.coroutines.CancellationException("User left chat screen")
        })
        val prompt = PlantChatContextBuilder.buildPrompt(testPlant(), emptyList(), emptyList(), "Питання", "uk")

        var caughtCancellation = false
        try {
            s.sendPlantChatMessage(prompt, plantId = 1L)
        } catch (_: kotlinx.coroutines.CancellationException) {
            caughtCancellation = true
        }

        assertTrue("CancellationException має прокидатися далі", caughtCancellation)
    }

    @Test
    fun `timeout returnsTimeout`() = runBlocking {
        val s = service(chatGenerator = { _, _ ->
            throw SocketTimeoutException("Read timed out")
        })
        val prompt = PlantChatContextBuilder.buildPrompt(testPlant(), emptyList(), emptyList(), "Питання", "uk")

        val result = s.sendPlantChatMessage(prompt, plantId = 1L)
        assertTrue(result is PlantChatResult.Timeout)
        assertEquals(AiErrorMapper.MSG_TIMEOUT, (result as PlantChatResult.Timeout).message)
    }

    @Test
    fun `timeoutCancellationException returnsTimeout`() = runBlocking {
        val s = service(chatGenerator = { _, _ ->
            kotlinx.coroutines.withTimeout(1L) {
                kotlinx.coroutines.delay(50L)
            }
            "Не дійде"
        })
        val prompt = PlantChatContextBuilder.buildPrompt(testPlant(), emptyList(), emptyList(), "Питання", "uk")

        val result = s.sendPlantChatMessage(prompt, plantId = 1L)
        assertTrue(result is PlantChatResult.Timeout)
    }

    @Test
    fun `rateLimit429 returnsRateLimited`() = runBlocking {
        val s = service(chatGenerator = { _, _ ->
            throw SdkExceptions.quota()
        })
        val prompt = PlantChatContextBuilder.buildPrompt(testPlant(), emptyList(), emptyList(), "Питання", "uk")

        val result = s.sendPlantChatMessage(prompt, plantId = 1L)
        assertTrue(result is PlantChatResult.RateLimited)
        assertEquals(AiErrorMapper.MSG_RATE_LIMIT, (result as PlantChatResult.RateLimited).message)
    }

    @Test
    fun `serviceError500 returnsServiceError`() = runBlocking {
        val s = service(chatGenerator = { _, _ ->
            throw SdkExceptions.server()
        })
        val prompt = PlantChatContextBuilder.buildPrompt(testPlant(), emptyList(), emptyList(), "Питання", "uk")

        val result = s.sendPlantChatMessage(prompt, plantId = 1L)
        assertTrue(result is PlantChatResult.ServiceError)
        assertEquals(AiErrorMapper.MSG_SERVER, (result as PlantChatResult.ServiceError).message)
    }

    @Test
    fun `toxicChemicalAdvice isSanitizedByGuardrail`() = runBlocking {
        val toxicReply = "Терміново обробіть листя дихлофосом або розчином актари і додайте мідний купорос."
        val s = service(chatGenerator = { _, _ -> toxicReply })
        val prompt = PlantChatContextBuilder.buildPrompt(testPlant(), emptyList(), emptyList(), "Як позбутися комах?", "uk")

        val result = s.sendPlantChatMessage(prompt, plantId = 1L)

        assertTrue(result is PlantChatResult.Success)
        val success = result as PlantChatResult.Success
        assertTrue("Має спрацювати прапорець санітизації", success.isSafetySanitized)
        assertFalse("Токсичний засіб має бути усунений", success.reply.contains("дихлофос"))
        assertFalse("Токсичний засіб має бути усунений", success.reply.contains("актара"))
        assertTrue("Має бути додане попередження про зміну", success.reply.contains(PlantSafetyGuardrail.SAFETY_NOTICE_MODIFIED))
        assertTrue("Має містити безпечні кроки першої допомоги", success.reply.contains("Ізолюйте рослину"))
    }

    @Test
    fun `blocked reply is regenerated once and the safe answer is shown`() = runBlocking {
        val asked = mutableListOf<String>()
        val s = service(chatGenerator = { _, user ->
            asked += user
            if (asked.size == 1) "Обробіть листя інсектицидом." else "Змий кліща теплою водою з обох боків листка."
        })
        val prompt = PlantChatContextBuilder.buildPrompt(testPlant(), emptyList(), emptyList(), "Павутиння на листі", "uk")

        val success = s.sendPlantChatMessage(prompt, plantId = 1L) as PlantChatResult.Success

        assertEquals(2, asked.size)
        assertTrue(asked[1].endsWith(PlantSafetyGuardrail.retryNote()))
        assertFalse(success.isSafetySanitized)
        assertEquals("Змий кліща теплою водою з обох боків листка.", success.reply)
    }

    @Test
    fun `failed retry keeps the safe canned answer`() = runBlocking {
        var calls = 0
        val s = service(chatGenerator = { _, _ ->
            if (++calls == 1) "Обробіть листя інсектицидом." else throw java.io.IOException("offline")
        })
        val prompt = PlantChatContextBuilder.buildPrompt(testPlant(), emptyList(), emptyList(), "Мушки", "uk")

        val success = s.sendPlantChatMessage(prompt, plantId = 1L) as PlantChatResult.Success

        assertEquals(2, calls)
        assertTrue(success.isSafetySanitized)
    }

    @Test
    fun `concurrentCallsForSamePlant rejectsSecondCall`() = runBlocking {
        val firstCallEntered = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val s = service(chatGenerator = { _, _ ->
            firstCallEntered.complete(Unit)
            gate.await()
            "Відповідь після затримки"
        })
        val prompt = PlantChatContextBuilder.buildPrompt(testPlant(), emptyList(), emptyList(), "Питання", "uk")

        val job1 = async { s.sendPlantChatMessage(prompt, plantId = 100L) }
        firstCallEntered.await() // Детермінований бар'єр без випадкових затримок

        // Другий одночасний запит для тієї ж рослини
        val result2 = s.sendPlantChatMessage(prompt, plantId = 100L)
        assertTrue(result2 is PlantChatResult.ServiceError)
        assertTrue((result2 as PlantChatResult.ServiceError).message.contains("ще обробляється"))

        gate.complete(Unit)
        val result1 = job1.await()
        assertTrue(result1 is PlantChatResult.Success)
    }

    @Test
    fun `photoDiagnosisAndCardGeneration haveNoRegressions`() = runBlocking {
        // Переконуємось, що існуючі методи генерації карток та діагностики не зламалися
        val s = service()
        val offlineService = service(isOnline = false)

        val offlineCard = offlineService.generatePlantCareCard("Монстера")
        assertTrue(offlineCard is com.flowers.app.data.remote.GeneratePlantResult.Error)

        val offlineDiag = offlineService.diagnosePlantHealth(java.io.File.createTempFile("test", ".jpg"), testPlant())
        assertTrue(offlineDiag is com.flowers.app.data.remote.DiagnosePlantHealthResult.Error)
    }

    @Test
    fun `chatGenerationConfig removesDeprecatedTemperatureAndLimitsMaxOutputTokens`() {
        val config = GeminiPlantService.chatGenerationConfig
        fun readField(name: String): Any? =
            config.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(config)

        assertEquals("text/plain", readField("responseMimeType"))
        assertEquals(8192, readField("maxOutputTokens"))
        assertEquals(null, readField("temperature"))
        assertEquals(null, readField("topP"))
        assertEquals(null, readField("topK"))
    }

    @Test
    fun `buildSystemInstructionContent setsSystemRoleForSystemInstruction`() {
        val sysInstruction = GeminiPlantService.buildSystemInstructionContent("Тестова системна інструкція")
        org.junit.Assert.assertNotNull("System instruction content must not be null", sysInstruction)
        assertEquals("System instruction MUST have role 'system' (not 'user')", "system", sysInstruction?.role)
        val part = sysInstruction?.parts?.firstOrNull() as? com.google.firebase.ai.type.TextPart
        assertEquals("Тестова системна інструкція", part?.text)
    }

    @Test
    fun `buildSystemInstructionContent withBlankInstructionReturnsNull`() {
        val sysInstruction = GeminiPlantService.buildSystemInstructionContent("   ")
        org.junit.Assert.assertNull("Blank system instruction must be null to prevent empty system turns", sysInstruction)
    }

    private fun sizeRetryService(second: suspend () -> String): Pair<GeminiPlantService, () -> Int> {
        var calls = 0
        val service = GeminiPlantService(
            catalogDao, carePodDao, object : NetworkChecker { override fun isOnline() = true },
            generateChatText = { _, _ -> if (++calls == 1) "The offset is 737 cm tall. Keep it moist." else second() }
        )
        return service to { calls }
    }

    private val sizePrompt
        get() = PlantChatContextBuilder.buildPrompt(testPlant(), emptyList(), emptyList(), "How is it?", "en")

    @Test
    fun `failed size retry keeps the first reply`() = runBlocking {
        val failures = listOf<suspend () -> String>(
            { throw SocketTimeoutException("timeout") },
            { throw IllegalStateException("503") },
            { kotlinx.coroutines.withTimeout(1) { delay(5_000); "late" } },
            { "  " }
        )
        failures.forEach { failure ->
            val (service, calls) = sizeRetryService(failure)
            val result = service.sendPlantChatMessage(sizePrompt, plantId = 1)
            assertEquals(2, calls())
            assertTrue(result.toString(), result is PlantChatResult.Success)
            assertTrue((result as PlantChatResult.Success).reply.contains("Keep it moist."))
        }
    }

    @Test
    fun `successful size retry still replaces the first reply`() = runBlocking {
        val (service, _) = sizeRetryService { "Keep it moist, it looks fine." }
        val result = service.sendPlantChatMessage(sizePrompt, plantId = 1) as PlantChatResult.Success
        assertEquals("Keep it moist, it looks fine.", result.reply)
    }

    @Test
    fun `cancelling during the size retry is not swallowed`() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val (service, _) = sizeRetryService { started.complete(Unit); delay(60_000); "late" }
        val job = async { service.sendPlantChatMessage(sizePrompt, plantId = 1) }
        started.await()
        job.cancel()
        job.join()
        assertTrue(job.isCancelled)
    }

    @Test
    fun `caller timeout during the size retry is not swallowed`() = runBlocking {
        val (service, _) = sizeRetryService { delay(60_000); "late" }
        val result = kotlinx.coroutines.withTimeoutOrNull(1_500) { service.sendPlantChatMessage(sizePrompt, plantId = 1) }
        assertEquals(null, result)
    }
}
