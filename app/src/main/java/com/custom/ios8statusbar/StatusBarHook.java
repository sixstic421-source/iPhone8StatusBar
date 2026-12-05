package com.custom.ios8statusbar;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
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

        // 1. Основной статус-бар (рабочий стол и приложения) — проверенный вариант
        hookViewInflate(lpparam.classLoader,
                "com.android.systemui.statusbar.phone.PhoneStatusBarView",
                this::applyMainStatusBar);

        // 2. Экран блокировки (безопасное наложение без поломки ConstraintLayout)
        hookViewInflate(lpparam.classLoader,
                "com.android.systemui.statusbar.phone.KeyguardStatusBarView",
                this::applyKeyguardSafe);

        // 3. Верхняя полоска в открытой шторке
        hookViewInflate(lpparam.classLoader,
                "com.android.systemui.qs.QuickStatusBarHeader",
                this::applyQsSafe);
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
                        XposedBridge.log("iOS8StatusBar [Ошибка внутри " + className + "]: " + inner);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("iOS8StatusBar [Класс не найден " + className + "]: " + t.getMessage());
        }
    }

    // 1. Основной экран: Сеть/Wi-Fi слева, Часы по центру, Батарея справа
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

    // 2. Экран блокировки: выравниваем сеть/Wi-Fi слева без поломки ConstraintLayout
    private void applyKeyguardSafe(ViewGroup keyguardBar) {
        if (keyguardBar.findViewWithTag("ios8_kg") != null) return;
        Context context = keyguardBar.getContext();

        View statusIcons = findByName(keyguardBar, context, "statusIcons");
        View carrierText = findByName(keyguardBar, context, "keyguard_carrier_text");

        if (statusIcons == null) {
            XposedBridge.log("iOS8StatusBar [Keyguard]: statusIcons не найден");
            return;
        }

        // Если оператор (lifecell) лежит в обычном LinearLayout или FrameLayout, просто ставим иконки перед ним
        if (carrierText != null && carrierText.getParent() instanceof LinearLayout) {
            LinearLayout parent = (LinearLayout) carrierText.getParent();
            removeFromParent(statusIcons);
            int idx = parent.indexOfChild(carrierText);
            statusIcons.setPadding(0, 0, 12, 0);
            parent.addView(statusIcons, Math.max(0, idx), new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            parent.setTag("ios8_kg");
            XposedBridge.log("iOS8StatusBar [Keyguard]: Успешно вставлено перед оператором");
        } else {
            XposedBridge.log("iOS8StatusBar [Keyguard]: Родитель оператора не LinearLayout ("
                    + (carrierText != null && carrierText.getParent() != null ? carrierText.getParent().getClass().getSimpleName() : "null") + ")");
        }
    }

    // 3. Открытая шторка: безопасная проверка LinearLayout
    private void applyQsSafe(ViewGroup qsHeader) {
        if (qsHeader.findViewWithTag("ios8_qs") != null) return;
        Context context = qsHeader.getContext();

        View statusIcons = findByName(qsHeader, context, "statusIcons");
        View dateView = findByName(qsHeader, context, "date");

        if (statusIcons == null) {
            XposedBridge.log("iOS8StatusBar [QS]: statusIcons не найден в QuickStatusBarHeader");
            return;
        }

        if (dateView != null && dateView.getParent() instanceof LinearLayout) {
            LinearLayout parent = (LinearLayout) dateView.getParent();
            removeFromParent(statusIcons);
            statusIcons.setPadding(16, 0, 0, 0);
            parent.addView(statusIcons, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            parent.setTag("ios8_qs");
            XposedBridge.log("iOS8StatusBar [QS]: Успешно вставлено в шторку");
        } else {
            XposedBridge.log("iOS8StatusBar [QS]: Родитель даты не LinearLayout");
        }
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
