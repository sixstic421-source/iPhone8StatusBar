package com.custom.ios8statusbar;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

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

        // 2. Экран блокировки (безопасный визуальный сдвиг без поломки RelativeLayout)
        hookViewInflate(lpparam.classLoader,
                "com.android.systemui.statusbar.phone.KeyguardStatusBarView",
                this::applyKeyguardVisualShift);

        // 3. Открытая шторка (безопасный визуальный сдвиг внутри MotionLayout)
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
                                applyShadeVisualShift((ViewGroup) viewObj);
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
        leftBox.setPadding(28, 0, 0, 0);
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

    private void applyKeyguardVisualShift(ViewGroup keyguardBar) {
        if ("ios8_kg_done".equals(keyguardBar.getTag())) return;
        keyguardBar.setTag("ios8_kg_done");
        Context context = keyguardBar.getContext();

        final View statusIcons = findByName(keyguardBar, context, "statusIcons");
        final View carrierText = findByName(keyguardBar, context, "keyguard_carrier_text");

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
                float targetX = 28f; // отступ от левого края экрана
                if (currentX > 0) {
                    statusIcons.setTranslationX(targetX - currentX);
                }
                return true;
            }
        });
    }

    private void applyShadeVisualShift(ViewGroup header) {
        if ("ios8_qs_done".equals(header.getTag())) return;
        header.setTag("ios8_qs_done");
        Context context = header.getContext();

        final View statusIcons = findByName(header, context, "statusIcons");
        final View dateView = findByName(header, context, "date");
        final View clockView = findByName(header, context, "clock");

        if (statusIcons == null) return;

        header.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                int[] loc = new int[2];
                statusIcons.getLocationOnScreen(loc);
                float currentX = loc[0] - statusIcons.getTranslationX();
                float targetX = 36f; // левый край шторки
                if (currentX > 0) {
                    statusIcons.setTranslationX(targetX - currentX);
                }
                // Сдвигаем дату/часы в шторке вправо от иконок сети, чтобы не наезжали друг на друга
                float shiftRight = statusIcons.getWidth() + 16f;
                if (shiftRight > 16f) {
                    if (clockView != null) clockView.setTranslationX(shiftRight);
                    if (dateView != null) dateView.setTranslationX(shiftRight);
                }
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
