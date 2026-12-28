package com.greensteps.mobile.ui;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import androidx.appcompat.app.AppCompatActivity;
import com.greensteps.mobile.R;
import com.greensteps.mobile.databinding.ActivitySplashBinding;

public class SplashActivity extends AppCompatActivity {
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable navigate=()->{
        if(!isFinishing()&&!isDestroyed()){
            var session=new com.greensteps.mobile.data.local.SessionManager(this);
            startActivity(new Intent(this,session.isLoggedIn()&&"provider".equals(session.getRole())?ProviderDashboardActivity.class:MainActivity.class));
            finish();
            overridePendingTransition(android.R.anim.fade_in,android.R.anim.fade_out);
        }
    };
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Motion.beginResponsiveBoot();
        ActivitySplashBinding binding=ActivitySplashBinding.inflate(getLayoutInflater());
        if (!Motion.ambientAllowed(binding.getRoot())) { navigate.run();return; }
        setContentView(binding.getRoot());
        binding.splashScene.showTheme(EnvironmentVisuals.last(this));
        new androidx.core.view.WindowInsetsControllerCompat(getWindow(),binding.getRoot()).setAppearanceLightStatusBars(false);
        new androidx.core.view.WindowInsetsControllerCompat(getWindow(),binding.getRoot()).setAppearanceLightNavigationBars(false);
        binding.splashAura.play();
        binding.ivLogo.setAlpha(0f);binding.ivLogo.setScaleX(.82f);binding.ivLogo.setScaleY(.82f);
        binding.tvBrand.setAlpha(0f);binding.tvTagline.setAlpha(0f);
        binding.ivLogo.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(590)
            .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        binding.tvBrand.animate().alpha(1f).setStartDelay(130).setDuration(420).start();
        binding.tvTagline.animate().alpha(1f).setStartDelay(220).setDuration(420).start();
        // A short, optional cold-start reveal; never delay a reduced-motion user.
        handler.postDelayed(navigate,850);
    }
    @Override protected void onDestroy(){handler.removeCallbacks(navigate);super.onDestroy();}
}
