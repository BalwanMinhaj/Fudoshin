package com.fudoshin.app.domain.shorts

/**
 * "YouTube Shorts" as an item in rules and cold turkeys, next to the apps (docs/DECISIONS.md).
 * Rules, cold turkeys, usage and the block screen use [ID] like a package name. It can't clash
 * with a real app: package names never contain ':'.
 */
object ShortsTarget {
    const val ID = "${ShortsDetector.YOUTUBE}:shorts"

    /** The app Shorts play in. */
    const val APP = ShortsDetector.YOUTUBE

    /** The real app behind [packageName]: YouTube for Shorts, else the package itself. */
    fun appOf(packageName: String): String = if (packageName == ID) APP else packageName
}
