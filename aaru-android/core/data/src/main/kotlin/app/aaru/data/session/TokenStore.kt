package app.aaru.data.session

/** Where the session token rests between launches. */
internal interface TokenStore {
    /** Null when there is none, or when what is stored can no longer be read. */
    suspend fun read(): String?

    suspend fun save(token: String)

    suspend fun clear()
}

/** Seals the token before it is written. Opening what was sealed elsewhere, or tampered with, is null. */
internal interface TokenCipher {
    fun seal(plain: ByteArray): ByteArray

    fun open(sealed: ByteArray): ByteArray?
}
