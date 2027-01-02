package app.aaru.rules

import app.aaru.api.generated.models.SocialUser
import java.util.Locale

private val spaces = Regex("\\s+")

/** How a list names somebody: "Ana · @ana", or "@ana" while they have no name. */
public val SocialUser.label: String
    get() = displayName?.trim()?.ifEmpty { null }?.let { "$it · @$handle" } ?: "@$handle"

/** One or two letters that stand for somebody without a photo: of their first two names, or of their handle. */
public val SocialUser.monogram: String
    get() {
        val names = displayName.orEmpty().trim().split(spaces).filter { it.isNotEmpty() }
        val letters = names.take(2).joinToString("") { it.firstLetter }.ifEmpty { handle.firstLetter }
        return letters.ifEmpty { "?" }.uppercase(Locale.ROOT)
    }

/** Whole, also where one letter takes two chars. */
private val String.firstLetter: String
    get() = if (isEmpty()) "" else String(Character.toChars(codePointAt(0)))
