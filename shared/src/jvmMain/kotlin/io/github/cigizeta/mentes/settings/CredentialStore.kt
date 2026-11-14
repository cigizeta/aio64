package io.github.cigizeta.mentes.settings

import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.WString
import com.sun.jna.ptr.PointerByReference

/**
 * A secret in Windows Credential Manager, as a generic credential under
 * [target] (visible in Control Panel > Credential Manager > Windows
 * Credentials). Stored as UTF-8 bytes, persisted for this user on this
 * machine.
 */
class CredentialStore(private val target: String = "Mentes/ExplainKey") : SecretStore {

    override fun load(): String? {
        val out = PointerByReference()
        if (!Advapi32.INSTANCE.CredReadW(WString(target), CRED_TYPE_GENERIC, 0, out)) {
            val error = Native.getLastError()
            if (error == ERROR_NOT_FOUND) return null
            throw IllegalStateException("Credential Manager read failed (error $error)")
        }
        val pointer = out.value
        try {
            val credential = Credential(pointer)
            if (credential.CredentialBlobSize == 0 || credential.CredentialBlob == null) return ""
            val bytes = credential.CredentialBlob!!.getByteArray(0, credential.CredentialBlobSize)
            return bytes.toString(Charsets.UTF_8)
        } finally {
            Advapi32.INSTANCE.CredFree(pointer)
        }
    }

    override fun save(secret: String) {
        val bytes = secret.toByteArray(Charsets.UTF_8)
        val blob = Memory(bytes.size.coerceAtLeast(1).toLong())
        blob.write(0, bytes, 0, bytes.size)
        val credential = Credential().apply {
            Type = CRED_TYPE_GENERIC
            TargetName = WString(target)
            CredentialBlobSize = bytes.size
            CredentialBlob = blob
            Persist = CRED_PERSIST_LOCAL_MACHINE
            UserName = WString("Mentes")
        }
        try {
            if (!Advapi32.INSTANCE.CredWriteW(credential, 0)) {
                throw IllegalStateException("Credential Manager write failed (error ${Native.getLastError()})")
            }
        } finally {
            blob.clear()
        }
    }

    override fun delete() {
        if (!Advapi32.INSTANCE.CredDeleteW(WString(target), CRED_TYPE_GENERIC, 0)) {
            val error = Native.getLastError()
            if (error != ERROR_NOT_FOUND) throw IllegalStateException("Credential Manager delete failed (error $error)")
        }
    }

    /** CREDENTIALW from wincred.h; field names match the C struct. */
    @Suppress("PropertyName")
    @Structure.FieldOrder(
        "Flags", "Type", "TargetName", "Comment", "LastWrittenLow", "LastWrittenHigh",
        "CredentialBlobSize", "CredentialBlob", "Persist", "AttributeCount", "Attributes",
        "TargetAlias", "UserName",
    )
    class Credential() : Structure() {
        @JvmField var Flags: Int = 0
        @JvmField var Type: Int = 0
        @JvmField var TargetName: WString? = null
        @JvmField var Comment: WString? = null
        @JvmField var LastWrittenLow: Int = 0
        @JvmField var LastWrittenHigh: Int = 0
        @JvmField var CredentialBlobSize: Int = 0
        @JvmField var CredentialBlob: Pointer? = null
        @JvmField var Persist: Int = 0
        @JvmField var AttributeCount: Int = 0
        @JvmField var Attributes: Pointer? = null
        @JvmField var TargetAlias: WString? = null
        @JvmField var UserName: WString? = null

        constructor(pointer: Pointer) : this() {
            useMemory(pointer)
            read()
        }
    }

    @Suppress("FunctionName")
    private interface Advapi32 : Library {
        fun CredWriteW(credential: Credential, flags: Int): Boolean
        fun CredReadW(target: WString, type: Int, flags: Int, credential: PointerByReference): Boolean
        fun CredDeleteW(target: WString, type: Int, flags: Int): Boolean
        fun CredFree(buffer: Pointer)

        companion object {
            val INSTANCE: Advapi32 = Native.load("Advapi32", Advapi32::class.java)
        }
    }

    private companion object {
        const val CRED_TYPE_GENERIC = 1
        const val CRED_PERSIST_LOCAL_MACHINE = 2
        const val ERROR_NOT_FOUND = 1168
    }
}
