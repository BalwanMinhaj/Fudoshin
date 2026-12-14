package com.fudoshin.app.domain.usage

/** One app moving to or from the foreground, as Android's usage events report it. */
data class ForegroundEvent(
    val packageName: String,
    val timeMs: Long,
    val resumed: Boolean,
)

object ForegroundTime {

    /**
     * Foreground time per app between [fromMs] and [toMs], from events in time order.
     *
     * - An app already open at [fromMs] (its first event is a pause) counts from [fromMs].
     * - An app still open at [toMs] counts until [toMs].
     * - Moving between screens of one app (pause then resume) isn't counted twice.
     */
    fun fromEvents(events: List<ForegroundEvent>, fromMs: Long, toMs: Long): Map<String, Long> {
        if (toMs <= fromMs) return emptyMap()
        val totals = HashMap<String, Long>()
        val openSince = HashMap<String, Long>()
        val seen = HashSet<String>()

        fun add(pkg: String, start: Long, end: Long) {
            val from = start.coerceAtLeast(fromMs)
            val to = end.coerceAtMost(toMs)
            if (to > from) totals[pkg] = (totals[pkg] ?: 0L) + (to - from)
        }

        for (event in events) {
            if (event.timeMs > toMs) break
            val pkg = event.packageName
            if (event.resumed) {
                if (pkg !in openSince) openSince[pkg] = event.timeMs
            } else {
                val start = openSince.remove(pkg) ?: if (pkg !in seen) fromMs else null
                if (start != null) add(pkg, start, event.timeMs)
            }
            seen += pkg
        }
        for ((pkg, start) in openSince) add(pkg, start, toMs)
        return totals
    }
}
