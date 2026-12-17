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
public class RowButtonForMenu extends FrameLayout {

    /* JADX INFO: renamed from: b, reason: collision with root package name */
    public final g0 f15495b;

    /* JADX INFO: renamed from: c, reason: collision with root package name */
    public int f15496c;

    /* JADX INFO: renamed from: d, reason: collision with root package name */
    public int f15497d;

    /* JADX INFO: renamed from: e, reason: collision with root package name */
    public boolean f15498e;

    /* JADX INFO: renamed from: f, reason: collision with root package name */
    public boolean f15499f;

    /* JADX WARN: Unreachable blocks removed: 1, instructions: 1 */
    public RowButtonForMenu(Context context, AttributeSet attributeSet) throws Exception {
        super(context, attributeSet);
        View viewInflate = LayoutInflater.from(context).inflate(R.layout.view_row_button_for_menu, (ViewGroup) this, false);
        addView(viewInflate);
        int i11 = R.id.icon;
        ImageView imageView = (ImageView) hd.a(viewInflate, R.id.icon);
        if (imageView != null) {
            i11 = R.id.selection_indicator;
            ImageView imageView2 = (ImageView) hd.a(viewInflate, R.id.selection_indicator);
            if (imageView2 != null) {
                i11 = R.id.subtitle;
                TextView textView = (TextView) hd.a(viewInflate, R.id.subtitle);
                if (textView != null) {
                    i11 = R.id.title;
                    TextView textView2 = (TextView) hd.a(viewInflate, R.id.title);
                    if (textView2 != null) {
                        ConstraintLayout constraintLayout = (ConstraintLayout) viewInflate;
                        this.f15495b = new g0(constraintLayout, imageView, imageView2, textView, textView2);
                        constraintLayout.setClipToOutline(true);
                        setup(attributeSet);
                        return;
                    }
                }
            }
        }
        throw new NullPointerException("Missing required view with ID: ".concat(viewInflate.getResources().getResourceName(i11)));
    }

    /* JADX WARN: Code duplicated, block: B:80:0x01d6  */
    /* JADX WARN: Multi-variable type inference failed */
    /* JADX WARN: Unreachable blocks removed: 1, instructions: 1 */
    private void setup(AttributeSet attributeSet) throws Exception {
        boolean zIsTerminated;
        boolean zIsTerminated2;
        boolean z5 = false;
        TypedArray typedArrayObtainStyledAttributes = getContext().getTheme().obtainStyledAttributes(attributeSet, z0.f43453v, 0, 0);
        try {
            int resourceId = typedArrayObtainStyledAttributes.getResourceId(0, 0);
            String string = typedArrayObtainStyledAttributes.getString(6);
            String string2 = typedArrayObtainStyledAttributes.getString(5);
            this.f15498e = typedArrayObtainStyledAttributes.getBoolean(4, false);
            int color = typedArrayObtainStyledAttributes.getColor(7, nc.d(this, R.attr.colorOnSurface));
            this.f15496c = color;
            this.f15497d = typedArrayObtainStyledAttributes.getColor(1, color);
            boolean z11 = typedArrayObtainStyledAttributes.getBoolean(2, false);
            this.f15499f = typedArrayObtainStyledAttributes.getBoolean(3, true);
            boolean z12 = typedArrayObtainStyledAttributes.getBoolean(8, false);
            if (typedArrayObtainStyledAttributes instanceof AutoCloseable) {
                typedArrayObtainStyledAttributes.close();
            } else if (typedArrayObtainStyledAttributes instanceof ExecutorService) {
                ExecutorService executorService = (ExecutorService) typedArrayObtainStyledAttributes;
                if (executorService != ForkJoinPool.commonPool() && !(zIsTerminated2 = executorService.isTerminated())) {
                    executorService.shutdown();
                    boolean z13 = false;
                    loop0: while (true) {
                        while (true) {
                            if (zIsTerminated2) {
                                break loop0;
                            }
                            try {
                                zIsTerminated2 = executorService.awaitTermination(1L, TimeUnit.DAYS);
                            } catch (InterruptedException unused) {
                                if (!z13) {
                                    executorService.shutdownNow();
                                    z13 = true;
                                }
                            }
                        }
                    }
                    if (z13) {
                        Thread.currentThread().interrupt();
                    }
                }
            } else {
                typedArrayObtainStyledAttributes.recycle();
            }
            g0 g0Var = this.f15495b;
            if (resourceId != 0) {
                g0Var.f27928b.setImageResource(resourceId);
                g0Var.f27928b.setVisibility(0);
            } else {
                g0Var.f27928b.setVisibility(8);
            }
            TextView textView = g0Var.f27931e;
            ConstraintLayout constraintLayout = g0Var.f27927a;
            TextView textView2 = g0Var.f27931e;
            ImageView imageView = g0Var.f27928b;
            TextView textView3 = g0Var.f27930d;
            textView.setText(string);
            if (TextUtils.isEmpty(string2)) {
                textView3.setVisibility(8);
            } else {
                textView3.setVisibility(0);
                textView3.setText(string2);
            }
            ColorStateList colorStateListValueOf = ColorStateList.valueOf(this.f15496c);
            if (this.f15498e) {
                imageView.setImageTintList(null);
            } else {
                imageView.setImageTintList(ColorStateList.valueOf(this.f15497d));
            }
            textView2.setTextColor(colorStateListValueOf);
            textView3.setTextColor(colorStateListValueOf);
            textView2.setGravity(z11 ? 17 : 8388611);
            textView3.setGravity(z11 ? 17 : 8388611);
            int dimensionPixelSize = getResources().getDimensionPixelSize(z12 ? R.dimen.default_button_size : R.dimen.popup_row_button_height);
            ViewGroup.LayoutParams layoutParams = constraintLayout.getLayoutParams();
            layoutParams.height = dimensionPixelSize;
            constraintLayout.setLayoutParams(layoutParams);
            setSelected(false);
        } catch (Throwable th2) {
            if (typedArrayObtainStyledAttributes != 0) {
                try {
                    if (typedArrayObtainStyledAttributes instanceof AutoCloseable) {
                        typedArrayObtainStyledAttributes.close();
                    } else if (typedArrayObtainStyledAttributes instanceof ExecutorService) {
                        ExecutorService executorService2 = (ExecutorService) typedArrayObtainStyledAttributes;
                        if (executorService2 != ForkJoinPool.commonPool() && !(zIsTerminated = executorService2.isTerminated())) {
                            executorService2.shutdown();
                            loop2: while (true) {
                                while (true) {
                                    if (zIsTerminated) {
                                        break loop2;
                                    }
                                    try {
                                        zIsTerminated = executorService2.awaitTermination(1L, TimeUnit.DAYS);
                                    } catch (InterruptedException unused2) {
                                        if (!z5) {
                                            executorService2.shutdownNow();
                                            z5 = true;
                                        }
                                    }
                                }
                            }
                            if (z5) {
                                Thread.currentThread().interrupt();
                            }
                        }
                    } else {
                        typedArrayObtainStyledAttributes.recycle();
                    }
                } catch (Throwable th3) {
                    th2.addSuppressed(th3);
                }
            }
            throw th2;
        }
    }

    @Override // android.view.View
    public void setEnabled(boolean z5) {
        super.setEnabled(z5);
        this.f15495b.f27927a.setEnabled(z5);
        setAlpha(z5 ? 1.0f : 0.38f);
    }

    public void setIcon(int i11) {
        g0 g0Var = this.f15495b;
        g0Var.f27928b.setImageResource(i11);
        g0Var.f27928b.setVisibility(0);
    }

    public void setIconTintColor(int i11) {
        this.f15497d = i11;
        this.f15495b.f27928b.setImageTintList(ColorStateList.valueOf(i11));
    }

    @Override // android.view.View
    public void setOnClickListener(View.OnClickListener onClickListener) {
        this.f15495b.f27927a.setOnClickListener(onClickListener);
    }

    @Override // android.view.View
    public void setSelected(boolean z5) {
        super.setSelected(z5);
        g0 g0Var = this.f15495b;
        if (!z5) {
            g0Var.f27929c.setVisibility(8);
            if (!this.f15498e) {
                g0Var.f27928b.setImageTintList(ColorStateList.valueOf(this.f15497d));
            }
            g0Var.f27931e.setTextColor(this.f15496c);
            g0Var.f27930d.setTextColor(this.f15496c);
            return;
        }
        int iD = nc.d(g0Var.f27927a, R.attr.colorPrimary);
        if (this.f15499f) {
            g0Var.f27929c.setVisibility(0);
        }
        if (!this.f15498e) {
            g0Var.f27928b.setImageTintList(ColorStateList.valueOf(iD));
        }
        g0Var.f27931e.setTextColor(iD);
        g0Var.f27930d.setTextColor(iD);
    }

    public void setSubtitle(String str) {
        g0 g0Var = this.f15495b;
        g0Var.f27930d.setText(str);
        if (TextUtils.isEmpty(str)) {
            g0Var.f27930d.setVisibility(8);
        } else {
            g0Var.f27930d.setVisibility(0);
        }
    }

    public void setTintColor(int i11) {
        ColorStateList colorStateListValueOf = ColorStateList.valueOf(i11);
        g0 g0Var = this.f15495b;
        g0Var.f27931e.setTextColor(colorStateListValueOf);
        g0Var.f27930d.setTextColor(colorStateListValueOf);
        g0Var.f27928b.setImageTintList(colorStateListValueOf);
    }

    public void setTitle(String str) {
        this.f15495b.f27931e.setText(str);
    }
}
