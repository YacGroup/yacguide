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
import com.yacgroup.yacguide.database.Ascend
import com.yacgroup.yacguide.database.DatabaseWrapper
import com.yacgroup.yacguide.database.tourbook.TourbookExportTestFixture.Companion.ASCEND_NULL_PARTNER_IDS
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import java.io.File

/*********************************************************************
 * Round trip tests for the ID-based JSON exchange format:
 * export the fixture database with JsonExporter, re-import the exported
 * file with JsonImporter, and verify the database content survives.
 *
 * Only the plain JsonExporter produces the TourbookExchangeKeys format
 * that JsonImporter reads; the verbose JSON and CSV exports are
 * human-readable one-way formats and not part of the round trip.
 *
 * Note: the importer reassigns ascend and partner ids sequentially, so
 * ascends are compared as multisets of their preserved fields (routeId,
 * style, date, notes, partner names) and partners by name, not by id.
 * No single field is unique per fixture ascend (Ascend7 shares its route
 * with Ascend1), so matching by routeId alone would be ambiguous.
 ********************************************************************/
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TourbookExportImportRoundTripTests {

    private lateinit var _context: Context
    private lateinit var _db: DatabaseWrapper

    @BeforeAll
    fun setup() {
        _context = ApplicationProvider.getApplicationContext()
    }

    @AfterAll
    fun teardown() {
        if (::_db.isInitialized) {
            TourbookExportTestFixture.cleanDb(_db)
        }
    }

    // Re-seeds the fixture database so each test starts from a defined state,
    // independent of test execution order.
    private fun _seedFixture() {
        _db = TourbookExportTestFixture.setUpDb(_context)
    }

    // Exports the current database to a JSON file and re-imports that file.
    private fun _exportAndImport() {
        val file = File(_context.cacheDir, "tourbook_roundtrip_test.json")
        val uri = Uri.fromFile(file)
        runTest {
            JsonExporter(_context.contentResolver, _db).export(uri)
            JsonImporter(_db, _context.contentResolver).import(uri)
        }
    }

    // Verifies every fixture ascend survives the round trip with style, date, notes
    // and partner names intact. Ascends are compared as multisets of normalized
    // tuples, because the importer reassigns ids and no single field (e.g. the
    // routeId) is unique per fixture ascend (Ascend7 shares its route with Ascend1).
    @Test
    fun roundTrip_allFixtureAscends_preservesAscendFields() {
        _seedFixture()
        val expected = _db.getAscends().map { it.roundTripKey(_db) }.groupingBy { it }.eachCount()

        _exportAndImport()

        val actual = _db.getAscends().map { it.roundTripKey(_db) }.groupingBy { it }.eachCount()
        assertEquals(expected, actual)
    }

    // Normalizes an ascend to the fields the exchange format preserves: raw route id,
    // style, date parts, notes and resolved partner names. Ids are reassigned on
    // import, so they are deliberately not part of the key.
    private fun Ascend.roundTripKey(db: DatabaseWrapper): List<Any?> = listOf(
        routeId, styleId, year, month, day, notes, db.getPartnerNames(partnerIds.orEmpty())
    )

    // Verifies the partner records are recreated with the same names, and that
    // a partner referenced by several ascends still maps to a single record.
    @Test
    fun roundTrip_partners_recreatedWithSameNames() {
        _seedFixture()
        val originalNames = _db.getPartners().map { it.name }.toSet()

        _exportAndImport()

        val importedPartners = _db.getPartners()
        assertEquals(originalNames, importedPartners.map { it.name }.toSet())
        assertEquals(originalNames.size, importedPartners.size)
    }

    // Verifies an ascend with null partnerIds survives the round trip: the exporter
    // normalizes null via orEmpty() and always writes the partners key, so the
    // importer stores an empty (non-null) list. Both read the same via orEmpty().
    @Test
    fun roundTrip_nullPartnerIds_becomesEmptyList() {
        _seedFixture()

        _exportAndImport()

        val imported = _db.getAscends().first { it.routeId == ASCEND_NULL_PARTNER_IDS.routeId }
        assertTrue(imported.partnerIds.orEmpty().isEmpty())
        assertEquals(emptyList<String>(), _db.getPartnerNames(imported.partnerIds.orEmpty()))
        assertEquals(ASCEND_NULL_PARTNER_IDS.notes, imported.notes)
    }
}