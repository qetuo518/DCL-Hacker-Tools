package dclnb.hacker.tools;

import android.app.Application;

import rikka.shizuku.ShizukuProvider;

public class DclApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        ShizukuProvider.enableMultiProcessSupport(false);
    }
}