package com.freevibe.ui.screens.videowallpapers

import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class VideoCropOutputTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `a failed crop leaves the playing wallpaper's file alone`() {
        val playing = folder.newFile("live_wallpaper.mp4").apply { writeBytes(ByteArray(4096) { 7 }) }
        val failedExport = folder.newFile("crop_output.mp4").apply { writeBytes(ByteArray(512)) }

        assertFalse(promoteCropOutput(failedExport, playing))
        assertFalse(promoteCropOutput(File(folder.root, "missing.mp4"), playing))

        assertArrayEquals(ByteArray(4096) { 7 }, playing.readBytes())
    }

    @Test
    fun `a finished crop replaces the old file and leaves nothing staged`() {
        val playing = folder.newFile("live_wallpaper.mp4").apply { writeBytes(ByteArray(4096) { 7 }) }
        val export = folder.newFile("crop_output.mp4").apply { writeBytes(ByteArray(8192) { 3 }) }

        assertTrue(promoteCropOutput(export, playing))

        assertArrayEquals(ByteArray(8192) { 3 }, playing.readBytes())
        assertFalse(File(folder.root, "live_wallpaper.mp4.part").exists())
    }
}
