package app.obsilearn.data

import android.content.Context
import app.obsi.core.data.HighlightReviews
import app.obsi.core.data.ReviewDue
import app.obsi.core.data.ReviewSource

/** A highlight Review can show, with the lesson it came from. */
typealias DueItem = ReviewDue<SavedVideo>

/** The shared review schedule, with this app's lessons to pick highlights from. The rules are in obsi-core. */
class Reviews(context: Context) : HighlightReviews<SavedVideo>(context, ReviewSource({ it.highlights }, { it.addedAt }))
