/*
 * Copyright 2026 HushPine contributors
 * https://github.com/SysAdminDoc/HushPine
 *
 * Built on icysymmetra/tiktok-patches-for-morphe (GPL-3.0).
 */
package app.morphe.patches.pinedrama.interaction.captions

import app.morphe.Fixtures
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What Vietnamese Original Audio reads off a declared build: the player's converter and its setters. */
class VietnameseOriginalAudioAnchorsTest {
    @Test
    fun `one builder makes the player's copy of a video and the copy takes another file`() {
        Fixtures.forEachDeclared { apk ->
            val container = Fixtures.dexContainer(apk, Opcodes.getDefault())
            val classes = container.dexEntryNames.flatMap { container.getEntry(it)!!.dexFile.classes }
            val builders = classes.flatMap { it.methods }.filter { method ->
                method.accessFlags and AccessFlags.STATIC.value != 0 && method.returnType == PLAYER_VIDEO &&
                    method.parameterTypes.map { it.toString() } == listOf(VIDEO_TYPE) && method.buildsPlayerVideo()
            }
            assertEquals(builders.map { "${it.definingClass}->${it.name}" }.toString(), 1, builders.size)
            assertTrue(playerVideoReturns(builders.single()).isNotEmpty())

            // The extension finds these by name, and a missing one leaves every copy as sent.
            fun setters(type: String) = classes.single { it.type == type }.methods
                .filter { it.name.startsWith("set") && it.parameterTypes.size == 1 }.map { it.name }.toSet()
            val player = setters(PLAYER_VIDEO)
            val missing = listOf("setBitRate", "setAudioBitRate", "setVideoModelStr", "setVideoModelMap",
                "setVideoModel", "setFormat", "setPlayAddrBytevc1", "setPlayAddrH264", "setPlayAddr") - player
            assertEquals("the player's video lost setters", emptyList<String>(), missing)
        }
    }
}
