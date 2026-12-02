package com.rasa.app

import com.rasa.app.core.database.RasaDatabase
import com.rasa.app.core.database.entity.*
import com.rasa.app.data.backup.*
import org.junit.Assert.*
import org.junit.Test

class BackupCodecTest {
    private fun sample() = BackupFile(
        schemaVersion = RasaDatabase.VERSION, createdAt = 1L,
        periods = listOf(TrackingPeriod(1, "دوره", 100, 21, 120)),
        habits = listOf(Habit(1, "مطالعه \"فارسی\"", colorArgb = 1, startDate = 100)),
        habitEntries = listOf(DailyHabitEntry(1, 1, 1, 100, note = "یادداشت\nچندخطی"))
    )

    @Test fun roundTrip() {
        val f = sample()
        val back = BackupCodec.decode(BackupCodec.encode(f))
        assertEquals(f, back)
    }

    @Test fun encryptionRoundTripAndWrongPassword() {
        val plain = BackupCodec.encode(sample()).toByteArray()
        val enc = BackupCrypto.encrypt(plain, "secret-123")
        assertTrue(BackupCrypto.isEncrypted(enc))
        assertFalse(BackupCrypto.isEncrypted(plain))
        assertArrayEquals(plain, BackupCrypto.decrypt(enc, "secret-123"))
        try { BackupCrypto.decrypt(enc, "wrong"); fail("expected BackupException") } catch (_: BackupException) {}
    }

    @Test fun validateRejectsOrphanEntries() {
        val bad = sample().copy(habits = emptyList())
        try { BackupCodec.validate(bad); fail() } catch (_: BackupException) {}
    }

    @Test fun validateRejectsForeignFileAndNewerSchema() {
        try { BackupCodec.validate(sample().copy(format = "other")); fail() } catch (_: BackupException) {}
        try { BackupCodec.validate(sample().copy(schemaVersion = RasaDatabase.VERSION + 1)); fail() } catch (_: BackupException) {}
    }

    @Test fun garbageIsRejected() {
        try { BackupCodec.decode("not json"); fail() } catch (_: BackupException) {}
    }

    @Test fun summaryCounts() {
        val s = BackupCodec.summary(sample())
        assertEquals(1, s.periods); assertEquals(1, s.habits); assertEquals(1, s.habitEntries)
    }
}
