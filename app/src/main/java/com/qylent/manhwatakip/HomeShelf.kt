package com.qylent.manhwatakip

/** What the start screen offers first: the last read series, then what comes next. */
data class HomeShelf(val current: Series?, val next: List<Series>) {
    companion object {
        fun from(entries: List<Series>, lastRead: Map<String, Long>, order: List<String>, fresh: Set<String> = emptySet()): HomeShelf {
            val ranked = order.withIndex().associate { it.value to it.index }
            // A series that waits for its next chapter has nothing to read until one arrives.
            val open = entries.filter { it.status != ReadingStatus.COMPLETED && it.status != ReadingStatus.DROPPED &&
                (it.status != ReadingStatus.ONGOING || it.id in fresh || it.id in ranked) }
            // The user's own reading order wins, then what is being read, then what is planned.
            val queue = open.filter { it.status != ReadingStatus.PAUSED || it.id in ranked }.sortedWith(
                compareBy<Series> { ranked[it.id] ?: Int.MAX_VALUE }.thenBy { it.status != ReadingStatus.READING }
                    .thenByDescending { lastRead[it.id] ?: 0L }.thenByDescending { it.updatedAt })
            val current = open.filter { it.id in lastRead }.maxByOrNull { lastRead.getValue(it.id) }
                ?: open.filter { it.status == ReadingStatus.READING }.maxByOrNull { it.updatedAt } ?: queue.firstOrNull()
            return HomeShelf(current, queue.filter { it.id != current?.id }.take(10))
        }
    }
}
