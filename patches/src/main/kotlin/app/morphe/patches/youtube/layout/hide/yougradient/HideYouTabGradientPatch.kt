/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.patches.youtube.layout.hide.yougradient

import app.morphe.patcher.patch.patch
import app.morphe.patches.youtube.misc.extension.sharedExtensionPatch
import app.morphe.patches.youtube.misc.navigation.EXTENSION_BROWSE_PAGE_INTERFACE
import app.morphe.patches.youtube.misc.navigation.addBrowsePageHook
import app.morphe.patches.youtube.misc.navigation.addBrowseViewHook
import app.morphe.patches.youtube.misc.navigation.browseIdHookPatch
import app.morphe.patches.youtube.misc.navigation.navigationBarHookPatch
import app.morphe.patches.youtube.shared.Constants.COMPATIBILITY_YOUTUBE

private const val EXTENSION_CLASS =
    "Lapp/morphe/extension/youtube/patches/HideYouTabGradientPatch;"

@Suppress("unused")
val hideYouTabGradientPatch = patch(
    name = "Hide You tab gradient",
    description = "Hides the gradient at the top of the You tab.",
) {
    dependsOn(
        sharedExtensionPatch,
        browseIdHookPatch,
        navigationBarHookPatch,
    )

    compatibleWith(COMPATIBILITY_YOUTUBE)

    execute {
        addBrowsePageHook(
            "$EXTENSION_CLASS->setBrowsePage(${EXTENSION_BROWSE_PAGE_INTERFACE}Ljava/lang/String;)V"
        )
        addBrowseViewHook(
            "$EXTENSION_CLASS->onBrowseViewCreated(${EXTENSION_BROWSE_PAGE_INTERFACE}Landroid/view/View;)V"
        )
    }
}
