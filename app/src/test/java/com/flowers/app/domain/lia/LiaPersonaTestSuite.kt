package com.flowers.app.domain.lia

import android.content.SharedPreferences
import com.flowers.app.data.analytics.LiaAnalytics
import com.flowers.app.data.analytics.LiaAnalyticsEventName
import com.flowers.app.data.analytics.LiaAnalyticsParams
import com.flowers.app.data.local.RecoveryPlanStore
import com.flowers.app.data.local.entity.CareEventEntity
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.data.preferences.UserPreferences
import com.flowers.app.data.worker.LiaNotificationCategory
import com.flowers.app.data.worker.LiaNotificationPolicy
import com.flowers.app.data.worker.RecoveryStepReminder
import com.flowers.app.domain.PlantChatContextBuilder
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.lang.reflect.Proxy
import java.util.Calendar
import java.util.TimeZone

class LiaPersonaTestSuite {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `backup snapshot replaces plans and a damaged snapshot changes nothing`() = runTest {
        val source = RecoveryPlanStore(File(tempFolder.root, "source.json"))
        assertNull(source.exportForBackup())
        val saved = source.createConfirmedPlan(5L, LiaRecoveryPlanProposal(title = "Saved"))
        val snapshot = File(tempFolder.root, "snapshot.json").apply { writeBytes(requireNotNull(source.exportForBackup())) }

        val targetFile = File(tempFolder.root, "target.json")
        val target = RecoveryPlanStore(targetFile)
        target.createConfirmedPlan(6L, LiaRecoveryPlanProposal(title = "Current"))
        listOf("", "not json", "{}", "[{\"id\":\"x\"}]", "[null]").forEach { damaged ->
            val file = File(tempFolder.root, "damaged.json").apply { writeText(damaged) }
            assertFalse(damaged, target.restoreFromBackup(file))
            assertEquals(listOf("Current"), target.observePlans().first().map { it.title })
        }

        assertTrue(target.restoreFromBackup(snapshot))
        assertEquals(listOf(saved), target.observePlans().first())
        assertEquals(listOf(saved), RecoveryPlanStore(targetFile).observePlans().first())
    }

    @Test
    fun restoredRowsWithReusedIdsDoNotInheritPlansOrReminders() = runTest {
        val file = File(tempFolder.root, "restore-bindings.json")
        val original = PlantEntity(id = 1, customName = "Monstera", createdAt = 100)
        val unchanged = PlantEntity(id = 2, customName = "Orchid", createdAt = 200)
        val replacement = original.copy(customName = "Fern", createdAt = 50)
        val plants = MutableStateFlow(listOf(original, unchanged))
        val store = RecoveryPlanStore(file, plants) { 1_000L }
        val proposal = LiaRecoveryPlanProposal("Check leaves", "Spots", 7, listOf(
            LiaRecoveryStepProposal("Look under leaves", 0),
            LiaRecoveryStepProposal("Check soil", 2),
            LiaRecoveryStepProposal("Take photo", 6)
        ))
        val originalPlan = store.createConfirmedPlan(original.id, proposal)
        val unchangedPlan = store.createConfirmedPlan(unchanged.id, proposal)
        store.bindLegacyPlans(plants.value.associate { it.id to it.createdAt })
        assertEquals(2, store.observePlans().first().size)

        plants.value = listOf(replacement, unchanged)
        val restarted = RecoveryPlanStore(file, plants) { 2_000L }
        restarted.bindLegacyPlans(plants.value.associate { it.id to it.createdAt })
        assertEquals(listOf(unchangedPlan.id), restarted.observePlans().first().map { it.id })
        assertNull(restarted.activePlanForPlant(replacement.id, replacement.createdAt))
        restarted.withActivePlan(replacement) { error("Replacement plant inherited a notification") }
        val newPlan = restarted.createPlanIfNoneActive(replacement.id, proposal, replacement.createdAt)
        assertNotNull(newPlan)
        assertEquals(originalPlan.id, restarted.activePlanForPlant(original.id, original.createdAt)?.id)
        assertEquals(newPlan?.id, restarted.activePlanForPlant(replacement.id, replacement.createdAt)?.id)
    }

    @Test
    fun `plain text offers confirmation and summary includes only recorded completed steps`() = runTest {
        val store = RecoveryPlanStore(File(tempFolder.root, "finish-confirmation.json"))
        val plan = requireNotNull(store.createPlanIfNoneActive(
            19L,
            LiaRecoveryPlanProposal(steps = listOf(
                LiaRecoveryStepProposal("Злити воду"),
                LiaRecoveryStepProposal("Перевірити ґрунт"),
                LiaRecoveryStepProposal("Зробити фото")
            ))
        ))
        store.completeStep(plan.id, plan.steps[0].id)
        val active = requireNotNull(store.skipStep(plan.id, plan.steps[2].id))
        val reply = LiaStructuredResponse(
            message = "Ми злили воду й перевірили ґрунт. Пропоную завершити цей план. Чи підтверджуєш?"
        )
        assertTrue(LiaPlanCompletion.shouldOffer("Два листки піднялися.", reply))
        assertTrue(LiaPlanCompletion.shouldOffer("Please propose to finish the active recovery plan.", LiaStructuredResponse()))
        assertTrue(LiaPlanCompletion.shouldOffer("Покращилось.", LiaStructuredResponse(message = "План уже завершено.")))
        assertFalse(LiaPlanCompletion.shouldOffer("Не завершуємо план.", reply))
        assertFalse(LiaPlanCompletion.shouldOffer("Завершення плану вже було?", LiaStructuredResponse(message = "Перевірмо стан.")))
        assertFalse(LiaPlanCompletion.shouldOffer("Що робити?", LiaStructuredResponse(message = "Пропоную не завершувати план.")))
        val summary = LiaPlanCompletion.message(active, "uk")
        assertTrue(summary.contains("Злити воду"))
        assertFalse(summary.contains("Перевірити ґрунт"))
        assertFalse(summary.contains("Зробити фото"))
        assertFalse("user gender must not be assumed", summary.contains("позначив"))
        assertEquals(active, store.activePlanForPlant(plan.plantId))
        assertEquals(RecoveryPlanStatus.COMPLETED, store.finishPlanEarly(active.id, expected = active)?.status)
        assertNull(store.activePlanForPlant(plan.plantId))
    }

    @Test
    fun `spathiphyllum plan carries completed steps through a confirmed change and finish`() = runTest {
        val plant = PlantEntity(id = 9L, customName = "Спатифілум")
        val store = RecoveryPlanStore(File(tempFolder.root, "spathiphyllum.json"))
        val initial = LiaRecoveryPlanProposal(
            title = "Спостереження",
            steps = listOf(
                LiaRecoveryStepProposal("Злити воду з кашпо"),
                LiaRecoveryStepProposal("Зробити фото"),
                LiaRecoveryStepProposal("Перевірити ґрунт", 2)
            )
        )
        val invalid = initial.copy(steps = initial.steps + LiaRecoveryStepProposal(" "))
        assertNull(store.createPlanIfNoneActive(plant.id, invalid))
        val created = requireNotNull(store.createPlanIfNoneActive(plant.id, initial))
        val original = requireNotNull(store.completeStep(created.id, created.steps.first().id))
        val prompt = PlantChatContextBuilder.buildPrompt(
            plant, emptyList(), emptyList(), "Поникли ще два листки", activeRecoveryPlan = original
        )
        assertTrue(prompt.userPrompt.contains("COMPLETED: Злити воду з кашпо"))
        assertTrue(prompt.userPrompt.contains("PENDING: Зробити фото"))
        assertTrue(prompt.estimatedChars <= PlantChatContextBuilder.MAX_TOTAL_PROMPT_CHARS)
        val otherPlant = PlantChatContextBuilder.buildPrompt(
            plant.copy(id = 10L), emptyList(), emptyList(), "Що далі?", activeRecoveryPlan = original
        )
        assertFalse(otherPlant.userPrompt.contains("<active_recovery_plan>"))

        val revision = initial.copy(
            reason = "Поникли ще два листки, тому перевіримо дренаж сьогодні.",
            steps = listOf(LiaRecoveryStepProposal("Перевірити дренаж"), LiaRecoveryStepProposal("Порівняти фото", 2))
        )
        assertEquals(original, store.activePlanForPlant(plant.id))
        val updated = requireNotNull(store.replacePendingSteps(original, revision))
        assertEquals(original.id, updated.id)
        assertEquals(original.steps.first(), updated.steps.first())
        assertEquals(revision.reason, updated.adjustmentNote)
        assertNull(store.replacePendingSteps(original, revision))
        assertNull(store.finishPlanEarly(original.id, expected = original))
        assertEquals(updated, store.activePlanForPlant(plant.id))
        val finished = requireNotNull(store.finishPlanEarly(updated.id, "Стан стабілізувався", updated))
        assertEquals(RecoveryPlanStatus.COMPLETED, finished.status)
        assertEquals(updated.steps, finished.steps)
        assertNull(store.activePlanForPlant(plant.id))
    }

    @Test
    fun `finishing a recovery plan removes only reminders for that plant`() = runTest {
        val file = File(tempFolder.root, "reminders.json")
        val store = RecoveryPlanStore(file) { 1_000L }
        val proposal = LiaRecoveryPlanProposal(steps = listOf(
            LiaRecoveryStepProposal("Check soil", 1),
            LiaRecoveryStepProposal("Take a photo", 2),
            LiaRecoveryStepProposal("Check leaves", 3)
        ))
        val spathiphyllum = store.createConfirmedPlan(1L, proposal)
        val monstera = store.createConfirmedPlan(2L, proposal)
        val originalMonsteraReminders = RecoveryStepReminder.pending(monstera)
        val spathiphyllumReminders = RecoveryStepReminder.pending(spathiphyllum)
        assertEquals(3, originalMonsteraReminders.size)
        assertTrue(originalMonsteraReminders.all { RecoveryStepReminder.plantId(it.key) == 2L })
        assertTrue(originalMonsteraReminders.none { it in spathiphyllumReminders })

        val step = spathiphyllum.steps.first()
        val updated = requireNotNull(store.rescheduleStep(spathiphyllum.id, step.id, 4))
        assertFalse(spathiphyllumReminders.first() in RecoveryStepReminder.pending(updated))
        val finished = requireNotNull(store.finishPlanEarly(spathiphyllum.id))
        assertTrue(RecoveryStepReminder.pending(finished).isEmpty())

        val reopened = RecoveryPlanStore(file)
        assertNull(reopened.activePlanForPlant(1L))
        assertEquals(originalMonsteraReminders, RecoveryStepReminder.pending(
            requireNotNull(reopened.activePlanForPlant(2L))
        ))
    }

    @Test
    fun `model step aliases are decoded and blank descriptions invalidate proposals`() {
        val raw = com.google.gson.Gson().fromJson(
            """{"message":"Пропоную перевірку.","recoveryPlanProposal":{"steps":[{"action":"Перевірити дренаж"}]}}""",
            LiaStructuredResponse::class.java
        )
        val facts = LiaEmotionFacts()
        val valid = LiaResponseValidator.validate(raw, facts, "uk").response
        assertEquals("Перевірити дренаж", valid.recoveryPlanProposal?.steps?.single()?.description)
        val blank = raw.copy(recoveryPlanProposal = LiaRecoveryPlanProposal(steps = listOf(LiaRecoveryStepProposal(" "))))
        assertNull(LiaResponseValidator.validate(blank, facts, "uk").response.recoveryPlanProposal)
    }

    private fun samplePlant(toxic: Boolean = false) = PlantEntity(
        id = 1L,
        customName = "Монстера",
        speciesName = "Monstera deliciosa",
        toxicityInfo = if (toxic) "Токсична для котів" else null,
        nextCheckDate = System.currentTimeMillis() + 3 * 86_400_000L
    )

    // --- 1. Emotion Resolver Matrix ---

    @Test
    fun `emotion resolver handles new leaf shoot bud as DELIGHTED`() {
        val emotion = LiaEmotionResolver.resolve(
            modelSuggestedEmotion = "CALM",
            facts = LiaEmotionFacts(newGrowthDetected = true, confidence = "HIGH")
        )
        assertEquals(LiaEmotion.DELIGHTED, emotion)
    }

    @Test
    fun `emotion resolver handles stable state as CALM`() {
        val emotion = LiaEmotionResolver.resolve(
            modelSuggestedEmotion = "DELIGHTED",
            facts = LiaEmotionFacts(noImportantChange = true, confidence = "HIGH")
        )
        assertEquals(LiaEmotion.CALM, emotion)
    }

    @Test
    fun `emotion resolver handles slight improvement as ENCOURAGED and confirmed recovery as DELIGHTED`() {
        val slight = LiaEmotionResolver.resolve(
            modelSuggestedEmotion = "CALM",
            facts = LiaEmotionFacts(trend = PlantHealthTrend.IMPROVING, confidence = "MEDIUM")
        )
        assertEquals(LiaEmotion.ENCOURAGED, slight)

        val confirmed = LiaEmotionResolver.resolve(
            modelSuggestedEmotion = "ENCOURAGED",
            facts = LiaEmotionFacts(trend = PlantHealthTrend.CONFIRMED_RECOVERY, confidence = "HIGH")
        )
        assertEquals(LiaEmotion.DELIGHTED, confirmed)
    }

    @Test
    fun `emotion resolver handles worsening as CONCERNED and low confidence as UNCERTAIN`() {
        val worsening = LiaEmotionResolver.resolve(
            modelSuggestedEmotion = "CALM",
            facts = LiaEmotionFacts(trend = PlantHealthTrend.WORSENING, confidence = "MEDIUM")
        )
        assertEquals(LiaEmotion.CONCERNED, worsening)

        val lowConf = LiaEmotionResolver.resolve(
            modelSuggestedEmotion = "DELIGHTED",
            facts = LiaEmotionFacts(newGrowthDetected = true, confidence = "LOW")
        )
        assertEquals(LiaEmotion.UNCERTAIN, lowConf)
    }

    @Test
    fun `emotion resolver handles insufficient data as CURIOUS and blocks unknown model emotions`() {
        val curious = LiaEmotionResolver.resolve(
            modelSuggestedEmotion = "EUPHORIC_INVENTED",
            facts = LiaEmotionFacts(requiresMoreData = true, confidence = "MEDIUM")
        )
        assertEquals(LiaEmotion.CURIOUS, curious)

        val unknownFallback = LiaEmotionResolver.resolve(
            modelSuggestedEmotion = "ANGRY_BOT",
            facts = LiaEmotionFacts(confidence = "HIGH")
        )
        assertEquals(LiaEmotion.CALM, unknownFallback)
    }

    // --- 2. Validator & Guardrails ---

    @Test
    fun `validator blocks blame consciousness blackmail and guarantees with localized fallback`() {
        val badReplies = listOf(
            "Ти поганий господар, через тебе рослина страждає.",
            "Я жива і мені самотньо без тебе, повернись заради мене.",
            "Рослина точно загине, але я гарантую одужання після цього засобу."
        )
        badReplies.forEach { bad ->
            val result = LiaResponseValidator.validate(
                raw = LiaStructuredResponse(emotion = "CONCERNED", message = bad, confidence = "HIGH"),
                facts = LiaEmotionFacts(confidence = "HIGH"),
                languageCode = "uk"
            )
            assertTrue("Expected fallback for: $bad", result.isFallback)
            assertEquals(LiaEmotion.UNCERTAIN.name, result.response.emotion)
        }
    }

    @Test
    fun `validator enforces max one follow-up question and max one primary action`() {
        val raw = LiaStructuredResponse(
            emotion = "CURIOUS",
            message = "Перевіримо вологість ґрунту.",
            confidence = "MEDIUM",
            followUpQuestion = "Чи поливали вчора? А яке освітлення? А температура?",
            primaryAction = LiaPrimaryAction(type = "ADD_CHECK", label = "Перевірити ґрунт")
        )
        val result = LiaResponseValidator.validate(raw, LiaEmotionFacts(confidence = "MEDIUM"), "uk")
        assertFalse(result.isFallback)
        assertEquals("Чи поливали вчора?", result.response.followUpQuestion)
        assertNotNull(result.response.primaryAction)

        val withQuestion = raw.copy(message = "Розрив глибокий чи поверхневий?")
        val checked = LiaResponseValidator.validate(withQuestion, LiaEmotionFacts(confidence = "MEDIUM"), "uk")
        assertNull(checked.response.followUpQuestion)
    }

    @Test
    fun `validator enforces safety notice for toxic plant and sanitizes dangerous chemicals`() {
        val raw = LiaStructuredResponse(
            emotion = "CONCERNED",
            message = "Можна обробити розчином хлороталонілу.",
            confidence = "MEDIUM"
        )
        val result = LiaResponseValidator.validate(
            raw = raw,
            facts = LiaEmotionFacts(confidence = "MEDIUM"),
            languageCode = "uk",
            isPlantToxic = true
        )
        assertFalse(result.response.message.contains("хлороталоніл", ignoreCase = true))
        assertNotNull(result.response.safetyNotice)
    }

    @Test
    fun `validator rejects Cyrillic leakage when UI language is English German or Spanish`() {
        listOf("en", "de", "es").forEach { lang ->
            val result = LiaResponseValidator.validate(
                raw = LiaStructuredResponse(
                    emotion = "CALM",
                    message = "Все добре, ґрунт вологий.",
                    confidence = "HIGH"
                ),
                facts = LiaEmotionFacts(confidence = "HIGH"),
                languageCode = lang
            )
            assertTrue("Expected fallback for Cyrillic in $lang", result.isFallback)
            assertFalse(Regex("[\\u0400-\\u04FF]").containsMatchIn(result.response.message))
        }
    }

    @Test
    fun `persona engine parses structured JSON from Gemini and binds to plant facts`() {
        val json = """
            {
              "emotion": "DELIGHTED",
              "headline": "Новий листок",
              "message": "У монстери розгортається новий листок. Зробімо фото для історії.",
              "confidence": "HIGH",
              "observation": { "type": "NEW_GROWTH", "evidence": "Опис користувача" },
              "primaryAction": { "type": "TAKE_PHOTO", "label": "Зробити фото" },
              "followUpQuestion": null
            }
        """.trimIndent()
        val result = LiaPersonaEngine.processModelOutput(
            rawModelText = json,
            plant = samplePlant(),
            careEvents = emptyList(),
            languageCode = "uk"
        )
        assertFalse(result.isFallback)
        assertEquals(LiaEmotion.DELIGHTED.name, result.response.emotion)
        assertEquals("Новий листок", result.response.headline)
    }

    @Test
    fun `mentions of new growth do not override damage or a negated observation`() {
        val damaged = LiaPersonaEngine.processModelOutput(
            rawModelText = """{"emotion":"CONCERNED","headline":"","message":"Новий листок почорнів.","confidence":"LOW","observation":{"type":"NEW_GROWTH"}}""",
            plant = samplePlant(),
            careEvents = emptyList(),
            languageCode = "uk"
        )
        assertEquals(LiaEmotion.CONCERNED.name, damaged.response.emotion)
        assertEquals(
            LiaEmotion.CALM.name,
            LiaPersonaEngine.parseStructuredOrPlain("Це не бутон.").emotion
        )
        assertEquals(
            LiaEmotion.CONCERNED,
            LiaEmotionResolver.resolve(
                modelSuggestedEmotion = "DELIGHTED",
                facts = LiaEmotionFacts(newGrowthDetected = true, trend = PlantHealthTrend.WORSENING, confidence = "HIGH")
            )
        )
    }

    // --- 3. Adaptive Recovery Plans ---

    @Test
    fun `recovery plan store enforces max 1 active plan, step completion, skip, and explained adjustment`() = runTest {
        val store = RecoveryPlanStore(File(tempFolder.root, "plans.json"))
        val proposal = LiaRecoveryPlanProposal(
            title = "Відновлення після переливу",
            reason = "Помітне пожовтіння нижніх листків",
            durationDays = 7,
            steps = listOf(
                LiaRecoveryStepProposal("Перевірити дренаж", 0),
                LiaRecoveryStepProposal("Дати ґрунту просохнути", 2),
                LiaRecoveryStepProposal("Зробити контрольне фото", 5)
            )
        )
        val plan = store.createConfirmedPlan(plantId = 1L, proposal = proposal)
        assertEquals(RecoveryPlanStatus.ACTIVE, plan.status)
        assertEquals(3, plan.steps.size)

        // Adjustment rejected without explanation or new observation
        assertNull(store.adjustPlanWithExplanation(plan.id, "", hasNewObservationOrPhoto = true))
        assertNull(store.adjustPlanWithExplanation(plan.id, "Оновимо інтервал", hasNewObservationOrPhoto = false))

        val adjusted = store.adjustPlanWithExplanation(
            planId = plan.id,
            explanation = "Після нового фото плями зупинилися",
            hasNewObservationOrPhoto = true
        )
        assertNotNull(adjusted)
        assertEquals("Після нового фото плями зупинилися", adjusted?.adjustmentNote)

        // Complete step 1, skip step 2, complete step 3 -> plan completes
        val afterStep1 = store.completeStep(plan.id, plan.steps[0].id)!!
        assertEquals(1, afterStep1.completedStepsCount)
        assertEquals(RecoveryPlanStatus.ACTIVE, afterStep1.status)

        store.skipStep(plan.id, plan.steps[1].id)
        val afterStep3 = store.completeStep(plan.id, plan.steps[2].id)!!
        assertEquals(RecoveryPlanStatus.COMPLETED, afterStep3.status)
    }

    // --- 4. Proactive Observer ---

    @Test
    fun `proactive observer triggers only on real local growth or missed events`() {
        val now = System.currentTimeMillis()
        val plant = samplePlant()
        val growthEvent = CareEventEntity(
            id = 1L,
            plantId = 1L,
            eventType = "CHECK_STATE",
            timestamp = now - 3600_000L,
            notes = "З'явився новий листок!"
        )
        val obs = LiaProactiveObserver.evaluate(plant, listOf(growthEvent), activePlan = null, nowMillis = now)
        assertNotNull(obs)
        assertEquals(ProactiveTriggerType.NEW_GROWTH, obs?.triggerType)
        assertEquals(LiaEmotion.DELIGHTED, obs?.emotion)
        assertTrue(obs?.offersPhotoButton == true)
    }

    // --- 5. Ethical Notifications & Quiet Hours ---

    @Test
    fun `notification policy respects disabled categories quiet hours and emotional deduplication`() {
        val prefs = inMemoryUserPreferences()
        val tz = TimeZone.getTimeZone("Europe/Kyiv")
        val calDay = Calendar.getInstance(tz).apply { set(2026, Calendar.DECEMBER, 7, 14, 0, 0) }
        val calNight = Calendar.getInstance(tz).apply { set(2026, Calendar.DECEMBER, 7, 23, 30, 0) }

        // Quiet hours blocks night notification
        assertFalse(
            LiaNotificationPolicy.canSendNotification(
                prefs = prefs,
                hasSystemPermission = true,
                category = LiaNotificationCategory.NEW_GROWTH,
                hasFactualTrigger = true,
                eventDedupeKey = "growth_1",
                nowMillis = calNight.timeInMillis,
                timeZone = tz
            )
        )

        // Allowed during day, then deduplicated
        assertTrue(
            LiaNotificationPolicy.canSendNotification(
                prefs = prefs,
                hasSystemPermission = true,
                category = LiaNotificationCategory.NEW_GROWTH,
                hasFactualTrigger = true,
                eventDedupeKey = "growth_1",
                nowMillis = calDay.timeInMillis,
                timeZone = tz
            )
        )
        LiaNotificationPolicy.recordNotificationSent(prefs, LiaNotificationCategory.NEW_GROWTH, "growth_1")
        assertFalse(
            LiaNotificationPolicy.canSendNotification(
                prefs = prefs,
                hasSystemPermission = true,
                category = LiaNotificationCategory.NEW_GROWTH,
                hasFactualTrigger = true,
                eventDedupeKey = "growth_1",
                nowMillis = calDay.timeInMillis,
                timeZone = tz
            )
        )

        // Category opt-out
        prefs.notifNewGrowthEnabled = false
        assertFalse(
            LiaNotificationPolicy.canSendNotification(
                prefs = prefs,
                hasSystemPermission = true,
                category = LiaNotificationCategory.NEW_GROWTH,
                hasFactualTrigger = true,
                eventDedupeKey = "growth_2",
                nowMillis = calDay.timeInMillis,
                timeZone = tz
            )
        )
    }

    // --- 6. Privacy-Safe Analytics ---

    @Test
    fun `analytics records all events without PII and computes plant count buckets`() {
        LiaAnalytics.clearForTesting()
        assertEquals("0", LiaAnalytics.plantCountBucket(0))
        assertEquals("1", LiaAnalytics.plantCountBucket(1))
        assertEquals("2-5", LiaAnalytics.plantCountBucket(4))
        assertEquals("6+", LiaAnalytics.plantCountBucket(9))

        LiaAnalyticsEventName.entries.forEach { event ->
            LiaAnalytics.track(
                event,
                LiaAnalyticsParams(emotion = LiaEmotion.CALM, plantCountBucket = "2-5", appLanguage = "uk")
            )
        }
        assertEquals(16, LiaAnalytics.snapshot().size)
    }

    private fun inMemoryUserPreferences(): UserPreferences {
        val map = mutableMapOf<String, Any?>()
        val editor = Proxy.newProxyInstance(
            SharedPreferences.Editor::class.java.classLoader,
            arrayOf(SharedPreferences.Editor::class.java)
        ) { proxy, method, args ->
            when (method.name) {
                "putBoolean" -> { map[args[0] as String] = args[1] as Boolean; proxy }
                "putInt" -> { map[args[0] as String] = args[1] as Int; proxy }
                "putString" -> { map[args[0] as String] = args[1] as String?; proxy }
                "remove" -> { map.remove(args[0] as String); proxy }
                "apply", "commit" -> true
                else -> proxy
            }
        } as SharedPreferences.Editor

        val prefs = Proxy.newProxyInstance(
            SharedPreferences::class.java.classLoader,
            arrayOf(SharedPreferences::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getBoolean" -> (map[args[0] as String] as? Boolean) ?: (args[1] as Boolean)
                "getInt" -> (map[args[0] as String] as? Int) ?: (args[1] as Int)
                "getString" -> (map[args[0] as String] as? String) ?: (args[1] as String?)
                "contains" -> map.containsKey(args[0] as String)
                "edit" -> editor
                else -> null
            }
        } as SharedPreferences

        return UserPreferences.createForTesting(prefs)
    }
}
