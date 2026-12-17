package com.yygg.note.app.shared.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.TypedArray;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.constraintlayout.widget.ConstraintLayout;
import com.yygg.note.app.R;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.TimeUnit;
import lo.g0;
import na.nc;
import oa.hd;
import vm.z0;

/* JADX INFO: compiled from: r8-map-id-a61a4a8e15b40302172935a5ec4e635089b40ab0861898f89738a00f70061d9f */
/* JADX INFO: loaded from: classes4.dex */
public class RowButton extends FrameLayout {

    /* JADX INFO: renamed from: b, reason: collision with root package name */
    public final g0 f15491b;

    /* JADX INFO: renamed from: c, reason: collision with root package name */
    public boolean f15492c;

    /* JADX INFO: renamed from: d, reason: collision with root package name */
    public int f15493d;

    /* JADX INFO: renamed from: e, reason: collision with root package name */
    public int f15494e;

    /* JADX WARN: Unreachable blocks removed: 1, instructions: 1 */
    public RowButton(Context context, AttributeSet attributeSet) throws Exception {
        super(context, attributeSet);
        this.f15492c = true;
        View viewInflate = LayoutInflater.from(context).inflate(R.layout.view_row_button, (ViewGroup) this, false);
        addView(viewInflate);
        int i11 = R.id.center_text_container;
        if (((LinearLayout) hd.a(viewInflate, R.id.center_text_container)) != null) {
            i11 = R.id.icon;
            ImageView imageView = (ImageView) hd.a(viewInflate, R.id.icon);
            if (imageView != null) {
                i11 = R.id.subtitle;
                TextView textView = (TextView) hd.a(viewInflate, R.id.subtitle);
                if (textView != null) {
                    i11 = R.id.text;
                    TextView textView2 = (TextView) hd.a(viewInflate, R.id.text);
                    if (textView2 != null) {
                        i11 = R.id.trailing_image_view;
                        ImageView imageView2 = (ImageView) hd.a(viewInflate, R.id.trailing_image_view);
                        if (imageView2 != null) {
                            this.f15491b = new g0((ConstraintLayout) viewInflate, imageView, textView, textView2, imageView2);
                            setup(attributeSet);
                            return;
                        }
                    }
                }
            }
        }
        throw new NullPointerException("Missing required view with ID: ".concat(viewInflate.getResources().getResourceName(i11)));
    }

    /* JADX WARN: Multi-variable type inference failed */
    private void setup(AttributeSet attributeSet) throws Exception {
        boolean zIsTerminated;
        boolean zIsTerminated2;
        int i11;
        boolean z5 = false;
        TypedArray typedArrayObtainStyledAttributes = getContext().getTheme().obtainStyledAttributes(attributeSet, z0.f43452u, 0, 0);
        try {
            int resourceId = typedArrayObtainStyledAttributes.getResourceId(3, 0);
            int resourceId2 = typedArrayObtainStyledAttributes.getResourceId(1, 0);
            CharSequence text = typedArrayObtainStyledAttributes.getText(7);
            CharSequence text2 = typedArrayObtainStyledAttributes.getText(5);
            int color = typedArrayObtainStyledAttributes.getColor(8, nc.d(this, R.attr.colorOnSurface));
            int color2 = typedArrayObtainStyledAttributes.getColor(6, -1);
            int dimensionPixelSize = typedArrayObtainStyledAttributes.getDimensionPixelSize(2, getResources().getDimensionPixelSize(R.dimen.page_margin));
            int dimensionPixelSize2 = typedArrayObtainStyledAttributes.getDimensionPixelSize(9, getResources().getDimensionPixelSize(R.dimen.row_button_default_vertical_padding));
            boolean z11 = typedArrayObtainStyledAttributes.getBoolean(4, true);
            this.f15492c = typedArrayObtainStyledAttributes.getBoolean(0, true);
            if (typedArrayObtainStyledAttributes instanceof AutoCloseable) {
                typedArrayObtainStyledAttributes.close();
            } else if (typedArrayObtainStyledAttributes instanceof ExecutorService) {
                ExecutorService executorService = (ExecutorService) typedArrayObtainStyledAttributes;
                if (executorService != ForkJoinPool.commonPool() && !(zIsTerminated2 = executorService.isTerminated())) {
                    executorService.shutdown();
                    boolean z12 = false;
                    while (!zIsTerminated2) {
                        try {
                            zIsTerminated2 = executorService.awaitTermination(1L, TimeUnit.DAYS);
                        } catch (InterruptedException unused) {
                            if (!z12) {
                                executorService.shutdownNow();
                                z12 = true;
                            }
                        }
                    }
                    if (z12) {
                        Thread.currentThread().interrupt();
                    }
                }
            } else {
                typedArrayObtainStyledAttributes.recycle();
            }
            this.f15493d = color;
            this.f15494e = color2;
            g0 g0Var = this.f15491b;
            if (resourceId != 0) {
                g0Var.f27928b.setImageResource(resourceId);
                g0Var.f27928b.setVisibility(0);
                i11 = 8;
            } else {
                i11 = 8;
                g0Var.f27928b.setVisibility(8);
            }
            if (resourceId2 != 0) {
                g0Var.f27929c.setImageResource(resourceId2);
                g0Var.f27929c.setVisibility(0);
            } else {
                g0Var.f27929c.setVisibility(i11);
            }
            TextView textView = g0Var.f27931e;
            TextView textView2 = g0Var.f27931e;
            TextView textView3 = g0Var.f27930d;
            textView.setText(text);
            textView2.setTextAppearance(z11 ? R.style.TextAppearance_Material3_TitleSmall : R.style.TextAppearance_Material3_BodyMedium);
            if (TextUtils.isEmpty(text2)) {
                textView3.setVisibility(8);
            } else {
                textView3.setVisibility(0);
                textView3.setText(text2);
            }
            ColorStateList colorStateListValueOf = ColorStateList.valueOf(color);
            g0Var.f27928b.setImageTintList(colorStateListValueOf);
            g0Var.f27929c.setImageTintList(colorStateListValueOf);
            textView2.setTextColor(colorStateListValueOf);
            if (color2 == -1) {
                textView3.setTextColor(colorStateListValueOf);
            } else {
                textView3.setTextColor(ColorStateList.valueOf(color2));
            }
            g0Var.f27927a.setPadding(dimensionPixelSize, dimensionPixelSize2, dimensionPixelSize, dimensionPixelSize2);
            setEnabled(this.f15492c);
        } catch (Throwable th2) {
            if (typedArrayObtainStyledAttributes == 0) {
                throw th2;
            }
            try {
                if (typedArrayObtainStyledAttributes instanceof AutoCloseable) {
                    typedArrayObtainStyledAttributes.close();
                    throw th2;
                }
                if (!(typedArrayObtainStyledAttributes instanceof ExecutorService)) {
                    typedArrayObtainStyledAttributes.recycle();
                    throw th2;
                }
                ExecutorService executorService2 = (ExecutorService) typedArrayObtainStyledAttributes;
                if (executorService2 == ForkJoinPool.commonPool() || (zIsTerminated = executorService2.isTerminated())) {
                    throw th2;
                }
                executorService2.shutdown();
                while (!zIsTerminated) {
                    try {
                        zIsTerminated = executorService2.awaitTermination(1L, TimeUnit.DAYS);
                    } catch (InterruptedException unused2) {
                        if (!z5) {
                            executorService2.shutdownNow();
                            z5 = true;
                        }
                    }
                }
                if (!z5) {
                    throw th2;
                }
                Thread.currentThread().interrupt();
                throw th2;
            } catch (Throwable th3) {
                th2.addSuppressed(th3);
                throw th2;
            }
        }
    }

    @Override // android.view.View
    public final boolean isEnabled() {
        return this.f15492c;
    }

    @Override // android.view.View
    public void setEnabled(boolean z5) {
        super.setEnabled(z5);
        this.f15492c = z5;
        g0 g0Var = this.f15491b;
        g0Var.f27927a.setClickable(z5);
        int color = getResources().getColor(R.color.systemGray, null);
        if (!this.f15492c) {
            ColorStateList colorStateListValueOf = ColorStateList.valueOf(color);
            g0Var.f27928b.setImageTintList(colorStateListValueOf);
            g0Var.f27929c.setImageTintList(colorStateListValueOf);
            g0Var.f27931e.setTextColor(colorStateListValueOf);
            g0Var.f27930d.setTextColor(colorStateListValueOf);
            return;
        }
        ColorStateList colorStateListValueOf2 = ColorStateList.valueOf(this.f15493d);
        ImageView imageView = g0Var.f27928b;
        TextView textView = g0Var.f27930d;
        imageView.setImageTintList(colorStateListValueOf2);
        g0Var.f27929c.setImageTintList(colorStateListValueOf2);
        g0Var.f27931e.setTextColor(colorStateListValueOf2);
        int i11 = this.f15494e;
        if (i11 == -1) {
            textView.setTextColor(colorStateListValueOf2);
        } else {
            textView.setTextColor(ColorStateList.valueOf(i11));
        }
    }

    @Override // android.view.View
    public void setOnClickListener(View.OnClickListener onClickListener) {
        this.f15491b.f27927a.setOnClickListener(onClickListener);
    }
}
