package app.aaru.shelf

import app.aaru.data.CallResult

/** The question about AI sharing while it is up: a yes on its way, or why it was not saved. */
public data class SharingAsk(val answering: Boolean = false, val problem: CallResult.Failure? = null)
