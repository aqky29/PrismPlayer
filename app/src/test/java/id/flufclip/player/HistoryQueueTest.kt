package id.flufclip.player

import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryQueueTest {
    @Test fun playNextInsertsAfterCurrentAndKeepsTheRest() {
        val result = enqueueHistoryVideo("b", listOf("a", "b", "c"), "b", "new", true) { it }
        assertEquals(listOf("a", "b", "new", "c"), result)
    }

    @Test fun playLastAppendsWithoutChangingCurrentPosition() {
        val result = enqueueHistoryVideo("b", listOf("a", "b", "c"), "b", "new", false) { it }
        assertEquals(listOf("a", "b", "c", "new"), result)
    }

    @Test fun playerOutsideQueueStartsAQueueWithTheCurrentItem() {
        val result = enqueueHistoryVideo("playing", listOf("old"), "playing", "new", true) { it }
        assertEquals(listOf("playing", "new"), result)
    }

    @Test fun anExistingQueuedVideoMovesInsteadOfCreatingAnAmbiguousDuplicate() {
        val result = enqueueHistoryVideo("a", listOf("a", "b", "c"), "a", "c", true) { it }
        assertEquals(listOf("a", "c", "b"), result)
    }

    @Test fun currentlyPlayingVideoIsNotQueuedAgain() {
        val result = enqueueHistoryVideo("a", listOf("a", "b"), "a", "a", true) { it }
        assertEquals(listOf("a", "b"), result)
    }

    @Test fun removeFromQueueRemovesTargetAndIgnoresOutOfBounds() {
        assertEquals(listOf("a", "c"), removeFromQueue(listOf("a", "b", "c"), 1))
        assertEquals(listOf("a", "b"), removeFromQueue(listOf("a", "b"), -1))
        assertEquals(listOf("a", "b"), removeFromQueue(listOf("a", "b"), 2))
    }

    @Test fun moveQueueItemReordersItemsAndHandlesInvalidIndices() {
        assertEquals(listOf("b", "c", "a"), moveQueueItem(listOf("a", "b", "c"), 0, 2))
        assertEquals(listOf("c", "a", "b"), moveQueueItem(listOf("a", "b", "c"), 2, 0))
        assertEquals(listOf("a", "b"), moveQueueItem(listOf("a", "b"), 1, 1))
        assertEquals(listOf("a", "b"), moveQueueItem(listOf("a", "b"), 0, 5))
    }

    @Test fun shuffleQueuePinsCurrentItemAtIndexZeroAndPreservesAllItems() {
        val input = listOf("a", "b", "c", "d", "e")
        val result = shuffleQueue(input, "c", { it }, java.util.Random(42L))
        assertEquals("c", result.first())
        assertEquals(input.toSet(), result.toSet())
        assertEquals(input.size, result.size)
    }

    @Test fun nextQueueItemForAdvanceRespectsLoopModes() {
        val list = listOf("a", "b", "c")
        assertEquals("b", nextQueueItemForAdvance(list, "a", QueueLoopMode.OFF) { it })
        assertEquals(null, nextQueueItemForAdvance(list, "c", QueueLoopMode.OFF) { it })
        assertEquals("a", nextQueueItemForAdvance(list, "c", QueueLoopMode.ALL) { it })
        assertEquals(null, nextQueueItemForAdvance(list, "c", QueueLoopMode.ONE) { it })
        assertEquals(null, nextQueueItemForAdvance(list, "z", QueueLoopMode.ALL) { it })
    }

    @Test fun previousQueueItemRespectsLoopModes() {
        val list = listOf("a", "b", "c")
        assertEquals("a", previousQueueItem(list, "b", QueueLoopMode.OFF) { it })
        assertEquals(null, previousQueueItem(list, "a", QueueLoopMode.OFF) { it })
        assertEquals("c", previousQueueItem(list, "a", QueueLoopMode.ALL) { it })
        assertEquals(null, previousQueueItem(listOf("a"), "a", QueueLoopMode.ALL) { it })
    }
}
