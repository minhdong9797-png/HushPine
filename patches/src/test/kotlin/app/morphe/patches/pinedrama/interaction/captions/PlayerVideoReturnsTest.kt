/*
 * Copyright 2026 HushPine contributors
 * https://github.com/SysAdminDoc/HushPine
 *
 * Built on icysymmetra/tiktok-patches-for-morphe (GPL-3.0).
 */
package app.morphe.patches.pinedrama.interaction.captions

import app.morphe.patcher.patch.PatchException
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11n
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11x
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction21s
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction35c
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The hook's registers at every return of the player's video builder, without an APK. */
class PlayerVideoReturnsTest {
    private fun method(registers: Int, vararg code: Instruction) = ImmutableMethod(
        "LX/0abc;", "LIZ", listOf(ImmutableMethodParameter(VIDEO_TYPE, null, null)), PLAYER_VIDEO,
        AccessFlags.PUBLIC.value or AccessFlags.STATIC.value, null, null,
        ImmutableMethodImplementation(registers, code.toList(), null, null),
    )

    private fun returning(register: Int) = ImmutableInstruction11x(Opcode.RETURN_OBJECT, register)

    private fun call(type: String, name: String) = ImmutableInstruction35c(
        Opcode.INVOKE_VIRTUAL, 1, 0, 0, 0, 0, 0,
        ImmutableMethodReference(type, name, emptyList<String>(), "Ljava/util/List;"),
    )

    private fun hook(a: Int, b: Int) = "invoke-static {v$a, v$b}, Lapp/morphe/extension/pinedrama/captions/" +
        "VietnameseOriginalAudio;->playOriginal(Ljava/lang/Object;Ljava/lang/Object;)V"

    @Test
    fun `low registers are named as they are`() {
        assertEquals(listOf(hook(5, 2)), playerVideoReturns(method(6, returning(2))).map { it.smali })
    }

    @Test
    fun `a high video or copy moves down without touching the other`() {
        fun smali(registers: Int, built: Int) = playerVideoReturns(method(registers, returning(built))).single().smali
        assertEquals("move-object/from16 v0, v29\n" + hook(0, 3), smali(30, 3))
        assertEquals("move-object/from16 v1, v29\n" + hook(1, 0), smali(30, 0))
        assertEquals("move-object/from16 v0, v29\nmove-object/from16 v1, v20\n" + hook(0, 1), smali(30, 20))
    }

    @Test
    fun `every return is hooked`() {
        val code = method(4, ImmutableInstruction11n(Opcode.CONST_4, 0, 0), returning(0), returning(1))
        assertEquals(listOf(1, 2), playerVideoReturns(code).map { it.at })
    }

    @Test
    fun `a builder that writes over its video stops the patch`() {
        assertThrows(PatchException::class.java) {
            playerVideoReturns(method(4, ImmutableInstruction11n(Opcode.CONST_4, 3, 0), returning(0)))
        }
        // A wide value in v2 takes v3 too.
        assertThrows(PatchException::class.java) {
            playerVideoReturns(method(4, ImmutableInstruction21s(Opcode.CONST_WIDE_16, 2, 0), returning(0)))
        }
        assertThrows(PatchException::class.java) { playerVideoReturns(method(4)) }
    }

    @Test
    fun `only the converter joins the feed's renditions to the player's`() {
        val reads = call(VIDEO_TYPE, "getRawBitRate")
        val writes = call(PLAYER_VIDEO, "setBitRate")
        assertTrue(method(4, reads, writes, returning(0)).buildsPlayerVideo())
        assertFalse(method(4, reads, returning(0)).buildsPlayerVideo())
        assertFalse(method(4, writes, returning(0)).buildsPlayerVideo())
    }
}
