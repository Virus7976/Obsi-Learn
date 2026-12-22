package app.obsilearn

import android.widget.Toast
import app.obsi.core.link.MediaRoute
import app.obsilearn.data.Source
import app.obsilearn.data.SourceErrors
import app.obsilearn.data.SourceException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * A podcast shared or pasted into any Obsi app: its feed, or its Apple Podcasts or Overcast page. ObsiLearn
 * follows the show, the same as Podcasts › Add, and says so. A show you follow already just says so.
 */
object IncomingFeed {
    fun follow(app: ObsiLearnApp, podcast: MediaRoute.Podcast) {
        app.appScope.launch {
            val said = runCatching { followNow(app, podcast) }.getOrElse { e ->
                "Could not follow that show. " + SourceErrors.say(e)
            }
            withContext(Dispatchers.Main) { Toast.makeText(app, said, Toast.LENGTH_LONG).show() }
        }
    }

    private suspend fun followNow(app: ObsiLearnApp, podcast: MediaRoute.Podcast): String {
        val (name, feed) = when (podcast) {
            is MediaRoute.Podcast.Feed -> "" to podcast.url
            is MediaRoute.Podcast.Apple -> lookUp(app, podcast.id)
        }
        app.courses.awaitLoaded()
        val following = app.courses.state.value.sources.firstOrNull { it.kind == "feed" && it.uri.trim() == feed.trim() }
        if (following != null) return "You follow ${titleOf(app, following)} already. It is in Podcasts."
        val s = Source("feed-" + System.currentTimeMillis().toString(36), "feed", name.ifBlank { feed }, feed.trim(), addedAt = System.currentTimeMillis())
        app.courses.addSource(s)
        val r = runCatching { app.courses.scan(s.id) }
        if (r.isFailure) {
            app.courses.removeSource(s.id)
            return "Could not read that show's feed. " + SourceErrors.say(r.exceptionOrNull() ?: Exception(), s)
        }
        return "Following ${titleOf(app, s)}. It is in Podcasts."
    }

    private fun titleOf(app: ObsiLearnApp, s: Source): String =
        app.courses.courses.firstOrNull { it.sourceId == s.id }?.title?.takeIf { it.isNotBlank() } ?: s.name

    /** The show's name and feed, from its Apple Podcasts id. */
    private suspend fun lookUp(app: ObsiLearnApp, id: String): Pair<String, String> = withContext(Dispatchers.IO) {
        val url = "https://itunes.apple.com/lookup?entity=podcast&id=" + id.filter { it.isDigit() }
        val body = app.courses.http.newCall(okhttp3.Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw SourceException("Apple Podcasts did not answer.")
            r.body!!.string()
        }
        val o = Json.parseToJsonElement(body).jsonObject["results"]?.jsonArray?.firstOrNull()?.jsonObject
            ?: throw SourceException("Apple Podcasts does not know that show.")
        fun s(k: String) = o[k]?.jsonPrimitive?.contentOrNull.orEmpty()
        val feed = s("feedUrl").ifBlank { throw SourceException("That show has no public feed.") }
        s("collectionName") to feed
    }
}
