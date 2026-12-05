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

        // 2. Экран блокировки
        hookViewInflate(lpparam.classLoader,
                "com.android.systemui.statusbar.phone.KeyguardStatusBarView",
                this::applyKeyguardVisualShift);

        // 3. Открытая шторка (Android 13-16)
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

    private void applyKeyguardVisualShift(ViewGroup keyguardBar) {
        if ("ios8_kg_done".equals(keyguardBar.getTag())) return;
        keyguardBar.setTag("ios8_kg_done");
        final Context context = keyguardBar.getContext();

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
                float targetX = dpToPx(context, 10);
                if (currentX > 0) {
                    statusIcons.setTranslationX(targetX - currentX);
                }
                return true;
            }
        });
    }

    private void applyShadeVisualShift(final ViewGroup header) {
        if ("ios8_qs_done".equals(header.getTag())) return;
        header.setTag("ios8_qs_done");
        final Context context = header.getContext();

        final View statusIcons = findByName(header, context, "statusIcons");
        final View dateView = findByName(header, context, "date");
        final View clockView = findByName(header, context, "clock");
        final View carrierGroup = findByName(header, context, "carrier_group");

        header.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                int screenWidth = context.getResources().getDisplayMetrics().widthPixels;

                // 1. Скрываем дату и оператора в шторке, чтобы оставить только часы по центру
                if (dateView != null && dateView.getVisibility() != View.GONE) {
                    dateView.setVisibility(View.GONE);
                }
                if (carrierGroup != null && carrierGroup.getVisibility() != View.GONE) {
                    carrierGroup.setVisibility(View.GONE);
                }

                // 2. Ставим часы строго по центру экрана
                if (clockView != null && clockView.getWidth() > 0) {
                    int[] clockLoc = new int[2];
                    clockView.getLocationOnScreen(clockLoc);
                    float rawClockX = clockLoc[0] - clockView.getTranslationX();
                    float centerTargetX = (screenWidth - clockView.getWidth()) / 2f;
                    clockView.setTranslationX(centerTargetX - rawClockX);
                }

                // 3. Ставим иконки сети и Wi-Fi в левый угол (только если они ещё не уехали за экран)
                if (statusIcons != null && statusIcons.getWidth() > 0) {
                    int[] iconLoc = new int[2];
                    statusIcons.getLocationOnScreen(iconLoc);
                    float rawIconX = iconLoc[0] - statusIcons.getTranslationX();
                    float leftTargetX = dpToPx(context, 14);
                    if (rawIconX > leftTargetX) {
                        statusIcons.setTranslationX(leftTargetX - rawIconX);
                    }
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
