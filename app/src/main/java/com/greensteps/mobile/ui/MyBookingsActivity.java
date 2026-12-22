package com.greensteps.mobile.ui;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.greensteps.mobile.R;
import com.greensteps.mobile.databinding.ActivityMyBookingsBinding;
import com.greensteps.mobile.util.InsetsHelper;

public class MyBookingsActivity extends AppCompatActivity {

    private ActivityMyBookingsBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMyBookingsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        binding.btnBack.setOnClickListener(v -> finish());

        if (savedInstanceState == null) {
            getSupportFragmentManager()
                    .beginTransaction()
                    .replace(R.id.bookingsHostContainer, new BookingsFragment())
                    .commit();
        }
    }
}
