package app.aaru.feature.settings

import app.aaru.rules.MediaKind

/** A page that More leads to by name. [Sports] is offered where the server has it. */
public enum class MorePage { Sports, Worlds, Import, History, Data, Account }

/** Where More leads. [onKind]: the page of books, manga or music. The empty defaults are for previews and pictures. */
public class MorePlaces(public val onKind: (MediaKind) -> Unit = {}, public val onPage: (MorePage) -> Unit = {})
