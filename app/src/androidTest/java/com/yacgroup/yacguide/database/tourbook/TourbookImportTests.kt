/*
 * Copyright (C) 2026 Christian Sommer
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.yacgroup.yacguide.database.tourbook

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.yacgroup.yacguide.database.DatabaseWrapper
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import java.io.File

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TourbookImportTests {

    private lateinit var _context: Context
    private lateinit var _db: DatabaseWrapper

    @BeforeAll
    fun setup() {
        _context = ApplicationProvider.getApplicationContext()
        _db = DatabaseWrapper(_context)
        _cleanDb()
    }

    @AfterEach
    fun cleanupAfterEach() {
        _cleanDb()
    }

    @AfterAll
    fun teardown() {
        _cleanDb()
    }

    private fun _cleanDb() {
        _db.deleteAscends()
        _db.deletePartners()
    }

    private fun _ascendJson(
        routeId: Int = 1,
        styleId: Int = 0,
        year: Int = 2020,
        month: Int = 6,
        day: Int = 15,
        partners: List<String> = emptyList(),
        notes: String = ""
    ): JSONObject = JSONObject().apply {
        put(TourbookExchangeKeys.eROUTE.key, routeId.toString())
        put(TourbookExchangeKeys.eSTYLE.key, styleId.toString())
        put(TourbookExchangeKeys.eYEAR.key, year.toString())
        put(TourbookExchangeKeys.eMONTH.key, month.toString())
        put(TourbookExchangeKeys.eDAY.key, day.toString())
        put(TourbookExchangeKeys.ePARTNERS.key, JSONArray().apply { partners.forEach { put(it) } })
        put(TourbookExchangeKeys.eNOTES.key, notes)
    }

    private fun _import(jsonAscends: JSONArray) {
        _importRaw(jsonAscends.toString())
    }

    private fun _importRaw(content: String) {
        // A fresh temp file per import keeps tests independent of each other and
        // safe under parallel execution; it is deleted again after the import.
        val file = File.createTempFile("tourbook_import_test", ".json", _context.cacheDir)
        try {
            file.writeText(content, Charsets.UTF_8)
            val uri = Uri.fromFile(file)
            runTest {
                JsonImporter(_db, _context.contentResolver).import(uri)
            }
        } finally {
            file.delete()
        }
    }

    // A complete entry is imported with all fields intact: raw route/style ids,
    // date, notes, and partner names resolved to partner records.
    @Test
    fun import_singleFullEntry_writesRawIdsNotesAndPartners() {
        _import(JSONArray().apply {
            put(_ascendJson(
                routeId = 42, styleId = 1, year = 2020, month = 6, day = 15,
                partners = listOf("Partner1", "Partner2"), notes = "Great day"
            ))
        })

        val ascends = _db.getAscends()
        assertEquals(1, ascends.size)
        val ascend = ascends[0]
        assertEquals(42, ascend.routeId)
        assertEquals(1, ascend.styleId)
        assertEquals(2020, ascend.year)
        assertEquals(6, ascend.month)
        assertEquals(15, ascend.day)
        assertEquals("Great day", ascend.notes)
        assertEquals(
            listOf("Partner1", "Partner2"),
            _db.getPartnerNames(ascend.partnerIds.orEmpty())
        )
    }

    // An entry with an empty partners array is stored with an empty partner id list.
    @Test
    fun import_entryWithoutPartners_writesEmptyPartnerList() {
        _import(JSONArray().apply {
            put(_ascendJson(partners = emptyList()))
        })

        val ascend = _db.getAscends().first()
        assertTrue(ascend.partnerIds.orEmpty().isEmpty())
    }

    // A file with several entries stores every entry, each keeping its own route id.
    @Test
    fun import_multipleEntries_storesAllWithDistinctRouteIds() {
        _import(JSONArray().apply {
            put(_ascendJson(routeId = 10, year = 2020, month = 1, day = 1))
            put(_ascendJson(routeId = 20, year = 2021, month = 2, day = 2))
            put(_ascendJson(routeId = 30, year = 2022, month = 3, day = 3))
        })

        val ascends = _db.getAscends()
        assertEquals(3, ascends.size)
        assertEquals(setOf(10, 20, 30), ascends.map { it.routeId }.toSet())
        assertEquals(
            listOf(2020, 2021, 2022),
            ascends.sortedBy { it.routeId }.map { it.year }
        )
    }

    // The same partner name (ignoring surrounding whitespace) referenced by several
    // entries maps to a single partner record shared by all ascends.
    @Test
    fun import_samePartnerNameReferencedByMultipleEntries_reusesSinglePartnerRecord() {
        _import(JSONArray().apply {
            put(_ascendJson(routeId = 1, partners = listOf("Partner1")))
            put(_ascendJson(routeId = 2, partners = listOf(" Partner1 ")))
        })

        assertEquals(1, _db.getPartners().size)
        val ascends = _db.getAscends()
        val partnerIds = ascends.map { it.partnerIds.orEmpty().single() }.toSet()
        assertEquals(1, partnerIds.size)
        assertEquals("Partner1", _db.getPartner(partnerIds.single())?.name)
    }

    // Importing again replaces the previous import entirely: old ascends and
    // partners are deleted, only the new entry remains.
    @Test
    fun import_replacesPreviouslyImportedAscendsAndPartners() {
        _import(JSONArray().apply {
            put(_ascendJson(routeId = 1, partners = listOf("OldPartner")))
        })
        assertEquals(1, _db.getAscends().size)
        assertEquals(1, _db.getPartners().size)

        _import(JSONArray().apply {
            put(_ascendJson(routeId = 2, partners = listOf("NewPartner")))
        })

        val ascends = _db.getAscends()
        assertEquals(1, ascends.size)
        assertEquals(2, ascends[0].routeId)
        val partners = _db.getPartners()
        assertEquals(1, partners.size)
        assertEquals("NewPartner", partners[0].name)
    }

    // Importing an empty array wipes previously imported data: the importer
    // deletes existing ascends and partners after parsing and then inserts
    // zero new entries.
    @Test
    fun import_emptyArray_leavesDbEmpty() {
        _import(JSONArray().apply {
            put(_ascendJson(routeId = 1, partners = listOf("Partner1")))
        })
        assertEquals(1, _db.getAscends().size)
        assertEquals(1, _db.getPartners().size)

        _import(JSONArray())

        assertTrue(_db.getAscends().isEmpty())
        assertTrue(_db.getPartners().isEmpty())
    }

    // An entry missing any required field (route, style, year, month, day, partners)
    // is rejected with a JSONException, since the importer reads them via
    // getString/getJSONArray which throw on absent keys. Notes are exempt:
    // the exporter omits the notes key for ascends without notes, so the
    // importer must accept its absence (see import_missingNotes_importsWithNullNotes).
    @ParameterizedTest
    @EnumSource(TourbookExchangeKeys::class, names = ["eNOTES"], mode = EnumSource.Mode.EXCLUDE)
    fun import_missingRequiredField_throwsJsonException(key: TourbookExchangeKeys) {
        val jsonAscends = JSONArray().apply {
            put(_ascendJson().apply { remove(key.key) })
        }

        assertThrows(JSONException::class.java) { _import(jsonAscends) }
    }

    // A non-numeric value in a numeric field is rejected with a JSONException
    // instead of silently importing as 0, since the importer reads numeric
    // fields via ParserUtils.jsonField2IntStrict.
    @ParameterizedTest
    @EnumSource(TourbookExchangeKeys::class, names = ["eROUTE", "eSTYLE", "eYEAR", "eMONTH", "eDAY"])
    fun import_nonNumericField_throwsJsonException(key: TourbookExchangeKeys) {
        val jsonAscends = JSONArray().apply {
            put(_ascendJson().apply { put(key.key, "abc") })
        }

        assertThrows(JSONException::class.java) { _import(jsonAscends) }
    }

    // An entry without a notes key is imported with null notes. The exporter omits
    // the key for ascends without notes, so the importer must tolerate its absence
    // for the export -> import round trip to work.
    @Test
    fun import_missingNotes_importsWithNullNotes() {
        _import(JSONArray().apply {
            put(_ascendJson().apply { remove(TourbookExchangeKeys.eNOTES.key) })
        })

        val ascend = _db.getAscends().first()
        assertNull(ascend.notes)
    }

    // Input that is not valid JSON at all is rejected with a JSONException
    // when the importer parses it as a JSONArray.
    @Test
    fun import_malformedJson_throwsJsonException() {
        assertThrows(JSONException::class.java) { _importRaw("this is not json {") }
    }
}
