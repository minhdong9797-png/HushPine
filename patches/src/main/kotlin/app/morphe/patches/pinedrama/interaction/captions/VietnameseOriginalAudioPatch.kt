/*
 * Copyright 2026 HushPine contributors
 * https://github.com/SysAdminDoc/HushPine
 *
 * Built on icysymmetra/tiktok-patches-for-morphe (GPL-3.0).
 */
package app.morphe.patches.pinedrama.interaction.captions

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.patch.PatchException
import app.morphe.patches.pinedrama.misc.extension.sharedExtensionPatch
import app.morphe.patches.pinedrama.misc.settings.SettingsStatusLoadFingerprint
import app.morphe.patches.pinedrama.misc.settings.configurableBytecodePatch as bytecodePatch
import app.morphe.patches.pinedrama.misc.settings.settingsPatch
import app.morphe.patches.shared.compat.AppCompatibilities
import app.morphe.util.addInstruction
import app.morphe.util.addInstructionsAtControlFlowLabel
import app.morphe.util.getReference
import app.morphe.util.implementationOrPatchException
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val EXTENSION = "Lapp/morphe/extension/pinedrama/captions/VietnameseOriginalAudio;"
private const val PATCH = "Vietnamese Original Audio"
internal const val VIDEO_TYPE = "Lcom/ss/android/ugc/aweme/feed/model/Video;"
internal const val PLAYER_VIDEO = "Lcom/ss/android/ugc/playerkit/simapicommon/model/SimVideo;"

/**
 * Builds the player's copy of a video, for playback and preload alike. Its own name is R8's, so
 * it's found by the two real names it joins: the feed's rendition list and the player's setter.
 */
internal object PlayerVideoFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC),
    returnType = PLAYER_VIDEO,
    parameters = listOf(VIDEO_TYPE),
    custom = { method, _ -> method.buildsPlayerVideo() },
)

internal fun Method.buildsPlayerVideo(): Boolean {
    val calls = implementation?.instructions?.mapNotNull { it.getReference<MethodReference>() } ?: return false
    return calls.any { it.definingClass == PLAYER_VIDEO && it.name == "setBitRate" } &&
        calls.any { it.definingClass == VIDEO_TYPE && it.name == "getRawBitRate" }
}

/** One return of the builder, and the smali that hands the video and the built copy over. */
internal class PlayerVideoReturn(val at: Int, val smali: String)

/**
 * Every return of the builder. Nothing but the returned copy is live there, so when a register is
 * out of a short invoke's reach its value moves down to v0 or v1 first.
 */
internal fun playerVideoReturns(method: Method): List<PlayerVideoReturn> {
    val implementation = method.implementationOrPatchException(PATCH)
    val code = implementation.instructions.toList()
    val video = implementation.registerCount - 1
    // The hook reads the video from its parameter, so nothing may write over it first.
    val overwritten = code.any { instruction ->
        val written = (instruction as? OneRegisterInstruction)?.registerA ?: return@any false
        instruction.opcode.setsRegister() &&
            (written == video || instruction.opcode.setsWideRegister() && written + 1 == video)
    }
    if (overwritten) throw PatchException("$PATCH: the player's video builder reuses its video register.")
    val returns = code.indices.filter { code[it].opcode == Opcode.RETURN_OBJECT }
    if (returns.isEmpty()) throw PatchException("$PATCH: the player's video builder no longer returns its copy.")
    return returns.map { at ->
        val built = (code[at] as OneRegisterInstruction).registerA
        val copy = if (built < 16) built else 1
        val source = if (video < 16) video else if (copy == 0) 1 else 0
        val smali = buildList {
            if (source != video) add("move-object/from16 v$source, v$video")
            if (copy != built) add("move-object/from16 v$copy, v$built")
            add("invoke-static {v$source, v$copy}, $EXTENSION->playOriginal(Ljava/lang/Object;Ljava/lang/Object;)V")
        }
        PlayerVideoReturn(at, smali.joinToString("\n"))
    }
}

@Suppress("unused")
val vietnameseOriginalAudioPatch = bytecodePatch(
    name = "Vietnamese Original Audio",
    description = "With PineDrama in Vietnamese, plays a drama's original voices with Vietnamese " +
        "subtitles when PineDrama's server sends both, instead of the copy with the Vietnamese " +
        "dub. Starts off. Turn it on in HushPine settings > Playback.",
    default = true,
) {
    category("Playback")
    // The subtitle pick, the overlay's target and the dub pick are all that patch's hooks.
    dependsOn(settingsPatch, sharedExtensionPatch, subtitleDubPreferencePatch)
    compatibleWith(*AppCompatibilities.pineDrama())

    execute {
        SettingsStatusLoadFingerprint.method.addInstruction(
            0,
            "invoke-static {}, Lapp/morphe/extension/pinedrama/settings/SettingsStatus;->enableVietnameseOriginalAudio()V",
        )

        val builder = PlayerVideoFingerprint.method
        // Last one first, so the earlier indices still mean what they did.
        playerVideoReturns(builder).reversed().forEach { builder.addInstructionsAtControlFlowLabel(it.at, it.smali) }
    }
}
