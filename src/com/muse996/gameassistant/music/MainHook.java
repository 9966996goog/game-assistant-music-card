package com.muse996.gameassistant.music;

import android.content.Context;
import android.provider.Settings;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * 游戏助手音频接管白名单扩展。
 *
 * 逆向结论（com.oplus.games v10.13.6，classes7.dex）：
 * - MediaSessionHelper.obtainMediaWhiteNames（混淆名 o()，static ()Ljava/util/List;）
 *   从云控配置 media_controller_config 的 musicPackages 字段读白名单包名列表。
 * - MediaAppControllerUtils（main/c）遍历 active MediaController，
 *   用 whiteNames.contains(controller.getPackageName()) 过滤，名单外直接丢弃。
 * - MusicPlatform 枚举只有 MiGuMusic(cmccwm.mobilemusic)、QQMusic(com.tencent.qqmusic)
 *   两个特殊平台，其余包名走 Normal 平台的通用 MediaControllerImpl，
 *   所以只要进了白名单，就能走通用控制逻辑。
 *
 * 本模块 hook o()，在返回列表里追加用户名单（模块界面自己加包名，
 * 默认番茄 Play 版+红果）。名单通道：界面写系统 Settings.Global
 * 键 muse996_music_packages（逗号分隔），hook 进程读它（读免权限）。
 * v0.04 XSharedPreferences、v0.05 ContentProvider 跨进程读均实测不通，已删。
 * 每次 o() 都现读不缓存；读到的名单和来源记日志（内容变了才记，防刷屏），
 * 在 LSPosed 日志里搜「游戏助手音频接管」可诊断。
 */
public class MainHook implements IXposedHookLoadPackage {

    private static final String TAG = "游戏助手音频接管";
    private static final String TARGET_PACKAGE = "com.oplus.games";
    private static final String HELPER_CLASS =
            "com.oplus.games.musicplayer.main.MediaSessionHelper";

    private String lastLogged;

    /**
     * 读用户名单：Settings.Global。键不存在（界面从没写过）或读失败
     * 回退默认名单；键存在但为空是用户删空了，尊重。
     */
    private List<String> extraPackages() {
        String source;
        List<String> result = new ArrayList<>();
        try {
            Context ctx = anyContext();
            if (ctx == null) {
                source = "默认回退（拿不到 Context）";
                result = defaults();
            } else {
                String raw = Settings.Global.getString(
                        ctx.getContentResolver(), Prefs.SETTINGS_KEY);
                if (raw == null) {
                    source = "默认回退（Settings 里没名单）";
                    result = defaults();
                } else {
                    source = "Settings";
                    for (String part : raw.split(",")) {
                        String pkg = part.trim();
                        if (!pkg.isEmpty()) result.add(pkg);
                    }
                }
            }
        } catch (Throwable t) {
            source = "默认回退（读 Settings 失败 " + t + "）";
            result = defaults();
        }
        String line = TAG + ": 名单来源=" + source + " 名单=" + result;
        if (!line.equals(lastLogged)) {
            lastLogged = line;
            XposedBridge.log(line);
        }
        return result;
    }

    /** 先拿 Application，拿不到用 system context 兜底。 */
    private Context anyContext() {
        try {
            Class<?> activityThread = Class.forName("android.app.ActivityThread");
            Object app = activityThread.getMethod("currentApplication").invoke(null);
            if (app instanceof Context) return (Context) app;
            Object thread = activityThread.getMethod("currentActivityThread").invoke(null);
            if (thread != null) {
                Method m = thread.getClass().getMethod("getSystemContext");
                Object ctx = m.invoke(thread);
                if (ctx instanceof Context) return (Context) ctx;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private List<String> defaults() {
        List<String> out = new ArrayList<>();
        for (String pkg : Prefs.DEFAULTS) out.add(pkg);
        return out;
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!TARGET_PACKAGE.equals(lpparam.packageName)) {
            return;
        }
        try {
            Class<?> helper = XposedHelpers.findClass(HELPER_CLASS, lpparam.classLoader);
            XposedHelpers.findAndHookMethod(helper, "o", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Object result = param.getResult();
                        List<String> merged = new ArrayList<>();
                        if (result instanceof List) {
                            for (Object item : (List<?>) result) {
                                if (item instanceof String) {
                                    merged.add((String) item);
                                }
                            }
                        }
                        for (String pkg : extraPackages()) {
                            if (!merged.contains(pkg)) {
                                merged.add(pkg);
                            }
                        }
                        param.setResult(merged);
                    } catch (Throwable t) {
                        XposedBridge.log(TAG + ": 合并白名单失败 " + t);
                    }
                }
            });
            XposedBridge.log(TAG + ": 已 hook MediaSessionHelper.o() 白名单");
        } catch (Throwable t) {
            // 游戏助手更新后混淆名可能变化，找不到就只记日志，不让游戏助手崩。
            XposedBridge.log(TAG + ": hook 失败（游戏助手版本可能已更新）" + t);
        }
    }
}
