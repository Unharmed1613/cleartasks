package eu.cleartasks.app.backup

/** Folders in memory, each with its files by name; one that is not among them is gone. */
internal class FakeFolders(vararg names: String) : FolderAccess {
    val folders = names.associateWith { sortedMapOf<String, String>() }.toMutableMap()
    val kept = mutableSetOf<String>()
    var full = false
    var broken = false

    private fun of(folder: String) = folders[folder] ?: throw FolderGoneException()

    override fun keep(folder: String): String {
        of(folder)
        kept += folder
        return "Documents/$folder"
    }

    override fun release(folder: String) {
        kept -= folder
    }

    override fun filesIn(folder: String) = object : BackupFiles {
        override suspend fun list() = of(folder).keys.toList()
        override suspend fun read(name: String) = of(folder).getValue(name).toByteArray()
        override suspend fun write(name: String, content: ByteArray) {
            if (broken) throw java.io.IOException("Cannot write")
            if (full) throw StorageFullException()
            of(folder)[name] = content.decodeToString()
        }
        override suspend fun delete(name: String) {
            of(folder) -= name
        }
    }
}
