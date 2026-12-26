package com.greensteps.mobile.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.data.model.BookingModels;
import com.greensteps.mobile.data.model.CustomerModels;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivityCommunityBinding;
import com.greensteps.mobile.databinding.BottomSheetPostBinding;
import com.greensteps.mobile.databinding.ItemCommunityPostBinding;
import com.greensteps.mobile.util.FormatUtils;
import com.greensteps.mobile.util.InsetsHelper;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class CommunityActivity extends AppCompatActivity {

    private ActivityCommunityBinding binding;
    private final List<CustomerModels.CommunityPost> items = new ArrayList<>();
    private final List<String> challengeLines = new ArrayList<>();
    private RecyclerView.Adapter<VH> adapter;
    private SessionManager sessionManager;
    private int tabMode = 0; // 0=all, 1=saved, 2=challenge+leaderboard
    private BottomSheetPostBinding activePostSheet;
    private String uploadedImageUrl = "";
    private final ArrayList<String> imageUrls=new ArrayList<>();
    private String videoUrl;
    private int mediaIndex;
    private boolean mediaUploading;
    private com.greensteps.mobile.data.model.ItineraryModels.ItineraryItem selectedItinerary;

    private final ActivityResultLauncher<String> pickImageLauncher =
            registerForActivityResult(new ActivityResultContracts.GetMultipleContents(), this::handlePickedImages);
    private final ActivityResultLauncher<String> pickVideoLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(),uri->{if(uri!=null) uploadQueue(new ArrayList<>(java.util.List.of(uri)),true);});

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sessionManager = new SessionManager(this);
        if (getIntent().getBooleanExtra("compose", false)) {
            if (!sessionManager.isLoggedIn()) { finish(); return; }
            openCreatePostDialog();
            if (savedInstanceState != null && activePostSheet != null) {
                ArrayList<String> restored=savedInstanceState.getStringArrayList("photos");
                if(restored!=null) imageUrls.addAll(restored);
                videoUrl=savedInstanceState.getString("video");
                activePostSheet.postType.setSelection(savedInstanceState.getInt("type",0));
                updateMediaPreview(activePostSheet);
                if(savedInstanceState.getBoolean("uploading")) activePostSheet.tvMediaStatus.setText("Tệp chưa tải xong. Chọn lại để tiếp tục.");
            }
            return;
        }
        binding = ActivityCommunityBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnNewPost.setOnClickListener(v -> openCreatePostDialog());

        adapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                return new VH(ItemCommunityPostBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
            }

            @Override
            public void onBindViewHolder(@NonNull VH holder, int position) {
                if (tabMode == 2) {
                    holder.b.tvPostAuthor.setText("Thử thách & Bảng xếp hạng xanh");
                    holder.b.tvPostMeta.setText("Cộng đồng GreenSteps");
                    holder.b.tvPostDestPill.setText("Xếp hạng");
                    holder.b.tvPostContent.setText(challengeLines.get(position));
                    holder.b.tvPostHashtags.setVisibility(View.GONE);
                    holder.b.ivPostPhoto.setVisibility(View.GONE);
                    holder.b.tvPostStats.setText("Bảng điểm cập nhật trực tiếp");
                    holder.b.btnPostDetail.setVisibility(View.GONE);
                    holder.itemView.setOnClickListener(null);
                    return;
                }
                CustomerModels.CommunityPost post = items.get(position);
                if (post.itemId != null) {
                    holder.b.ivPostPhoto.setVisibility(View.GONE);
                    holder.b.tvPostHashtags.setVisibility(View.GONE);
                    holder.b.btnPostDetail.setVisibility(View.GONE);
                    holder.b.tvPostStats.setText("");
                    holder.b.tvPostDestPill.setText("Đã lưu");
                    holder.b.tvPostMeta.setText("");
                    Glide.with(holder.itemView).clear(holder.b.ivPostAvatar);
                    holder.b.ivPostAvatar.setImageResource(R.drawable.greensteps_logo_header);
                    holder.b.tvPostAuthor.setText("Bài viết đã lưu");
                    holder.b.tvPostContent.setText(post.text == null ? "Đang tải bài viết…" : post.text);
                    holder.itemView.setOnClickListener(v -> {
                        post.text = null;
                        int index = items.indexOf(post);
                        if (index >= 0 && tabMode == 1) adapter.notifyItemChanged(index);
                    });
                    if (post.text == null && !post.fetching) {
                        post.fetching = true;
                        SavedPostLoader.resolve(holder.itemView.getContext(), post, items,
                                index -> { if (binding != null && tabMode == 1) adapter.notifyItemChanged(index); });
                    }
                    return;
                }
                holder.b.tvPostAuthor.setText(post.getAuthorName());
                String timeText = FormatUtils.safeText(post.time, FormatUtils.safeText(post.createdAt, "Gần đây"));
                String locText = FormatUtils.safeText(post.dest, FormatUtils.safeText(post.location, "Việt Nam"));
                holder.b.tvPostMeta.setText(CommunityFragment.displayTime(timeText));
                holder.b.tvPostDestPill.setText(locText);
                holder.b.tvPostContent.setText(post.getDisplayText());

                String tags = post.getHashtagsText();
                if (tags.isEmpty()) {
                    holder.b.tvPostHashtags.setVisibility(View.GONE);
                } else {
                    holder.b.tvPostHashtags.setVisibility(View.VISIBLE);
                    holder.b.tvPostHashtags.setText(tags);
                }

                String avatarUrl = post.getAvatarUrl();
                Glide.with(CommunityActivity.this)
                        .load(avatarUrl.isEmpty() ? null : avatarUrl)
                        .placeholder(R.drawable.ic_nav_profile)
                        .error(R.drawable.ic_nav_profile)
                        .circleCrop()
                        .into(holder.b.ivPostAvatar);

                String photoUrl = post.getDisplayImage();
                if (photoUrl.isEmpty()) {
                    holder.b.ivPostPhoto.setVisibility(View.GONE);
                } else {
                    holder.b.ivPostPhoto.setVisibility(View.VISIBLE);
                    Glide.with(CommunityActivity.this)
                            .load(photoUrl)
                            .placeholder(R.color.gs_surface_subtle)
                            .error(R.color.gs_surface_subtle)
                            .centerCrop()
                            .into(holder.b.ivPostPhoto);
                }

                holder.b.tvPostStats.setText(post.getLikesCount() + " lượt thích • " + post.getCommentsCount() + " bình luận");
                holder.b.btnPostDetail.setVisibility(View.VISIBLE);
                holder.b.btnPostDetail.setOnClickListener(v -> openDetail(post));
                holder.itemView.setOnClickListener(v -> openDetail(post));
            }

            @Override
            public int getItemCount() {
                return tabMode == 2 ? challengeLines.size() : items.size();
            }
        };

        binding.rvCommunity.setLayoutManager(new LinearLayoutManager(this));
        binding.rvCommunity.setAdapter(adapter);

        binding.cgCommunity.setOnCheckedStateChangeListener((g, ids) -> {
            if (ids.isEmpty()) return;
            int id = ids.get(0);
            if (id == R.id.chipAllPosts) {
                tabMode = 0;
                loadPosts(false);
            } else if (id == R.id.chipSavedPosts) {
                tabMode = 1;
                loadPosts(true);
            } else {
                tabMode = 2;
                loadChallengeAndLeaderboard();
            }
        });

        loadTrendingHashtags();
        loadPosts(false);
    }

    private void openDetail(CustomerModels.CommunityPost post) {
        Intent i = new Intent(this, CommunityPostDetailActivity.class);
        i.putExtra("postId", post.id);
        i.putExtra("photo", post.getDisplayImage());
        i.putExtra("saved", post.isSaved || tabMode == 1);
        i.putExtra("avatar", post.getAvatarUrl());
        i.putExtra("tags", post.getHashtagsText());
        i.putExtra("title", FormatUtils.safeText(post.tripName, FormatUtils.safeText(post.title, post.getAuthorName())));
        i.putExtra("author", post.getAuthorName());
        i.putExtra("content", post.getDisplayText());
        startActivity(i);
    }

    private void loadTrendingHashtags() {
        ApiClient.get(this).getTrendingHashtags().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<List<Map<String, Object>>> call,
                                   @NonNull Response<List<Map<String, Object>>> response) {
                if (response.isSuccessful() && response.body() != null && !response.body().isEmpty()) {
                    StringBuilder sb = new StringBuilder();
                    int lim = Math.min(4, response.body().size());
                    for (int i = 0; i < lim; i++) {
                        Object t = response.body().get(i).get("tag");
                        if (t != null) {
                            if (sb.length() > 0) sb.append("  ");
                            sb.append("#").append(t.toString().replace("#", ""));
                        }
                    }
                    if (sb.length() > 0) binding.tvTrendingTags.setText(sb.toString());
                }
            }

            @Override
            public void onFailure(@NonNull Call<List<Map<String, Object>>> call, @NonNull Throwable t) { binding.tvTrendingTags.setVisibility(View.GONE); }
        });
    }

    private void loadPosts(boolean savedOnly) {
        binding.pbCommunity.setVisibility(View.VISIBLE);
        binding.tvCommunityEmpty.setVisibility(View.GONE);
        Call<List<CustomerModels.CommunityPost>> call = savedOnly
                ? ApiClient.get(this).getSavedCommunityPosts()
                : ApiClient.get(this).getCommunityPosts();
        call.enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<List<CustomerModels.CommunityPost>> call,
                                   @NonNull Response<List<CustomerModels.CommunityPost>> response) {
                binding.pbCommunity.setVisibility(View.GONE);
                items.clear();
                if (response.isSuccessful() && response.body() != null) {
                    for (CustomerModels.CommunityPost entry : response.body()) {
                        if (entry == null || (entry.itemId != null && entry.type != null && !"post".equals(entry.type))) continue;
                        items.add(entry);
                    }
                }
                adapter.notifyDataSetChanged();
                binding.tvCommunityEmpty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onFailure(@NonNull Call<List<CustomerModels.CommunityPost>> call, @NonNull Throwable t) {
                binding.pbCommunity.setVisibility(View.GONE);
                binding.tvCommunityEmpty.setVisibility(View.VISIBLE);
            }
        });
    }

    private void loadChallengeAndLeaderboard() {
        binding.pbCommunity.setVisibility(View.VISIBLE);
        challengeLines.clear();
        ApiClient.get(this).getCurrentChallenge().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<FullApiModels.ChallengeResponse> call,
                                   @NonNull Response<FullApiModels.ChallengeResponse> response) {
                binding.pbCommunity.setVisibility(View.GONE);
                if (response.isSuccessful() && response.body() != null) {
                    challengeLines.add(FormatUtils.safeText(response.body().title, "Thử thách du lịch không rác thải nhựa")
                            + "\n" + FormatUtils.safeText(response.body().description, ""));
                }
                loadLeaderboard();
            }

            @Override
            public void onFailure(@NonNull Call<FullApiModels.ChallengeResponse> call, @NonNull Throwable t) {
                binding.pbCommunity.setVisibility(View.GONE);
                loadLeaderboard();
            }
        });
    }

    private void loadLeaderboard() {
        ApiClient.get(this).getCommunityLeaderboard().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<List<Map<String, Object>>> call,
                                   @NonNull Response<List<Map<String, Object>>> response) {
                if (response.isSuccessful() && response.body() != null) {
                    int rank = 1;
                    for (Map<String, Object> row : response.body()) {
                        challengeLines.add("#" + (rank++) + " " + row.get("name") + " (" + row.get("points") + " điểm)");
                        if (rank > 5) break;
                    }
                }
                adapter.notifyDataSetChanged();
                binding.tvCommunityEmpty.setVisibility(challengeLines.isEmpty() ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onFailure(@NonNull Call<List<Map<String, Object>>> call, @NonNull Throwable t) { binding.tvCommunityEmpty.setText("Không tải được bảng xếp hạng."); binding.tvCommunityEmpty.setVisibility(View.VISIBLE); }
        });
    }

    @Override protected void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        state.putStringArrayList("photos",new ArrayList<>(imageUrls.stream().filter(u->u.startsWith("https://")).toList()));
        state.putString("video",videoUrl);
        if(activePostSheet!=null)state.putInt("type",activePostSheet.postType.getSelectedItemPosition());
        state.putBoolean("uploading",mediaUploading);
    }

    @Override protected void onDestroy() {
        activePostSheet = null;
        super.onDestroy();
    }

    private void enableEditor(BottomSheetPostBinding form) {
        form.btnSubmitPost.setEnabled(true);
        form.btnPickMedia.setEnabled(true);
        form.removePhoto.setEnabled(true);
        form.etPostTitle.setEnabled(true);
        form.etPostContent.setEnabled(true);form.postType.setEnabled(true);form.postLocation.setEnabled(true);form.postHashtags.setEnabled(true);form.pickItinerary.setEnabled(true);form.allowClone.setEnabled(true);form.allowCollab.setEnabled(true);form.nextPhoto.setEnabled(true);
    }

    private void showPreview(BottomSheetPostBinding form, Object source) {
        Glide.with(this).load(source).centerCrop().into(form.preview);
        form.previewPanel.setVisibility(View.VISIBLE);
        Motion.rise(form.previewPanel);
    }

    private void updateMediaPreview(BottomSheetPostBinding form) {
        uploadedImageUrl=imageUrls.isEmpty()?"":imageUrls.get(0);
        boolean reel=form.postType.getSelectedItemPosition()==3;
        if(reel && videoUrl!=null){
            showPreview(form,videoUrl); form.tvMediaStatus.setText("Đã đính kèm video."); form.previewPanel.setVisibility(View.VISIBLE);
        }else if(!imageUrls.isEmpty()){
            mediaIndex=Math.max(0,Math.min(mediaIndex,imageUrls.size()-1));showPreview(form,imageUrls.get(mediaIndex));
            form.tvMediaStatus.setText("Ảnh "+(mediaIndex+1)+"/"+imageUrls.size()+" · tối đa 8 ảnh");
        }else{form.previewPanel.setVisibility(View.GONE);form.tvMediaStatus.setText("Chưa có tệp đính kèm.");}
        form.nextPhoto.setVisibility(!reel && imageUrls.size()>1?View.VISIBLE:View.GONE);
        form.removePhoto.setVisibility(View.VISIBLE);
    }
    private void handlePickedImages(List<Uri> uris){
        if(uris==null||uris.isEmpty())return;
        if(imageUrls.size()+uris.size()>8){if(activePostSheet!=null)activePostSheet.tvMediaStatus.setText("Tối đa 8 ảnh. Hãy chọn ít ảnh hơn.");return;}
        uploadQueue(new ArrayList<>(uris),false);
    }
    private void uploadQueue(ArrayList<Uri> uris,boolean video){
        BottomSheetPostBinding form=activePostSheet;
        if(form==null||mediaUploading||uris.isEmpty())return;
        mediaUploading=true;form.btnPickMedia.setEnabled(false);form.btnSubmitPost.setEnabled(false);
        form.postType.setEnabled(false);form.removePhoto.setEnabled(false);form.nextPhoto.setEnabled(false);
        uploadNext(form,uris,0,video);
    }
    private void uploadNext(BottomSheetPostBinding form,ArrayList<Uri> uris,int index,boolean video){
        if(activePostSheet!=form||isDestroyed())return;
        if(index>=uris.size()){finishBatch(form,null);return;}
        Uri uri=uris.get(index);form.tvMediaStatus.setText("Đang tải "+(index+1)+"/"+uris.size());
        java.util.concurrent.ForkJoinPool.commonPool().execute(()->{
            try(InputStream input=getContentResolver().openInputStream(uri)){
                String mime=getContentResolver().getType(uri);
                boolean allowed=mime!=null && (video?java.util.Arrays.asList("video/mp4","video/webm","video/quicktime").contains(mime):mime.startsWith("image/"));
                if(input==null||!allowed){runOnUiThread(()->finishBatch(form,"Định dạng tệp không phù hợp."));return;}
                int limit=(video?22:8)*1024*1024;ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] data=new byte[8192];int read;
                while((read=input.read(data))>0){if(bytes.size()+read>limit){runOnUiThread(()->finishBatch(form,video?"Video tối đa 22 MB.":"Mỗi ảnh tối đa 8 MB."));return;}bytes.write(data,0,read);}
                String payload="data:"+mime+";base64,"+ Base64.encodeToString(bytes.toByteArray(),Base64.NO_WRAP);
                runOnUiThread(()->{
                    if(activePostSheet!=form||isDestroyed())return;
                    ApiClient.get(this).uploadBase64(new FullApiModels.UploadBase64Request(payload,video?"video":"post")).enqueue(new Callback<>(){
                        @Override public void onResponse(@NonNull Call<FullApiModels.UploadBase64Response> call,@NonNull Response<FullApiModels.UploadBase64Response> response){
                            if(activePostSheet!=form||isDestroyed())return;
                            String url=response.isSuccessful()&&response.body()!=null&&response.body().success?response.body().url:null;
                            // Reject ephemeral video fallback: serverless /uploads may return HTTP 204 later.
                            if(url==null||!(url.startsWith("https://")||(!video&&url.startsWith("data:image/")))){finishBatch(form,"Tệp chưa được lưu ổn định trên máy chủ. Thử lại.");return;}
                            if(video)videoUrl=url;else if(!imageUrls.contains(url)){imageUrls.add(url);mediaIndex=imageUrls.size()-1;}
                            uploadNext(form,uris,index+1,video);
                        }
                        @Override public void onFailure(@NonNull Call<FullApiModels.UploadBase64Response> call,@NonNull Throwable error){finishBatch(form,"Không tải được tệp. Kiểm tra kết nối.");}
                    });
                });
            }catch(Exception ex){runOnUiThread(()->finishBatch(form,"Không đọc được tệp."));}
        });
    }
    private void finishBatch(BottomSheetPostBinding form,String error){
        if(activePostSheet!=form||isDestroyed())return;
        mediaUploading=false;form.btnPickMedia.setEnabled(true);form.btnSubmitPost.setEnabled(true);form.postType.setEnabled(true);form.removePhoto.setEnabled(true);form.nextPhoto.setEnabled(true);
        updateMediaPreview(form);if(error!=null)form.tvMediaStatus.setText(error);
    }
    private void chooseItinerary(BottomSheetPostBinding form){
        form.pickItinerary.setEnabled(false);
        ApiClient.get(this).getUserItineraries(sessionManager.getUserId()).enqueue(new Callback<>(){
            @Override public void onResponse(@NonNull Call<List<com.greensteps.mobile.data.model.ItineraryModels.ItineraryItem>> call,@NonNull Response<List<com.greensteps.mobile.data.model.ItineraryModels.ItineraryItem>> response){
                if(activePostSheet!=form||isDestroyed())return;form.pickItinerary.setEnabled(true);
                ArrayList<com.greensteps.mobile.data.model.ItineraryModels.ItineraryItem> choices=new ArrayList<>();
                if(response.isSuccessful()&&response.body()!=null)for(var item:response.body())if(item!=null&&item.id!=null&&!item.id.isBlank())choices.add(item);
                if(choices.isEmpty()){form.attachedItinerary.setText("Chưa có lịch trình đã lưu trên tài khoản. Hãy đồng bộ bản nháp trước.");return;}
                String[] names=choices.stream().map(i->FormatUtils.safeText(i.title,"Lịch trình")+" · "+FormatUtils.safeText(i.destination,"")).toArray(String[]::new);
                new androidx.appcompat.app.AlertDialog.Builder(CommunityActivity.this).setTitle("Chọn lịch trình").setItems(names,(d,w)->{selectedItinerary=choices.get(w);form.attachedItinerary.setText(names[w]);}).setNegativeButton("Hủy",null).show();
            }
            @Override public void onFailure(@NonNull Call<List<com.greensteps.mobile.data.model.ItineraryModels.ItineraryItem>> call,@NonNull Throwable t){if(activePostSheet==form){form.pickItinerary.setEnabled(true);form.attachedItinerary.setText("Không tải được lịch trình. Thử lại.");}}
        });
    }

    private void openCreatePostDialog() {
        if (!sessionManager.isLoggedIn()) {
            Toast.makeText(this, "Vui lòng đăng nhập để đăng bài.", Toast.LENGTH_SHORT).show();
            return;
        }
        uploadedImageUrl = "";imageUrls.clear();videoUrl=null;selectedItinerary=null;mediaIndex=0;mediaUploading=false;
        BottomSheetDialog sheet = new BottomSheetDialog(this);
        activePostSheet = BottomSheetPostBinding.inflate(getLayoutInflater());

        BottomSheetPostBinding form = activePostSheet;
        boolean compose = getIntent().getBooleanExtra("compose", false);
        String[] types={"Bài viết","Hỏi đáp","Chia sẻ lịch trình","Thước phim"};
        var typeAdapter=new android.widget.ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,types);
        typeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);form.postType.setAdapter(typeAdapter);
        form.postType.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(android.widget.AdapterView<?> parent,View view,int position,long id){
                form.itineraryAttachment.setVisibility(position==2?View.VISIBLE:View.GONE);
                form.btnPickMedia.setText(position==3?"Chọn video":"Thêm ảnh");updateMediaPreview(form);
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent){}
        });
        form.pickItinerary.setOnClickListener(v->chooseItinerary(form));
        form.nextPhoto.setOnClickListener(v->{if(!imageUrls.isEmpty()){mediaIndex=(mediaIndex+1)%imageUrls.size();updateMediaPreview(form);}});
        androidx.core.widget.NestedScrollView scroll = new androidx.core.widget.NestedScrollView(this);
        scroll.addView(form.getRoot());
        if (compose) {
            scroll.setFillViewport(true);
            setContentView(scroll);
            InsetsHelper.applyTopAndBottomInsets(scroll);
            form.closeComposer.setVisibility(View.VISIBLE);
            form.closeComposer.setOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
            getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
                @Override public void handleOnBackPressed() {
                    if (!form.etPostContent.isEnabled()) {
                        new androidx.appcompat.app.AlertDialog.Builder(CommunityActivity.this)
                                .setTitle("Bài đang được gửi")
                                .setMessage("Nếu rời đi, hãy xem bảng tin trước khi đăng lại để tránh trùng bài.")
                                .setNegativeButton("Chờ thêm", null)
                                .setPositiveButton("Rời đi", (dialog, which) -> finish()).show();
                        return;
                    }
                    if (form.etPostTitle.length() == 0 && form.etPostContent.length() == 0
                            && form.previewPanel.getVisibility() != View.VISIBLE) { finish(); return; }
                    new androidx.appcompat.app.AlertDialog.Builder(CommunityActivity.this)
                            .setTitle("Bỏ bài đang viết?")
                            .setNegativeButton("Viết tiếp", null)
                            .setPositiveButton("Bỏ bài", (dialog, which) -> finish()).show();
                }
            });
        } else sheet.setContentView(scroll);
        form.removePhoto.setOnClickListener(v -> {
            if(form.postType.getSelectedItemPosition()==3)videoUrl=null;
            else if(!imageUrls.isEmpty()) imageUrls.remove(Math.min(mediaIndex,imageUrls.size()-1));
            updateMediaPreview(form);
        });
        String challengeId = getIntent().getStringExtra("challengeId");
        String tag = getIntent().getStringExtra("hashtag");
        if (challengeId != null && tag != null) {
            form.etPostContent.setText("\n#" + tag);
            form.etPostContent.setSelection(0);
            form.tvMediaStatus.setText("Đính kèm ảnh để tham gia thử thách.");
            form.btnSubmitPost.setText("Đăng bài tham gia");
        }
        sheet.setOnDismissListener(d -> {
            if (form == activePostSheet) activePostSheet = null;
            if (getIntent().getBooleanExtra("compose", false)) finish();
        });

        activePostSheet.btnPickMedia.setOnClickListener(v -> {if(form.postType.getSelectedItemPosition()==3)pickVideoLauncher.launch("video/*");else pickImageLauncher.launch("image/*");});
        activePostSheet.btnSubmitPost.setOnClickListener(v -> {
            String t = activePostSheet.etPostTitle.getText() == null ? "" : activePostSheet.etPostTitle.getText().toString().trim();
            String c = activePostSheet.etPostContent.getText() == null ? "" : activePostSheet.etPostContent.getText().toString().trim();
            if (c.isEmpty()) { form.etPostContent.setError("Nhập nội dung chia sẻ"); return; }
            int mode=form.postType.getSelectedItemPosition();
            if(mode==2 && selectedItinerary==null){form.attachedItinerary.setText("Hãy chọn lịch trình.");return;}
            if(mode==3 && videoUrl==null){form.tvMediaStatus.setText("Hãy chọn video.");return;}
            if (challengeId != null) {
                if (mode==3?videoUrl==null:imageUrls.isEmpty()) { form.tvMediaStatus.setText("Chọn ảnh để tham gia."); return; }
                if (!java.util.Arrays.asList(c.split("\\s+")).contains("#" + tag)) {
                    form.etPostContent.setError("Thêm #" + tag + " vào bài viết.");
                    return;
                }
            }
            if (c.length() + t.length() + 1 > 5000) { activePostSheet.etPostContent.setError("Tối đa 5.000 ký tự."); return; }
            form.btnSubmitPost.setEnabled(false);
            form.etPostContent.setEnabled(false);
            form.etPostTitle.setEnabled(false);form.postType.setEnabled(false);form.postLocation.setEnabled(false);form.postHashtags.setEnabled(false);form.pickItinerary.setEnabled(false);form.allowClone.setEnabled(false);form.allowCollab.setEnabled(false);form.nextPhoto.setEnabled(false);
            form.btnPickMedia.setEnabled(false);
            form.removePhoto.setEnabled(false);
            form.tvMediaStatus.setText("Đang đăng bài…");

            CustomerModels.CreatePostRequest request = new CustomerModels.CreatePostRequest(t, c, mode==3?null:uploadedImageUrl);
            request.challengeId = challengeId;
            request.setMedia(mode==3?"reel":mode==1?"question":"post",mode==3?java.util.Collections.emptyList():imageUrls,mode==3?videoUrl:null);
            request.location=form.postLocation.getText().toString().trim();
            request.hashtags=java.util.Arrays.asList(form.postHashtags.getText().toString().trim().split("[,\\s]+"));
            if(mode==2 && selectedItinerary!=null){request.itineraryId=selectedItinerary.id;request.tripName=selectedItinerary.title;request.allowClone=form.allowClone.isChecked();request.allowCollab=form.allowCollab.isChecked();}
            else{request.allowClone=false;request.allowCollab=false;}
            ApiClient.get(this).createCommunityPost(request)
                    .enqueue(new Callback<>() {
                        @Override
                        public void onResponse(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Response<BookingModels.BasicResponse> response) {
                            if (activePostSheet != form) return;
                            if (response.isSuccessful() && response.body() != null && response.body().success) {
                                setResult(RESULT_OK);
                                if (compose) finish(); else sheet.dismiss();
                                if (!getIntent().getBooleanExtra("compose", false)) loadPosts(false);
                                Toast.makeText(CommunityActivity.this, "Đã đăng bài.", Toast.LENGTH_SHORT).show();
                            } else {
                                enableEditor(form);
                                form.tvMediaStatus.setText(response.code() == 409 ? "Bạn đã tham gia tuần này." : "Chưa đăng được bài. Kiểm tra nội dung và thử lại.");
                            }
                        }

                        @Override
                        public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable t1) {
                            if (activePostSheet == form) { enableEditor(form); form.tvMediaStatus.setText("Chưa gửi được. Kiểm tra kết nối."); }
                        }
                    });
        });
        if (!compose) sheet.show();
    }

    static class VH extends RecyclerView.ViewHolder {
        final ItemCommunityPostBinding b;

        VH(ItemCommunityPostBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }
}
