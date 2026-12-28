package com.the1ux.wallzy.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

@Serializable
data class Wallpaper(
    val id: String,
    val name: String,
    val category: String,
    val tags: List<String> = emptyList(),
    val isPro: Boolean = false,
    /** Clock height that shows this picture's depth best. */
    val clockY: Float = 0.26f,
    /** The clock style this picture is first shown with. */
    val clockStyle: String = ClockSpec.DEFAULT_STYLE,
) {
    val clock: ClockSpec get() = ClockSpec(styleId = clockStyle, centerY = clockY, width = CLOCK_WIDTH)

    private companion object {
        const val CLOCK_WIDTH = 0.88f
    }
}

/** The ways to buy Pro. The ids must match the products created in Play Console. */
enum class ProPlan(val productId: String, val basePlanId: String?) {
    YEARLY("wallzy_pro", "yearly"),
    MONTHLY("wallzy_pro", "monthly"),
    LIFETIME("wallzy_pro_lifetime", null),
    ;

    val isSubscription: Boolean get() = basePlanId != null
}

sealed interface CatalogState {
    data object Loading : CatalogState

    data class Ready(val wallpapers: List<Wallpaper>) : CatalogState

    data object Failed : CatalogState
}

/** Where wallpapers come from. Built-in artwork for now; Firestore takes its place later. */
interface WallpaperCatalog {
    val state: Flow<CatalogState>

    suspend fun refresh()
}

fun List<Wallpaper>.byCategory(): Map<String, List<Wallpaper>> = groupBy { it.category }

/** Every word must match the start of a word in the name, category or tags. */
fun List<Wallpaper>.search(query: String): List<Wallpaper> {
    val words = query.lowercase().split(' ', ',').filter { it.isNotBlank() }
    if (words.isEmpty()) return emptyList()
    return filter { wallpaper ->
        val terms = (wallpaper.name.split(' ') + wallpaper.category + wallpaper.tags).map { it.lowercase() }
        words.all { word -> terms.any { it.startsWith(word) } }
    }
}
