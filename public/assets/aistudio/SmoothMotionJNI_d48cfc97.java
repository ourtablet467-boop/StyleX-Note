package com.yygg.note.app.jni.smoothmotion;

import android.content.Context;
import com.yygg.note.app.note.sketchengine.motion.data.SimpleMotionData;

/* JADX INFO: compiled from: r8-map-id-a61a4a8e15b40302172935a5ec4e635089b40ab0861898f89738a00f70061d9f */
/* JADX INFO: loaded from: classes4.dex */
public abstract class SmoothMotionJNI {
    static {
        System.loadLibrary("smooth_motion");
    }

    public static native long createInkStrokeModeler(Context context);

    public static native void destroyInkStrokeModeler(long j11);

    public static native boolean init(Context context, String str, String str2);

    public static native SimpleMotionData[] predictMotionMove(long j11);

    public static native void resetInkStrokeModeler(long j11, boolean z5, int i11);

    public static native SimpleMotionData[] smoothMotionDown(long j11, float f10, float f11, float f12, double d11);

    public static native SimpleMotionData[] smoothMotionMove(long j11, float f10, float f11, float f12, double d11);

    public static native SimpleMotionData[] smoothMotionUp(long j11, float f10, float f11, float f12, double d11);
}
