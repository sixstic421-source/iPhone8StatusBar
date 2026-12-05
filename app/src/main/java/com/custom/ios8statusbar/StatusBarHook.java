package com.custom.ios8statusbar;

import android.content.Context;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.List;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class StatusBarHook implements IXposedHookLoadPackage {

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) throws Throwable {
        if (!lpparam.packageName.equals("com.android.systemui")) return;

        XposedBridge.log("iOS8StatusBar: Модуль загружен в SystemUI");

        // 1. Современный способ (Android 13-16 / LineageOS 21-24)
        try {
            Class<?> fragmentClass = XposedHelpers.findClass(
                    "com.android.systemui.statusbar.phone.fragment.CollapsedStatusBarFragment",
                    lpparam.classLoader
            );
            XposedBridge.hookAllMethods(fragmentClass, "onViewCreated", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                    if (param.args.length > 0 && param.args[0] instanceof ViewGroup) {
                        rearrangeStatusBar((ViewGroup) param.args[0], "CollapsedStatusBarFragment");
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("iOS8StatusBar: CollapsedStatusBarFragment не найден: " + t.getMessage());
        }

        // 2. Классический способ (запасной)
        try {
            Class<?> phoneStatusBarViewClass = XposedHelpers.findClass(
                    "com.android.systemui.statusbar.phone.PhoneStatusBarView",
                    lpparam.classLoader
            );
            XposedBridge.hookAllMethods(phoneStatusBarViewClass, "onFinishInflate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                    if (param.thisObject instanceof ViewGroup) {
                        rearrangeStatusBar((ViewGroup) param.thisObject, "PhoneStatusBarView");
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("iOS8StatusBar: PhoneStatusBarView не найден: " + t.getMessage());
        }
    }

    private void rearrangeStatusBar(ViewGroup root, String source) {
        if (root.findViewWithTag("ios8_applied") != null) return;

        Context context = root.getContext();

        // Ищем элементы по всем возможным ID в AOSP / LineageOS
        View clock = findViewByNames(root, context, "clock", "status_bar_clock", "left_clock", "center_clock");
        View statusIcons = findViewByNames(root, context, "statusIcons", "status_icon_area", "system_icon_area");
        View battery = findViewByNames(root, context, "battery", "battery_meter_view", "battery_container");
        View notifArea = findViewByNames(root, context, "notification_icon_area", "notificationIcons");

        if (clock == null || statusIcons == null || battery == null) {
            XposedBridge.log("iOS8StatusBar [" + source + "]: Не найдены элементы -> clock=" + (clock != null)
                    + ", statusIcons=" + (statusIcons != null) + ", battery=" + (battery != null));
            dumpViewTree(root, "");
            return;
        }

        // Скрываем иконки уведомлений слева, чтобы они не накладывались на Wi-Fi и сеть (как на iPhone 8)
        if (notifArea != null) {
            notifArea.setVisibility(View.GONE);
        }

        removeFromParent(clock);
        removeFromParent(statusIcons);
        removeFromParent(battery);

        // Создаем общий слой поверх статус-бара
        FrameLayout overlay = new FrameLayout(context);
        overlay.setTag("ios8_applied");

        // Левый блок: сеть и Wi-Fi
        LinearLayout leftBox = new LinearLayout(context);
        leftBox.setOrientation(LinearLayout.HORIZONTAL);
        leftBox.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        leftBox.setPadding(24, 0, 0, 0);
        leftBox.addView(statusIcons);

        // Центральный блок: часы
        FrameLayout centerBox = new FrameLayout(context);
        FrameLayout.LayoutParams clockLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        centerBox.addView(clock, clockLp);

        // Правый блок: батарея
        LinearLayout rightBox = new LinearLayout(context);
        rightBox.setOrientation(LinearLayout.HORIZONTAL);
        rightBox.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        rightBox.setPadding(0, 0, 24, 0);
        rightBox.addView(battery);

        overlay.addView(leftBox, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START));
        overlay.addView(centerBox, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
        overlay.addView(rightBox, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END));

        root.addView(overlay, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        XposedBridge.log("iOS8StatusBar [" + source + "]: УСПЕШНО ПРИМЕНЕНО!");
    }

    private View findViewByNames(View root, Context context, String... names) {
        for (String name : names) {
            int id = context.getResources().getIdentifier(name, "id", "com.android.systemui");
            if (id != 0) {
                View v = root.findViewById(id);
                if (v != null) return v;
            }
        }
        return null;
    }

    private void removeFromParent(View view) {
        if (view != null && view.getParent() instanceof ViewGroup) {
            ((ViewGroup) view.getParent()).removeView(view);
        }
    }

    private void dumpViewTree(View view, String indent) {
        String idName = "no-id";
        if (view.getId() != View.NO_ID) {
            try {
                idName = view.getResources().getResourceEntryName(view.getId());
            } catch (Exception ignored) {}
        }
        XposedBridge.log("iOS8Tree: " + indent + view.getClass().getSimpleName() + " (id=" + idName + ")");
        if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            for (int i = 0; i < vg.getChildCount(); i++) {
                dumpViewTree(vg.getChildAt(i), indent + "  ");
            }
        }
    }
}
