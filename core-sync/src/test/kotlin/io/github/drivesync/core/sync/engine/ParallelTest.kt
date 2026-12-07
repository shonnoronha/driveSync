package io.github.drivesync.core.sync.engine

import io.github.drivesync.core.sync.fakes.RemoteOp
import io.github.drivesync.core.sync.plan.SyncAction
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Test
import java.io.IOException

/** FR-S8: several transfers at once, with every safety rule intact. */
class ParallelTest {
    private suspend fun peakUploads(parallel: Int): Int {
        val p = Phone(parallel = parallel)
        (1..6).forEach { p.local.write("f$it.md", "$it") }
        var inFlight = 0
        var peak = 0
        p.onRemote = { op, _ ->
            if (op == RemoteOp.UPLOAD) {
                inFlight++
                peak = maxOf(peak, inFlight)
                delay(10)
                inFlight--
            }
        }
        p.runClean()
        p.restart()
        p.assertMirrored()
        p.assertConverged()
        return peak
    }

    @Test
    fun `runs up to the limit at once`() =
        runTest {
            assertEquals(3, peakUploads(parallel = 3))
            assertEquals(1, peakUploads(parallel = 1))
        }

    @Test
    fun `one failure stays alone`() =
        runTest {
            val p = Phone(parallel = 3)
            listOf("a.md", "b.md", "c.md").forEach { p.local.write(it, it) }
            p.onRemote = { op, path ->
                delay(5)
                if (op == RemoteOp.UPLOAD && path?.value == "b.md") throw IOException("offline")
            }

            val first = p.run()

            assertInstanceOf(ActionOutcome.Failed::class.java, first.outcomeOf<SyncAction.Upload>("b.md"))
            assertEquals(ActionOutcome.Done, first.outcomeOf<SyncAction.Upload>("a.md"))
            assertEquals(ActionOutcome.Done, first.outcomeOf<SyncAction.Upload>("c.md"))
            p.restart()
            p.runClean()
            p.assertMirrored()
            p.assertNoDuplicates()
        }

    @Test
    fun `keep-both still holds`() =
        runTest {
            val p = Phone(parallel = 3)
            p.local.write("doc.txt", "v1")
            p.local.write("other.txt", "o")
            p.runClean()
            p.local.write("doc.txt", "phone edit")
            p.remote.write("doc.txt", "drive edit")
            p.remote.write("new.txt", "n")

            p.runClean()

            assertEquals("drive edit", p.local.content("doc.txt"))
            assertEquals("phone edit", p.local.content(copyOf("doc.txt")))
            assertEquals("n", p.local.content("new.txt"))
            p.assertMirrored()
            p.assertConverged()
        }

    @Test
    fun `a kill mid-batch heals`() =
        runTest {
            val p = Phone(parallel = 3)
            (1..5).forEach { p.local.write("f$it.md", "$it") }
            p.onRemote = { op, path ->
                delay(5)
                if (op == RemoteOp.UPLOAD && path?.value == "f3.md") killed()
            }

            p.crash()
            p.restart()
            p.runClean()

            p.assertMirrored()
            p.assertNoDuplicates()
            p.assertNoTempFiles()
            p.assertConverged()
        }
}
