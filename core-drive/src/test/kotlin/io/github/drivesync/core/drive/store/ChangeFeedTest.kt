package io.github.drivesync.core.drive.store

import io.github.drivesync.core.drive.FakeDriveServer
import io.github.drivesync.core.sync.model.RemoteEntry
import io.github.drivesync.core.sync.model.Snapshot
import io.github.drivesync.core.sync.store.AccessMode
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * Scans after the first read only Drive's change feed. Whatever happens on Drive, the result must equal a full
 * listing, and anything unusual must fall back to one.
 */
class ChangeFeedTest {
    private val drive = FakeDriveServer()
    private val pair = drive.folder("Notes")
    private val outside = drive.folder("Elsewhere")
    private var clock = 1_000L

    @TempDir
    lateinit var dir: File

    private val cache by lazy { FileTreeCache(dir) }
    private val store by lazy { DriveRemoteStore(drive.client(), pair, cache = cache, now = { clock }) }
    private val full by lazy { DriveRemoteStore(drive.client(), pair) }

    @AfterEach
    fun tearDown() = drive.close()

    private fun Snapshot<RemoteEntry>.entries(): Set<RemoteEntry> =
        assertInstanceOf(Snapshot.Available::class.java, this).entries.map { it as RemoteEntry }.toSet()

    private fun listings() = drive.requests.count { it.method == "GET" && it.url.encodedPath == "/drive/v3/files" }

    /** The incremental scan equals a full listing. */
    private suspend fun assertSame() = assertEquals(full.scan().entries(), store.scan().entries())

    @Test
    fun `follows every kind of change`() =
        runTest {
            val sub = drive.folder("sub", pair)
            val a = drive.file("a.md", pair, "a")
            drive.file("b.md", sub, "b")
            assertSame()

            drive.file("new.md", pair, "n")
            drive.edit(a, "a2")
            assertSame()
            drive.rename(a, "renamed.md")
            drive.reparent(a, sub)
            assertSame()

            // A folder with files moves in from outside: the feed only names the folder.
            val incoming = drive.folder("incoming", outside)
            drive.file("deep.md", drive.folder("deeper", incoming), "d")
            drive.reparent(incoming, pair)
            assertSame()

            drive.trash(sub)
            assertSame()
            drive.untrash(sub)
            assertSame()
            drive.reparent(incoming, outside)
            assertSame()
            drive.delete(a)
            assertSame()
        }

    @Test
    fun `no changes, no listing`() =
        runTest {
            drive.file("a.md", pair, "a")
            store.scan()
            val before = listings()
            store.scan()
            assertEquals(before, listings())
        }

    @Test
    fun `a rejected token lists in full`() =
        runTest {
            drive.file("a.md", pair, "a")
            store.scan()
            val saved = cache.load(pair, AccessMode.APP_FOLDER)!!
            cache.save(saved.copy(token = "999999"))
            drive.file("b.md", pair, "b")
            val before = listings()

            assertSame()

            assert(listings() > before)
        }

    @Test
    fun `lists in full once a day`() =
        runTest {
            drive.file("a.md", pair, "a")
            store.scan()
            clock += 25L * 60 * 60 * 1000
            val before = listings()
            store.scan()
            assert(listings() > before)
        }

    @Test
    fun `a broken cache is ignored`() =
        runTest {
            drive.file("a.md", pair, "a")
            store.scan()
            dir.listFiles()!!.forEach { it.writeText("{not json") }
            assertNull(cache.load(pair, AccessMode.APP_FOLDER))
            assertSame()
        }

    @Test
    fun `a trashed pair folder is unavailable`() =
        runTest {
            drive.file("a.md", pair, "a")
            store.scan()
            drive.trash(pair)
            assertInstanceOf(Snapshot.Unavailable::class.java, store.scan())
        }

    @Test
    fun `sign-out clears it`() =
        runTest {
            drive.file("a.md", pair, "a")
            store.scan()
            cache.clearAll()
            assertNull(cache.load(pair, AccessMode.APP_FOLDER))
        }
}
