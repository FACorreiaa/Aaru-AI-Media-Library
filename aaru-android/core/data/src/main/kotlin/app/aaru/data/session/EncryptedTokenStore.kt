package app.aaru.data.session

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.byteArrayPreferencesKey
import androidx.datastore.preferences.core.edit
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** The token in DataStore, sealed with a key that never leaves the device's Keystore. */
internal class EncryptedTokenStore(
    private val store: DataStore<Preferences>,
    private val cipher: TokenCipher,
    private val io: CoroutineDispatcher
) : TokenStore {
    override suspend fun read(): String? = withContext(io) {
        val sealed =
            try {
                store.data.first()[token]
            } catch (_: IOException) {
                null
            }
        sealed?.let(cipher::open)?.decodeToString()
    }

    override suspend fun save(token: String) {
        withContext(io) {
            val sealed = cipher.seal(token.encodeToByteArray())
            store.edit { it[Companion.token] = sealed }
        }
    }

    override suspend fun clear() {
        withContext(io) { store.edit { it.remove(token) } }
    }

    private companion object {
        val token = byteArrayPreferencesKey("session")
    }
}
