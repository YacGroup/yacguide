/*
 * Copyright (C) 2023, 2026 Christian Sommer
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

import android.content.ContentResolver
import android.net.Uri
import com.yacgroup.yacguide.database.Ascend
import com.yacgroup.yacguide.database.DatabaseWrapper
import com.yacgroup.yacguide.database.Partner
import com.yacgroup.yacguide.utils.ParserUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.BufferedReader
import java.io.InputStreamReader

class JsonImporter(
    private val _db: DatabaseWrapper,
    private val _contentResolver: ContentResolver) {

    suspend fun import(uri: Uri) {
        withContext(Dispatchers.IO) {
            _writeJsonStringToDatabase(_readTextFromUri(uri))
        }
    }

    private fun _writeJsonStringToDatabase(jsonString: String) {
        val jsonAscends = JSONArray(jsonString)
        val ascents = mutableListOf<Ascend>()
        val partners = mutableListOf<Partner>()
        var ascentId = 1
        var partnerId = 1
        for (i in 0 until jsonAscends.length()) {
            val jsonAscend = jsonAscends.getJSONObject(i)
            val partnerNames = jsonAscend.getJSONArray(TourbookExchangeKeys.ePARTNERS.key)
            val partnerIds = ArrayList<Int>()
            for (j in 0 until partnerNames.length()) {
                val name = partnerNames.getString(j).trim { it <= ' ' }
                var partner = partners.find { name == it.name }
                if (partner == null) {
                    partner = Partner(
                        id = partnerId++,
                        name = name
                    )
                    partners.add(partner)
                }
                partnerIds.add(partner.id)
            }
            val ascent = Ascend(
                id = ascentId++,
                routeId = ParserUtils.jsonField2IntStrict(jsonAscend, TourbookExchangeKeys.eROUTE.key),
                styleId = ParserUtils.jsonField2IntStrict(jsonAscend, TourbookExchangeKeys.eSTYLE.key),
                year = ParserUtils.jsonField2IntStrict(jsonAscend, TourbookExchangeKeys.eYEAR.key),
                month = ParserUtils.jsonField2IntStrict(jsonAscend, TourbookExchangeKeys.eMONTH.key),
                day = ParserUtils.jsonField2IntStrict(jsonAscend, TourbookExchangeKeys.eDAY.key),
                partnerIds = partnerIds,
                // Notes are optional: the exporter omits the key for ascends without
                // notes, so a missing key must import as null for the round trip to work.
                notes = jsonAscend.optString(TourbookExchangeKeys.eNOTES.key, null)
            )
            ascents.add(ascent)
        }
        _db.deleteAscends()
        _db.deletePartners()
        _db.addPartners(partners)
        _db.addAscends(ascents)
    }

    private fun _readTextFromUri(uri: Uri): String {
        val stringBuilder = StringBuilder()
        _contentResolver.openInputStream(uri)?.use { inputStream ->
            BufferedReader(InputStreamReader(inputStream)).use { reader ->
                var line: String? = reader.readLine()
                while (line != null) {
                    stringBuilder.append(line)
                    line = reader.readLine()
                }
            }
        }
        return stringBuilder.toString()
    }
}
