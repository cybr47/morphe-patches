/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.patches;

import android.view.View;
import android.view.ViewTreeObserver;

import androidx.annotation.Nullable;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.ResourceType;
import app.morphe.extension.shared.ResourceUtils;
import app.morphe.extension.shared.Utils;
import app.morphe.extension.youtube.shared.NavigationBar;

/**
 * Hides the background of the 'You' tab, which is a gradient with the color of the avatar.
 * The page then shows the plain background of the theme.
 */
@SuppressWarnings("unused")
public final class HideYouTabGradientPatch {

    private static final String YOU_TAB_BROWSE_ID = "FElibrary";

    /**
     * YouTube's own background behind a browse page.
     */
    private static final int PAGE_BACKGROUND_ID = ResourceUtils.getIdentifier(
            ResourceType.ID, "pane_fragment_background_container");

    /**
     * Pages by their fragment. Only used on the main thread.
     */
    private static final Map<Object, PageBackground> pages = new WeakHashMap<>();

    private HideYouTabGradientPatch() {
    }

    /**
     * Injection point. Called with every browse page that is shown, including cached ones.
     */
    public static void setBrowsePage(NavigationBar.BrowsePage fragment, @Nullable String browseId) {
        Utils.runOnMainThreadNowOrLater(() -> {
            try {
                PageBackground page = pageOf(fragment);
                page.isYouTab = YOU_TAB_BROWSE_ID.equals(browseId);
                page.update();
            } catch (Exception ex) {
                Logger.printException(() -> "setBrowsePage failure", ex);
            }
        });
    }

    /**
     * Injection point. The view a browse page created.
     */
    public static void onBrowseViewCreated(NavigationBar.BrowsePage fragment, @Nullable View view) {
        if (view == null) return;
        Utils.runOnMainThreadNowOrLater(() -> {
            try {
                pageOf(fragment).setRoot(view);
            } catch (Exception ex) {
                Logger.printException(() -> "onBrowseViewCreated failure", ex);
            }
        });
    }

    private static PageBackground pageOf(Object fragment) {
        PageBackground page = pages.get(fragment);
        if (page == null) {
            page = new PageBackground();
            pages.put(fragment, page);
        }
        return page;
    }

    /**
     * The app inflates the background after the page is created and can show it again,
     * so it is checked before each frame while the page is attached.
     */
    private static final class PageBackground implements View.OnAttachStateChangeListener,
            ViewTreeObserver.OnPreDrawListener {
        boolean isYouTab;
        private boolean hidden;
        private WeakReference<View> rootRef = new WeakReference<>(null);
        private WeakReference<View> backgroundRef = new WeakReference<>(null);

        void setRoot(View root) {
            View previous = rootRef.get();
            if (previous == root) return;
            if (previous != null) {
                previous.removeOnAttachStateChangeListener(this);
                previous.getViewTreeObserver().removeOnPreDrawListener(this);
            }
            rootRef = new WeakReference<>(root);
            backgroundRef = new WeakReference<>(null);
            hidden = false;
            root.addOnAttachStateChangeListener(this);
            if (root.isAttachedToWindow()) onViewAttachedToWindow(root);
        }

        void update() {
            // Nothing to hide, and nothing to restore.
            if (PAGE_BACKGROUND_ID == 0 || (!isYouTab && !hidden)) return;

            View root = rootRef.get();
            if (root == null) return;
            View background = backgroundRef.get();
            if (background == null || !background.isAttachedToWindow()) {
                background = root.findViewById(PAGE_BACKGROUND_ID);
                if (background == null) return;
                backgroundRef = new WeakReference<>(background);
            }

            if (isYouTab) {
                if (background.getVisibility() == View.VISIBLE) {
                    background.setVisibility(View.INVISIBLE);
                    hidden = true;
                }
            } else {
                hidden = false;
                if (background.getVisibility() == View.INVISIBLE) {
                    background.setVisibility(View.VISIBLE);
                }
            }
        }

        @Override
        public boolean onPreDraw() {
            try {
                update();
            } catch (Exception ex) {
                Logger.printException(() -> "onPreDraw failure", ex);
            }
            return true;
        }

        @Override
        public void onViewAttachedToWindow(View view) {
            ViewTreeObserver observer = view.getViewTreeObserver();
            observer.removeOnPreDrawListener(this);
            observer.addOnPreDrawListener(this);
        }

        @Override
        public void onViewDetachedFromWindow(View view) {
            view.getViewTreeObserver().removeOnPreDrawListener(this);
        }
    }
}
