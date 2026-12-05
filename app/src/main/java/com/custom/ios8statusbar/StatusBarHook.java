package com.custom.ios8statusbar;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class StatusBarHook implements IXposedHookLoadPackage {

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) throws Throwable {
        if (!lpparam.packageName.equals("com.android.systemui")) return;

        // 1. Основной статус-бар (рабочий стол / приложения)
        hookViewInflate(lpparam.classLoader,
                "com.android.systemui.statusbar.phone.PhoneStatusBarView",
                this::applyMainStatusBar);

        // 2. Экран блокировки (сеть/Wi-Fi слева + замок по центру статус-бара)
        hookViewInflate(lpparam.classLoader,
                "com.android.systemui.statusbar.phone.KeyguardStatusBarView",
                this::applyKeyguardStatusBar);

        // 3. Полное скрытие нижнего замка на экране блокировки
        hookBottomLockIcon(lpparam.classLoader);

        // 4. Открытая и компактная шторка: дата слева, часы строго по центру без увеличения
        hookShadeHeader(lpparam.classLoader);
    }

    private interface ViewAction {
        void run(ViewGroup root);
    }

    private void hookViewInflate(ClassLoader classLoader, String className, ViewAction action) {
        try {
            Class<?> clazz = XposedHelpers.findClass(className, classLoader);
            XposedBridge.hookAllMethods(clazz, "onFinishInflate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                    try {
                        if (param.thisObject instanceof ViewGroup) {
                            action.run((ViewGroup) param.thisObject);
                        }
                    } catch (Throwable inner) {
                        XposedBridge.log("iOS8StatusBar [Ошибка " + className + "]: " + inner);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("iOS8StatusBar [Класс не найден " + className + "]: " + t.getMessage());
        }
    }

    private void hookBottomLockIcon(ClassLoader classLoader) {
        String[] lockViewClasses = {
                "com.android.keyguard.LockIconView",
                "com.android.systemui.keyguard.ui.view.DeviceEntryIconView"
        };
        for (String clsName : lockViewClasses) {
            try {
                Class<?> clazz = XposedHelpers.findClass(clsName, classLoader);
                XposedBridge.hookAllMethods(clazz, "onAttachedToWindow", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.thisObject instanceof View) {
                            hideLockForever((View) param.thisObject);
                        }
                    }
                });
                XposedBridge.hookAllMethods(clazz, "onFinishInflate", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.thisObject instanceof View) {
                            hideLockForever((View) param.thisObject);
                        }
                    }
                });
            } catch (Throwable ignored) {
            }
        }
    }

    private void hideLockForever(final View v) {
        v.setVisibility(View.GONE);
        v.setAlpha(0f);
        v.setScaleX(0f);
        v.setScaleY(0f);
        v.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                if (v.getVisibility() != View.GONE) v.setVisibility(View.GONE);
                if (v.getAlpha() != 0f) v.setAlpha(0f);
                if (v.getScaleX() != 0f) v.setScaleX(0f);
                if (v.getScaleY() != 0f) v.setScaleY(0f);
                return true;
            }
        });
    }

    private void hookShadeHeader(ClassLoader classLoader) {
        String[] candidates = {
                "com.android.systemui.shade.ShadeHeaderController",
                "com.android.systemui.shade.LargeScreenShadeHeaderController"
        };
        for (String className : candidates) {
            try {
                Class<?> clazz = XposedHelpers.findClass(className, classLoader);
                XposedBridge.hookAllMethods(clazz, "onViewAttached", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                        try {
                            Object viewObj = findFieldRecursive(param.thisObject, "mView");
                            if (viewObj instanceof ViewGroup) {
                                applyShadeClockCenter((ViewGroup) viewObj);
                            }
                        } catch (Throwable inner) {
                            XposedBridge.log("iOS8StatusBar [Ошибка ShadeHeader]: " + inner);
                        }
                    }
                });
                return;
            } catch (Throwable ignored) {
            }
        }
    }

    private Object findFieldRecursive(Object target, String fieldName) throws Exception {
        Class<?> current = target.getClass();
        while (current != null) {
            try {
                java.lang.reflect.Field f = current.getDeclaredField(fieldName);
                f.setAccessible(true);
                return f.get(target);
            } catch (NoSuchFieldException e) {
                current = current.getSuperclass();
            }
        }
        return null;
    }

    private int dpToPx(Context context, float dp) {
        return Math.round(dp * context.getResources().getDisplayMetrics().density);
    }

    private void applyMainStatusBar(ViewGroup statusBar) {
        if (statusBar.findViewWithTag("ios8_main") != null) return;
        Context context = statusBar.getContext();

        View clock = findByName(statusBar, context, "clock");
        View statusIcons = findByName(statusBar, context, "statusIcons");
        View notifArea = findByName(statusBar, context, "notification_icon_area");

        if (clock == null || statusIcons == null) return;
        if (notifArea != null) notifArea.setVisibility(View.GONE);

        removeFromParent(clock);
        removeFromParent(statusIcons);

        FrameLayout overlay = new FrameLayout(context);
        overlay.setTag("ios8_main");

        LinearLayout leftBox = new LinearLayout(context);
        leftBox.setOrientation(LinearLayout.HORIZONTAL);
        leftBox.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        leftBox.setPadding(dpToPx(context, 10), 0, 0, 0);
        leftBox.addView(statusIcons);

        FrameLayout centerBox = new FrameLayout(context);
        centerBox.addView(clock, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        overlay.addView(leftBox, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START));
        overlay.addView(centerBox, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));

        statusBar.addView(overlay, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void applyKeyguardStatusBar(ViewGroup keyguardBar) {
        if ("ios8_kg_done".equals(keyguardBar.getTag())) return;
        keyguardBar.setTag("ios8_kg_done");
        final Context context = keyguardBar.getContext();

        final View statusIcons = findByName(keyguardBar, context, "statusIcons");
        final View carrierText = findByName(keyguardBar, context, "keyguard_carrier_text");

        ImageView topLock = new ImageView(context);
        int lockResId = context.getResources().getIdentifier("ic_lock_lock", "drawable", "android");
        if (lockResId != 0) {
            Drawable d = context.getDrawable(lockResId);
            if (d != null) {
                d = d.mutate();
                d.setTint(Color.WHITE);
                topLock.setImageDrawable(d);
            }
        }
        int iconSize = dpToPx(context, 14);
        FrameLayout centerLockHolder = new FrameLayout(context);
        centerLockHolder.addView(topLock, new FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER));
        keyguardBar.addView(centerLockHolder, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if (statusIcons == null) return;

        keyguardBar.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                if (carrierText != null && carrierText.getVisibility() != View.GONE) {
                    carrierText.setVisibility(View.GONE);
                }
                int[] loc = new int[2];
                statusIcons.getLocationOnScreen(loc);
                float currentX = loc[0] - statusIcons.getTranslationX();
                float targetX = dpToPx(context, 10);
                if (currentX > 0) {
statusIcons.setTranslationX(targetX - currentX);
}
return true;
}
});
}
private void applyShadeClockCenter(final ViewGroup header) {
if ("ios8_qs_done".equals(header.getTag())) return;
header.setTag("ios8_qs_done");
final Context context = header.getContext();
final View clockView = findByName(header, context, "clock");
final View dateView = findByName(header, context, "date");
final View carrierGroup = findByName(header, context, "carrier_group");
final View systemIcons = findByName(header, context, "shade_header_system_icons");
final float fixedClockPx = (clockView instanceof TextView)
? ((TextView) clockView).getTextSize()
: dpToPx(context, 14);
final Runnable updateLayout = new Runnable() {
@Override
public void run() {
int screenWidth = context.getResources().getDisplayMetrics().widthPixels;
// 1. Дата строго слева (16dp) в компактной и раскрытой шторке
if (dateView != null && dateView.getWidth() > 0) {
if (dateView.getVisibility() == View.GONE) {
dateView.setVisibility(View.VISIBLE);
}
int[] dateLoc = new int[2];
dateView.getLocationOnScreen(dateLoc);
float rawDateLeftX = dateLoc[0] - dateView.getTranslationX();
float leftMarginPx = dpToPx(context, 16);
dateView.setTranslationX(leftMarginPx - rawDateLeftX);
}
// 2. Блокируем любое увеличение шрифта или масштаба часов
if (clockView instanceof TextView) {
TextView clockTv = (TextView) clockView;
float targetPx = (dateView instanceof TextView && ((TextView) dateView).getTextSize() > 0f)
? ((TextView) dateView).getTextSize()
: fixedClockPx;
if (Math.abs(clockTv.getTextSize() - targetPx) > 0.2f) {
clockTv.setTextSize(TypedValue.COMPLEX_UNIT_PX, targetPx);
}
}
if (clockView != null && clockView.getWidth() > 0) {
clockView.setPivotX(0f);
clockView.setPivotY(0f);
if (clockView.getScaleX() != 1.0f) clockView.setScaleX(1.0f);
if (clockView.getScaleY() != 1.0f) clockView.setScaleY(1.0f);
float syncAlpha = header.getAlpha();
if (systemIcons != null && systemIcons.getAlpha() < syncAlpha) {
syncAlpha = systemIcons.getAlpha();
}
if (dateView != null && dateView.getAlpha() < syncAlpha) {
syncAlpha = dateView.getAlpha();
}
clockView.setAlpha(syncAlpha);
int[] clockLoc = new int[2];
clockView.getLocationOnScreen(clockLoc);
float rawLeftX = clockLoc[0] - clockView.getTranslationX();
float centerTargetX = (screenWidth - clockView.getWidth()) / 2f;
clockView.setTranslationX(centerTargetX - rawLeftX);
View refView = (dateView != null && dateView.getHeight() > 0) ? dateView : carrierGroup;
if (refView != null && refView.getHeight() > 0) {
int[] refLoc = new int[2];
refView.getLocationOnScreen(refLoc);
float rawTopY = clockLoc[1] - clockView.getTranslationY();
float targetCenterY = refLoc[1] + (refView.getHeight() - clockView.getHeight()) / 2f;
clockView.setTranslationY(targetCenterY - rawTopY);
}
}
}
};
if (clockView != null) {
clockView.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> updateLayout.run());
}
header.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
@Override
public boolean onPreDraw() {
updateLayout.run();
return true;
}
});
}
private View findByName(View root, Context context, String name) {
int id = context.getResources().getIdentifier(name, "id", "com.android.systemui");
return id != 0 ? root.findViewById(id) : null;
}
private void removeFromParent(View view) {
if (view != null && view.getParent() instanceof ViewGroup) {
((ViewGroup) view.getParent()).removeView(view);
}
}
}
