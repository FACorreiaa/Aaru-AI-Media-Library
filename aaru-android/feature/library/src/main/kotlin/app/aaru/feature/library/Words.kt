package app.aaru.feature.library

import androidx.annotation.StringRes
import app.aaru.rules.NowGroup

@get:StringRes
internal val NowGroup.label: Int
    get() = when (this) {
        NowGroup.Watching -> R.string.now_watching
        NowGroup.Reading -> R.string.now_reading
        NowGroup.Listening -> R.string.now_listening
    }
