package app.aaru.api

import app.aaru.api.generated.models.ChatSource
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** The page to open, or null for anything but a web page, which is never linked (iOS: `ChatSource.link`). */
public val ChatSource.link: HttpUrl? get() = url.toHttpUrlOrNull()

/** The site the page is on, without a leading www. */
public val ChatSource.site: String get() = link?.host.orEmpty().removePrefix("www.")
