package app.brumi.screenshots

import androidx.core.graphics.TypefaceCompat

/**
 * Empties the font caches between screenshot tests.
 *
 * Compose keeps loaded typefaces in process-wide caches, but Robolectric renews its font table for every test:
 * a typeface cached in an earlier test can then point at another font, and a screen came out in a random theme's
 * font (for example Luckiest Guy on the report sheet of Art nouveau, Bouwsteentjes or Stoepkrijt). Loading the
 * fonts again for each test keeps the screenshots stable.
 */
object FontCaches {
    fun clear() {
        TypefaceCompat.clearCache()
        // The platform's cache of fonts loaded from resources (hidden API; absent on some versions).
        runCatching {
            (field(null, "sDynamicTypefaceCache", android.graphics.Typeface::class.java) as android.util.LruCache<*, *>)
                .evictAll()
        }
        // Internal to Compose, so through reflection; a Compose update that renames them fails this loudly.
        val globals = Class.forName("androidx.compose.ui.text.font.FontFamilyResolverKt")
        val request = globals.getMethod("getGlobalTypefaceRequestCache").invoke(null)!!
        evictAll(request, "resultCache")
        val async = globals.getMethod("getGlobalAsyncTypefaceCache").invoke(null)!!
        evictAll(async, "resultCache")
        (field(async, "permanentCache") as androidx.collection.MutableScatterMap<*, *>).clear()
    }

    private fun evictAll(
        owner: Any,
        name: String,
    ) {
        (field(owner, name) as androidx.collection.LruCache<*, *>).evictAll()
    }

    private fun field(
        owner: Any?,
        name: String,
        type: Class<*> = owner!!.javaClass,
    ): Any? =
        type
            .getDeclaredField(name)
            .apply { isAccessible = true }
            .get(owner)
}
