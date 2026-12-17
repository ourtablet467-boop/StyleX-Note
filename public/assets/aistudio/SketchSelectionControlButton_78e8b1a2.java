package com.yygg.note.app.note.selectioncontrol.buttons;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.TypedArray;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import com.google.android.material.imageview.ShapeableImageView;
import com.yygg.note.app.R;
import dc.f;
import dc.l;
import dc.m;
import dc.o;
import ko.x;
import m0.a;
import na.nc;
import oa.hd;
import vm.z0;

/* JADX INFO: compiled from: r8-map-id-a61a4a8e15b40302172935a5ec4e635089b40ab0861898f89738a00f70061d9f */
/* JADX INFO: loaded from: classes4.dex */
public class SketchSelectionControlButton extends FrameLayout {

    /* JADX INFO: renamed from: b, reason: collision with root package name */
    public final x f15183b;

    /* JADX INFO: renamed from: c, reason: collision with root package name */
    public int f15184c;

    /* JADX INFO: renamed from: d, reason: collision with root package name */
    public int f15185d;

    /* JADX INFO: renamed from: e, reason: collision with root package name */
    public boolean f15186e;

    /* JADX INFO: renamed from: f, reason: collision with root package name */
    public boolean f15187f;

    /* JADX WARN: Unreachable blocks removed: 1, instructions: 1 */
    public SketchSelectionControlButton(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
        this.f15186e = false;
        this.f15187f = true;
        View viewInflate = LayoutInflater.from(context).inflate(R.layout.view_selection_control_button, (ViewGroup) this, false);
        addView(viewInflate);
        int i11 = R.id.selection_control_button_icon;
        ShapeableImageView shapeableImageView = (ShapeableImageView) hd.a(viewInflate, R.id.selection_control_button_icon);
        if (shapeableImageView != null) {
            i11 = R.id.selection_control_button_text;
            TextView textView = (TextView) hd.a(viewInflate, R.id.selection_control_button_text);
            if (textView != null) {
                FrameLayout frameLayout = (FrameLayout) viewInflate;
                this.f15183b = new x(frameLayout, shapeableImageView, textView);
                frameLayout.setClipToOutline(true);
                setupButton(attributeSet);
                setSelected(false);
                return;
            }
        }
        throw new NullPointerException("Missing required view with ID: ".concat(viewInflate.getResources().getResourceName(i11)));
    }

    /* JADX WARN: Unreachable blocks removed: 1, instructions: 1 */
    private void setupButton(AttributeSet attributeSet) {
        x xVar = this.f15183b;
        TypedArray typedArrayObtainStyledAttributes = getContext().getTheme().obtainStyledAttributes(attributeSet, z0.f43457z, 0, 0);
        try {
            this.f15187f = typedArrayObtainStyledAttributes.getBoolean(4, true);
            this.f15186e = typedArrayObtainStyledAttributes.getBoolean(2, false);
            this.f15184c = typedArrayObtainStyledAttributes.getColor(5, nc.d((FrameLayout) xVar.f26644b, R.attr.colorOnSurfaceVariant));
            this.f15185d = typedArrayObtainStyledAttributes.getColor(3, nc.d((FrameLayout) xVar.f26644b, R.attr.colorPrimary));
            ((TextView) xVar.f26646d).setVisibility(8);
            ((ShapeableImageView) xVar.f26645c).setVisibility(8);
            if (this.f15186e) {
                ((TextView) xVar.f26646d).setVisibility(0);
            } else {
                ((ShapeableImageView) xVar.f26645c).setVisibility(0);
                int resourceId = typedArrayObtainStyledAttributes.getResourceId(0, 0);
                int dimensionPixelSize = typedArrayObtainStyledAttributes.getDimensionPixelSize(1, getResources().getDimensionPixelSize(R.dimen.selection_control_button_icon_default_margin));
                FrameLayout.LayoutParams layoutParams = (FrameLayout.LayoutParams) ((ShapeableImageView) xVar.f26645c).getLayoutParams();
                layoutParams.setMargins(dimensionPixelSize, dimensionPixelSize, dimensionPixelSize, dimensionPixelSize);
                ((ShapeableImageView) xVar.f26645c).setLayoutParams(layoutParams);
                ((ShapeableImageView) xVar.f26645c).setImageTintList(ColorStateList.valueOf(this.f15184c));
                ((ShapeableImageView) xVar.f26645c).setClipToOutline(true);
                if (resourceId != 0) {
                    setDrawable(resourceId);
                }
                ((ShapeableImageView) xVar.f26645c).setClipToOutline(true);
            }
            typedArrayObtainStyledAttributes.recycle();
        } catch (Throwable th2) {
            typedArrayObtainStyledAttributes.recycle();
            throw th2;
        }
    }

    public final void a(int i11, float f10, int i12) {
        float fMax = Math.max(0.0f, (i12 / 100.0f) * f10);
        x xVar = this.f15183b;
        ((ShapeableImageView) xVar.f26645c).setImageDrawable(new ColorDrawable(i11));
        ShapeableImageView shapeableImageView = (ShapeableImageView) xVar.f26645c;
        shapeableImageView.setImageTintList(null);
        FrameLayout frameLayout = (FrameLayout) xVar.f26644b;
        int iD = 0;
        if (a.c(i11, frameLayout.getContext().getColor(R.color.md_theme_background)) < 2.5d) {
            iD = nc.d(frameLayout, R.attr.colorOutlineVariant);
        }
        shapeableImageView.setStrokeColor(ColorStateList.valueOf(iD));
        f fVar = new f();
        f fVar2 = new f();
        f fVar3 = new f();
        f fVar4 = new f();
        m mVar = new m();
        l lVar = new l(fMax);
        o oVar = new o();
        oVar.f16797a = mVar;
        oVar.f16798b = mVar;
        oVar.f16799c = mVar;
        oVar.f16800d = mVar;
        oVar.f16801e = lVar;
        oVar.f16802f = lVar;
        oVar.f16803g = lVar;
        oVar.f16804h = lVar;
        oVar.f16805i = fVar;
        oVar.f16806j = fVar2;
        oVar.k = fVar3;
        oVar.f16807l = fVar4;
        shapeableImageView.setShapeAppearanceModel(oVar);
    }

    public final void b(Drawable drawable, int i11, boolean z5) {
        o oVar;
        int iD = 0;
        x xVar = this.f15183b;
        boolean z11 = z5 && a.c(i11, ((FrameLayout) xVar.f26644b).getContext().getColor(R.color.md_theme_background)) < 2.5d;
        ShapeableImageView shapeableImageView = (ShapeableImageView) xVar.f26645c;
        ShapeableImageView shapeableImageView2 = (ShapeableImageView) xVar.f26645c;
        shapeableImageView.setImageDrawable(drawable);
        shapeableImageView2.setImageTintList(ColorStateList.valueOf(i11));
        if (z11) {
            iD = nc.d((FrameLayout) xVar.f26644b, R.attr.colorOutlineVariant);
        }
        shapeableImageView2.setStrokeColor(ColorStateList.valueOf(iD));
        if (z5) {
            f fVar = new f();
            f fVar2 = new f();
            f fVar3 = new f();
            f fVar4 = new f();
            m mVar = new m();
            l lVar = new l(0.5f);
            oVar = new o();
            oVar.f16797a = mVar;
            oVar.f16798b = mVar;
            oVar.f16799c = mVar;
            oVar.f16800d = mVar;
            oVar.f16801e = lVar;
            oVar.f16802f = lVar;
            oVar.f16803g = lVar;
            oVar.f16804h = lVar;
            oVar.f16805i = fVar;
            oVar.f16806j = fVar2;
            oVar.k = fVar3;
            oVar.f16807l = fVar4;
        } else {
            m mVar2 = new m();
            m mVar3 = new m();
            m mVar4 = new m();
            m mVar5 = new m();
            dc.a aVar = new dc.a(0.0f);
            dc.a aVar2 = new dc.a(0.0f);
            dc.a aVar3 = new dc.a(0.0f);
            dc.a aVar4 = new dc.a(0.0f);
            f fVar5 = new f();
            f fVar6 = new f();
            f fVar7 = new f();
            f fVar8 = new f();
            o oVar2 = new o();
            oVar2.f16797a = mVar2;
            oVar2.f16798b = mVar3;
            oVar2.f16799c = mVar4;
            oVar2.f16800d = mVar5;
            oVar2.f16801e = aVar;
            oVar2.f16802f = aVar2;
            oVar2.f16803g = aVar3;
            oVar2.f16804h = aVar4;
            oVar2.f16805i = fVar5;
            oVar2.f16806j = fVar6;
            oVar2.k = fVar7;
            oVar2.f16807l = fVar8;
            oVar = oVar2;
        }
        shapeableImageView2.setShapeAppearanceModel(oVar);
    }

    public void setColorOnly(int i11) {
        a(i11, 0.5f, 100);
    }

    public void setDrawable(int i11) {
        b(getContext().getDrawable(i11), this.f15184c, false);
    }

    @Override // android.view.View
    public void setOnClickListener(View.OnClickListener onClickListener) {
        ((FrameLayout) this.f15183b.f26644b).setOnClickListener(onClickListener);
    }

    @Override // android.view.View
    public void setSelected(boolean z5) {
        super.setSelected(z5);
        boolean z11 = this.f15186e;
        x xVar = this.f15183b;
        if (z11) {
            if (this.f15187f) {
                if (z5) {
                    ((TextView) xVar.f26646d).setTextColor(ColorStateList.valueOf(this.f15185d));
                } else {
                    ((TextView) xVar.f26646d).setTextColor(ColorStateList.valueOf(this.f15184c));
                }
            }
        } else if (this.f15187f) {
            if (z5) {
                ((ShapeableImageView) xVar.f26645c).setImageTintList(ColorStateList.valueOf(this.f15185d));
                return;
            }
            ((ShapeableImageView) xVar.f26645c).setImageTintList(ColorStateList.valueOf(this.f15184c));
        }
    }

    public void setText(String str) {
        ((TextView) this.f15183b.f26646d).setText(str);
    }

    public void setDrawable(Drawable drawable) {
        b(drawable, this.f15184c, false);
    }
}
