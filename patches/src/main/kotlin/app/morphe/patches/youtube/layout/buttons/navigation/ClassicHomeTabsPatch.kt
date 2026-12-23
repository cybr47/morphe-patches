/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to Morphe contributions.
 */

package app.morphe.patches.youtube.layout.buttons.navigation

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.InstructionLocation.MatchAfterImmediately
import app.morphe.patcher.checkCast
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.literal
import app.morphe.patcher.methodCall
import app.morphe.patcher.opcode
import app.morphe.patcher.patch.patch
import app.morphe.patches.youtube.misc.playservice.is_21_45_or_greater
import app.morphe.patches.youtube.misc.playservice.versionCheckPatch
import app.morphe.patches.youtube.shared.Constants.COMPATIBILITY_YOUTUBE
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import java.util.logging.Logger

// Home tab style config. The default value is 0, and value 2 enables the glass effect.
private const val HOME_TAB_STYLE_CONFIG = 0x400220acL

private object HomeTabStyleFingerprint : Fingerprint(
    parameters = listOf("Ljava/util/List;", "Ljava/lang/Object;", "I"),
    returnType = "V",
    filters = listOf(
        checkCast("Lcom/google/android/libraries/youtube/rendering/ui/hometabs/DefaultTabsBar;"),
        literal(HOME_TAB_STYLE_CONFIG),
        methodCall(
            parameters = listOf("I"),
            returnType = "I",
            opcodes = listOf(Opcode.INVOKE_INTERFACE, Opcode.INVOKE_INTERFACE_RANGE),
            location = MatchAfterImmediately(),
        ),
        opcode(Opcode.MOVE_RESULT, location = MatchAfterImmediately()),
        opcode(Opcode.IF_NE, location = MatchAfterImmediately()),
    ),
)

val classicHomeTabsPatch = patch(
    name = "Classic Home tabs",
    description = "Uses the solid selection highlight on the Home feed tabs.",
) {
    dependsOn(versionCheckPatch)
    compatibleWith(COMPATIBILITY_YOUTUBE)

    execute {
        if (!is_21_45_or_greater) return@execute

        val homeTabStyleMatch = HomeTabStyleFingerprint.matchOrNull()
        if (homeTabStyleMatch == null) {
            // Without this the patch looks applied while the tabs keep the gradient.
            return@execute Logger.getLogger(this::class.java.name).warning(
                "'Classic Home tabs' did not find the Home tab style, and the tabs are not changed"
            )
        }

        homeTabStyleMatch.let { match ->
            val styleIndex = match.instructionMatches[3].index
            val styleRegister = match.method.getInstruction<OneRegisterInstruction>(styleIndex).registerA
            match.method.addInstruction(styleIndex + 1, "const/16 v$styleRegister, 0x0")
        }
    }
}
