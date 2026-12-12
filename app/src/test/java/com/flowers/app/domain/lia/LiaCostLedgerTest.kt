package com.flowers.app.domain.lia

import com.flowers.app.data.analytics.LiaBillableTokens
import com.flowers.app.data.analytics.LiaCostFeature
import com.flowers.app.data.analytics.LiaCostLedger
import com.flowers.app.data.analytics.LiaGenerationOutcome
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File

class LiaCostLedgerTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun `export preserves categories and leaves unknown billing blank`() {
        val file = File(folder.root, "costs.csv")
        val ledger = LiaCostLedger(file)
        val usage = LiaBillableTokens(1_000, 200, 300, 100)
        assertEquals(0.001246, usage.estimatedUsd(), 0.000000001)
        for (feature in LiaCostFeature.entries) {
            ledger.record(feature, feature == LiaCostFeature.PHOTO_ANALYSIS, LiaGenerationOutcome.RESPONSE, usage)
        }
        ledger.record(LiaCostFeature.CHAT, false, LiaGenerationOutcome.TIMEOUT, null)
        val output = ByteArrayOutputStream()
        LiaCostLedger(file).export(output)
        val rows = output.toString(Charsets.UTF_8.name()).trimEnd().lines().map { it.split(',') }
        assertEquals(LiaCostFeature.entries.map { it.name }, rows.drop(1).take(4).map { it[2] })
        assertEquals("0.001246", rows[1][9])
        assertEquals("TIMEOUT", rows.last()[4])
        assertEquals("", rows.last()[9])
    }
}
