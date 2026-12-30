package eu.cleartasks.app.backup

/** Where backups can go, in the order in which it is offered. The names are stored. */
enum class BackupService(val title: String) {
    /** On the phone itself. The user is shown a name in their language instead. */
    FOLDER("Folder"),
    KOOFR("Koofr"),
    GOOGLE_DRIVE("Google Drive"),
    DROPBOX("Dropbox"),
}

/** How cleartasks is registered with the services. One without its registration is not offered. */
class Registration(
    /** app.koofr.net, Preferences, Developer, OAuth applications. */
    val koofrClientId: String = "",
    val koofrClientSecret: String = "",
    /** dropbox.com/developers, App Console. */
    val dropboxAppKey: String = "",
    /** Google knows the app by its package and signing key, so there is no id to put here. */
    val google: Boolean = false,
) {
    val services: List<BackupService>
        get() = BackupService.entries.filter {
            when (it) {
                BackupService.FOLDER -> true
                BackupService.KOOFR -> koofrClientId.isNotEmpty() && koofrClientSecret.isNotEmpty()
                BackupService.GOOGLE_DRIVE -> google
                BackupService.DROPBOX -> dropboxAppKey.isNotEmpty()
            }
        }

    companion object {
        /**
         * The secret is public on purpose, as in clearnotes: Koofr has no PKCE yet and lets public
         * apps carry it. Once Koofr has PKCE, switch to it and drop the secret.
         */
        val OWN = Registration(
            koofrClientId = "PLJP65IU4S5QLDGGRWNLBQ7VFVHKJS2M",
            koofrClientSecret = "G7XGULPFTWDRYGZKHDZAHCQT7HXFUJ5I3FKU2WKIBHOECJW5ML43ASGDWPX2DWDQ",
            dropboxAppKey = "ahgfa7cdx32zlv5",
            google = true,
        )
    }
}
