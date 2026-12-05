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
                    ViewGroup statusBar = (ViewGroup) param.thisObject;
                    Context context = statusBar.getContext();

                    int clockId = context.getResources().getIdentifier("clock", "id", "com.android.systemui");
                    int statusIconsId = context.getResources().getIdentifier("statusIcons", "id", "com.android.systemui");
                    int batteryId = context.getResources().getIdentifier("battery", "id", "com.android.systemui");

                    View clock = statusBar.findViewById(clockId);
                    View statusIcons = statusBar.findViewById(statusIconsId);
                    View battery = statusBar.findViewById(batteryId);

                    if (clock == null || statusIcons == null || battery == null) {
                        XposedBridge.log("iOS8StatusBar: Не удалось найти один из элементов");
                        return;
                    }

                    removeFromParent(clock);
                    removeFromParent(statusIcons);
                    removeFromParent(battery);

                    FrameLayout centerContainer = new FrameLayout(context);
                    FrameLayout.LayoutParams centerParams = new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                    );
                    centerParams.gravity = Gravity.CENTER;
                    centerContainer.addView(clock, centerParams);

                    LinearLayout leftContainer = new LinearLayout(context);
                    leftContainer.setOrientation(LinearLayout.HORIZONTAL);
                    leftContainer.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
                    leftContainer.setPadding(24, 0, 0, 0);
                    leftContainer.addView(statusIcons);

                    LinearLayout rightContainer = new LinearLayout(context);
                    rightContainer.setOrientation(LinearLayout.HORIZONTAL);
                    rightContainer.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
                    rightContainer.setPadding(0, 0, 24, 0);
                    rightContainer.addView(battery);

                    if (statusBar instanceof FrameLayout) {
                        FrameLayout.LayoutParams leftLp = new FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START);
                        FrameLayout.LayoutParams centerLp = new FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER);
                        FrameLayout.LayoutParams rightLp = new FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END);

                        statusBar.addView(leftContainer, leftLp);
                        statusBar.addView(centerContainer, centerLp);
                        statusBar.addView(rightContainer, rightLp);
                    }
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

