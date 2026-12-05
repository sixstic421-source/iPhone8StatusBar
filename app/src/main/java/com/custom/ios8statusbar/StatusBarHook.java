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

        // 1. Основной статус-бар (рабочий стол и приложения)
        hookViewInflate(lpparam.classLoader,
                "com.android.systemui.statusbar.phone.PhoneStatusBarView",
                this::applyMainStatusBar);

        // 2. Статус-бар на экране блокировки (Lockscreen)
        hookViewInflate(lpparam.classLoader,
                "com.android.systemui.statusbar.phone.KeyguardStatusBarView",
                this::applyKeyguardStatusBar);

        // 3. Верхняя полоска в открытой шторке (Quick Settings Header)
        hookViewInflate(lpparam.classLoader,
                "com.android.systemui.qs.QuickStatusBarHeader",
                this::applyQsHeader);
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
                    if (param.thisObject instanceof ViewGroup) {
                        action.run((ViewGroup) param.thisObject);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("iOS8StatusBar: Не удалось зацепить " + className + ": " + t.getMessage());
        }
    }

    // 1. Основной экран: Сеть/Wi-Fi слева, Часы по центру, Батарея справа
    private void applyMainStatusBar(ViewGroup statusBar) {
        if (statusBar.findViewWithTag("ios8_main_applied") != null) return;
        Context context = statusBar.getContext();

        View clock = findByName(statusBar, context, "clock");
        View statusIcons = findByName(statusBar, context, "statusIcons");
        View notifArea = findByName(statusBar, context, "notification_icon_area");

        if (clock == null || statusIcons == null) return;
        if (notifArea != null) notifArea.setVisibility(View.GONE);

        removeFromParent(clock);
        removeFromParent(statusIcons);

        FrameLayout overlay = new FrameLayout(context);
        overlay.setTag("ios8_main_applied");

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

    // 2. Экран блокировки: Сеть + имя оператора (lifecell) + Wi-Fi слева, Батарея справа
    private void applyKeyguardStatusBar(ViewGroup keyguardBar) {
        if (keyguardBar.findViewWithTag("ios8_kg_applied") != null) return;
        Context context = keyguardBar.getContext();

        View statusIcons = findByName(keyguardBar, context, "statusIcons");
        View carrierText = findByName(keyguardBar, context, "keyguard_carrier_text");

        if (statusIcons == null) {
            XposedBridge.log("iOS8StatusBar [Keyguard]: statusIcons не найден");
            return;
        }

        removeFromParent(statusIcons);

        // Если нашли текст оператора (lifecell), ставим сеть и Wi-Fi рядом с ним в его же левый контейнер
        if (carrierText != null && carrierText.getParent() instanceof ViewGroup) {
            ViewGroup parent = (ViewGroup) carrierText.getParent();
            int index = parent.indexOfChild(carrierText);
            if (carrierText instanceof android.widget.TextView) {
                ((android.widget.TextView) carrierText).setPadding(12, 0, 12, 0);
            }
            parent.addView(statusIcons, index);
            parent.setTag("ios8_kg_applied");
            XposedBridge.log("iOS8StatusBar [Keyguard]: Применено рядом с оператором!");
        } else {
            // Запасной вариант — прижать к левому краю
            LinearLayout leftBox = new LinearLayout(context);
            leftBox.setTag("ios8_kg_applied");
            leftBox.setOrientation(LinearLayout.HORIZONTAL);
            leftBox.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            leftBox.setPadding(28, 0, 0, 0);
            leftBox.addView(statusIcons);
            keyguardBar.addView(leftBox, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
    }

    // 3. Открытая шторка: переносим статус-иконки влево, чтобы не дублировались справа
    private void applyQsHeader(ViewGroup qsHeader) {
        if (qsHeader.findViewWithTag("ios8_qs_applied") != null) return;
        Context context = qsHeader.getContext();

        View statusIcons = findByName(qsHeader, context, "statusIcons");
        View dateView = findByName(qsHeader, context, "date");

        if (statusIcons == null) {
            XposedBridge.log("iOS8StatusBar [QS]: statusIcons не найден в QuickStatusBarHeader");
            return;
        }

        removeFromParent(statusIcons);

        if (dateView != null && dateView.getParent() instanceof ViewGroup) {
            ViewGroup parent = (ViewGroup) dateView.getParent();
            statusIcons.setPadding(16, 0, 0, 0);
            parent.addView(statusIcons);
            parent.setTag("ios8_qs_applied");
            XposedBridge.log("iOS8StatusBar [QS]: Применено в шторке!");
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
