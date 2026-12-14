package com.diogobatista.scrcpypolicyprobe;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.view.WindowManager;
import android.widget.TextView;
import android.widget.LinearLayout;
import android.view.SurfaceView;
import android.graphics.Canvas;

/** Synthetic non-sensitive content for verifying secure/non-secure display transitions. */
public class ProbeActivity extends Activity {
    private final Handler handler = new Handler();
    private TextView text;
    private boolean secure;
    private boolean secureSurface;
    private SurfaceView surface;
    private final Runnable tick = new Runnable() {
        public void run() {
            text.setText("scrcpy display policy test\n\n" + (secure ? "SECURE WINDOW" : "NORMAL WINDOW")
                    + "\n\n" + android.os.SystemClock.elapsedRealtime());
            if (surface.getHolder().getSurface().isValid()) {
                Canvas canvas = surface.getHolder().lockCanvas();
                if (canvas != null) {
                    canvas.drawColor(secureSurface ? 0xff9955aa : 0xff336633);
                    surface.getHolder().unlockCanvasAndPost(canvas);
                }
            }
            handler.postDelayed(this, 250);
        }
    };
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        text = new TextView(this); text.setTextSize(26); text.setPadding(30, 150, 30, 30);
        surface = new SurfaceView(this);
        LinearLayout layout = new LinearLayout(this); layout.setOrientation(LinearLayout.VERTICAL);
        layout.addView(text); layout.addView(surface, new LinearLayout.LayoutParams(-1, 300));
        setContentView(layout); apply(getIntent()); handler.post(tick);
    }
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent); setIntent(intent);
        // SurfaceView.setSecure only takes effect before the containing window is attached.
        if (secureSurface != intent.getBooleanExtra("secureSurface", false)) recreate();
        else apply(intent);
    }
    private void apply(Intent intent) {
        secure = intent.getBooleanExtra("secure", false);
        secureSurface = intent.getBooleanExtra("secureSurface", false);
        surface.setSecure(secureSurface);
        if (secure) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        text.setBackgroundColor(secure ? 0xffcee6ff : 0xffd8f0d0);
    }
    @Override protected void onDestroy() { handler.removeCallbacks(tick); super.onDestroy(); }
}
