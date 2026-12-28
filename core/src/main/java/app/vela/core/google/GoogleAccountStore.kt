package app.vela.core.google

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

/** Keeps the [GoogleAccount] copy in a private file. One instance per process. Not backed up: the
 *  sign-in it belongs to is not either. */
class GoogleAccountStore private constructor(private val file: AtomicFile) {
    private val json = Json { ignoreUnknownKeys = true }
    private val _account = MutableStateFlow(load())
    val account = _account.asStateFlow()
    private val dirty = Channel<Unit>(Channel.CONFLATED)

    init {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { for (x in dirty) save(_account.value) }
    }

    fun edit(change: (GoogleAccount) -> GoogleAccount) { _account.update(change); dirty.trySend(Unit) }

    private fun load(): GoogleAccount {
        if (!file.baseFile.exists()) return GoogleAccount()
        return try {
            json.decodeFromString<GoogleAccount>(file.readFully().decodeToString())
        } catch (e: Exception) {
            // Kept aside, not overwritten: it may hold label edits that never reached Google.
            Log.e("VelaGoogleSync", "the account copy could not be read: ${e.javaClass.simpleName}")
            runCatching { file.baseFile.copyTo(File(file.baseFile.path + ".broken"), overwrite = true) }
            GoogleAccount()
        }
    }

    private fun save(a: GoogleAccount) {
        var out: java.io.FileOutputStream? = null
        try {
            out = file.startWrite()
            out.write(json.encodeToString(a).encodeToByteArray())
            file.finishWrite(out)
        } catch (e: IOException) {
            file.failWrite(out)
            Log.e("VelaGoogleSync", "the account copy could not be written: ${e.javaClass.simpleName}")
        }
    }

    companion object {
        @Volatile private var instance: GoogleAccountStore? = null
        fun get(context: Context): GoogleAccountStore = instance ?: synchronized(this) {
            instance ?: GoogleAccountStore(AtomicFile(File(context.applicationContext.filesDir, "google_account.json"))).also { instance = it }
        }
    }
}
