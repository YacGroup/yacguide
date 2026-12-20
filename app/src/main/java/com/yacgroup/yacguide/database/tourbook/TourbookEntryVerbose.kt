/*
 * Copyright (C) 2021, 2026 Christian Sommer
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

import com.yacgroup.yacguide.database.AscendVerbose
import com.yacgroup.yacguide.database.DatabaseWrapper
import com.yacgroup.yacguide.utils.AscendStyle
import com.yacgroup.yacguide.utils.ParserUtils

/*
 * A single row of the verbose tourbook export (CSV / verbose JSON).
 *
 * Built exclusively from AscendVerbose rows returned by AscendDao.getAscendsVerbose(),
 * which joins Ascend with Route/Rock/Sector/Region in a single query, plus a
 * pre-fetched partner id -> name map. This avoids the N+1 query pattern of
 * resolving the hierarchy per ascend.
 */
data class TourbookEntryVerbose(
    val country: String,
    val regionName: String,
    val sectorFirstName: String,
    val sectorSecondName: String,
    val rockFirstName: String,
    val rockSecondName: String,
    val routeFirstName: String,
    val routeSecondName: String,
    val routeGrade: String,
    val notes: String,
    val date: String,
    val style: String,
    val partners: String
) {
    companion object {
        /*
         * Field names to be exported, in the same order as the constructor parameters
         * and values().
         *
         * NOTE: This used to be derived via Kotlin reflection (memberProperties), but R8
         * has no idea that reflection reads these fields by name: with minification enabled
         * it strips/renames them regardless, silently turning every exported row empty.
         * Keep this list in sync with the properties below and with values() by hand instead.
         */
        fun keys(): List<String> = listOf(
            "country", "regionName", "sectorFirstName", "sectorSecondName",
            "rockFirstName", "rockSecondName", "routeFirstName", "routeSecondName",
            "routeGrade", "notes", "date", "style", "partners"
        )

        /*
         * Builds a verbose tourbook entry from a single joined query row (see
         * AscendDao.getAscendsVerbose()) and a pre-fetched partner id -> name map.
         * Exporting the whole tourbook only needs two DB queries in total:
         * getAscendsVerbose() and getPartnerNameMap().
         */
        fun fromVerbose(ascend: AscendVerbose, partnerNames: Map<Int, String>): TourbookEntryVerbose {
            val (sectorFirst, sectorSecond) = ParserUtils.decodeObjectNames(ascend.sectorName)
            val (rockFirst, rockSecond) = ParserUtils.decodeObjectNames(ascend.rockName)
            val (routeFirst, routeSecond) = ParserUtils.decodeObjectNames(ascend.routeName)

            return TourbookEntryVerbose(
                country = ascend.country.orEmpty(),
                regionName = ascend.regionName.orEmpty(),
                sectorFirstName = sectorFirst,
                sectorSecondName = sectorSecond,
                rockFirstName = rockFirst,
                rockSecondName = rockSecond,
                routeFirstName = routeFirst,
                routeSecondName = routeSecond,
                routeGrade = ascend.routeGrade.orEmpty(),
                notes = ascend.notes.orEmpty(),
                date = "%02d.%02d.%04d".format(ascend.day, ascend.month, ascend.year),
                style = AscendStyle.fromId(ascend.styleId)?.styleName.orEmpty(),
                partners = ascend.partnerIds.orEmpty().joinToString(",") {
                    partnerNames[it] ?: DatabaseWrapper.UNKNOWN_NAME
                }
            )
        }
    }

    fun asMap(): Map<String, String> = keys().zip(values()).toMap()

    fun values(): List<String> = listOf(
        country, regionName, sectorFirstName, sectorSecondName,
        rockFirstName, rockSecondName, routeFirstName, routeSecondName,
        routeGrade, notes, date, style, partners
    )
}
