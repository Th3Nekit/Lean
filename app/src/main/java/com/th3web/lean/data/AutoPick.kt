package com.th3web.lean.data

import com.th3web.lean.data.model.Profile

object AutoPick {
    val fastestFirst: Comparator<Profile> = compareBy(
        { (it.latencyMs ?: -1) < 0 },
        { it.latencyMs ?: Int.MAX_VALUE },
    )

    fun candidates(profiles: List<Profile>): List<Profile> {
        val eligible = profiles.filterNot { it.excludedFromTest }
        return (if (eligible.isEmpty()) profiles else eligible).sortedWith(fastestFirst)
    }

    fun predicted(profiles: List<Profile>): Profile? = candidates(profiles).firstOrNull()
}
