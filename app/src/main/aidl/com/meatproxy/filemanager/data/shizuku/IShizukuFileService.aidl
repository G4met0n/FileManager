package com.meatproxy.filemanager.data.shizuku;

interface IShizukuFileService {
    void destroy() = 16777114;
    int getUid() = 1;
    String listDirectory(String path) = 2;
    String discoverAppDirectories() = 3;
    boolean createDirectory(String path) = 4;
    boolean deletePath(String path) = 5;
    boolean renamePath(String srcPath, String dstPath) = 6;
    boolean copyFile(String srcPath, String dstPath) = 7;
}
