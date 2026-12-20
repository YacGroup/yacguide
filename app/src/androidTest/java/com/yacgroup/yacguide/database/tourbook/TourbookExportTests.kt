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
import com.yacgroup.yacguide.database.AscendVerbose
import com.yacgroup.yacguide.database.DatabaseWrapper
import com.yacgroup.yacguide.database.tourbook.TourbookExportTestFixture.Companion.ASCEND
import com.yacgroup.yacguide.database.tourbook.TourbookExportTestFixture.Companion.ASCEND_NO_NOTES
import com.yacgroup.yacguide.database.tourbook.TourbookExportTestFixture.Companion.ASCEND_NO_PARTNERS
import com.yacgroup.yacguide.database.tourbook.TourbookExportTestFixture.Companion.ASCEND_NULL_PARTNER_IDS
import com.yacgroup.yacguide.database.tourbook.TourbookExportTestFixture.Companion.ASCEND_SHARED_ROUTE_AND_DATE
import com.yacgroup.yacguide.database.tourbook.TourbookExportTestFixture.Companion.ASCEND_SPECIAL_CHARS
import com.yacgroup.yacguide.database.tourbook.TourbookExportTestFixture.Companion.ORPHAN_ASCEND
import kotlinx.coroutines.test.runTest
import org.apache.commons.csv.CSVFormat
import org.apache.commons.csv.CSVParser
import org.json.JSONArray
import org.json.JSONObject
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import java.io.File

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TourbookEntryVerboseTests {

    private lateinit var _db: DatabaseWrapper

    @BeforeAll
    fun setup() {
        _db = TourbookExportTestFixture.setUpDb(ApplicationProvider.getApplicationContext())
    }

    @AfterAll
    fun teardown() {
        TourbookExportTestFixture.cleanDb(_db)
    }

    // Finds the AscendVerbose row matching the given ascend by date (day, month,
    // year), styleId and notes. No single field is unique per fixture ascend:
    // Ascend7 shares its date and styleId with Ascend3, so notes is needed to
    // disambiguate them.
    private fun findVerbose(ascend: Ascend): AscendVerbose {
        return _db.getAscendsVerbose().first {
            it.day == ascend.day && it.month == ascend.month &&
            it.year == ascend.year && it.styleId == ascend.styleId &&
            it.notes == ascend.notes
        }
    }

    // Builds a TourbookEntryVerbose for the given fixture ascend via the same
    // code path used by the exporters: getAscendsVerbose() + getPartnerNameMap().
    private fun buildEntry(ascend: Ascend): TourbookEntryVerbose {
        return TourbookEntryVerbose.fromVerbose(findVerbose(ascend), _db.getPartnerNameMap())
    }

    // Verifies the exported column names are fixed and in the same order as values().
    @Test
    fun keys_returnsFixedFieldNamesInValuesOrder() {
        assertEquals(
            listOf(
                "country", "regionName", "sectorFirstName", "sectorSecondName",
                "rockFirstName", "rockSecondName", "routeFirstName", "routeSecondName",
                "routeGrade", "notes", "date", "style", "partners"
            ),
            TourbookEntryVerbose.keys()
        )
    }

    // Verifies all fields resolve correctly when the full route hierarchy exists.
    @Test
    fun values_fullHierarchyAvailable_returnsResolvedFields() {
        val entry = buildEntry(ASCEND)

        assertEquals(
            listOf(
                "Country1", "Region1", "Sector1First", "Sector1Second",
                "Rock1First", "Rock1Second", "Route1First", "Route1Second",
                "7a", "Great day", "15.06.2020", "Onsight", "Partner1,Partner2"
            ),
            entry.values()
        )
    }

    // Verifies that the initialization logic of TourbookEntryVerbose works as expected:
    // asMap() pairs each key with the value at the same position, and keys() and
    // values() have the same length. The size check is the point of this test: the
    // two lists are maintained by hand (see the NOTE in TourbookEntryVerbose), so a
    // desync must fail here directly instead of being masked by a zip-based comparison.
    @Test
    fun asMap_fullHierarchyAvailable_mapsKeysToValues() {
        val entry = buildEntry(ASCEND)
        val map = entry.asMap()

        assertEquals(TourbookEntryVerbose.keys().size, entry.values().size)
        assertEquals(TourbookEntryVerbose.keys().toSet(), map.keys)
        TourbookEntryVerbose.keys().forEachIndexed { index, key ->
            assertEquals(entry.values()[index], map[key], "mismatch for key '$key'")
        }
    }

    // Verifies fields resolve to empty strings when the route and its ancestors were deleted.
    @Test
    fun values_routeAndAncestorsMissing_returnsEmptyStringsForResolvedFields() {
        val entry = buildEntry(ORPHAN_ASCEND)

        assertEquals(
            listOf(
                "", "", "", "",
                "", "", "", "",
                "", "", "02.01.2021", "Nachstieg", ""
            ),
            entry.values()
        )
    }

    // Verifies an ascend without notes but with a partner resolves the partner and leaves notes empty.
    @Test
    fun values_ascendWithoutNotesButWithPartner_returnsEmptyNotesAndResolvedPartner() {
        val entry = buildEntry(ASCEND_NO_NOTES)

        assertEquals(
            listOf(
                "Country1", "Region1", "Sector1First", "Sector1Second",
                "Rock1First", "Rock1Second", "Route2First", "Route2Second",
                "6c", "", "05.03.2022", "Rotpunkt", "Partner1"
            ),
            entry.values()
        )
    }

    // Verifies an ascend with notes but without partners resolves the notes and leaves partners empty.
    @Test
    fun values_ascendWithNotesButWithoutPartners_returnsNotesAndEmptyPartners() {
        val entry = buildEntry(ASCEND_NO_PARTNERS)

        assertEquals(
            listOf(
                "Country1", "Region1", "Sector1First", "Sector1Second",
                "Rock2First", "Rock2Second", "Route3First", "Route3Second",
                "8a", "Solo session", "20.07.2023", "Solo", ""
            ),
            entry.values()
        )
    }

    // Verifies an ascend with null partnerIds resolves the partners field to an
    // empty string (TourbookEntryVerbose normalizes null via orEmpty()).
    @Test
    fun values_nullPartnerIds_returnsEmptyPartners() {
        val entry = buildEntry(ASCEND_NULL_PARTNER_IDS)

        assertEquals(
            listOf(
                "Country1", "Region1", "Sector2First", "Sector2Second",
                "Rock3First", "Rock3Second", "Route4First", "Route4Second",
                "7b", "No partner list", "10.09.2024", "Alles frei", ""
            ),
            entry.values()
        )
    }

    // Verifies the year is zero-padded to four digits ("0990"), not space-padded
    // (" 990"), so a year below 1000 cannot corrupt the fixed-width date column.
    @Test
    fun values_yearBelow1000_zeroPadsYear() {
        val verbose = findVerbose(ASCEND).copy(year = 990)
        val entry = TourbookEntryVerbose.fromVerbose(verbose, _db.getPartnerNameMap())

        assertEquals("15.06.0990", entry.date)
    }
}

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class JsonExporterTests {

    private lateinit var _context: Context
    private lateinit var _db: DatabaseWrapper

    @BeforeAll
    fun setup() {
        _context = ApplicationProvider.getApplicationContext()
        _db = TourbookExportTestFixture.setUpDb(_context)
    }

    @AfterAll
    fun teardown() {
        TourbookExportTestFixture.cleanDb(_db)
    }

    private fun exportAndParse(): JSONArray {
        val file = File(_context.cacheDir, "tourbook_export_test.json")
        val uri = Uri.fromFile(file)
        runTest {
            JsonExporter(_context.contentResolver, _db).export(uri)
        }
        return JSONArray(file.readText(Charsets.UTF_8))
    }

    // Finds the exported entry for a given ascend via its raw route id and date parts.
    // No single written field is unique per fixture ascend (Ascend7 shares its route
    // with Ascend1 and its date with Ascend3), so the route id alone is not sufficient.
    private fun JSONArray.findEntry(ascend: Ascend): JSONObject {
        return (0 until length())
            .map { getJSONObject(it) }
            .first {
                it.getString(TourbookExchangeKeys.eROUTE.key) == ascend.routeId.toString() &&
                    it.getString(TourbookExchangeKeys.eYEAR.key) == ascend.year.toString() &&
                    it.getString(TourbookExchangeKeys.eMONTH.key) == ascend.month.toString() &&
                    it.getString(TourbookExchangeKeys.eDAY.key) == ascend.day.toString()
            }
    }

    // Verifies the JSON export contains exactly one entry per ascend in the database.
    @Test
    fun export_writesOneEntryPerAscend() {
        assertEquals(_db.getAscends().size, exportAndParse().length())
    }

    // Verifies raw ids, date parts, notes and resolved partner names are written for a full ascend.
    @Test
    fun export_fullAscend_writesRawIdsAndPartnerNames() {
        val entry = exportAndParse().findEntry(ASCEND)

        assertEquals(ASCEND.styleId.toString(), entry.getString(TourbookExchangeKeys.eSTYLE.key))
        assertEquals(ASCEND.year.toString(), entry.getString(TourbookExchangeKeys.eYEAR.key))
        assertEquals(ASCEND.month.toString(), entry.getString(TourbookExchangeKeys.eMONTH.key))
        assertEquals(ASCEND.day.toString(), entry.getString(TourbookExchangeKeys.eDAY.key))
        assertEquals("Great day", entry.getString(TourbookExchangeKeys.eNOTES.key))

        val partners = entry.getJSONArray(TourbookExchangeKeys.ePARTNERS.key)
        assertEquals(listOf("Partner1", "Partner2"), (0 until partners.length()).map { partners.getString(it) })
    }

    // Verifies missing notes are omitted and missing partners export as an empty array.
    @Test
    fun export_ascendWithoutNotesOrPartners_omitsNotesAndWritesEmptyPartnerList() {
        val entry = exportAndParse().findEntry(ORPHAN_ASCEND)

        assertFalse(entry.has(TourbookExchangeKeys.eNOTES.key))
        assertEquals(0, entry.getJSONArray(TourbookExchangeKeys.ePARTNERS.key).length())
    }

    // Verifies an ascend without notes but with partners omits notes and writes the partner names.
    @Test
    fun export_ascendWithoutNotesButWithPartners_omitsNotesAndWritesPartnerNames() {
        val entry = exportAndParse().findEntry(ASCEND_NO_NOTES)

        assertFalse(entry.has(TourbookExchangeKeys.eNOTES.key))
        val partners = entry.getJSONArray(TourbookExchangeKeys.ePARTNERS.key)
        assertEquals(listOf("Partner1"), (0 until partners.length()).map { partners.getString(it) })
    }

    // Verifies an ascend with notes but without partners writes the notes and an empty partner list.
    @Test
    fun export_ascendWithNotesButWithoutPartners_writesNotesAndEmptyPartnerList() {
        val entry = exportAndParse().findEntry(ASCEND_NO_PARTNERS)

        assertEquals("Solo session", entry.getString(TourbookExchangeKeys.eNOTES.key))
        assertEquals(0, entry.getJSONArray(TourbookExchangeKeys.ePARTNERS.key).length())
    }

    // Verifies an ascend with null partnerIds still writes the partners key (unlike
    // notes, which is omitted when null): the exporter normalizes null via orEmpty()
    // and always writes an, possibly empty, partners array.
    @Test
    fun export_nullPartnerIds_writesEmptyPartnerArray() {
        val entry = exportAndParse().findEntry(ASCEND_NULL_PARTNER_IDS)

        assertTrue(entry.has(TourbookExchangeKeys.ePARTNERS.key))
        assertEquals(0, entry.getJSONArray(TourbookExchangeKeys.ePARTNERS.key).length())
        assertEquals("No partner list", entry.getString(TourbookExchangeKeys.eNOTES.key))
    }
}

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class JsonVerboseExporterTests {

    private lateinit var _context: Context
    private lateinit var _db: DatabaseWrapper

    @BeforeAll
    fun setup() {
        _context = ApplicationProvider.getApplicationContext()
        _db = TourbookExportTestFixture.setUpDb(_context)
    }

    @AfterAll
    fun teardown() {
        TourbookExportTestFixture.cleanDb(_db)
    }

    private fun exportAndParse(): JSONArray {
        val file = File(_context.cacheDir, "tourbook_export_verbose_test.json")
        val uri = Uri.fromFile(file)
        runTest {
            JsonVerboseExporter(_context.contentResolver, _db).export(uri)
        }
        return JSONArray(file.readText(Charsets.UTF_8))
    }

    // Verifies the verbose JSON export writes one entry per ascend using the verbose keys.
    @Test
    fun export_writesOneEntryPerAscendUsingVerboseKeys() {
        val jsonAscends = exportAndParse()
        assertEquals(_db.getAscends().size, jsonAscends.length())

        for (i in 0 until jsonAscends.length()) {
            val entry = jsonAscends.getJSONObject(i)
            assertEquals(TourbookEntryVerbose.keys().toSet(), entry.keys().asSequence().toSet())
        }
    }

    // Verifies the verbose JSON export contains exactly the entries TourbookEntryVerbose
    // produces for every fixture ascend. Expected and actual entries are compared as
    // multisets, so the test is independent of export order and does not assume any
    // field (e.g. the date) is unique per ascend.
    @Test
    fun export_allAscends_matchTourbookEntryVerboseValues() {
        val jsonAscends = exportAndParse()
        val actual = (0 until jsonAscends.length())
            .map { jsonAscends.getJSONObject(it) }
            .map { entry -> TourbookEntryVerbose.keys().associateWith { entry.getString(it) } }

        val partnerNames = _db.getPartnerNameMap()
        val expected = _db.getAscendsVerbose()
            .map { TourbookEntryVerbose.fromVerbose(it, partnerNames).asMap() }

        assertEquals(expected.groupingBy { it }.eachCount(), actual.groupingBy { it }.eachCount())
    }
}

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CsvExporterTests {

    private lateinit var _context: Context
    private lateinit var _db: DatabaseWrapper

    @BeforeAll
    fun setup() {
        _context = ApplicationProvider.getApplicationContext()
        _db = TourbookExportTestFixture.setUpDb(_context)
    }

    @AfterAll
    fun teardown() {
        TourbookExportTestFixture.cleanDb(_db)
    }

    private fun exportAndParse(): CSVParser {
        val file = File(_context.cacheDir, "tourbook_export_test.csv")
        val uri = Uri.fromFile(file)
        runTest {
            CsvExporter(_context.contentResolver, _db).export(uri)
        }
        val format = CSVFormat.Builder.create(CSVFormat.DEFAULT).apply {
            setHeader()
            setSkipHeaderRecord(true)
        }.get()
        return CSVParser.parse(file.readText(Charsets.UTF_8), format)
    }

    // Verifies the CSV header row matches the TourbookEntryVerbose keys.
    @Test
    fun export_writesHeaderMatchingTourbookEntryVerboseKeys() {
        assertEquals(TourbookEntryVerbose.keys(), exportAndParse().headerNames)
    }

    // Verifies the CSV export contains exactly one record per ascend in the database.
    @Test
    fun export_writesOneRecordPerAscend() {
        assertEquals(_db.getAscends().size, exportAndParse().records.size)
    }

    // Verifies the CSV export contains exactly the records TourbookEntryVerbose produces
    // for every fixture ascend, compared as multisets so neither record order nor field
    // uniqueness (e.g. dates) is assumed.
    @Test
    fun export_allAscends_matchTourbookEntryVerboseValues() {
        val parser = exportAndParse()
        val actual = parser.records.map { record -> parser.headerNames.associateWith { record.get(it) } }

        val partnerNames = _db.getPartnerNameMap()
        val expected = _db.getAscendsVerbose()
            .map { TourbookEntryVerbose.fromVerbose(it, partnerNames).asMap() }

        assertEquals(expected.groupingBy { it }.eachCount(), actual.groupingBy { it }.eachCount())
    }

    // Verifies notes containing commas, double quotes and a newline survive the CSV
    // export: CSVPrinter quotes and escapes the field, and parsing reads the
    // original value back unchanged (the all-ascends test above covers this
    // implicitly; this test pins it explicitly).
    @Test
    fun export_notesWithSpecialCharacters_roundTripsThroughCsv() {
        val record = exportAndParse().records.first { it.get("routeFirstName") == "Route5First" }

        assertEquals(ASCEND_SPECIAL_CHARS.notes, record.get("notes"))
        assertEquals("Partner2", record.get("partners"))
    }
}

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TourbookExporterFactoryTests {

    private lateinit var _db: DatabaseWrapper
    private lateinit var _factory: TourbookExporterFactory

    @BeforeAll
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        _db = DatabaseWrapper(context)
        _factory = TourbookExporterFactory(_db, context.contentResolver)
    }

    @AfterAll
    fun teardown() {
        TourbookExportTestFixture.cleanDb(_db)
    }

    // Verifies the factory maps eJSON to a plain JsonExporter. The exact-class
    // comparison is deliberate: an "is JsonExporter" check would also match the
    // JsonVerboseExporter subclass.
    @Test
    fun create_json_returnsPlainJsonExporter() {
        assertEquals(JsonExporter::class, _factory.create(TourbookExportFormat.eJSON)::class)
    }

    // Verifies the factory maps eJSONVERBOSE to a JsonVerboseExporter.
    @Test
    fun create_jsonVerbose_returnsJsonVerboseExporter() {
        assertEquals(JsonVerboseExporter::class, _factory.create(TourbookExportFormat.eJSONVERBOSE)::class)
    }

    // Verifies the factory maps eCSV to a CsvExporter.
    @Test
    fun create_csv_returnsCsvExporter() {
        assertEquals(CsvExporter::class, _factory.create(TourbookExportFormat.eCSV)::class)
    }
}
