package me.myraclez.betternotes.editor

import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class PagePngOutputTest {
    @get:Rule val temp = TemporaryFolder()

    @Test
    fun incompleteEncodingKeepsExistingFileAndAllowsRetry() {
        val destination = temp.newFile("notes.png").apply { writeText("original") }
        assertThrows(IOException::class.java) {
            runBlocking {
                writePagePng(destination) { output ->
                    output.write("partial".toByteArray())
                    false
                }
            }
        }
        assertEquals("original", destination.readText())
        assertEquals(listOf("notes.png"), temp.root.list()?.toList())

        runBlocking {
            writePagePng(destination) { output ->
                output.write("complete".toByteArray())
                true
            }
        }
        assertEquals("complete", destination.readText())
    }

    @Test
    fun cancellationBeforePublicationRemovesTemporaryFile() {
        val destination = temp.newFile("notes.png").apply { writeText("original") }
        runBlocking {
            launch {
                writePagePng(destination) { output ->
                    output.write("complete".toByteArray())
                    cancel()
                    true
                }
            }.join()
        }
        assertEquals("original", destination.readText())
        assertEquals(listOf("notes.png"), temp.root.list()?.toList())
    }
}
