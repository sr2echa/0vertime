package app.overtime.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** The sign-in token, AES-GCM encrypted with a non-exportable Android Keystore key. */
private class TokenVault(private val ctx: Context) {
    private val prefs = ctx.getSharedPreferences("overtime_vault", Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build()
            )
        }.generateKey()
    }

    fun read(): String? = runCatching {
        val raw = Base64.decode(prefs.getString("t", null) ?: return null, Base64.NO_WRAP)
        val c = Cipher.getInstance(TRANSFORM).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw.copyOfRange(0, 12))) }
        String(c.doFinal(raw, 12, raw.size - 12), Charsets.UTF_8)
    }.getOrNull() // a lost key (restore, wipe) reads as signed out

    fun write(token: String?) {
        if (token == null) { prefs.edit().remove("t").apply(); return }
        val c = Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val out = c.iv + c.doFinal(token.toByteArray(Charsets.UTF_8))
        prefs.edit().putString("t", Base64.encodeToString(out, Base64.NO_WRAP)).apply()
    }

    private companion object { const val ALIAS = "overtime_token"; const val TRANSFORM = "AES/GCM/NoPadding" }
}

/** App state, in memory and mirrored to SharedPreferences as one JSON blob (it is small). The token lives in the vault, never in the blob. */
class Store(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("overtime", Context.MODE_PRIVATE)
    private val vault = TokenVault(ctx)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _state = MutableStateFlow(
        (prefs.getString("state", null)?.let { runCatching { json.decodeFromString<State>(it) }.getOrNull() } ?: State())
            .copy(token = vault.read())
    )
    val state: StateFlow<State> = _state

    init { persist() } // rewrites the blob once at start, which scrubs a token left in it by a pre-vault build

    fun update(f: (State) -> State) {
        val before = _state.value.token
        _state.update(f)
        if (_state.value.token != before) vault.write(_state.value.token)
        persist()
    }

    private fun persist() = prefs.edit().putString("state", json.encodeToString(State.serializer(), _state.value)).apply()
}
