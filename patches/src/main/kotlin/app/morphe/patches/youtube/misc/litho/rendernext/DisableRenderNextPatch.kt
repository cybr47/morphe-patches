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
import app.morphe.patcher.patch.classDefBy
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.addMethod
import app.morphe.patcher.util.returnEarly
import app.morphe.patches.shared.misc.litho.filter.ElementItemConstructorFingerprint
import app.morphe.patches.shared.misc.litho.filter.EmptyComponentFingerprint
import app.morphe.patches.youtube.misc.extension.sharedExtensionPatch
import app.morphe.patches.youtube.misc.fix.imagegradient.fixImageGradientEdgesPatch
import app.morphe.patches.youtube.misc.playservice.is_20_29_or_greater
import app.morphe.patches.youtube.misc.playservice.is_21_30_or_greater
import app.morphe.patches.youtube.misc.playservice.is_21_35_or_greater
import app.morphe.patches.youtube.misc.playservice.is_21_49_or_greater
import app.morphe.patches.youtube.misc.playservice.versionCheckPatch
import app.morphe.util.fiveRegisters
import app.morphe.util.insertLiteralOverride
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import java.util.logging.Logger

private const val EXTENSION_CLASS = "Lapp/morphe/extension/youtube/patches/DisableRenderNextPatch;"
private val logger = Logger.getLogger("DisableRenderNextPatch")

/**
 * RenderNext (ElementsView) is a Google UI library alternative to Litho, enabled by some A/B tests.
 * Items rendered with it are not seen by the Litho filters and hooks, so it's disabled,
 * except for the elements styled with CSS that Litho cannot style.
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
        if (is_21_49_or_greater) {
            val lithoItem = ElementItemConstructorFingerprint.matchOrNull()
            val itemClassHook = LithoListItemClassFingerprint.matchOrNull()
            val materialization = LithoMaterializationFingerprint.matchOrNull()
            val enablementCheck = RenderNextEnablementCheckFingerprint.matchOrNull()
            val config = RenderNextConfigFieldFingerprint.matchOrNull()
            if (lithoItem == null || itemClassHook == null || materialization == null ||
                enablementCheck == null || config == null
            ) {
                logger.warning("Keeping stock RenderNext routing because a presenter hook was not found.")
                return@execute
            }

            val callers = RenderNextEnablementCheckCallerFingerprint.matchAllOrNull()
            val reader = callers?.map { it.instructionMatches[1].methodReference }?.distinct()?.singleOrNull()
            val configReads = RenderNextConfigFieldReadFingerprint.matchAllOrNull()
            val elementBytes = lithoMaterializationBytesFingerprint(
                materialization.method.parameterTypes[2].toString()
            ).matchOrNull()?.instructionMatches?.first()?.methodReference
            val emptyBuilder = EmptyComponentFingerprint.matchOrNull()?.method
            val emptyComponent = emptyBuilder?.let { classDefBy(it.returnType).fields.singleOrNull() }
            if (callers == null || reader == null || configReads == null ||
                elementBytes == null || emptyBuilder == null || emptyComponent == null
            ) {
                logger.warning("Keeping stock RenderNext routing because the element conversion changed.")
                return@execute
            }

            itemClassHook.method.addInstructions(
                0,
                """
                    const-class v0, ${lithoItem.classDef.type}
                    return-object v0
                """
            )

            // Replace the reader only for the enablement check. The presenter still receives the
            // original element and can use the result of the normal proto parser hooks.
            val checkReader = mutableClassDefBy(reader.definingClass).addMethod(
                name = "patch_renderNextCheckReader",
                accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC),
                returnType = reader.returnType,
                parameters = reader.parameterTypes.map { it.toString() },
                smali = """
                    invoke-static { p0 }, $EXTENSION_CLASS->getCssRenderNextCheckElement([B)[B
                    move-result-object v0
                    if-eq v0, p0, :create_reader
                    const/4 p1, 0x0
                    const/4 p2, 0x0
                    :create_reader
                    invoke-static { v0, p1, p2, p3 }, $reader
                    move-result-object v0
                    return-object v0
                """
            )
            callers.forEach { caller ->
                val index = caller.instructionMatches[1].index
                caller.method.apply {
                    replaceInstruction(index, "invoke-static { ${fiveRegisters(index)} }, $checkReader")
                }
            }

            // Some presenters use only the renderer config, and others check it before the proto.
            val configFlag = config.instructionMatches.first().fieldReference
            configReads.forEach { read ->
                val method = read.method
                val flagIndex = read.instructionMatches.first().index
                val ownerMatch = renderNextConfigOwnerFingerprint(configFlag).matchOrNull(method)
                if (ownerMatch == null || ownerMatch.instructionMatches.last().index != flagIndex) {
                    logger.warning("Keeping stock RenderNext config in $method because its renderer was not found.")
                    return@forEach
                }

                val load = method.getInstruction<TwoRegisterInstruction>(ownerMatch.instructionMatches.first().index)
                val flag = method.getInstruction<TwoRegisterInstruction>(flagIndex)
                val configRegister = load.registerA
                val rendererRegister = load.registerB
                if (configRegister != flag.registerB || rendererRegister == configRegister ||
                    rendererRegister == flag.registerA ||
                    method.getInstruction<OneRegisterInstruction>(ownerMatch.instructionMatches[2].index)
                        .registerA != configRegister
                ) {
                    logger.warning("Keeping stock RenderNext config in $method because its registers changed.")
                    return@forEach
                }

                method.addInstructions(
                    flagIndex + 1,
                    """
                        invoke-static { v${flag.registerA}, v$rendererRegister }, $EXTENSION_CLASS->isRenderNextConfigEnabled(ZLjava/lang/Object;)Z
                        move-result v${flag.registerA}
                    """
                )
            }

            // A hybrid presenter can fall back to Litho with the original RenderNext item.
            // Replace a CSS component before Litho can call the native class resolver. This also
            // covers templates materialized from an already-parsed container.
            materialization.method.addInstructions(
                0,
                """
                    invoke-interface/range { p3 .. p3 }, $elementBytes
                    move-result-object v0
                    invoke-static { v0 }, $EXTENSION_CLASS->shouldReturnEmptyLithoComponent([B)Z
                    move-result v0
                    if-eqz v0, :convert_element
                    invoke-static/range { p1 .. p1 }, $emptyBuilder
                    move-result-object v0
                    iget-object v0, v0, $emptyComponent
                    return-object v0
                    :convert_element
                    nop
                """
            )

            PageFragmentRouteFingerprint.matchOrNull()?.let {
                it.method.insertLiteralOverride(it.instructionMatches[1].index, false)
            }
            return@execute
        }

        // Do not provide ElementsServices to the section list, required to convert Litho components.
        // The flag is inlined in 21.30+, so it's overridden only where the section list uses it.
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
        RenderNextConfigFieldReadFingerprint.matchAll().forEach {
            it.method.apply {
                val index = it.instructionMatches.first().index
                val register = getInstruction<TwoRegisterInstruction>(index).registerA

                addInstruction(
                    index + 1,
                    "const/4 v$register, 0x0"
                )
            }
        }

        if (is_20_29_or_greater) {
            // Do not convert Litho components to RenderNext.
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
