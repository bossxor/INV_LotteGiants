package com.bossxor.lottegiants.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class UserSettingsBackupCodecTest {
    @Test fun rejectsIncompleteAndUnsupportedFiles() {
        listOf("{}", """{"favorites":[]}""", """{"version":1}""",
            """{"version":1,"favorites":[]}""", """{"version":2,"favorites":[]}""", """{"version":"1","favorites":[]}""",
            """{"version":1,"favorites":null}""", """{"version":1,"favorites":[null]}""", "[]"
        ).forEach { raw ->
            assertThrows(raw, IllegalArgumentException::class.java) { UserSettingsBackupCodec.decode(raw) }
        }
    }

    @Test fun acceptsExplicitV1AndShowsPreview() {
        val exported = UserSettingsBackupCodec.encode(UserSettingsBackup(myTeam = "LT"))
        val backup = UserSettingsBackupCodec.decode(exported.dropLast(1) + ""","extra":true}""")
        val preview = UserSettingsBackupPreview(backup)
        assertEquals("LT", preview.myTeam)
        assertEquals(0, preview.favoriteCount)
    }

    @Test fun acceptsLegacySignatureWithOmittedEmptyFavorites() {
        val backup = UserSettingsBackupCodec.decode(
            """{"notifications":{"GAME_START":true},"liveMode":"FULL","theme":"SYSTEM"}"""
        )
        assertEquals(emptyList<Any>(), backup.favorites)
        assertEquals(1, backup.version)
    }

    @Test fun defaultBackupRoundTripsWithRequiredFields() {
        val backup = UserSettingsBackup()
        assertEquals(backup, UserSettingsBackupCodec.decode(UserSettingsBackupCodec.encode(backup)))
    }
}
