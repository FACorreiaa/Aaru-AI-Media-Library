package app.aaru.shelf

import app.aaru.data.CallResult

/** A list's name on its way to the server. The dialog closes once it is saved, and until then keeps what was typed. */
public data class NameSaving(val saving: Boolean = false, val problem: CallResult.Failure? = null)
