

package fun.fpa.utils;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.Build;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Layout and display utility methods.
 */
public class LayoutUtils {
    /**
     * Convert density-independent pixels to pixels.
     */
    public static int dip2px(Context context,float dip) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP,dip,context.getResources().getDisplayMetrics());
    }

    /**
     * Convert scale-independent pixels to pixels.
     */
    public static float sp2px(Context context,int sp) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,sp,context.getResources().getDisplayMetrics());
    }
    /**
     * Convert density-independent units to scale-independent units.
     */
    public static int dip2sp(Context context, float dpValue) {
        final float scale = context.getResources().getDisplayMetrics().density /
                context.getResources().getDisplayMetrics().scaledDensity;
        return (int) (dpValue * scale + 0.5f);
    }

    /**
     * Get screen width.
     */
    public static int getScreenWidth(Context context) {
        return context.getResources().getDisplayMetrics().widthPixels;
    }

    /**
     * Get screen height.
     */
    public static int getScreenHeight(Context context) {
        return context.getResources().getDisplayMetrics().heightPixels;
    }
    /**
     * Get screen height using the window helper.
     */
    public static int getScreenHeightW(Window window) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Rect rect = window.getWindowManager().getCurrentWindowMetrics().getBounds();
            return rect.height();
        }else {
            Point point = new Point();
            window.getWindowManager().getDefaultDisplay().getSize(point);
            return point.y;
        }
    }
    /**
     * Find a parent view by class.
     */
    public static View findParentViewByClass(View root, Class<?> clz) {
        if (root == null || clz == null) return null;
        if (clz.isInstance(root)) {
            return root;
        }

        if (root.getParent() instanceof ViewGroup v) {
            return findParentViewByClass(v, clz);
        }
        return null;
    }
    /**
     * Find a view by class.
     */
    public static View findViewByClass(View root, Class<?> clz, AtomicInteger skip) {
        if (root == null || clz == null) return null;
        if (clz.isInstance(root)) {
            if (skip.get() > 0){
                skip.decrementAndGet();
            }else {
                return root;
            }

        }
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                View result = findViewByClass(child, clz, skip);
                if (result != null) {
                    return result;
                }
            }
        }
        return null;
    }
    /**
     * Check whether the view is on screen.
     */
    public static boolean isInScreen(View v) {
        Rect rect = new Rect();
        boolean visibleRect = v.getGlobalVisibleRect(rect);

        if (visibleRect) {
            Point point = new Point();
            Context baseContext = v.getContext();
            if (!(baseContext instanceof Activity) && (baseContext instanceof ContextWrapper)) {
                baseContext = ((ContextWrapper)baseContext).getBaseContext();
            }


            if (baseContext instanceof Activity) {
                ((Activity) baseContext).getWindowManager().getDefaultDisplay().getSize(point);

                return rect.top >= 0 && (rect.top - 100) <= point.y && rect.left >= 0 && rect.left <= point.x;
            }
        }
        return false;
    }
}
