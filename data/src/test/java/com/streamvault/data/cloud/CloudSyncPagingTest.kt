package com.streamvault.data.cloud

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test

class CloudSyncPagingTest {
    /** A fake server: items with these updatedAt times, returned oldest first after the cursor. */
    private fun server(times: List<Long>): suspend (Long, Int) -> List<Long> = { cursor, size ->
        times.filter { it > cursor }.sorted().take(size)
    }

    @Test
    fun `reads past the first page so newer progress is not left behind`() = runTest {
        val times = (1L..1_250L).toList()
        val result = pullPagesSince(0L, 500, 20, { it }, server(times))
        assertThat(result.toSet()).containsExactlyElementsIn(times)
        assertThat(result.max()).isEqualTo(1_250L)
    }

    @Test
    fun `one short page is read once`() = runTest {
        var calls = 0
        val result = pullPagesSince(0L, 500, 20, { it: Long -> it }) { cursor, size ->
            calls++
            server(listOf(5L, 9L))(cursor, size)
        }
        assertThat(result).containsExactly(5L, 9L)
        assertThat(calls).isEqualTo(1)
    }

    @Test
    fun `items saved in the same millisecond across a page edge are not skipped`() = runTest {
        val times = List(3) { 100L } + List(3) { 200L }
        val result = pullPagesSince(0L, 4, 20, { it }, server(times))
        assertThat(result.count { it == 200L }).isAtLeast(3)
    }

    @Test
    fun `stops at the page limit`() = runTest {
        var calls = 0
        pullPagesSince(0L, 2, 3, { it: Long -> it }) { cursor, size ->
            calls++
            server((1L..100L).toList())(cursor, size)
        }
        assertThat(calls).isEqualTo(3)
    }
}
