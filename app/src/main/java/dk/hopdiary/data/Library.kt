package dk.hopdiary.data

import dk.hopdiary.R
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class ImportResult(val added: Int, val skipped: Int, val missingImages: Int)

/** The automatic backup file and how the last run went; [where] is null when automatic backup is off. */
data class BackupInfo(val where: String?, val status: String)

/** Database + photo files + backup import/export. Photos live in filesDir/images. */
class Library(private val ctx: Context) {
    val dao = BeerDb.get(ctx).beers()
    private val imageDir = File(ctx.filesDir, "images").apply { mkdirs() }
    fun imageFile(name: String) = File(imageDir, name)

    suspend fun save(beer: Beer, before: Beer?) = withContext(Dispatchers.IO) {
        dao.upsert(beer.copy(updated = System.currentTimeMillis()))
        before?.images?.minus(beer.images.toSet())?.let(::deleteImages)
    }

    suspend fun delete(beer: Beer) = withContext(Dispatchers.IO) {
        dao.delete(beer)
        deleteImages(beer.images)
    }

    fun deleteImages(names: Collection<String>) = names.forEach { imageFile(it).delete() }

    /** Camera/gallery photo → max 1600px JPEG (ImageDecoder also applies EXIF rotation). [sha]: name it as the server does. */
    suspend fun addPhoto(uri: Uri, sha: Boolean = false): String = withContext(Dispatchers.IO) {
        val bmp = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { dec, info, _ ->
            val k = min(1f, 1600f / max(info.size.width, info.size.height))
            dec.setTargetSize((info.size.width * k).roundToInt(), (info.size.height * k).roundToInt())
        }
        val name = "${UUID.randomUUID()}.jpg"
        imageFile(name).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        if (sha) shaName(name, move = true) else name
    }

    /**
     * A photo from a backup or the phone's own collection, as the server takes it: re-encoded to a JPEG of at most 1600 px
     * (the server refuses anything else, and an old app's photo may be a PNG or very large), stored under its sha name.
     * Null when it cannot be read; the beer then goes without it.
     */
    fun savePhoto(input: InputStream): String? = runCatching {
        val src = android.graphics.BitmapFactory.decodeStream(input) ?: return null
        val k = min(1f, 1600f / max(src.width, src.height))
        val bmp = if (k < 1f) Bitmap.createScaledBitmap(src, (src.width * k).roundToInt(), (src.height * k).roundToInt(), true) else src
        val tmp = "${UUID.randomUUID()}.jpg"
        imageFile(tmp).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        shaName(tmp, move = true)
    }.getOrNull()

    /** The photo under the server's name for it, "<sha256 of the bytes>.jpg"; [move] renames instead of copying. */
    fun shaName(name: String, move: Boolean): String {
        val src = imageFile(name)
        val md = java.security.MessageDigest.getInstance("SHA-256")
        src.inputStream().use { input -> val buf = ByteArray(65536); while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n) } }
        val sha = md.digest().joinToString("") { "%02x".format(it) } + ".jpg"
        val dst = imageFile(sha)
        if (sha != name) { if (dst.exists()) { if (move) src.delete() } else if (move) src.renameTo(dst) else src.copyTo(dst) }
        return sha
    }

    /** The user picks the old app's "BeerLibrary" (or "Backup") folder; XML and photos are found by name. */
    suspend fun importFolder(tree: Uri): ImportResult = readFolder(tree) { entries, open -> importEntries(entries, open) }

    /** Reads a backup folder and hands its entries and a photo opener to [use]; the shared step of both imports. */
    suspend fun <T> readFolder(tree: Uri, use: suspend (List<LegacyBackup.Entry>, (String) -> InputStream?) -> T): T = withContext(Dispatchers.IO) {
        val root = DocumentFile.fromTreeUri(ctx, tree) ?: error(ctx.getString(R.string.folder_unreadable))
        val files = HashMap<String, DocumentFile>()
        var xml: DocumentFile? = null
        fun walk(dir: DocumentFile, depth: Int) {
            for (f in dir.listFiles()) {
                val n = f.name ?: continue
                if (f.isDirectory) { if (depth < 3) walk(f, depth + 1); continue }
                if (n == LegacyBackup.FILE_NAME && (xml == null || dir.name == "Backup")) xml = f
                files.putIfAbsent(n, f)
            }
        }
        walk(root, 0)
        val x = xml ?: error(ctx.getString(R.string.no_xml_in_folder, LegacyBackup.FILE_NAME))
        val text = ctx.contentResolver.openInputStream(x.uri)!!.use { it.reader().readText() }
        use(LegacyBackup.parse(text)) { name -> files[name]?.let { ctx.contentResolver.openInputStream(it.uri) } }
    }

    /** A .zip exported by this app (or any zip with _BeersDatabase.xml + photos), or a bare .xml. */
    suspend fun importFile(uri: Uri): ImportResult = readFile(uri) { entries, open -> importEntries(entries, open) }

    suspend fun <T> readFile(uri: Uri, use: suspend (List<LegacyBackup.Entry>, (String) -> InputStream?) -> T): T = withContext(Dispatchers.IO) {
        val isZip = ctx.contentResolver.openInputStream(uri)!!.use { it.read() == 'P'.code && it.read() == 'K'.code }
        if (!isZip) {
            val text = ctx.contentResolver.openInputStream(uri)!!.use { it.reader().readText() }
            return@withContext use(LegacyBackup.parse(text)) { null }
        }
        val tmp = File(ctx.cacheDir, "import-${System.nanoTime()}").apply { mkdirs() }
        try {
            ZipInputStream(ctx.contentResolver.openInputStream(uri)!!).use { zip ->
                generateSequence { zip.nextEntry }.filter { !it.isDirectory }.forEach { e ->
                    val name = e.name.substringAfterLast('/')
                    if (name.isNotEmpty()) File(tmp, name).outputStream().use { zip.copyTo(it) }
                }
            }
            val xml = File(tmp, LegacyBackup.FILE_NAME).takeIf { it.exists() } ?: error(ctx.getString(R.string.no_xml_in_zip, LegacyBackup.FILE_NAME))
            use(LegacyBackup.parse(xml.readText())) { name -> File(tmp, name).takeIf { it.exists() }?.inputStream() }
        } finally {
            tmp.deleteRecursively()
        }
    }

    private suspend fun importEntries(entries: List<LegacyBackup.Entry>, open: (String) -> InputStream?): ImportResult {
        val existing = dao.snapshot().map { it.dupKey }.toHashSet()
        var skipped = 0
        var missing = 0
        val fresh = entries.mapNotNull { (beer, names) ->
            if (!existing.add(beer.dupKey)) { skipped++; return@mapNotNull null }
            val images = names.mapNotNull { n ->
                open(n)?.use { input ->
                    val local = "${UUID.randomUUID()}.${n.substringAfterLast('.', "jpg")}"
                    imageFile(local).outputStream().use { input.copyTo(it) }
                    local
                } ?: run { missing++; null }
            }
            beer.copy(images = images)
        }
        dao.insertAll(fresh)
        return ImportResult(fresh.size, skipped, missing)
    }

    /** Zip with _BeersDatabase.xml in the original app's format plus all photos. */
    suspend fun export(uri: Uri, of: List<Beer>? = null): Int = withContext(Dispatchers.IO) {
        val beers = of ?: dao.snapshot().sortedBy { it.id }
        // "wt" truncates when overwriting the backup file; a few providers only accept "w"
        val out = runCatching { ctx.contentResolver.openOutputStream(uri, "wt") }.getOrNull() ?: ctx.contentResolver.openOutputStream(uri, "w")
        ZipOutputStream(out!!).use { zip ->
            zip.putNextEntry(ZipEntry(LegacyBackup.FILE_NAME))
            zip.write(LegacyBackup.write(beers).toByteArray())
            for (name in beers.flatMap { it.images }.distinct()) {
                val f = imageFile(name).takeIf { it.exists() } ?: continue
                zip.putNextEntry(ZipEntry(name))
                f.inputStream().use { it.copyTo(zip) }
            }
        }
        beers.size
    }

    // Automatic backup: a .zip the user created once with the system file picker (Google Drive, Dropbox, local…).
    // We keep a persistable permission to it and overwrite it with export() when there are changes.
    private val prefs = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun backupTarget(): Uri? = prefs.getString("backup_uri", null)?.let(Uri::parse)

    fun setBackupTarget(uri: Uri?) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        backupTarget()?.let { old -> runCatching { ctx.contentResolver.releasePersistableUriPermission(old, flags) } }
        uri?.let { ctx.contentResolver.takePersistableUriPermission(it, flags) }
        // a new file starts a new sync history
        prefs.edit().putString("backup_uri", uri?.toString()).putString("backup_status", ctx.getString(R.string.no_backup_yet))
            .remove("sync_base").apply()
    }

    fun backupInfo(): BackupInfo {
        val uri = backupTarget() ?: return BackupInfo(null, "")
        val name = runCatching { DocumentFile.fromSingleUri(ctx, uri)?.name }.getOrNull() ?: ctx.getString(R.string.backup_file)
        val where = if ("com.google.android.apps.docs" in uri.authority.orEmpty()) "Google Drive: $name" else name
        return BackupInfo(where, prefs.getString("backup_status", "").orEmpty())
    }

    /** [changes] is what the sync changed on this phone ("2 nye, 1 slettet"), null when nothing. */
    data class Outcome(val status: String, val changes: String?)

    /**
     * Backup and sync in one: the file may also be used by other phones, so it is merged into this phone first
     * (see [Sync]) and rewritten only when this phone has something the file lacks. The outcome is kept for the settings page.
     */
    suspend fun backupNow(): Outcome {
        val uri = backupTarget() ?: return Outcome(ctx.getString(R.string.no_backup_file), null)
        val time = java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.SHORT))
        val outcome = runCatching { sync(uri) }.fold(
            { r -> Outcome(ctx.getString(R.string.synced_status, time, plural(R.plurals.beers_count, r.merged.size)), r.summary()) },
            { Outcome(ctx.getString(R.string.backup_failed, time, it.message ?: it.javaClass.simpleName), null) },
        )
        prefs.edit().putString("backup_status", outcome.status).apply()
        return outcome
    }

    private fun Sync.Result.summary() = listOfNotNull(
        plural(R.plurals.sync_added, added).takeIf { added > 0 },
        plural(R.plurals.sync_updated, updated).takeIf { updated > 0 },
        plural(R.plurals.sync_deleted, delete.size).takeIf { delete.isNotEmpty() },
    ).joinToString(", ").ifEmpty { null }

    private fun plural(id: Int, n: Int) = ctx.resources.getQuantityString(id, n, n)

    private suspend fun sync(uri: Uri): Sync.Result = withContext(Dispatchers.IO) {
        val xml = readBackupXml(uri)
        val remote = xml?.let { LegacyBackup.parse(it).map { (b, images) -> b.copy(images = images) } }.orEmpty()
        val local = dao.snapshot()
        val base = prefs.getStringSet("sync_base", null).orEmpty()
            .associate { it.substringBeforeLast(':') to (it.substringAfterLast(':').toLongOrNull() ?: 0L) }
        val r = Sync.merge(local, remote, base, xml?.let(LegacyBackup::knowsFlavors) ?: true, xml?.let(LegacyBackup::knowsOccasion) ?: true)

        // photos keep their names across phones; fetch the ones this phone lacks
        val missing = r.upsert.flatMap { it.images }.filterNot { imageFile(it).exists() }.toSet()
        if (missing.isNotEmpty()) readZip(uri) { name, input -> if (name in missing) imageFile(name).outputStream().use { input.copyTo(it) } }
        val byId = local.associateBy { it.id }
        for (b in r.upsert) {
            dao.upsert(b) // not save(): that would stamp it as edited now
            byId[b.id]?.images?.minus(b.images.toSet())?.let(::deleteImages)
        }
        r.delete.forEach { delete(it) }

        if (r.fileChanged || xml == null) export(uri)
        prefs.edit().putStringSet("sync_base", r.merged.map { "${it.uid}:${it.updated}" }.toSet()).apply()
        r
    }

    /** The XML of a backup zip; null for an empty (just created) file. */
    private fun readBackupXml(uri: Uri): String? {
        var xml: String? = null
        var any = false
        readZip(uri) { name, input -> any = true; if (xml == null && name == LegacyBackup.FILE_NAME) xml = input.reader().readText() }
        if (xml == null && (any || ctx.contentResolver.openInputStream(uri)!!.use { it.read() } != -1)) {
            error(ctx.getString(R.string.not_a_backup)) // never overwrite a file we don't understand
        }
        return xml
    }

    private fun readZip(uri: Uri, entry: (String, InputStream) -> Unit) =
        ZipInputStream(ctx.contentResolver.openInputStream(uri)!!).use { zip ->
            generateSequence { zip.nextEntry }.filter { !it.isDirectory }.forEach { entry(it.name.substringAfterLast('/'), zip) }
        }
}
