package com.freevibe.service

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.freevibe.data.local.FreeVibeDatabase
import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.model.FavoriteEntity
import com.squareup.moshi.Moshi
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** The contact ringtones in a scheduled backup: they go out with it and come back like a library backup's. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FavoritesExporterContactRingtonesTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val moshi: Moshi = Moshi.Builder().build()
    private val ledgerJson = MutableStateFlow("")
    private val prefs = mockk<PreferencesManager>()
    private val writer = FakeContactRingtoneWriter()
    private val sounds = FakeContactRingtoneSounds()
    private lateinit var db: FreeVibeDatabase
    private lateinit var exporter: FavoritesExporter

    private val picture = FavoriteEntity(
        id = "wall-1",
        source = "REDDIT",
        type = "WALLPAPER",
        thumbnailUrl = "https://i.redd.it/wall-1-thumb.jpg",
        fullUrl = "https://i.redd.it/wall-1.jpg",
        name = "Ridge",
        addedAt = 1L,
    )

    @Before
    fun setUp() {
        every { prefs.contactRingtoneLedgerJson } returns ledgerJson
        coEvery { prefs.updateContactRingtoneLedgerJson(any()) } answers {
            ledgerJson.value = firstArg<(String) -> String>().invoke(ledgerJson.value)
        }
        every { prefs.autoWallpaperRequiresWiFiOnly } returns flowOf(false)
        db = Room.inMemoryDatabaseBuilder(context, FreeVibeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        exporter = FavoritesExporter(
            context,
            db.favoriteDao(),
            moshi,
            ContactRingtoneBackupManager(
                prefs,
                moshi,
                writer,
                sounds,
                RotationNetworkGate { RotationNetworkState(connected = true, metered = false) },
            ),
        )
        sounds.onPhone["fs_100"] = BELL_URI
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun `the scheduled backup writes the contact ringtones a library backup does`() = runTest {
        db.favoriteDao().insert(picture)
        remember(contactRingtone(), contactRingtone(lookupKey = "key-grace", name = "Grace Hopper"))
        val backups = Robolectric.setupContentProvider(BackupFolder::class.java, BackupFolder.AUTHORITY)
        backups.root = folder.newFolder("backups")
        every { prefs.autoBackupFolderUri } returns
            flowOf(DocumentsContract.buildTreeDocumentUri(BackupFolder.AUTHORITY, "root").toString())
        every { prefs.autoBackupKeepCount } returns flowOf(5)

        assertEquals(ListenableWorker.Result.success(), runBackup())

        val written = backups.root.listFiles()!!.single()
        val file = moshi.adapter(FavoritesExportFile::class.java).fromJson(written.readText())!!
        assertEquals(listOf("wall-1"), file.items.map { it.id })
        assertEquals(listOf("Ada Lovelace", "Grace Hopper"), file.contactRingtones.map { it.contactDisplayName }.sorted())
        assertEquals(listOf("fs_100", "fs_100"), file.contactRingtones.map { it.soundId })
    }

    @Test
    fun `a favorites file exported by hand names nobody`() = runTest {
        db.favoriteDao().insert(picture)
        remember(contactRingtone())
        val file = folder.newFile("favorites.json")

        assertEquals(1, exporter.export(Uri.fromFile(file)).getOrThrow())

        assertFalse(file.readText().contains("Ada"))
        assertFalse(file.readText().contains("key-ada"))
    }

    @Test
    fun `importing a scheduled backup sets the ringtones again and remembers them`() = runTest {
        db.favoriteDao().insert(picture)
        remember(contactRingtone())
        val file = scheduledBackup()
        ledgerJson.value = ""
        db.favoriteDao().deleteByIdentity(picture.id, picture.source, picture.type)
        val ada = writer.add("key-new-phone", "Ada Lovelace")

        val outcome = exporter.import(Uri.fromFile(file)).getOrThrow()

        assertEquals(1, outcome.imported)
        assertEquals(listOf(ContactRingtoneRestoreStatus.RESTORED), outcome.contactRingtones.map { it.status })
        assertEquals(BELL_URI, ada.ringtone)
        // Remembered on this phone too, so its next scheduled backup has them.
        assertTrue(ledgerJson.value.contains("Ada Lovelace"))
    }

    @Test
    fun `two contacts with the same name are both left alone`() = runTest {
        remember(contactRingtone())
        val file = scheduledBackup()
        val first = writer.add("key-new-1", "Ada Lovelace")
        val second = writer.add("key-new-2", "Ada Lovelace")

        val outcome = exporter.import(Uri.fromFile(file)).getOrThrow()

        assertEquals(
            listOf(ContactRingtoneRestoreStatus.AMBIGUOUS_CONTACT),
            outcome.contactRingtones.map { it.status },
        )
        assertEquals(listOf(null, null), listOf(first.ringtone, second.ringtone))
    }

    @Test
    fun `a ringtone that can't be put back doesn't undo the favorites`() = runTest {
        db.favoriteDao().insert(picture)
        remember(contactRingtone())
        val file = scheduledBackup()
        db.favoriteDao().deleteByIdentity(picture.id, picture.source, picture.type)
        writer.add("key-ada", "Ada Lovelace")
        writer.failWrites = true

        val outcome = exporter.import(Uri.fromFile(file)).getOrThrow()

        assertEquals(1, outcome.imported)
        assertEquals(1, db.favoriteDao().count().first())
        assertEquals(listOf(ContactRingtoneRestoreStatus.WRITE_FAILED), outcome.contactRingtones.map { it.status })
    }

    @Test
    fun `the contacts prompt is only for a file with ringtones and a phone that hasn't allowed it`() = runTest {
        remember(contactRingtone(), contactRingtone(lookupKey = "key-grace", name = "Grace Hopper"))
        val scheduled = Uri.fromFile(scheduledBackup())
        val byHand = Uri.fromFile(folder.newFile("favorites.json").also { exporter.export(Uri.fromFile(it)).getOrThrow() })
        val broken = Uri.fromFile(folder.newFile("broken.json").also { it.writeText("not json") })
        assertEquals(0, exporter.contactRingtonesAwaitingPermission(scheduled))

        writer.allowed = false

        assertEquals(2, exporter.contactRingtonesAwaitingPermission(scheduled))
        assertEquals(0, exporter.contactRingtonesAwaitingPermission(byHand))
        assertEquals(0, exporter.contactRingtonesAwaitingPermission(broken))
    }

    private fun remember(vararg entries: ContactRingtoneExportEntry) {
        ledgerJson.value = encodeContactRingtoneLedger(moshi, ContactRingtoneLedger(assignments = entries.toList()))
    }

    private suspend fun scheduledBackup(): File = folder.newFile("scheduled.json").also {
        exporter.export(Uri.fromFile(it), includeContactRingtones = true).getOrThrow()
    }

    private suspend fun runBackup(): ListenableWorker.Result =
        TestListenableWorkerBuilder<AutoBackupWorker>(context)
            .setWorkerFactory(
                object : WorkerFactory() {
                    override fun createWorker(
                        appContext: Context,
                        workerClassName: String,
                        workerParameters: WorkerParameters,
                    ): ListenableWorker =
                        AutoBackupWorker(appContext, workerParameters, exporter, prefs, mockk(relaxed = true))
                },
            )
            .build()
            .doWork()

    /** The folder someone picked for scheduled backups. */
    class BackupFolder : ContentProvider() {
        lateinit var root: File

        override fun onCreate() = true

        override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
            if (method != "android:createDocument") return null
            val name = extras!!.getString(DocumentsContract.Document.COLUMN_DISPLAY_NAME)!!
            return Bundle().apply { putParcelable("uri", DocumentsContract.buildDocumentUri(AUTHORITY, name)) }
        }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor = ParcelFileDescriptor.open(
            File(root, DocumentsContract.getDocumentId(uri)),
            ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_WRITE_ONLY,
        )

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor = MatrixCursor(projection).apply {
            root.list().orEmpty().forEach { addRow(arrayOf(it, it)) }
        }

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0

        companion object {
            const val AUTHORITY = "com.freevibe.test.backups"
        }
    }

    private companion object {
        const val BELL_URI = "content://media/internal/audio/media/31"
    }
}
