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

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

class TourbookExportFormatTests {

    // Verifies every format maps its id back to itself.
    @ParameterizedTest
    @EnumSource(TourbookExportFormat::class)
    fun fromId_roundTripsEveryFormat(format: TourbookExportFormat) {
        assertEquals(format, TourbookExportFormat.fromId(format.id))
    }

    // Verifies unknown ids yield null instead of crashing or matching a format.
    @Test
    fun fromId_unknownId_returnsNull() {
        assertNull(TourbookExportFormat.fromId(-1))
        assertNull(TourbookExportFormat.fromId(Int.MAX_VALUE))
    }

    // Verifies the ids are unique, so fromId is unambiguous.
    @Test
    fun ids_areUnique() {
        val formats = TourbookExportFormat.entries.toTypedArray()
        assertEquals(formats.size, formats.map { it.id }.toSet().size)
    }

    // Verifies the file extensions: plain and verbose JSON share "json", CSV uses "csv".
    @Test
    fun extension_matchesFormat() {
        assertEquals("json", TourbookExportFormat.eJSON.extension)
        assertEquals("json", TourbookExportFormat.eJSONVERBOSE.extension)
        assertEquals("csv", TourbookExportFormat.eCSV.extension)
    }

    // Verifies the MIME types. These exist because android.webkit.MimeTypeMap cannot
    // determine the file extension from "application/json" on API 26/27 (see the
    // comment in TourbookExportFormat), so the values are pinned here explicitly.
    @Test
    fun mimeType_matchesFormat() {
        assertEquals("application/json", TourbookExportFormat.eJSON.mimeType)
        assertEquals("application/json", TourbookExportFormat.eJSONVERBOSE.mimeType)
        assertEquals("text/comma-separated-values", TourbookExportFormat.eCSV.mimeType)
    }
}
