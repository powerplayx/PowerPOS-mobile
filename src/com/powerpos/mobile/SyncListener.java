package com.powerpos.mobile;

/** Progress callbacks shared by the database sync and the photo uploader. */
interface SyncListener {
    void log(String message);
    void progress(int percent);
}
