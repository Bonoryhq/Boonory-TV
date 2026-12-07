package com.gathin.tvhome;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** Smooth GPU-accelerated Ken Burns slow zoom and gentle drift for live wallpapers. */
final class KenBurnsMotion {
    private AnimatorSet anim;

    void start(View view) {
        if (anim != null || view == null) return;
        view.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        ObjectAnimator sx = ObjectAnimator.ofFloat(view, View.SCALE_X, 1.05f, 1.14f);
        ObjectAnimator sy = ObjectAnimator.ofFloat(view, View.SCALE_Y, 1.05f, 1.14f);
        ObjectAnimator tx = ObjectAnimator.ofFloat(view, View.TRANSLATION_X, -22f, 22f);
        ObjectAnimator ty = ObjectAnimator.ofFloat(view, View.TRANSLATION_Y, -12f, 12f);
        for (ObjectAnimator a : new ObjectAnimator[]{sx, sy, tx, ty}) {
            a.setRepeatCount(ValueAnimator.INFINITE);
            a.setRepeatMode(ValueAnimator.REVERSE);
            a.setInterpolator(new LinearInterpolator());
        }
        sx.setDuration(36_000L);
        sy.setDuration(36_000L);
        tx.setDuration(44_000L);
        ty.setDuration(52_000L);
        anim = new AnimatorSet();
        anim.playTogether(sx, sy, tx, ty);
        anim.start();
    }

    void stop(View view) {
        if (anim != null) {
            anim.cancel();
            anim = null;
        }
        if (view != null) {
            view.setLayerType(View.LAYER_TYPE_NONE, null);
        }
    }
}
