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

        try {
            Class<?> phoneStatusBarViewClass = XposedHelpers.findClass(
                    "com.android.systemui.statusbar.phone.PhoneStatusBarView",
                    lpparam.classLoader
            );

            XposedBridge.hookAllMethods(phoneStatusBarViewClass, "onFinishInflate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                    if (!(param.thisObject instanceof ViewGroup)) return;
                    ViewGroup statusBar = (ViewGroup) param.thisObject;
                    if (statusBar.findViewWithTag("ios8_applied") != null) return;

                    Context context = statusBar.getContext();

                    int clockId = context.getResources().getIdentifier("clock", "id", "com.android.systemui");
                    int statusIconsId = context.getResources().getIdentifier("statusIcons", "id", "com.android.systemui");
                    int notifAreaId = context.getResources().getIdentifier("notification_icon_area", "id", "com.android.systemui");

                    View clock = statusBar.findViewById(clockId);
                    View statusIcons = statusBar.findViewById(statusIconsId);
                    View notifArea = statusBar.findViewById(notifAreaId);

                    if (clock == null || statusIcons == null) {
                        XposedBridge.log("iOS8StatusBar: Не найдены clock или statusIcons");
                        return;
                    }

                    // Скрываем иконки уведомлений слева, чтобы освободить место для сети и Wi-Fi
                    if (notifArea != null) {
                        notifArea.setVisibility(View.GONE);
                    }

                    // Вытаскиваем часы и иконки сети/Wi-Fi из стандартных контейнеров (батарея остаётся справа)
                    removeFromParent(clock);
                    removeFromParent(statusIcons);

                    // Накладываем слой с левым блоком (сеть/Wi-Fi) и центральным (часы)
                    FrameLayout overlay = new FrameLayout(context);
                    overlay.setTag("ios8_applied");

                    LinearLayout leftBox = new LinearLayout(context);
                    leftBox.setOrientation(LinearLayout.HORIZONTAL);
                    leftBox.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
                    leftBox.setPadding(28, 0, 0, 0);
                    leftBox.addView(statusIcons);

                    FrameLayout centerBox = new FrameLayout(context);
                    FrameLayout.LayoutParams clockLp = new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            Gravity.CENTER
                    );
                    centerBox.addView(clock, clockLp);

                    overlay.addView(leftBox, new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            Gravity.START
                    ));
                    overlay.addView(centerBox, new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            Gravity.CENTER
                    ));

                    statusBar.addView(overlay, new ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                    ));

                    XposedBridge.log("iOS8StatusBar: УСПЕШНО ПРИМЕНЕНО!");
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
    }

    private void removeFromParent(View view) {
        if (view != null && view.getParent() instanceof ViewGroup) {
            ((ViewGroup) view.getParent()).removeView(view);
        }
    }
}
