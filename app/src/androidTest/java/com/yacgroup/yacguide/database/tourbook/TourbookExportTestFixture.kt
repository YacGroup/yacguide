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
import com.yacgroup.yacguide.database.Ascend
import com.yacgroup.yacguide.database.Country
import com.yacgroup.yacguide.database.DatabaseWrapper
import com.yacgroup.yacguide.database.Partner
import com.yacgroup.yacguide.database.Region
import com.yacgroup.yacguide.database.Rock
import com.yacgroup.yacguide.database.Route
import com.yacgroup.yacguide.database.Sector
import com.yacgroup.yacguide.utils.AscendStyle
import com.yacgroup.yacguide.utils.ParserUtils

/*********************************************************************
 * Database structure used by all tourbook export test classes:
 * - Country1:
 *      - Region1
 *          - Sector1 (two-part name)
 *              - Rock1 (two-part name)
 *                  - Route1 (two-part name)
 *                      - Ascend1 (full hierarchy, two partners, notes)
 *                      - Ascend7 (shares its route with Ascend1 and its date with
 *                        Ascend3, so matching must not rely on unique routes/dates)
 *                  - Route2 (two-part name)
 *                      - Ascend3 (one partner, no notes)
 *              - Rock2 (two-part name)
 *                  - Route3 (two-part name)
 *                      - Ascend4 (notes, no partners)
 *          - Sector2 (two-part name)
 *              - Rock3 (two-part name)
 *                  - Route4 (two-part name)
 *                      - Ascend5 (notes, null partnerIds)
 *                  - Route5 (two-part name)
 *                      - Ascend6 (notes with comma, quotes and newline)
 * - Ascend2 references a routeId with no matching route, exercising the
 *   case of a tour whose route (and therefore rock/sector/region) has
 *   since been deleted from the database.
 *
 * The routes are distributed over multiple rocks and sectors so that each
 * ascend resolves its own hierarchy; with a single rock/sector a wrong
 * parent traversal would go unnoticed (also aided by the previously
 * colliding ids across levels).
 ********************************************************************/
class TourbookExportTestFixture {

    companion object {
        val REGION = Region(1, "Region1", "Country1")
        val SECTOR = Sector(1, 1f, ParserUtils.encodeObjectNames("Sector1First", "Sector1Second"), REGION.id)
        val SECTOR_2 = Sector(2, 2f, ParserUtils.encodeObjectNames("Sector2First", "Sector2Second"), REGION.id)
        val ROCK = Rock(1, 1f, 'G', ' ', ParserUtils.encodeObjectNames("Rock1First", "Rock1Second"), 0f, 0f, 0, SECTOR.id)
        val ROCK_2 = Rock(2, 2f, 'G', ' ', ParserUtils.encodeObjectNames("Rock2First", "Rock2Second"), 0f, 0f, 0, SECTOR.id)
        val ROCK_3 = Rock(3, 3f, 'G', ' ', ParserUtils.encodeObjectNames("Rock3First", "Rock3Second"), 0f, 0f, 0, SECTOR_2.id)
        val ROUTE = Route(
            1, 1f, 0,
            ParserUtils.encodeObjectNames("Route1First", "Route1Second"),
            "7a", "Leader1", "Follower1", "1990", "free", "desc", 0, ROCK.id
        )
        val ROUTE_2 = Route(
            2, 2f, 0,
            ParserUtils.encodeObjectNames("Route2First", "Route2Second"),
            "6c", "Leader2", "Follower2", "1991", "free", "desc", 0, ROCK.id
        )
        val ROUTE_3 = Route(
            3, 3f, 0,
            ParserUtils.encodeObjectNames("Route3First", "Route3Second"),
            "8a", "Leader3", "Follower3", "1992", "free", "desc", 0, ROCK_2.id
        )
        val ROUTE_4 = Route(
            4, 4f, 0,
            ParserUtils.encodeObjectNames("Route4First", "Route4Second"),
            "7b", "Leader4", "Follower4", "1993", "free", "desc", 0, ROCK_3.id
        )
        val ROUTE_5 = Route(
            5, 5f, 0,
            ParserUtils.encodeObjectNames("Route5First", "Route5Second"),
            "6a", "Leader5", "Follower5", "1994", "free", "desc", 0, ROCK_3.id
        )
        val PARTNER_1 = Partner(1, "Partner1")
        val PARTNER_2 = Partner(2, "Partner2")

        val ASCEND = Ascend(
            1, ROUTE.id, AscendStyle.eONSIGHT.id, 2020, 6, 15,
            arrayListOf(PARTNER_1.id, PARTNER_2.id), "Great day"
        )
        val ORPHAN_ASCEND = Ascend(
            2, DatabaseWrapper.INVALID_ID, AscendStyle.eFOLLOWED.id, 2021, 1, 2, arrayListOf(), null
        )
        val ASCEND_NO_NOTES = Ascend(
            3, ROUTE_2.id, AscendStyle.eREDPOINT.id, 2022, 3, 5,
            arrayListOf(PARTNER_1.id), null
        )
        val ASCEND_NO_PARTNERS = Ascend(
            4, ROUTE_3.id, AscendStyle.eSOLO.id, 2023, 7, 20,
            arrayListOf(), "Solo session"
        )
        val ASCEND_NULL_PARTNER_IDS = Ascend(
            5, ROUTE_4.id, AscendStyle.eALLFREE.id, 2024, 9, 10,
            null, "No partner list"
        )
        val ASCEND_SPECIAL_CHARS = Ascend(
            6, ROUTE_5.id, AscendStyle.eALTERNATINGLEADS.id, 2025, 1, 12,
            arrayListOf(PARTNER_2.id), "He said \"yes\", then\nleft"
        )
        val ASCEND_SHARED_ROUTE_AND_DATE = Ascend(
            7, ROUTE.id, AscendStyle.eREDPOINT.id, 2022, 3, 5,
            arrayListOf(PARTNER_2.id), "Repeat ascent"
        )

        fun setUpDb(context: Context): DatabaseWrapper {
            val db = DatabaseWrapper(context)
            cleanDb(db)
            db.addCountries(listOf(Country("Country1")))
            db.addRegions(listOf(REGION))
            db.addSectors(listOf(SECTOR, SECTOR_2))
            db.addRocks(listOf(ROCK, ROCK_2, ROCK_3))
            db.addRoutes(listOf(ROUTE, ROUTE_2, ROUTE_3, ROUTE_4, ROUTE_5))
            db.addPartners(listOf(PARTNER_1, PARTNER_2))
            db.addAscends(listOf(ASCEND, ORPHAN_ASCEND, ASCEND_NO_NOTES, ASCEND_NO_PARTNERS, ASCEND_NULL_PARTNER_IDS, ASCEND_SPECIAL_CHARS, ASCEND_SHARED_ROUTE_AND_DATE))
            return db
        }

        fun cleanDb(db: DatabaseWrapper) {
            db.deleteAscends()
            db.deletePartners()
            db.deleteCountriesRecursively()
        }
    }
}
