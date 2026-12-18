package com.junkfood.seal.util

import com.junkfood.seal.App
import com.junkfood.seal.util.PreferenceUtil.getBoolean
import com.junkfood.seal.util.PreferenceUtil.getString
import com.junkfood.seal.util.PreferenceUtil.updateBoolean
import com.junkfood.seal.util.PreferenceUtil.updateString
import java.io.File
import java.security.MessageDigest

/** Preferencias y rutas propias de Rover. */
object RoverPrefs {
    private const val SKIP_DOWNLOADED = "rover_skip_downloaded"
    private const val VAULT_MODE = "rover_vault_mode"
    private const val VAULT_PIN = "rover_vault_pin_hash"
    private const val VAULT_BIOMETRIC = "rover_vault_biometric"

    var skipDownloaded: Boolean
        get() = SKIP_DOWNLOADED.getBoolean(false)
        set(value) { SKIP_DOWNLOADED.updateBoolean(value) }

    /** Descargar directo a la bóveda (carpeta privada, fuera de la galería). */
    var vaultMode: Boolean
        get() = VAULT_MODE.getBoolean(false)
        set(value) { VAULT_MODE.updateBoolean(value) }

    var vaultBiometric: Boolean
        get() = VAULT_BIOMETRIC.getBoolean(true)
        set(value) { VAULT_BIOMETRIC.updateBoolean(value) }

    fun archiveFile(): File = File(App.context.filesDir, "rover_archive.txt")

    /** true mientras se ejecuta una descarga pedida con «Descargar de nuevo». */
    @Volatile
    var archiveBypassActive: Boolean = false

    /** «Descargar de nuevo»: ignora el registro de descargas solo para la próxima descarga. */
    @Volatile
    var bypassArchiveOnce: Boolean = false

    /** Mismo formato que yt-dlp: «<extractor en minúsculas> <id>». */
    fun isInArchive(extractorKey: String?, id: String?): Boolean {
        if (extractorKey.isNullOrBlank() || id.isNullOrBlank()) return false
        val file = archiveFile()
        if (!file.exists()) return false
        val key = "${extractorKey.lowercase()} $id"
        return runCatching { file.useLines { lines -> lines.any { it.trim() == key } } }
            .getOrDefault(false)
    }

    fun vaultDir(): File = File(App.context.filesDir, "vault").apply { mkdirs() }

    private fun hash(pin: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(("rover:" + pin).toByteArray())
            .joinToString("") { "%02x".format(it) }

    fun hasVaultPin(): Boolean = VAULT_PIN.getString("").isNotEmpty()

    fun setVaultPin(pin: String) { VAULT_PIN.updateString(hash(pin)) }

    fun checkVaultPin(pin: String): Boolean = hasVaultPin() && VAULT_PIN.getString("") == hash(pin)

    fun isInVault(path: String?): Boolean =
        !path.isNullOrEmpty() && path.startsWith(vaultDir().absolutePath)
}
