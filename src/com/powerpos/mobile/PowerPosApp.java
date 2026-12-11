package com.powerpos.mobile;

import android.app.Application;

public class PowerPosApp extends Application {
    @Override public void onCreate() {
        super.onCreate();
        CrashLogger.install(this);
    }
}
