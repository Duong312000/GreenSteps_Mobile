package com.greensteps.mobile.ui;

import com.greensteps.mobile.R;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.greensteps.mobile.data.model.BookingModels;
import com.greensteps.mobile.data.model.CustomerModels;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivityCommunityPostDetailBinding;
import com.greensteps.mobile.util.FormatUtils;

import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class CommunityPostDetailActivity extends AppCompatActivity {

    private ActivityCommunityPostDetailBinding binding;
    private String postId;
    private boolean liked = false;
    private boolean refreshFeed;

    private void returnChanges() {
        setResult(RESULT_OK, new Intent().putExtra("postId", postId)
                .putExtra("liked", liked).putExtra("refresh", refreshFeed));
    }
    private boolean saved;
    private String replyTo;
    private int commentVersion;
    private boolean saveTouched;

    private void renderSave() {
        binding.btnPostSave.setText(saved ? "Đã lưu" : "Lưu");
        binding.btnPostSave.setContentDescription(saved ? "Bỏ lưu bài viết" : "Lưu bài viết");
    }

    private boolean requireMember() {
        if (new com.greensteps.mobile.data.local.SessionManager(this).isLoggedIn()) return true;
        startActivity(new Intent(this, AuthActivity.class));
        return false;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityCommunityPostDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        com.greensteps.mobile.util.InsetsHelper.applyTopAndBottomInsets(binding.getRoot());
        com.bumptech.glide.Glide.with(this).load(getIntent().getStringExtra("avatar"))
                .error(com.greensteps.mobile.R.drawable.ic_nav_profile).circleCrop().into(binding.postAvatar);
        binding.postTags.setText(getIntent().getStringExtra("tags"));
        showPhoto(getIntent().getStringExtra("photo"));

        postId = getIntent().getStringExtra("postId");
        binding.btnBack.setOnClickListener(v -> finish());
        binding.tvPostDetailTitle.setText(FormatUtils.safeText(getIntent().getStringExtra("title"), "Bài viết cộng đồng"));
        binding.tvPostDetailAuthor.setText(FormatUtils.safeText(getIntent().getStringExtra("author"), "Thành viên GreenSteps"));
        binding.tvPostDetailBody.setText(FormatUtils.safeText(getIntent().getStringExtra("content"), ""));

        liked = getIntent().getBooleanExtra("liked", false);
        binding.btnPostLike.setText(liked ? R.string.feed_liked : R.string.feed_like);
        if (getIntent().getStringExtra("draft") != null && savedInstanceState == null) {
            binding.etCommentInput.setText(getIntent().getStringExtra("draft"));
            binding.etCommentInput.requestFocus();
            binding.etCommentInput.post(() -> androidx.core.view.WindowCompat
                    .getInsetsController(getWindow(), binding.etCommentInput)
                    .show(androidx.core.view.WindowInsetsCompat.Type.ime()));
        }
        saved = getIntent().getBooleanExtra("saved", false);
        renderSave();
        binding.replyTarget.setOnClickListener(v -> {
            replyTo = null;
            binding.replyTarget.setVisibility(android.view.View.GONE);
        });
        updateTitle();
        loadPostDetail();
        loadComments();

        binding.btnPostLike.setOnClickListener(v -> toggleLike());
        binding.btnPostSave.setOnClickListener(v -> savePost());
        binding.btnPostShare.setOnClickListener(v -> sharePost());
        binding.btnReportPost.setOnClickListener(v -> new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle("Báo cáo bài viết này?")
                .setMessage("Gửi bài viết cho đội ngũ kiểm duyệt xem xét nội dung không phù hợp.")
                .setNegativeButton("Hủy", null).setPositiveButton("Gửi báo cáo", (dialog, which) -> reportPost()).show());
        binding.btnSendComment.setOnClickListener(v -> sendComment());
    }

    private void updateTitle() {
        String title = binding.tvPostDetailTitle.getText().toString().trim();
        boolean duplicate = title.isEmpty() || title.contentEquals(binding.tvPostDetailAuthor.getText())
                || title.contentEquals(binding.tvPostDetailBody.getText());
        binding.tvPostDetailTitle.setVisibility(duplicate ? android.view.View.GONE : android.view.View.VISIBLE);
    }

    private void showPhoto(String url) {
        if (url == null || url.isEmpty() || isDestroyed() || isFinishing()) return;
        binding.postPhoto.setVisibility(android.view.View.VISIBLE);
        PhotoViewer.attach(binding.postPhoto, url);
        com.bumptech.glide.Glide.with(this).load(url).error(com.greensteps.mobile.R.drawable.bg_image_placeholder).into(binding.postPhoto);
    }

    private void loadPostDetail() {
        if (postId == null) return;
        ApiClient.get(this).getCommunityPostById(postId).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<CustomerModels.CommunityPost> call,
                                   @NonNull Response<CustomerModels.CommunityPost> response) {
                if (response.isSuccessful() && response.body() != null) {
                    CustomerModels.CommunityPost p = response.body();
                    if (!saveTouched) { saved = p.isSaved; renderSave(); }
                    if (p.title != null) binding.tvPostDetailTitle.setText(p.title);
                    binding.tvPostDetailAuthor.setText(p.getAuthorName());
                    binding.tvPostDetailBody.setText(p.getDisplayText());
                    binding.postTags.setText(p.getHashtagsText());
                    showPhoto(p.getDisplayImage());
                    updateTitle();
                }
            }

            @Override
            public void onFailure(@NonNull Call<CustomerModels.CommunityPost> call, @NonNull Throwable t) { if (!isDestroyed()) Toast.makeText(CommunityPostDetailActivity.this, "Không tải được nội dung mới nhất.", Toast.LENGTH_SHORT).show(); }
        });
    }

    private void loadComments() {
        if (postId == null) return;
        int version = ++commentVersion;
        binding.tvCommentsBlock.setOnClickListener(null);
        binding.tvCommentsBlock.setText("Đang tải bình luận…");
        ApiClient.get(this).getPostComments(postId).enqueue(new Callback<>() {
            @Override public void onResponse(@NonNull Call<List<FullApiModels.CommentItem>> call,
                                              @NonNull Response<List<FullApiModels.CommentItem>> response) {
                if (isDestroyed() || version != commentVersion) return;
                if (!response.isSuccessful() || response.body() == null) {
                    showCommentError();
                    return;
                }
                android.text.SpannableStringBuilder body = new android.text.SpannableStringBuilder();
                appendComments(body, response.body(), 0);
                binding.tvCommentsBlock.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
                Motion.rise(binding.tvCommentsBlock);
                binding.tvCommentsBlock.setText(body.length() == 0 ? "Chưa có bình luận nào. Hãy chia sẻ cảm nhận của bạn." : body);
            }

            @Override public void onFailure(@NonNull Call<List<FullApiModels.CommentItem>> call, @NonNull Throwable error) {
                if (version == commentVersion && !isDestroyed()) showCommentError();
            }
        });
    }

    private void showCommentError() {
        binding.tvCommentsBlock.setText("Không tải được bình luận. Chạm để thử lại.");
        binding.tvCommentsBlock.setOnClickListener(v -> loadComments());
    }

    private void appendComments(android.text.SpannableStringBuilder body, List<FullApiModels.CommentItem> rows, int depth) {
        if (rows == null) return;
        for (FullApiModels.CommentItem row : rows) {
            if (row == null) continue;
            if (body.length() > 0) body.append("\n\n");
            int start = body.length();
            if (depth > 0) body.append("↳  ");
            body.append(row.displayAuthor());
            body.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), start, body.length(),
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            body.append("\n").append(FormatUtils.safeText(row.content, ""));
            if (row.id != null) {
                body.append("   ");
                int offset = body.length();
                body.append("Trả lời");
                body.setSpan(new android.text.style.ClickableSpan() {
                    @Override public void onClick(@NonNull android.view.View view) {
                        replyTo = row.id;
                        binding.replyTarget.setText("Trả lời " + row.displayAuthor() + "   ×");
                        binding.replyTarget.setVisibility(android.view.View.VISIBLE);
                        binding.etCommentInput.requestFocus();
                        androidx.core.view.WindowCompat.getInsetsController(getWindow(), binding.etCommentInput)
                                .show(androidx.core.view.WindowInsetsCompat.Type.ime());
                    }
                }, offset, body.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            appendComments(body, row.replies, depth + 1);
        }
    }

    private void toggleLike() {
        if (!requireMember()) return;
        if (postId == null) return;
        Call<BookingModels.BasicResponse> call = liked
                ? ApiClient.get(this).unlikeCommunityPost(postId)
                : ApiClient.get(this).likeCommunityPost(postId);
        binding.btnPostLike.setEnabled(false);
        call.enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Response<BookingModels.BasicResponse> response) {
                binding.btnPostLike.setEnabled(true);
                if (response.isSuccessful()) {
                    Motion.acknowledge(binding.btnPostLike);
                    liked = !liked;
                    returnChanges();
                    binding.btnPostLike.setText(liked ? "Đã thích" : "Thích");
                }
            }

            @Override
            public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable t) { binding.btnPostLike.setEnabled(true); Toast.makeText(CommunityPostDetailActivity.this, "Không cập nhật được lượt thích.", Toast.LENGTH_SHORT).show(); }
        });
    }

    private void savePost() {
        if (postId == null || !requireMember()) return;
        saveTouched = true;
        binding.btnPostSave.setEnabled(false);
        ApiClient.get(this).saveCommunityPost(postId).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Response<BookingModels.BasicResponse> response) {
                binding.btnPostSave.setEnabled(true);
                if (response.isSuccessful() && response.body() != null && response.body().success) {
                    refreshFeed = true;
                    returnChanges();
                    saved = response.body().saved == null ? !saved : response.body().saved;
                    renderSave();
                    Motion.acknowledge(binding.btnPostSave);
                } else Toast.makeText(CommunityPostDetailActivity.this, "Không thể lưu bài viết.", Toast.LENGTH_SHORT).show();
            }
            @Override public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable error) {
                binding.btnPostSave.setEnabled(true);
                Toast.makeText(CommunityPostDetailActivity.this, "Kiểm tra kết nối và thử lại.", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void sharePost() {
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_TEXT, binding.tvPostDetailTitle.getText() + "\n" + binding.tvPostDetailBody.getText());
        startActivity(Intent.createChooser(send, "Chia sẻ bài viết"));
    }

    private void reportPost() {
        if (postId == null) return;
        ApiClient.get(this).reportCommunityContent(new FullApiModels.ReportContentRequest("post", postId, "inappropriate", "Báo cáo từ mobile"))
                .enqueue(new Callback<>() {
                    @Override
                    public void onResponse(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Response<BookingModels.BasicResponse> response) {
                        Toast.makeText(CommunityPostDetailActivity.this, response.isSuccessful() ? "Đã gửi báo cáo." : "Không gửi được báo cáo.", Toast.LENGTH_SHORT).show();
                    }

                    @Override
                    public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable t) { Toast.makeText(CommunityPostDetailActivity.this, "Báo cáo chưa được xác nhận.", Toast.LENGTH_LONG).show(); }
                });
    }

    private void sendComment() {
        if (postId == null) return;
        String txt = binding.etCommentInput.getText() == null ? "" : binding.etCommentInput.getText().toString().trim();
        if (txt.isEmpty() || !requireMember()) return;
        if (txt.length() > 2000) { binding.etCommentInput.setError("Tối đa 2.000 ký tự."); return; }
        String parent = replyTo;
        binding.btnSendComment.setEnabled(false);
        ApiClient.get(this).addPostComment(postId, new FullApiModels.AddCommentRequest(txt, parent))
                .enqueue(new Callback<>() {
                    @Override
                    public void onResponse(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Response<BookingModels.BasicResponse> response) {
                        binding.btnSendComment.setEnabled(true);
                        if (response.isSuccessful()) {
                            if (txt.equals(binding.etCommentInput.getText().toString().trim())) binding.etCommentInput.setText("");
                            if (java.util.Objects.equals(parent, replyTo)) binding.replyTarget.performClick();
                            refreshFeed = true;
                            returnChanges();
                            loadComments();
                        } else binding.etCommentInput.setError("Chưa gửi được bình luận.");
                    }

                    @Override
                    public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable t) {
                        binding.btnSendComment.setEnabled(true);
                        binding.etCommentInput.setError("Chưa gửi được. Hãy kiểm tra kết nối.");
                    }
                });
    }
}
