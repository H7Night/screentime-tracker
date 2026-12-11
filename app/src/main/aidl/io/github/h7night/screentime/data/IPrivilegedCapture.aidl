package io.github.h7night.screentime.data;

import android.os.ParcelFileDescriptor;

interface IPrivilegedCapture {
    void destroy() = 16777114;
    String capture(String source, int androidUser, in ParcelFileDescriptor output) = 1;
}
