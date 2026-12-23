package app.aaru.data.session

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class EncryptedTokenStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    /** Not a cipher: enough to see that what is written is not the token. */
    private class Flip(private val key: Int) : TokenCipher {
        override fun seal(plain: ByteArray) = byteArrayOf(key.toByte()) + plain.map { (it.toInt() xor key).toByte() }

        override fun open(sealed: ByteArray): ByteArray? = sealed
            .takeIf { it.first() == key.toByte() }
            ?.drop(1)
            ?.map { (it.toInt() xor key).toByte() }
            ?.toByteArray()
    }

    private val file by lazy { File(folder.root, "session.preferences_pb") }
    private val dispatcher = UnconfinedTestDispatcher()

    private fun TestScope.data() = PreferenceDataStoreFactory.create(scope = backgroundScope) { file }

    @Test
    fun `keeps the token sealed, and forgets it`() = runTest(dispatcher) {
        val store = EncryptedTokenStore(data(), Flip(0x5A), dispatcher)
        assertNull(store.read())
        store.save("secret-token")
        assertEquals("secret-token", store.read())
        assertFalse(file.readBytes().decodeToString().contains("secret-token"))
        store.clear()
        assertNull(store.read())
    }

    @Test
    fun `a token sealed with a key that is gone is no session`() = runTest(dispatcher) {
        val data = data()
        EncryptedTokenStore(data, Flip(0x5A), dispatcher).save("secret-token")
        assertNull(EncryptedTokenStore(data, Flip(0x11), dispatcher).read())
    }
}
