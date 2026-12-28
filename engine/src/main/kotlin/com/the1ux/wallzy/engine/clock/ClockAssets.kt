package com.the1ux.wallzy.engine.clock

import android.content.Context
import android.graphics.Typeface
import android.util.LruCache
import com.the1ux.wallzy.domain.ClockSpec
import kotlinx.serialization.json.Json

/** Clock styles, layouts and fonts bundled as data. Shared by the app and the wallpaper service. */
class ClockAssets private constructor(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }

    val fonts: List<ClockFont> by lazy {
        listOf(INTER) + json.decodeFromString<List<ClockFont>>(read("fonts/clock_fonts.json"))
    }
    val layouts: Map<String, ClockLayout> by lazy { json.decodeFromString(read("clock/layouts.json")) }
    val styles: List<ClockStyle> by lazy { json.decodeFromString(read("clock/styles.json")) }

    private val fontsById by lazy { fonts.associateBy { it.id } }
    private val stylesById by lazy { styles.associateBy { it.id } }
    private val typefaces = LruCache<String, Typeface>(24)

    /** An id saved by another version of the app may no longer exist, so both fall back. */
    fun style(id: String): ClockStyle = stylesById[id] ?: stylesById.getValue(ClockSpec.DEFAULT_STYLE)

    fun font(id: String): ClockFont = fontsById[id] ?: INTER

    fun typeface(id: String, weight: Int): Typeface {
        val font = font(id)
        val wght = weight.coerceIn(font.minWeight, font.maxWeight)
        val key = "${font.id}:$wght"
        typefaces.get(key)?.let { return it }
        val path = if (font === INTER) INTER_PATH else "fonts/clock/${font.id}.ttf"
        val builder = Typeface.Builder(context.assets, path)
        if (font.hasWeights) builder.setFontVariationSettings("'wght' $wght")
        return (builder.build() ?: Typeface.DEFAULT).also { typefaces.put(key, it) }
    }

    private fun read(path: String) = context.assets.open(path).bufferedReader().use { it.readText() }

    companion object {
        const val INTER_PATH = "fonts/Inter.ttf"
        val INTER = ClockFont("inter", "Inter", "Sans", 100, 900)

        @Volatile private var instance: ClockAssets? = null

        fun get(context: Context): ClockAssets = instance ?: synchronized(this) {
            instance ?: ClockAssets(context.applicationContext).also { instance = it }
        }
    }
}
