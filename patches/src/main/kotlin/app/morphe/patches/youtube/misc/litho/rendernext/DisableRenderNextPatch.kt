/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to Morphe contributions.
 */

package app.morphe.patches.youtube.misc.litho.rendernext

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.returnEarly
import app.morphe.patcher.util.smali.ExternalLabel
import app.morphe.patches.youtube.misc.extension.sharedExtensionPatch
import app.morphe.patches.youtube.misc.fix.imagegradient.fixImageGradientEdgesPatch
import app.morphe.patches.youtube.misc.playservice.is_20_29_or_greater
import app.morphe.patches.youtube.misc.playservice.is_21_30_or_greater
import app.morphe.patches.youtube.misc.playservice.is_21_35_or_greater
import app.morphe.patches.youtube.misc.playservice.is_21_49_or_greater
import app.morphe.patches.youtube.misc.playservice.versionCheckPatch
import app.morphe.patcher.util.getReference
import app.morphe.util.indexOfFirstInstructionReversed
import app.morphe.util.insertLiteralOverride
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21t
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference

private const val EXTENSION_CLASS = "Lapp/morphe/extension/youtube/patches/DisableRenderNextPatch;"

/**
 * RenderNext (ElementsView) is a Google UI library alternative to Litho, enabled by some A/B tests.
 * Items rendered with it are not seen by the Litho filters and hooks, so it's disabled,
 * except for the elements styled with CSS that Litho cannot style, if the server enables it for them.
 */
val disableRenderNextPatch = patch(
    description = "Disables RenderNext, so the app is rendered with Litho.",
) {
    dependsOn(
        sharedExtensionPatch,
        versionCheckPatch,
        // Litho does not draw some images as RenderNext does.
        fixImageGradientEdgesPatch
    )

    execute {
        // TEST BUILD: keep RenderNext as the stock app does on 21.49+, to check if disabling it
        // is what makes Litho present elements styled with CSS it cannot style.
        if (is_21_49_or_greater) return@execute

        // Do not provide ElementsServices to the section list, required to convert Litho components.
        // The flag is inlined in 21.30+, so it's overridden only where the section list uses it.
        // 21.49+ never provides ElementsServices to the section list.
        if (!is_21_49_or_greater) {
            (if (is_21_30_or_greater) {
                RenderNextPresentContextFeatureFlagFingerprint
            } else {
                RenderNextFeatureFlagFingerprint
            }).let {
                it.method.insertLiteralOverride(
                    it.instructionMatches.first().index,
                    false
                )
            }
        }

        // Do not present elements with RenderNext, even if the server enables it.
        // An element is RenderNext if the enablement check of its proto
        // or the RenderNext field of its config is true.
        // The elements styled with CSS keep the check, as Litho cannot style them and they are
        // presented with RenderNext as the stock app does. The other elements are checked as an empty
        // element, so they are never RenderNext. Some versions, such as 20.51 and 21.45, pass the bytes
        // of the element to the check, the others a proto reader created from the bytes.
        val checksBytes = RenderNextEnablementCheckFingerprint.method.parameterTypes.first() == "[B"
        (if (checksBytes) {
            RenderNextEnablementCheckBytesCallerFingerprint
        } else {
            RenderNextEnablementCheckCallerFingerprint
        }).matchAll().forEach {
            it.method.apply {
                val index = it.instructionMatches.first().index
                val register = if (checksBytes) {
                    getInstruction<FiveRegisterInstruction>(index).registerC
                } else {
                    getInstruction<TwoRegisterInstruction>(index).registerB
                }

                addInstructions(
                    index,
                    """
                        invoke-static { v$register }, $EXTENSION_CLASS->getRenderNextCheckElement([B)[B
                        move-result-object v$register
                    """
                )
            }
        }

        // Every read of the config field decides if an element is RenderNext.
        // The config field is kept for the elements styled with CSS, as the server can enable RenderNext
        // with it instead of the enable_rendernext field of the element. The element is the object
        // the config is read from.
        val configType = RenderNextConfigFieldFingerprint.instructionMatches.first().fieldReference!!.definingClass

        RenderNextConfigFieldReadFingerprint.matchAll().forEach {
            it.method.apply {
                val index = it.instructionMatches.first().index
                val instruction = getInstruction<TwoRegisterInstruction>(index)
                val register = instruction.registerA
                val configRegister = instruction.registerB

                val configReadIndex = indexOfFirstInstructionReversed(index) {
                    opcode == Opcode.IGET_OBJECT &&
                            getReference<FieldReference>()?.type == configType &&
                            (this as TwoRegisterInstruction).registerA == configRegister
                }
                val elementRegister = if (configReadIndex >= 0) {
                    getInstruction<TwoRegisterInstruction>(configReadIndex).registerB
                } else {
                    -1
                }

                // The element register must still hold the element at the config field read.
                val elementRegisterKept = elementRegister >= 0 && elementRegister != configRegister &&
                        (configReadIndex + 1 until index).none { i ->
                            val writes = getInstruction(i)
                            writes is OneRegisterInstruction && writes.opcode.setsRegister() &&
                                    (writes.registerA == elementRegister || writes.opcode.setsWideRegister() &&
                                            writes.registerA + 1 == elementRegister)
                        }

                if (elementRegisterKept && register < 16 && elementRegister < 16) {
                    addInstructions(
                        index + 1,
                        """
                            invoke-static { v$register, v$elementRegister }, $EXTENSION_CLASS->isRenderNextConfigEnabled(ZLjava/lang/Object;)Z
                            move-result v$register
                        """
                    )
                } else {
                    addInstruction(
                        index + 1,
                        "const/4 v$register, 0x0"
                    )
                }
            }
        }

        // Safeguard: do not crash if the CSS classes of an element presented with Litho cannot be resolved,
        // and present the element without their style instead, as when no style is resolved.
        ClassPropertiesResolveStyleFingerprint.matchOrNull()?.let {
            it.method.apply {
                val resolveIndex = it.instructionMatches.first().index
                val call = getInstruction(resolveIndex)
                if (call !is FiveRegisterInstruction || call.registerCount != 4) return@let
                val resultRegister = getInstruction<OneRegisterInstruction>(resolveIndex + 1).registerA
                val noStyle = getInstruction<BuilderInstruction21t>(it.instructionMatches.last().index)

                addInstructions(
                    resolveIndex + 2,
                    "if-eqz v$resultRegister, :no_style",
                    ExternalLabel("no_style", noStyle.target.location.instruction!!)
                )
                replaceInstruction(
                    resolveIndex,
                    "invoke-static { v${call.registerC}, v${call.registerD}, v${call.registerE}, v${call.registerF} }, " +
                            "$EXTENSION_CLASS->resolveStyle(" +
                            "Lcom/google/android/libraries/elements/converters/properties/ClassPropertiesConverter;" +
                            "Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)[J"
                )
            }
        }

        if (is_20_29_or_greater && !is_21_49_or_greater) {
            // Do not convert Litho components to RenderNext.
            // 21.49+ no longer converts them.
            RenderNextTemplateCheckFingerprint.method.returnEarly(false)
        }

        if (is_21_35_or_greater) {
            // Do not open the Home with the page fragment, which renders the whole page with RenderNext
            // if the server sends it as an element. The Home is opened with the browse fragment instead.
            PageFragmentRouteFingerprint.let {
                it.method.insertLiteralOverride(
                    it.instructionMatches[1].index,
                    false
                )
            }
        }
    }
}
