package com.h4control

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import com.h4control.data.resetWhenDamaged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** A settings file that cannot be read used to crash the app at every start. */
class DamagedSettingsTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun damagedFileStartsOverAndCanBeWrittenAgain() = runBlocking {
        val file = folder.newFile("test.preferences_pb")
        file.writeBytes(ByteArray(64) { 0xFF.toByte() })
        val store = PreferenceDataStoreFactory.create(resetWhenDamaged("test")) { file }
        assertTrue(store.data.first().asMap().isEmpty())
        val rows = intPreferencesKey("rows")
        store.edit { it[rows] = 2 }
        assertEquals(2, store.data.first()[rows])
    }
}
