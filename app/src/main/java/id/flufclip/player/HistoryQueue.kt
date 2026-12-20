package id.flufclip.player

internal enum class QueueLoopMode { OFF, ALL, ONE }

/** Keep the currently playing item in the list even when playback began outside a playlist. */
internal fun <T> enqueueHistoryVideo(
    currentKey: String,
    queue: List<T>,
    current: T,
    candidate: T,
    playNext: Boolean,
    key: (T) -> String,
): List<T> {
    val originalIndex = queue.indexOfFirst { key(it) == currentKey }
    val base = if (originalIndex < 0) listOf(current) else queue
    val candidateKey = key(candidate)
    if (candidateKey == currentKey) return base
    val withoutCandidate = base.filterNot { key(it) == candidateKey }
    val index = withoutCandidate.indexOfFirst { key(it) == currentKey }
    return withoutCandidate.toMutableList().apply { add(if (playNext) index + 1 else size, candidate) }
}

internal fun <T> removeFromQueue(queue: List<T>, removeIndex: Int): List<T> {
    if (removeIndex !in queue.indices) return queue
    return queue.toMutableList().apply { removeAt(removeIndex) }
}

internal fun <T> moveQueueItem(queue: List<T>, fromIndex: Int, toIndex: Int): List<T> {
    if (fromIndex !in queue.indices || toIndex !in queue.indices || fromIndex == toIndex) return queue
    return queue.toMutableList().apply {
        val item = removeAt(fromIndex)
        add(toIndex, item)
    }
}

internal fun <T> shuffleQueue(
    queue: List<T>,
    currentKey: String?,
    key: (T) -> String,
    random: java.util.Random = java.util.Random(),
): List<T> {
    if (queue.size <= 1) return queue
    val currentIndex = currentKey?.let { ck -> queue.indexOfFirst { key(it) == ck } } ?: -1
    if (currentIndex >= 0) {
        val current = queue[currentIndex]
        val rest = queue.toMutableList().apply { removeAt(currentIndex) }
        java.util.Collections.shuffle(rest, random)
        return buildList(queue.size) {
            add(current)
            addAll(rest)
        }
    }
    return queue.toMutableList().apply { java.util.Collections.shuffle(this, random) }
}

internal fun <T> nextQueueItemForAdvance(
    queue: List<T>,
    currentKey: String,
    loopMode: QueueLoopMode,
    key: (T) -> String,
): T? {
    val index = queue.indexOfFirst { key(it) == currentKey }
    if (index < 0) return null
    if (index + 1 < queue.size) return queue[index + 1]
    if (loopMode == QueueLoopMode.ALL && queue.isNotEmpty()) return queue[0]
    return null
}

internal fun <T> previousQueueItem(
    queue: List<T>,
    currentKey: String,
    loopMode: QueueLoopMode,
    key: (T) -> String,
): T? {
    val index = queue.indexOfFirst { key(it) == currentKey }
    if (index > 0) return queue[index - 1]
    if (index == 0 && loopMode == QueueLoopMode.ALL && queue.size > 1) return queue.last()
    return null
}
