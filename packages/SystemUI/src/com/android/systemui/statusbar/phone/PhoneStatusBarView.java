/*
 * Copyright (C) 2008 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.systemui.statusbar.phone;

import static com.android.systemui.Flags.edtNotAllowedOnStatusBar;

import android.annotation.Nullable;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.graphics.Rect;
import android.graphics.Region;
import android.util.AttributeSet;
import android.util.Log;
import android.view.Display;
import android.view.DisplayCutout;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.accessibility.AccessibilityEvent;
import android.view.flags.Flags;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;

import com.android.internal.policy.SystemBarUtils;
import com.android.systemui.Gefingerpoken;
import com.android.systemui.henshin.statusbar.StatusBarStyle;
import com.android.systemui.henshin.statusbar.StatusBarTuning;
import com.android.systemui.res.R;
import com.android.systemui.statusbar.gesture.StatusBarLongPressGestureDetector;
import com.android.systemui.statusbar.phone.userswitcher.StatusBarUserSwitcherContainer;
import com.android.systemui.user.ui.binder.StatusBarUserChipViewBinder;
import com.android.systemui.user.ui.viewmodel.StatusBarUserChipViewModel;
import com.android.systemui.util.leak.RotationUtils;

import java.util.Objects;
import java.util.function.BooleanSupplier;

public class PhoneStatusBarView extends FrameLayout {
    private static final String TAG = "PhoneStatusBarView";

    private int mRotationOrientation = -1;
    @Nullable
    private View mCutoutSpace;
    @Nullable
    private DisplayCutout mDisplayCutout;
    @Nullable
    private Rect mDisplaySize;
    private int mStatusBarHeight;
    @Nullable
    private Gefingerpoken mTouchEventHandler;
    @Nullable
    private BooleanSupplier mIsStatusBarInteractiveSupplier;
    @Nullable
    private HasCornerCutoutFetcher mHasCornerCutoutFetcher;
    @Nullable
    private InsetsFetcher mInsetsFetcher;
    private int mDensity;
    private float mFontScale;
    private StatusBarLongPressGestureDetector mStatusBarLongPressGestureDetector;
    private final Region mTouchableRegion = Region.obtain();
    private StatusBarTuning mHenshinTuning = StatusBarTuning.Companion.getDefault();
    private StatusBarStyle mHenshinStyle = StatusBarStyle.Henshin;

    /**
     * Draw this many pixels into the left/right side of the cutout to optimally use the space
     */
    private int mCutoutSideNudge = 0;

    public PhoneStatusBarView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    void setLongPressGestureDetector(
            StatusBarLongPressGestureDetector statusBarLongPressGestureDetector) {
        mStatusBarLongPressGestureDetector = statusBarLongPressGestureDetector;
    }

    void setTouchEventHandler(Gefingerpoken handler) {
        mTouchEventHandler = handler;
    }

    void setIsStatusBarInteractiveSupplier(BooleanSupplier isStatusBarInteractiveSupplier) {
        mIsStatusBarInteractiveSupplier = isStatusBarInteractiveSupplier;
    }

    void setHasCornerCutoutFetcher(@NonNull HasCornerCutoutFetcher cornerCutoutFetcher) {
        mHasCornerCutoutFetcher = cornerCutoutFetcher;
        updateCutoutLocation();
    }

    void setInsetsFetcher(@NonNull InsetsFetcher insetsFetcher) {
        mInsetsFetcher = insetsFetcher;
        updateSafeInsets();
    }

    void init(StatusBarUserChipViewModel viewModel) {
        StatusBarUserSwitcherContainer container = findViewById(R.id.user_switcher_container);
        StatusBarUserChipViewBinder.bind(container, viewModel);
    }

    /** Updates the status bar's touchable region. */
    public void updateTouchableRegion(Region touchableRegion) {
        mTouchableRegion.set(touchableRegion);
        getViewRootImpl().setTouchableRegion(touchableRegion);
    }

    @Override
    public void onFinishInflate() {
        super.onFinishInflate();
        mCutoutSpace = findViewById(R.id.cutout_space_view);

        updateResources();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (updateDisplayParameters()) {
            updateLayoutForCutout();
        }
        if (edtNotAllowedOnStatusBar()) {
            // See b/482405546: the status bar sometimes uses a light theme, e.g. when the user's
            // wallpaper is light. The expanded dark theme feature inverts colors in light theme
            // view hierarchies so it may incorrectly invert the status bar in this case. To avoid
            // this we directly tell expanded dark theme to ignore this view hierarchy.
            getViewRootImpl().setForceInvertAllowed(false);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        mDisplayCutout = null;
    }

    // Per b/300629388, we let the PhoneStatusBarView detect onConfigurationChanged to
    // updateResources, instead of letting the PhoneStatusBarViewController detect onConfigChanged
    // then notify PhoneStatusBarView.
    @Override
    protected void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        updateResources();

        // May trigger cutout space layout-ing
        if (updateDisplayParameters()) {
            updateLayoutForCutout();
            requestLayout();
        }
    }

    @Override
    public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        if (updateDisplayParameters()) {
            updateLayoutForCutout();
            requestLayout();
        }
        return super.onApplyWindowInsets(insets);
    }

    /**
     * @return boolean indicating if we need to update the cutout location / margins
     */
    private boolean updateDisplayParameters() {
        boolean changed = false;
        int newRotation = RotationUtils.getExactRotation(mContext);
        if (newRotation != mRotationOrientation) {
            changed = true;
            mRotationOrientation = newRotation;
        }

        if (!Objects.equals(getRootWindowInsets().getDisplayCutout(), mDisplayCutout)) {
            changed = true;
            mDisplayCutout = getRootWindowInsets().getDisplayCutout();
        }

        Configuration newConfiguration = mContext.getResources().getConfiguration();
        final Rect newSize = newConfiguration.windowConfiguration.getMaxBounds();
        if (!Objects.equals(newSize, mDisplaySize)) {
            changed = true;
            mDisplaySize = newSize;
        }

        int density = newConfiguration.densityDpi;
        if (density != mDensity) {
            changed = true;
            mDensity = density;
        }
        float fontScale = newConfiguration.fontScale;
        if (fontScale != mFontScale) {
            changed = true;
            mFontScale = fontScale;
        }
        return changed;
    }

    @Override
    public boolean onRequestSendAccessibilityEventInternal(View child, AccessibilityEvent event) {
        if (super.onRequestSendAccessibilityEventInternal(child, event)) {
            // The status bar is very small so augment the view that the user is touching
            // with the content of the status bar a whole. This way an accessibility service
            // may announce the current item as well as the entire content if appropriate.
            AccessibilityEvent record = AccessibilityEvent.obtain();
            onInitializeAccessibilityEvent(record);
            dispatchPopulateAccessibilityEvent(record);
            event.appendRecord(record);
            return true;
        }
        return false;
    }

    @Override
    public boolean dispatchHoverEvent(MotionEvent event) {
        if (mIsStatusBarInteractiveSupplier != null
                && !mIsStatusBarInteractiveSupplier.getAsBoolean()) {
            // Consume the event to prevent any calls to #onHoverEvent on status bar view or its
            // components, essentially making the status bar and its children completely
            // non-interactive.
            return true;
        }
        return super.dispatchHoverEvent(event);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (mIsStatusBarInteractiveSupplier != null
                && !mIsStatusBarInteractiveSupplier.getAsBoolean()) {
            // Consume the event to prevent any calls to #onTouchEvent on status bar view or its
            // components, essentially making the status bar and its children completely
            // non-interactive.
            return true;
        }
        return super.dispatchTouchEvent(event);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        // Touch events outside of the touchable regions are still received by this view. Touch
        // events started within the view should not be handled to allow app handle views behind
        // the status bar to handle the event. ACTION_MOVE and ACTION_UP events outside the
        // touchable region should still be handled so that an open notification shade can be
        // correctly updated and closed.
        if (event.getAction() == MotionEvent.ACTION_DOWN
                && !mTouchableRegion.contains((int) event.getX(), (int) event.getY())) {
            return false;
        }

        if (mStatusBarLongPressGestureDetector != null && !Flags.scrollToTop()) {
            mStatusBarLongPressGestureDetector.handleTouch(event);
        }
        if (mTouchEventHandler == null) {
            if (Flags.scrollToTop()) {
                return false;
            }
            Log.w(
                    TAG,
                    String.format(
                            "onTouch: No touch handler provided; eating gesture at (%d,%d)",
                            (int) event.getX(),
                            (int) event.getY()
                    )
            );
            return true;
        }
        return mTouchEventHandler.onTouchEvent(event);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        return mTouchEventHandler != null
                ? mTouchEventHandler.onInterceptTouchEvent(event)
                : super.onInterceptTouchEvent(event);
    }

    public void updateResources() {
        mCutoutSideNudge = getResources().getDimensionPixelSize(
                R.dimen.display_cutout_margin_consumption);

        updateStatusBarHeight();
    }

    /** Applies live HenshinOS status bar tuning (dual row, height, padding) without reboot. */
    public void applyHenshinTuning(
            @NonNull StatusBarTuning tuning, @NonNull StatusBarStyle style) {
        mHenshinTuning = tuning.clamped();
        mHenshinStyle = style;
        updateStatusBarHeight();
        requestLayout();
    }

    private void updateStatusBarHeight() {
        final int waterfallTopInset =
                mDisplayCutout == null ? 0 : mDisplayCutout.getWaterfallInsets().top;
        ViewGroup.LayoutParams layoutParams = getLayoutParams();
        int baseHeight = SystemBarUtils.getStatusBarHeight(mContext);
        int cutoutTop = mDisplayCutout == null ? 0 : mDisplayCutout.getSafeInsetTop();
        float density = getResources().getDisplayMetrics().density;
        boolean isLandscape = isCurrentLandscape();
        int row1Height = mHenshinTuning.effectiveRow1HeightPx(baseHeight, cutoutTop, density);
        boolean dualActive = mHenshinTuning.isDualBarActive(isLandscape);
        int row2Height = dualActive ? (int) (mHenshinTuning.getDualRow2HeightDp() * density) : 0;
        mStatusBarHeight = row1Height + row2Height;
        if (layoutParams != null) {
            layoutParams.height = mStatusBarHeight - waterfallTopInset;
            setLayoutParams(layoutParams);
        }
        updateSystemIconsContainerHeight();
        updateDualRowLayout(dualActive, row1Height, row2Height);
        updatePaddings();
    }

    private boolean isCurrentLandscape() {
        Rect bounds = getResources().getConfiguration().windowConfiguration.getMaxBounds();
        if (!bounds.isEmpty()) {
            return bounds.width() > bounds.height();
        }
        return getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
    }

    private void updateDualRowLayout(boolean dualActive, int row1Height, int row2Height) {
        View contents = findViewById(R.id.status_bar_contents);
        View centeredArea = findViewById(R.id.centered_area);
        FrameLayout row2 = findViewById(R.id.dual_status_bar_row2);
        ViewGroup row1NotifHost = findViewById(R.id.start_side_notif_and_chip_container);
        View notifArea = findViewById(R.id.notification_icon_area);
        if (contents == null || row2 == null || row1NotifHost == null || notifArea == null) {
            return;
        }

        ViewGroup.LayoutParams contentsLp = contents.getLayoutParams();
        int targetContentsH = dualActive ? row1Height : ViewGroup.LayoutParams.MATCH_PARENT;
        if (contentsLp.height != targetContentsH) {
            contentsLp.height = targetContentsH;
            contents.setLayoutParams(contentsLp);
        }
        if (centeredArea != null) {
            ViewGroup.LayoutParams centerLp = centeredArea.getLayoutParams();
            int targetCenterH = dualActive ? row1Height : ViewGroup.LayoutParams.MATCH_PARENT;
            if (centerLp.height != targetCenterH) {
                centerLp.height = targetCenterH;
                centeredArea.setLayoutParams(centerLp);
            }
        }

        ViewGroup targetParent = dualActive ? row2 : row1NotifHost;
        if (notifArea.getParent() != targetParent) {
            if (notifArea.getParent() instanceof ViewGroup) {
                ((ViewGroup) notifArea.getParent()).removeView(notifArea);
            }
            FrameLayout.LayoutParams notifLp = new FrameLayout.LayoutParams(
                    dualActive ? ViewGroup.LayoutParams.MATCH_PARENT
                            : ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.MATCH_PARENT);
            targetParent.addView(notifArea, notifLp);
        } else if (notifArea.getLayoutParams() != null) {
            int targetNotifW = dualActive ? ViewGroup.LayoutParams.MATCH_PARENT
                    : ViewGroup.LayoutParams.WRAP_CONTENT;
            if (notifArea.getLayoutParams().width != targetNotifW) {
                notifArea.getLayoutParams().width = targetNotifW;
                notifArea.requestLayout();
            }
        }

        ViewGroup.LayoutParams row2Lp = row2.getLayoutParams();
        if (dualActive) {
            if (row2Lp.height != row2Height) {
                row2Lp.height = row2Height;
                row2.setLayoutParams(row2Lp);
            }
            row2.setVisibility(View.VISIBLE);
        } else {
            row2.setVisibility(View.GONE);
        }
    }

    private void updateSystemIconsContainerHeight() {
        View systemIconsContainer = findViewById(R.id.system_icons);
        ViewGroup.LayoutParams layoutParams = systemIconsContainer.getLayoutParams();
        int newSystemIconsHeight =
                getResources().getDimensionPixelSize(R.dimen.status_bar_icon_container_height);
        if (layoutParams.height != newSystemIconsHeight) {
            layoutParams.height = newSystemIconsHeight;
            systemIconsContainer.setLayoutParams(layoutParams);
        }
    }

    private void updatePaddings() {
        float density = getResources().getDisplayMetrics().density;
        int defaultSideStart = getResources().getDimensionPixelSize(
                R.dimen.status_bar_padding_start);
        int defaultSideEnd = getResources().getDimensionPixelSize(
                R.dimen.status_bar_padding_end);
        int sideStart;
        int sideEnd;
        if (mHenshinTuning.getSidePaddingDp() >= 0) {
            sideStart = Math.round(mHenshinTuning.getSidePaddingDp() * density);
            sideEnd = sideStart;
        } else if (mHenshinStyle == StatusBarStyle.Oem) {
            sideStart = defaultSideStart;
            sideEnd = defaultSideEnd;
        } else {
            sideStart = Math.round(mHenshinTuning.effectiveSidePaddingDp(mHenshinStyle) * density);
            sideEnd = sideStart;
        }
        int baseTop = getResources().getDimensionPixelSize(R.dimen.status_bar_padding_top);
        int offsetPx = (int) (mHenshinTuning.getTopPaddingOffsetDp() * density);
        int padTop = offsetPx >= 0 ? baseTop + offsetPx : baseTop;
        int padBottom = offsetPx < 0 ? -offsetPx : 0;

        findViewById(R.id.status_bar_contents).setPaddingRelative(
                sideStart, padTop, sideEnd, padBottom);

        View centeredArea = findViewById(R.id.centered_area);
        if (centeredArea != null) {
            centeredArea.setPaddingRelative(
                    centeredArea.getPaddingStart(), padTop,
                    centeredArea.getPaddingEnd(), padBottom);
        }

        View row2 = findViewById(R.id.dual_status_bar_row2);
        if (row2 != null) {
            row2.setPaddingRelative(sideStart, 0, sideEnd, 0);
        }

        findViewById(R.id.notification_lights_out)
                .setPaddingRelative(0, sideStart, 0, 0);

        findViewById(R.id.system_icons).setPaddingRelative(
                getResources().getDimensionPixelSize(R.dimen.status_bar_icons_padding_start),
                getResources().getDimensionPixelSize(R.dimen.status_bar_icons_padding_top),
                getResources().getDimensionPixelSize(R.dimen.status_bar_icons_padding_end),
                getResources().getDimensionPixelSize(R.dimen.status_bar_icons_padding_bottom)
        );
    }

    private void updateLayoutForCutout() {
        updateStatusBarHeight();
        updateCutoutLocation();
        updateSafeInsets();
    }

    private void updateCutoutLocation() {
        // Not all layouts have a cutout (e.g., Car)
        if (mCutoutSpace == null) {
            return;
        }

        boolean hasCornerCutout;
        if (mHasCornerCutoutFetcher != null) {
            hasCornerCutout = mHasCornerCutoutFetcher.fetchHasCornerCutout();
        } else {
            Log.e(TAG, "mHasCornerCutoutFetcher unexpectedly null");
            hasCornerCutout = true;
        }

        if (mDisplayCutout == null || mDisplayCutout.isEmpty() || hasCornerCutout) {
            mCutoutSpace.setVisibility(View.GONE);
            return;
        }

        mCutoutSpace.setVisibility(View.VISIBLE);
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) mCutoutSpace.getLayoutParams();

        Rect bounds = mDisplayCutout.getBoundingRectTop();

        bounds.left = bounds.left + mCutoutSideNudge;
        bounds.right = bounds.right - mCutoutSideNudge;
        lp.width = bounds.width();
        lp.height = bounds.height();
    }

    private void updateSafeInsets() {
        if (mInsetsFetcher == null) {
            Log.e(TAG, "mInsetsFetcher unexpectedly null");
            return;
        }

        Insets insets = mInsetsFetcher.fetchInsets();
        setPadding(
                insets.left,
                insets.top,
                insets.right,
                getPaddingBottom());

        // Apply negative paddings to centered area layout so that we'll actually be on the center.
        Display display = getDisplay();
        final int winRotation = display != null ? display.getRotation() : Surface.ROTATION_0;
        LayoutParams centeredAreaParams =
                (LayoutParams) findViewById(R.id.centered_area).getLayoutParams();
        centeredAreaParams.leftMargin =
                winRotation == Surface.ROTATION_0 ? -insets.left : 0;
        centeredAreaParams.rightMargin =
                winRotation == Surface.ROTATION_0 ? -insets.right : 0;
    }

    interface HasCornerCutoutFetcher {
        boolean fetchHasCornerCutout();
    }

    interface InsetsFetcher {
        Insets fetchInsets();
    }
}
