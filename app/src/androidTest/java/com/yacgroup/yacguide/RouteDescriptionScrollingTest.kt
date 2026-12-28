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

package com.yacgroup.yacguide

import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/*
 * Verifies the scrolling concept of the route description activity: description and ascends
 * scroll as one page. The ascends RecyclerView must expand to its full content height (so it
 * cannot scroll on its own) and the surrounding NestedScrollView must provide the scroll range
 * for the whole content.
 *
 * The test inflates the real activity layout and drives measure/layout manually. This checks
 * the actual measure spec propagation through the layout hierarchy without needing a database
 * or a launched activity. All view work happens on the main thread, the assertions run on the
 * instrumentation thread.
 */
class RouteDescriptionScrollingTest {

    companion object {
        private const val SCREEN_WIDTH_PX = 1080
        private const val SCREEN_HEIGHT_PX = 1920
        private const val ITEM_HEIGHT_PX = 200
    }

    private class FixedHeightAdapter(private val _itemCount: Int) :
        RecyclerView.Adapter<FixedHeightAdapter.ItemHolder>() {

        class ItemHolder(view: View) : RecyclerView.ViewHolder(view)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ItemHolder {
            val view = View(parent.context)
            view.layoutParams = ViewGroup.MarginLayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ITEM_HEIGHT_PX
            )
            return ItemHolder(view)
        }

        override fun onBindViewHolder(holder: ItemHolder, position: Int) {}

        override fun getItemCount() = _itemCount
    }

    private data class ScrollState(
        val scrollViewHeight: Int,
        val contentHeight: Int,
        val appBarHeight: Int,
        val infoHeight: Int,
        val recyclerHeight: Int,
        val recyclerChildCount: Int,
        val scrollViewCanScrollDown: Boolean,
        val scrollViewRange: Int,
        val scrollViewExtent: Int,
        val scrollYAfterScrollToBottom: Int,
        val lastItemTopInContent: Int,
        val lastItemBottomInContent: Int,
    )

    private fun _contentOffsetTop(view: View, ancestor: View): Int {
        var offset = 0
        var current: View? = view
        while (current != null && current != ancestor) {
            offset += current.top
            current = current.parent as? View
        }
        return offset
    }

    private fun _measureAndLayout(itemCount: Int, description: String): ScrollState {
        val context = ContextThemeWrapper(
            ApplicationProvider.getApplicationContext(), R.style.AppTheme
        )
        lateinit var state: ScrollState
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val root = LayoutInflater.from(context)
                .inflate(R.layout.activity_route_description, null, false)
            val scrollView = root.findViewById<NestedScrollView>(R.id.routeDescriptionScrollView)
            val recyclerView = root.findViewById<RecyclerView>(R.id.tableRecyclerView)
            root.findViewById<TextView>(R.id.routeDescriptionTextView).text = description
            recyclerView.adapter = FixedHeightAdapter(itemCount)

            root.measure(
                View.MeasureSpec.makeMeasureSpec(SCREEN_WIDTH_PX, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(SCREEN_HEIGHT_PX, View.MeasureSpec.EXACTLY)
            )
            root.layout(0, 0, SCREEN_WIDTH_PX, SCREEN_HEIGHT_PX)

            val content = scrollView.getChildAt(0)
            val recyclerChildCount = recyclerView.childCount
            val lastItem = if (recyclerChildCount > 0)
                recyclerView.getChildAt(recyclerChildCount - 1) else null

            // Capture the scroll ability before scrolling: at the bottom it would read false.
            val canScrollDown = scrollView.canScrollVertically(1)
            val range = scrollView.computeVerticalScrollRange()
            val extent = scrollView.computeVerticalScrollExtent()

            // NestedScrollView clamps the scroll position to the maximum scroll range.
            // (Int.MAX_VALUE would overflow the clamping addition, so use the content height.)
            scrollView.scrollTo(0, content.height)

            state = ScrollState(
                scrollViewHeight = scrollView.height,
                contentHeight = content.height,
                appBarHeight = root.findViewById<View>(R.id.appbar).height,
                infoHeight = root.findViewById<View>(R.id.layout_text_view_info).height,
                recyclerHeight = recyclerView.height,
                recyclerChildCount = recyclerChildCount,
                scrollViewCanScrollDown = canScrollDown,
                scrollViewRange = range,
                scrollViewExtent = extent,
                scrollYAfterScrollToBottom = scrollView.scrollY,
                lastItemTopInContent = lastItem?.let { _contentOffsetTop(it, scrollView) } ?: -1,
                lastItemBottomInContent = lastItem?.let {
                    _contentOffsetTop(it, scrollView) + it.height
                } ?: -1,
            )
        }
        return state
    }

    @Test
    fun longContent_wholePageScrollsAndAscendsDoNotScrollOnTheirOwn() {
        val itemCount = 20
        val state = _measureAndLayout(itemCount, "Long description line. ".repeat(200))

        // The scroll view is bounded to the space below app bar and info text.
        assertEquals(
            SCREEN_HEIGHT_PX - state.appBarHeight - state.infoHeight,
            state.scrollViewHeight
        )
        // Precondition: the content is taller than the viewport.
        assertTrue(state.contentHeight > state.scrollViewHeight)

        // The ascends list is fully expanded: all items are laid out and the list height equals
        // its content height, so it has no scroll range of its own.
        assertEquals(itemCount, state.recyclerChildCount)
        assertEquals(itemCount * ITEM_HEIGHT_PX, state.recyclerHeight)

        // The whole page scrolls instead.
        assertTrue(state.scrollViewCanScrollDown)
        assertTrue(state.scrollViewRange > state.scrollViewExtent)

        // Scrolling the page to the bottom reveals the last ascend inside the viewport.
        assertTrue(state.scrollYAfterScrollToBottom > 0)
        assertTrue(state.lastItemTopInContent >= state.scrollYAfterScrollToBottom)
        assertTrue(
            state.lastItemBottomInContent <= state.scrollYAfterScrollToBottom + state.scrollViewHeight
        )
    }

    @Test
    fun shortContent_hasNoScrollRangeAndAscendsAreStillFullyExpanded() {
        val itemCount = 2
        val state = _measureAndLayout(itemCount, "Short description")

        assertEquals(
            SCREEN_HEIGHT_PX - state.appBarHeight - state.infoHeight,
            state.scrollViewHeight
        )
        // Precondition: everything fits onto the screen.
        assertTrue(state.contentHeight <= state.scrollViewHeight)

        assertEquals(itemCount, state.recyclerChildCount)
        assertEquals(itemCount * ITEM_HEIGHT_PX, state.recyclerHeight)
        assertFalse(state.scrollViewCanScrollDown)
        assertEquals(0, state.scrollYAfterScrollToBottom)
    }
}
