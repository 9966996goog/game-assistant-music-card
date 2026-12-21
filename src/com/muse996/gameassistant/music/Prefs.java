package com.muse996.gameassistant.music;

/**
 * 名单存储约定：UI 存 SharedPreferences 显示，同时写一份到系统
 * Settings.Global（键 muse996_music_packages，逗号分隔），
 * hook 进程读 Settings.Global。v0.04 XSharedPreferences、v0.05
 * ContentProvider 跨进程读均实测不通，已删。
 */
final class Prefs {
    static final String MODULE_PACKAGE = "com.muse996.gameassistant.music";
    static final String NAME = "packages";
    static final String KEY_LIST = "package_list";   // 包名换行分隔
    static final String KEY_INIT = "initialized";    // 区分没初始化和删空了
    static final String SETTINGS_KEY = "muse996_music_packages"; // 逗号分隔
    static final String[] DEFAULTS = {
            "com.dragon.read.oversea.gp",   // 番茄小说 Play 版
            "com.kylin.read",               // 红果
    };

    private Prefs() {}
}
