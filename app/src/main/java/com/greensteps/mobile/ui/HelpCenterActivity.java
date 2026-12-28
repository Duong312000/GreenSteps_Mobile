package com.greensteps.mobile.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivityHelpCenterBinding;

import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class HelpCenterActivity extends AppCompatActivity {

    private ActivityHelpCenterBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityHelpCenterBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        com.greensteps.mobile.util.InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        binding.btnBack.setOnClickListener(v -> finish());

        binding.tvHelpContact.setOnClickListener(v -> openBookingLookup());
        loadSupportContact();

        binding.tvHelpCancellation.setOnClickListener(v -> {
            Intent lookup = new Intent(this, BookingLookupActivity.class);
            startActivity(lookup);
        });

        installGuides();
        loadGstcCriteria();
        loadCommunityStandards();
    }

    private void openBookingLookup(){
        startActivity(new Intent(this,BookingLookupActivity.class));
    }
    private void loadSupportContact(){
        ApiClient.get(this).supportContact().enqueue(new Callback<FullApiModels.SupportContactResponse>(){
            @Override public void onResponse(@NonNull Call<FullApiModels.SupportContactResponse> call,
                                               @NonNull Response<FullApiModels.SupportContactResponse> response){
                if(isDestroyed()||isFinishing()||!response.isSuccessful()||response.body()==null||!response.body().available)return;
                var contact=response.body();
                String phone=contact.phone!=null&&contact.phone.matches("\\+?[0-9]{7,15}")?contact.phone:null;
                String email=contact.email!=null&&android.util.Patterns.EMAIL_ADDRESS.matcher(contact.email).matches()?contact.email:null;
                if(phone==null&&email==null)return;
                String text="Li\u00ean h\u1ec7 h\u1ed7 tr\u1ee3";
                if(phone!=null)text+="\n\u0110i\u1ec7n tho\u1ea1i: "+phone;
                if(email!=null)text+="\nEmail: "+email;
                if(contact.hours!=null&&!contact.hours.isBlank())text+="\n"+contact.hours;
                binding.tvHelpContact.setText(text);
                binding.tvHelpContact.setOnClickListener(v->{
                    java.util.ArrayList<String> labels=new java.util.ArrayList<>();
                    java.util.ArrayList<Runnable> actions=new java.util.ArrayList<>();
                    if(phone!=null){labels.add("G\u1ecdi h\u1ed7 tr\u1ee3");actions.add(()->openContactIntent(new Intent(Intent.ACTION_DIAL,Uri.fromParts("tel",phone,null))));}
                    if(email!=null){labels.add("So\u1ea1n email");actions.add(()->openContactIntent(new Intent(Intent.ACTION_SENDTO,Uri.fromParts("mailto",email,null))));}
                    labels.add("Tra c\u1ee9u \u0111\u01a1n");actions.add(HelpCenterActivity.this::openBookingLookup);
                    new androidx.appcompat.app.AlertDialog.Builder(HelpCenterActivity.this).setTitle("Li\u00ean h\u1ec7 h\u1ed7 tr\u1ee3")
                            .setItems(labels.toArray(new String[0]),(d,w)->actions.get(w).run()).setNegativeButton("H\u1ee7y",null).show();
                });
            }
            @Override public void onFailure(@NonNull Call<FullApiModels.SupportContactResponse> call,@NonNull Throwable error){}
        });
    }
    private void openContactIntent(Intent i){
        try{startActivity(i);}catch(android.content.ActivityNotFoundException error){
            Toast.makeText(this,"Thi\u1ebft b\u1ecb ch\u01b0a c\u00f3 \u1ee9ng d\u1ee5ng ph\u00f9 h\u1ee3p.",Toast.LENGTH_SHORT).show();
        }
    }

    private void installGuides() {
        android.widget.LinearLayout parent = (android.widget.LinearLayout) binding.tvHelpGstc.getParent();
        android.widget.LinearLayout guides = new android.widget.LinearLayout(this);
        guides.setOrientation(android.widget.LinearLayout.VERTICAL);
        parent.addView(guides,0);
        android.widget.EditText search = new android.widget.EditText(this);
        search.setSingleLine(true); search.setHint("T\u00ecm h\u01b0\u1edbng d\u1eabn"); guides.addView(search);
        android.widget.Spinner topics = new android.widget.Spinner(this);
        java.util.List<String> titles = new java.util.ArrayList<>(); titles.add("T\u1ea5t c\u1ea3 ch\u1ee7 \u0111\u1ec1");
        for(var t:HelpGuideCatalog.TOPICS) titles.add(t.title);
        var choices = new android.widget.ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,titles);
        topics.setAdapter(choices); guides.addView(topics);
        android.widget.LinearLayout rows = new android.widget.LinearLayout(this); rows.setOrientation(android.widget.LinearLayout.VERTICAL); guides.addView(rows);
        Runnable render = () -> {
            rows.removeAllViews(); int index=topics.getSelectedItemPosition();
            var articles=HelpGuideCatalog.search(search.getText().toString(),index>0?HelpGuideCatalog.TOPICS[index-1].id:"");
            if(articles.isEmpty()) { android.widget.TextView empty=new android.widget.TextView(this);empty.setText("Kh\u00f4ng t\u00ecm th\u1ea5y h\u01b0\u1edbng d\u1eabn ph\u00f9 h\u1ee3p."); rows.addView(empty); }
            for(var article:articles) {
                android.widget.TextView item=new android.widget.TextView(this); item.setText(article.title+"\n"+article.summary); item.setTextSize(15); item.setPadding(12,20,12,20); item.setBackgroundResource(com.greensteps.mobile.R.drawable.bg_surface_hairline); rows.addView(item);
                item.setOnClickListener(v -> {
                    StringBuilder body=new StringBuilder(); for(var section:article.sections) {
                        if(body.length()>0) body.append("\n\n"); body.append(section.heading).append("\n").append(section.body);
                        if(section.steps!=null) for(int n=0;n<section.steps.length;n++) body.append("\n").append(n+1).append(". ").append(section.steps[n]);
                    }
                    new com.google.android.material.dialog.MaterialAlertDialogBuilder(this).setTitle(article.title).setMessage(body).setPositiveButton("OK",null).show();
                });
            }
        };
        search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){} public void onTextChanged(CharSequence s,int start,int before,int count){render.run();} public void afterTextChanged(android.text.Editable s){}});
        topics.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onItemSelected(android.widget.AdapterView<?> p,android.view.View v,int pos,long id){render.run();} public void onNothingSelected(android.widget.AdapterView<?> p){render.run();}});
        render.run();
    }

    private void loadGstcCriteria() {
        ApiClient.get(this).getEcoCriteria().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<FullApiModels.EcoScoreResponse> call,
                                   @NonNull Response<FullApiModels.EcoScoreResponse> response) {
                if (response.isSuccessful() && response.body() != null && response.body().criteria != null
                        && !response.body().criteria.isEmpty()) {
                    StringBuilder sb = new StringBuilder("Tiêu chuẩn Du lịch Bền vững (GSTC) & Về GreenSteps\n");
                    sb.append("GreenSteps kết nối du khách với tour, lưu trú, xe điện và ẩm thực bản địa đạt chuẩn bền vững.\n");
                    sb.append("Quy trình 3 bước: Chọn điểm đến/Lên lịch trình -> Đặt cọc SePay VietQR/Ví -> Nhận E-Ticket & Tích điểm xanh.\n");
                    for (String c : response.body().criteria) {
                        sb.append("- ").append(c).append("\n");
                    }
                    binding.tvHelpGstc.setText(sb.toString().trim());
                }
            }

            @Override
            public void onFailure(@NonNull Call<FullApiModels.EcoScoreResponse> call, @NonNull Throwable t) {
                Toast.makeText(HelpCenterActivity.this, "Đang hiển thị tài liệu ngoại tuyến.", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void loadCommunityStandards() {
        ApiClient.get(this).getCommunityStandards().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<List<FullApiModels.StandardItem>> call,
                                   @NonNull Response<List<FullApiModels.StandardItem>> response) {
                if (response.isSuccessful() && response.body() != null && !response.body().isEmpty()) {
                    StringBuilder sb = new StringBuilder("Quy tắc cộng đồng\n");
                    for (FullApiModels.StandardItem s : response.body()) {
                        if (s.title != null) sb.append("- ").append(s.title).append("\n");
                    }
                    binding.standards.setText(sb.toString().trim());
                }
            }

            @Override
            public void onFailure(@NonNull Call<List<FullApiModels.StandardItem>> call, @NonNull Throwable t) { binding.standards.setText("Chạm để tải lại quy tắc cộng đồng."); binding.standards.setOnClickListener(v -> loadCommunityStandards()); }
        });
    }
}
